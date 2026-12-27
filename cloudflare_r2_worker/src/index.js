/**
 * VYRO Cloudflare R2 Media Worker
 * Keeps Firebase project gen-lang-client-0516669493 on Spark (FREE).
 * Zero third-party runtime dependencies — uses native Web Crypto API.
 *
 * Required secrets (configure via `wrangler secret put`):
 *   - R2_ACCOUNT_ID
 *   - R2_ACCESS_KEY_ID
 *   - R2_SECRET_ACCESS_KEY
 *   - SIGNING_SECRET
 *
 * Non-secret vars (in wrangler.toml):
 *   - FIREBASE_PROJECT_ID (gen-lang-client-0516669493)
 *   - R2_BUCKET_NAME      (vyro-media)
 *   - ALLOWED_ORIGINS     (optional comma-separated list; empty for Android-only)
 *   - PUBLIC_MEDIA_BASE_URL (optional HTTPS CDN domain for public/ objects only)
 */

export const MAX_VIDEO_BYTES = 250 * 1024 * 1024; // 250 MB
export const MAX_IMAGE_BYTES = 10 * 1024 * 1024;  // 10 MB
export const PRESIGN_UPLOAD_TTL_SEC = 900;        // 15 minutes
export const PRESIGN_GET_TTL_SEC = 1800;          // 30 minutes
export const PLAYBACK_TOKEN_TTL_SEC = 1800;       // 30 minutes

const RATE_LIMIT_WINDOW_MS = 60_000;
const RATE_LIMIT_MAX_REQUESTS = 60;
const rateBuckets = new Map();

const GOOGLE_JWKS_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";

let cachedJwks = { keys: [], expiresAt: 0 };

export const ALLOWED_VIDEO_MIMES = new Set([
  "video/mp4",
  "video/webm",
  "video/quicktime",
  "video/x-matroska",
  "video/mkv",
  "video/3gpp",
  "video/mpeg",
]);

export const ALLOWED_IMAGE_MIMES = new Set([
  "image/jpeg",
  "image/jpg",
  "image/png",
  "image/webp",
  "image/gif",
  "image/heic",
  "image/heif",
]);

const SAFE_SEGMENT_RE = /^[a-zA-Z0-9_-]{1,128}$/;
const VIDEO_KEY_RE = /^(public|private|unlisted)\/videos\/([a-zA-Z0-9_-]{1,128})\/([a-zA-Z0-9_-]{1,128})\/video\.(mp4|webm|mov|mkv|3gp|mpg)$/;
const THUMB_KEY_RE = /^(public|private|unlisted)\/thumbnails\/([a-zA-Z0-9_-]{1,128})\/([a-zA-Z0-9_-]{1,128})\/thumb\.(jpg|png|webp|gif|heic|heif)$/;
const CHANNEL_KEY_RE = /^channels\/([a-zA-Z0-9_-]{1,128})\/media\/(avatar|banner)_[a-zA-Z0-9_-]{1,64}\.(jpg|png|webp|gif|heic|heif)$/;

const encoder = new TextEncoder();

export function guessExtension(mimeType, fallback) {
  const m = String(mimeType || "").toLowerCase();
  if (m.includes("webm")) return "webm";
  if (m.includes("quicktime") || m.includes("mov")) return "mov";
  if (m.includes("matroska") || m.includes("mkv")) return "mkv";
  if (m.includes("3gpp")) return "3gp";
  if (m.includes("mpeg")) return "mpg";
  if (m.includes("mp4")) return "mp4";
  if (m.includes("png")) return "png";
  if (m.includes("webp")) return "webp";
  if (m.includes("gif")) return "gif";
  if (m.includes("heic")) return "heic";
  if (m.includes("heif")) return "heif";
  if (m.includes("jpeg") || m.includes("jpg")) return "jpg";
  return fallback;
}

export function visibilityFolder(visibility) {
  const v = String(visibility || "").toUpperCase();
  if (v === "PUBLIC") return "public";
  if (v === "UNLISTED") return "unlisted";
  return "private";
}

export function parseObjectKey(key) {
  if (typeof key !== "string" || key.length === 0 || key.length > 400) return null;
  if (key.includes("..") || key.includes("\\") || key.startsWith("/") || key.includes("\0")) {
    return null;
  }
  let m = VIDEO_KEY_RE.exec(key);
  if (m) {
    return { visibility: m[1].toUpperCase(), kind: "video", ownerId: m[2], videoId: m[3], key };
  }
  m = THUMB_KEY_RE.exec(key);
  if (m) {
    return { visibility: m[1].toUpperCase(), kind: "thumbnail", ownerId: m[2], videoId: m[3], key };
  }
  m = CHANNEL_KEY_RE.exec(key);
  if (m) {
    return { visibility: "PUBLIC", kind: "channel", ownerId: m[1], prefix: m[2], key };
  }
  return null;
}

export function validateUploadRequest({ kind, visibility, videoId, prefix, contentType, sizeBytes, ownerId }) {
  if (!SAFE_SEGMENT_RE.test(ownerId || "")) {
    return { error: "Invalid authenticated user ID." };
  }
  const normalizedKind = String(kind || "").toLowerCase();
  const mime = String(contentType || "").toLowerCase().trim();
  const size = Number(sizeBytes);

  if (!Number.isSafeInteger(size) || size <= 0) {
    return { error: "File size must be a positive integer." };
  }

  if (normalizedKind === "video") {
    if (!ALLOWED_VIDEO_MIMES.has(mime)) {
      return { error: `Unsupported video format (${mime || "unknown"}).` };
    }
    if (size > MAX_VIDEO_BYTES) {
      return { error: "Video exceeds the 250 MB upload limit.", status: 413 };
    }
    if (!SAFE_SEGMENT_RE.test(videoId || "")) {
      return { error: "Invalid videoId." };
    }
    const visUpper = String(visibility || "").toUpperCase();
    if (!["PUBLIC", "PRIVATE", "UNLISTED"].includes(visUpper)) {
      return { error: "Invalid visibility. Must be PUBLIC, PRIVATE, or UNLISTED." };
    }
    const folder = visibilityFolder(visUpper);
    const ext = guessExtension(mime, "mp4");
    return {
      objectKey: `${folder}/videos/${ownerId}/${videoId}/video.${ext}`,
      mime,
      size,
      visibility: visUpper,
      kind: "video",
      maxBytes: MAX_VIDEO_BYTES,
    };
  }

  if (normalizedKind === "thumbnail") {
    if (!ALLOWED_IMAGE_MIMES.has(mime)) {
      return { error: `Unsupported thumbnail format (${mime || "unknown"}).` };
    }
    if (size > MAX_IMAGE_BYTES) {
      return { error: "Thumbnail exceeds the 10 MB upload limit.", status: 413 };
    }
    if (!SAFE_SEGMENT_RE.test(videoId || "")) {
      return { error: "Invalid videoId." };
    }
    const visUpper = String(visibility || "").toUpperCase();
    if (!["PUBLIC", "PRIVATE", "UNLISTED"].includes(visUpper)) {
      return { error: "Invalid visibility. Must be PUBLIC, PRIVATE, or UNLISTED." };
    }
    const folder = visibilityFolder(visUpper);
    const ext = guessExtension(mime, "jpg");
    return {
      objectKey: `${folder}/thumbnails/${ownerId}/${videoId}/thumb.${ext}`,
      mime,
      size,
      visibility: visUpper,
      kind: "thumbnail",
      maxBytes: MAX_IMAGE_BYTES,
    };
  }

  if (normalizedKind === "channel") {
    if (!ALLOWED_IMAGE_MIMES.has(mime)) {
      return { error: `Unsupported image format (${mime || "unknown"}).` };
    }
    if (size > MAX_IMAGE_BYTES) {
      return { error: "Image exceeds the 10 MB upload limit.", status: 413 };
    }
    const safePrefix = String(prefix || "").toLowerCase();
    if (safePrefix !== "avatar" && safePrefix !== "banner") {
      return { error: "Invalid channel media prefix. Use avatar or banner." };
    }
    const ext = guessExtension(mime, "jpg");
    const uniqueId = crypto.randomUUID().replace(/-/g, "");
    return {
      objectKey: `channels/${ownerId}/media/${safePrefix}_${uniqueId}.${ext}`,
      mime,
      size,
      visibility: "PUBLIC",
      kind: "channel",
      maxBytes: MAX_IMAGE_BYTES,
    };
  }

  return { error: "Invalid upload kind. Must be video, thumbnail, or channel." };
}

function base64UrlToBytes(str) {
  const padded = str.replace(/-/g, "+").replace(/_/g, "/").padEnd(Math.ceil(str.length / 4) * 4, "=");
  const bin = atob(padded);
  const bytes = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
  return bytes;
}

function bytesToBase64Url(bytes) {
  let bin = "";
  const arr = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
  for (let i = 0; i < arr.length; i++) bin += String.fromCharCode(arr[i]);
  return btoa(bin).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function bytesToHex(bytes) {
  const arr = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
  return Array.from(arr, (b) => b.toString(16).padStart(2, "0")).join("");
}

function encodeRfc3986(str) {
  return encodeURIComponent(str).replace(/[!'()*]/g, (c) => "%" + c.charCodeAt(0).toString(16).toUpperCase());
}

function encodePathSegments(key) {
  return key.split("/").map(encodeRfc3986).join("/");
}

async function sha256Hex(data) {
  const buf = typeof data === "string" ? encoder.encode(data) : data;
  const hash = await crypto.subtle.digest("SHA-256", buf);
  return bytesToHex(hash);
}

async function hmacSha256(keyBytes, message) {
  const key = await crypto.subtle.importKey(
    "raw",
    typeof keyBytes === "string" ? encoder.encode(keyBytes) : keyBytes,
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign", "verify"],
  );
  const sig = await crypto.subtle.sign("HMAC", key, encoder.encode(message));
  return new Uint8Array(sig);
}

export async function signShareToken(secret, objectKey, scope = "unlisted") {
  const payload = `${scope}:${objectKey}`;
  const sig = await hmacSha256(secret, payload);
  return bytesToBase64Url(sig);
}

export async function verifyShareToken(secret, objectKey, token, scope = "unlisted") {
  if (!secret || !objectKey || !token || typeof token !== "string") return false;
  try {
    const key = await crypto.subtle.importKey(
      "raw",
      encoder.encode(secret),
      { name: "HMAC", hash: "SHA-256" },
      false,
      ["verify"],
    );
    const sigBytes = base64UrlToBytes(token);
    return await crypto.subtle.verify("HMAC", key, sigBytes, encoder.encode(`${scope}:${objectKey}`));
  } catch {
    return false;
  }
}

export async function presignR2Url({
  accountId,
  accessKeyId,
  secretAccessKey,
  bucketName,
  objectKey,
  method,
  expiresSec,
  contentType = null,
  contentLength = null,
  now = new Date(),
}) {
  const host = `${accountId}.r2.cloudflarestorage.com`;
  const region = "auto";
  const service = "s3";
  const amzDate = now.toISOString().replace(/[:-]|\.\d{3}/g, "");
  const dateStamp = amzDate.slice(0, 8);
  const credentialScope = `${dateStamp}/${region}/${service}/aws4_request`;
  const canonicalUri = `/${encodeRfc3986(bucketName)}/${encodePathSegments(objectKey)}`;

  const headersToSign = { host };
  if (method === "PUT" && contentType) {
    headersToSign["content-type"] = contentType;
  }
  if (method === "PUT" && Number.isSafeInteger(contentLength) && contentLength > 0) {
    headersToSign["content-length"] = String(contentLength);
  }

  const sortedHeaderNames = Object.keys(headersToSign).sort();
  const canonicalHeaders = sortedHeaderNames.map((k) => `${k}:${headersToSign[k]}\n`).join("");
  const signedHeaders = sortedHeaderNames.join(";");

  const queryParams = {
    "X-Amz-Algorithm": "AWS4-HMAC-SHA256",
    "X-Amz-Credential": `${accessKeyId}/${credentialScope}`,
    "X-Amz-Date": amzDate,
    "X-Amz-Expires": String(expiresSec),
    "X-Amz-SignedHeaders": signedHeaders,
  };
  const canonicalQuery = Object.keys(queryParams)
    .sort()
    .map((k) => `${encodeRfc3986(k)}=${encodeRfc3986(queryParams[k])}`)
    .join("&");

  const canonicalRequest = [
    method,
    canonicalUri,
    canonicalQuery,
    canonicalHeaders,
    signedHeaders,
    "UNSIGNED-PAYLOAD",
  ].join("\n");

  const stringToSign = [
    "AWS4-HMAC-SHA256",
    amzDate,
    credentialScope,
    await sha256Hex(canonicalRequest),
  ].join("\n");

  const kDate = await hmacSha256(`AWS4${secretAccessKey}`, dateStamp);
  const kRegion = await hmacSha256(kDate, region);
  const kService = await hmacSha256(kRegion, service);
  const kSigning = await hmacSha256(kService, "aws4_request");
  const signature = bytesToHex(await hmacSha256(kSigning, stringToSign));

  return `https://${host}${canonicalUri}?${canonicalQuery}&X-Amz-Signature=${signature}`;
}

async function getGoogleJwks() {
  const now = Date.now();
  if (cachedJwks.keys.length > 0 && cachedJwks.expiresAt > now) {
    return cachedJwks.keys;
  }
  const resp = await fetch(GOOGLE_JWKS_URL);
  if (!resp.ok) {
    throw new Error(`Unable to fetch Firebase JWKS (${resp.status}).`);
  }
  const cc = resp.headers.get("Cache-Control") || "";
  const maxAgeMatch = /max-age=(\d+)/i.exec(cc);
  const maxAgeSec = maxAgeMatch ? Math.min(Number(maxAgeMatch[1]), 3600) : 300;
  const body = await resp.json();
  if (!Array.isArray(body.keys)) {
    throw new Error("Invalid Firebase JWKS response.");
  }
  cachedJwks = { keys: body.keys, expiresAt: now + maxAgeSec * 1000 };
  return cachedJwks.keys;
}

async function verifyFirebaseIdToken(request, env) {
  const authHeader = request.headers.get("Authorization") || "";
  if (!authHeader.startsWith("Bearer ")) {
    return null;
  }
  const token = authHeader.slice(7).trim();
  const parts = token.split(".");
  if (parts.length !== 3) return null;

  const projectId = env.FIREBASE_PROJECT_ID;
  if (!projectId) {
    throw new Error("FIREBASE_PROJECT_ID is not configured.");
  }

  let header;
  let payload;
  try {
    header = JSON.parse(new TextDecoder().decode(base64UrlToBytes(parts[0])));
    payload = JSON.parse(new TextDecoder().decode(base64UrlToBytes(parts[1])));
  } catch {
    return null;
  }

  if (header.alg !== "RS256" || typeof header.kid !== "string") return null;

  const nowSec = Math.floor(Date.now() / 1000);
  if (payload.aud !== projectId) return null;
  if (payload.iss !== `https://securetoken.google.com/${projectId}`) return null;
  if (typeof payload.sub !== "string" || !SAFE_SEGMENT_RE.test(payload.sub)) return null;
  if (typeof payload.exp !== "number" || payload.exp <= nowSec) return null;
  if (typeof payload.iat !== "number" || payload.iat > nowSec + 60) return null;
  if (typeof payload.auth_time === "number" && payload.auth_time > nowSec + 60) return null;

  const keys = await getGoogleJwks();
  const jwk = keys.find((k) => k.kid === header.kid);
  if (!jwk) return null;

  const cryptoKey = await crypto.subtle.importKey(
    "jwk",
    jwk,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["verify"],
  );
  const signedData = encoder.encode(`${parts[0]}.${parts[1]}`);
  const signature = base64UrlToBytes(parts[2]);
  const valid = await crypto.subtle.verify("RSASSA-PKCS1-v1_5", cryptoKey, signature, signedData);
  if (!valid) return null;

  return {
    uid: payload.sub,
    email: typeof payload.email === "string" ? payload.email : null,
    emailVerified: payload.email_verified === true,
  };
}

function checkRateLimit(uid) {
  const now = Date.now();
  const entry = rateBuckets.get(uid);
  if (!entry || entry.resetAt <= now) {
    rateBuckets.set(uid, { count: 1, resetAt: now + RATE_LIMIT_WINDOW_MS });
    return true;
  }
  if (entry.count >= RATE_LIMIT_MAX_REQUESTS) {
    return false;
  }
  entry.count += 1;
  return true;
}

function buildSecurityHeaders(request, env, extra = {}) {
  const headers = {
    "X-Content-Type-Options": "nosniff",
    "Referrer-Policy": "no-referrer",
    ...extra,
  };
  const origin = request.headers.get("Origin");
  const allowed = String(env.ALLOWED_ORIGINS || "")
    .split(",")
    .map((s) => s.trim())
    .filter(Boolean);
  if (origin && allowed.includes(origin)) {
    headers["Access-Control-Allow-Origin"] = origin;
    headers["Vary"] = "Origin";
    headers["Access-Control-Allow-Headers"] = "Authorization, Content-Type, Range";
    headers["Access-Control-Allow-Methods"] = "GET, HEAD, POST, DELETE, OPTIONS";
  }
  return headers;
}

function jsonResponse(request, env, status, body) {
  return new Response(JSON.stringify(body), {
    status,
    headers: buildSecurityHeaders(request, env, {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
    }),
  });
}

function ensureSecretsConfigured(env) {
  const missing = [];
  if (!env.R2_ACCOUNT_ID) missing.push("R2_ACCOUNT_ID");
  if (!env.R2_ACCESS_KEY_ID) missing.push("R2_ACCESS_KEY_ID");
  if (!env.R2_SECRET_ACCESS_KEY) missing.push("R2_SECRET_ACCESS_KEY");
  if (!env.SIGNING_SECRET) missing.push("SIGNING_SECRET");
  if (!env.R2_BUCKET_NAME) missing.push("R2_BUCKET_NAME");
  if (!env.FIREBASE_PROJECT_ID) missing.push("FIREBASE_PROJECT_ID");
  return missing;
}

function buildCanonicalMediaUrl(origin, env, objectKey, visibility, shareToken = null) {
  const publicBase = String(env.PUBLIC_MEDIA_BASE_URL || "").trim().replace(/\/+$/, "");
  if (visibility === "PUBLIC" && publicBase.startsWith("https://")) {
    return `${publicBase}/${encodePathSegments(objectKey)}`;
  }
  const base = `${origin}/media/${encodePathSegments(objectKey)}`;
  if (visibility === "UNLISTED" && shareToken) {
    return `${base}?shareToken=${encodeURIComponent(shareToken)}`;
  }
  return base;
}

function parseRangeHeader(rangeHeader, totalSize) {
  if (!rangeHeader || !rangeHeader.startsWith("bytes=")) return null;
  const spec = rangeHeader.slice(6).trim();
  if (spec.includes(",")) return null; // Reject multi-range complexity
  const [startStr, endStr] = spec.split("-");
  if (startStr === "" && endStr === "") return null;

  let start;
  let end;
  if (startStr === "") {
    const suffix = Number(endStr);
    if (!Number.isSafeInteger(suffix) || suffix <= 0) return null;
    start = Math.max(0, totalSize - suffix);
    end = totalSize - 1;
  } else {
    start = Number(startStr);
    end = endStr === "" ? totalSize - 1 : Number(endStr);
    if (!Number.isSafeInteger(start) || !Number.isSafeInteger(end)) return null;
    if (start < 0 || start >= totalSize || end < start) return null;
    end = Math.min(end, totalSize - 1);
  }
  return { offset: start, length: end - start + 1, end };
}

async function authorizeRead(request, env, parsed, shareToken) {
  if (parsed.visibility === "PUBLIC") {
    return { authorized: true, isOwner: false };
  }
  if (parsed.visibility === "UNLISTED" && shareToken) {
    const valid = await verifyShareToken(env.SIGNING_SECRET, parsed.key, shareToken, "unlisted");
    if (valid) return { authorized: true, isOwner: false };
  }
  const auth = await verifyFirebaseIdToken(request, env);
  if (!auth) {
    return { authorized: false, status: 401, error: "Authentication required." };
  }
  if (auth.uid !== parsed.ownerId) {
    return { authorized: false, status: 403, error: "Access denied for this media object." };
  }
  return { authorized: true, isOwner: true, uid: auth.uid };
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const { pathname } = url;

    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: buildSecurityHeaders(request, env) });
    }

    try {
      // 1. Health endpoint (non-secret status only)
      if (request.method === "GET" && pathname === "/health") {
        const missing = ensureSecretsConfigured(env);
        return jsonResponse(request, env, 200, {
          ok: missing.length === 0 && Boolean(env.VYRO_MEDIA),
          service: "vyro-r2-media",
          projectId: env.FIREBASE_PROJECT_ID || "",
          configured: missing.length === 0 && Boolean(env.VYRO_MEDIA),
          missingConfig: missing,
        });
      }

      const missing = ensureSecretsConfigured(env);
      if (missing.length > 0 || !env.VYRO_MEDIA) {
        return jsonResponse(request, env, 503, {
          error: "R2 Worker is not fully configured yet.",
          missingSecrets: missing,
        });
      }

      // 2. Create short-lived presigned PUT URL (supports up to 250 MB directly to R2)
      if (request.method === "POST" && pathname === "/uploads/presign") {
        const auth = await verifyFirebaseIdToken(request, env);
        if (!auth) {
          return jsonResponse(request, env, 401, { error: "Valid Firebase ID token required." });
        }
        if (!checkRateLimit(auth.uid)) {
          return jsonResponse(request, env, 429, { error: "Too many requests. Please wait a minute." });
        }
        let body;
        try {
          body = await request.json();
        } catch {
          return jsonResponse(request, env, 400, { error: "Invalid JSON body." });
        }
        const validated = validateUploadRequest({
          kind: body.kind,
          visibility: body.visibility,
          videoId: body.videoId,
          prefix: body.prefix,
          contentType: body.contentType,
          sizeBytes: body.sizeBytes,
          ownerId: auth.uid, // strictly derived from verified JWT
        });
        if (validated.error) {
          return jsonResponse(request, env, validated.status || 400, { error: validated.error });
        }

        const uploadUrl = await presignR2Url({
          accountId: env.R2_ACCOUNT_ID,
          accessKeyId: env.R2_ACCESS_KEY_ID,
          secretAccessKey: env.R2_SECRET_ACCESS_KEY,
          bucketName: env.R2_BUCKET_NAME,
          objectKey: validated.objectKey,
          method: "PUT",
          expiresSec: PRESIGN_UPLOAD_TTL_SEC,
          contentType: validated.mime,
          contentLength: validated.size,
        });

        const shareToken = validated.visibility === "UNLISTED"
          ? await signShareToken(env.SIGNING_SECRET, validated.objectKey, "unlisted")
          : null;
        const canonicalMediaUrl = buildCanonicalMediaUrl(
          url.origin,
          env,
          validated.objectKey,
          validated.visibility,
          shareToken,
        );

        return jsonResponse(request, env, 200, {
          objectKey: validated.objectKey,
          uploadUrl,
          expiresInSec: PRESIGN_UPLOAD_TTL_SEC,
          requiredHeaders: {
            "Content-Type": validated.mime,
          },
          canonicalMediaUrl,
        });
      }

      // 3. Post-upload verification (HEAD check in R2; removes invalid objects)
      if (request.method === "POST" && pathname === "/uploads/complete") {
        const auth = await verifyFirebaseIdToken(request, env);
        if (!auth) {
          return jsonResponse(request, env, 401, { error: "Valid Firebase ID token required." });
        }
        let body;
        try {
          body = await request.json();
        } catch {
          return jsonResponse(request, env, 400, { error: "Invalid JSON body." });
        }
        const parsed = parseObjectKey(body.objectKey);
        if (!parsed) {
          return jsonResponse(request, env, 400, { error: "Invalid objectKey." });
        }
        if (parsed.ownerId !== auth.uid) {
          return jsonResponse(request, env, 403, { error: "Cannot finalize another user's upload." });
        }

        const head = await env.VYRO_MEDIA.head(parsed.key);
        if (!head) {
          return jsonResponse(request, env, 404, { error: "Uploaded object not found in R2." });
        }
        const maxAllowed = parsed.kind === "video" ? MAX_VIDEO_BYTES : MAX_IMAGE_BYTES;
        const allowedMimes = parsed.kind === "video" ? ALLOWED_VIDEO_MIMES : ALLOWED_IMAGE_MIMES;
        const actualMime = String(head.httpMetadata?.contentType || "").toLowerCase();

        if (head.size <= 0 || head.size > maxAllowed || (actualMime && !allowedMimes.has(actualMime))) {
          await env.VYRO_MEDIA.delete(parsed.key);
          return jsonResponse(request, env, 400, {
            error: "Uploaded file failed server size or MIME validation and was removed.",
          });
        }

        const shareToken = parsed.visibility === "UNLISTED"
          ? await signShareToken(env.SIGNING_SECRET, parsed.key, "unlisted")
          : null;
        const canonicalMediaUrl = buildCanonicalMediaUrl(
          url.origin,
          env,
          parsed.key,
          parsed.visibility,
          shareToken,
        );

        return jsonResponse(request, env, 200, {
          verified: true,
          objectKey: parsed.key,
          sizeBytes: head.size,
          contentType: actualMime || (parsed.kind === "video" ? "video/mp4" : "image/jpeg"),
          canonicalMediaUrl,
          shareToken,
        });
      }

      // 4. Short-lived signed playback URL resolver (direct R2 Range playback)
      if (request.method === "GET" && pathname === "/media/url") {
        const key = url.searchParams.get("key") || "";
        const shareToken = url.searchParams.get("shareToken") || null;
        const parsed = parseObjectKey(key);
        if (!parsed) {
          return jsonResponse(request, env, 400, { error: "Invalid object key." });
        }
        const access = await authorizeRead(request, env, parsed, shareToken);
        if (!access.authorized) {
          return jsonResponse(request, env, access.status, { error: access.error });
        }

        if (parsed.visibility === "PUBLIC") {
          return jsonResponse(request, env, 200, {
            playbackUrl: buildCanonicalMediaUrl(url.origin, env, parsed.key, "PUBLIC"),
            expiresInSec: 0,
            isShortLived: false,
          });
        }

        const signedGetUrl = await presignR2Url({
          accountId: env.R2_ACCOUNT_ID,
          accessKeyId: env.R2_ACCESS_KEY_ID,
          secretAccessKey: env.R2_SECRET_ACCESS_KEY,
          bucketName: env.R2_BUCKET_NAME,
          objectKey: parsed.key,
          method: "GET",
          expiresSec: PRESIGN_GET_TTL_SEC,
        });

        return jsonResponse(request, env, 200, {
          playbackUrl: signedGetUrl,
          expiresInSec: PRESIGN_GET_TTL_SEC,
          isShortLived: true,
        });
      }

      // 5. Direct media streaming route with full HTTP Range (206 Partial Content) support
      if ((request.method === "GET" || request.method === "HEAD") && pathname.startsWith("/media/")) {
        const rawKey = pathname.slice("/media/".length);
        let decodedKey;
        try {
          decodedKey = decodeURIComponent(rawKey);
        } catch {
          return jsonResponse(request, env, 400, { error: "Malformed media key encoding." });
        }
        const parsed = parseObjectKey(decodedKey);
        if (!parsed) {
          return jsonResponse(request, env, 400, { error: "Invalid media key." });
        }
        const shareToken = url.searchParams.get("shareToken") || null;
        const access = await authorizeRead(request, env, parsed, shareToken);
        if (!access.authorized) {
          return jsonResponse(request, env, access.status, { error: access.error });
        }

        const head = await env.VYRO_MEDIA.head(parsed.key);
        if (!head) {
          return jsonResponse(request, env, 404, { error: "Media not found." });
        }

        const contentType = head.httpMetadata?.contentType || "application/octet-stream";
        const cacheControl = parsed.visibility === "PUBLIC"
          ? "public, max-age=86400"
          : "private, no-store";
        const baseHeaders = buildSecurityHeaders(request, env, {
          "Content-Type": contentType,
          "Accept-Ranges": "bytes",
          "Cache-Control": cacheControl,
          "ETag": head.httpEtag,
        });

        const rangeHeader = request.headers.get("Range");
        if (rangeHeader) {
          const parsedRange = parseRangeHeader(rangeHeader, head.size);
          if (!parsedRange) {
            return new Response(null, {
              status: 416,
              headers: { ...baseHeaders, "Content-Range": `bytes */${head.size}` },
            });
          }
          const rangeHeaders = {
            ...baseHeaders,
            "Content-Length": String(parsedRange.length),
            "Content-Range": `bytes ${parsedRange.offset}-${parsedRange.end}/${head.size}`,
          };
          if (request.method === "HEAD") {
            return new Response(null, { status: 206, headers: rangeHeaders });
          }
          const obj = await env.VYRO_MEDIA.get(parsed.key, {
            range: { offset: parsedRange.offset, length: parsedRange.length },
          });
          if (!obj) {
            return jsonResponse(request, env, 404, { error: "Media not found." });
          }
          return new Response(obj.body, { status: 206, headers: rangeHeaders });
        }

        const fullHeaders = {
          ...baseHeaders,
          "Content-Length": String(head.size),
        };
        if (request.method === "HEAD") {
          return new Response(null, { status: 200, headers: fullHeaders });
        }
        const obj = await env.VYRO_MEDIA.get(parsed.key);
        if (!obj) {
          return jsonResponse(request, env, 404, { error: "Media not found." });
        }
        return new Response(obj.body, { status: 200, headers: fullHeaders });
      }

      // 6. Owner-only authenticated deletion
      if (request.method === "DELETE" && pathname === "/media") {
        const auth = await verifyFirebaseIdToken(request, env);
        if (!auth) {
          return jsonResponse(request, env, 401, { error: "Valid Firebase ID token required." });
        }
        if (!checkRateLimit(auth.uid)) {
          return jsonResponse(request, env, 429, { error: "Too many requests." });
        }
        let key = url.searchParams.get("key") || "";
        if (!key) {
          try {
            const body = await request.json();
            key = String(body.objectKey || "");
          } catch {
            return jsonResponse(request, env, 400, { error: "Missing objectKey." });
          }
        }
        const parsed = parseObjectKey(key);
        if (!parsed) {
          return jsonResponse(request, env, 400, { error: "Invalid objectKey." });
        }
        if (parsed.ownerId !== auth.uid) {
          return jsonResponse(request, env, 403, { error: "Cannot delete another user's media." });
        }
        await env.VYRO_MEDIA.delete(parsed.key);
        return jsonResponse(request, env, 200, { deleted: true, objectKey: parsed.key });
      }

      return jsonResponse(request, env, 404, { error: "Not found." });
    } catch (err) {
      // Do not log secrets, presigned query strings, or auth headers.
      console.error("Worker error:", err instanceof Error ? err.message : "unknown");
      return jsonResponse(request, env, 500, { error: "Internal server error." });
    }
  },
};
