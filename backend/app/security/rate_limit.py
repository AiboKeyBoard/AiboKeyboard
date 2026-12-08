import asyncio
import ipaddress
import math
import time

from fastapi import Request
from sqlalchemy import delete, select, text
from sqlalchemy.ext.asyncio import AsyncSession, async_sessionmaker

from app.db.models import RateLimitWindow
from app.errors import ApiError


class TokenBucketRateLimiter:
    """In-memory per-client token bucket used when no database session factory is available."""

    def __init__(self, per_minute: int, max_clients: int = 10_000, clock=time.monotonic):
        self.capacity = float(per_minute)
        self.refill_per_second = per_minute / 60.0
        self.max_clients = max_clients
        self._clock = clock
        self._buckets: dict[str, tuple[float, float]] = {}
        self._lock = asyncio.Lock()

    async def acquire(self, key: str, cost: float = 1.0) -> float | None:
        async with self._lock:
            now = self._clock()
            tokens, updated = self._buckets.get(key, (self.capacity, now))
            tokens = min(self.capacity, tokens + (now - updated) * self.refill_per_second)
            cost = min(cost, self.capacity)
            if tokens >= cost:
                self._buckets[key] = (tokens - cost, now)
                self._evict_if_needed()
                return None
            self._buckets[key] = (tokens, now)
            return (cost - tokens) / self.refill_per_second

    def _evict_if_needed(self) -> None:
        if len(self._buckets) <= self.max_clients:
            return
        stale = sorted(self._buckets.items(), key=lambda item: item[1][1])[: len(self._buckets) // 2]
        for key, _ in stale:
            del self._buckets[key]


class PostgresRateLimiter:
    """Atomic fixed-window counter stored in PostgreSQL (or locked SQLite for dev) for multi-instance deployments."""

    def __init__(
        self,
        session_factory: async_sessionmaker[AsyncSession],
        per_minute: int,
        *,
        use_postgres: bool = False,
    ):
        self.session_factory = session_factory
        self.per_minute = per_minute
        self.use_postgres = use_postgres
        self._sqlite_lock = asyncio.Lock()

    async def acquire(self, key: str, cost: float = 1.0) -> float | None:
        cost_i = max(1, int(math.ceil(cost)))
        window_start = int(time.time()) // 60
        if self.use_postgres:
            async with self.session_factory() as session:
                result = await session.execute(
                    text(
                        """
                        INSERT INTO rate_limit_windows (bucket_key, window_start, count)
                        VALUES (:bucket_key, :window_start, :cost)
                        ON CONFLICT (bucket_key, window_start)
                        DO UPDATE SET count = rate_limit_windows.count + :cost
                        RETURNING count
                        """
                    ),
                    {"bucket_key": key, "window_start": window_start, "cost": cost_i},
                )
                count = int(result.scalar_one())
                if count == cost_i:
                    await session.execute(delete(RateLimitWindow).where(RateLimitWindow.window_start < window_start - 5))
                await session.commit()
        else:
            async with self._sqlite_lock:
                async with self.session_factory() as session:
                    row = await session.scalar(
                        select(RateLimitWindow).where(
                            RateLimitWindow.bucket_key == key,
                            RateLimitWindow.window_start == window_start,
                        )
                    )
                    if row is None:
                        session.add(RateLimitWindow(bucket_key=key, window_start=window_start, count=cost_i))
                        count = cost_i
                        await session.execute(
                            delete(RateLimitWindow).where(RateLimitWindow.window_start < window_start - 5)
                        )
                    else:
                        row.count += cost_i
                        count = row.count
                    await session.commit()

        if count <= self.per_minute:
            return None
        seconds_into_window = int(time.time()) % 60
        return float(60 - seconds_into_window)


def client_key(request: Request, trust_proxy_headers: bool) -> str:
    user_id = getattr(request.state, "auth_user_id", None)
    if user_id:
        return f"user:{user_id}"
    if trust_proxy_headers:
        forwarded = request.headers.get("x-forwarded-for")
        if forwarded:
            return "ip:" + _bucket_address(forwarded.split(",")[-1].strip())
    host = request.client.host if request.client else "unknown"
    return "ip:" + _bucket_address(host)


def _bucket_address(address: str) -> str:
    try:
        parsed = ipaddress.ip_address(address)
    except ValueError:
        return address
    if parsed.version == 6:
        if parsed.ipv4_mapped is not None:
            return str(parsed.ipv4_mapped)
        return str(ipaddress.ip_network((parsed, 64), strict=False).network_address) + "/64"
    return str(parsed)


async def enforce_rate_limit(request: Request, cost: float = 1.0) -> None:
    limiter = request.app.state.rate_limiter
    settings = request.app.state.settings
    retry_after = await limiter.acquire(client_key(request, settings.trust_proxy_headers), cost)
    if retry_after is not None:
        raise ApiError(
            429,
            "RATE_LIMITED",
            "Too many requests. Please wait and try again.",
            headers={"Retry-After": str(max(1, math.ceil(retry_after)))},
        )
