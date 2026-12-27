# VYRO Cloudflare R2 Media Worker

Keeps Firebase project **`gen-lang-client-0516669493`** on **Spark (FREE)** with Google Console login **`ghaintyaar5@gmail.com`**, moving media uploads and playback to Cloudflare R2 with zero secrets in the Android APK.

## 1. Prerequisites (Manual Cloudflare Steps)

1. Sign in to **Cloudflare Dashboard** (create a free account if you do not have one yet).
2. Enable **R2 Object Storage** (Cloudflare may ask to verify a payment method for R2 even though the monthly free tier is 10 GB-month, 1M Class A ops, 10M Class B ops, and $0 egress).
3. Create a **non-public** R2 bucket named **`vyro-media`**.
   - **Important:** Do **NOT** enable public `r2.dev` access on this bucket — `private/` and `unlisted/` media must stay strictly behind Worker authorization.
4. Add an **R2 Lifecycle Rule** on `vyro-media`:
   - Rule: **Abort incomplete multipart uploads after 1 day**.
5. Create a scoped **R2 API Token** (R2 → Manage R2 API Tokens → Create API Token):
   - Permission: **Object Read & Write**
   - Apply to: **Specific bucket → `vyro-media` only**
   - Copy **Account ID**, **Access Key ID**, and **Secret Access Key** (never paste them into Android code or commit them!).

## 2. Configure Secrets & Deploy Worker (Windows PowerShell)

```powershell
cd cloudflare_r2_worker
npm install -g wrangler
wrangler login

# Set encrypted Worker secrets (prompted securely, never committed)
wrangler secret put R2_ACCOUNT_ID
wrangler secret put R2_ACCESS_KEY_ID
wrangler secret put R2_SECRET_ACCESS_KEY
# Generate a strong random 32+ byte secret and paste when prompted:
# [Convert]::ToBase64String((1..32 | ForEach-Object { Get-Random -Max 256 }))
wrangler secret put SIGNING_SECRET

# Deploy to Cloudflare Workers Free plan
wrangler deploy
```

Note the deployed HTTPS Worker URL (for example, `https://vyro-r2-media.<your-subdomain>.workers.dev`).

## 3. Connect Android App (Zero Secrets in APK)

Set the **non-secret** HTTPS Worker URL as `R2_API_BASE_URL` in your build environment (or `R2_API_BASE_URL` secret in AI Studio if you prefer building with it):

- When `R2_API_BASE_URL` is blank or unset, VYRO safely keeps the existing `VyroStorageUploader` fallback active.
- When `R2_API_BASE_URL` is set to your `https://...workers.dev` URL, VYRO automatically switches uploads, signed playback URLs, and deletions to `VyroR2Uploader`.

## 4. Security Verification Commands (`curl`)

Replace `<WORKER_URL>`, `<ID_TOKEN_A>`, and `<ID_TOKEN_B>` with real values from two test accounts:

```powershell
# Health check (should return ok: true, configured: true, no secrets)
curl.exe "<WORKER_URL>/health"

# Unauthenticated presign MUST return 401
curl.exe -i -X POST "<WORKER_URL>/uploads/presign" -H "Content-Type: application/json" -d '{"kind":"video","visibility":"PUBLIC","videoId":"test1","contentType":"video/mp4","sizeBytes":1024}'

# Cross-user private read MUST return 403
curl.exe -i "<WORKER_URL>/media/url?key=private/videos/<USER_A_UID>/test1/video.mp4" -H "Authorization: Bearer <ID_TOKEN_B>"

# HTTP Range seeking MUST return 206 Partial Content
curl.exe -i -H "Range: bytes=0-1023" "<WORKER_URL>/media/public/videos/<USER_A_UID>/test1/video.mp4"
```

## 5. Run Worker Unit Tests (Local PC with Node 20+)

```powershell
cd cloudflare_r2_worker
npm test
```
