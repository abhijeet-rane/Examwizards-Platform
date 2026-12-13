import asyncio
import base64
import io
import json
import time
import wave
from types import SimpleNamespace
from unittest.mock import patch

import httpx
import jwt
import numpy as np
import pytest
from fastapi.testclient import TestClient
from PIL import Image

from app.config import Settings
from app.fusion import SessionFusionCoordinator
from app.main import create_app
from app.pipelines.audio import AudioPipeline, detect_keywords
from app.pipelines.vision import cosine_similarity
from app.storage import EvidenceStorage

TEST_JWT_SECRET = "examwizards-test-proctoring-secret-key-min-32-bytes"
TEST_INTERNAL_SECRET = "test-proctor-internal-secret"


def _make_jpeg_data_url(width: int = 64, height: int = 64) -> str:
    img = Image.new("RGB", (width, height), color=(24, 96, 180))
    buf = io.BytesIO()
    img.save(buf, format="JPEG")
    encoded = base64.b64encode(buf.getvalue()).decode("ascii")
    return f"data:image/jpeg;base64,{encoded}"


def _make_wav_data_url(amplitude: int = 12000, duration_sec: float = 0.4, rate: int = 16000) -> str:
    n_samples = int(rate * duration_sec)
    t = np.linspace(0, duration_sec, n_samples, endpoint=False)
    tone = (amplitude * np.sin(2 * np.pi * 440.0 * t)).astype(np.int16)
    buf = io.BytesIO()
    with wave.open(buf, "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(rate)
        wf.writeframes(tone.tobytes())
    encoded = base64.b64encode(buf.getvalue()).decode("ascii")
    return f"data:audio/wav;base64,{encoded}"


def _sign_proctor_jwt(session_uid: str, scope: str = "proctor_ai_ingest", exp_offset_sec: int = 600) -> str:
    now = int(time.time())
    payload = {
        "sub": session_uid,
        "sessionUid": session_uid,
        "scope": scope,
        "examId": 42,
        "studentId": 7,
        "iat": now,
        "exp": now + exp_offset_sec,
    }
    return jwt.encode(payload, TEST_JWT_SECRET.encode("utf-8"), algorithm="HS256")


def test_cosine_similarity_and_keyword_matching():
    assert cosine_similarity([1.0, 0.0, 0.0], [1.0, 0.0, 0.0]) == pytest.approx(1.0)
    assert cosine_similarity([1.0, 0.0], [0.0, 1.0]) == pytest.approx(0.0)
    assert cosine_similarity([0.0, 0.0], [1.0, 0.0]) == 0.0

    matched = detect_keywords(
        "Hey tell me what is the answer for question two on ChatGPT",
        ["answer", "chatgpt", "google"],
    )
    assert set(matched) == {"answer", "chatgpt"}
    assert "answer" in detect_keywords("Answer is D", Settings().proctor_keywords)
    assert detect_keywords("Everything looks clean", ["answer", "chatgpt"]) == []


def test_temporal_three_of_five_smoothing_and_cooldown(tmp_path):
    storage = EvidenceStorage("", "c", str(tmp_path))
    fusion = SessionFusionCoordinator(
        spring_event_url="http://spring.local/api/proctoring/internal/events",
        spring_embedding_url_template="",
        internal_secret=TEST_INTERNAL_SECRET,
        storage=storage,
        window_size=5,
        trigger_count=3,
        cooldown_seconds=20.0,
    )

    blip = [{"module": "computer_vision", "eventType": "face_not_visible", "confidence": 0.9, "severity": "medium"}]
    # Single & second blip should not trigger yet
    assert fusion.evaluate_temporal_frame_detections("s1", blip, now=100.0) == []
    assert fusion.evaluate_temporal_frame_detections("s1", blip, now=102.0) == []
    # Clean frame keeps window under 3-of-5
    assert fusion.evaluate_temporal_frame_detections("s1", [], now=104.0) == []
    # 3rd hit within window of 5 fires!
    ready = fusion.evaluate_temporal_frame_detections("s1", blip, now=106.0)
    assert len(ready) == 1
    assert ready[0]["eventType"] == "face_not_visible"
    assert ready[0]["details"]["temporalHits"] == "3/4"

    # Inside cooldown (< 20s) should suppress repeat emission
    assert fusion.evaluate_temporal_frame_detections("s1", blip, now=115.0) == []
    # After cooldown expires, re-emits
    ready_after = fusion.evaluate_temporal_frame_detections("s1", blip, now=127.0)
    assert len(ready_after) == 1

    # Initial AND mid-exam identity mismatch both fast-track without waiting 3 frames
    mismatch = [{"module": "computer_vision", "eventType": "face_mismatch", "confidence": 0.88, "severity": "high"}]
    fast = fusion.evaluate_temporal_frame_detections("s2", mismatch, trigger="initial_check", now=200.0)
    assert len(fast) == 1
    assert fast[0]["eventType"] == "face_mismatch"

    fast_mid = fusion.evaluate_temporal_frame_detections("s3", mismatch, trigger="periodic_keyframe", now=210.0)
    assert len(fast_mid) == 1
    assert fast_mid[0]["eventType"] == "face_mismatch"


def test_health_and_internal_extract_embedding_security(tmp_path):
    cfg = Settings(
        jwt_secret=TEST_JWT_SECRET,
        internal_secret=TEST_INTERNAL_SECRET,
        evidence_dir=str(tmp_path),
        enable_vision_models=False,
        enable_audio_models=False,
    )
    app = create_app(cfg)
    client = TestClient(app)

    health = client.get("/health")
    assert health.status_code == 200
    assert health.json()["status"] == "UP"

    img_data = _make_jpeg_data_url()
    # Unauthorized without internal secret
    unauth = client.post("/internal/extract-embedding", json={"imageBase64": img_data})
    assert unauth.status_code == 403

    # Authorized call with mocked InsightFace output
    fake_vec = [0.05] * 512
    with patch.object(
        app.state.vision,
        "extract_embedding",
        return_value={
            "available": True,
            "detected": True,
            "faceCount": 1,
            "embedding": fake_vec,
            "modelName": "buffalo_s",
            "livenessScore": 0.91,
        },
    ):
        ok = client.post(
            "/internal/extract-embedding",
            json={"imageBase64": img_data},
            headers={"X-Proctor-Internal-Secret": TEST_INTERNAL_SECRET},
        )
        assert ok.status_code == 200
        body = ok.json()
        assert body["detected"] is True
        assert len(body["embedding"]) == 512


def test_websocket_jwt_guard_evidence_and_spring_webhook(tmp_path):
    received_webhooks = []

    def handler(request: httpx.Request) -> httpx.Response:
        if request.method == "GET" and "/embedding" in str(request.url):
            assert request.headers.get("X-Proctor-Internal-Secret") == TEST_INTERNAL_SECRET
            return httpx.Response(
                200,
                json={"enrolled": True, "embedding": [0.1] * 512, "allowReadingAloud": False},
            )
        if request.method == "POST" and "/internal/events" in str(request.url):
            assert request.headers.get("X-Proctor-Internal-Secret") == TEST_INTERNAL_SECRET
            received_webhooks.append(json.loads(request.content.decode("utf-8")))
            return httpx.Response(200, json={"accepted": True})
        return httpx.Response(404)

    cfg = Settings(
        jwt_secret=TEST_JWT_SECRET,
        internal_secret=TEST_INTERNAL_SECRET,
        spring_internal_event_url="http://spring.test/api/proctoring/internal/events",
        spring_embedding_url_template="http://spring.test/api/proctoring/internal/sessions/{session_uid}/embedding",
        evidence_dir=str(tmp_path),
        enable_vision_models=False,
        enable_audio_models=False,
    )
    app = create_app(cfg)
    app.state.fusion._http = httpx.AsyncClient(transport=httpx.MockTransport(handler))

    client = TestClient(app)
    session_uid = "sess_demo_1234"

    # Reject wrong session / missing token / wrong scope
    with pytest.raises(Exception):
        with client.websocket_connect(f"/ws/proctor/{session_uid}"):
            pass

    wrong_scope_token = _sign_proctor_jwt(session_uid, scope="wrong_scope")
    with pytest.raises(Exception):
        with client.websocket_connect(f"/ws/proctor/{session_uid}?token={wrong_scope_token}"):
            pass

    valid_token = _sign_proctor_jwt(session_uid)
    img_data = _make_jpeg_data_url()

    with patch.object(
        app.state.vision,
        "analyze_frame",
        return_value={
            "detections": [
                {
                    "module": "computer_vision",
                    "eventType": "prohibited_object",
                    "confidence": 0.91,
                    "severity": "high",
                    "details": {"source": "yolov8n", "objects": [{"label": "cell_phone", "confidence": 0.91}]},
                }
            ],
            "metadata": {"faceCount": 1, "yoloPersons": 1},
        },
    ), patch.object(
        app.state.audio,
        "analyze_audio_bytes",
        return_value={
            "detections": [
                {
                    "module": "audio",
                    "eventType": "keyword_match",
                    "confidence": 0.88,
                    "severity": "medium",
                    "details": {"matchedKeywords": ["answer"]},
                }
            ],
            "rms": 0.14,
            "transcript": "tell me the answer",
        },
    ):
        with client.websocket_connect(f"/ws/proctor/{session_uid}?token={valid_token}") as ws:
            welcome = ws.receive_json()
            assert welcome["type"] == "connected"

            ws.send_json({"type": "frame", "trigger": "periodic_keyframe", "image": img_data})
            frame_ack = ws.receive_json()
            assert frame_ack["type"] == "frame_ack"
            assert frame_ack["emittedCount"] == 1
            assert frame_ack["detections"][0]["eventType"] == "prohibited_object"

            ws.send_json({"type": "audio_chunk", "dataUrl": _make_wav_data_url()})
            audio_ack = ws.receive_json()
            assert audio_ack["type"] == "audio_ack"
            assert audio_ack["emittedCount"] == 1
            assert audio_ack["detections"][0]["eventType"] == "keyword_match"
            assert audio_ack["transcript"] == "tell me the answer"

    assert len(received_webhooks) == 2
    assert received_webhooks[0]["eventType"] == "prohibited_object"
    evidence_url = received_webhooks[0]["evidenceUrl"]
    assert evidence_url.startswith(f"/evidence/{session_uid}/")

    ev_resp = client.get(evidence_url)
    assert ev_resp.status_code == 200
    assert ev_resp.headers["content-type"].startswith("image/jpeg")

    assert received_webhooks[1]["eventType"] == "keyword_match"


def test_audio_pipeline_silero_vad_gate_and_whisper_mock():
    pipeline = AudioPipeline(enabled=True, keywords=["answer", "chatgpt"])
    silent_wav = base64.b64decode(_make_wav_data_url(amplitude=20).split(",", 1)[1])
    silent_res = pipeline.analyze_audio_bytes(silent_wav)
    assert silent_res["detections"] == []

    quiet_wav = base64.b64decode(_make_wav_data_url(amplitude=600).split(",", 1)[1])
    loud_wav = base64.b64decode(_make_wav_data_url(amplitude=15000).split(",", 1)[1])
    fake_whisper = SimpleNamespace(
        transcribe=lambda *args, **kwargs: ([SimpleNamespace(text="Please check ChatGPT for the answer is D")], None)
    )
    with patch.object(pipeline, "_ensure_whisper", return_value=fake_whisper):
        quiet_res = pipeline.analyze_audio_bytes(quiet_wav, allow_reading_aloud=False)
        assert len(quiet_res["detections"]) == 1
        assert quiet_res["detections"][0]["eventType"] == "keyword_match"
        speech_res = pipeline.analyze_audio_bytes(loud_wav, allow_reading_aloud=False)
        assert len(speech_res["detections"]) == 1
        assert speech_res["detections"][0]["eventType"] == "keyword_match"
        assert set(speech_res["detections"][0]["details"]["matchedKeywords"]) == {"answer", "chatgpt"}
