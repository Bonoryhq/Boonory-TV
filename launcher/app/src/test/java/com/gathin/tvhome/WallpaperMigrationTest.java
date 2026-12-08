package com.gathin.tvhome;

import org.junit.Test;
import static org.junit.Assert.*;

public class WallpaperMigrationTest {
    @Test public void defaultsAreSilent() {
        assertEquals("default", WallpaperMigration.activePack(null, null));
        assertEquals(0, WallpaperMigration.volume(null, null));
    }
    @Test public void legacySelectionAndVolumeSurvive() {
        assertEquals("pack_123", WallpaperMigration.activePack(null, "pack_123"));
        assertEquals(35, WallpaperMigration.volume(null, 35));
    }
    @Test public void repeatedMigrationPreservesNewSettings() {
        assertEquals("sleep_default", WallpaperMigration.activePack("sleep_default", "pack_123"));
        assertEquals(0, WallpaperMigration.volume(0, 35));
        assertEquals(100, WallpaperMigration.volume(150, null));
    }
}
