package com.gathin.tvhome;

import android.media.MediaExtractor;
import android.media.MediaFormat;
import java.io.File;

final class WallpaperAudioProbe {
    private WallpaperAudioProbe() {}

    static WallpaperAudio inspect(File file) {
        MediaExtractor extractor = new MediaExtractor();
        try {
            extractor.setDataSource(file.getAbsolutePath());
            boolean video = false;
            boolean audio = false;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                String mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME);
                if (mime != null) {
                    video |= mime.startsWith("video/");
                    audio |= mime.startsWith("audio/");
                }
            }
            return !video ? WallpaperAudio.UNKNOWN : audio ? WallpaperAudio.PRESENT : WallpaperAudio.ABSENT;
        } catch (Exception e) {
            return WallpaperAudio.UNKNOWN;
        } finally {
            extractor.release();
        }
    }
}
