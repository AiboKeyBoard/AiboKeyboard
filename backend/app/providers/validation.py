import re

_URL = re.compile(r"https?://[^\s<>\"']+|www\.[^\s<>\"']+", re.IGNORECASE)
_EMAIL = re.compile(r"[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}")


def protected_tokens(text: str) -> set[str]:
    """Tokens that must survive translation verbatim."""
    tokens = {m.group(0).rstrip(".,!?;:)") for m in _URL.finditer(text)}
    tokens |= {m.group(0) for m in _EMAIL.finditer(text)}
    return tokens


def missing_protected_tokens(source: str, translation: str) -> set[str]:
    return {token for token in protected_tokens(source) if token not in translation}


def plausible_length(source: str, translation: str) -> bool:
    """Rejects runaway output (e.g. the model answering or elaborating instead of translating)."""
    return len(translation) <= max(8 * len(source), len(source) + 200)
