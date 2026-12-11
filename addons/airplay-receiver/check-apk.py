#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
from pathlib import Path
import os
import subprocess
import sys
import zipfile

apk = Path(sys.argv[1])
with zipfile.ZipFile(apk) as archive:
    names = set(archive.namelist())
    for abi in ("armeabi-v7a", "arm64-v8a", "x86_64"):
        assert f"lib/{abi}/libairplay_native.so" in names, abi
    assert "assets/licenses/GPL-3.0.txt" in names
    assert "assets/licenses/launcher-MIT.txt" in names
    assert "assets/licenses/OpenSSL-LICENSE.txt" in names
    assert not any(n.endswith(".apk") for n in names)
aapt = Path(os.environ["ANDROID_HOME"]) / "build-tools/34.0.0/aapt"
manifest = subprocess.check_output([str(aapt), "dump", "xmltree", str(apk), "AndroidManifest.xml"], text=True)
for name in ("com.gathin.tvhome.MainActivity", "io.github.jqssun.airplay.MainActivity", "io.github.jqssun.airplay.service.AirPlayService"):
    assert name in manifest, name
for forbidden in ("io.github.jqssun.airplay.BootReceiver", "io.github.jqssun.airplay.SettingsReceiver", "com.boonory.airplay.receiver.CONTROL"):
    assert forbidden not in manifest, forbidden
print("Single APK contains both launcher and private AirPlay components, all 3 ABIs and license texts")
