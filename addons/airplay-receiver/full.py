#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Create a single APK build from the pinned, already adapted AirPlay source.
The upstream app stays the Android application (Hilt/native Gradle configuration);
the MIT launcher is a Java/resource library. Both are compiled into one APK.
Run only in a disposable checkout. No prebuilt binaries or additional APK.
"""
from pathlib import Path
from shutil import copytree, copy2
import re
import sys
import xml.etree.ElementTree as ET

repo, upstream = map(lambda x: Path(x).resolve(), sys.argv[1:3])
qa = "--qa" in sys.argv[3:]
core = upstream / "launcher-core"
app = upstream / "app"
if core.exists():
    raise SystemExit("Use a fresh disposable upstream checkout")
copytree(repo / "launcher/app", core, ignore=lambda d, names: {n for n in names if n in ("build", ".gradle", ".cxx", "local.properties")})
original = (core / "build.gradle").read_text()
version = re.search(r"versionName '([^']+)'", original).group(1)
code = re.search(r"versionCode (\d+)", original).group(1)
(core / "build.gradle").write_text("""plugins { id 'com.android.library' }
android {
    namespace 'com.gathin.tvhome'
    compileSdk 37
    defaultConfig {
        minSdk 26
        // Global shrinker rules belong to the Full application, not this library.
    }
    compileOptions {
        sourceCompatibility JavaVersion.VERSION_17
        targetCompatibility JavaVersion.VERSION_17
    }
}
dependencies {
    implementation 'androidx.recyclerview:recyclerview:1.3.2'
    implementation 'androidx.dynamicanimation:dynamicanimation:1.0.0'
    testImplementation 'junit:junit:4.13.2'
}
""")

def replace(path, old, new):
    p = upstream / path
    s = p.read_text()
    if s.count(old) != 1:
        raise SystemExit(f"Unexpected source: {path}: {old[:80]}")
    p.write_text(s.replace(old, new, 1))

replace("build.gradle.kts", "plugins {\n", 'plugins {\n    alias(libs.plugins.android.library) apply false\n')
replace("gradle/libs.versions.toml", "[plugins]\n", '[plugins]\nandroid-library = { id = "com.android.library", version.ref = "agp" }\n')
with (upstream / "settings.gradle.kts").open("a") as f:
    f.write('\ninclude(":launcher-core")\n')
with (upstream / "gradle.properties").open("a") as f:
    f.write("\nandroid.useAndroidX=true\nandroid.nonTransitiveRClass=true\n")

gradle = app / "build.gradle.kts"
s = gradle.read_text()
s = re.sub(r'    if \(localProps.containsKey\("storeFile"\)\) \{.*?\n    \}\n', '''    val storePath = System.getenv("RELEASE_STORE_FILE")
    if (!storePath.isNullOrBlank()) {
        signingConfigs {
            create("release") {
                storeFile = file(storePath)
                storePassword = System.getenv("RELEASE_STORE_PASSWORD")
                keyAlias = System.getenv("RELEASE_KEY_ALIAS")
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
            }
        }
    }
''', s, count=1, flags=re.S)
s = s.replace('applicationId = "com.boonory.airplay.receiver"', 'applicationId = "' + ("com.gathin.tvhome.qa" if qa else "com.gathin.tvhome") + '"')
s = s.replace("minSdk = 23", "minSdk = 26").replace("targetSdk = 37", "targetSdk = 34")
s = s.replace("versionCode = 37", f"versionCode = {code}").replace('versionName = "0.0.37-boonory"', f'versionName = "{version}"')
s = s.replace('signingConfigs.findByName("release")?.let { signingConfig = it }', 'signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")')
s = s.replace("    compileOptions {", '''    androidResources {
        noCompress += listOf("mp4", "mov", "webm", "jpg")
    }
    compileOptions {''', 1)
s = s.replace("dependencies {\n", 'dependencies {\n    implementation(project(":launcher-core"))\n', 1)
# A corresponding-source archive carries the already-applied UxPlay patches;
# the pinned git checkout is patched normally in CI.
s = s.replace('    doLast {\n        fun git', '    doLast {\n        if (rootProject.file("boonory-source-prepared").exists()) return@doLast\n        fun git', 1)
gradle.write_text(s)
# All resources from both modules merge in the APK. Remove the four reviewed
# overlapping receiver resources; the original launcher resources win.
res = app / "src/main/res"
for name in ["drawable/banner.xml", "mipmap-anydpi-v26/ic_launcher.xml", "xml/file_paths.xml"]:
    (res / name).unlink()
replace("app/src/main/res/values/strings.xml", '    <string name="app_name">Boonory TV · AirPlay</string>\n', '')
# Build one manifest from the launcher manifest with absolute class names.
a = "{http://schemas.android.com/apk/res/android}"
ET.register_namespace("android", a[1:-1])
ET.register_namespace("tools", "http://schemas.android.com/tools")
launcher_manifest = core / "src/main/AndroidManifest.xml"
tree = ET.parse(launcher_manifest)
root = tree.getroot()
ap = root.find("application")
for c in ap:
    name = c.get(a+"name", "")
    if name.startswith("."):
        c.set(a+"name", "com.gathin.tvhome" + name)
    if qa:
        if c.tag == "activity":
            for child in list(c.findall("intent-filter")):
                c.remove(child)
        if c.tag in ("service", "receiver"):
            c.set(a+"enabled", "false")
if qa:
    ap.set(a+"label", "Boonory TV QA")
    for p in list(root.findall("uses-permission")):
        if p.get(a+"name") in ("android.permission.WRITE_SECURE_SETTINGS", "android.permission.REQUEST_INSTALL_PACKAGES"):
            root.remove(p)
ap.set(a+"name", "io.github.jqssun.airplay.AirPlayApp")
old = ET.parse(app / "src/main/AndroidManifest.xml").getroot()
allowed = {"ACCESS_LOCAL_NETWORK", "CHANGE_WIFI_MULTICAST_STATE", "WAKE_LOCK",
           "FOREGROUND_SERVICE", "FOREGROUND_SERVICE_CONNECTED_DEVICE",
           "FOREGROUND_SERVICE_MEDIA_PLAYBACK", "POST_NOTIFICATIONS"}
for p in old.findall("uses-permission"):
    if p.get(a+"name", "").removeprefix("android.permission.") in allowed:
        root.insert(0, p)
# Never merge the companion's boot/settings receivers, overlay permission,
# second launcher entry or signature permission.
for c in old.find("application"):
    name = c.get(a+"name", "")
    if name not in (".MainActivity", ".service.AirPlayService"):
        continue
    c.set(a+"name", "io.github.jqssun.airplay" + name)
    c.set(a+"exported", "false")
    c.set(a+"process", ":airplay")
    c.attrib.pop(a+"permission", None)
    for child in list(c.findall("intent-filter")):
        c.remove(child)
    if c.tag == "activity":
        c.set(a+"theme", "@style/Theme.AirPlayServer")
        c.set(a+"excludeFromRecents", "true")
    ap.append(c)
tree.write(app / "src/main/AndroidManifest.xml", encoding="utf-8", xml_declaration=True)
launcher_manifest.write_text('<manifest xmlns:android="http://schemas.android.com/apk/res/android" />\n')
# Keep FileProvider narrow; receiver log sharing uses exactly this one file.
replace("launcher-core/src/main/res/xml/file_paths.xml", "</paths>", '    <cache-path name="airplay_logs" path="airplay_logs.txt" />\n</paths>')
# Keep separate app-private preferences from the launcher and from companion.
replace("app/src/main/kotlin/io/github/jqssun/airplay/Prefs.kt", 'const val NAME = "settings"', 'const val NAME = "boonory_airplay_settings"')
# Do not launch a listening service when panel is closed before binding completes.
replace("app/src/main/kotlin/io/github/jqssun/airplay/MainActivity.kt", "            _autoStart()\n", "            if (!isFinishing && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) _autoStart()\n")
replace("app/src/main/kotlin/io/github/jqssun/airplay/MainActivity.kt", "        _refreshForeground()\n    }\n\n    fun enterPip()", "        _refreshForeground()\n        _autoStart()\n    }\n\n    fun enterPip()")
# Keep JNI identity and readable class names as in the launcher.
with (app / "proguard-rules.pro").open("a") as f:
    f.write("\n-dontobfuscate\n-keep class com.gathin.tvhome.** { *; }\n")
# Include license texts and provenance within Full APK itself.
assets = app / "src/main/assets/licenses"
assets.mkdir(parents=True, exist_ok=True)
copy2(repo / "LICENSE", assets / "launcher-MIT.txt")
copy2(repo / "launcher/FONT-LICENSE-OFL.txt", assets / "Outfit-OFL.txt")
copy2(upstream / "LICENSE", assets / "GPL-3.0.txt")
copy2(repo / "addons/airplay-receiver/FULL-LICENSES.md", assets / "NOTICE.md")
for name in ("UxPlay", "ffmpeg", "libplist", "openssl-cmake"):
    sub = app / "src/main/cpp/third_party" / name
    for p in sub.iterdir():
        if p.is_file() and (p.name.upper().startswith(("LICENSE", "COPYING", "NOTICE"))):
            copy2(p, assets / (name + "-" + p.name))

# Build script fetches the official release tarball before compilation.
replace("app/src/main/cpp/third_party/openssl-cmake/cmake/BuildOpenSSL.cmake",
        "URL https://mirror.viaduck.org/openssl/openssl-${OPENSSL_BUILD_VERSION}.tar.gz",
        'URL "${CMAKE_CURRENT_LIST_DIR}/../openssl-${OPENSSL_BUILD_VERSION}.tar.gz"')
