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

### Option B (Mobile / Browser): New Cloudflare Worker
1. Open [dash.cloudflare.com](https://dash.cloudflare.com) → **Workers & Pages → Create → Create Worker**, name it `scarlet-secure-proxy`, paste the contents of `backend/cloudflare-worker/src/index.js`, and deploy.
2. In **Workers & Pages → KV**, create a namespace (e.g. `scarlet_secrets`), then in the Worker's **Settings → Bindings**, add a KV namespace binding named **`SCARLET_SECRETS_KV`**.
3. In the Worker's **Settings → Variables and Secrets**, add a **Secret** named **`VAULT_ENCRYPTION_KEY`** (any random 32+ character string) — or simply add **`UPSTREAM_API_KEY`** as a Worker Secret.
4. Copy the Worker URL (`https://scarlet-secure-proxy.<your-subdomain>.workers.dev`) into Scarlet Admin.

### Option C (Keep Your Existing `inepulse-edge` Worker)
If you do not want a second Worker, add Scarlet's `/admin/*` and `/proxy/*` routes directly to `inepulse-edge`:
1. Open `inepulse-edge` in **Cloudflare Dashboard → Edit code**.
2. Change `export default {` at the top of your existing Worker to `const cinepulseHandler = {` (keep all existing code unchanged).
3. Append the entire contents of `backend/cloudflare-worker/src/existing-worker-addon.js` (also copyable via **Copy Add-on Code** inside Scarlet Admin) at the very bottom and click **Deploy**.
4. In **Settings → Variables and Secrets**, add Secret **`UPSTREAM_API_KEY`** = your `x-api-key` (or bind **`SCARLET_SECRETS_KV`** + Secret **`VAULT_ENCRYPTION_KEY`** to edit keys dynamically from Scarlet Admin).
5. Enter `https://inepulse-edge.siamvai9474737.workers.dev` in Scarlet Admin and press **Sync & Save Proxy URL**.

---

## 3. Firebase Setup

Firebase is already provisioned for project **`gen-lang-client-0951996536`** (project number **`557262797120`**) with Firestore database **`ai-studio-android-cinepuls-7b7eb319-ec15-4f3c-9841-212d84ec7318`** and deployed security rules (`firestore.rules`).

1. Ensure **Google Sign-In** is enabled in **Firebase Console → Authentication → Sign-in method** (for **Scarlet Admin**).
2. Both **Scarlet Main** (`com.aistudio.scarletstream.vqmrkz`) and **Scarlet Admin** (`com.aistudio.scarletstream.admin.vqmrkz`) are registered in Firebase project **`gen-lang-client-0951996536`**:
   - Workspace/CI `debug.keystore` SHA-1: `E6:D8:75:36:AC:80:18:23:43:E3:C8:F8:D1:05:35:33:B5:77:16:5F`
   - Also registered on `com.aistudio.scarletstream.admin.vqmrkz`: `B3:01:5B:B4:37:C0:82:36:50:4B:A3:6A:71:8B:32:B7:D0:D2:6A:1A` and `34:80:89:9D:D5:4F:B8:DC:B4:C0:81:4B:73:3B:52:99:2F:DC:38:94`
   - Always push `debug.keystore.base64` with `.github/workflows/android-build.yml` so GitHub Actions debug builds always use the registered `E6:D8:75:36:...` key instead of generating a random new key. If you sign a **Release** APK with your own `my-upload-key.jks`, add that release keystore's SHA-1 & SHA-256 to **`com.aistudio.scarletstream.admin.vqmrkz`** in **Firebase Console → Project Settings → Your apps** (`keytool -list -v -keystore my-upload-key.jks`).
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

## 5. Testing & Building Both Separate APKs

### Unit & Robolectric Tests
```bash
./gradlew :app:testDebugUnitTest :admin:testDebugUnitTest
```

### Main App APK (`com.aistudio.scarletstream.vqmrkz`)
- **Debug APK**:
  ```bash
  ./gradlew :app:assembleDebug
  ```
  Output: `app/build/outputs/apk/debug/app-debug.apk`
- **Signed Release APK** (with `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD` environment variables set):
  ```bash
  ./gradlew :app:assembleRelease
  ```
  Output: `app/build/outputs/apk/release/app-release.apk`
- **Unsigned Release APK** (CI / no keystore configured):
  ```bash
  ./gradlew -I gradle/unsigned-release.init.gradle :app:assembleRelease
  ```
  Output: `app/build/outputs/apk/release/app-release-unsigned.apk`

### Admin App APK (`com.aistudio.scarletstream.admin.vqmrkz`)
- **Debug APK**:
  ```bash
  ./gradlew :admin:assembleDebug
  ```
  Output: `admin/build/outputs/apk/debug/admin-debug.apk`
- **Signed Release APK** (with `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD` environment variables set):
  ```bash
  ./gradlew :admin:assembleRelease
  ```
  Output: `admin/build/outputs/apk/release/admin-release.apk`
- **Unsigned Release APK** (CI / no keystore configured):
  ```bash
  ./gradlew -I gradle/unsigned-release.init.gradle :admin:assembleRelease
  ```
  Output: `admin/build/outputs/apk/release/admin-release-unsigned.apk`

### GitHub Actions Secrets (`.github/workflows/android-build.yml`)
- `GOOGLE_SERVICES_JSON`: Base64-encoded `google-services.json` (optional; falls back to `firebase_applet_config.xml` if omitted).
- `RELEASE_KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`: Optional release keystore credentials for signed release APKs (if omitted, CI builds unsigned release APKs).

