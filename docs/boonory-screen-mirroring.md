# Boonory TV: screen mirroring

Open Settings → Screen mirroring (also in the launcher settings tab and quick settings).
The panel uses real receiver apps, not a simulated Cast target or an unauthenticated LAN server.

| Sender | Receiver | Connection |
|---|---|---|
| Android, including Samsung | Firmware Google Cast (`com.google.android.apps.mediashell`) | Google Home → choose TV → Cast my screen |
| Windows/Linux computer | Firmware Google Cast | Chrome → Cast → Sources → Cast screen |
| iPhone/iPad | Optional AirPlay Server (`io.github.jqssun.airplay`), installed separately | Open receiver, follow its setup; Control Center → Screen Mirroring |
| Samsung Smart View / Windows Win+K | Miracast receiver | Device-dependent; this integration does not implement a Miracast sink |

Both devices must be on the same local network. Guest network/client isolation may hide the TV.
The launcher checks whether the known receiver package is installed and enabled, not whether discovery or playback succeeds.
The Cast receiver is supplied by the device firmware. Google's [Android screen casting help](https://support.google.com/chromecast/answer/6050397) and [Chrome casting help](https://support.google.com/chrome/answer/3228332) describe the sender flow. On the TV, Receiver app settings opens Android's application details page. No packages are silently enabled, installed, or removed.

The [AirPlay Server project](https://github.com/jqssun/android-airplay-server) is GPL-3.0 and independently distributed through [F-Droid](https://f-droid.org/packages/io.github.jqssun.airplay/). Boonory does not bundle it. Install and configure it separately, using the receiver's own security options. The launcher can open it or its distribution page; if the TV lacks a browser use the page on another device. No screen data is captured, recorded or relayed by Boonory. Protected content, audio, resolution and latency depend on the receiver and sender.

## QA
- Unit test receiver states (missing/disabled/enabled).
- On a physical TV verify the menu entry, D-pad focus, settings back navigation, disabled/missing state.
- Start Android full-screen Cast from a phone, check picture/audio, disconnect and return to Home; check wallpapers and clock.
- For AirPlay separately install the receiver, verify its launch and screen mirroring with an iOS sender.
- For unsupported Miracast, do not report it as enabled. No VPS, Mac or new launcher permission needed.
