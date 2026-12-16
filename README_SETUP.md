# Scarlet Streaming Platform — Architecture, Setup & APK Build Guide

Scarlet is a completely new, dual-app Android streaming platform built with Kotlin, Jetpack Compose, Material 3, Media3 ExoPlayer, Firebase Authentication + Cloud Firestore, and a Cloudflare Worker security proxy.

---

## 1. Security Architecture

- **Zero API Keys in Client APKs**: The upstream `x-api-key` for `https://inepulse-edge.siamvai9474737.workers.dev` is **never** stored in `:app`, `:admin`, `BuildConfig`, logs, or public Firestore documents.
- **No Login in Main App**: Scarlet Main App (`:app`) opens straight into Home with zero login or registration screens; Watchlist, Continue Watching, and Appearance preferences are saved locally on-device with Room & DataStore.
- **Authenticated Edge Proxy (`backend/cloudflare-worker/src/index.js`)**:
  - Admin endpoints (`/admin/status`, `/admin/test-connection`, `/admin/api-key`) verify RS256 Firebase Auth ID tokens AND administrator privileges via `ADMIN_EMAILS` and Firestore `/admins/{uid}`.
  - `PUT /admin/api-key` validates the key live against `/api/v1/home?source=all&lang=en` before persisting it to Cloudflare Worker Secrets (`CF_API_TOKEN` + `CF_ACCOUNT_ID` + `CF_WORKER_NAME`) and/or AES-256-GCM encrypted KV (`SCARLET_SECRETS_KV` + `VAULT_ENCRYPTION_KEY`).
  - Main App requests `/proxy/*` seamlessly without login; the Worker injects `x-api-key` server-side.

---

## 2. Cloudflare Worker Backend Deployment

From `backend/cloudflare-worker/`:

```bash
cd backend/cloudflare-worker
npm install
npx wrangler login
```

### Option A (Recommended): Encrypted KV Vault + Worker Secret Encryption Key
1. Create a KV namespace:
   ```bash
   npx wrangler kv namespace create SCARLET_SECRETS_KV
   ```
2. Uncomment the `[[kv_namespaces]]` block in `backend/cloudflare-worker/wrangler.toml` and insert the returned `id`.
3. Set the encryption secret (any strong random 32+ character string):
   ```bash
   npx wrangler secret put VAULT_ENCRYPTION_KEY
   ```
4. *(Optional)* Also allow updating the Cloudflare Worker Secret `UPSTREAM_API_KEY` directly via the Cloudflare API by setting:
   ```bash
   npx wrangler secret put CF_API_TOKEN
   npx wrangler secret put CF_ACCOUNT_ID
   npx wrangler secret put CF_WORKER_NAME
   ```
5. Deploy the Worker:
   ```bash
   npx wrangler deploy
   ```
   Copy the deployed `https://scarlet-secure-proxy.<subdomain>.workers.dev` URL.

---

## 3. Firebase Setup

Firebase is already provisioned for project **`gen-lang-client-0951996536`** with Firestore database **`ai-studio-android-cinepuls-7b7eb319-ec15-4f3c-9841-212d84ec7318`** and deployed security rules (`firestore.rules`).

1. Ensure **Google Sign-In** is enabled in **Firebase Console → Authentication → Sign-in method** (for **Scarlet Admin**).
2. Register `:admin` (`com.aistudio.scarletstream.admin.vqmrkz`) in **Firebase Console → Project Settings → Your apps** with your debug/release SHA-1 & SHA-256 certificates if you generate a separate `google-services.json` for release distribution.
3. The primary admin email (`patsatbro@gmail.com`) is automatically bootstrapped into `/admins/{uid}` on first verified Google Sign-In in Scarlet Admin. Additional admins can be added from the **Firebase** tab in Scarlet Admin.

---

## 4. Admin API Management Workflow

1. Install and open **Scarlet Admin** (`:admin` APK).
2. Sign in with your authorized Google account.
3. In **API Config**, enter your deployed **Cloudflare Worker Proxy URL** and press **Sync & Save Proxy URL**.
4. Enter your upstream `x-api-key` in the **Upstream Movie API Key** field.
5. Press **Test Connection** to validate the key live against the upstream API.
6. Once verified, press **Save API Key** to store it securely on the Cloudflare backend (only masked hint & status metadata are written to Firestore `app_config/backend`).
7. Open **Scarlet Main** (`:app` APK) — it launches directly into the streaming platform with no login or registration required.

---

## 5. Building Both Separate APKs

### Main App APK (`com.aistudio.scarletstream.vqmrkz`)
- **Debug APK**:
  ```bash
  ./gradlew :app:assembleDebug
  ```
  Output: `app/build/outputs/apk/debug/app-debug.apk`
- **Release APK** (with `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD` environment variables set):
  ```bash
  ./gradlew :app:assembleRelease
  ```
  Output: `app/build/outputs/apk/release/app-release.apk`

### Admin App APK (`com.aistudio.scarletstream.admin.vqmrkz`)
- **Debug APK**:
  ```bash
  ./gradlew :admin:assembleDebug
  ```
  Output: `admin/build/outputs/apk/debug/admin-debug.apk`
- **Release APK**:
  ```bash
  ./gradlew :admin:assembleRelease
  ```
  Output: `admin/build/outputs/apk/release/admin-release.apk`
