# Boonory TV Full • AirPlay

The receiver is integrated in the Full APK from v3.12; no separate install.
It adapts [android-airplay-server v0.0.36](https://github.com/jqssun/android-airplay-server/tree/a46cca0a6a1274e9e33c0e750f0f1c1eb1d881ea) and UxPlay under their original GPL licenses.
See [build instructions](BUILD-FULL.md) and [component license notices](FULL-LICENSES.md).
The combined application is GPLv3; the separate launcher sources retain MIT.

Only the private receiver activity and service are integrated; no boot receiver,
external settings broadcast, overlay or separate launcher icon. Open AirPlay on
demand; Stop or Back ends discovery. First use after the change from companion
requires one new pairing; the new PIN, receiver identity and trusted client
keys persist in private storage. Stop any previous receiver first; no legacy
apps are automatically uninstalled.

The existing build.sh is a source preparation/legacy companion build utility,
not the production build path. Full uses build-full.sh and full.py.
