# Neon Chat — Firebase, Signing & Build Setup

## 1. Consistent Signing Key & SHA Fingerprints
Keep the single project `debug.keystore` unchanged so Google Sign-In works identically across preview and downloaded APKs:
- **Package Name (`applicationId`)**: `com.aistudio.neonchat.rxkzqm`
- **Firebase Project ID**: `gen-lang-client-0461199783`
- **Firestore Database ID**: `ai-studio-android-neonchat-e2bee996-c56f-4076-87cf-2dc3a353eade`
- **Debug SHA-1**: `E8:1C:55:4E:F3:AA:B5:A0:77:99:80:FF:BE:85:53:E9:0F:E9:5A:AA`
- **Debug SHA-256**: `AD:77:3A:4B:66:00:8E:30:F7:20:07:73:5F:9E:26:DD:D0:B8:3B:A2:9E:9B:89:07:41:72:A2:9E:4F:60:F9:10`

### Exact Steps in Firebase Console
1. Open [Firebase Console](https://console.firebase.google.com/) and select project **`gen-lang-client-0461199783`**.
2. Go to **Project Settings** (gear icon) → **General** → **Your apps**.
3. Select the Android app with package name **`com.aistudio.neonchat.rxkzqm`** (or click **Add app → Android** if missing and register `com.aistudio.neonchat.rxkzqm`).
4. Under **SHA certificate fingerprints**, click **Add fingerprint** and add both:
   - SHA-1: `E8:1C:55:4E:F3:AA:B5:A0:77:99:80:FF:BE:85:53:E9:0F:E9:5A:AA`
   - SHA-256: `AD:77:3A:4B:66:00:8E:30:F7:20:07:73:5F:9E:26:DD:D0:B8:3B:A2:9E:9B:89:07:41:72:A2:9E:4F:60:F9:10`
   - *(If your downloaded/exported APK is signed with a release keystore or Play App Signing key, also add the exact SHA-1 shown in NeonChat's error banner and its matching SHA-256.)*
5. Go to **Authentication → Sign-in method**, confirm **Google** is **Enabled**, and make sure a **Support email** is selected.
6. Return to **Project Settings → Your apps → Android**, download the updated **`google-services.json`**, replace `app/google-services.json`, and rebuild/reinstall the APK.

## 2. Optional Free Cloudinary Unsigned Image Uploads
Neon Chat works 100% free on the **Firebase Spark plan** (no credit card / no Firebase Storage Blaze plan needed):
- **Default zero-config mode**: `ImageCompressor` rotates via EXIF, scales proportionally, and iteratively compresses photos strictly under **220 KB raw** into dedicated Firestore media docs (`/config/app_banner_media`, `/users/{uid}/media/avatar`, `/stories/{storyId}/media/image`, `/chats/{chatId}/media/{mediaId}`).
- **Optional Cloudinary mode**: Set `CLOUDINARY_CLOUD_NAME` and `CLOUDINARY_UPLOAD_PRESET` (unsigned preset only—never a secret key) in AI Studio Secrets or `.env`. When present, compressed images upload directly to Cloudinary and save the returned HTTPS URL with incremented `mediaVersion`.

## 3. Firebase Cloud Messaging (FCM) Note
- On Android 13+, Neon Chat requests `POST_NOTIFICATIONS` and registers/refreshes device tokens under `/users/{uid}/devices/{deviceId}`.
- Live local notifications fire automatically when the app is running/listening via Firestore.
- **Security**: No Firebase Admin SDK private key is ever embedded in the APK. To deliver wake-up push notifications when the receiver's app is **completely force-closed**, trigger FCM HTTP v1 from your own lightweight server/webhook (or an optional Blaze Cloud Function) reading `/users/{uid}/devices`.

## 4. App Check
- Do not enable strict enforcement in Firebase Console until your sideloaded APK's debug token or Play Integrity SHA-256 is registered; otherwise sideloaded test APKs can receive HTTP 403 errors.
