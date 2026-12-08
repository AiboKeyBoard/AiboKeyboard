# Deployment

## Backend (Azure Container Apps)

The production backend is an authenticated, quota-enforced FastAPI service on **Azure Container Apps** with **Azure Database for PostgreSQL Flexible Server** and secrets in **Azure Key Vault**. See [infra/azure/deploy.md](../infra/azure/deploy.md) for the full Azure walkthrough.

### Configuration

Copy `.env.example` to `.env` (never commit it) and set at least:

| Variable | Production value |
| --- | --- |
| `APP_ENV` | `production` (disables `/docs`; refuses mock provider; requires JWT/DB/Google config) |
| `DATABASE_URL` | `postgresql+asyncpg://...?...sslmode=require` |
| `JWT_SECRET_KEY` | >= 32 bytes |
| `TOKEN_ENCRYPTION_KEY` | long random secret for encrypting Play purchase tokens at rest |
| `GOOGLE_WEB_CLIENT_ID` | OAuth Web client ID (token audience) |
| `GOOGLE_PLAY_PACKAGE_NAME` | `com.aibokey.keyboard` |
| `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON` | Play Developer API service account JSON |
| `TRANSLATION_PROVIDERS` | e.g. `deepseek,openrouter` |
| `DEEPSEEK_API_KEY` / `OPENROUTER_API_KEY` | From provider dashboards |
| `TRUST_PROXY_HEADERS` | `true` on Azure Container Apps (rate limiter uses the last `X-Forwarded-For` hop) |
| `RATE_LIMIT_PER_MINUTE` | Per user (authenticated) or IP (auth endpoints) |
| Free / Plus quota vars | See `.env.example` |

### Local run with Postgres

```powershell
docker compose up --build
cd backend
.\.venv\Scripts\alembic upgrade head
.\.venv\Scripts\python -m uvicorn app.main:create_app --factory --port 8000 --env-file ..\.env
```

Health:

- `GET /health/live` — process up
- `GET /health/ready` — database reachable + translation provider configured

### Operating notes

- Set spending limits in the DeepSeek and OpenRouter dashboards.
- Logs contain request id, route, status, latency, text length, language pair and provider — never message text, JWTs, or purchase tokens.
- Rotate API keys by updating Key Vault / `.env` and restarting; no client update is needed.
- Run `alembic upgrade head` before shifting traffic to a new schema revision.

## Android release (Google Play)

1. Production package id is `com.aibokey.keyboard` (not `com.example.*`).
2. Build a signed App Bundle:

   ```powershell
   .\gradlew.bat :app:bundleRelease `
     -PaibokeyApiUrl=https://api.yourdomain.com `
     -PaibokeyGoogleWebClientId=YOUR_WEB_CLIENT_ID.apps.googleusercontent.com
   ```

   Release builds refuse `com.example.*` application ids and require a real `https://` API URL plus Google Web client id. Signing reads `AIBOKEY_KEYSTORE*` env vars or local `gradle.properties` keys (`aibokeyKeystore`, etc.). Never commit the keystore.

3. Play Console checklist:
   - **Data safety**: translation text sent to your server/provider (not stored by the app); account email / Google id / subscription / quota counts stored on the server; ML Kit diagnostics per Google's disclosure.
   - Hosted **Privacy Policy** and **Account deletion** URLs (in-app: Settings → Delete account; also `DELETE /api/v1/me`).
   - Keyboard / IME sensitive-input policy confirmation.
   - `FOREGROUND_SERVICE_MEDIA_PROJECTION` declaration + short demo video of the user-initiated screen capture flow.
   - Subscription product `aibokey_plus` with base plans `monthly` and `yearly`.
   - Real-time developer notifications (Pub/Sub → `/api/v1/billing/google/rtdn`) with OIDC verification.
   - Upload the AAB to the **Internal testing** track first; use License Testers for purchases.

4. Google Cloud OAuth:
   - Android client: package `com.aibokey.keyboard` + SHA-1 of debug and upload/app-signing certificates.
   - Web client: used as `GOOGLE_WEB_CLIENT_ID` / `aibokeyGoogleWebClientId` (ID token audience).
