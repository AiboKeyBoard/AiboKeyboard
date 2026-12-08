from typing import Any

from pydantic import BaseModel, ConfigDict, Field, field_validator


class _Strict(BaseModel):
    model_config = ConfigDict(extra="forbid")


class VerifyPurchaseRequest(_Strict):
    purchase_token: str = Field(min_length=8, max_length=4096, pattern=r"^[A-Za-z0-9._\-:]+$")
    product_id: str = Field(min_length=1, max_length=128, pattern=r"^[A-Za-z0-9._\-]+$")

    @field_validator("purchase_token", "product_id")
    @classmethod
    def _reject_path_traversal(cls, value: str) -> str:
        if ".." in value:
            raise ValueError("must not contain path traversal segments")
        return value


class PubSubPushBody(BaseModel):
    message: dict[str, Any] | None = None
    subscription: str | None = None
