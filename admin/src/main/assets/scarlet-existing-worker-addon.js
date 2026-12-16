/**
 * Scarlet Streaming Platform — Add-on for Existing Cloudflare Worker (inepulse-edge)
 *
 * HOW TO INSTALL ON YOUR EXISTING WORKER (4 STEPS):
 * 1. Open your existing `inepulse-edge` Worker -> Edit code.
 * 2. Change `export default {` to `const cinepulseHandler = {` (keep all existing code untouched).
 * 3. Paste this entire snippet at the VERY BOTTOM of the file and click Deploy.
 * 4. In Worker Settings -> Variables and Secrets:
 *    - Fastest: Add Secret `UPSTREAM_API_KEY` = your x-api-key.
 *    - Or to save keys from Scarlet Admin App: Bind KV `SCARLET_SECRETS_KV` + Secret `VAULT_ENCRYPTION_KEY`.
 */

const SCARLET_DEFAULT_FIREBASE_PROJECT_ID = "gen-lang-client-0951996536";
const SCARLET_DEFAULT_FIRESTORE_DATABASE_ID =
  "ai-studio-android-cinepuls-7b7eb319-ec15-4f3c-9841-212d84ec7318";
const SCARLET_DEFAULT_ADMIN_EMAILS = "patsatbro@gmail.com";
const SCARLET_GOOGLE_JWKS_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";

let scarletCachedJwks = null;
let scarletCachedJwksExpiry = 0;

export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    const path = url.pathname;

    // Intercept ONLY Scarlet Admin & Proxy routes; forward everything else to your existing worker
    if (!path.startsWith("/admin/") && !path.startsWith("/proxy/")) {
      return cinepulseHandler.fetch(request, env, ctx);
    }

    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: scarletCorsHeaders() });
    }

    try {
      // -------------------- ADMIN ROUTES (STRICTLY AUTHENTICATED) --------------------
      if (path.startsWith("/admin/")) {
        const authHeader = request.headers.get("Authorization") || "";
        const idToken = authHeader.startsWith("Bearer ") ? authHeader.slice(7).trim() : "";
        if (!idToken) {
          return scarletJsonResponse(
            { ok: false, error: "Missing Firebase Authorization Bearer token." },
            401
          );
        }

        const projectId = env.FIREBASE_PROJECT_ID || SCARLET_DEFAULT_FIREBASE_PROJECT_ID;
        const claims = await scarletVerifyFirebaseIdToken(idToken, projectId);
        if (!claims) {
          return scarletJsonResponse(
            { ok: false, error: "Invalid or expired Firebase ID token." },
            401
          );
        }

        const adminOk = await scarletIsAuthorizedAdmin(claims, idToken, env);
        if (!adminOk) {
          return scarletJsonResponse(
            { ok: false, error: "Forbidden: Verified administrator privileges required." },
            403
          );
        }

        if (path === "/admin/status" && request.method === "GET") {
          const keyInfo = await scarletResolveActiveApiKey(env);
          return scarletJsonResponse({
            ok: true,
            configured: Boolean(keyInfo.key),
            storageMode: keyInfo.mode,
            keyHint: keyInfo.key ? scarletMaskKey(keyInfo.key) : null,
            upstreamBaseUrl: url.origin,
            checkedAt: Date.now(),
          });
        }

        if (path === "/admin/test-connection" && request.method === "POST") {
          const body = await scarletSafeJson(request);
          let candidateKey = typeof body?.apiKey === "string" ? body.apiKey.trim() : "";
          if (!candidateKey && body?.useStored === true) {
            candidateKey = (await scarletResolveActiveApiKey(env)).key || "";
          }
          if (!candidateKey) {
            return scarletJsonResponse(
              { ok: false, error: "API key is required to test connection." },
              400
            );
          }

          const testResult = await scarletTestInternalApiKey(candidateKey, url.origin, env, ctx);
          return scarletJsonResponse(
            {
              ok: testResult.ok,
              upstreamStatus: testResult.status,
              latencyMs: testResult.latencyMs,
              sectionsCount: testResult.sectionsCount,
              keyHint: scarletMaskKey(candidateKey),
              error: testResult.error || null,
            },
            testResult.ok ? 200 : 422
          );
        }

        if (path === "/admin/api-key" && request.method === "PUT") {
          const body = await scarletSafeJson(request);
          const candidateKey = typeof body?.apiKey === "string" ? body.apiKey.trim() : "";
          if (!candidateKey || candidateKey.length < 8) {
            return scarletJsonResponse({ ok: false, error: "Please provide a valid API key." }, 400);
          }

          const testResult = await scarletTestInternalApiKey(candidateKey, url.origin, env, ctx);
          if (!testResult.ok) {
            return scarletJsonResponse(
              {
                ok: false,
                error: testResult.error || `Upstream rejected API key (HTTP ${testResult.status}).`,
                upstreamStatus: testResult.status,
              },
              422
            );
          }

          const saveResult = await scarletPersistApiKey(candidateKey, env);
          return scarletJsonResponse({
            ok: true,
            saved: true,
            storageMode: saveResult.mode,
            keyHint: scarletMaskKey(candidateKey),
            latencyMs: testResult.latencyMs,
            sectionsCount: testResult.sectionsCount,
          });
        }

        return scarletJsonResponse({ ok: false, error: "Unknown admin route." }, 404);
      }

      // -------------------- MAIN APP PROXY ROUTES (NO USER LOGIN REQUIRED) --------------------
      if (path.startsWith("/proxy/")) {
        const clientHeader = request.headers.get("X-Scarlet-Client") || "";
        const isMediaRoute = path === "/proxy/stream" || path === "/proxy/subtitle";
        if (!isMediaRoute && clientHeader !== "scarlet-android-main") {
          return scarletJsonResponse({ ok: false, error: "Missing Scarlet client identifier." }, 403);
        }

        const keyInfo = await scarletResolveActiveApiKey(env);
        if (!keyInfo.key) {
          return scarletJsonResponse(
            {
              ok: false,
              code: "API_NOT_CONFIGURED",
              error: "Streaming API key has not been configured by an administrator yet.",
            },
            503
          );
        }

        const upstreamPath = scarletMapProxyPath(path, url.searchParams);
        if (!upstreamPath) {
          return scarletJsonResponse({ ok: false, error: "Unsupported proxy endpoint." }, 404);
        }

        const forwardHeaders = new Headers();
        forwardHeaders.set("x-api-key", keyInfo.key);
        forwardHeaders.set("Accept", request.headers.get("Accept") || "application/json");
        const range = request.headers.get("Range");
        if (range) forwardHeaders.set("Range", range);

        const internalReq = new Request(`${url.origin}${upstreamPath}`, {
          method: "GET",
          headers: forwardHeaders,
        });
        const upstreamResp = await cinepulseHandler.fetch(internalReq, env, ctx);

        const cleanHeaders = new Headers(scarletCorsHeaders());
        for (const h of [
          "Content-Type",
          "Content-Length",
          "Content-Range",
          "Accept-Ranges",
          "Content-Disposition",
          "Cache-Control",
        ]) {
          const val = upstreamResp.headers.get(h);
          if (val) cleanHeaders.set(h, val);
        }
        cleanHeaders.set("X-Scarlet-Proxy", "authenticated");

        return new Response(upstreamResp.body, {
          status: upstreamResp.status,
          headers: cleanHeaders,
        });
      }

      return scarletJsonResponse({ ok: false, error: "Not found." }, 404);
    } catch (err) {
      return scarletJsonResponse({ ok: false, error: err?.message || "Internal proxy error." }, 500);
    }
  },
};

function scarletMapProxyPath(path, searchParams) {
  const qs = searchParams.toString();
  const suffix = qs ? `?${qs}` : "";

  switch (path) {
    case "/proxy/v1/home":
      return `/api/v1/home${suffix || "?source=all&lang=en"}`;
    case "/proxy/catalog":
      return `/api/catalog${suffix}`;
    case "/proxy/categories":
      return `/api/categories${suffix}`;
    case "/proxy/details":
      return `/api/details${suffix}`;
    case "/proxy/suggest":
      return `/api/suggest${suffix}`;
    case "/proxy/mb-home":
      return `/api/mb-home${suffix}`;
    case "/proxy/stream": {
      const target = searchParams.get("target") || "movie";
      const cloned = new URLSearchParams(searchParams);
      cloned.delete("target");
      const streamQs = cloned.toString();
      const baseEp = target === "episode" ? "/api/mb-ep-stream" : "/api/mb-stream";
      return streamQs ? `${baseEp}?${streamQs}` : baseEp;
    }
    case "/proxy/subtitle":
      return `/api/mb-subtitle-srt${suffix}`;
    default:
      return null;
  }
}

async function scarletTestInternalApiKey(apiKey, origin, env, ctx) {
  const started = Date.now();
  try {
    const internalReq = new Request(`${origin}/api/v1/home?source=all&lang=en`, {
      method: "GET",
      headers: {
        "x-api-key": apiKey,
        Accept: "application/json",
      },
    });
    const resp = await cinepulseHandler.fetch(internalReq, env, ctx);
    const latencyMs = Date.now() - started;
    const text = await resp.text();
    let parsed = null;
    try {
      parsed = JSON.parse(text);
    } catch {
      parsed = null;
    }

    if (!resp.ok || !parsed || parsed.ok === false) {
      const msg =
        parsed?.error ||
        (resp.status === 401 || resp.status === 403
          ? "Invalid API key rejected by CinePulse server."
          : `CinePulse returned HTTP ${resp.status}`);
      return { ok: false, status: resp.status, latencyMs, sectionsCount: 0, error: msg };
    }

    const sectionsCount = Array.isArray(parsed.sections)
      ? parsed.sections.length
      : Object.keys(parsed.data || parsed || {}).length;

    return { ok: true, status: resp.status, latencyMs, sectionsCount, error: null };
  } catch (e) {
    return {
      ok: false,
      status: 0,
      latencyMs: Date.now() - started,
      sectionsCount: 0,
      error: e?.message || "Failed to reach internal CinePulse handler.",
    };
  }
}

async function scarletResolveActiveApiKey(env) {
  if (env.SCARLET_SECRETS_KV && env.VAULT_ENCRYPTION_KEY) {
    const encrypted = await env.SCARLET_SECRETS_KV.get("upstream_api_key_enc");
    if (encrypted) {
      try {
        const decrypted = await scarletDecryptAesGcm(encrypted, env.VAULT_ENCRYPTION_KEY);
        if (decrypted) {
          return { key: decrypted, mode: "cloudflare-encrypted-vault" };
        }
      } catch {
        // Fall through to Worker Secret
      }
    }
  }
  if (env.UPSTREAM_API_KEY && env.UPSTREAM_API_KEY.trim().length > 0) {
    return { key: env.UPSTREAM_API_KEY.trim(), mode: "cloudflare-worker-secret" };
  }
  return { key: null, mode: "unconfigured" };
}

async function scarletPersistApiKey(apiKey, env) {
  let mode = null;

  if (env.CF_API_TOKEN && env.CF_ACCOUNT_ID && env.CF_WORKER_NAME) {
    const cfResp = await fetch(
      `https://api.cloudflare.com/client/v4/accounts/${env.CF_ACCOUNT_ID}/workers/scripts/${env.CF_WORKER_NAME}/secrets`,
      {
        method: "PUT",
        headers: {
          Authorization: `Bearer ${env.CF_API_TOKEN}`,
          "Content-Type": "application/json",
        },
        body: JSON.stringify({
          name: "UPSTREAM_API_KEY",
          text: apiKey,
          type: "secret_text",
        }),
      }
    );
    if (!cfResp.ok) {
      const errBody = await cfResp.text();
      throw new Error(`Cloudflare Secret update failed: ${errBody}`);
    }
    mode = "cloudflare-worker-secret";
  }

  if (env.SCARLET_SECRETS_KV && env.VAULT_ENCRYPTION_KEY) {
    const cipher = await scarletEncryptAesGcm(apiKey, env.VAULT_ENCRYPTION_KEY);
    await env.SCARLET_SECRETS_KV.put("upstream_api_key_enc", cipher);
    mode = mode ? "cloudflare-worker-secret+encrypted-vault" : "cloudflare-encrypted-vault";
  }

  if (!mode) {
    throw new Error(
      "Worker secret persistence is not bound. Bind SCARLET_SECRETS_KV + VAULT_ENCRYPTION_KEY (or set UPSTREAM_API_KEY directly in Worker Secrets)."
    );
  }
  return { mode };
}

async function scarletEncryptAesGcm(plaintext, secretBase64) {
  const key = await scarletImportAesKey(secretBase64);
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const encoded = new TextEncoder().encode(plaintext);
  const ciphertext = new Uint8Array(
    await crypto.subtle.encrypt({ name: "AES-GCM", iv }, key, encoded)
  );
  const combined = new Uint8Array(iv.length + ciphertext.length);
  combined.set(iv, 0);
  combined.set(ciphertext, iv.length);
  return btoa(String.fromCharCode(...combined));
}

async function scarletDecryptAesGcm(payloadBase64, secretBase64) {
  const key = await scarletImportAesKey(secretBase64);
  const raw = Uint8Array.from(atob(payloadBase64), (c) => c.charCodeAt(0));
  const iv = raw.slice(0, 12);
  const ciphertext = raw.slice(12);
  const decrypted = await crypto.subtle.decrypt({ name: "AES-GCM", iv }, key, ciphertext);
  return new TextDecoder().decode(decrypted);
}

async function scarletImportAesKey(secretInput) {
  const hash = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(secretInput));
  return crypto.subtle.importKey("raw", hash, { name: "AES-GCM" }, false, [
    "encrypt",
    "decrypt",
  ]);
}

async function scarletIsAuthorizedAdmin(claims, idToken, env) {
  if (!claims.email_verified) return false;

  const allowedEmails = (env.ADMIN_EMAILS || SCARLET_DEFAULT_ADMIN_EMAILS)
    .split(",")
    .map((s) => s.trim().toLowerCase())
    .filter(Boolean);
  if (claims.email && allowedEmails.includes(claims.email.toLowerCase())) {
    return true;
  }

  const projectId = env.FIREBASE_PROJECT_ID || SCARLET_DEFAULT_FIREBASE_PROJECT_ID;
  const dbId = env.FIRESTORE_DATABASE_ID || SCARLET_DEFAULT_FIRESTORE_DATABASE_ID;
  const docUrl = `https://firestore.googleapis.com/v1/projects/${projectId}/databases/${dbId}/documents/admins/${claims.sub}`;
  const resp = await fetch(docUrl, {
    headers: { Authorization: `Bearer ${idToken}` },
  });
  if (!resp.ok) return false;
  const doc = await resp.json().catch(() => null);
  return doc?.fields?.active?.booleanValue === true;
}

async function scarletVerifyFirebaseIdToken(token, projectId) {
  const parts = token.split(".");
  if (parts.length !== 3) return null;

  const header = JSON.parse(scarletDecodeBase64Url(parts[0]));
  const payload = JSON.parse(scarletDecodeBase64Url(parts[1]));

  const now = Math.floor(Date.now() / 1000);
  if (!payload.sub || payload.aud !== projectId) return null;
  if (payload.iss !== `https://securetoken.google.com/${projectId}`) return null;
  if (typeof payload.exp !== "number" || payload.exp <= now) return null;
  if (typeof payload.iat !== "number" || payload.iat > now + 300) return null;

  const jwks = await scarletGetGoogleJwks();
  const jwk = jwks.keys?.find((k) => k.kid === header.kid);
  if (!jwk) return null;

  const cryptoKey = await crypto.subtle.importKey(
    "jwk",
    jwk,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["verify"]
  );

  const signature = scarletBase64UrlToUint8Array(parts[2]);
  const data = new TextEncoder().encode(`${parts[0]}.${parts[1]}`);
  const valid = await crypto.subtle.verify("RSASSA-PKCS1-v1_5", cryptoKey, signature, data);
  return valid ? payload : null;
}

async function scarletGetGoogleJwks() {
  const now = Date.now();
  if (scarletCachedJwks && now < scarletCachedJwksExpiry) return scarletCachedJwks;
  const resp = await fetch(SCARLET_GOOGLE_JWKS_URL);
  if (!resp.ok) throw new Error("Unable to fetch Firebase JWKS");
  scarletCachedJwks = await resp.json();
  scarletCachedJwksExpiry = now + 3600 * 1000;
  return scarletCachedJwks;
}

function scarletDecodeBase64Url(str) {
  const padded = str.replace(/-/g, "+").replace(/_/g, "/") + "===".slice((str.length + 3) % 4);
  return atob(padded);
}

function scarletBase64UrlToUint8Array(str) {
  const bin = scarletDecodeBase64Url(str);
  const bytes = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
  return bytes;
}

function scarletMaskKey(key) {
  if (!key || key.length < 4) return "••••";
  return `••••${key.slice(-4)}`;
}

async function scarletSafeJson(request) {
  try {
    return await request.json();
  } catch {
    return null;
  }
}

function scarletCorsHeaders() {
  return {
    "Access-Control-Allow-Origin": "*",
    "Access-Control-Allow-Methods": "GET, POST, PUT, OPTIONS",
    "Access-Control-Allow-Headers": "Authorization, Content-Type, Range",
    "Access-Control-Expose-Headers":
      "Content-Length, Content-Range, Accept-Ranges, Content-Type, Content-Disposition",
  };
}

function scarletJsonResponse(body, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      ...scarletCorsHeaders(),
      "Content-Type": "application/json; charset=utf-8",
    },
  });
}
