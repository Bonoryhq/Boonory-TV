# Boonory TV: Smart View and Apple Screen Mirroring

Settings → Screen mirroring (also in quick settings). Both routes are direct phone-to-TV, no Boonory relay.

| Sender | TV receiver | Sender flow |
|---|---|---|
| Samsung Galaxy (Smart View) | System Google Cast, `com.google.android.apps.mediashell` | Smart View → ⋮ → Settings → Labs → Chromecast support; enable, return and select TV |
| Apple iPhone / iPad | Independent AirPlay Server, `io.github.jqssun.airplay` | Control Center → Screen Mirroring → TV name → PIN |
| Other Android / desktop | System Google Cast | Google Home / Chrome (optional) |
| Native Miracast / Win+K / DeX | Not implemented | No claim of support |

Samsung [officially documents Smart View with Google Cast via Labs](https://www.samsung.com/us/mobile/connected-experience/). The Labs setting is phone-side and its availability varies by One UI build. No Google Home is required for this path. If Labs is unavailable, the launcher cannot turn Google Cast into a native Miracast sink. The installed Philips Android 11 firmware exposes Wi-Fi Direct but does not have a discovered native sink; `CONFIGURE_WIFI_DISPLAY` is signature-only. A normal app cannot advertise itself as a true WFD sink using that permission. The [MIT receiver candidate](https://github.com/p3perLTU/wireless-display-receiver) relies on existing firmware discovery, and the optional ADB/5GHz mode is out of scope. Do not root, change Wi-Fi or weaken permissions to fake support.

Apple: the [AirPlay Server](https://github.com/jqssun/android-airplay-server) is GPL-3.0, installed independently from the TV store or [F-Droid](https://f-droid.org/packages/io.github.jqssun.airplay/). It supports Android TV (including ARMv7), screen and audio mirroring. The receiver is launched explicitly from Boonory; enable PIN, start the receiver, connect from the iPhone's native Screen Mirroring menu and stop it when done. No bundled GPL code or binary, new launcher permission, boot listener, network proxy or screen recording. DRM-protected content may not mirror. Both devices must be on the same local network; client isolation may block discovery.

## Acceptance checks
- Installed/enabled status is not a successful connection. Unit-test package states.
- Physical Samsung Galaxy: Labs option present, Smart View discovers TV, picture and audio, disconnect, resume wallpaper and clock; test without Google Home.
- Physical iPhone/iPad: AirPlay visible, PIN prompt, picture and audio, stop receiver, return to launcher.
- D-pad navigation, missing/disabled receiver, install fallback, no unattended background service.
- Do not release until the physical sender checks are recorded.
