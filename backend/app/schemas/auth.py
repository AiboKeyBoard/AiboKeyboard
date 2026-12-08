from typing import Literal

from pydantic import BaseModel, ConfigDict, Field


class _Strict(BaseModel):
    model_config = ConfigDict(extra="forbid")


class GoogleAuthRequest(_Strict):
    id_token: str = Field(min_length=10, max_length=8192)
    # Value from POST /auth/nonce that the app passed to Google Sign-In. Required in production.
    nonce: str | None = Field(default=None, min_length=16, max_length=256)


class GoogleNonceResponse(BaseModel):
    nonce: str
    expires_in: int


class RefreshRequest(_Strict):
    refresh_token: str = Field(min_length=10, max_length=512)


class AuthTokensResponse(BaseModel):
    access_token: str
    refresh_token: str
    token_type: Literal["Bearer"] = "Bearer"
    expires_in: int


class QuotaBucket(BaseModel):
    limit: int
    used: int
    remaining: int
    period_key: str
    resets_at: str


class SubscriptionInfo(BaseModel):
    status: str | None = None
    product_id: str | None = None
    base_plan_id: str | None = None
    current_period_end: str | None = None
    auto_renewing: bool | None = None


class MeResponse(BaseModel):
    user_id: str
    email: str
    obfuscated_account_id: str
    plan: Literal["free", "plus"]
    subscription: SubscriptionInfo | None = None
    quota: dict[str, QuotaBucket]


class DeleteAccountResponse(BaseModel):
    deleted: bool = True
