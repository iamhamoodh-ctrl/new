# Desk AI Buddy — Android APK project

This wraps the Desk AI Buddy UI prototype in a native Android WebView activity.

## App configuration
- Application ID: `com.deskaibuddy.app`
- Minimum Android: 8.0 (API 26)
- Compile / target SDK: 34
- Orientation: portrait
- Full-screen immersive display; screen kept awake while the app is open

## Build an APK with GitHub Actions
1. Create a new GitHub repository.
2. Upload **all files and folders inside this project** (including the hidden `.github` folder).
3. Open the repository's **Actions** tab.
4. Select **Build Desk AI Buddy APK** and click **Run workflow** (or wait for the automatic build after pushing to `main`).
5. When the run completes, open it and download the `DeskAIBuddy-APK` artifact.
6. Extract the downloaded artifact ZIP; it contains `app-debug.apk`.
7. Copy the APK to your Samsung phone, allow installation from that file manager when prompted, and install it.

## Build locally
Install Android Studio with Android SDK 34 and JDK 17, open this folder as a project, then run the `assembleDebug` Gradle task.

## Current functionality and limitations
This APK contains the current UI prototype: dashboard, clock/date, theme settings, assistant mock screen, browser speech hooks, music mockup and demo smart-home toggles. It is **not yet connected** to Gemini, live weather, Spotify streaming or Home Assistant devices. Those services need secure backend/API integrations. The HTML currently uses demo weather and demo content. The Web Speech API may not be available in the Android System WebView on every phone/browser version.

No API keys or private tokens are included. Do not add secrets to the HTML or APK.
