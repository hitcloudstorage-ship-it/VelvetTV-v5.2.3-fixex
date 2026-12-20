# VelvetTV Launcher v5.2.3 — Universal STB & Jio STB Edition

A pure-Kotlin, zero-Play-Services Android TV Home Launcher engineered for **Jio STB** and **all Android TV / Fire TV / ISP Set-Top Boxes** (Airtel Xstream, Tata Play Binge+, DishSMRT/d2h, ACT/Hathway/GTPL/DEN/Excitel, Mi Box/PatchWall, Google TV, Amazon Fire TV, NVIDIA Shield, Onn, Mecool, Formuler, Skyworth, Amlogic/Rockchip/Allwinner/Realtek STBs) across 720p/1080p/4K @ 50Hz–60Hz displays and 1–4+ GB RAM hardware (Android 7–14+).

## Play Protect Safe + Universal STB Dual-Flavor Architecture (v5.2.3)
- **Play Protect Safe Build (`standard` → `VelvetTV-v5.2.3-PlayProtectSafe.apk`)**: Recommended for direct sideloading via file managers / LocalSend. Declares **zero** Google Play Protect Enhanced Fraud Protection trigger permissions (`BIND_ACCESSIBILITY_SERVICE`, `BIND_NOTIFICATION_LISTENER_SERVICE`, `READ_SMS`, `RECEIVE_SMS`), so Google Play Protect will not block installation.
- **Universal STB Home Override Build (`stbOverride` → `VelvetTV-v5.2.3-AllSTB-HomeOverride.apk`)**: Includes `AuraHomeAccessibilityService` to intercept all 12 stock Reliance/Jio STB launcher packages plus Airtel Xstream, Tata Play Binge+, DishSMRT/d2h, ACT/Hathway/GTPL/DEN/Excitel, Google TV, Android TV, Amazon Fire TV, Xiaomi/PatchWall, and Amlogic/Rockchip/Allwinner/Realtek/Skyworth/Formuler/AOSP OEM launchers (plus dynamic default-home resolution), while passing remote Voice/Mic, Search, Volume, Power/CEC, TV/EPG/Channel, and Media keys straight through. Install via `adb install` (or with Play Protect temporarily paused).
- **All 17 Native 1920×1080 Wallpapers Preserved**: All 17 bundled full-HD `1920×1080` wallpapers (`wp_*.jpg`) remain intact with memory-safe decoding and adaptive thermal/RAM scaling.
- **Pure Wallpaper + Floating Dock Home Screen**: Zero Watch Next, zero Home Shelf, zero recommendations—unobstructed wallpaper with top status capsule and bottom floating dock.
- **Multi-Profile Household Switcher & Kids-Safe Mode (`ProfileSwitcherDialog`)**: Up to 3 profiles with independent themes, pinned apps, hidden apps, and dock capacity, plus PBKDF2-HMAC-SHA256 4-digit Parental PIN lock (`ParentalPinDialog`).
- **App Folders (`FolderOverlayDialog`)**: Group apps into folders directly above the All Apps grid with Kids-Safe/locked-app isolation.
- **Frame-0 Cold-Start Dock Snapshot & 2 GB RAM Hardening**: Hydrates the dock immediately on cold start, reuses `StackBlur` buffers without per-frame allocations, and uses `ThermalGuard` 25s downgrade hysteresis.
- **Power Tools Suite (Glass Lab → Power Tools)**: Wi-Fi Drop LAN portal with QR + 6-digit PIN pairing, Weather City override, Programmable Remote Color Keys, and SHA-256-verified GitHub Releases OTA updater (automatically matches your installed flavor).
- **Ambient Cinema Screensaver (`AuraDreamService`) & CrashSafeGuard**: RAM-safe Ken Burns screensaver with burn-in orbit + automatic Safe Mode recovery on repeated startup crashes.

## Push to GitHub & Automated APK Builds (GitHub Actions)
This repository includes `.github/workflows/build-apk.yml`, which automatically runs unit tests, Android Lint, merged manifest audits, APK signature checks, and builds both signed release APKs on every push to `main`/`master`, pull request, or `v*` tag.

1. **Initialize and push to GitHub**:
   ```bash
   git init -b main
   git add .
   git commit -m "Initial commit: VelvetTV v5.2.3"
   git remote add origin https://github.com/<your-username>/<your-repo>.git
   git push -u origin main
   ```
2. **Add permanent signing secrets (required for tagged GitHub Releases & clean OTA upgrades)**:
   Generate a permanent keystore once locally (never commit the `.jks` file—`.gitignore` excludes it automatically):
   ```bash
   keytool -genkeypair -v -keystore velvettv-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias velvettv
   base64 -w 0 velvettv-release.jks   # macOS: base64 -i velvettv-release.jks | tr -d '\n'
   ```
   In your GitHub repository go to **Settings → Secrets and variables → Actions** and add:
   - `KEYSTORE_BASE64`: single-line base64 string of `velvettv-release.jks`
   - `KEYSTORE_PASSWORD`: your keystore password
   - `KEY_ALIAS`: `velvettv`
   - `KEY_PASSWORD`: your key password
3. **Publish a GitHub Release with both signed APKs + SHA-256 checksums**:
   ```bash
   git tag v5.2.3
   git push origin v5.2.3
   ```

## Local Building
```bash
# Run all unit tests across both flavors
./gradlew testStandardDebugUnitTest testStbOverrideDebugUnitTest

# Run Android Lint across both flavors
./gradlew lintStandardDebug lintStbOverrideDebug

# Build signed Play Protect Safe release APK (recommended for sideloading)
./gradlew assembleStandardRelease

# Build signed Universal STB (Jio STB + All STBs) Home Override release APK (install via ADB)
./gradlew assembleStbOverrideRelease
```

Copy `local.properties.example` to `local.properties` to configure your local Android SDK path (`sdk.dir`), permanent release keystore (`KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`), and GitHub OTA repo (`UPDATE_REPO_OWNER`, `UPDATE_REPO_NAME`).

## Universal STB & Jio STB One-Time ADB Setup (Recommended)
1. **Lock VelvetTV as default Home activity** (works on **both** `PlayProtectSafe` and `AllSTB-HomeOverride` builds):
   ```bash
   adb shell cmd package set-home-activity com.auratv.launcher/.MainActivity
   ```
2. **Allow in-app OTA APK updates** (when JioOS or OEM STB firmware blocks *Install Unknown Apps* settings):
   ```bash
   adb shell appops set com.auratv.launcher REQUEST_INSTALL_PACKAGES allow
   ```
3. **Optional — Unlock Accessibility Service on Android 13/14 STBs** (`AllSTB-HomeOverride` build only, if grayed out as *Restricted setting*):
   ```bash
   adb shell appops set com.auratv.launcher ACCESS_RESTRICTED_SETTINGS allow
   ```
   Then enable **VelvetTV STB Home Override** in Android Accessibility Settings and toggle **STB Home Override** ON in Glass Lab → System.

## On-Device STB QA Benchmark
```bash
chmod +x scripts/stb_qa_benchmark.sh
./scripts/stb_qa_benchmark.sh VelvetTV-v5.2.3-PlayProtectSafe.apk
```
