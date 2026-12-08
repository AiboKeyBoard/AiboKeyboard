# Azure deployment (Container Apps + PostgreSQL)

## Prerequisites

- Azure CLI (`az`)
- Docker
- A custom domain you control (recommended), e.g. `api.yourdomain.com`
- Google Cloud OAuth Web client ID + Play Console app + service account JSON for Play Developer API
- DeepSeek / OpenRouter API keys with **hard monthly spend caps** enabled in their dashboards

## 1. Create the resource group and deploy Bicep

Use a region allowed by your subscription policy (e.g. `uaenorth` for Azure for Students).

`main.bicep` is **Express-compatible**: ACR pull uses registry **admin username/password** (`passwordSecretRef`). Express does **not** support system-assigned identity or Key Vault secret references — set app secrets/env with `az containerapp secret set` / `--set-env-vars` after deploy (plain secret values, not `keyvaultref`).

Environment name is `*-wp`. If a previous failed deploy left a broken Container App, delete the app then redeploy. ACR, Key Vault, and Postgres are kept.

```bash
az group create -n rg-aibokey -l uaenorth
az deployment group create \
  -g rg-aibokey \
  -f infra/azure/main.bicep \
  -p namePrefix=aibokey \
     containerImage=<acrLoginServer>/aibokey-api:1.0.0 \
     targetPort=8000 \
     postgresAdminPassword='<strong-password>'
```

Note the outputs: ACR login server, Key Vault name, Postgres FQDN, Container App FQDN, managed environment name.

## 2. Push the API image

```bash
az acr login -n <acrName>
docker build -t <acrLoginServer>/aibokey-api:1.0.0 ./backend
docker push <acrLoginServer>/aibokey-api:1.0.0
```

Student subscriptions often block `az acr build` (ACR Tasks); use local Docker build/push instead.

## 3. Store secrets in Key Vault

Put at least:

- `DATABASE-URL` — `postgresql+asyncpg://aibokey:<password>@<pg-fqdn>:5432/aibokey?sslmode=require`
- `JWT-SECRET-KEY` — 32+ random bytes
- `TOKEN-ENCRYPTION-KEY`
- `GEMINI-API-KEY` / `DEEPSEEK-API-KEY` / `OPENROUTER-API-KEY`
- `GOOGLE-WEB-CLIENT-ID`
- `GOOGLE-PLAY-SERVICE-ACCOUNT-JSON` (full JSON string)
- `PUBSUB-VERIFICATION-AUDIENCE` / `PUBSUB-SERVICE-ACCOUNT-EMAIL` for RTDN

Wire them into the Container App as secret references (`secretRef`).

## 4. Run migrations before traffic

```bash
# From a one-off Container Apps Job or local machine with VPN / firewall allowlist:
alembic upgrade head
```

Set `DATABASE_URL` to the Azure Postgres URL with `sslmode=require`.

## 5. Custom domain + TLS

In Azure Portal → Container App → Custom domains, add `api.yourdomain.com` and enable a managed certificate. Point DNS to the Container App FQDN.

## 6. Google Play Real-time developer notifications

1. Create a Pub/Sub topic and push subscription targeting `https://api.yourdomain.com/api/v1/billing/google/rtdn`.
2. Enable OIDC authentication on the push subscription; set audience to your API URL.
3. In Play Console → Monetization setup → Real-time developer notifications, attach the topic.
4. Grant the Play service account access to financial / subscription data.

## 7. Spend protection

- DeepSeek / OpenRouter: set monthly hard caps.
- Azure: create a Budget alert on the resource group.
- Keep `FREE_DAILY_CHAT_QUOTA` / Plus quotas conservative until real per-call cost is measured.
