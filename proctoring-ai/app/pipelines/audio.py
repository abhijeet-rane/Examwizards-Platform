import io
import logging
import os
import re
import wave
from typing import Any, Dict, List, Optional, Sequence, Tuple

import numpy as np

logger = logging.getLogger("proctoring-ai.audio")


def detect_keywords(transcript: str, keywords: Sequence[str]) -> List[str]:
    """Finds whole-phrase/word keyword matches inside an ASR transcript."""
    if not transcript or not keywords:
        return []
    lowered = transcript.lower()
    matched: List[str] = []
    for kw in keywords:
        phrase = (kw or "").strip().lower()
        if not phrase:
            continue
        pattern = r"\b" + re.escape(phrase) + r"\b"
        if re.search(pattern, lowered):
            matched.append(phrase)
    return matched


class AudioPipeline:
    """Lazy-loading Silero VAD + faster-whisper (tiny.en int8) speech/keyword verifier."""

    def __init__(
        self,
        enabled: bool = True,
        whisper_model_size: str = "tiny.en",
        whisper_compute_type: str = "int8",
        cpu_threads: int = 2,
        keywords: Optional[Sequence[str]] = None,
    ) -> None:
        self.enabled = enabled
        self.whisper_model_size = whisper_model_size
        self.whisper_compute_type = whisper_compute_type
        self.cpu_threads = max(1, cpu_threads)
        self.keywords = list(keywords or [])

        self._whisper_model = None
        self._whisper_init_attempted = False

    def _ensure_whisper(self):
        if not self.enabled:
            return None
        if self._whisper_init_attempted:
            return self._whisper_model
        self._whisper_init_attempted = True
        try:
            os.environ.setdefault("OMP_NUM_THREADS", str(self.cpu_threads))
            from faster_whisper import WhisperModel

            self._whisper_model = WhisperModel(
                self.whisper_model_size,
                device="cpu",
                compute_type=self.whisper_compute_type,
                cpu_threads=self.cpu_threads,
            )
            logger.info("Initialized faster-whisper '%s' (%s)", self.whisper_model_size, self.whisper_compute_type)
        except Exception as exc:
            logger.warning("faster-whisper unavailable (%s); audio ASR disabled", exc)
            self._whisper_model = None
        return self._whisper_model

    def _decode_pcm16_mono(self, audio_bytes: bytes) -> Optional[Tuple[np.ndarray, int]]:
        """Decodes WAV directly or WebM/Opus via PyAV into normalized float32 16kHz PCM."""
        if not audio_bytes:
            return None

        # Fast path for standard WAV chunks (useful in tests and WAV clients)
        if audio_bytes[:4] == b"RIFF":
            try:
                with wave.open(io.BytesIO(audio_bytes), "rb") as wf:
                    channels = wf.getnchannels()
                    rate = wf.getframerate()
                    sampwidth = wf.getsampwidth()
                    frames = wf.readframes(wf.getnframes())
                if sampwidth == 2 and frames:
                    arr = np.frombuffer(frames, dtype=np.int16).astype(np.float32) / 32768.0
                    if channels > 1:
                        arr = arr.reshape(-1, channels).mean(axis=1)
                    return arr, rate
            except Exception:
                pass

        try:
            import av

            container = av.open(io.BytesIO(audio_bytes))
            resampler = av.audio.resampler.AudioResampler(format="flt", layout="mono", rate=16000)
            chunks: List[np.ndarray] = []
            for frame in container.decode(audio=0):
                for resampled in resampler.resample(frame):
                    chunks.append(resampled.to_ndarray().reshape(-1))
            if not chunks:
                return None
            return np.concatenate(chunks).astype(np.float32), 16000
        except Exception as exc:
            logger.debug("Audio chunk decode skipped (%s)", exc)
            return None

    def analyze_audio_bytes(
        self,
        audio_bytes: bytes,
        allow_reading_aloud: bool = False,
    ) -> Dict[str, Any]:
        decoded = self._decode_pcm16_mono(audio_bytes)
        if decoded is None:
            return {"detections": [], "rms": 0.0, "transcript": ""}

        samples, sample_rate = decoded
        if samples.size == 0:
            return {"detections": [], "rms": 0.0, "transcript": ""}

        rms = float(np.sqrt(np.mean(np.square(samples))))
        # Energy VAD gate skips heavy Whisper transcription during silence
        if rms < 0.02:
            return {"detections": [], "rms": round(rms, 4), "transcript": ""}

        detections: List[Dict[str, Any]] = []
        transcript = ""

        whisper = self._ensure_whisper()
        if whisper is not None and sample_rate == 16000:
            try:
                segments, _ = whisper.transcribe(
                    samples,
                    language="en",
                    vad_filter=True,
                    beam_size=1,
                )
                transcript = " ".join(seg.text.strip() for seg in segments if seg.text).strip()
            except Exception as exc:
                logger.debug("Whisper transcribe failed: %s", exc)

        matched_keywords = detect_keywords(transcript, self.keywords)
        if matched_keywords:
            detections.append(
                {
                    "module": "audio",
                    "eventType": "keyword_match",
                    "confidence": 0.88,
                    "severity": "medium",
                    "details": {
                        "source": "faster_whisper",
                        "matchedKeywords": matched_keywords,
                        "rms": round(rms, 4),
                    },
                }
            )
        elif rms >= 0.085 and not allow_reading_aloud:
            detections.append(
                {
                    "module": "audio",
                    "eventType": "suspicious_audio",
                    "confidence": 0.78,
                    "severity": "medium",
                    "details": {
                        "source": "vad_energy_gate",
                        "rms": round(rms, 4),
                        "hasSpeechTranscript": bool(transcript),
                    },
                }
            )

        return {
            "detections": detections,
            "rms": round(rms, 4),
            "transcript": transcript,
        }
