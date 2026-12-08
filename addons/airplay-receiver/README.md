# Boonory AirPlay receiver component

An independent Android APK (package `com.boonory.airplay.receiver`), not a launcher dependency. It adapts [android-airplay-server v0.0.36](https://github.com/jqssun/android-airplay-server/tree/a46cca0a6a1274e9e33c0e750f0f1c1eb1d881ea) and its UxPlay engine under their original GPL licenses. The adaptation and panel are GPL-3.0-only; the existing launcher remains MIT. No native engine changes.

The component has no app-grid or TV launcher activity. Boonory opens the signature-protected panel on demand, with PIN required, discovery only while the panel/session is visible, no boot start, no PiP, and no external network relay. Mirroring uses the existing full-screen surface. Back or Stop ends discovery and the session. Install both APKs signed with the same certificate; the legacy receiver is not removed or implicitly started. Stop the old receiver before opening this one (both use port 7000).

Build from a fresh recursive checkout at the exact pinned commit using JDK 21, Android SDK 37 and NDK 27.0.12077973:

```sh
bash addons/airplay-receiver/build.sh /path/to/clean/upstream assembleDebug
```

Distribution must include corresponding GPL source (upstream checkout with submodules, adaptation and build scripts). Do not publish an unsigned or mismatched companion. The first opening offers a direct, version-matched download of the companion and checks the package and launcher signing certificate before invoking the Android installer. The user must confirm once; normal launcher APK updates remain separate.
