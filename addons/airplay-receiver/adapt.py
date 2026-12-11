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

# Retain a randomly generated installation PIN and the receiver identity on disk.
# UxPlay fixed PIN mode is pin+10000; never silently fall back to a public default.
service = pkg + "service/AirPlayService.kt"
edit(service, "        val hwAddr = getHwAddr()", '''        val hwAddr = stablePairingAddress()
        val pairingPin = stablePairingPin()
        if (hwAddr == null || pairingPin == null) {
            log("Unable to persist AirPlay identity")
            _failStart()
            return
        }''')
edit(service, "NativeBridge.nativeInit(this, hwAddr, effectiveName, keyFile, nohold, requirePin)", "NativeBridge.nativeInit(this, hwAddr, effectiveName, keyFile, nohold, requirePin, pairingPin)")
edit(service, "    private fun getHwAddr(): ByteArray {", '''    // Separate from observed playback preferences; only this app can read these values.
    private val pairingPrefs by lazy {
        getSharedPreferences("boonory_pairing", Context.MODE_PRIVATE)
    }

    private fun stablePairingPin(): Int? {
        val existing = pairingPrefs.getInt("pin", -1)
        if (existing in 0..9999) return existing
        val generated = SecureRandom().nextInt(10000)
        return if (pairingPrefs.edit().putInt("pin", generated).commit()) generated else null
    }

    private fun stablePairingAddress(): ByteArray? {
        macFromString(pairingPrefs.getString("receiver_id", null))
            ?.takeIf { isUsableMac(it) }?.let { return it }
        val mac = getHwAddr()
        return if (pairingPrefs.edit().putString("receiver_id", macToString(mac)).commit()) mac else null
    }

    // The pinned UxPlay engine only invokes register_client after PIN pairing.
    // Save public keys synchronously before returning to the native protocol thread.
    @androidx.annotation.Keep
    @Synchronized
    fun rememberPairedClient(key: String) {
        if (!validPairingKey(key)) return
        val keys = pairingPrefs.getStringSet("trusted_keys", emptySet()).orEmpty().toMutableSet()
        if (key in keys || keys.size >= 64) return
        keys.add(key)
        pairingPrefs.edit().putStringSet("trusted_keys", keys).commit()
    }

    @androidx.annotation.Keep
    @Synchronized
    fun isPairedClient(key: String): Boolean =
        validPairingKey(key) && pairingPrefs.getStringSet("trusted_keys", emptySet()).orEmpty().contains(key)

    private fun validPairingKey(key: String): Boolean =
        key.length == 44 && try {
            android.util.Base64.decode(key, android.util.Base64.DEFAULT).size == 32
        } catch (_: IllegalArgumentException) {
            false
        }

    private fun getHwAddr(): ByteArray {''')
edit(pkg + "bridge/NativeBridge.kt", "        requirePin: Boolean\n", "        requirePin: Boolean,\n        pairingPin: Int\n")

native = "app/src/main/cpp/native_bridge.cpp"
edit(native, "jboolean nohold, jboolean requirePin)", "jboolean nohold, jboolean requirePin, jint pairingPin)")
edit(native, '''        /* avoid UxPlay's random-PIN retry path: use one random PIN for this server run */
        int pin = random_pin();
        if (pin < 0) {
            LOGE("Failed to generate random pin");
            pin = 1234;
        }
        raop_set_plist(ctx->raop, "pin", pin + 10000);''', '''        /* Fixed random installation PIN supplied by Android private preferences. */
        raop_set_plist(ctx->raop, "pin", pairingPin + 10000);''')

callbacks = "app/src/main/cpp/android_raop_callbacks.c"
edit(callbacks, '''    if (ctx->registered_count >= 16) return;
    for (int i = 0; i < ctx->registered_count; i++) {
        if (ctx->registered_keys[i] && strcmp(ctx->registered_keys[i], pk_str) == 0) return;
    }
    ctx->registered_keys[ctx->registered_count++] = strdup(pk_str);
    LOGI("registered client pk (slot %d)", ctx->registered_count);''', '''    if (!pk_str) return;
    JNIEnv *env = _get_env(ctx);
    if (!env) return;
    jclass cls_obj = (*env)->GetObjectClass(env, ctx->callback_obj);
    if (!cls_obj) return;
    jmethodID method = (*env)->GetMethodID(env, cls_obj, "rememberPairedClient", "(Ljava/lang/String;)V");
    jstring key = method ? (*env)->NewStringUTF(env, pk_str) : NULL;
    if (key) {
        (*env)->CallVoidMethod(env, ctx->callback_obj, method, key);
        (*env)->DeleteLocalRef(env, key);
    }
    if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
    (*env)->DeleteLocalRef(env, cls_obj);''')
edit(callbacks, '''    for (int i = 0; i < ctx->registered_count; i++) {
        if (ctx->registered_keys[i] && strcmp(ctx->registered_keys[i], pk_str) == 0) return true;
    }
    return false;''', '''    if (!pk_str) return false;
    JNIEnv *env = _get_env(ctx);
    if (!env) return false;
    jclass cls_obj = (*env)->GetObjectClass(env, ctx->callback_obj);
    if (!cls_obj) return false;
    jmethodID method = (*env)->GetMethodID(env, cls_obj, "isPairedClient", "(Ljava/lang/String;)Z");
    jstring key = method ? (*env)->NewStringUTF(env, pk_str) : NULL;
    jboolean trusted = JNI_FALSE;
    if (key) {
        trusted = (*env)->CallBooleanMethod(env, ctx->callback_obj, method, key);
        (*env)->DeleteLocalRef(env, key);
    }
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionClear(env);
        trusted = JNI_FALSE;
    }
    (*env)->DeleteLocalRef(env, cls_obj);
    return trusted == JNI_TRUE;''')

# An installed v0.0.36 companion must be updated in place, not silently reused.
edit("app/build.gradle.kts", "versionCode = 36", "versionCode = 37")
edit("app/build.gradle.kts", 'versionName = "0.0.36"', 'versionName = "0.0.37-boonory"')
