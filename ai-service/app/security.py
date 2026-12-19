import hmac

from fastapi import Header, HTTPException, status

from app.settings import settings


async def require_service_key(
    x_internal_service_key: str | None = Header(default=None),
) -> None:
    if not x_internal_service_key or not hmac.compare_digest(
        x_internal_service_key, settings.service_key
    ):
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Internal service authentication failed.",
        )
