import logging
import os
import re
import uuid
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Optional

logger = logging.getLogger("proctoring-ai.storage")

_SAFE_SEGMENT = re.compile(r"[^A-Za-z0-9._-]")


def _sanitize_segment(value: str, fallback: str = "item") -> str:
    cleaned = _SAFE_SEGMENT.sub("_", value or "").strip("._")
    return cleaned[:96] if cleaned else fallback


class EvidenceStorage:
    """Stores triggered high-risk JPEG evidence frames to Azure Blob Storage or local disk fallback."""

    def __init__(
        self,
        azure_connection_string: str,
        container_name: str,
        local_dir: str,
        public_base_url: str = "",
    ) -> None:
        self.azure_connection_string = azure_connection_string.strip()
        self.container_name = container_name.strip() or "proctoring-evidence"
        self.local_dir = Path(local_dir)
        self.public_base_url = public_base_url.strip().rstrip("/")
        self._blob_service_client = None
        self._container_ready = False

        if not self.azure_connection_string:
            self.local_dir.mkdir(parents=True, exist_ok=True)

    def _ensure_azure_container(self):
        if self._blob_service_client is None:
            from azure.storage.blob import BlobServiceClient

            self._blob_service_client = BlobServiceClient.from_connection_string(self.azure_connection_string)
        if not self._container_ready:
            container_client = self._blob_service_client.get_container_client(self.container_name)
            try:
                container_client.create_container()
            except Exception:
                # Container already exists or managed externally
                pass
            self._container_ready = True
        return self._blob_service_client

    def save_jpeg(self, session_uid: str, event_type: str, image_bytes: bytes) -> Optional[str]:
        if not image_bytes:
            return None

        safe_session = _sanitize_segment(session_uid, "session")
        safe_event = _sanitize_segment(event_type, "event")
        stamp = datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%SZ")
        filename = f"{stamp}_{safe_event}_{uuid.uuid4().hex[:8]}.jpg"

        if self.azure_connection_string:
            try:
                from azure.storage.blob import BlobSasPermissions, ContentSettings, generate_blob_sas

                service = self._ensure_azure_container()
                blob_name = f"{safe_session}/{filename}"
                blob_client = service.get_blob_client(container=self.container_name, blob=blob_name)
                blob_client.upload_blob(
                    image_bytes,
                    overwrite=True,
                    content_settings=ContentSettings(content_type="image/jpeg"),
                )
                account_key = getattr(service.credential, "account_key", None)
                if account_key:
                    sas = generate_blob_sas(
                        account_name=service.account_name,
                        container_name=self.container_name,
                        blob_name=blob_name,
                        account_key=account_key,
                        permission=BlobSasPermissions(read=True),
                        expiry=datetime.now(timezone.utc) + timedelta(days=7),
                    )
                    return f"{blob_client.url}?{sas}"
                return blob_client.url
            except Exception as exc:
                logger.warning("Azure Blob upload failed; falling back to local evidence dir: %s", exc)

        target_dir = self.local_dir / safe_session
        target_dir.mkdir(parents=True, exist_ok=True)
        target_path = target_dir / filename
        target_path.write_bytes(image_bytes)
        rel_path = f"/evidence/{safe_session}/{filename}"
        return f"{self.public_base_url}{rel_path}" if self.public_base_url else rel_path

    def resolve_local_file(self, session_uid: str, filename: str) -> Optional[Path]:
        safe_session = _sanitize_segment(session_uid, "")
        safe_file = _sanitize_segment(filename, "")
        if not safe_session or not safe_file:
            return None
        candidate = (self.local_dir / safe_session / safe_file).resolve()
        root = self.local_dir.resolve()
        if not str(candidate).startswith(str(root) + os.sep) or not candidate.is_file():
            return None
        return candidate
