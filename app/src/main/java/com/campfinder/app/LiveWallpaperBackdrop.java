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

    private final TextureView dayView;
    private final TextureView nightView;
    private MediaPlayer dayPlayer;
    private MediaPlayer nightPlayer;
    private Surface daySurface;
    private Surface nightSurface;
    private boolean resumed;
    private float nightLevel;

    LiveWallpaperBackdrop(Context context, int dayRawRes, int nightRawRes) {
        super(context);
        dayView = createTextureView(context, dayRawRes, true);
        nightView = createTextureView(context, nightRawRes, false);
        nightView.setAlpha(0f);

        addView(dayView, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        addView(nightView, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private TextureView createTextureView(Context context, int rawRes, boolean isDay) {
        TextureView tv = new TextureView(context);
        tv.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(SurfaceTexture surfaceTexture, int width, int height) {
                initPlayer(rawRes, surfaceTexture, width, height, isDay);
            }

            @Override
            public void onSurfaceTextureSizeChanged(SurfaceTexture surfaceTexture, int width, int height) {
                updateCenterCropMatrix(isDay ? dayView : nightView,
                    isDay ? dayPlayer : nightPlayer, width, height);
            }

            @Override
            public boolean onSurfaceTextureDestroyed(SurfaceTexture surfaceTexture) {
                releasePlayer(isDay);
                return true;
            }

            @Override
            public void onSurfaceTextureUpdated(SurfaceTexture surfaceTexture) {
            }
        });
        return tv;
    }

    private void initPlayer(int rawRes, SurfaceTexture texture, int viewW, int viewH, boolean isDay) {
        releasePlayer(isDay);
        AssetFileDescriptor afd = getResources().openRawResourceFd(rawRes);
        if (afd == null) return;

        MediaPlayer mp = new MediaPlayer();
        try {
            mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            afd.close();
            Surface surface = new Surface(texture);
            mp.setSurface(surface);
            mp.setLooping(true);
            mp.setVolume(0f, 0f);
            mp.setOnPreparedListener(player -> {
                updateCenterCropMatrix(isDay ? dayView : nightView, player, viewW, viewH);
                if (resumed) player.start();
            });
            mp.prepareAsync();

            if (isDay) {
                daySurface = surface;
                dayPlayer = mp;
            } else {
                nightSurface = surface;
                nightPlayer = mp;
            }
        } catch (Exception ignored) {
            try {
                afd.close();
            } catch (Exception ignoredClose) {
            }
            mp.release();
        }
    }

    private void updateCenterCropMatrix(TextureView tv, MediaPlayer mp, int viewW, int viewH) {
        if (tv == null || mp == null || viewW <= 0 || viewH <= 0) return;
        int vidW = mp.getVideoWidth();
        int vidH = mp.getVideoHeight();
        if (vidW <= 0 || vidH <= 0) return;

        float viewRatio = (float) viewW / viewH;
        float videoRatio = (float) vidW / vidH;
        float scaleX = 1f;
        float scaleY = 1f;
        if (videoRatio > viewRatio) {
            scaleX = videoRatio / viewRatio;
        } else {
            scaleY = viewRatio / videoRatio;
        }

        float dx = (viewW - viewW * scaleX) * 0.5f;
        float dy = (viewH - viewH * scaleY) * 0.5f;

        Matrix matrix = new Matrix();
        matrix.setScale(scaleX, scaleY);
        matrix.postTranslate(dx, dy);
        tv.setTransform(matrix);
    }

    void setNightLevel(float level) {
        nightLevel = Math.max(0f, Math.min(1f, level));
        nightView.setAlpha(nightLevel);
    }

    void onHostResume() {
        resumed = true;
        nightView.setAlpha(nightLevel);
        safeStart(dayPlayer);
        safeStart(nightPlayer);
    }

    void onHostPause() {
        resumed = false;
        safePause(dayPlayer);
        safePause(nightPlayer);
    }

    void onHostDestroy() {
        resumed = false;
        releasePlayer(true);
        releasePlayer(false);
    }

    private void safeStart(MediaPlayer mp) {
        if (mp == null) return;
        try {
            if (!mp.isPlaying()) mp.start();
        } catch (IllegalStateException ignored) {
        }
    }

    private void safePause(MediaPlayer mp) {
        if (mp == null) return;
        try {
            if (mp.isPlaying()) mp.pause();
        } catch (IllegalStateException ignored) {
        }
    }

    private void releasePlayer(boolean isDay) {
        MediaPlayer mp = isDay ? dayPlayer : nightPlayer;
        Surface surface = isDay ? daySurface : nightSurface;
        if (isDay) {
            dayPlayer = null;
            daySurface = null;
        } else {
            nightPlayer = null;
            nightSurface = null;
        }
        if (mp != null) {
            try {
                mp.stop();
            } catch (Exception ignored) {
            }
            mp.release();
        }
        if (surface != null) {
            surface.release();
        }
    }
}
