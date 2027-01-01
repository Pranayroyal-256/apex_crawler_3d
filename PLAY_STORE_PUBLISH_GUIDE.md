# Apex Crawler 3D — Google Play Store Upload Package

This project is a **100% native Android 3D game** built with **Kotlin + OpenGL ES 3.0 PBR shaders**, targeting **Android 16 (API 36)** (`minSdk = 24`) with zero native `.so` libraries (automatically compliant with Google Play's 16 KB memory page size requirement).

## Ready-to-Upload Play Store Files

After the release build finishes, your submission files are located in:

1. **Google Play App Bundle (`.aab`)** — *Upload this to Google Play Console*  
   `app/build/outputs/bundle/release/app-release.aab`
2. **Release APK (`.apk`)** — *Install directly on an Android phone to test*  
   `app/build/outputs/apk/release/app-release.apk`
3. **Play Store Storefront Graphics**  
   - App Icon (512 × 512 PNG): `playstore_assets/app_icon_512x512.png`
   - Feature Graphic (1024 × 500 PNG): `playstore_assets/feature_graphic_1024x500.png`
4. **Release Upload Keystore (KEEP THIS SAFE!)**  
   - Keystore: `upload-keystore.jks`
   - Credentials: `keystore.properties` (alias `apex_upload`)
   > **IMPORTANT:** Back up `upload-keystore.jks` and `keystore.properties` to a secure private location (and do NOT commit them to a public Git repository). You need this key to publish updates under Google Play App Signing.

## Step-by-Step Google Play Console Upload

1. Open [Google Play Console](https://play.google.com/console) → **Create app** → Name: **Apex Crawler 3D**, Default language: English, Type: **Game**, Free or Paid.
2. Under **Release → Production** (or **Closed testing** for new personal accounts):
   - Create a new release.
   - Upload `app/build/outputs/bundle/release/app-release.aab`.
   - Accept **Google Play App Signing** (recommended).
3. Under **Grow → Store presence → Main store listing**:
   - Upload `playstore_assets/app_icon_512x512.png` as the App icon.
   - Upload `playstore_assets/feature_graphic_1024x500.png` as the Feature graphic.
   - Capture 2–8 landscape screenshots from your phone running `app-release.apk`.
4. Under **Policy → App content**:
   - **Data safety:** No data collected or shared (100% offline game, only `VIBRATE` permission).
   - **Ads:** No ads.
   - **Content rating:** Complete the short IARC questionnaire (mild/no violence, off-road driving).
   - **Target audience:** Suitable for all ages / everyone.
5. Roll out the release for review!

## Rebuilding Future Updates

To ship an update, bump `versionCode` and `versionName` in `app/build.gradle.kts`, then run:

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = "C:\Users\prana\AppData\Local\Android\Sdk"
gradle bundleRelease assembleRelease
```

Or open the `ApexCrawler3D` folder directly in **Android Studio**.
