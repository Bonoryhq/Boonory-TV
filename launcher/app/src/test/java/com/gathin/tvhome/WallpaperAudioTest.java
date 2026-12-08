package com.gathin.tvhome;

import org.junit.Test;
import static org.junit.Assert.*;

public class WallpaperAudioTest {
    @Test public void anyIncludesUnknownAndPhotos() {
        assertTrue(WallpaperAudio.UNKNOWN.matches(0, true));
        assertTrue(WallpaperAudio.UNKNOWN.matches(0, false));
    }
    @Test public void withAudioRequiresVerifiedVideoTrack() {
        assertTrue(WallpaperAudio.PRESENT.matches(1, true));
        assertFalse(WallpaperAudio.UNKNOWN.matches(1, true));
        assertFalse(WallpaperAudio.ABSENT.matches(1, true));
        assertFalse(WallpaperAudio.PRESENT.matches(1, false));
    }
    @Test public void silenceIsNotUnknownOrPhoto() {
        assertTrue(WallpaperAudio.ABSENT.matches(2, true));
        assertFalse(WallpaperAudio.UNKNOWN.matches(2, true));
        assertFalse(WallpaperAudio.PRESENT.matches(2, true));
        assertFalse(WallpaperAudio.ABSENT.matches(2, false));
    }
}
