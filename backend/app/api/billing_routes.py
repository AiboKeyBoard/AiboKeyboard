from typing import Annotated

from fastapi import APIRouter, Depends, Request, Response
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.auth_routes import get_me
from app.schemas.auth import MeResponse
from app.schemas.billing import PubSubPushBody, VerifyPurchaseRequest
from app.schemas.translation import ErrorResponse
from app.security.auth import AuthContext, get_current_user, get_session
from app.security.rate_limit import enforce_rate_limit
from app.services.billing_service import BillingService

billing_api = APIRouter(prefix="/api/v1/billing", tags=["billing"])

_ERRORS = {
    400: {"model": ErrorResponse},
    401: {"model": ErrorResponse},
    409: {"model": ErrorResponse},
    503: {"model": ErrorResponse},
}


def _billing(request: Request) -> BillingService:
    return request.app.state.billing_service


@billing_api.post("/google/verify", response_model=MeResponse, responses=_ERRORS)
async def verify_google_purchase(
    body: VerifyPurchaseRequest,
    request: Request,
    auth: Annotated[AuthContext, Depends(get_current_user)],
    session: Annotated[AsyncSession, Depends(get_session)],
) -> MeResponse:
    await enforce_rate_limit(request)
    await _billing(request).verify_and_link(session, auth.user, body.purchase_token, body.product_id)
    # Reload auth user plan after update
    from sqlalchemy import select
    from app.db.models import User

    user = await session.scalar(select(User).where(User.id == auth.user.id))
    if user is not None:
        auth.user = user
    return await get_me(request, auth, session)


@billing_api.post("/google/rtdn", status_code=204, responses=_ERRORS)
async def google_rtdn(
    body: PubSubPushBody,
    request: Request,
    session: Annotated[AsyncSession, Depends(get_session)],
) -> Response:
    await enforce_rate_limit(request)
    service = _billing(request)
    await service.verify_pubsub_oidc(request.headers.get("Authorization"))
    payload = service.decode_pubsub_message(body.model_dump())
    notification = payload.get("subscriptionNotification") or {}
    purchase_token = notification.get("purchaseToken") or payload.get("purchaseToken")
    product_id = notification.get("subscriptionId") or payload.get("subscriptionId")
    notification_type = notification.get("notificationType")
    if purchase_token:
        await service.apply_rtdn(
            session,
            purchase_token,
            product_id,
            notification_type=int(notification_type) if notification_type is not None else None,
        )
    return Response(status_code=204)
