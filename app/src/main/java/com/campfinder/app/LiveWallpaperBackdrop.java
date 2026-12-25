package com.campfinder.app;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.view.Surface;
import android.view.TextureView;
import android.view.ViewGroup;
import android.widget.FrameLayout;

final class LiveWallpaperBackdrop extends FrameLayout {

    private final Channel dayChannel;
    private final Channel nightChannel;
    private boolean resumed;
    private float nightLevel;

    LiveWallpaperBackdrop(Context context, int dayRawRes, int nightRawRes) {
        super(context);
        dayChannel = new Channel(context, dayRawRes);
        nightChannel = new Channel(context, nightRawRes);

        addView(dayChannel.view, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        addView(nightChannel.view, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        applyNightAlpha();
    }

    void setNightLevel(float level) {
        nightLevel = Math.max(0f, Math.min(1f, level));
        applyNightAlpha();
        if (resumed) syncPlaybackState();
    }

    private void applyNightAlpha() {
        nightChannel.view.setAlpha(nightLevel);
        dayChannel.view.setAlpha(1f - nightLevel * 0.85f);
        dayChannel.view.setVisibility(nightLevel >= 0.999f ? INVISIBLE : VISIBLE);
        nightChannel.view.setVisibility(nightLevel <= 0.001f ? INVISIBLE : VISIBLE);
    }

    private void syncPlaybackState() {
        if (nightLevel >= 0.5f) {
            nightChannel.resume();
            dayChannel.pause();
        } else {
            dayChannel.resume();
            nightChannel.pause();
        }
    }

    void onHostResume() {
        resumed = true;
        applyNightAlpha();
        syncPlaybackState();
    }

    void onHostPause() {
        resumed = false;
        dayChannel.pause();
        nightChannel.pause();
    }

    void onHostDestroy() {
        resumed = false;
        dayChannel.release();
        nightChannel.release();
    }

    private final class Channel {
        final TextureView view;
        private final int rawRes;
        private MediaPlayer player;
        private Surface surface;
        private boolean prepared;
        private int viewW, viewH;

        Channel(Context context, int rawRes) {
            this.rawRes = rawRes;
            this.view = new TextureView(context);
            this.view.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
                @Override
                public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
                    viewW = w;
                    viewH = h;
                    initPlayer(st);
                }

                @Override
                public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) {
                    viewW = w;
                    viewH = h;
                    updateMatrix();
                }

                @Override
                public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
                    release();
                    return true;
                }

                @Override
                public void onSurfaceTextureUpdated(SurfaceTexture st) {
                }
            });
        }

        private void initPlayer(SurfaceTexture st) {
            release();
            AssetFileDescriptor afd;
            try {
                afd = getResources().openRawResourceFd(rawRes);
            } catch (Exception ignored) {
                return;
            }
            if (afd == null) return;

            MediaPlayer mp = new MediaPlayer();
            try {
                mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                afd.close();

                Surface surf = new Surface(st);
                mp.setSurface(surf);
                mp.setLooping(true);
                mp.setVolume(0f, 0f);
                mp.setOnPreparedListener(p -> {
                    prepared = true;
                    updateMatrix();
                    if (resumed) syncPlaybackState();
                });
                mp.prepareAsync();
                surface = surf;
                player = mp;
            } catch (Exception ignored) {
                try {
                    afd.close();
                } catch (Exception ignoredClose) {
                }
                mp.release();
            }
        }

        void resume() {
            if (player == null || !prepared) return;
            try {
                if (!player.isPlaying()) player.start();
            } catch (IllegalStateException ignored) {
            }
        }

        void pause() {
            if (player == null) return;
            try {
                if (player.isPlaying()) player.pause();
            } catch (IllegalStateException ignored) {
            }
        }

        void release() {
            prepared = false;
            if (player != null) {
                try {
                    player.stop();
                } catch (Exception ignored) {
                }
                player.release();
                player = null;
            }
            if (surface != null) {
                surface.release();
                surface = null;
            }
        }

        private void updateMatrix() {
            if (player == null || viewW <= 0 || viewH <= 0) return;
            int vw = player.getVideoWidth();
            int vh = player.getVideoHeight();
            if (vw <= 0 || vh <= 0) return;

            float viewRatio = (float) viewW / viewH;
            float videoRatio = (float) vw / vh;
            float sx = 1f, sy = 1f;
            if (videoRatio > viewRatio) {
                sx = videoRatio / viewRatio;
            } else {
                sy = viewRatio / videoRatio;
            }
            float dx = (viewW - viewW * sx) * 0.5f;
            float dy = (viewH - viewH * sy) * 0.5f;
            Matrix m = new Matrix();
            m.setScale(sx, sy);
            m.postTranslate(dx, dy);
            view.setTransform(m);
        }
    }
}
