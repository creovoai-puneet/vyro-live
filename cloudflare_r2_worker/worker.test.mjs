import assert from "node:assert/strict";
import test from "node:test";
import worker, {
  MAX_IMAGE_BYTES,
  MAX_VIDEO_BYTES,
  parseObjectKey,
  presignR2Url,
  signShareToken,
  validateUploadRequest,
  verifyShareToken,
} from "./src/index.js";

test("parseObjectKey accepts all 7 valid VYRO storage paths", () => {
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
  for (const key of valid) {
    assert.ok(parseObjectKey(key), `Expected valid key: ${key}`);
  }
});

test("parseObjectKey rejects path traversal, wrong extensions, and invalid prefixes", () => {
  const invalid = [
    "../private/videos/user_1/vid_1/video.mp4",
    "/public/videos/user_1/vid_1/video.mp4",
    "public/videos/user_1/../vid_1/video.mp4",
    "public\\videos\\user_1\\vid_1\\video.mp4",
    "public/videos/user_1/vid_1/video.svg",
    "public/thumbnails/user_1/vid_1/thumb.svg",
    "admin/videos/user_1/vid_1/video.mp4",
    "channels/user_1/media/hack_123.exe",
  ];
  for (const key of invalid) {
    assert.equal(parseObjectKey(key), null, `Expected rejected key: ${key}`);
  }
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

  const tooLargeVideo = validateUploadRequest({
    kind: "video",
    visibility: "PUBLIC",
    videoId: "vid_100",
    contentType: "video/mp4",
    sizeBytes: MAX_VIDEO_BYTES + 1,
    ownerId: "uid_abc",
  });
  assert.equal(tooLargeVideo.status, 413);

  const svgThumb = validateUploadRequest({
    kind: "thumbnail",
    visibility: "PUBLIC",
    videoId: "vid_100",
    contentType: "image/svg+xml",
    sizeBytes: 1024,
    ownerId: "uid_abc",
  });
  assert.ok(svgThumb.error);

  const tooLargeImage = validateUploadRequest({
    kind: "channel",
    prefix: "avatar",
    contentType: "image/png",
    sizeBytes: MAX_IMAGE_BYTES + 1,
    ownerId: "uid_abc",
  });
  assert.equal(tooLargeImage.status, 413);
});

test("HMAC share token verifies matching objectKey and rejects tampered key/token", async () => {
  const secret = "test-signing-secret-32-bytes-minimum";
  const key = "unlisted/videos/u1/v1/video.mp4";
  const token = await signShareToken(secret, key, "unlisted");
  assert.equal(await verifyShareToken(secret, key, token, "unlisted"), true);
  assert.equal(await verifyShareToken(secret, "unlisted/videos/u1/v2/video.mp4", token, "unlisted"), false);
  assert.equal(await verifyShareToken(secret, key, "tampered-token", "unlisted"), false);
});

test("presignR2Url produces valid AWS4-HMAC-SHA256 R2 endpoint URL", async () => {
  const url = await presignR2Url({
    accountId: "acct123",
    accessKeyId: "akid123",
    secretAccessKey: "secret123",
    bucketName: "vyro-media",
    objectKey: "private/videos/u1/v1/video.mp4",
    method: "PUT",
    expiresSec: 900,
    contentType: "video/mp4",
    contentLength: 1024,
    now: new Date("2026-01-01T00:00:00.000Z"),
  });
  assert.ok(url.startsWith("https://acct123.r2.cloudflarestorage.com/vyro-media/private/videos/u1/v1/video.mp4?"));
  assert.ok(url.includes("X-Amz-Algorithm=AWS4-HMAC-SHA256"));
  assert.ok(url.includes("X-Amz-Expires=900"));
  assert.ok(url.includes("X-Amz-SignedHeaders=content-length%3Bcontent-type%3Bhost"));
  assert.ok(url.includes("X-Amz-Signature="));
});

test("unauthenticated write/delete/private-read requests are denied", async () => {
  const mockEnv = {
    FIREBASE_PROJECT_ID: "gen-lang-client-0516669493",
    R2_BUCKET_NAME: "vyro-media",
    R2_ACCOUNT_ID: "acct",
    R2_ACCESS_KEY_ID: "ak",
    R2_SECRET_ACCESS_KEY: "sk",
    SIGNING_SECRET: "sig",
    VYRO_MEDIA: {
      head: async () => null,
      get: async () => null,
      delete: async () => {},
    },
  };

  const presignResp = await worker.fetch(
    new Request("https://worker.example.com/uploads/presign", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ kind: "video", visibility: "PUBLIC", videoId: "v1", contentType: "video/mp4", sizeBytes: 1024 }),
    }),
    mockEnv,
  );
  assert.equal(presignResp.status, 401);

  const privateReadResp = await worker.fetch(
    new Request("https://worker.example.com/media/url?key=private/videos/u1/v1/video.mp4"),
    mockEnv,
  );
  assert.equal(privateReadResp.status, 401);

  const deleteResp = await worker.fetch(
    new Request("https://worker.example.com/media?key=public/videos/u1/v1/video.mp4", { method: "DELETE" }),
    mockEnv,
  );
  assert.equal(deleteResp.status, 401);

  const privateStreamResp = await worker.fetch(
    new Request("https://worker.example.com/media/private/videos/u1/v1/video.mp4"),
    mockEnv,
  );
  assert.equal(privateStreamResp.status, 401);
});

test("media streaming supports HTTP Range 206, 416 out-of-range, and unlisted shareToken", async () => {
  const sampleBytes = new TextEncoder().encode("0123456789ABCDEF");
  const mockEnv = {
    FIREBASE_PROJECT_ID: "gen-lang-client-0516669493",
    R2_BUCKET_NAME: "vyro-media",
    R2_ACCOUNT_ID: "acct",
    R2_ACCESS_KEY_ID: "ak",
    R2_SECRET_ACCESS_KEY: "sk",
    SIGNING_SECRET: "test-signing-secret-32-bytes-minimum",
    VYRO_MEDIA: {
      head: async (key) => {
        if (key === "public/videos/u1/v1/video.mp4" || key === "unlisted/videos/u1/v2/video.mp4") {
          return {
            size: sampleBytes.length,
            httpEtag: '"etag-123"',
            httpMetadata: { contentType: "video/mp4" },
          };
        }
        return null;
      },
      get: async (_key, opts) => {
        if (opts?.range) {
          const { offset, length } = opts.range;
          return { body: sampleBytes.slice(offset, offset + length) };
        }
        return { body: sampleBytes };
      },
      delete: async () => {},
    },
  };

  const rangeResp = await worker.fetch(
    new Request("https://worker.example.com/media/public/videos/u1/v1/video.mp4", {
      headers: { Range: "bytes=4-7" },
    }),
    mockEnv,
  );
  assert.equal(rangeResp.status, 206);
  assert.equal(rangeResp.headers.get("Accept-Ranges"), "bytes");
  assert.equal(rangeResp.headers.get("Content-Range"), "bytes 4-7/16");
  assert.equal(rangeResp.headers.get("Content-Length"), "4");
  assert.equal(rangeResp.headers.get("X-Content-Type-Options"), "nosniff");
  assert.equal(await rangeResp.text(), "4567");

  const badRangeResp = await worker.fetch(
    new Request("https://worker.example.com/media/public/videos/u1/v1/video.mp4", {
      headers: { Range: "bytes=99-120" },
    }),
    mockEnv,
  );
  assert.equal(badRangeResp.status, 416);

  // Unlisted requires either owner token or valid HMAC shareToken
  const deniedUnlisted = await worker.fetch(
    new Request("https://worker.example.com/media/unlisted/videos/u1/v2/video.mp4"),
    mockEnv,
  );
  assert.equal(deniedUnlisted.status, 401);

  const shareToken = await signShareToken(
    mockEnv.SIGNING_SECRET,
    "unlisted/videos/u1/v2/video.mp4",
    "unlisted",
  );
  const allowedUnlisted = await worker.fetch(
    new Request(`https://worker.example.com/media/unlisted/videos/u1/v2/video.mp4?shareToken=${encodeURIComponent(shareToken)}`, {
      headers: { Range: "bytes=0-3" },
    }),
    mockEnv,
  );
  assert.equal(allowedUnlisted.status, 206);
  assert.equal(await allowedUnlisted.text(), "0123");
});
