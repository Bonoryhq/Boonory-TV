package com.gathin.tvhome;

/** Pure preference migration policy; an existing unified value always wins. */
final class WallpaperMigration {
    private WallpaperMigration() {}

    static String activePack(String current, String legacyHome) {
        return current != null ? current : legacyHome != null ? legacyHome : "default";
    }

    static int volume(Integer current, Integer legacyHome) {
        int value = current != null ? current : legacyHome != null ? legacyHome : 0;
        return Math.max(0, Math.min(100, value));
    }
}
