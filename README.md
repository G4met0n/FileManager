# File Manager (Android)

A fast, offline-first, HyperOS-inspired Android file manager built with **Kotlin**, **Jetpack Compose**, and **Material 3** — packed with power-user tools, cloud & NAS mounting, folder syncing, Shizuku app-data access, and direct GitHub integration.

---

## Download

- **Direct APK Download:** [FileManager-v2.0.0-alpha-release.apk](https://github.com/G4met0n/FileManager/raw/main/releases/FileManager-v2.0.0-alpha-release.apk) (6.8 MB)
- **All Releases:** [GitHub Releases](https://github.com/G4met0n/FileManager/releases)

> **Requirements:** Android 8.0 (API 26) or higher.  
> **Privacy:** 100% offline-first with zero analytics, zero tracking, and zero embedded secrets. All saved credentials (SMB/SFTP/FTP passwords, OneDrive tokens, Google Drive refresh tokens, GitHub PATs) are encrypted on-device using **Android Keystore (AES-256-GCM)**.

---

## Features

### Core Browsing & UX
- **HyperOS 4–Inspired Motion & iOS Fluid Physics**: Interruptible spring animations with velocity handoff on the swipeable **Recent ↔ Browse** floating pill, Android 13+ predictive edge-back with corner morphing, Search FAB ↔ Search pill shared-bounds morph, directional folder drill-down transitions, non-linear scroll-linked header collapse, and fast-scroll-safe staggered list/grid reveals.
- **Customizable Visual Style & Glass Materials**: Switch between **Standard (Solid)**, **Frosted Glass** (hardware backdrop blur + hairline borders), and **Liquid Glass** (layered optical depth + AGSL specular sheen on Android 13+), in both **Dark**, **Light**, and **Follow System** themes.
- **Performance Mode**: One-tap toggle in Settings to disable all glass blur, shaders, and spring/morph animations for lower-end devices and maximum battery life (with automatic fallbacks on older Android versions, low-RAM devices, and Battery Saver).
- **Clean, Collapsible Sources**: GitHub is always one tap away; Cloud & Servers, SAF App Folders, and Shizuku only appear when configured or active, and collapse cleanly.

### Power-User Tools
- **Format Conversion & Smart Compression**: Convert images (`.webp`, `.png`, `.jpg`, `.heic`), transcode/compress videos (Media3 Transformer with preset or custom target sizes), shrink PDFs, and convert documents.
- **Storage & Cleanup**: Visual **Disk Usage** analyzer, **Duplicate Finder** (hash/size/name), **Batch Renaming** with rules & regex, and **Native Archive Engine** (create AES-256 password-protected / split `.zip` archives; extract `.zip`, `.7z`, `.rar`, `.tar.gz`, `.tar.xz`).
- **Deep Technical Tools**: **SHA-256 / MD5 File Hashing & Verification**, **Metadata & EXIF/ID3 Editor**, **Instant Content & Regex Search** (inside text, source code, and PDFs), and **Code / Hex Previewer**.

### Cloud, Servers, Sync & Developer Access
- **Native Cloud & NAS Mounting**: Mount **Google Drive** (full folder browsing, upload, download, rename, delete), **SMB / Local NAS** (with automatic LAN mDNS discovery), **SFTP** (password or SSH key), **FTP / FTPS**, and **OneDrive** directly as browsable folders.
- **Folder Sync & Diffing**: Compare any two folders side-by-side (local or mounted) to inspect missing/modified files and sync only the differences.
- **GitHub Integration**: Browse public repositories without signing in, or sign in with a Personal Access Token (PAT) to browse private repos, create repos, and upload/download files using the built-in file picker.
- **External App Folders & Shizuku**: Access app-owned directories (like Termux or SmartIDE) via **SAF** or automatically via **Shizuku** (no root required).

---

## Full Tutorial: Adding Google Drive Accounts (100% Free, $0 Forever)

This app connects directly to Google Drive using **OAuth 2.0 PKCE** via Chrome Custom Tabs — **no credit card, no billing account, and no `client_secret` required**. Because Google requires each app/user to supply an Android OAuth Client ID for full Drive access, you do a **one-time 2-minute setup** in Google Cloud Console, and after that you can connect as many Google accounts as you want.

### Step-by-Step Setup

1. **Create a free Google Cloud project**
   - Open [Google Cloud Console — New Project](https://console.cloud.google.com/projectcreate) and sign in with any Google account.
   - Enter any project name (e.g. `MyFileManager`) and click **Create**. *(No billing or credit card is needed.)*

2. **Enable the Google Drive API**
   - Make sure your new project is selected in the top-left dropdown.
   - Open the [Google Drive API Library Page](https://console.cloud.google.com/apis/library/drive.googleapis.com) and click **Enable**.

3. **Configure the OAuth Consent Screen & Add Test Users** *(Don't skip Test Users!)*
   - Open [Google Auth Platform → Overview](https://console.cloud.google.com/auth/overview) (or **APIs & Services → OAuth consent screen**) and click **Get Started**.
   - Fill in any **App name** (e.g. `FileManager`), your **User support email**, choose **External** under Audience, enter your contact email, agree to the policy, and click **Create**.
   - Open **[Audience](https://console.cloud.google.com/auth/audience)** in the left menu, scroll down to **Test users**, click **+ Add users**, and add every Gmail address you plan to connect to the app (up to 100 free accounts), then click **Save**.

4. **Create an Android OAuth Client & Enable Custom URI Scheme** *(Important!)*
   - In the app, go to **Settings → Connections & storage → Mount server or cloud → Google Drive**, expand **"How to get a free Client ID"**, and use the 1-tap **Copy** buttons to grab your exact **Package name** (`com.meatproxy.filemanager`) and **SHA-1 certificate fingerprint**.
   - Open [Google Cloud Console → Credentials](https://console.cloud.google.com/apis/credentials) (or **Google Auth Platform → Clients**) → **Create Credentials → OAuth client ID** (or **Create Client**).
   - Set **Application type** to **Android**.
   - Paste your **Package name** (`com.meatproxy.filemanager`) and **SHA-1 certificate fingerprint**, then click **Create**.
   - **CRITICAL STEP:** Click on the Android OAuth client you just created to open its settings, scroll down to **Advanced settings**, check **"Enable custom URI scheme"**, and click **Save**.
   - Wait **2–3 minutes** for Google to propagate this setting.

5. **Paste Client ID & Sign In**
   - Copy the generated **Client ID** (it ends with `.apps.googleusercontent.com`).
   - Paste it into the **Google Drive** connection sheet in File Manager and tap **Sign in with Google**.
   - Pick your Google account, approve access, and you'll be redirected straight back into File Manager with your full Google Drive mounted!
   - To add a second or third Google Drive account, just tap **Sign in with Google** again — you never have to repeat steps 1–4.

---

### Common Errors & FAQ (Troubleshooting)

#### 1. `Error 400: invalid_request — Custom URI scheme is not enabled for your Android client.`
- **Why it happens:** Since late 2023, Google disables custom URI schemes (`com.meatproxy.filemanager:/oauth2redirect`) by default on newly created Android OAuth clients.
- **How to fix:**
  1. Go to [Google Cloud Console → Credentials](https://console.cloud.google.com/apis/credentials) and click your **Android OAuth 2.0 Client ID**.
  2. Scroll to **Advanced settings** and check **Enable custom URI scheme**.
  3. Click **Save** and wait **2–3 minutes** before trying to sign in again.

#### 2. `Error 403: access_denied — Access blocked: <app> has not completed the Google verification process`
- **Why it happens:** Your OAuth app is in **Testing** mode (which is free and doesn't require Google's paid security audit), so Google only allows accounts explicitly listed under **Test users** to sign in.
- **How to fix:**
  1. Open [Google Auth Platform → Audience](https://console.cloud.google.com/auth/audience).
  2. Scroll to **Test users** → **+ Add users**.
  3. Add the exact Gmail address you are trying to sign in with and click **Save**.
  4. Try signing in again immediately (this takes effect right away).

#### 3. Warning screen: *"Google hasn't verified this app"*
- **Why it happens:** You created your own private OAuth project in Testing mode, so Google displays a standard warning screen to remind you it hasn't been publicly audited.
- **How to fix:** Tap **Continue** (or **Advanced → Go to `<your app name>` (unsafe) → Continue**). Since *you* own the Google Cloud project, your tokens stay strictly between your phone and Google — no third-party server is involved.

#### 4. Why can't Google Drive be picked through Android's folder picker (SAF) like Termux or other apps?
- Google Drive's built-in Android `DocumentsProvider` intentionally blocks `ACTION_OPEN_DOCUMENT_TREE` (whole-folder access) and only supports picking individual files one at a time. That's why full folder browsing, uploading, and syncing require the native Google Drive REST API + OAuth 2.0 PKCE flow above.

#### 5. Is this really free? Will Google charge me?
- **Yes, 100% free ($0 forever).** Creating a Google Cloud project, enabling the Google Drive API, and using OAuth in Testing mode (up to 100 test users) does **not** require a credit card or billing account, and Google Drive API usage for personal file management has no fee.

#### 6. I built the APK myself from source — does my SHA-1 change?
- **Yes!** Every machine's `debug.keystore` (or your own release keystore) produces a different SHA-1 fingerprint. Just open **Settings → Connections & storage → Mount server or cloud → Google Drive** inside the app — it automatically reads the installed APK's active signing certificate SHA-1 so you can copy it in one tap.

---

## Building from Source

### Prerequisites
- **JDK 17 or 21**
- **Android SDK** (Compile SDK 35, Min SDK 26)

### Build Commands
```bash
# Run all unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Build minified release APK
./gradlew assembleRelease
```

The release APK is generated at `app/build/outputs/apk/release/app-release.apk`.

---

## Tech Stack
- **Language:** Kotlin 2.0 + Coroutines / Flow
- **UI:** Jetpack Compose + Material 3 + Navigation Compose + Coil 2
- **Storage & Tools:** Media3 Transformer, PDFBox Android, Zip4j, Apache Commons Compress, Junrar, ExifInterface, Shizuku API v13
- **Networking & Cloud:** SMBJ (SMB/NAS), JSch (SFTP), Apache Commons Net (FTP/FTPS), Chrome Custom Tabs (OAuth 2.0 PKCE), Google Drive REST API v3, Microsoft Graph v1.0, GitHub REST API v3
- **Security:** Android Keystore (`AES-256-GCM`) via `MountCredentialStore`
