import assert from "node:assert/strict";
import test from "node:test";
import worker, {
  MAX_IMAGE_BYTES,
  MAX_VIDEO_BYTES,
  b2HostForRegion,
  parseObjectKey,
  presignB2Url,
  signShareToken,
  validateUploadRequest,
  verifyShareToken,
} from "./src/index.js";

test("b2HostForRegion derives strict Backblaze S3 host and rejects invalid regions", () => {
  assert.equal(b2HostForRegion("us-west-004"), "s3.us-west-004.backblazeb2.com");
  assert.equal(b2HostForRegion("eu-central-003"), "s3.eu-central-003.backblazeb2.com");
  assert.throws(() => b2HostForRegion("evil.com/path#"));
  assert.throws(() => b2HostForRegion("127.0.0.1"));
});

test("parseObjectKey accepts all 7 VYRO paths and rejects traversal/SVG", () => {
  const valid = [
    "public/videos/user_1/vid_1/video.mp4",
    "public/thumbnails/user_1/vid_1/thumb.jpg",
    "private/videos/user_1/vid_1/video.webm",
    "private/thumbnails/user_1/vid_1/thumb.png",
    "unlisted/videos/user_1/vid_1/video.mov",
    "unlisted/thumbnails/user_1/vid_1/thumb.webp",
    "channels/user_1/media/avatar_abc123.jpg",
    "channels/user_1/media/banner_def456.png",
  ];
  for (const key of valid) assert.ok(parseObjectKey(key), key);

  const invalid = [
    "../private/videos/user_1/vid_1/video.mp4",
    "/public/videos/user_1/vid_1/video.mp4",
    "public/videos/user_1/../vid_1/video.mp4",
    "public/thumbnails/user_1/vid_1/thumb.svg",
    "public\\videos\\user_1\\vid_1\\video.mp4",
    "admin/videos/user_1/vid_1/video.mp4",
  ];
  for (const key of invalid) assert.equal(parseObjectKey(key), null, key);
});

test("validateUploadRequest enforces MIME allowlist and 250 MB / 10 MB limits", () => {
  const okVideo = validateUploadRequest({
    kind: "video",
    visibility: "PRIVATE",
    videoId: "vid_100",
    contentType: "video/mp4",
    sizeBytes: MAX_VIDEO_BYTES,
    ownerId: "uid_abc",
  });
  assert.equal(okVideo.objectKey, "private/videos/uid_abc/vid_100/video.mp4");

  const tooBigVideo = validateUploadRequest({
    kind: "video",
    visibility: "PUBLIC",
    videoId: "vid_100",
    contentType: "video/mp4",
    sizeBytes: MAX_VIDEO_BYTES + 1,
    ownerId: "uid_abc",
  });
  assert.equal(tooBigVideo.status, 413);

  const svgThumb = validateUploadRequest({
    kind: "thumbnail",
    visibility: "PUBLIC",
    videoId: "vid_100",
    contentType: "image/svg+xml",
    sizeBytes: 1024,
    ownerId: "uid_abc",
  });
  assert.ok(svgThumb.error);

  const tooBigImg = validateUploadRequest({
    kind: "channel",
    prefix: "banner",
    contentType: "image/jpeg",
    sizeBytes: MAX_IMAGE_BYTES + 1,
    ownerId: "uid_abc",
  });
  assert.equal(tooBigImg.status, 413);
});

test("presignB2Url produces path-style AWS4-HMAC-SHA256 URL scoped to B2 region", async () => {
  const url = await presignB2Url({
    region: "us-east-005",
    keyId: "keyId123",
    applicationKey: "appKey456",
    bucketName: "vyro-media",
    objectKey: "private/videos/u1/v1/video.mp4",
    method: "PUT",
    expiresSec: 900,
    contentType: "video/mp4",
    contentLength: 262_144_000,
    now: new Date("2026-01-01T00:00:00.000Z"),
  });
  assert.ok(
    url.startsWith("https://s3.us-east-005.backblazeb2.com/vyro-media/private/videos/u1/v1/video.mp4?"),
  );
  assert.ok(url.includes("us-east-005%2Fs3%2Faws4_request"));
  assert.ok(url.includes("X-Amz-Expires=900"));
  assert.ok(url.includes("X-Amz-SignedHeaders=content-length%3Bcontent-type%3Bhost"));
  assert.ok(url.includes("X-Amz-Signature="));
});

test("HMAC share tokens reject tampered keys and tokens", async () => {
  const secret = "test-signing-secret-32-bytes-minimum";
  const key = "unlisted/videos/u1/v1/video.mp4";
  const token = await signShareToken(secret, key, "unlisted");
  assert.equal(await verifyShareToken(secret, key, token, "unlisted"), true);
  assert.equal(await verifyShareToken(secret, "unlisted/videos/u1/v2/video.mp4", token, "unlisted"), false);
  assert.equal(await verifyShareToken(secret, key, "bad-token", "unlisted"), false);
});

test("unauthenticated writes, deletes, and private/unlisted reads are denied with 401", async () => {
  const env = {
    FIREBASE_PROJECT_ID: "gen-lang-client-0516669493",
    B2_REGION: "us-east-005",
    B2_BUCKET_NAME: "vyro-media",
    B2_KEY_ID: "keyId",
    B2_APPLICATION_KEY: "appKey",
    SIGNING_SECRET: "test-signing-secret-32-bytes-minimum",
  };

  const healthResp = await worker.fetch(new Request("https://b2.example.com/health"), env);
  const health = await healthResp.json();
  assert.equal(health.ok, true);
  assert.equal(health.provider, "backblaze-b2");

  const presignResp = await worker.fetch(
    new Request("https://b2.example.com/uploads/presign", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ kind: "video", visibility: "PUBLIC", videoId: "v1", contentType: "video/mp4", sizeBytes: 1024 }),
    }),
    env,
  );
  assert.equal(presignResp.status, 401);

  const privateUrlResp = await worker.fetch(
    new Request("https://b2.example.com/media/url?key=private/videos/u1/v1/video.mp4"),
    env,
  );
  assert.equal(privateUrlResp.status, 401);

  const unlistedStreamResp = await worker.fetch(
    new Request("https://b2.example.com/media/unlisted/videos/u1/v1/video.mp4"),
    env,
  );
  assert.equal(unlistedStreamResp.status, 401);

  const delResp = await worker.fetch(
    new Request("https://b2.example.com/media?key=public/videos/u1/v1/video.mp4", { method: "DELETE" }),
    env,
  );
  assert.equal(delResp.status, 401);
});

test("streaming proxy forwards HTTP Range 206 and honors unlisted shareToken via signed B2 fetch", async () => {
  const originalFetch = globalThis.fetch;
  const payload = "0123456789ABCDEF";
  let seenAuth = "";
  let seenRange = "";

  globalThis.fetch = async (url, init) => {
    assert.ok(String(url).startsWith("https://s3.us-east-005.backblazeb2.com/vyro-media/"));
    const h = new Headers(init?.headers);
    seenAuth = h.get("Authorization") || "";
    seenRange = h.get("Range") || "";
    if (seenRange === "bytes=2-5") {
      return new Response(payload.slice(2, 6), {
        status: 206,
        headers: {
          "Content-Type": "video/mp4",
          "Content-Length": "4",
          "Content-Range": "bytes 2-5/16",
          ETag: '"b2-etag"',
        },
      });
    }
    return new Response(payload, { status: 200, headers: { "Content-Type": "video/mp4", "Content-Length": "16" } });
  };

  try {
    const env = {
      FIREBASE_PROJECT_ID: "gen-lang-client-0516669493",
      B2_REGION: "us-east-005",
      B2_BUCKET_NAME: "vyro-media",
      B2_KEY_ID: "keyId",
      B2_APPLICATION_KEY: "appKey",
      SIGNING_SECRET: "test-signing-secret-32-bytes-minimum",
    };
    const token = await signShareToken(env.SIGNING_SECRET, "unlisted/videos/u1/v2/video.mp4", "unlisted");
    const resp = await worker.fetch(
      new Request(
        `https://b2.example.com/media/unlisted/videos/u1/v2/video.mp4?shareToken=${encodeURIComponent(token)}`,
        { headers: { Range: "bytes=2-5" } },
      ),
      env,
    );
    assert.equal(resp.status, 206);
    assert.equal(resp.headers.get("Content-Range"), "bytes 2-5/16");
    assert.equal(resp.headers.get("X-Content-Type-Options"), "nosniff");
    assert.equal(resp.headers.get("Cache-Control"), "private, no-store");
    assert.equal(await resp.text(), "2345");
    assert.ok(seenAuth.startsWith("AWS4-HMAC-SHA256 Credential=keyId/"));
    assert.equal(seenRange, "bytes=2-5");
  } finally {
    globalThis.fetch = originalFetch;
  }
});
