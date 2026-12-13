import hmac
from typing import Any, Dict, Optional

import jwt


def verify_internal_secret(header_secret: Optional[str], configured_secret: str) -> bool:
    if not configured_secret or not header_secret:
        return False
    return hmac.compare_digest(header_secret.strip(), configured_secret.strip())


def verify_proctor_ws_token(
    token: Optional[str],
    expected_session_uid: str,
    jwt_secret: str,
) -> Dict[str, Any]:
    if not jwt_secret or len(jwt_secret.encode("utf-8")) < 32:
        raise ValueError("Server JWT_SECRET is not configured with at least 32 bytes")
    if not token or not token.strip():
        raise ValueError("Missing proctor JWT token")

    payload = jwt.decode(
        token.strip(),
        jwt_secret.encode("utf-8"),
        algorithms=["HS256", "HS384", "HS512"],
        options={"require": ["exp", "sub"]},
    )

    if payload.get("scope") != "proctor_ai_ingest":
        raise ValueError("Invalid token scope for proctoring ingestion")

    token_session_uid = str(payload.get("sessionUid") or payload.get("sub") or "").strip()
    if not token_session_uid or token_session_uid != expected_session_uid:
        raise ValueError("Token sessionUid mismatch")

    return payload
