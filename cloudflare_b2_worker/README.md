# VYRO Backblaze B2 Media Worker (Card-Free Setup)

Keeps Firebase project **`gen-lang-client-0516669493`** on **Spark (FREE)** with Google Console login **`ghaintyaar5@gmail.com`**, using **Backblaze B2 (private bucket)** + **Cloudflare Workers Free** — **no credit card required** for either within free-tier limits.

The previous `cloudflare_r2_worker/` folder and Android `VyroStorageUploader` / `VyroR2Uploader` remain intact until B2 is tested.

## Verified Free-Tier Limits
- **Backblaze B2:** 10 GB permanent free storage, **no credit card required** for private buckets up to 10 GB, single S3 `PUT` supports up to **5 GiB** (easily covers VYRO's 250 MB video / 10 MB thumbnail caps), standard Class A/B/C API calls are free, and free egress up to **3× average monthly stored data** (or $0 egress when routed through Cloudflare Bandwidth Alliance partners).
- **Cloudflare Workers Free:** 100,000 requests/day, 10 ms CPU/invocation, 128 MB RAM, **no credit card required**. Presigned direct-to-B2 `PUT` URLs bypass the Worker's 100 MB request body limit for 250 MB videos.

## 1. Create Private Backblaze B2 Bucket (No Card Required)
1. Create a free account at `https://www.backblaze.com/sign-up/cloud-storage`.
2. Go to **B2 Cloud Storage → Buckets → Create a Bucket**:
   - Name: `vyro-media`
   - Files in Bucket are: **Private** (do **not** make public!)
   - Default Encryption: optional SSE-B2
3. Confirmed bucket **Endpoint**: `s3.us-east-005.backblazeb2.com` (`B2_REGION = "us-east-005"`).
4. Go to **Application Keys → Add a New Application Key**:
   - Name: `vyro-worker-key`
   - Allow access to Bucket(s): select **only `vyro-media`**
   - Type of Access: **Read and Write**
   - Save the shown **`keyID`** and **`applicationKey`** securely (never commit them or paste into Android code!).
5. Optional: Under **Bucket Settings → Lifecycle Settings**, choose **Keep only the last version of the file** to avoid hidden version storage eating into your 10 GB free quota.

## 2. Configure & Deploy Worker (Windows PowerShell)
1. Update `B2_REGION` and `B2_BUCKET_NAME` in `cloudflare_b2_worker/wrangler.toml` to match your bucket.
2. Run:
```powershell
cd cloudflare_b2_worker
npm install -g wrangler
wrangler login

# Set encrypted Worker secrets (never committed, never in Android APK)
wrangler secret put B2_KEY_ID
wrangler secret put B2_APPLICATION_KEY
# Generate a strong random 32+ byte secret and paste when prompted:
# [Convert]::ToBase64String((1..32 | ForEach-Object { Get-Random -Max 256 }))
wrangler secret put SIGNING_SECRET

wrangler deploy
```
Note your deployed HTTPS Worker URL (e.g. `https://vyro-b2-media.<subdomain>.workers.dev`).

## 3. Connect Android App
Set the **non-secret** HTTPS Worker URL as `B2_API_BASE_URL` in your Android build environment. Provider priority in `MainActivity.kt`:
1. `B2_API_BASE_URL` (Backblaze B2 via Worker — primary)
2. `R2_API_BASE_URL` (preserved R2 fallback)
3. `VyroStorageUploader` (preserved Firebase Storage fallback)

## 4. Test Commands
```powershell
cd cloudflare_b2_worker
npm test

# After deploying:
curl.exe "<WORKER_URL>/health"
curl.exe -i -X POST "<WORKER_URL>/uploads/presign" -H "Content-Type: application/json" -d '{"kind":"video","visibility":"PUBLIC","videoId":"t1","contentType":"video/mp4","sizeBytes":1024}'
curl.exe -i "<WORKER_URL>/media/url?key=private/videos/<USER_A_UID>/t1/video.mp4" -H "Authorization: Bearer <ID_TOKEN_B>"
curl.exe -i -H "Range: bytes=0-1023" "<WORKER_URL>/media/public/videos/<USER_A_UID>/t1/video.mp4"
```
