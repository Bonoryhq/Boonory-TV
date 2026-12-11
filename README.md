# Boonory TV

**English** | [Русский](README.ru.md)

[![CI](https://github.com/Bonoryhq/Boonory-TV/actions/workflows/ci.yml/badge.svg)](https://github.com/Bonoryhq/Boonory-TV/actions/workflows/ci.yml)

A universal, minimalist **Apple tvOS-inspired launcher** for **any Android TV / Google TV** device (Android 8.0+) featuring hardware-accelerated live video wallpapers, a translucent side control panel, geolocation weather, and a customizable ambient sleep screen.

> Built on top of [CleanYourTV](https://github.com/Gathin23/cleanyourtv), redesigned with modern tvOS typography, live video scenes, and a self-contained out-of-the-box setup.

---

## Features

- **Live Video Wallpapers (`MP4` / `MOV` / `WebM`)** — smooth, looping hardware-decoded video backgrounds for both Home and Sleep screens (plus gentle Ken Burns motion for photos).
- **Separate Packs for Home & Sleep** — create, switch, and delete custom wallpaper packs directly with your TV remote.
- **Apple tvOS Side Control Panel** — manage wallpapers, packs, filters, and settings over the Home screen with instant, seamless updates (no launcher restart).
- **Online Live Scene Catalog & Preview** — category filters (`All`, `Video`, `Anime`, `Nature`, `Cities`, `Local`), real-time title search, live preview card, parallel multi-downloads, and an optional `18+` toggle.
- **Audio & Rotation Controls** — adjust video wallpaper volume (`Off / 25%–100%`) separately for Home and Sleep, plus rotation interval (`1 min – 1 hr / Manual`) and order (`Shuffle / In order`).
- **Ambient Sleep Screen (`ClockDream` / `ClockActivity`)** — subtle translucent bottom-left clock, weather pill in the bottom-right, and live video background.
- **Geolocation Weather** — automatic location-based current weather on both Home and Sleep screens.
- **Bilingual UI** — supports English, Russian, and 25+ system locales.

---

## Installation

### Option 1: Directly on your TV (No PC required)
1. Download the latest **`boonory-tv-apks`** artifact from the [**Actions**](https://github.com/Bonoryhq/Boonory-TV/actions) tab (or Releases).
2. Transfer `app-debug.apk` (or `app-release.apk`) to your TV via USB drive, *Send Files to TV*, or *Downloader*.
3. Install the APK using any file manager on your TV.

### Option 2: Via ADB from a computer
1. Enable **USB / Network Debugging** in Android TV Developer Options.
2. Connect and install:
   ```bash
   adb connect <TV_IP>:5555
   adb install -r app-debug.apk
   ```
3. *(Recommended)* Set **Boonory TV** as your default Home launcher and system screensaver:
   ```bash
   adb shell cmd package set-home-activity com.gathin.tvhome/.MainActivity
   adb shell settings put secure screensaver_components com.gathin.tvhome/.ClockDream
   adb shell pm grant com.gathin.tvhome android.permission.ACCESS_COARSE_LOCATION
   ```

> **Note for some TV firmwares:** if the stock launcher keeps intercepting the **Home** button, disable it for user 0 (`adb shell pm disable-user --user 0 <stock_launcher_package>`) or map the Home button with **Button Mapper** / the built-in accessibility helper.

---

## Custom Wallpapers & Packs

- **Online Catalog:** press the top-right settings icon on the Home screen → **Wallpapers** tab → toggle **Home** or **Sleep** → add any live scene in one click.
- **Local Files:** copy `.mp4`, `.mov`, `.webm`, `.jpg`, or `.png` files into any of these folders on your TV:
  - `/sdcard/Download/`
  - `/sdcard/Movies/`
  - `/sdcard/Pictures/`
  - `/sdcard/Android/data/com.gathin.tvhome/files/custom/`

  They will appear automatically under the **Local** filter.

---

## Building from Source

Requires **JDK 17** and **Android SDK (API 34)**:

```bash
cd launcher
./gradlew assembleDebug -PHOME_KEY_SERVICE=1
```

Output APK:
`launcher/app/build/outputs/apk/debug/app-debug.apk`


## Boonory TV Full — AirPlay and licensing

Full release includes AirPlay inside the same APK. No separate app download. The combined APK is distributed under [GNU GPLv3](LICENSE-FULL); standalone launcher source retains [MIT](LICENSE). FFmpeg is used under LGPL-2.1-or-later. The matching complete source archive accompanies the [release APK](https://github.com/Bonoryhq/Boonory-TV/releases); see [component notices](addons/airplay-receiver/FULL-LICENSES.md) and [Full build instructions](addons/airplay-receiver/BUILD-FULL.md). The plain launcher Gradle project builds the standalone core only, without AirPlay. First connection after migration from the old companion requires a new PIN. Stop any old receiver before using the built-in one.
