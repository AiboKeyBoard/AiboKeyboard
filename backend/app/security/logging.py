import logging
import re

_SECRET_PATTERNS = [
    re.compile(r"(Bearer\s+)[A-Za-z0-9._\-]+", re.IGNORECASE),
    re.compile(r"\bsk-[A-Za-z0-9_\-]{8,}"),
    re.compile(r"(api[_-]?key[\"']?\s*[:=]\s*[\"']?)[^\s\"',]+", re.IGNORECASE),
    re.compile(r"\beyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\b"),
    re.compile(r"(refresh[_-]?token[\"']?\s*[:=]\s*[\"']?)[^\s\"',]+", re.IGNORECASE),
    re.compile(r"(purchase[_-]?token[\"']?\s*[:=]\s*[\"']?)[^\s\"',]+", re.IGNORECASE),
]


def redact(message: str) -> str:
    for pattern in _SECRET_PATTERNS:
        message = pattern.sub(lambda m: (m.group(1) if m.groups() else "") + "[REDACTED]", message)
    return message


class RedactingFilter(logging.Filter):
    """Last line of defence against credentials reaching log output."""

    def filter(self, record: logging.LogRecord) -> bool:
        record.msg = redact(record.getMessage())
        record.args = None
        return True


def configure_logging(level: str) -> None:
    handler = logging.StreamHandler()
    handler.setFormatter(logging.Formatter("%(asctime)s %(levelname)s %(name)s %(message)s"))
    handler.addFilter(RedactingFilter())
    root = logging.getLogger("aibokey")
    root.handlers = [handler]
    root.setLevel(level.upper())
    root.propagate = False
