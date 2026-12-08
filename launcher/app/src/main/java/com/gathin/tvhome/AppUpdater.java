package com.gathin.tvhome;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Checks GitHub Releases (Bonoryhq/Boonory-TV) for newer APK versions, reads patch notes,
 * downloads the APK with progress, and launches the system package installer.
 */
final class AppUpdater {

    static final class ReleaseInfo {
        final String version;
        final String notes;
        final String apkUrl;

        ReleaseInfo(String version, String notes, String apkUrl) {
            this.version = version;
            this.notes = notes;
            this.apkUrl = apkUrl;
        }
    }

    interface CheckCallback {
        void onResult(ReleaseInfo updateOrNull, String currentVersion, String error);
    }

    interface DownloadCallback {
        void onProgress(int percent);
        void onDone(boolean ok);
    }

    private static final String API_LATEST = "https://api.github.com/repos/Bonoryhq/Boonory-TV/releases/latest";
    private static final String PREFS = "app_updater";
    private static final long CHECK_INTERVAL_MS = 6 * 60 * 60 * 1000L;
    private static final AtomicBoolean DOWNLOADING = new AtomicBoolean();
    private static final long MAX_APK_BYTES = 200L * 1024 * 1024;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    static String currentVersion(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            return pi.versionName != null ? pi.versionName : "1.0";
        } catch (Throwable ignored) {
            return "1.0";
        }
    }

    static boolean shouldNotifyOnce(Context ctx, String version) {
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String notified = prefs.getString("notified_version", "");
        if (version.equals(notified)) return false;
        prefs.edit().putString("notified_version", version).apply();
        return true;
    }

    static void checkAsync(Context ctx, boolean force, CheckCallback cb) {
        Context app = ctx.getApplicationContext();
        SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String cur = currentVersion(app);
        long lastCheck = prefs.getLong("last_check", 0L);
        if (!force && System.currentTimeMillis() - lastCheck < CHECK_INTERVAL_MS) {
            String cachedVer = prefs.getString("latest_ver", "");
            String cachedNotes = prefs.getString("latest_notes", "");
            String cachedUrl = prefs.getString("latest_url", "");
            if (!cachedVer.isEmpty() && !cachedUrl.isEmpty() && isNewer(cachedVer, cur)) {
                MAIN.post(() -> cb.onResult(new ReleaseInfo(cachedVer, cachedNotes, cachedUrl), cur, null));
            } else {
                MAIN.post(() -> cb.onResult(null, cur, null));
            }
            return;
        }

        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(API_LATEST).openConnection();
                conn.setRequestProperty("Accept", "application/vnd.github+json");
                conn.setRequestProperty("User-Agent", "BoonoryTV/" + cur);
                conn.setConnectTimeout(7000);
                conn.setReadTimeout(7000);
                int code = conn.getResponseCode();
                if (code == 404) {
                    prefs.edit().putLong("last_check", System.currentTimeMillis())
                            .remove("latest_ver").remove("latest_notes").remove("latest_url").apply();
                    MAIN.post(() -> cb.onResult(null, cur, null));
                    return;
                }
                if (code != 200) {
                    MAIN.post(() -> cb.onResult(null, cur, "HTTP " + code));
                    return;
                }
                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                br.close();

                JSONObject rel = new JSONObject(sb.toString());
                String tag = rel.optString("tag_name", "").replaceFirst("^[vV]", "").trim();
                String body = rel.optString("body", "").trim();
                String apkUrl = "";
                JSONArray assets = rel.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject a = assets.getJSONObject(i);
                        String name = a.optString("name", "");
                        if ("app-release.apk".equals(name)) {
                            apkUrl = a.optString("browser_download_url", "");
                            break;
                        }
                    }
                }
                prefs.edit()
                        .putLong("last_check", System.currentTimeMillis())
                        .putString("latest_ver", tag)
                        .putString("latest_notes", body)
                        .putString("latest_url", apkUrl)
                        .apply();

                if (!tag.isEmpty() && !apkUrl.isEmpty() && isNewer(tag, cur)) {
                    ReleaseInfo info = new ReleaseInfo(tag, body, apkUrl);
                    MAIN.post(() -> cb.onResult(info, cur, null));
                } else {
                    MAIN.post(() -> cb.onResult(null, cur, null));
                }
            } catch (Throwable e) {
                MAIN.post(() -> cb.onResult(null, cur, e.getMessage() == null ? "Update check failed" : e.getMessage()));
            } finally {
                if (conn != null) conn.disconnect();
            }
        }, "app-updater").start();
    }

    static void downloadAndInstall(Activity activity, ReleaseInfo info, DownloadCallback cb) {
        downloadAndInstall(activity, info, activity.getPackageName(), "boonory-update", cb);
    }

    /** Fetch the companion from the same versioned release; validate its package and our signing key. */
    static void downloadAirPlay(Activity activity, DownloadCallback cb) {
        String version = currentVersion(activity);
        if (!version.matches("[0-9]+(?:\\.[0-9]+){1,2}")) {
            MAIN.post(() -> cb.onDone(false));
            return;
        }
        ReleaseInfo info = new ReleaseInfo(version, "",
                "https://github.com/Bonoryhq/Boonory-TV/releases/download/v" + version + "/boonory-airplay.apk");
        downloadAndInstall(activity, info, AirPlayPanelActivity.RECEIVER, "boonory-airplay", cb);
    }

    private static void downloadAndInstall(Activity activity, ReleaseInfo info, String expectedPackage,
                                           String fileName, DownloadCallback cb) {
        if (!DOWNLOADING.compareAndSet(false, true)) {
            MAIN.post(() -> cb.onDone(false));
            return;
        }
        new Thread(() -> {
            File dir = new File(activity.getFilesDir(), "updates");
            dir.mkdirs();
            File dst = new File(dir, fileName + ".apk");
            File tmp = new File(dir, fileName + ".part.apk");
            HttpURLConnection conn = null;
            try {
                URL source = new URL(info.apkUrl);
                if (!"https".equals(source.getProtocol()) || !"github.com".equalsIgnoreCase(source.getHost())
                        || !source.getPath().startsWith("/Bonoryhq/Boonory-TV/releases/download/")) {
                    MAIN.post(() -> cb.onDone(false));
                    return;
                }
                conn = (HttpURLConnection) source.openConnection();
                conn.setRequestProperty("User-Agent", "BoonoryTV");
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(20000);
                if (conn.getResponseCode() != 200) {
                    MAIN.post(() -> cb.onDone(false));
                    return;
                }
                long total = conn.getContentLengthLong();
                if (total > MAX_APK_BYTES) throw new java.io.IOException("APK too large");
                long read = 0;
                int lastPct = -1;
                try (InputStream in = conn.getInputStream();
                     FileOutputStream out = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[32768];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        read += n;
                        if (read > MAX_APK_BYTES) throw new java.io.IOException("APK too large");
                        if (total > 0) {
                            int pct = (int) ((read * 100L) / total);
                            if (pct != lastPct) {
                                lastPct = pct;
                                MAIN.post(() -> cb.onProgress(pct));
                            }
                        }
                    }
                }
                if (read == 0 || (total >= 0 && read != total)) throw new java.io.IOException("Incomplete APK");
                if (!isCompatibleApk(activity, tmp, expectedPackage)) throw new java.io.IOException("Incompatible APK");
                if (dst.exists() && !dst.delete()) throw new java.io.IOException("Cannot replace APK");
                if (!tmp.renameTo(dst) || dst.length() == 0) {
                    MAIN.post(() -> cb.onDone(false));
                    return;
                }
                MAIN.post(() -> {
                    cb.onDone(!activity.isFinishing() && !activity.isDestroyed() && installApk(activity, dst));
                });
            } catch (Throwable ignored) {
                tmp.delete();
                MAIN.post(() -> cb.onDone(false));
            } finally {
                if (conn != null) conn.disconnect();
                tmp.delete();
                DOWNLOADING.set(false);
            }
        }, "apk-download").start();
    }

    @SuppressWarnings("deprecation")
    private static boolean isCompatibleApk(Context context, File apk, String expectedPackage) throws PackageManager.NameNotFoundException {
        PackageManager pm = context.getPackageManager();
        PackageInfo signer = pm.getPackageInfo(context.getPackageName(), PackageManager.GET_SIGNATURES);
        PackageInfo candidate = pm.getPackageArchiveInfo(apk.getAbsolutePath(), PackageManager.GET_SIGNATURES);
        if (candidate == null || !expectedPackage.equals(candidate.packageName)
                || candidate.signatures == null || signer.signatures == null
                || !Arrays.equals(candidate.signatures, signer.signatures)) return false;
        long candidateCode = android.os.Build.VERSION.SDK_INT >= 28 ? candidate.getLongVersionCode() : candidate.versionCode;
        try {
            PackageInfo installed = pm.getPackageInfo(expectedPackage, PackageManager.GET_SIGNATURES);
            long installedCode = android.os.Build.VERSION.SDK_INT >= 28 ? installed.getLongVersionCode() : installed.versionCode;
            return candidateCode > installedCode && Arrays.equals(candidate.signatures, installed.signatures);
        } catch (PackageManager.NameNotFoundException absent) {
            // Only a new, explicitly requested companion install is allowed.
            return AirPlayPanelActivity.RECEIVER.equals(expectedPackage) && candidateCode > 0;
        }
    }

    private static boolean installApk(Activity activity, File apk) {
        try {
            Uri uri = FileProvider.getUriForFile(activity, activity.getPackageName() + ".fileprovider", apk);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.startActivity(intent);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    static boolean isNewer(String remote, String local) {
        String[] r = remote.split("\\.");
        String[] l = local.split("\\.");
        int len = Math.max(r.length, l.length);
        for (int i = 0; i < len; i++) {
            int rv = i < r.length ? parseIntSafe(r[i]) : 0;
            int lv = i < l.length ? parseIntSafe(l[i]) : 0;
            if (rv != lv) return rv > lv;
        }
        return false;
    }

    private static int parseIntSafe(String s) {
        try { return Integer.parseInt(s.replaceAll("[^0-9]", "")); }
        catch (Throwable ignored) { return 0; }
    }
}
