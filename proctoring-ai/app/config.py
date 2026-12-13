import os
from dataclasses import dataclass, field
from typing import List


def _parse_bool(value: str, default: bool = False) -> bool:
    if value is None:
        return default
    return value.strip().lower() in ("1", "true", "yes", "on")


def _parse_csv(value: str, default: List[str]) -> List[str]:
    if not value:
        return list(default)
    return [item.strip() for item in value.split(",") if item.strip()]


@dataclass
class Settings:
    port: int = int(os.getenv("PORT", "8090"))
    jwt_secret: str = os.getenv("JWT_SECRET", "").strip()
    internal_secret: str = os.getenv("PROCTOR_INTERNAL_SECRET", "").strip()
    spring_internal_event_url: str = os.getenv(
        "SPRING_INTERNAL_EVENT_URL",
        "http://localhost:8080/api/proctoring/internal/events",
    ).strip()
    spring_embedding_url_template: str = os.getenv(
        "SPRING_INTERNAL_EMBEDDING_URL_TEMPLATE",
        "http://localhost:8080/api/proctoring/internal/sessions/{session_uid}/embedding",
    ).strip()
    public_base_url: str = os.getenv("PUBLIC_BASE_URL", "").strip().rstrip("/")
    azure_storage_connection_string: str = os.getenv("AZURE_STORAGE_CONNECTION_STRING", "").strip()
    azure_storage_container: str = os.getenv("AZURE_STORAGE_CONTAINER", "proctoring-evidence").strip()
    evidence_dir: str = os.getenv("EVIDENCE_DIR", os.path.join(os.getcwd(), "evidence_store")).strip()
    cors_allowed_origins: List[str] = field(
        default_factory=lambda: _parse_csv(
            os.getenv("CORS_ALLOWED_ORIGINS", ""),
            ["http://localhost:5173", "http://localhost:3000", "https://examwizards.abhijeetrane.me"],
        )
    )

    # Pre-trained model & threshold settings sized for Azure Basic B2 (2 vCPU, 3.5 GB RAM)
    enable_vision_models: bool = _parse_bool(os.getenv("ENABLE_VISION_MODELS", "true"), True)
    enable_audio_models: bool = _parse_bool(os.getenv("ENABLE_AUDIO_MODELS", "true"), True)
    face_model_name: str = os.getenv("FACE_MODEL_NAME", "buffalo_s").strip()
    face_match_threshold: float = float(os.getenv("FACE_MATCH_THRESHOLD", "0.42"))
    spoof_threshold: float = float(os.getenv("SPOOF_THRESHOLD", "0.45"))
    minifasnet_onnx_path: str = os.getenv("MINIFASNET_ONNX_PATH", "").strip()
    yolo_model_name: str = os.getenv("YOLO_MODEL_NAME", "yolov8n.pt").strip()
    yolo_conf_threshold: float = float(os.getenv("YOLO_CONF_THRESHOLD", "0.45"))
    whisper_model_size: str = os.getenv("WHISPER_MODEL_SIZE", "tiny.en").strip()
    whisper_compute_type: str = os.getenv("WHISPER_COMPUTE_TYPE", "int8").strip()
    cpu_threads: int = max(1, int(os.getenv("ORT_INTRA_OP_NUM_THREADS", os.getenv("OMP_NUM_THREADS", "2"))))

    proctor_keywords: List[str] = field(
        default_factory=lambda: _parse_csv(
            os.getenv("PROCTOR_KEYWORDS", ""),
            [
                "answer",
                "answers",
                "answer is",
                "option",
                "option a",
                "option b",
                "option c",
                "option d",
                "correct answer",
                "chatgpt",
                "google",
                "gemini",
                "alexa",
                "siri",
                "search",
                "tell me",
                "what is the",
                "which one",
            ],
        )
    )

    temporal_window_size: int = max(3, int(os.getenv("TEMPORAL_WINDOW_SIZE", "5")))
    temporal_trigger_count: int = max(2, int(os.getenv("TEMPORAL_TRIGGER_COUNT", "3")))
    event_cooldown_seconds: float = float(os.getenv("EVENT_COOLDOWN_SECONDS", "25.0"))


def load_settings() -> Settings:
    return Settings()
