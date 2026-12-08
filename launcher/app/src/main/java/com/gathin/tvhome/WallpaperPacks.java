package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Environment;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Manages one shared active wallpaper pack for Home and the clock screensaver.
 */
final class WallpaperPacks {

    static final String DEFAULT_PACK_ID = "default";
    static final String SLEEP_PACK_ID = "sleep_default";
    private static final String PREFS = "wallpaper_packs";
    private static final String KEY_HOME_PACK = "home_pack";
    private static final String KEY_ACTIVE_PACK = "active_pack_v2";
    private static final String KEY_CUSTOM_PACKS = "custom_packs";
    private static final String KEY_ROTATION_MIN = "rotation_minutes";
    private static final String KEY_ROTATION_ORDER = "rotation_order";
    private static final String KEY_HOME_VOL = "home_volume";
    private static final String KEY_VOLUME = "volume_v2";
    private static final String KEY_NSFW = "nsfw_enabled";

    static final class PackInfo {
        final String id;
        final String title;
        final File dir;

        PackInfo(String id, String title, File dir) {
            this.id = id;
            this.title = title;
            this.dir = dir;
        }
    }

    static boolean isVideoFile(File file) {
        if (file == null) return false;
        String name = file.getName().toLowerCase(Locale.ROOT);
        return name.endsWith(".mp4") || name.endsWith(".mov") || name.endsWith(".webm") || name.endsWith(".mkv");
    }

    static boolean isImageFile(File file) {
        if (file == null) return false;
        String name = file.getName().toLowerCase(Locale.ROOT);
        return name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".png") || name.endsWith(".webp");
    }

    static boolean isMediaFile(File file) {
        return file != null && file.isFile() && file.length() > 0 && (isImageFile(file) || isVideoFile(file));
    }

    private static File rootFilesDir(Context ctx) {
        File ext = ctx.getExternalFilesDir(null);
        return ext != null ? ext : ctx.getFilesDir();
    }

    static File defaultWallpapersDir(Context ctx) {
        return new File(rootFilesDir(ctx), "wallpapers");
    }

    static File customMediaDir(Context ctx) {
        File dir = new File(rootFilesDir(ctx), "custom");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    static File packDir(Context ctx, String packId) {
        if (DEFAULT_PACK_ID.equals(packId)) {
            return defaultWallpapersDir(ctx);
        }
        File dir = new File(new File(rootFilesDir(ctx), "packs"), packId);
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    static long revision(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("wallpaper_revision", 0L);
    }

    static synchronized void markChanged(Context ctx) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putLong("wallpaper_revision", revision(ctx) + 1).apply();
    }

    // Migration only changes preferences. Legacy pack directories and keys remain intact for rollback.
    private static synchronized SharedPreferences sharedSettings(Context ctx) {
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!prefs.contains(KEY_ACTIVE_PACK) || !prefs.contains(KEY_VOLUME)) {
            SharedPreferences.Editor edit = prefs.edit();
            if (!prefs.contains(KEY_ACTIVE_PACK)) {
                edit.putString(KEY_ACTIVE_PACK, WallpaperMigration.activePack(null, prefs.getString(KEY_HOME_PACK, null)));
            }
            if (!prefs.contains(KEY_VOLUME)) {
                edit.putInt(KEY_VOLUME, WallpaperMigration.volume(null, prefs.contains(KEY_HOME_VOL) ? prefs.getInt(KEY_HOME_VOL, 0) : null));
            }
            edit.commit();
        }
        return prefs;
    }

    static String getActivePackId(Context ctx) {
        return sharedSettings(ctx).getString(KEY_ACTIVE_PACK, DEFAULT_PACK_ID);
    }

    static void setActivePackId(Context ctx, String packId) {
        SharedPreferences prefs = sharedSettings(ctx);
        if (packId.equals(prefs.getString(KEY_ACTIVE_PACK, DEFAULT_PACK_ID))) return;
        prefs.edit().putString(KEY_ACTIVE_PACK, packId).apply();
        ctx.getSharedPreferences("wallpaper_rotation", Context.MODE_PRIVATE).edit()
                .remove("image").remove("changed").remove("collection").apply();
    }

    static int getRotationMinutes(Context ctx, int fallback) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_ROTATION_MIN, fallback);
    }

    static void setRotationMinutes(Context ctx, int minutes) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_ROTATION_MIN, minutes).apply();
    }

    static String getRotationOrder(Context ctx, String fallback) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ROTATION_ORDER, fallback);
    }

    static void setRotationOrder(Context ctx, String order) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_ROTATION_ORDER, order).apply();
    }

    static int getVolume(Context ctx) {
        return sharedSettings(ctx).getInt(KEY_VOLUME, 0);
    }

    static void setVolume(Context ctx, int pct) {
        sharedSettings(ctx).edit().putInt(KEY_VOLUME, WallpaperMigration.volume(pct, null)).apply();
    }

    static boolean isNsfwEnabled(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_NSFW, false);
    }

    static void setNsfwEnabled(Context ctx, boolean enabled) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_NSFW, enabled).apply();
    }

    static List<PackInfo> listPacks(Context ctx) {
        boolean ru = "ru".equalsIgnoreCase(Locale.getDefault().getLanguage());
        Map<String, PackInfo> map = new LinkedHashMap<>();
        map.put(DEFAULT_PACK_ID, new PackInfo(DEFAULT_PACK_ID, ru ? "Основной набор" : "Default pack", defaultWallpapersDir(ctx)));
        // The former Sleep pack is an ordinary selectable collection, not a second destination.
        File legacy = packDir(ctx, SLEEP_PACK_ID);
        if (!listPackFiles(ctx, SLEEP_PACK_ID).isEmpty() || SLEEP_PACK_ID.equals(getActivePackId(ctx))) {
            map.put(SLEEP_PACK_ID, new PackInfo(SLEEP_PACK_ID, ru ? "Сохранённый ночной набор" : "Saved night pack", legacy));
        }
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Set<String> custom = prefs.getStringSet(KEY_CUSTOM_PACKS, Collections.emptySet());
        List<String> sorted = new ArrayList<>(custom);
        Collections.sort(sorted);
        for (String entry : sorted) {
            int sep = entry.indexOf('|');
            if (sep > 0) {
                String id = entry.substring(0, sep);
                String title = entry.substring(sep + 1);
                map.put(id, new PackInfo(id, title, packDir(ctx, id)));
            }
        }
        return new ArrayList<>(map.values());
    }

    static String getPackTitle(Context ctx, String packId) {
        for (PackInfo info : listPacks(ctx)) {
            if (info.id.equals(packId)) return info.title;
        }
        return packId;
    }

    static PackInfo createCustomPack(Context ctx, String title) {
        String clean = title == null ? "" : title.trim().replace("|", " ");
        if (clean.isEmpty()) clean = "Мой набор";
        String id = "pack_" + System.currentTimeMillis();
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Set<String> next = new HashSet<>(prefs.getStringSet(KEY_CUSTOM_PACKS, Collections.emptySet()));
        next.add(id + "|" + clean);
        prefs.edit().putStringSet(KEY_CUSTOM_PACKS, next).apply();
        File dir = packDir(ctx, id);
        return new PackInfo(id, clean, dir);
    }

    static boolean isBuiltInPack(String packId) {
        return DEFAULT_PACK_ID.equals(packId) || SLEEP_PACK_ID.equals(packId);
    }

    static void deleteCustomPack(Context ctx, String packId) {
        if (isBuiltInPack(packId)) return;
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Set<String> cur = prefs.getStringSet(KEY_CUSTOM_PACKS, Collections.emptySet());
        Set<String> next = new HashSet<>();
        for (String entry : cur) {
            if (!entry.startsWith(packId + "|")) next.add(entry);
        }
        SharedPreferences.Editor ed = prefs.edit().putStringSet(KEY_CUSTOM_PACKS, next);
        if (packId.equals(getActivePackId(ctx))) setActivePackId(ctx, DEFAULT_PACK_ID);
        ed.apply();
        File dir = packDir(ctx, packId);
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) f.delete();
        }
        dir.delete();
    }

    static List<File> listPackFiles(Context ctx, String packId) {
        File dir = packDir(ctx, packId);
        File[] children = dir.listFiles();
        if (children == null || children.length == 0) return Collections.emptyList();
        Arrays.sort(children, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        List<File> out = new ArrayList<>();
        for (File f : children) {
            if (isMediaFile(f)) out.add(f);
        }
        return out;
    }

    static List<File> getActiveFiles(Context ctx, Config cfg) {
        String packId = getActivePackId(ctx);
        List<File> files = listPackFiles(ctx, packId);
        if (!files.isEmpty()) return files;
        return cfg != null ? cfg.wallpapers : Collections.emptyList();
    }

    static boolean packContains(Context ctx, String packId, String fileName) {
        File f = new File(packDir(ctx, packId), fileName);
        return f.isFile() && f.length() > 0;
    }

    static boolean removeFromPack(Context ctx, String packId, String fileName) {
        File f = new File(packDir(ctx, packId), fileName);
        return !f.exists() || f.delete();
    }

    static boolean copyToPack(Context ctx, File source, String packId, String targetName) {
        File dst = new File(packDir(ctx, packId), targetName);
        if (dst.getParentFile() != null && !dst.getParentFile().exists()) {
            dst.getParentFile().mkdirs();
        }
        try (InputStream in = new FileInputStream(source);
             OutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return dst.length() > 0;
        } catch (Exception e) {
            dst.delete();
            return false;
        }
    }

    static List<File> listLocalCustomMedia(Context ctx) {
        List<File> dirs = new ArrayList<>();
        dirs.add(customMediaDir(ctx));
        try {
            dirs.add(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS));
            dirs.add(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES));
            dirs.add(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES));
        } catch (Throwable ignored) {}
        List<File> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (File dir : dirs) {
            if (dir == null || !dir.isDirectory()) continue;
            File[] list = dir.listFiles();
            if (list == null) continue;
            for (File f : list) {
                if (isMediaFile(f) && seen.add(f.getAbsolutePath())) {
                    out.add(f);
                }
            }
        }
        Collections.sort(out, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        return out;
    }
}
