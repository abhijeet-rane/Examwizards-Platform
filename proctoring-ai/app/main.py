import asyncio
import json
import logging
from contextlib import asynccontextmanager
from typing import Any, Dict, Optional

from fastapi import FastAPI, Header, HTTPException, Query, WebSocket, WebSocketDisconnect
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import FileResponse
from pydantic import BaseModel

from app.auth import verify_internal_secret, verify_proctor_ws_token
from app.config import Settings, load_settings
from app.fusion import SessionFusionCoordinator
from app.pipelines.audio import AudioPipeline
from app.pipelines.vision import VisionPipeline, decode_base64_payload
from app.storage import EvidenceStorage

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s %(levelname)s %(name)s - %(message)s",
)
logger = logging.getLogger("proctoring-ai")


class ExtractEmbeddingRequest(BaseModel):
    imageBase64: str


def create_app(custom_settings: Optional[Settings] = None) -> FastAPI:
    cfg = custom_settings or load_settings()

    storage = EvidenceStorage(
        azure_connection_string=cfg.azure_storage_connection_string,
        container_name=cfg.azure_storage_container,
        local_dir=cfg.evidence_dir,
        public_base_url=cfg.public_base_url,
    )
    vision = VisionPipeline(
        enabled=cfg.enable_vision_models,
        face_model_name=cfg.face_model_name,
        face_match_threshold=cfg.face_match_threshold,
        spoof_threshold=cfg.spoof_threshold,
        minifasnet_onnx_path=cfg.minifasnet_onnx_path,
        yolo_model_name=cfg.yolo_model_name,
        yolo_conf_threshold=cfg.yolo_conf_threshold,
        cpu_threads=cfg.cpu_threads,
    )
    audio = AudioPipeline(
        enabled=cfg.enable_audio_models,
        whisper_model_size=cfg.whisper_model_size,
        whisper_compute_type=cfg.whisper_compute_type,
        cpu_threads=cfg.cpu_threads,
        keywords=cfg.proctor_keywords,
    )
    fusion = SessionFusionCoordinator(
        spring_event_url=cfg.spring_internal_event_url,
        spring_embedding_url_template=cfg.spring_embedding_url_template,
        internal_secret=cfg.internal_secret,
        storage=storage,
        window_size=cfg.temporal_window_size,
        trigger_count=cfg.temporal_trigger_count,
        cooldown_seconds=cfg.event_cooldown_seconds,
    )

    @asynccontextmanager
    async def lifespan(_app: FastAPI):
        if cfg.enable_vision_models:
            asyncio.create_task(asyncio.to_thread(vision._ensure_face_app))
        yield
        await fusion.close()

    app = FastAPI(title="ExamWizards AI Proctoring Engine", version="1.0.0", lifespan=lifespan)
    app.add_middleware(
        CORSMiddleware,
        allow_origins=cfg.cors_allowed_origins,
        allow_credentials=True,
        allow_methods=["*"],
        allow_headers=["*"],
    )

    app.state.settings = cfg
    app.state.storage = storage
    app.state.vision = vision
    app.state.audio = audio
    app.state.fusion = fusion

    @app.get("/health")
    async def health() -> Dict[str, Any]:
        return {
            "status": "UP",
            "service": "proctoring-ai",
            "visionEnabled": cfg.enable_vision_models,
            "visionLoaded": vision.is_face_ready,
            "visionError": vision.face_error,
            "audioEnabled": cfg.enable_audio_models,
            "faceModel": cfg.face_model_name,
            "whisperModel": cfg.whisper_model_size,
        }

    @app.post("/internal/extract-embedding")
    async def extract_embedding(
        req: ExtractEmbeddingRequest,
        x_proctor_internal_secret: Optional[str] = Header(default=None),
    ) -> Dict[str, Any]:
        if not verify_internal_secret(x_proctor_internal_secret, cfg.internal_secret):
            raise HTTPException(status_code=403, detail="Invalid internal proctor secret")

        try:
            image_bytes = decode_base64_payload(req.imageBase64)
        except Exception:
            raise HTTPException(status_code=400, detail="Invalid base64 image payload")

        result = await asyncio.to_thread(vision.extract_embedding, image_bytes)
        if not result.get("available"):
            raise HTTPException(status_code=503, detail=result.get("message") or "Face extraction model unavailable")
        if not result.get("detected"):
            raise HTTPException(status_code=400, detail=result.get("message") or "No clear face detected in frame")
        return result

    @app.get("/evidence/{session_uid}/{filename}")
    async def get_local_evidence(session_uid: str, filename: str):
        resolved = storage.resolve_local_file(session_uid, filename)
        if resolved is None:
            raise HTTPException(status_code=404, detail="Evidence file not found")
        return FileResponse(resolved, media_type="image/jpeg")

    @app.websocket("/ws/proctor/{session_uid}")
    async def proctor_stream_ws(
        websocket: WebSocket,
        session_uid: str,
        token: Optional[str] = Query(default=None),
    ):
        try:
            verify_proctor_ws_token(token, session_uid, cfg.jwt_secret)
        except Exception as exc:
            logger.warning("Rejected proctoring WS for session %s: %s", session_uid, exc)
            await websocket.close(code=1008, reason="Unauthorized proctoring stream")
            return

        await websocket.accept()
        session_ctx = fusion.get_or_create_session(session_uid)
        await fusion.ensure_reference_embedding(session_uid)

        try:
            await websocket.send_json({"type": "connected", "sessionUid": session_uid})
            while True:
                raw_text = await websocket.receive_text()
                try:
                    msg = json.loads(raw_text)
                except Exception:
                    continue

                msg_type = str(msg.get("type") or "").strip().lower()
                if msg_type == "frame":
                    image_data = str(msg.get("image") or "")
                    trigger = str(msg.get("trigger") or "periodic_keyframe")
                    if not image_data:
                        continue
                    try:
                        image_bytes = decode_base64_payload(image_data)
                    except Exception:
                        continue

                    analysis = await asyncio.to_thread(
                        vision.analyze_frame,
                        image_bytes,
                        session_ctx.reference_embedding,
                    )
                    ready = fusion.evaluate_temporal_frame_detections(
                        session_uid,
                        analysis.get("detections", []),
                        trigger=trigger,
                    )
                    if ready:
                        await fusion.publish_detections(session_uid, ready, evidence_jpeg_bytes=image_bytes)
                    await websocket.send_json(
                        {
                            "type": "frame_ack",
                            "trigger": trigger,
                            "emittedCount": len(ready),
                            "detections": ready,
                            "metadata": analysis.get("metadata", {}),
                        }
                    )

                elif msg_type == "audio_chunk":
                    data_url = str(msg.get("dataUrl") or "")
                    if not data_url:
                        continue
                    try:
                        audio_bytes = decode_base64_payload(data_url)
                    except Exception:
                        continue

                    audio_res = await asyncio.to_thread(
                        audio.analyze_audio_bytes,
                        audio_bytes,
                        session_ctx.allow_reading_aloud,
                    )
                    filtered = [
                        d
                        for d in audio_res.get("detections", [])
                        if fusion.can_emit_audio_event(session_uid, d["eventType"])
                    ]
                    if filtered:
                        await fusion.publish_detections(session_uid, filtered)
                    await websocket.send_json(
                        {
                            "type": "audio_ack",
                            "rms": audio_res.get("rms", 0.0),
                            "emittedCount": len(filtered),
                            "detections": filtered,
                            "transcript": audio_res.get("transcript", ""),
                        }
                    )
        except WebSocketDisconnect:
            pass
        except Exception as exc:
            logger.warning("Proctor WS loop error for session %s: %s", session_uid, exc)
        finally:
            fusion.release_session(session_uid)

    return app


app = create_app()
