import asyncio
import logging
import time
from collections import deque
from dataclasses import dataclass, field
from typing import Any, Deque, Dict, List, Optional, Tuple

import httpx

from app.storage import EvidenceStorage

logger = logging.getLogger("proctoring-ai.fusion")

_ALL_TRACKED_FRAME_EVENTS = (
    "face_not_visible",
    "multiple_persons",
    "face_mismatch",
    "face_spoof_detected",
    "prohibited_object",
)


@dataclass
class SessionContext:
    session_uid: str
    reference_embedding: Optional[List[float]] = None
    embedding_loaded: bool = False
    allow_reading_aloud: bool = False
    windows: Dict[str, Deque[int]] = field(default_factory=dict)
    last_emitted_at: Dict[str, float] = field(default_factory=dict)


class SessionFusionCoordinator:
    """
    Applies temporal 3-of-5 smoothing + cooldown deduplication per session, uploads evidence JPEG snapshots,
    fetches enrolled 512-d face embeddings from Spring Boot internal endpoint, and dispatches alerts back.
    """

    def __init__(
        self,
        spring_event_url: str,
        spring_embedding_url_template: str,
        internal_secret: str,
        storage: EvidenceStorage,
        window_size: int = 5,
        trigger_count: int = 3,
        cooldown_seconds: float = 25.0,
        http_client: Optional[httpx.AsyncClient] = None,
    ) -> None:
        self.spring_event_url = spring_event_url
        self.spring_embedding_url_template = spring_embedding_url_template
        self.internal_secret = internal_secret
        self.storage = storage
        self.window_size = max(3, window_size)
        self.trigger_count = max(2, trigger_count)
        self.cooldown_seconds = max(1.0, cooldown_seconds)
        self._http = http_client or httpx.AsyncClient(timeout=6.0)
        self._owns_http = http_client is None
        self._sessions: Dict[str, SessionContext] = {}
        self._embedding_locks: Dict[str, asyncio.Lock] = {}

    async def close(self) -> None:
        if self._owns_http:
            await self._http.aclose()

    def get_or_create_session(self, session_uid: str) -> SessionContext:
        ctx = self._sessions.get(session_uid)
        if ctx is None:
            ctx = SessionContext(session_uid=session_uid)
            self._sessions[session_uid] = ctx
            self._embedding_locks[session_uid] = asyncio.Lock()
        return ctx

    def release_session(self, session_uid: str) -> None:
        self._sessions.pop(session_uid, None)
        self._embedding_locks.pop(session_uid, None)

    async def ensure_reference_embedding(self, session_uid: str) -> Optional[List[float]]:
        ctx = self.get_or_create_session(session_uid)
        if ctx.embedding_loaded:
            return ctx.reference_embedding
        lock = self._embedding_locks.setdefault(session_uid, asyncio.Lock())
        async with lock:
            if ctx.embedding_loaded:
                return ctx.reference_embedding
            if not self.internal_secret or not self.spring_embedding_url_template:
                ctx.embedding_loaded = True
                return None

            url = self.spring_embedding_url_template.replace("{session_uid}", session_uid)
            try:
                resp = await self._http.get(url, headers={"X-Proctor-Internal-Secret": self.internal_secret})
                if resp.status_code == 200:
                    data = resp.json()
                    vec = data.get("embedding")
                    if isinstance(vec, list) and len(vec) >= 64:
                        ctx.reference_embedding = [float(x) for x in vec]
                    ctx.allow_reading_aloud = bool(data.get("allowReadingAloud", False))
                    ctx.embedding_loaded = True
                    return ctx.reference_embedding
            except Exception as exc:
                logger.debug("Could not fetch reference embedding for %s: %s", session_uid, exc)
            return None

    def evaluate_temporal_frame_detections(
        self,
        session_uid: str,
        raw_detections: List[Dict[str, Any]],
        trigger: str = "periodic_keyframe",
        now: Optional[float] = None,
    ) -> List[Dict[str, Any]]:
        """Updates 3-of-5 sliding windows for frame detections and returns detections ready to emit."""
        ctx = self.get_or_create_session(session_uid)
        ts = now if now is not None else time.monotonic()
        detected_by_type = {d["eventType"]: d for d in raw_detections}
        ready: List[Dict[str, Any]] = []

        # Track both known vision categories and any extra types present
        tracked_types = set(_ALL_TRACKED_FRAME_EVENTS) | set(detected_by_type.keys())
        for ev_type in tracked_types:
            win = ctx.windows.get(ev_type)
            if win is None:
                win = deque(maxlen=self.window_size)
                ctx.windows[ev_type] = win

            det = detected_by_type.get(ev_type)
            win.append(1 if det is not None else 0)
            if det is None:
                continue

            # Critical single-frame fast-track: identity mismatch (any time), face spoof, or high-confidence prohibited object
            fast_track = (
                ev_type == "face_mismatch"
                or (ev_type == "prohibited_object" and float(det.get("confidence", 0.0)) >= 0.72)
                or ev_type == "face_spoof_detected"
            )
            hits = sum(win)
            if not fast_track and hits < self.trigger_count:
                continue

            last_ts = ctx.last_emitted_at.get(ev_type, -1e9)
            if ts - last_ts < self.cooldown_seconds:
                continue

            ctx.last_emitted_at[ev_type] = ts
            enriched = dict(det)
            enriched_details = dict(det.get("details") or {})
            enriched_details["temporalHits"] = f"{hits}/{len(win)}"
            enriched["details"] = enriched_details
            ready.append(enriched)

        return ready

    def can_emit_audio_event(self, session_uid: str, event_type: str, now: Optional[float] = None) -> bool:
        ctx = self.get_or_create_session(session_uid)
        ts = now if now is not None else time.monotonic()
        last_ts = ctx.last_emitted_at.get(event_type, -1e9)
        cooldown = min(10.0, self.cooldown_seconds) if event_type in ("keyword_match", "suspicious_audio") else self.cooldown_seconds
        if ts - last_ts < cooldown:
            return False
        ctx.last_emitted_at[event_type] = ts
        return True

    async def publish_detections(
        self,
        session_uid: str,
        detections: List[Dict[str, Any]],
        evidence_jpeg_bytes: Optional[bytes] = None,
    ) -> Tuple[List[Dict[str, Any]], Optional[str]]:
        if not detections:
            return [], None

        evidence_url: Optional[str] = None
        if evidence_jpeg_bytes:
            top_event = detections[0].get("eventType", "alert")
            evidence_url = self.storage.save_jpeg(session_uid, top_event, evidence_jpeg_bytes)

        published: List[Dict[str, Any]] = []
        if not self.internal_secret or not self.spring_event_url:
            return detections, evidence_url

        for det in detections:
            payload = {
                "sessionUid": session_uid,
                "module": det.get("module", "computer_vision"),
                "eventType": det.get("eventType"),
                "confidence": det.get("confidence", 0.85),
                "severity": det.get("severity", "medium"),
                "evidenceUrl": evidence_url,
                "thumbnailUrl": evidence_url,
                "details": det.get("details") or {},
            }
            try:
                resp = await self._http.post(
                    self.spring_event_url,
                    json=payload,
                    headers={"X-Proctor-Internal-Secret": self.internal_secret},
                )
                if resp.status_code < 300:
                    published.append(payload)
                else:
                    logger.warning("Spring internal event webhook returned %s: %s", resp.status_code, resp.text[:200])
            except Exception as exc:
                logger.warning("Failed pushing internal event for session %s: %s", session_uid, exc)

        return published, evidence_url
