# Backend API (v1)

Base URL: your deployment, e.g. `https://api.example.com`. All bodies are JSON (UTF-8). When `APP_ENV` is not
`production`, interactive docs are served at `/docs` and the schema at `/openapi.json`.

Every response carries an `X-Request-ID` header. The server generates it; a client-supplied value is ignored.
Every response also carries `X-Content-Type-Options: nosniff` and, except for the language list,
`Cache-Control: no-store`, because responses can contain the user's private text.

## Authentication

Metered endpoints require `Authorization: Bearer <access_token>` from `POST /api/v1/auth/google` (Google ID token exchange) or `POST /api/v1/auth/refresh`.

| Endpoint | Auth |
| --- | --- |
| `POST /api/v1/translations` | Required + chat quota |
| `POST /api/v1/languages/detect` | Required + chat quota |
| `POST /api/v1/screen-translations` | Required + screen quota (Plus when free screen quota is 0) |
| `GET /api/v1/me`, `DELETE /api/v1/me` | Required |
| `POST /api/v1/billing/google/verify` | Required |
| `GET /api/v1/languages`, `/health/live`, `/health/ready` | Public |
| `POST /api/v1/auth/nonce`, `/auth/google`, `/auth/refresh` | Public (IP rate-limited) |
| `POST /api/v1/billing/google/rtdn` | Google Pub/Sub OIDC |

Sign-in flow: `POST /api/v1/auth/nonce` returns `{ "nonce": "...", "expires_in": 300 }`. The app passes that nonce
to Google Sign-In, then sends `{ "id_token": "...", "nonce": "..." }` to `POST /api/v1/auth/google`. The server
rejects an ID token whose `nonce` claim does not match a nonce it signed and that has not expired. The nonce is
mandatory when `APP_ENV=production`.

Access tokens are HS256 JWTs with `iss` (`JWT_ISSUER`) and `aud` (`JWT_AUDIENCE`) claims; both are checked on every
request. A refresh token can be used once: a second use revokes all sessions of that account.

Legacy `X-AIbokey-Provider` / `X-AIbokey-Api-Key` headers are ignored.

## Errors

All errors use one envelope:

```json
{ "error": { "code": "UNSUPPORTED_LANGUAGE", "message": "Target language 'xx' is not supported.", "request_id": "9f1c..." } }
```

Messages are safe to show but are written in English; clients should map `code` to their own localized text.
Error messages never echo the submitted text.

| HTTP | `code` | Meaning | Retry? |
| --- | --- | --- | --- |
| 400 | `UNSUPPORTED_LANGUAGE` | Source or target not offered by the configured provider | No |
| 400 | `UNSUPPORTED_LANGUAGE_PAIR` | Source and target are the same | No |
| 400 | `AUTO_DETECTION_UNAVAILABLE` | `source_language: "auto"` but detection is not available | No |
| 400 | `BAD_REQUEST` | Malformed `Content-Length` | No |
| 400 | `INVALID_PROVIDER_CREDENTIALS` | `X-AIbokey-Provider` / `X-AIbokey-Api-Key` are incomplete or malformed | No |
| 404 | `NOT_FOUND` | Unknown route | No |
| 405 | `METHOD_NOT_ALLOWED` | Wrong method | No |
| 413 | `PAYLOAD_TOO_LARGE` | Body larger than `MAX_BODY_BYTES` (default 64 KiB) | No |
| 413 | `TEXT_TOO_LONG` | Text longer than `MAX_TEXT_CHARS` (default 2000) | No |
| 413 | `TOO_MANY_SEGMENTS` / `SEGMENT_TOO_LONG` / `SCREEN_TEXT_TOO_LARGE` | Screen-translation limits | No |
| 422 | `VALIDATION_ERROR` | Body failed validation; message lists field names only | No |
| 422 | `TRANSLATION_REJECTED` | The provider refused the content (e.g. content filter) | No |
| 401 | `UNAUTHENTICATED` | Missing or invalid access token | Sign in |
| 402 | `QUOTA_EXCEEDED` | Plan quota exhausted; see `X-Quota-Reset-At` | Upgrade / wait |
| 403 | `FEATURE_REQUIRES_PLUS` | Feature not included on Free | Upgrade |
| 429 | `RATE_LIMITED` | Too many requests from this client; see `Retry-After` (seconds) | After delay |
| 502 | `PROVIDER_BAD_RESPONSE` | Provider output was empty, truncated or not valid JSON | Yes |
| 503 | `PROVIDER_UNAVAILABLE` | All providers failed (outage, rate limit, bad key) | Yes |
| 503 | `PROVIDER_NOT_CONFIGURED` | No provider has an API key | No |
| 504 | `PROVIDER_TIMEOUT` | Provider did not answer within `PROVIDER_TIMEOUT_SECONDS` | Yes |
| 500 | `INTERNAL_ERROR` | Unexpected server error (details only in server logs, without user text) | Yes |

## `POST /api/v1/translations`

Translate one message. Costs 1 rate-limit token.

Request:

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `text` | string | yes | Must contain non-whitespace; at most `MAX_TEXT_CHARS` |
| `source_language` | string | no | Language code from `/languages`, or `"auto"` (default) |
| `target_language` | string | yes | Language code from `/languages` |
| `mode` | `"natural"` \| `"direct"` | no | Default `natural`. Natural: idiomatic, may rephrase. Direct: close to the source wording |
| `politeness` | `"casual"` \| `"neutral"` \| `"polite"` | no | Register hint, mainly for languages with formality levels |

Unknown fields are rejected (`VALIDATION_ERROR`).

```json
{ "text": "oyata kohomada?", "source_language": "si", "target_language": "en", "mode": "natural" }
```

Response `200`:

```json
{
  "translated_text": "How are you?",
  "source_language": "si",
  "target_language": "en",
  "mode": "natural",
  "detected_source_language": "si",
  "uncertain": false,
  "provider": "deepseek",
  "request_id": "9f1c..."
}
```

- `detected_source_language`: what the provider reported (may be null).
- `uncertain`: the provider flagged ambiguity, or an output check failed (a URL or e-mail address was dropped, or the
  length is implausible). Ask the user to review.
- `provider`: `deepseek`, `openrouter` or `mock`. **`mock` output is fake** and prefixed `[MOCK ...]`.

## `GET /api/v1/languages`

Languages offered by the configured provider chain. Cacheable (`Cache-Control: public, max-age=3600`). Not
rate-limited.

```json
{
  "languages": [
    { "code": "en", "name": "English", "native_name": "English", "translation": true, "detection": true, "quality": "good" },
    { "code": "si", "name": "Sinhala", "native_name": "සිංහල", "translation": true, "detection": true, "quality": "limited" }
  ],
  "auto_detection": true,
  "provider": "deepseek"
}
```

`quality: "limited"` means output for that language should be reviewed by the user. The flag reflects this project's
expectations of current LLMs, not a measurement.

## `POST /api/v1/languages/detect`

```json
{ "text": "ආයුබෝවන්" }
```

Response: `{ "language": "si", "confidence": null, "provider": "deepseek", "request_id": "..." }`

`language` is `"und"` when it cannot be determined. `confidence` is `null` because LLM providers do not return a
calibrated score; this API does not invent one.

## `POST /api/v1/screen-translations`

Translate text segments extracted by on-device OCR. Rate-limit cost: `1 + unique_segments // 10`.

```json
{
  "segments": [ { "id": "b1", "text": "こんにちは" }, { "id": "b2", "text": "  " } ],
  "source_language": "auto",
  "target_language": "en",
  "mode": "natural"
}
```

- `id`: 1–64 chars of `[A-Za-z0-9_.:-]`, unique within the request.
- Limits: `MAX_SCREEN_SEGMENTS` (50), `MAX_SEGMENT_CHARS` (1000), `MAX_SCREEN_TOTAL_CHARS` (8000).

Response `200`:

```json
{
  "segments": [
    { "id": "b1", "status": "ok", "translated_text": "Hello", "detected_source_language": "ja", "uncertain": false, "error_code": null },
    { "id": "b2", "status": "skipped", "translated_text": null, "detected_source_language": null, "uncertain": false, "error_code": null }
  ],
  "source_language": "auto",
  "target_language": "en",
  "mode": "natural",
  "provider": "deepseek",
  "request_id": "..."
}
```

Identical texts are translated once. If some segments fail, they come back with `status: "error"` and an
`error_code` from the table above while the others succeed. If every non-blank segment fails, the whole request
fails with that error.

## `GET /health/live` and `GET /health/ready`

- `/health/live` (and legacy `/health`): process is up; `translation_available` reflects configured providers.
- `/health/ready`: also checks PostgreSQL connectivity; returns `503` when the database is down.

Neither calls a translation provider (no cost, no user data sent).
