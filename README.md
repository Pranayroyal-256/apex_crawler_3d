# Apex Crawler 3D — Continuous 10,000 KM Expedition (v2.0.0)

A native Android 3D off-road rock crawler expedition game built with **Kotlin** and **OpenGL ES 3.0 PBR shaders**, targeting **Android 16 (API 36)** (`minSdk = 24`, zero native `.so` binaries → 16 KB memory page size compliant).

## What's New in v2.0.0
- **Pause & Live Settings Menu**: Tap **Pause (`||`)** (or press Back / `P` / `Esc`) during driving for **Continue**, **Restart**, **Garage**, and direct live **Settings** (changes update immediately behind the translucent modal!)
- **Customizable Touch Controls**:
  - Larger default thumb buttons (`122%` scale, adjustable `85%` – `150%`)
  - Button opacity slider (`45%` – `100%`)
  - **Standard / Left-Hand** layout swap
  - **Drag Buttons** edit mode to move Left/Right, NOS, Brake, and Gas anywhere on screen with saved layout & one-tap reset
- **Clear NOS Boost Info**: Labeled `NOS / BOOST` with an in-menu guide — hold `NOS + GAS` for +36% top speed, acceleration burst, and steep-hill climbing power
- **Major Graphics Overhaul (Balanced / High / Ultra)**:
  - Hardware **4x MSAA** (with automatic fallback)
  - Higher-detail `22×18` terrain chunks with **4-octave FBM micro-relief & normal bump**, volcanic molten cliff veins, Everest subsurface ice scatter & frost sparkles, and glossy wet mud puddles
  - Soft **Contact AO shadow** directly under the vehicle + **2048×2048 9-tap PCF** dynamic sun shadows
  - Overhead **steel Biome Welcome Gantry Arches** every 2.0 km + continuous steel cliffside guardrails + richer roadside scenery
  - Vibrant ACES filmic color grading + silver-lined volumetric clouds + high-altitude starfield

## Features
- **OpenGL ES 3.0 PBR Graphics Engine**
  - Cook-Torrance GGX lighting, metallic clearcoat car paint, tinted reflective glass, glossy mud/water puddles, and ACES filmic tone mapping
  - 2048×2048 dynamic shadow mapping with 9-tap PCF soft shadows
  - Procedural world-space surface micro-relief & normal bump per biome (sandstone strata, wet mud sheen, volcanic molten lava fissures, Everest snow glints & ice patches)
  - Dynamic dual headlights + roof LED light bar spotlighting + red brake flare
  - Procedural sky dome (Rayleigh gradient, solar disk, Mie scattering fog, animated drifting clouds) and parallax mountain horizon ring
  - Zero-GC GPU particle system (tire dust/mud/snow, exhaust smoke, NOS plasma bursts, golden fuel pickup sparkles, snow flurries, volcanic embers, desert dust)
- **Continuous 10,000 KM Route across 6 Seamless Biomes** (transitions every 2.0 km):
  1. Alpine Hairpins (`ALPINE ROCK`)
  2. Boulder Crawl (`BOULDERS`)
  3. Mud & River Gorge (`DEEP MUD`)
  4. Desert Canyon (`CANYON SAND`)
  5. Volcanic Ridge (`BASALT ASH`)
  6. Everest Summit Run (`SNOW & ICE`)
- **Full 3D Garage & Vehicle Customization**
  - 3 sculpted rigs (`Crawler`, `Pickup`, `Buggy`), 8 paint colors, 4 knobby tire sets with beadlock rims, 4 suspension lift heights with solid axles & coilovers
  - 4 engines (`Stock I4`, `Turbo V6`, `Super V8`, `Diesel Torq`), 3 drivetrains (`RWD`, `4WD`, `AWD Lock`), 3 fuel tank sizes, shock damping slider
  - 5 toggleable add-ons (bullbar + winch + fog lamps, roll cage, roof rack + LED bar, dual exhaust stacks, NOS boost)
  - Illuminated drag-to-orbit turntable showroom & persistent `SharedPreferences` save
- **Real-Time Native PCM Audio & Haptics**
  - Synthesized I4/V6/V8/Diesel engine models, turbo whistle, tire surface noise, NOS roar, SFX chimes/impacts/fanfares

## Automated Play Store Builds (GitHub Actions)

Every push to `main` (or manual trigger in the **Actions** tab) runs `.github/workflows/build-release.yml` to build and verify:
- `apex-crawler-3d-playstore-aab` (`app-release.aab` — ready to upload to Google Play Console)
- `apex-crawler-3d-release-apk` (`app-release.apk` — ready to install on an Android device)
- `apex-crawler-3d-playstore-assets` (`app_icon_512x512.png`, `feature_graphic_1024x500.png`)

### Required Repository Secrets (for Play Store Signing)
Under **Settings → Secrets and variables → Actions**, keep these configured:
- `KEYSTORE_BASE64` — base64-encoded contents of `upload-keystore.jks`
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

See [PLAY_STORE_PUBLISH_GUIDE.md](PLAY_STORE_PUBLISH_GUIDE.md) for Google Play Console submission steps.
