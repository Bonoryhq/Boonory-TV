package com.gathin.tvhome;

/** A missing or unreadable metadata result is not proof of silence. */
enum WallpaperAudio {
    PRESENT, ABSENT, UNKNOWN;

    boolean matches(int filter, boolean video) {
        return filter == 0 || (video && ((filter == 1 && this == PRESENT)
                || (filter == 2 && this == ABSENT)));
    }
}
