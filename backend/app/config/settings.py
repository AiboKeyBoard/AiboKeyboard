from functools import lru_cache
from typing import Annotated, Literal

from pydantic import Field, SecretStr, field_validator, model_validator
from pydantic_settings import BaseSettings, NoDecode, SettingsConfigDict

ProviderName = Literal["gemini", "deepseek", "openrouter", "mock"]


_DEFAULT_JWT_SECRET = "dev-only-jwt-secret-key-change-me-32b"
_DEFAULT_TOKEN_ENC_KEY = "dev-only-fernet-key-please-change!!"


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", env_file_encoding="utf-8", extra="ignore")

    app_env: Literal["development", "test", "production"] = "development"
    log_level: str = "INFO"

    translation_providers: Annotated[list[ProviderName], NoDecode] = Field(
        default_factory=lambda: ["gemini", "deepseek", "openrouter"]
    )

    gemini_api_key: SecretStr | None = None
    gemini_base_url: str = "https://generativelanguage.googleapis.com/v1beta/openai/"
    gemini_model: str = "gemini-3.5-flash-lite"
    # OpenAI-compat reasoning knob; empty disables the field. Prefer low latency for chat translation.
    gemini_reasoning_effort: Literal["", "minimal", "low", "medium", "high"] = "minimal"

    deepseek_api_key: SecretStr | None = None
    deepseek_base_url: str = "https://api.deepseek.com"
    deepseek_model: str = "deepseek-flash"
    deepseek_thinking: Literal["enabled", "disabled"] = "disabled"

    openrouter_api_key: SecretStr | None = None
    openrouter_base_url: str = "https://openrouter.ai/api/v1"
    openrouter_model: str = ""
    openrouter_app_url: str = ""
    openrouter_app_title: str = "AIbokey"

    provider_timeout_seconds: float = Field(default=20.0, gt=0, le=120)
    provider_max_retries: int = Field(default=2, ge=0, le=5)
    provider_max_concurrency: int = Field(default=8, ge=1, le=64)
    retry_base_delay_seconds: float = Field(default=0.5, ge=0)

    max_text_chars: int = Field(default=2000, ge=1, le=10000)
    max_output_tokens: int = Field(default=1024, ge=16, le=8192)
    max_screen_segments: int = Field(default=50, ge=1, le=500)
    max_screen_total_chars: int = Field(default=8000, ge=1, le=50000)
    max_segment_chars: int = Field(default=1000, ge=1, le=10000)
    screen_batch_size: int = Field(default=20, ge=1, le=100)
    max_body_bytes: int = Field(default=65536, ge=1024)

    rate_limit_per_minute: int = Field(default=30, ge=1)
    trust_proxy_headers: bool = False

    cors_allow_origins: Annotated[list[str], NoDecode] = Field(default_factory=list)

    # Auth / database / billing
    database_url: str = "sqlite+aiosqlite:///:memory:"
    jwt_secret_key: SecretStr = SecretStr(_DEFAULT_JWT_SECRET)
    jwt_access_token_minutes: int = Field(default=15, ge=1, le=120)
    jwt_issuer: str = "aibokey-api"
    jwt_audience: str = "aibokey-app"
    refresh_token_days: int = Field(default=30, ge=1, le=90)
    google_web_client_id: str = ""
    # Server-issued nonce bound into the Google ID token. Always required when APP_ENV=production.
    google_nonce_ttl_seconds: int = Field(default=300, ge=30, le=900)
    google_play_package_name: str = "com.aibokey.keyboard"
    google_play_service_account_json: SecretStr | None = None
    token_encryption_key: SecretStr = SecretStr(_DEFAULT_TOKEN_ENC_KEY)
    pubsub_verification_audience: str = ""
    pubsub_service_account_email: str = ""
    # Reject purchases that Google Play does not tie to the signed-in account (obfuscatedExternalAccountId).
    # Set to false only if you sell subscriptions outside the in-app flow (promo codes, Play Store resubscribe).
    require_purchase_account_binding: bool = True
    # How long after the billing period ends an "active" subscription is trusted before re-checking Google Play.
    subscription_stale_grace_hours: int = Field(default=24, ge=0, le=168)
    # After this long without a successful re-check, the subscription stops granting Plus.
    subscription_stale_cutoff_hours: int = Field(default=72, ge=1, le=720)

    free_daily_chat_quota: int = Field(default=10, ge=0)
    free_monthly_screen_quota: int = Field(default=0, ge=0)
    plus_monthly_chat_quota: int = Field(default=1000, ge=0)
    plus_monthly_screen_quota: int = Field(default=30, ge=0)
    plus_product_id: str = "aibokey_plus"

    @field_validator("translation_providers", mode="before")
    @classmethod
    def _split_csv(cls, value: object) -> object:
        if isinstance(value, str):
            return [item.strip().lower() for item in value.split(",") if item.strip()]
        return value

    @field_validator("cors_allow_origins", mode="before")
    @classmethod
    def _split_origins(cls, value: object) -> object:
        if isinstance(value, str):
            return [item.strip() for item in value.split(",") if item.strip()]
        return value

    @model_validator(mode="after")
    def _forbid_mock_in_production(self) -> "Settings":
        if self.app_env == "production" and "mock" in self.translation_providers:
            raise ValueError("The mock translation provider must not be enabled when APP_ENV=production")
        return self

    @model_validator(mode="after")
    def _production_secrets(self) -> "Settings":
        if self.app_env != "production":
            return self
        secret = self.jwt_secret_key.get_secret_value()
        if len(secret.encode("utf-8")) < 32 or secret == _DEFAULT_JWT_SECRET:
            raise ValueError("JWT_SECRET_KEY must be a non-default secret of at least 32 bytes when APP_ENV=production")
        enc_key = self.token_encryption_key.get_secret_value()
        if len(enc_key.encode("utf-8")) < 32 or enc_key == _DEFAULT_TOKEN_ENC_KEY:
            raise ValueError(
                "TOKEN_ENCRYPTION_KEY must be a non-default secret of at least 32 bytes when APP_ENV=production"
            )
        if not self.database_url or self.database_url.startswith("sqlite"):
            raise ValueError("DATABASE_URL must be a PostgreSQL URL when APP_ENV=production")
        if "ssl" not in self.database_url.lower() and "sslmode" not in self.database_url.lower():
            # Prefer explicit sslmode; also accept postgresql+asyncpg URLs with ?ssl=require
            raise ValueError("DATABASE_URL must enable SSL (e.g. sslmode=require) when APP_ENV=production")
        if not self.google_web_client_id.strip():
            raise ValueError("GOOGLE_WEB_CLIENT_ID is required when APP_ENV=production")
        if not self.google_play_package_name.strip():
            raise ValueError("GOOGLE_PLAY_PACKAGE_NAME is required when APP_ENV=production")
        return self


@lru_cache
def get_settings() -> Settings:
    return Settings()
