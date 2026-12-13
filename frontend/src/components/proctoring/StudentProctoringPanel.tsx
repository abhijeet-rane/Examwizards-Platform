import React, { useEffect, useRef, useState } from 'react';
import { Camera, Mic, Monitor, ShieldCheck, AlertTriangle, Radio, PauseCircle, Ban, WifiOff } from 'lucide-react';
import { createLocalTracks, LocalTrack, Room, Track, VideoPresets } from 'livekit-client';
import toast from 'react-hot-toast';
import { apiService } from '../../services/apiService';
import { connectProctoringStomp, StudentProctorCommand } from '../../utils/proctoringSocket';
import { KeystrokeMonitor } from '../../utils/keystrokeMonitor';
import { captureVideoSnapshotDataUrl, EdgeProctorAnalyzer } from '../../utils/edgeProctorAnalyzer';

export interface ActiveProctoringSessionInfo {
  sessionUid: string;
  proctorJwt: string;
  aiWsUrl: string;
  liveKitUrl: string;
  liveKitToken: string;
  roomName: string;
  allowReadingAloud: boolean;
  snapshotIntervalSec: number;
}

export interface TelemetryEventInput {
  module: string;
  eventType: string;
  confidence?: number;
  severity?: string;
  evidenceUrl?: string;
  details?: Record<string, unknown>;
}

function buildMonoWav16kDataUrl(
  chunks: Float32Array[],
  sourceRate: number
): { dataUrl: string; rms: number } | null {
  if (!chunks.length || sourceRate <= 0) return null;
  let totalSamples = 0;
  for (const c of chunks) {
    totalSamples += c.length;
  }
  if (totalSamples < Math.floor(sourceRate * 0.25)) return null;

  const merged = new Float32Array(totalSamples);
  let offset = 0;
  for (const c of chunks) {
    merged.set(c, offset);
    offset += c.length;
  }

  const targetRate = 16000;
  const ratio = sourceRate / targetRate;
  const outLength = Math.floor(totalSamples / ratio);
  if (outLength < 1600) return null;

  const downsampled = new Float32Array(outLength);
  let sumSq = 0;
  for (let i = 0; i < outLength; i += 1) {
    const start = Math.floor(i * ratio);
    const end = Math.min(totalSamples, Math.max(start + 1, Math.floor((i + 1) * ratio)));
    let acc = 0;
    for (let j = start; j < end; j += 1) {
      acc += merged[j];
    }
    const val = Math.max(-1, Math.min(1, acc / (end - start)));
    downsampled[i] = val;
    sumSq += val * val;
  }

  const rms = Math.sqrt(sumSq / outLength);
  if (rms < 0.008) {
    return null;
  }

  const dataByteLength = outLength * 2;
  const buffer = new ArrayBuffer(44 + dataByteLength);
  const view = new DataView(buffer);
  const writeString = (pos: number, str: string) => {
    for (let i = 0; i < str.length; i += 1) {
      view.setUint8(pos + i, str.charCodeAt(i));
    }
  };

  writeString(0, 'RIFF');
  view.setUint32(4, 36 + dataByteLength, true);
  writeString(8, 'WAVE');
  writeString(12, 'fmt ');
  view.setUint32(16, 16, true); // PCM header size
  view.setUint16(20, 1, true); // PCM format
  view.setUint16(22, 1, true); // mono
  view.setUint32(24, targetRate, true);
  view.setUint32(28, targetRate * 2, true);
  view.setUint16(32, 2, true);
  view.setUint16(34, 16, true);
  writeString(36, 'data');
  view.setUint32(40, dataByteLength, true);

  let sampleOffset = 44;
  for (let i = 0; i < outLength; i += 1) {
    const s = Math.max(-1, Math.min(1, downsampled[i]));
    view.setInt16(sampleOffset, s < 0 ? s * 0x8000 : s * 0x7fff, true);
    sampleOffset += 2;
  }

  const bytes = new Uint8Array(buffer);
  let binary = '';
  const chunkSize = 0x8000;
  for (let i = 0; i < bytes.length; i += chunkSize) {
    binary += String.fromCharCode(...bytes.subarray(i, Math.min(i + chunkSize, bytes.length)));
  }

  return { dataUrl: `data:audio/wav;base64,${btoa(binary)}`, rms };
}

interface StudentProctoringPanelProps {
  examId: string | number;
  sessionInfo: ActiveProctoringSessionInfo;
  telemetryQueueRef: React.MutableRefObject<TelemetryEventInput[]>;
  initialScreenStream?: MediaStream | null;
  requireScreenShare?: boolean;
  isPaused: boolean;
  isTerminated: boolean;
  onPauseChange: (paused: boolean, reason?: string) => void;
  onScreenShareStateChange?: (active: boolean) => void;
  onAutoSubmit?: (reason: string) => void;
  onTerminate: (reason?: string) => void;
}

const StudentProctoringPanel: React.FC<StudentProctoringPanelProps> = ({
  sessionInfo,
  telemetryQueueRef,
  initialScreenStream,
  requireScreenShare = false,
  isPaused,
  isTerminated,
  onPauseChange,
  onScreenShareStateChange,
  onAutoSubmit,
  onTerminate,
}) => {
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const analyzerRef = useRef<EdgeProctorAnalyzer | null>(null);
  const liveKitRoomRef = useRef<Room | null>(null);
  const aiWsRef = useRef<WebSocket | null>(null);
  const screenStreamRef = useRef<MediaStream | null>(initialScreenStream ?? null);
  const unmountingRef = useRef(false);
  const edgeAiReadyRef = useRef<boolean | null>(null);
  const isPausedRef = useRef(isPaused);
  const isTerminatedRef = useRef(isTerminated);
  const onScreenShareStateChangeRef = useRef(onScreenShareStateChange);
  const onAutoSubmitRef = useRef(onAutoSubmit);
  const faceMissingSinceRef = useRef<number | null>(null);
  const lastFaceMissingAlertAtRef = useRef<number>(0);
  const faceAutoSubmittedRef = useRef<boolean>(false);

  const [cameraActive, setCameraActive] = useState(false);
  const [micActive, setMicActive] = useState(false);
  const [screenActive, setScreenActive] = useState(Boolean(initialScreenStream?.getVideoTracks().some((t) => t.readyState === 'live')));
  const [liveKitConnected, setLiveKitConnected] = useState(false);
  const [edgeAiReady, setEdgeAiReady] = useState<boolean | null>(null);
  const [warningBanner, setWarningBanner] = useState<string | null>(null);
  const [faceCountdownSec, setFaceCountdownSec] = useState<number | null>(null);
  const [pauseReason, setPauseReason] = useState<string | null>(null);
  const [terminateReason, setTerminateReason] = useState<string | null>(null);
  const [fallbackNotice, setFallbackNotice] = useState<string | null>(null);

  useEffect(() => {
    isPausedRef.current = isPaused;
    if (isPaused) {
      faceMissingSinceRef.current = null;
      setFaceCountdownSec(null);
    }
  }, [isPaused]);

  useEffect(() => {
    isTerminatedRef.current = isTerminated;
    if (isTerminated) {
      faceMissingSinceRef.current = null;
      setFaceCountdownSec(null);
    }
  }, [isTerminated]);

  useEffect(() => {
    onScreenShareStateChangeRef.current = onScreenShareStateChange;
    onAutoSubmitRef.current = onAutoSubmit;
  }, [onScreenShareStateChange, onAutoSubmit]);

  const enqueueTelemetry = (event: TelemetryEventInput) => {
    telemetryQueueRef.current.push(event);
  };

  const attachScreenStream = async (stream: MediaStream, roomOverride?: Room | null) => {
    const screenTrack = stream.getVideoTracks()[0];
    if (!screenTrack) return;

    // Stop prior track cleanly if replacing
    if (screenStreamRef.current && screenStreamRef.current !== stream) {
      screenStreamRef.current.getTracks().forEach((t) => t.stop());
    }
    screenStreamRef.current = stream;
    const isLive = screenTrack.readyState === 'live';
    setScreenActive(isLive);
    onScreenShareStateChangeRef.current?.(isLive);

    screenTrack.onended = () => {
      if (unmountingRef.current) return;
      setScreenActive(false);
      onScreenShareStateChangeRef.current?.(false);
      const activeRoom = liveKitRoomRef.current;
      if (activeRoom) {
        void activeRoom.localParticipant.unpublishTrack(screenTrack, false).catch(() => undefined);
      }
      enqueueTelemetry({
        module: 'browser',
        eventType: 'screen_share_stopped',
        confidence: 1.0,
        severity: 'high',
        details: { reason: 'user_stopped_screen_share' },
      });
      toast.error('Entire Screen sharing stopped! Re-share your full screen to resume.');
      setWarningBanner('Screen sharing stopped. Share your Entire Screen to resume the exam.');
    };

    const targetRoom = roomOverride ?? liveKitRoomRef.current;
    if (targetRoom) {
      try {
        await targetRoom.localParticipant.publishTrack(screenTrack, {
          source: Track.Source.ScreenShare,
          name: 'screen-share',
        });
      } catch {
        // Non-blocking if LiveKit room not yet connected
      }
    }
  };

  useEffect(() => {
    if (initialScreenStream && initialScreenStream !== screenStreamRef.current) {
      void attachScreenStream(initialScreenStream);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [initialScreenStream]);

  const handleManualScreenShare = async () => {
    if (!navigator.mediaDevices?.getDisplayMedia) {
      toast.error('Screen sharing is not supported in this browser.');
      return;
    }
    try {
      const stream = await navigator.mediaDevices.getDisplayMedia({
        video: {
          displaySurface: 'monitor',
          frameRate: { ideal: 8, max: 12 },
        } as MediaTrackConstraints & { displaySurface?: string },
        audio: false,
      });
      const track = stream.getVideoTracks()[0];
      const surface = track?.getSettings?.().displaySurface;
      if (surface !== 'monitor') {
        stream.getTracks().forEach((t) => t.stop());
        enqueueTelemetry({
          module: 'browser',
          eventType: 'partial_screen_denied',
          confidence: 1.0,
          severity: 'medium',
          details: { surface: surface || 'unknown', reason: 'manual_reshare' },
        });
        toast.error("Only 'Entire Screen' sharing is permitted. Please select 'Entire Screen'.");
        return;
      }
      await attachScreenStream(stream);
      toast.success('Entire Screen sharing connected');
    } catch {
      enqueueTelemetry({
        module: 'browser',
        eventType: 'screen_share_denied',
        confidence: 1.0,
        severity: 'medium',
        details: { reason: 'manual_share_declined' },
      });
      toast.error('Entire Screen share request was cancelled.');
    }
  };

  // 1. Setup Webcam + Edge MediaPipe Vision + PCM16 WAV Speech Detection + LiveKit Publisher
  useEffect(() => {
    let cancelled = false;
    let mediaStream: MediaStream | null = null;
    let localTracks: LocalTrack[] = [];
    let frameTimer: number | null = null;
    let countdownTimer: number | null = null;
    let keyframeTimer: number | null = null;
    let audioCtx: AudioContext | null = null;
    let audioTimer: number | null = null;
    let wavFlushTimer: number | null = null;
    let processorNode: ScriptProcessorNode | null = null;
    let mediaRecorder: MediaRecorder | null = null;

    const handleFacePresenceSample = (faceCount: number) => {
      if (isPausedRef.current || isTerminatedRef.current || faceAutoSubmittedRef.current) {
        faceMissingSinceRef.current = null;
        setFaceCountdownSec(null);
        return;
      }
      if (faceCount >= 1) {
        faceMissingSinceRef.current = null;
        setFaceCountdownSec(null);
      } else {
        const now = Date.now();
        if (faceMissingSinceRef.current === null) {
          faceMissingSinceRef.current = now;
        }
        const elapsed = now - faceMissingSinceRef.current;
        if (elapsed > 5000 && now - lastFaceMissingAlertAtRef.current > 12_000) {
          lastFaceMissingAlertAtRef.current = now;
          enqueueTelemetry({
            module: 'computer_vision',
            eventType: 'face_not_visible',
            confidence: 0.95,
            severity: 'high',
            details: { source: 'face_presence_timer', missingMs: elapsed },
          });
        }
      }
    };

    const showAiDetectionsWarning = (detections: Array<{ eventType?: string; details?: Record<string, unknown> }>) => {
      if (!detections.length) return;
      const top = detections[0];
      const evType = String(top?.eventType || '');
      if (evType === 'face_mismatch') {
        const text = 'Identity warning: Your live face does not match your registered profile photo! This alert was sent to your instructor.';
        setWarningBanner(text);
        toast.error(text, { duration: 7000 });
      } else if (evType === 'keyword_match') {
        const rawKws = top?.details?.matchedKeywords;
        const kwText = Array.isArray(rawKws) && rawKws.length ? ` (${rawKws.join(', ')})` : '';
        const text = `Audio violation${kwText}: Speaking exam answers or keywords aloud is strictly prohibited.`;
        setWarningBanner(text);
        toast.error(text, { duration: 6000 });
      } else if (evType === 'suspicious_audio') {
        const text = 'Audio violation: Voice or loud background speech detected. Keep your room silent.';
        setWarningBanner(text);
        toast.error(text, { duration: 5000 });
      } else if (evType === 'prohibited_object' || evType === 'multiple_persons' || evType === 'face_spoof_detected') {
        const text = `Proctoring violation: ${evType.replace(/_/g, ' ')} detected.`;
        setWarningBanner(text);
        toast.error(text, { duration: 5000 });
      }
    };

    const setupMediaAndPipeline = async () => {
      try {
        mediaStream = await navigator.mediaDevices.getUserMedia({
          video: { width: { ideal: 640 }, height: { ideal: 480 }, facingMode: 'user' },
          audio: true,
        });
        if (cancelled) {
          mediaStream.getTracks().forEach((t) => t.stop());
          return;
        }
        setCameraActive(mediaStream.getVideoTracks().length > 0);
        setMicActive(mediaStream.getAudioTracks().length > 0);

        if (videoRef.current) {
          videoRef.current.srcObject = mediaStream;
          await videoRef.current.play().catch(() => undefined);
        }

        // Initialize MediaPipe WASM edge analyzer (non-blocking if offline)
        const analyzer = new EdgeProctorAnalyzer();
        analyzerRef.current = analyzer;
        const initRes = await analyzer.init();
        if (!cancelled) {
          edgeAiReadyRef.current = initRes.ready;
          setEdgeAiReady(initRes.ready);
        }

        // Send snapshot frame to AI server when socket is open
        const pushSnapshotToAi = (triggerType: string) => {
          const ws = aiWsRef.current;
          if (!ws || ws.readyState !== WebSocket.OPEN || !videoRef.current) return;
          if (videoRef.current.readyState < 2 || videoRef.current.videoWidth === 0) return;
          const dataUrl = captureVideoSnapshotDataUrl(videoRef.current, 640, 0.84);
          if (dataUrl) {
            ws.send(JSON.stringify({ type: 'frame', trigger: triggerType, image: dataUrl }));
          }
        };

        // Connect optional direct AI WebSocket if configured & reachable
        if (sessionInfo.aiWsUrl && /^wss?:\/\//i.test(sessionInfo.aiWsUrl)) {
          try {
            const wsUrl = `${sessionInfo.aiWsUrl.replace(/\/$/, '')}/${encodeURIComponent(sessionInfo.sessionUid)}?token=${encodeURIComponent(sessionInfo.proctorJwt)}`;
            const ws = new WebSocket(wsUrl);
            ws.onmessage = (ev) => {
              try {
                const msg = JSON.parse(String(ev.data || '{}'));
                if (msg.type === 'connected') {
                  window.setTimeout(() => pushSnapshotToAi('initial_check'), 400);
                  window.setTimeout(() => pushSnapshotToAi('initial_check'), 2000);
                } else if (msg.type === 'frame_ack') {
                  if (!edgeAiReadyRef.current && typeof msg.metadata?.faceCount === 'number') {
                    handleFacePresenceSample(msg.metadata.faceCount);
                  }
                  if (Array.isArray(msg.detections) && msg.detections.length > 0) {
                    showAiDetectionsWarning(msg.detections);
                  }
                } else if (msg.type === 'audio_ack') {
                  if (Array.isArray(msg.detections) && msg.detections.length > 0) {
                    showAiDetectionsWarning(msg.detections);
                  }
                }
              } catch {
                // Ignore malformed WS payloads
              }
            };
            ws.onerror = () => {
              // Fallback safely without disturbing exam
            };
            aiWsRef.current = ws;
          } catch {
            // Ignore AI WS errors; exam continues smoothly
          }
        }

        // Run MediaPipe frame check every ~750ms
        frameTimer = window.setInterval(() => {
          if (!videoRef.current || !analyzerRef.current) return;
          const { events: edgeEvents, faceCount, ready } = analyzerRef.current.analyzeFrameWithMeta(videoRef.current);
          if (ready) {
            handleFacePresenceSample(faceCount);
          }
          if (edgeEvents.length > 0) {
            edgeEvents.forEach((ev) => enqueueTelemetry(ev));
            if (edgeEvents.some((ev) => ev.severity === 'high' || ev.eventType === 'multiple_persons')) {
              pushSnapshotToAi(edgeEvents[0].eventType);
            }
          }
        }, 750);

        // Smooth 300ms timer drives >5s grace + 10s visible countdown -> auto-submit
        countdownTimer = window.setInterval(() => {
          if (isPausedRef.current || isTerminatedRef.current || faceAutoSubmittedRef.current) {
            return;
          }
          const missingSince = faceMissingSinceRef.current;
          if (missingSince === null) {
            setFaceCountdownSec((prev) => (prev !== null ? null : prev));
            return;
          }
          const elapsed = Date.now() - missingSince;
          if (elapsed <= 5000) {
            setFaceCountdownSec((prev) => (prev !== null ? null : prev));
            return;
          }
          const remainingMs = 15_000 - elapsed;
          if (remainingMs > 0) {
            setFaceCountdownSec(Math.max(1, Math.ceil(remainingMs / 1000)));
          } else {
            faceAutoSubmittedRef.current = true;
            setFaceCountdownSec(0);
            const autoSubmitEvent: TelemetryEventInput = {
              module: 'computer_vision',
              eventType: 'face_missing_auto_submit',
              confidence: 1.0,
              severity: 'high',
              details: { missingDurationMs: elapsed },
            };
            enqueueTelemetry(autoSubmitEvent);
            const flushBatch = telemetryQueueRef.current.splice(0, 20);
            void apiService.sendProctoringTelemetry(sessionInfo.sessionUid, flushBatch, false).catch(() => undefined);
            onAutoSubmitRef.current?.(
              'Your face was not visible for more than 15 seconds. The test has been automatically submitted.'
            );
          }
        }, 300);

        // Identity + object verification keyframes (every 12s when AI WS open, or 4s if Edge MediaPipe unavailable)
        const configuredMs = Math.min(20_000, Math.max(10_000, (sessionInfo.snapshotIntervalSec || 120) * 1000));
        const intervalMs = edgeAiReadyRef.current ? configuredMs : 4000;
        keyframeTimer = window.setInterval(() => {
          pushSnapshotToAi('periodic_keyframe');
        }, intervalMs);
        window.setTimeout(() => pushSnapshotToAi('initial_check'), 1500);

        // Client audio RMS speech gate + 16kHz PCM16 WAV capture for Whisper keyword detection
        if (mediaStream.getAudioTracks().length > 0) {
          try {
            const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
            audioCtx = new AudioCtx();
            if (audioCtx.state === 'suspended') {
              await audioCtx.resume().catch(() => undefined);
            }
            const source = audioCtx.createMediaStreamSource(mediaStream);
            const analyser = audioCtx.createAnalyser();
            analyser.fftSize = 512;
            source.connect(analyser);
            const samples = new Uint8Array(analyser.frequencyBinCount);
            let speechStreak = 0;
            let lastSpeechEmit = 0;

            audioTimer = window.setInterval(() => {
              analyser.getByteTimeDomainData(samples);
              let sumSq = 0;
              for (let i = 0; i < samples.length; i += 1) {
                const norm = (samples[i] - 128) / 128;
                sumSq += norm * norm;
              }
              const rms = Math.sqrt(sumSq / samples.length);
              if (rms > 0.03) {
                speechStreak += 1;
                if (speechStreak >= 2 && Date.now() - lastSpeechEmit > 12_000) {
                  lastSpeechEmit = Date.now();
                  speechStreak = 0;
                  if (!sessionInfo.allowReadingAloud) {
                    enqueueTelemetry({
                      module: 'audio',
                      eventType: 'speech_detected',
                      confidence: 0.8,
                      severity: 'low',
                      details: { source: 'client_vad_gate', rms: Number(rms.toFixed(3)) },
                    });
                  }
                }
              } else {
                speechStreak = Math.max(0, speechStreak - 1);
              }
            }, 400);

            // Capture standalone 16kHz mono RIFF WAV clips via ScriptProcessor ring buffer
            const pcmChunks: Float32Array[] = [];
            let bufferedSamples = 0;
            const maxBufferSamples = Math.floor(audioCtx.sampleRate * 3.5);
            const overlapSamples = Math.floor(audioCtx.sampleRate * 0.5);

            if (typeof audioCtx.createScriptProcessor === 'function') {
              processorNode = audioCtx.createScriptProcessor(4096, 1, 1);
              const silentGain = audioCtx.createGain();
              silentGain.gain.value = 0;
              processorNode.onaudioprocess = (ev) => {
                if (cancelled || isPausedRef.current || isTerminatedRef.current) return;
                const input = ev.inputBuffer.getChannelData(0);
                pcmChunks.push(new Float32Array(input));
                bufferedSamples += input.length;
                while (bufferedSamples > maxBufferSamples && pcmChunks.length > 1) {
                  const dropped = pcmChunks.shift();
                  if (dropped) bufferedSamples -= dropped.length;
                }
              };
              source.connect(processorNode);
              processorNode.connect(silentGain);
              silentGain.connect(audioCtx.destination);

              wavFlushTimer = window.setInterval(() => {
                const ws = aiWsRef.current;
                if (!ws || ws.readyState !== WebSocket.OPEN || !audioCtx || pcmChunks.length === 0) {
                  return;
                }
                const snapshot = pcmChunks.splice(0, pcmChunks.length);
                bufferedSamples = 0;
                // Keep ~0.5s overlap tail so words straddling the boundary are never split
                const tail = snapshot[snapshot.length - 1];
                if (tail && tail.length > 0) {
                  const keepLen = Math.min(tail.length, overlapSamples);
                  const overlapSlice = tail.slice(tail.length - keepLen);
                  pcmChunks.push(overlapSlice);
                  bufferedSamples = overlapSlice.length;
                }
                const wav = buildMonoWav16kDataUrl(snapshot, audioCtx.sampleRate);
                if (wav && ws.readyState === WebSocket.OPEN) {
                  ws.send(JSON.stringify({ type: 'audio_chunk', dataUrl: wav.dataUrl }));
                }
              }, 2400);
            } else if (typeof MediaRecorder !== 'undefined') {
              const audioOnly = new MediaStream(mediaStream.getAudioTracks());
              mediaRecorder = new MediaRecorder(audioOnly);
              mediaRecorder.ondataavailable = (ev) => {
                const ws = aiWsRef.current;
                if (ev.data && ev.data.size > 0 && ws && ws.readyState === WebSocket.OPEN) {
                  const reader = new FileReader();
                  reader.onloadend = () => {
                    if (typeof reader.result === 'string' && ws.readyState === WebSocket.OPEN) {
                      ws.send(JSON.stringify({ type: 'audio_chunk', dataUrl: reader.result }));
                    }
                  };
                  reader.readAsDataURL(ev.data);
                }
              };
              mediaRecorder.start(2500);
            }
          } catch {
            // Audio analyser optional; never block exam
          }
        }

        // Wire screen share track ended handler immediately even if LiveKit SFU is offline
        const initScrTrack = screenStreamRef.current?.getVideoTracks()?.[0];
        if (initScrTrack && initScrTrack.readyState === 'live') {
          void attachScreenStream(screenStreamRef.current!, null);
        }

        // Connect LiveKit SFU room and publish webcam + mic + screen tracks
        if (sessionInfo.liveKitUrl && sessionInfo.liveKitToken) {
          try {
            const room = new Room({ adaptiveStream: true, dynacast: true });
            liveKitRoomRef.current = room;
            await room.connect(sessionInfo.liveKitUrl, sessionInfo.liveKitToken);
            localTracks = await createLocalTracks({
              audio: true,
              video: { resolution: VideoPresets.h360.resolution, facingMode: 'user' },
            });
            for (const track of localTracks) {
              await room.localParticipant.publishTrack(track);
            }
            if (screenStreamRef.current && screenStreamRef.current.getVideoTracks()[0]?.readyState === 'live') {
              await attachScreenStream(screenStreamRef.current, room);
            }
            if (!cancelled) {
              setLiveKitConnected(true);
            }
          } catch {
            if (!cancelled) {
              setFallbackNotice('Live video SFU unavailable; local AI telemetry remains active');
            }
          }
        }
      } catch {
        if (!cancelled) {
          setFallbackNotice('Camera/Mic stream unavailable; behavioral telemetry active');
          enqueueTelemetry({
            module: 'computer_vision',
            eventType: 'face_not_visible',
            confidence: 0.9,
            severity: 'medium',
            details: { source: 'media_permission_denied' },
          });
        }
      }
    };

    void setupMediaAndPipeline();

    return () => {
      cancelled = true;
      unmountingRef.current = true;
      if (frameTimer !== null) window.clearInterval(frameTimer);
      if (countdownTimer !== null) window.clearInterval(countdownTimer);
      if (keyframeTimer !== null) window.clearInterval(keyframeTimer);
      if (audioTimer !== null) window.clearInterval(audioTimer);
      if (wavFlushTimer !== null) window.clearInterval(wavFlushTimer);
      try {
        processorNode?.disconnect();
      } catch {
        // Ignore
      }
      try {
        if (mediaRecorder && mediaRecorder.state !== 'inactive') {
          mediaRecorder.stop();
        }
      } catch {
        // Ignore
      }
      try {
        void audioCtx?.close();
      } catch {
        // Ignore
      }
      analyzerRef.current?.dispose();
      localTracks.forEach((t) => {
        try {
          t.stop();
        } catch {
          // Ignore
        }
      });
      try {
        void liveKitRoomRef.current?.disconnect();
      } catch {
        // Ignore
      }
      try {
        aiWsRef.current?.close();
      } catch {
        // Ignore
      }
      mediaStream?.getTracks().forEach((t) => t.stop());
      screenStreamRef.current?.getTracks().forEach((t) => t.stop());
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [sessionInfo.sessionUid]);

  // 2. Keystroke Z-Score Monitor
  useEffect(() => {
    const monitor = new KeystrokeMonitor((anomaly) => {
      enqueueTelemetry({
        module: 'behavioral',
        eventType: 'typing_anomaly',
        confidence: 0.85,
        severity: 'low',
        details: { ...anomaly },
      });
    });

    window.addEventListener('keydown', monitor.handleKeyDown);
    window.addEventListener('keyup', monitor.handleKeyUp);
    return () => {
      window.removeEventListener('keydown', monitor.handleKeyDown);
      window.removeEventListener('keyup', monitor.handleKeyUp);
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [sessionInfo.sessionUid]);

  // 3. Batch Telemetry Flusher (every 4s when queue non-empty) + 25s Heartbeat
  useEffect(() => {
    const flushTimer = window.setInterval(() => {
      if (telemetryQueueRef.current.length === 0) return;
      const batch = telemetryQueueRef.current.splice(0, 20);
      void apiService.sendProctoringTelemetry(sessionInfo.sessionUid, batch, false).catch(() => {
        // Never disrupt exam if telemetry request transiently fails
      });
    }, 4000);

    const heartbeatTimer = window.setInterval(() => {
      void apiService.sendProctoringTelemetry(sessionInfo.sessionUid, [], true).catch(() => undefined);
    }, 25000);

    return () => {
      window.clearInterval(flushTimer);
      window.clearInterval(heartbeatTimer);
    };
  }, [sessionInfo.sessionUid, telemetryQueueRef]);

  // 4. STOMP User Command Channel (/user/queue/proctor-commands)
  useEffect(() => {
    const cleanup = connectProctoringStomp({
      destination: '/user/queue/proctor-commands',
      onMessage: (raw) => {
        const msg = raw as StudentProctorCommand;
        if (!msg?.command) return;
        if (msg.command === 'AUTO_WARNING' || msg.command === 'WARN') {
          const text = msg.reason || 'Proctoring warning: Please keep your focus on the exam.';
          setWarningBanner(text);
          toast.error(text, { duration: 6000 });
        } else if (msg.command === 'PAUSE') {
          setPauseReason(msg.reason || 'Your exam was paused by the proctor for verification.');
          onPauseChange(true, msg.reason);
        } else if (msg.command === 'RESUME') {
          setPauseReason(null);
          onPauseChange(false);
          toast.success('Exam resumed by proctor');
        } else if (msg.command === 'TERMINATE') {
          setTerminateReason(msg.reason || 'Your session was terminated by a proctor.');
          onTerminate(msg.reason);
        }
      },
    });
    return cleanup;
  }, [onPauseChange, onTerminate]);

  return (
    <>
      {/* Dedicated Docked Proctoring Card (sits cleanly inside ExamInterface left sidebar) */}
      <div className="w-full bg-white border border-indigo-200 rounded-2xl shadow-lg p-3.5">
        <div className="flex items-center justify-between text-xs font-bold text-gray-800 mb-2 px-0.5">
          <span className="inline-flex items-center text-indigo-700">
            <Radio className="h-3.5 w-3.5 mr-1.5 text-red-500 animate-pulse" />
            Live Proctoring
          </span>
          <span className="text-[11px] font-semibold text-gray-500">
            {liveKitConnected ? 'WebRTC Live' : edgeAiReady ? 'Edge AI' : 'Active'}
          </span>
        </div>
        <div className="relative rounded-xl overflow-hidden bg-slate-900 aspect-video flex items-center justify-center">
          <video ref={videoRef} muted playsInline className="w-full h-full object-cover transform scale-x-[-1]" />
          {!cameraActive && (
            <span className="absolute text-xs text-white/80">Camera inactive</span>
          )}
          {faceCountdownSec !== null && faceCountdownSec > 0 && !isPaused && !isTerminated && (
            <div className="absolute inset-0 bg-red-900/75 flex flex-col items-center justify-center text-white text-center px-2">
              <span className="text-[11px] font-bold uppercase tracking-wider">Face Not Visible</span>
              <span className="text-xl font-extrabold">{faceCountdownSec}s</span>
            </div>
          )}
        </div>
        <div className="flex items-center justify-between mt-2 px-1 text-[11px] text-gray-600">
          <span className={`inline-flex items-center ${cameraActive ? 'text-emerald-700 font-medium' : 'text-red-600 font-semibold'}`}>
            <Camera className="h-3.5 w-3.5 mr-1" />
            {cameraActive ? 'Cam' : 'No Cam'}
          </span>
          <span className={`inline-flex items-center ${micActive ? 'text-emerald-700 font-medium' : 'text-red-600 font-semibold'}`}>
            <Mic className="h-3.5 w-3.5 mr-1" />
            {micActive ? 'Mic' : 'No Mic'}
          </span>
          <span className={`inline-flex items-center ${screenActive ? 'text-emerald-700 font-medium' : 'text-amber-700 font-semibold'}`}>
            <Monitor className="h-3.5 w-3.5 mr-1" />
            {screenActive ? 'Full Screen' : 'No Screen'}
          </span>
          <span title="Human-in-the-loop monitored" className="inline-flex items-center text-indigo-700">
            <ShieldCheck className="h-3.5 w-3.5" />
          </span>
        </div>
        {!screenActive && !requireScreenShare && (
          <button
            type="button"
            onClick={() => void handleManualScreenShare()}
            className="mt-2 w-full py-1.5 px-2.5 rounded-lg bg-indigo-600 hover:bg-indigo-700 text-white text-xs font-semibold inline-flex items-center justify-center gap-1.5 transition-colors"
          >
            <Monitor className="h-3.5 w-3.5" />
            Share Entire Screen
          </button>
        )}
        {fallbackNotice && (
          <div className="mt-1.5 px-1 text-[10px] text-amber-700 flex items-center">
            <WifiOff className="h-3 w-3 mr-1 shrink-0" />
            <span className="truncate" title={fallbackNotice}>{fallbackNotice}</span>
          </div>
        )}
      </div>

      {/* Urgent Face Not Visible 10-Second Recovery Countdown Warning */}
      {faceCountdownSec !== null && faceCountdownSec > 0 && !isPaused && !isTerminated && (
        <div
          className="fixed top-20 left-1/2 -translate-x-1/2 z-50 max-w-lg w-[94%] bg-red-600 text-white px-5 py-4 rounded-2xl shadow-2xl border-2 border-red-200 flex items-center justify-between gap-4"
          role="alert"
        >
          <div className="flex items-start space-x-3">
            <AlertTriangle className="h-6 w-6 text-yellow-300 shrink-0 mt-0.5" />
            <div>
              <p className="text-sm font-extrabold uppercase tracking-wide">
                Warning: Your Face Is Not Visible
              </p>
              <p className="text-xs text-red-50 mt-0.5">
                Position your face clearly inside the webcam frame immediately or your exam will auto-submit.
              </p>
            </div>
          </div>
          <div className="shrink-0 bg-white text-red-700 font-extrabold text-xl px-3.5 py-2 rounded-xl tabular-nums">
            {faceCountdownSec}s
          </div>
        </div>
      )}

      {/* Medium/High-Risk & AI Violation Warning Banner */}
      {warningBanner && faceCountdownSec === null && !isPaused && !isTerminated && (
        <div className="fixed top-20 left-1/2 -translate-x-1/2 z-40 max-w-xl w-[92%] bg-amber-50 border-2 border-amber-400 text-amber-950 px-4 py-3 rounded-xl shadow-lg flex items-center justify-between gap-3">
          <div className="flex items-center space-x-2 text-sm font-medium">
            <AlertTriangle className="h-5 w-5 text-amber-600 shrink-0" />
            <span>{warningBanner}</span>
          </div>
          <button
            onClick={() => setWarningBanner(null)}
            className="text-xs font-bold text-amber-800 hover:underline shrink-0"
          >
            Dismiss
          </button>
        </div>
      )}

      {/* Proctor Pause Overlay */}
      {isPaused && !isTerminated && (
        <div className="fixed inset-0 bg-slate-900/80 backdrop-blur-sm z-50 flex items-center justify-center p-4">
          <div className="bg-white rounded-2xl p-8 max-w-md w-full text-center shadow-2xl space-y-4">
            <PauseCircle className="h-14 w-14 text-blue-600 mx-auto" />
            <h2 className="text-2xl font-bold text-gray-900">Exam Paused by Proctor</h2>
            <p className="text-sm text-gray-600">
              {pauseReason || 'Your timer is paused while the proctor performs a quick review. Please wait in front of your camera.'}
            </p>
          </div>
        </div>
      )}

      {/* Proctor Terminated Overlay */}
      {isTerminated && (
        <div className="fixed inset-0 bg-slate-900/90 backdrop-blur-sm z-50 flex items-center justify-center p-4">
          <div className="bg-white rounded-2xl p-8 max-w-md w-full text-center shadow-2xl space-y-4">
            <Ban className="h-14 w-14 text-red-600 mx-auto" />
            <h2 className="text-2xl font-bold text-gray-900">Session Terminated</h2>
            <p className="text-sm text-gray-600">
              {terminateReason || 'Your exam was terminated by the proctor and submitted. You may submit an appeal from your results page.'}
            </p>
          </div>
        </div>
      )}
    </>
  );
};

export default StudentProctoringPanel;
