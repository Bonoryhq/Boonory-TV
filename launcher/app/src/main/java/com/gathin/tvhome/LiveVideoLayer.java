package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import java.io.File;

/**
 * Hardware-accelerated looping video layer (CENTER_CROP) for live MP4/MOV wallpapers
 * on both Home and the Sleep screensaver.
 */
final class LiveVideoLayer implements TextureView.SurfaceTextureListener {

    private final TextureView textureView;
    private MediaPlayer player;
    private Surface surface;
    private File pendingFile;
    private int videoW;
    private int videoH;
    private float volume = 0f;
    private boolean wantedPlaying;
    private boolean prepared;

    LiveVideoLayer(Context context, FrameLayout root, int index) {
        textureView = new TextureView(context);
        textureView.setSurfaceTextureListener(this);
        textureView.setVisibility(View.GONE);
        root.addView(textureView, index, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    void play(File file) {
        if (file == null || !file.isFile()) {
            stop();
            return;
        }
        wantedPlaying = true;
        if (file.equals(pendingFile) && player != null) {
            try {
                if (prepared && !player.isPlaying()) player.start();
                textureView.setVisibility(View.VISIBLE);
                return;
            } catch (IllegalStateException ignored) {}
        }
        pendingFile = file;
        textureView.setVisibility(View.VISIBLE);
        if (surface != null) startMediaPlayer();
    }

    void setVolume(int percent) {
        int clamped = Math.max(0, Math.min(100, percent));
        volume = clamped / 100f;
        if (player != null) {
            try { player.setVolume(volume, volume); } catch (IllegalStateException ignored) {}
        }
    }

    void pause() {
        wantedPlaying = false;
        if (player != null && prepared) {
            try {
                if (player.isPlaying()) player.pause();
            } catch (IllegalStateException ignored) {}
        }
    }

    void stop() {
        wantedPlaying = false;
        pendingFile = null;
        releasePlayer();
        textureView.setVisibility(View.GONE);
    }

    private void startMediaPlayer() {
        releasePlayer();
        if (pendingFile == null || surface == null) return;
        try {
            MediaPlayer mp = new MediaPlayer();
            player = mp;
            mp.setDataSource(pendingFile.getAbsolutePath());
            mp.setSurface(surface);
            mp.setLooping(true);
            mp.setVolume(volume, volume);
            mp.setOnVideoSizeChangedListener((p, w, h) -> {
                if (p != player) return;
                videoW = w;
                videoH = h;
                applyCenterCrop();
            });
            mp.setOnPreparedListener(p -> {
                if (p != player) return;
                prepared = true;
                videoW = p.getVideoWidth();
                videoH = p.getVideoHeight();
                applyCenterCrop();
                if (wantedPlaying) p.start();
            });
            mp.setOnErrorListener((p, what, extra) -> {
                if (p == player) stop();
                return true;
            });
            mp.prepareAsync();
        } catch (Throwable ignored) {
            stop();
        }
    }

    private void applyCenterCrop() {
        int vw = textureView.getWidth();
        int vh = textureView.getHeight();
        if (vw <= 0 || vh <= 0 || videoW <= 0 || videoH <= 0) return;
        float sx = (float) vw / videoW;
        float sy = (float) vh / videoH;
        float scale = Math.max(sx, sy);
        float scaledW = videoW * scale;
        float scaledH = videoH * scale;
        Matrix m = new Matrix();
        m.setScale(scaledW / vw, scaledH / vh, vw / 2f, vh / 2f);
        textureView.setTransform(m);
    }

    private void releasePlayer() {
        prepared = false;
        if (player != null) {
            try { player.stop(); } catch (Throwable ignored) {}
            try { player.release(); } catch (Throwable ignored) {}
            player = null;
        }
    }

    @Override
    public void onSurfaceTextureAvailable(SurfaceTexture st, int width, int height) {
        surface = new Surface(st);
        if (pendingFile != null && wantedPlaying) startMediaPlayer();
    }

    @Override
    public void onSurfaceTextureSizeChanged(SurfaceTexture st, int width, int height) {
        applyCenterCrop();
    }

    @Override
    public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
        releasePlayer();
        if (surface != null) {
            surface.release();
            surface = null;
        }
        return true;
    }

    @Override
    public void onSurfaceTextureUpdated(SurfaceTexture st) {}
}
