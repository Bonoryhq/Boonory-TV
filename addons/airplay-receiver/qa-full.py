#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Convert the generated Full project to a non-HOME, isolated TV QA build."""
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

app = Path(sys.argv[1]) / "app"
gradle = app / "build.gradle.kts"
s = gradle.read_text()
old = 'applicationId = "com.gathin.tvhome"'
assert s.count(old) == 1
gradle.write_text(s.replace(old, 'applicationId = "com.gathin.tvhome.qa"'))
a = "{http://schemas.android.com/apk/res/android}"
ET.register_namespace("android", a[1:-1])
ET.register_namespace("tools", "http://schemas.android.com/tools")
manifest = app / "src/main/AndroidManifest.xml"
t = ET.parse(manifest)
root = t.getroot()
for p in list(root.findall("uses-permission")):
    if p.get(a+"name") in ("android.permission.WRITE_SECURE_SETTINGS", "android.permission.REQUEST_INSTALL_PACKAGES"):
        root.remove(p)
ap = root.find("application")
ap.set(a+"label", "Boonory TV QA")
for c in ap:
    # The private integrated receiver remains fully testable from its panel.
    if c.get(a+"name", "").startswith("io.github.jqssun.airplay."):
        continue
    if c.tag == "activity":
        for child in list(c.findall("intent-filter")):
            c.remove(child)
    if c.tag in ("service", "receiver"):
        c.set(a+"enabled", "false")
t.write(manifest, encoding="utf-8", xml_declaration=True)
