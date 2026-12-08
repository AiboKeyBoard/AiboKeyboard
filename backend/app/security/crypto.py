import base64
import hashlib
import hmac
import secrets
from functools import lru_cache

from cryptography.fernet import Fernet, InvalidToken
from cryptography.hazmat.primitives import hashes
from cryptography.hazmat.primitives.kdf.hkdf import HKDF


def sha256_hex(value: str) -> str:
    return hashlib.sha256(value.encode("utf-8")).hexdigest()


def hmac_sha256_hex(value: str, secret: str) -> str:
    return hmac.new(secret.encode("utf-8"), value.encode("utf-8"), hashlib.sha256).hexdigest()


def new_refresh_token() -> str:
    return secrets.token_urlsafe(48)


def derive_fernet_key(secret: str) -> bytes:
    """Derive a stable Fernet key from an arbitrary secret string."""
    digest = HKDF(
        algorithm=hashes.SHA256(),
        length=32,
        salt=b"aibokey-token-encryption-v1",
        info=b"purchase-token",
    ).derive(secret.encode("utf-8"))
    return base64.urlsafe_b64encode(digest)


@lru_cache
def _fernet(secret: str) -> Fernet:
    return Fernet(derive_fernet_key(secret))


def encrypt_secret(plaintext: str, secret: str) -> str:
    return _fernet(secret).encrypt(plaintext.encode("utf-8")).decode("ascii")


def decrypt_secret(token: str, secret: str) -> str | None:
    try:
        return _fernet(secret).decrypt(token.encode("ascii")).decode("utf-8")
    except (InvalidToken, ValueError):
        return None
