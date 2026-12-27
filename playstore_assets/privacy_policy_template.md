# VYRO Privacy Policy & Google Play Data Safety Template

> **Important:** Host a published HTTPS version of this policy on your own domain before submitting to Google Play, and replace bracketed placeholders (`Ghaintyaar5@gmail.com`, `December 27, 2026`, `India`).

**Effective Date:** `December 27, 2026`  
**Developer:** Puneet Takkar  
**App:** VYRO (`com.vyro.video`)  
**Contact:** `Ghaintyaar5@gmail.com`

## 1. Information We Collect
- **Account Information:** When you sign in with Google via Android Credential Manager and Firebase Authentication, VYRO receives your Google user ID, display name, email address, and profile photo URL.
- **User Content:** Videos, vertical Shorts, custom thumbnails, titles, descriptions, comments, playlists, channel names, handles, avatars, and banners that you choose to upload or submit.
- **App Activity:** Video views, likes/dislikes, subscriptions, watch history, watch later items, search history, and content/copyright reports stored in Cloud Firestore.
- **Optional Monetization & Payout Profile:** If you apply for creator monetization, VYRO stores your payout type (Bank or UPI), account holder name, country, and masked account reference in an owner-only Firestore subcollection.
- **Media Selection:** VYRO uses the zero-permission Android Photo Picker so the app only accesses the specific video or image files you explicitly select.

## 2. How We Use Information
- Authenticate your session and protect private content.
- Stream public videos and Shorts to signed-in users and store private/unlisted media according to your selected visibility setting.
- Maintain comments, subscriptions, watch history, playlists, and creator studio analytics.
- Review moderation, safety, and copyright reports.

## 3. Data Sharing & Third-Party Services
VYRO uses Google Firebase services:
- **Firebase Authentication** (Google Sign-In)
- **Cloud Firestore** (database storage)
- **Firebase Storage** (user-uploaded videos, thumbnails, avatars, and banners)

When configured for production, VYRO also prepares optional integration points for **Google AdMob** (advertising) and **Google Play Billing** (digital subscriptions). We do not sell personal data.

## 4. Data Retention & Account Deletion
You can delete your profile and channel metadata inside the app under **Legal & Safety → Delete Account Data**, remove individual videos from **Creator Studio**, and clear watch/search history at any time. To request full deletion of Firebase Authentication records or remaining stored files, contact `Ghaintyaar5@gmail.com`.

## 5. Security
All network traffic uses HTTPS (`usesCleartextTraffic="false"`). Private videos and payout profiles are protected by owner-only Firebase Security Rules in both Cloud Firestore and Firebase Storage.

## 6. Children's Privacy
VYRO is not directed at children under 13 (or the minimum age required in `India`).

## 7. Google Play Data Safety Form Summary
| Data Type | Collected | Shared | Purpose | Encrypted in Transit | User Can Delete |
| --- | --- | --- | --- | --- | --- |
| Name, Email, User ID | Yes | No | Account management | Yes | Yes |
| Photos & Videos (user-picked) | Yes | Public videos only (user-controlled) | App functionality | Yes | Yes |
| App Interactions (likes, views, comments) | Yes | Public comments/counts | App functionality | Yes | Yes |
| Financial Info (optional payout profile) | Optional | No | Creator monetization review | Yes | Yes |
| Search History | Yes | No | Personalization (owner-only) | Yes | Yes |
