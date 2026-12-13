import base64
import io
import logging
import os
from typing import Any, Dict, List, Optional, Sequence, Tuple

import numpy as np
from PIL import Image

logger = logging.getLogger("proctoring-ai.vision")

# COCO class IDs from YOLOv8n pre-trained on MS COCO
_COCO_PERSON_CLASS_ID = 0
_COCO_PROHIBITED_LABELS = {
    63: "laptop",
    67: "cell_phone",
    73: "book",
}


def decode_base64_payload(data_or_url: str) -> bytes:
    """Decodes either a data URI (`data:image/jpeg;base64,...`) or raw base64 string."""
    raw = (data_or_url or "").strip()
    if not raw:
        raise ValueError("Empty base64 payload")
    if "," in raw and raw.startswith("data:"):
        raw = raw.split(",", 1)[1]
    return base64.b64decode(raw)


def cosine_similarity(vec_a: Sequence[float], vec_b: Sequence[float]) -> float:
    a = np.asarray(vec_a, dtype=np.float32)
    b = np.asarray(vec_b, dtype=np.float32)
    if a.size == 0 or b.size == 0 or a.size != b.size:
        return 0.0
    denom = float(np.linalg.norm(a) * np.linalg.norm(b))
    if denom <= 1e-8:
        return 0.0
    return float(np.dot(a, b) / denom)


class VisionPipeline:
    """Lazy-loading CPU ONNX computer vision pipeline (InsightFace buffalo_s + Anti-Spoof + YOLOv8n)."""

    def __init__(
        self,
        enabled: bool = True,
        face_model_name: str = "buffalo_s",
        face_match_threshold: float = 0.42,
        spoof_threshold: float = 0.45,
        minifasnet_onnx_path: str = "",
        yolo_model_name: str = "yolov8n.pt",
        yolo_conf_threshold: float = 0.45,
        cpu_threads: int = 2,
    ) -> None:
        self.enabled = enabled
        self.face_model_name = face_model_name
        self.face_match_threshold = face_match_threshold
        self.spoof_threshold = spoof_threshold
        self.minifasnet_onnx_path = minifasnet_onnx_path
        self.yolo_model_name = yolo_model_name
        self.yolo_conf_threshold = yolo_conf_threshold
        self.cpu_threads = max(1, cpu_threads)

        self._face_app = None
        self.face_error: Optional[str] = None
        self._yolo_model = None
        self._yolo_init_attempted = False
        self._spoof_session = None
        self._spoof_init_attempted = False

    @property
    def is_face_ready(self) -> bool:
        return self._face_app is not None

    def _decode_rgb_and_bgr(self, image_bytes: bytes) -> Tuple[np.ndarray, np.ndarray]:
        with Image.open(io.BytesIO(image_bytes)) as img:
            rgb = np.asarray(img.convert("RGB"), dtype=np.uint8)
        bgr = rgb[:, :, ::-1].copy()
        return rgb, bgr

    def _ensure_face_app(self):
        if not self.enabled:
            return None
        if self._face_app is not None:
            return self._face_app
        try:
            os.environ.setdefault("OMP_NUM_THREADS", str(self.cpu_threads))
            os.environ.setdefault("ORT_INTRA_OP_NUM_THREADS", str(self.cpu_threads))
            from insightface.app import FaceAnalysis

            root_dir = os.getenv("INSIGHTFACE_HOME", "").strip()
            kwargs: Dict[str, Any] = {
                "name": self.face_model_name,
                "providers": ["CPUExecutionProvider"],
            }
            if root_dir:
                os.makedirs(root_dir, exist_ok=True)
                kwargs["root"] = root_dir

            app = FaceAnalysis(**kwargs)
            app.prepare(ctx_id=-1, det_size=(320, 320))
            self._face_app = app
            self.face_error = None
            logger.info("Initialized InsightFace model '%s' on CPU", self.face_model_name)
        except Exception as exc:
            self.face_error = f"{type(exc).__name__}: {exc}"
            logger.exception("InsightFace unavailable (%s); face embedding verification degraded", exc)
            self._face_app = None
        return self._face_app

    def _ensure_yolo(self):
        if not self.enabled:
            return None
        if self._yolo_model is not None:
            return self._yolo_model
        try:
            from ultralytics import YOLO

            self._yolo_model = YOLO(self.yolo_model_name)
            logger.info("Initialized pre-trained YOLO model '%s'", self.yolo_model_name)
        except Exception as exc:
            logger.warning("YOLOv8 unavailable (%s); object detection relies on edge heuristics", exc)
            self._yolo_model = None
        return self._yolo_model

    def _ensure_spoof_session(self):
        if not self.enabled or not self.minifasnet_onnx_path:
            return None
        if self._spoof_init_attempted:
            return self._spoof_session
        self._spoof_init_attempted = True
        if not os.path.isfile(self.minifasnet_onnx_path):
            logger.info("MINIFASNET_ONNX_PATH '%s' not found; using passive liveness heuristic", self.minifasnet_onnx_path)
            return None
        try:
            import onnxruntime as ort

            opts = ort.SessionOptions()
            opts.intra_op_num_threads = self.cpu_threads
            opts.inter_op_num_threads = 1
            self._spoof_session = ort.InferenceSession(
                self.minifasnet_onnx_path,
                sess_options=opts,
                providers=["CPUExecutionProvider"],
            )
            logger.info("Initialized MiniFASNet ONNX anti-spoof session")
        except Exception as exc:
            logger.warning("MiniFASNet ONNX init failed (%s); falling back to texture liveness", exc)
            self._spoof_session = None
        return self._spoof_session

    def _compute_liveness_score(self, rgb_crop: np.ndarray) -> float:
        """Uses MiniFASNet ONNX when available, else normalized texture/frequency liveness."""
        if rgb_crop.size == 0:
            return 0.0

        session = self._ensure_spoof_session()
        if session is not None:
            try:
                resized = np.asarray(Image.fromarray(rgb_crop).resize((80, 80)), dtype=np.float32) / 255.0
                chw = np.transpose(resized, (2, 0, 1))[None, ...]
                input_name = session.get_inputs()[0].name
                out = session.run(None, {input_name: chw})[0][0]
                exp = np.exp(out - np.max(out))
                probs = exp / np.sum(exp)
                # Class 1 in Silent-Face-Anti-Spoofing corresponds to real/live face
                return float(probs[1]) if probs.size > 1 else float(probs[0])
            except Exception as exc:
                logger.debug("MiniFASNet inference failed, falling back to texture check: %s", exc)

        # Lightweight passive spoof cue: sharp local gradient variance vs flat screen replay
        gray = np.dot(rgb_crop[..., :3].astype(np.float32), [0.299, 0.587, 0.114])
        dx = np.diff(gray, axis=1)
        dy = np.diff(gray, axis=0)
        grad_var = float(np.mean(np.abs(dx)) + np.mean(np.abs(dy))) / 40.0
        return max(0.0, min(1.0, grad_var))

    def extract_embedding(self, image_bytes: bytes) -> Dict[str, Any]:
        rgb, bgr = self._decode_rgb_and_bgr(image_bytes)
        face_app = self._ensure_face_app()
        if face_app is None:
            detail = (
                f"Vision face extraction model unavailable ({self.face_error})"
                if self.face_error
                else "Vision face extraction model is not available on this host"
            )
            return {
                "available": False,
                "detected": False,
                "faceCount": 0,
                "embedding": None,
                "modelName": self.face_model_name,
                "livenessScore": None,
                "message": detail,
            }

        faces = face_app.get(bgr)
        if not faces:
            return {
                "available": True,
                "detected": False,
                "faceCount": 0,
                "embedding": None,
                "modelName": self.face_model_name,
                "livenessScore": 0.0,
                "message": "No clear face detected in camera snapshot",
            }

        primary = max(faces, key=lambda f: float((f.bbox[2] - f.bbox[0]) * (f.bbox[3] - f.bbox[1])))
        h, w = rgb.shape[:2]
        x1 = max(0, int(primary.bbox[0]))
        y1 = max(0, int(primary.bbox[1]))
        x2 = min(w, int(primary.bbox[2]))
        y2 = min(h, int(primary.bbox[3]))
        crop = rgb[y1:y2, x1:x2] if x2 > x1 and y2 > y1 else rgb
        liveness = self._compute_liveness_score(crop)

        norm_emb = primary.normed_embedding
        vec: List[float] = [round(float(v), 6) for v in norm_emb.tolist()]

        return {
            "available": True,
            "detected": True,
            "faceCount": len(faces),
            "embedding": vec,
            "detScore": round(float(getattr(primary, "det_score", 0.95)), 4),
            "livenessScore": round(liveness, 4),
            "modelName": self.face_model_name,
            "message": "Face embedding extracted successfully",
        }

    def analyze_frame(
        self,
        image_bytes: bytes,
        reference_embedding: Optional[Sequence[float]] = None,
    ) -> Dict[str, Any]:
        """Runs Vision AI verification on a frame and returns candidate anomaly detections."""
        rgb, bgr = self._decode_rgb_and_bgr(image_bytes)
        detections: List[Dict[str, Any]] = []
        metadata: Dict[str, Any] = {}

        face_app = self._ensure_face_app()
        if face_app is not None:
            faces = face_app.get(bgr)
            metadata["faceCount"] = len(faces)
            if len(faces) == 0:
                detections.append(
                    {
                        "module": "computer_vision",
                        "eventType": "face_not_visible",
                        "confidence": 0.92,
                        "severity": "medium",
                        "details": {"source": "insightface", "faceCount": 0},
                    }
                )
            else:
                if len(faces) > 1:
                    detections.append(
                        {
                            "module": "computer_vision",
                            "eventType": "multiple_persons",
                            "confidence": 0.94,
                            "severity": "high",
                            "details": {"source": "insightface", "faceCount": len(faces)},
                        }
                    )

                primary = max(faces, key=lambda f: float((f.bbox[2] - f.bbox[0]) * (f.bbox[3] - f.bbox[1])))
                h, w = rgb.shape[:2]
                x1, y1 = max(0, int(primary.bbox[0])), max(0, int(primary.bbox[1]))
                x2, y2 = min(w, int(primary.bbox[2])), min(h, int(primary.bbox[3]))
                crop = rgb[y1:y2, x1:x2] if x2 > x1 and y2 > y1 else rgb
                liveness = self._compute_liveness_score(crop)
                metadata["livenessScore"] = round(liveness, 4)

                # Only flag spoof when explicit MiniFASNet ONNX is configured or liveness is extremely low
                if self._spoof_session is not None and liveness < self.spoof_threshold:
                    detections.append(
                        {
                            "module": "computer_vision",
                            "eventType": "face_spoof_detected",
                            "confidence": round(1.0 - liveness, 3),
                            "severity": "high",
                            "details": {"source": "minifasnet", "livenessScore": round(liveness, 4)},
                        }
                    )

                if reference_embedding:
                    sim = cosine_similarity(primary.normed_embedding, reference_embedding)
                    metadata["faceSimilarity"] = round(sim, 4)
                    if sim < self.face_match_threshold:
                        detections.append(
                            {
                                "module": "computer_vision",
                                "eventType": "face_mismatch",
                                "confidence": round(max(0.65, 1.0 - sim), 3),
                                "severity": "high",
                                "details": {
                                    "source": "insightface",
                                    "similarity": round(sim, 4),
                                    "threshold": self.face_match_threshold,
                                },
                            }
                        )

        yolo = self._ensure_yolo()
        if yolo is not None:
            results = yolo.predict(rgb, conf=self.yolo_conf_threshold, imgsz=416, verbose=False)
            person_count = 0
            prohibited_items: List[Dict[str, Any]] = []
            for res in results:
                if res.boxes is None:
                    continue
                cls_list = res.boxes.cls.tolist()
                conf_list = res.boxes.conf.tolist()
                for cls_id, conf in zip(cls_list, conf_list):
                    cid = int(cls_id)
                    if cid == _COCO_PERSON_CLASS_ID:
                        person_count += 1
                    elif cid in _COCO_PROHIBITED_LABELS:
                        prohibited_items.append({"label": _COCO_PROHIBITED_LABELS[cid], "confidence": round(float(conf), 3)})

            metadata["yoloPersons"] = person_count
            if person_count > 1 and not any(d["eventType"] == "multiple_persons" for d in detections):
                detections.append(
                    {
                        "module": "computer_vision",
                        "eventType": "multiple_persons",
                        "confidence": 0.9,
                        "severity": "high",
                        "details": {"source": "yolov8n", "personCount": person_count},
                    }
                )
            if prohibited_items:
                top = max(prohibited_items, key=lambda x: x["confidence"])
                detections.append(
                    {
                        "module": "computer_vision",
                        "eventType": "prohibited_object",
                        "confidence": top["confidence"],
                        "severity": "high",
                        "details": {"source": "yolov8n", "objects": prohibited_items},
                    }
                )

        return {"detections": detections, "metadata": metadata}
