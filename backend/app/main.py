import asyncio
import logging
from contextlib import asynccontextmanager, suppress

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from app.api.auth_routes import auth_api
from app.api.billing_routes import billing_api
from app.api.routes import api, health
from app.config.settings import Settings, get_settings
from app.db.session import create_engine, create_session_factory, init_db
from app.errors import install_error_handlers
from app.providers.registry import ProviderChain, build_provider_chain
from app.security.logging import configure_logging
from app.security.middleware import BodySizeLimitMiddleware, RequestContextMiddleware
from app.security.rate_limit import PostgresRateLimiter, TokenBucketRateLimiter
from app.services.auth_service import AuthService
from app.services.billing_service import BillingService
from app.services.quota_service import QuotaService
from app.services.translation_service import TranslationService

logger = logging.getLogger("aibokey.app")

_UNSET = object()
_QUOTA_PRUNE_INTERVAL_SECONDS = 6 * 60 * 60


def create_app(settings: Settings | None = None, chain: ProviderChain | None | object = _UNSET) -> FastAPI:
    settings = settings or get_settings()
    configure_logging(settings.log_level)
    provider_chain = build_provider_chain(settings) if chain is _UNSET else chain
    engine = create_engine(settings)
    session_factory = create_session_factory(engine)

    async def prune_quota_ledger_forever() -> None:
        # Own session, so housekeeping can never disturb a request's transaction.
        while True:
            try:
                async with session_factory() as session:
                    await app.state.quota_service.prune_expired(session)
            except Exception:  # noqa: BLE001 - retried on the next round
                logger.warning("quota_ledger_prune_failed")
            await asyncio.sleep(_QUOTA_PRUNE_INTERVAL_SECONDS)

    @asynccontextmanager
    async def lifespan(app: FastAPI):
        await init_db(engine)
        prune_task = asyncio.create_task(prune_quota_ledger_forever())
        yield
        prune_task.cancel()
        with suppress(asyncio.CancelledError):
            await prune_task
        if provider_chain is not None:
            await provider_chain.aclose()
        await engine.dispose()

    is_prod = settings.app_env == "production"
    app = FastAPI(
        title="AIbokey Translation API",
        version="1.0.0",
        description="Translation backend for the AIbokey keyboard. Request text is never logged or stored.",
        lifespan=lifespan,
        docs_url=None if is_prod else "/docs",
        redoc_url=None if is_prod else "/redoc",
    )
    app.state.settings = settings
    app.state.engine = engine
    app.state.session_factory = session_factory
    # Prefer DB-backed limiter so multi-replica Azure Container Apps share windows.
    if settings.database_url.startswith("sqlite") and settings.app_env == "test":
        app.state.rate_limiter = TokenBucketRateLimiter(settings.rate_limit_per_minute)
    else:
        app.state.rate_limiter = PostgresRateLimiter(
            session_factory,
            settings.rate_limit_per_minute,
            use_postgres=settings.database_url.startswith("postgresql"),
        )
    app.state.translation_service = TranslationService(provider_chain, settings)
    app.state.auth_service = AuthService(settings)
    app.state.billing_service = BillingService(settings)
    app.state.quota_service = QuotaService(settings, app.state.billing_service)

    install_error_handlers(app)
    if settings.cors_allow_origins:
        app.add_middleware(
            CORSMiddleware,
            allow_origins=settings.cors_allow_origins,
            allow_methods=["GET", "POST", "DELETE"],
            allow_headers=["Content-Type", "Authorization"],
        )
    app.add_middleware(BodySizeLimitMiddleware, max_bytes=settings.max_body_bytes)
    app.add_middleware(RequestContextMiddleware)

    app.include_router(health)
    app.include_router(api)
    app.include_router(auth_api)
    app.include_router(billing_api)
    return app
