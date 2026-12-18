"""Signed and encrypted app-to-server requests (protocol AURA1).

The Android app and the server share one high-entropy key (AURA_CLIENT_SECRET).
Two 256-bit keys are derived from it with HMAC-SHA256 domain separation:

    enc_key = HMAC-SHA256(secret, "AURA-v1-enc")
    mac_key = HMAC-SHA256(secret, "AURA-v1-mac")

Each protected request carries:

    X-Aura-Timestamp:  unix seconds
    X-Aura-Nonce:      random 16-byte value, base64url without padding
    X-Aura-Signature:  hex HMAC-SHA256(mac_key, canonical string), lower case
    X-Aura-Encrypted:  "1" when the body is an AES-256-GCM envelope (12-byte IV || ciphertext+tag)
    X-Aura-Accept-Encrypted: "1" to ask for an encrypted response

Canonical string (UTF-8, lines joined with newline):

    AURA1
    METHOD
    /path?query
    timestamp
    nonce
    hex(sha256(raw_body))

AES-256-GCM adds AAD to bind the ciphertext to the request:
    request:  "AURA1Q\nMETHOD\n/path?query\ntimestamp\nnonce"
    response: "AURA1R\nMETHOD\n/path?query\ntimestamp\nnonce"

The server rejects requests outside the allowed clock skew or with a reused nonce.
TLS (HTTPS on Vercel) still protects transport metadata and the path.
"""
from __future__ import annotations

import base64
import hashlib
import hmac
import threading
import time
from typing import Any

from cryptography.hazmat.primitives.ciphers.aead import AESGCM

HEADER_TIMESTAMP = "x-aura-timestamp"
HEADER_NONCE = "x-aura-nonce"
HEADER_SIGNATURE = "x-aura-signature"
HEADER_ENCRYPTED = "x-aura-encrypted"
HEADER_ACCEPT_ENCRYPTED = "x-aura-accept-encrypted"

IV_BYTES = 12
TAG_BYTES = 16
EXEMPT_PREFIXES = ("/health", "/docs", "/openapi.json", "/redoc")


def derive_keys(secret: str) -> tuple[bytes, bytes]:
    """Return (encryption_key, signing_key) for the shared access secret."""
    raw = secret.encode("utf-8")
    enc_key = hmac.new(raw, b"AURA-v1-enc", hashlib.sha256).digest()
    mac_key = hmac.new(raw, b"AURA-v1-mac", hashlib.sha256).digest()
    return enc_key, mac_key


def sha256_hex(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def request_path(path: str, query: str = "") -> str:
    return f"{path}?{query}" if query else path


def canonical_request(method: str, path: str, timestamp: str, nonce: str, body: bytes) -> str:
    return f"AURA1\n{method.upper()}\n{path}\n{timestamp}\n{nonce}\n{sha256_hex(body)}"


def sign_request(secret: str, method: str, path: str, timestamp: int | str, nonce: str, body: bytes) -> str:
    _, mac_key = derive_keys(secret)
    canonical = canonical_request(method, path, str(timestamp), nonce, body)
    return hmac.new(mac_key, canonical.encode("utf-8"), hashlib.sha256).hexdigest()


def encrypt_body(secret: str, method: str, path: str, timestamp: int | str, nonce: str, plaintext: bytes) -> bytes:
    enc_key, _ = derive_keys(secret)
    iv = __import__("os").urandom(IV_BYTES)
    aad = f"AURA1Q\n{method.upper()}\n{path}\n{timestamp}\n{nonce}".encode("utf-8")
    return iv + AESGCM(enc_key).encrypt(iv, plaintext, aad)


def decrypt_body(secret: str, method: str, path: str, timestamp: int | str, nonce: str, envelope: bytes) -> bytes:
    if len(envelope) < IV_BYTES + TAG_BYTES:
        raise ValueError("Encrypted request is too short.")
    enc_key, _ = derive_keys(secret)
    aad = f"AURA1Q\n{method.upper()}\n{path}\n{timestamp}\n{nonce}".encode("utf-8")
    return AESGCM(enc_key).decrypt(envelope[:IV_BYTES], envelope[IV_BYTES:], aad)


def encrypt_response(secret: str, method: str, path: str, timestamp: int | str, nonce: str, plaintext: bytes) -> bytes:
    enc_key, _ = derive_keys(secret)
    iv = __import__("os").urandom(IV_BYTES)
    aad = f"AURA1R\n{method.upper()}\n{path}\n{timestamp}\n{nonce}".encode("utf-8")
    return iv + AESGCM(enc_key).encrypt(iv, plaintext, aad)


def decrypt_response(secret: str, method: str, path: str, timestamp: int | str, nonce: str, envelope: bytes) -> bytes:
    if len(envelope) < IV_BYTES + TAG_BYTES:
        raise ValueError("Encrypted response is too short.")
    enc_key, _ = derive_keys(secret)
    aad = f"AURA1R\n{method.upper()}\n{path}\n{timestamp}\n{nonce}".encode("utf-8")
    return AESGCM(enc_key).decrypt(envelope[:IV_BYTES], envelope[IV_BYTES:], aad)


def b64url(data: bytes) -> str:
    return base64.urlsafe_b64encode(data).decode("ascii").rstrip("=")


class NonceCache:
    """Small in-memory replay guard. Each serverless instance keeps its own short list."""

    def __init__(self, ttl_seconds: int = 600):
        self._ttl = ttl_seconds
        self._seen: dict[str, float] = {}
        self._lock = threading.Lock()

    def check_and_add(self, nonce: str, now: float) -> bool:
        with self._lock:
            if len(self._seen) > 4096:
                self._seen = {key: expiry for key, expiry in self._seen.items() if expiry > now}
            if nonce in self._seen:
                return False
            self._seen[nonce] = now + self._ttl
            return True


async def read_body(receive: Any) -> bytes:
    chunks: list[bytes] = []
    while True:
        message = await receive()
        if message["type"] == "http.disconnect":
            break
        chunks.append(message.get("body", b""))
        if not message.get("more_body", False):
            break
    return b"".join(chunks)


class RequestSecurityMiddleware:
    """ASGI middleware that verifies AURA1 signatures and optional AES-256-GCM envelopes."""

    def __init__(self, app: Any, secret: str, skew_seconds: int = 300):
        self.app = app
        self.secret = secret
        self.skew_seconds = skew_seconds
        self.nonces = NonceCache(ttl_seconds=max(600, skew_seconds * 2))

    @staticmethod
    def _is_exempt(method: str, path: str) -> bool:
        return method == "OPTIONS" or path == "/" or path.startswith(EXEMPT_PREFIXES)

    @staticmethod
    async def _plain_error(send: Any, status: int, detail: str) -> None:
        import json

        payload = json.dumps({"detail": detail}).encode("utf-8")
        await send({
            "type": "http.response.start",
            "status": status,
            "headers": [
                (b"content-type", b"application/json"),
                (b"content-length", str(len(payload)).encode("ascii")),
                (b"x-content-type-options", b"nosniff"),
                (b"cache-control", b"no-store"),
            ],
        })
        await send({"type": "http.response.body", "body": payload, "more_body": False})

    async def __call__(self, scope: dict, receive: Any, send: Any) -> None:
        if scope["type"] != "http":
            await self.app(scope, receive, send)
            return
        method = str(scope.get("method", "GET")).upper()
        path = str(scope.get("path", ""))
        if self._is_exempt(method, path):
            await self.app(scope, receive, send)
            return

        headers: dict[str, str] = {}
        for raw_key, raw_value in scope.get("headers", []):
            headers[raw_key.decode("latin-1").lower()] = raw_value.decode("latin-1")
        timestamp = headers.get(HEADER_TIMESTAMP, "").strip()
        nonce = headers.get(HEADER_NONCE, "").strip()
        signature = headers.get(HEADER_SIGNATURE, "").strip().lower()
        if not timestamp or not nonce or not signature:
            await self._plain_error(send, 401, "This server needs the AURA server access key. Add it in Settings.")
            return
        try:
            timestamp_int = int(timestamp)
        except ValueError:
            await self._plain_error(send, 401, "Invalid request timestamp.")
            return
        now = time.time()
        if abs(now - timestamp_int) > self.skew_seconds:
            await self._plain_error(send, 401, "The request time is outside the allowed window. Check the phone clock.")
            return
        if len(nonce) < 16 or len(nonce) > 128:
            await self._plain_error(send, 401, "Invalid request nonce.")
            return

        body = await read_body(receive)
        query = scope.get("query_string", b"").decode("latin-1")
        signed_path = request_path(path, query)
        _, mac_key = derive_keys(self.secret)
        canonical = canonical_request(method, signed_path, timestamp, nonce, body).encode("utf-8")
        expected = hmac.new(mac_key, canonical, hashlib.sha256).hexdigest()
        if not hmac.compare_digest(expected, signature):
            await self._plain_error(send, 401, "The request signature is invalid. Check the server access key.")
            return
        if not self.nonces.check_and_add(nonce, now + self.skew_seconds * 2):
            await self._plain_error(send, 401, "This request was already used. Try again.")
            return

        if headers.get(HEADER_ENCRYPTED) == "1":
            try:
                body = decrypt_body(self.secret, method, signed_path, timestamp, nonce, body)
            except Exception:
                await self._plain_error(send, 400, "The encrypted request could not be decrypted.")
                return
            # The decrypted body is JSON. Replace the envelope content type so FastAPI parses it.
            scope = dict(scope)
            scope["headers"] = [
                (key, value) for key, value in scope.get("headers", [])
                if key.lower() not in (b"content-type", b"content-length")
            ] + [(b"content-type", b"application/json")]

        body_delivered = False

        async def replay_receive() -> dict:
            nonlocal body_delivered
            if not body_delivered:
                body_delivered = True
                return {"type": "http.request", "body": body, "more_body": False}
            return {"type": "http.disconnect"}

        if headers.get(HEADER_ACCEPT_ENCRYPTED) != "1":
            await self.app(scope, replay_receive, send)
            return

        start_message: dict | None = None
        chunks: list[bytes] = []

        async def capture_send(message: dict) -> None:
            nonlocal start_message
            if message["type"] == "http.response.start":
                start_message = message
                return
            if message["type"] != "http.response.body" or start_message is None:
                return
            chunks.append(message.get("body", b""))
            if message.get("more_body", False):
                return
            raw = b"".join(chunks)
            response_headers = [
                (key, value) for key, value in start_message.get("headers", [])
                if key.lower() not in (b"content-length", b"content-type", b"x-aura-encrypted")
            ]
            try:
                sealed = encrypt_response(self.secret, method, signed_path, timestamp, nonce, raw)
            except Exception:
                sealed = raw
            else:
                response_headers.append((b"x-aura-encrypted", b"1"))
            response_headers.append((b"content-type", b"application/octet-stream"))
            response_headers.append((b"content-length", str(len(sealed)).encode("ascii")))
            await send({**start_message, "headers": response_headers})
            await send({"type": "http.response.body", "body": sealed, "more_body": False})

        await self.app(scope, replay_receive, capture_send)
