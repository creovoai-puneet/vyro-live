# VYRO Production Release & External Setup Checklist

Developer: **Puneet Takkar** | Package: **`com.vyro.video`** | Firebase Project: **`gen-lang-client-0516669493`**

---

## 1. Activate Firebase Storage & Deploy Security Rules
The project already references `gen-lang-client-0516669493.firebasestorage.app` in `app/google-services.json`, and hardened Storage rules live in `/storage.rules`.
1. Open **Firebase Console** → select project `gen-lang-client-0516669493`.
2. Go to **Build → Storage → Get Started** and activate the default bucket (`gen-lang-client-0516669493.firebasestorage.app`).
3. Deploy rules from your local workstation (with Firebase CLI authenticated):
   ```bash
   firebase deploy --only storage,firestore:rules
   ```
   Or paste `/storage.rules` directly into **Storage → Rules** and click **Publish**.
4. Verify in Firebase Console → **App Check** → enable **Play Integrity** for Android when ready for production.

---

## 2. Generate Your Real Upload Keystore & Build Signed AAB
**Never** commit your keystore or passwords to Git, and **never** use fake credentials.

1. Generate your upload keystore locally (keep a secure backup!):
   ```bash
   keytool -genkeypair -v \
     -keystore my-upload-key.jks \
     -alias upload \
     -keyalg RSA -keysize 2048 -validity 10000
   ```
2. Export your SHA-1 & SHA-256 fingerprints and add them to **Firebase Console → Project Settings → Your Apps (`com.vyro.video`)** so Google Sign-In works for Play-signed releases (also add the Google Play App Signing SHA-1 after enrolling in Play App Signing!):
   ```bash
   keytool -list -v -keystore my-upload-key.jks -alias upload
   ```
3. Provide the existing Gradle `release` signing environment variables (already wired in `app/build.gradle.kts` without modifying `signingConfigs`):
   - `KEYSTORE_PATH` → full path to `my-upload-key.jks`
   - `STORE_PASSWORD` → your keystore password
   - `KEY_PASSWORD` → your key password
4. Run a clean signed release bundle build:
   ```bash
   KEYSTORE_PATH=/path/to/my-upload-key.jks \
   STORE_PASSWORD="YOUR_STORE_PASSWORD" \
   KEY_PASSWORD="YOUR_KEY_PASSWORD" \
   ./gradlew :app:bundleRelease
   ```
   Output: `app/build/outputs/bundle/release/app-release.aab`

---

## 3. Convert Visual Assets for Google Play Console & Legacy Mipmaps
ImageMagick (`magick`/`convert`) and Python Pillow are not pre-installed in the cloud container, so finish these final pixel-exact exports locally or in Android Studio:
1. **Play Store Icon (`512×512` PNG):** Export `app/src/main/res/drawable/img_vyro_icon_1798042203776.jpg`.
2. **Play Store Feature Graphic (`1024×500` PNG/JPG):** Export `app/src/main/res/drawable/img_playstore_feature_1798043004286.jpg`.
3. **Legacy Launcher Icons (API 24–25 fallback):** API 26+ adaptive icons already use the custom VYRO artwork via `res/mipmap-anydpi-v26/`. Regenerate legacy `res/mipmap-*/ic_launcher*.webp` in **Android Studio → New → Image Asset** using `img_vyro_icon_1798042203776.jpg`.
4. **Phone Screenshots (`1080×1920`):** Capture real screenshots following `playstore_assets/store_listing.md`.

---

## 4. Production Verification Before Public Rollout
- [ ] Sign in on a real Android device with two separate Google accounts.
- [ ] Upload a **Public** video and thumbnail from Account A → confirm live progress bar reaches 100%, status becomes `PUBLISHED`, and Account B can discover and stream it via Media3 ExoPlayer.
- [ ] Upload a **Private** video from Account A → confirm Account B cannot read its Firestore document or Storage object.
- [ ] Upload an **Unlisted** video from Account A → confirm it does not appear in Home/Shorts/Search feeds for Account B, while sharing the link opens playback.
- [ ] Upload a **Short** → confirm auto-looping vertical playback, like toggle, comment add/delete (and `commentCount` decrement), and channel subscribe toggle.
- [ ] Upload a custom channel avatar and banner → confirm Account B sees them across devices.
- [ ] Delete a video from Creator Studio → confirm both Firestore doc and Storage files are removed.
- [ ] Host your published Privacy Policy URL and complete the Play Console Data Safety, Content Rating, and Target Audience forms.
- [ ] Configure real **Google AdMob** app/unit IDs and **Google Play Billing** subscriptions only after account approval (test IDs remain in place during development).
- [ ] Keep **Email/Password authentication** disabled or add it in Firebase Console → Authentication if you want to ship it alongside Google Sign-In.
