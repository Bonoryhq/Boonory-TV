#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Build-time adaptation of GPL-3.0 upstream android-airplay-server v0.0.36.
Only this independently packaged receiver consumes its code. Fail closed on drift.
"""
from pathlib import Path
import sys

root = Path(sys.argv[1])
def edit(path, old, new):
    p = root / path
    s = p.read_text()
    if s.count(old) != 1:
        raise SystemExit(f"Unexpected upstream source: {path}: {old[:80]}")
    p.write_text(s.replace(old, new, 1))

# Resolve Kotlin's Compose plugin via its actual Maven artifact rather than the
# marker that the hosted runner failed to resolve. Keep upstream versions unchanged.
edit("settings.gradle.kts", "pluginManagement {\n", '''pluginManagement {
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "org.jetbrains.kotlin.plugin.compose") {
                useModule("org.jetbrains.kotlin:compose-compiler-gradle-plugin:${requested.version}")
            }
        }
    }
''')
pkg = "app/src/main/kotlin/io/github/jqssun/airplay/"
edit("app/build.gradle.kts", 'applicationId = "io.github.jqssun.airplay"', 'applicationId = "com.boonory.airplay.receiver"')
manifest = "app/src/main/AndroidManifest.xml"
edit(manifest, '    <application\n', '    <permission android:name="com.boonory.airplay.receiver.CONTROL" android:protectionLevel="signature" />\n\n    <application\n')
edit(manifest, 'android:supportsPictureInPicture="true"', 'android:supportsPictureInPicture="false"\n            android:permission="com.boonory.airplay.receiver.CONTROL"\n            android:excludeFromRecents="true"')
edit(manifest, '''            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
                <category android:name="android.intent.category.LEANBACK_LAUNCHER" />
            </intent-filter>''', '')
# The only way to activate this receiver is the signed launcher panel.
edit(manifest, 'android:enabled="true"\n            android:exported="true"', 'android:enabled="false"\n            android:exported="false"')
for name in ("values", "values-night", "values-television"):
    p = root / "app/src/main/res" / name / "themes.xml"
    p.write_text('''<?xml version="1.0" encoding="utf-8"?>
<resources>
    <style name="Theme.AirPlayServer" parent="android:Theme.Material.NoActionBar.Fullscreen">
        <item name="android:windowIsTranslucent">true</item>
        <item name="android:windowBackground">@android:color/transparent</item>
        <item name="android:windowAnimationStyle">@null</item>
        <item name="android:backgroundDimEnabled">false</item>
    </style>
</resources>
''')
prefs = pkg + "Prefs.kt"
for key, old, new in (("server_name", '"Android AirPlay"', '"Boonory TV"'), ("boot_auto_start", "true", "false"), ("run_in_background", "true", "false"), ("require_pin", "false", "true"), ("launch_on_connect", "true", "false")):
    edit(prefs, f'"{key}", {old}', f'"{key}", {new}')
activity = pkg + "MainActivity.kt"
# Translucent activities cannot safely use automatic PiP.
edit(activity, "keep && conns > 0", "keep")
edit(activity, "if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {\n            lifecycleScope.launch", "if (false) {\n            lifecycleScope.launch")
edit(activity, "if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return\n        enterPictureInPictureMode(_pipParams())", "return")
edit(activity, "if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && _shouldAutoPip()) enterPip()", "// PiP is disabled for this translucent panel.")
# Stop discovery when the user explicitly exits, even if a sender is connected.
edit(activity, "if (!viewModel.pref(Prefs.RUN_IN_BACKGROUND).value && !isChangingConfigurations &&\n            viewModel.serverState.value == AirPlayService.ServerState.RUNNING &&\n            viewModel.connectionCount.value == 0)", "if (!isChangingConfigurations && viewModel.serverState.value == AirPlayService.ServerState.RUNNING)")
screen = pkg + "ui/MainScreen.kt"
p = root / screen
s = p.read_text()
a = s.index("    if (fullscreen) {\n        BackHandler")
b = s.index("\n}\n\n@Composable\nprivate fun TabContent", a)
s = s[:a] + '''    if (mirroringActive && pin == null && !audioOnly) {
        BackHandler { viewModel.stopServer(); activity?.finish() }
        FullscreenVideo(
            viewModel = viewModel,
            video = video,
            onExitFullscreen = { viewModel.stopServer(); activity?.finish() },
            onPip = {}
        )
    } else {
        BoonoryAirPlayPanel(viewModel, onLocalNetwork) {
            viewModel.stopServer()
            activity?.finish()
        }
    }
''' + s[b:]
s = s.replace(".show(WindowInsetsCompat.Type.systemBars())", ".hide(WindowInsetsCompat.Type.systemBars())")
s = s.replace("context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)", "false")
s = s.replace("IconButton(onClick = onPip, modifier = Modifier.dpadFocus()) {", "if (false) IconButton(onClick = onPip, modifier = Modifier.dpadFocus()) {")
p.write_text(s)
# Retain upstream service, PIN authentication, playback, codecs, and actual video surface.
# No launcher UI is compiled against the GPL engine.
edit("app/src/main/res/values/strings.xml", '<string name="app_name">AirPlay Server</string>', '<string name="app_name">Boonory TV · AirPlay</string>')
