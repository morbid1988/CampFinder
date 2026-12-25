package com.campfinder.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;
import android.view.TextureView;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;

final class LiveWallpaperBackdrop extends FrameLayout {

    private static final long POLL_INTERVAL_MS = 120L;
    private static final int FADE_WINDOW_MS = 550;
    private static final int LOOP_START_MS = 1000;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Channel dayChannel;
    private final Channel nightChannel;

    private boolean resumed;
    private float nightLevel;
    private boolean loopMonitorRunning;

    private final Runnable loopMonitor = new Runnable() {
        @Override
        public void run() {
            if (!resumed) {
                loopMonitorRunning = false;
                return;
            }
            dayChannel.tickLoopBlend();
            nightChannel.tickLoopBlend();
            handler.postDelayed(this, POLL_INTERVAL_MS);
        }
    };

    LiveWallpaperBackdrop(Context context, int dayRawRes, int nightRawRes) {
        super(context);
        dayChannel = new Channel(context, dayRawRes, true);
        nightChannel = new Channel(context, nightRawRes, false);

        nightChannel.container.setAlpha(0f);

        addView(dayChannel.container, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        addView(nightChannel.container, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    void setNightLevel(float level) {
        nightLevel = Math.max(0f, Math.min(1f, level));
        nightChannel.container.setAlpha(nightLevel);
    }

    void onHostResume() {
        resumed = true;
        nightChannel.container.setAlpha(nightLevel);
        dayChannel.onResume();
        nightChannel.onResume();
        startLoopMonitor();
    }

    void onHostPause() {
        resumed = false;
        stopLoopMonitor();
        dayChannel.onPause();
        nightChannel.onPause();
    }

    void onHostDestroy() {
        resumed = false;
        stopLoopMonitor();
        dayChannel.release();
        nightChannel.release();
        handler.removeCallbacksAndMessages(null);
    }

    private void startLoopMonitor() {
        if (loopMonitorRunning) return;
        loopMonitorRunning = true;
        handler.removeCallbacks(loopMonitor);
        handler.postDelayed(loopMonitor, POLL_INTERVAL_MS);
    }

    private void stopLoopMonitor() {
        loopMonitorRunning = false;
        handler.removeCallbacks(loopMonitor);
    }

    private final class Channel {
        final FrameLayout container;
        private final int rawRes;
        private final TextureView primaryView;
        private final TextureView secondaryView;

        private MediaPlayer primaryPlayer;
        private MediaPlayer secondaryPlayer;
        private Surface primarySurface;
        private Surface secondarySurface;

        private boolean primaryReady;
        private boolean secondaryReady;
        private boolean blending;
        private int durationMs = -1;
        private ValueAnimator blendAnimator;

        Channel(Context context, int rawRes, boolean isDay) {
            this.rawRes = rawRes;
            this.container = new FrameLayout(context);

            primaryView = new TextureView(context);
            secondaryView = new TextureView(context);
            secondaryView.setAlpha(0f);

            container.addView(primaryView, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            container.addView(secondaryView, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            primaryView.setSurfaceTextureListener(createListener(true));
            secondaryView.setSurfaceTextureListener(createListener(false));
        }

        private TextureView.SurfaceTextureListener createListener(final boolean isPrimary) {
            return new TextureView.SurfaceTextureListener() {
                @Override
                public void onSurfaceTextureAvailable(SurfaceTexture surfaceTexture, int width, int height) {
                    initPlayer(isPrimary, surfaceTexture, width, height);
                }

                @Override
                public void onSurfaceTextureSizeChanged(SurfaceTexture surfaceTexture, int width, int height) {
                    TextureView tv = isPrimary ? primaryView : secondaryView;
                    MediaPlayer mp = isPrimary ? primaryPlayer : secondaryPlayer;
                    updateCenterCropMatrix(tv, mp, width, height);
                }

                @Override
                public boolean onSurfaceTextureDestroyed(SurfaceTexture surfaceTexture) {
                    releasePlayer(isPrimary);
                    return true;
                }

                @Override
                public void onSurfaceTextureUpdated(SurfaceTexture surfaceTexture) {
                }
            };
        }

        private void initPlayer(final boolean isPrimary, SurfaceTexture texture, int viewW, int viewH) {
            releasePlayer(isPrimary);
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

                Surface surface = new Surface(texture);
                mp.setSurface(surface);
                mp.setLooping(false);
                mp.setVolume(0f, 0f);

                mp.setOnPreparedListener(player -> {
                    int dur = player.getDuration();
                    if (dur > 0) durationMs = dur;

                    TextureView tv = isPrimary ? primaryView : secondaryView;
                    updateCenterCropMatrix(tv, player, viewW, viewH);

                    if (isPrimary) {
                        primaryReady = true;
                        if (resumed) safeStart(player);
                    } else {
                        secondaryReady = true;
                        int startPos = (durationMs > LOOP_START_MS + 2000) ? LOOP_START_MS : 0;
                        try {
                            player.seekTo(startPos);
                        } catch (IllegalStateException ignored) {
                        }
                    }
                });

                mp.setOnCompletionListener(player -> {
                    if (!resumed) return;
                    int startPos = (durationMs > LOOP_START_MS + 2000) ? LOOP_START_MS : 0;
                    try {
                        player.seekTo(startPos);
                        safeStart(player);
                    } catch (IllegalStateException ignored) {
                    }
                });

                mp.prepareAsync();

                if (isPrimary) {
                    primarySurface = surface;
                    primaryPlayer = mp;
                } else {
                    secondarySurface = surface;
                    secondaryPlayer = mp;
                }
            } catch (Exception ignored) {
                try {
                    afd.close();
                } catch (Exception ignoredClose) {
                }
                mp.release();
            }
        }

        void tickLoopBlend() {
            if (blending || !primaryReady || !secondaryReady || primaryPlayer == null || secondaryPlayer == null) {
                return;
            }
            int dur = durationMs > 0 ? durationMs : primaryPlayer.getDuration();
            if (dur <= FADE_WINDOW_MS + 1500) return;

            int pos;
            try {
                if (!primaryPlayer.isPlaying()) return;
                pos = primaryPlayer.getCurrentPosition();
            } catch (IllegalStateException ignored) {
                return;
            }

            if (pos >= dur - FADE_WINDOW_MS) {
                blending = true;
                int startPos = Math.min(LOOP_START_MS, Math.max(0, dur / 5));
                try {
                    secondaryPlayer.seekTo(startPos);
                    safeStart(secondaryPlayer);
                } catch (IllegalStateException ignored) {
                }

                if (blendAnimator != null) blendAnimator.cancel();
                blendAnimator = ValueAnimator.ofFloat(0f, 1f);
                blendAnimator.setDuration(FADE_WINDOW_MS);
                blendAnimator.setInterpolator(new LinearInterpolator());
                blendAnimator.addUpdateListener(anim -> {
                    float t = (Float) anim.getAnimatedValue();
                    secondaryView.setAlpha(t);
                    primaryView.setAlpha(1f - t);
                });
                blendAnimator.addListener(new android.animation.AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(android.animation.Animator animation) {
                        swapChannels();
                        blending = false;
                    }
                });
                blendAnimator.start();
            }
        }

        private void swapChannels() {
            MediaPlayer tmpMp = primaryPlayer;
            primaryPlayer = secondaryPlayer;
            secondaryPlayer = tmpMp;

            Surface tmpSurf = primarySurface;
            primarySurface = secondarySurface;
            secondarySurface = tmpSurf;

            primaryView.setAlpha(1f);
            secondaryView.setAlpha(0f);
            primaryView.bringToFront();

            if (secondaryPlayer != null) {
                try {
                    secondaryPlayer.pause();
                    int startPos = (durationMs > LOOP_START_MS + 2000) ? LOOP_START_MS : 0;
                    secondaryPlayer.seekTo(startPos);
                } catch (IllegalStateException ignored) {
                }
            }
        }

        void onResume() {
            if (primaryReady) safeStart(primaryPlayer);
        }

        void onPause() {
            if (blendAnimator != null) {
                blendAnimator.cancel();
                blendAnimator = null;
            }
            blending = false;
            primaryView.setAlpha(1f);
            secondaryView.setAlpha(0f);
            safePause(primaryPlayer);
            safePause(secondaryPlayer);
        }

        void release() {
            onPause();
            releasePlayer(true);
            releasePlayer(false);
        }

        private void releasePlayer(boolean isPrimary) {
            MediaPlayer mp = isPrimary ? primaryPlayer : secondaryPlayer;
            Surface surface = isPrimary ? primarySurface : secondarySurface;
            if (isPrimary) {
                primaryPlayer = null;
                primarySurface = null;
                primaryReady = false;
            } else {
                secondaryPlayer = null;
                secondarySurface = null;
                secondaryReady = false;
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
    }
}
