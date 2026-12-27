# VYRO — Google Play Store Listing Assets

**Developer Display Name:** Puneet Takkar  
**Application ID:** `com.vyro.video`  
**Version:** `1.0` (`versionCode = 1`)  
**Target SDK:** 37 | **Min SDK:** 24  
**Primary Category:** Video Players & Editors  

---

## Store Metadata (Google Play Policy Compliant)

- **App Title** (4 / 30 characters, no emojis or buzzwords):  
  `VYRO`

- **Short Description** (74 / 80 characters):  
  `Stream long videos and Shorts, build your channel, and connect worldwide.`

- **Full Description** (plain-text draft ready for Play Console):
  ```
  VYRO is a global video-sharing and streaming platform built for creators and viewers everywhere. Discover long-form videos and vertical Shorts across 11 categories, subscribe to your favorite channels, and publish your own content directly from your Android device.

  KEY FEATURES
  • Smooth Video Streaming: Powered by Android Media3 ExoPlayer with fullscreen playback, speed control, quality track selection, and captions support.
  • Vertical Shorts Feed: Swipe through short-form videos with automatic looping playback, instant likes, creator links, and quick reporting.
  • Creator Channels: Build your channel with a custom name, handle, description, avatar, and banner.
  • Cloud Video Uploads: Pick videos and thumbnails with the zero-permission Android Photo Picker and upload directly to Firebase Storage with live progress, retry, and cancel controls.
  • Privacy & Visibility Controls: Choose Public, Unlisted (link-only), or Private (strictly owner-only) for every upload.
  • Social & Library Tools: Comment with replies, like/dislike, subscribe, manage Watch History, Watch Later, custom Playlists, and block/report controls.
  • Creator Studio & Monetization Readiness: Track real views, subscribers, watch hours, and uploads. Apply for the proposed 70/30 creator revenue-share program once eligible.
  • Global Language Support: Localized interface in English, Hindi, Punjabi, Spanish, Arabic, and French with Dark and Light themes.

  HONEST PLATFORM NOTES
  VYRO never generates fake views, fake subscribers, or simulated payouts. Advertising revenue and creator withdrawals only become active once verified server-side payouts are received.

  Developed by Puneet Takkar.
  ```

- **Release Notes (v1.0.0):**
  ```
  Initial release of VYRO:
  • Google Sign-In via Android Credential Manager
  • Home feed, Search, Shorts, and Media3 ExoPlayer video player
  • Real Firebase Storage video, thumbnail, avatar, and banner uploads with progress and retry
  • Creator channels, Studio metrics, playlists, comments, subscriptions, and safety reporting
  • Public, Unlisted, and Private visibility enforcement
  ```

---

## Bundled Visual Assets (Ready in `app/src/main/res/drawable/`)

| Asset Purpose | Workspace File | Play Console Spec & Notes |
| --- | --- | --- |
| High-res App Icon source | `app/src/main/res/drawable/img_vyro_icon_1798042203776.jpg` | Export/resize to **512 × 512 px PNG** (32-bit, no transparency rounding) for Play Console |
| Feature Graphic source | `app/src/main/res/drawable/img_playstore_feature_1798043004286.jpg` | Export/crop to **1024 × 500 px PNG/JPG** (no text baked into graphic; clean V-prism art) |
| Hero Banner art | `app/src/main/res/drawable/img_vyro_hero_banner_1798042203880.jpg` | Optional promotional / onboarding artwork |
| Default Channel Banner | `app/src/main/res/drawable/img_channel_banner_default_1798042203698.jpg` | Studio banner |
| Onboarding Illustration | `app/src/main/res/drawable/img_onboarding_creators_1798042203235.jpg` | Onboarding carousel visual |

> Note: Google Play requires **PNG/JPG exact pixel dimensions** (`512×512` icon, `1024×500` feature graphic) and at least **2 phone screenshots** captured from the real running app.

---

## Recommended Phone Screenshots Shot-List (1080 × 1920 px, 9:16)

Capture directly from a real Android device or emulator running the release build:
1. **Home Feed** — Personalized feed with VYRO wordmark, category filter chips, and published video cards.
2. **Video Player** — Media3 ExoPlayer playing a real remotely uploaded video with controls, likes, comments, and Subscribe button.
3. **Vertical Shorts Feed** — Full-screen Short playing with creator overlay and engagement actions.
4. **Upload Studio** — Video picked with Android Photo Picker, live upload progress bar, and visibility selector (`Public` / `Unlisted` / `Private`).
5. **Creator Channel** — Public channel page with custom banner, avatar, Videos/Shorts tabs, and subscriber count.
6. **Creator Studio** — Real Firestore-backed analytics cards and monetization eligibility tracker (70% creator / 30% platform).
