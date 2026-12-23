package com.campfinder.app;

import android.content.Context;
import android.media.AudioAttributes;
import android.os.Build;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;

final class Haptics {
    private Haptics() {
    }

    private static boolean supportsPrimitive(Vibrator v, int primitive) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || v == null) return false;
        try {
            boolean[] res = v.arePrimitivesSupported(primitive);
            return res != null && res.length > 0 && res[0];
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Crisp iOS-like light tick for buttons and minor steps. */
    static void tap(Context context) {
        if (context == null) return;
        Vibrator v = vibrator(context);
        if (v == null || !v.hasVibrator()) return;
        try {
            if (supportsPrimitive(v, VibrationEffect.Composition.PRIMITIVE_TICK)) {
                VibrationEffect.Composition comp = VibrationEffect.startComposition();
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.72f);
                send(v, comp.compose());
                return;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                int amp = v.hasAmplitudeControl() ? 115 : VibrationEffect.DEFAULT_AMPLITUDE;
                send(v, VibrationEffect.createOneShot(20, amp));
            } else {
                v.vibrate(20);
            }
        } catch (Exception ignored) {
        }
    }

    /** Gentle double-tap feel for slider release or soft state shifts. */
    static void soft(Context context) {
        if (context == null) return;
        Vibrator v = vibrator(context);
        if (v == null || !v.hasVibrator()) return;
        try {
            if (supportsPrimitive(v, VibrationEffect.Composition.PRIMITIVE_LOW_TICK)) {
                VibrationEffect.Composition comp = VibrationEffect.startComposition();
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.55f);
                send(v, comp.compose());
                return;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                long[] timings = {0, 14, 24, 12};
                int[] amps = v.hasAmplitudeControl()
                    ? new int[]{0, 75, 0, 45}
                    : new int[]{0, 255, 0, 255};
                send(v, VibrationEffect.createWaveform(timings, amps, -1));
            } else {
                v.vibrate(18);
            }
        } catch (Exception ignored) {
        }
    }

    /** Smooth confirmation pulse (ramp up, brief peak, quick decay) instead of a harsh buzz. */
    static void strong(Context context) {
        if (context == null) return;
        Vibrator v = vibrator(context);
        if (v == null || !v.hasVibrator()) return;
        try {
            if (supportsPrimitive(v, VibrationEffect.Composition.PRIMITIVE_CLICK)
                && supportsPrimitive(v, VibrationEffect.Composition.PRIMITIVE_LOW_TICK)) {
                VibrationEffect.Composition comp = VibrationEffect.startComposition();
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.9f);
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.45f, 35);
                send(v, comp.compose());
                return;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                long[] timings = {0, 18, 22, 28, 34};
                int[] amps = v.hasAmplitudeControl()
                    ? new int[]{0, 110, 210, 130, 50}
                    : new int[]{0, 255, 0, 255, 0};
                send(v, VibrationEffect.createWaveform(timings, amps, -1));
            } else {
                v.vibrate(65);
            }
        } catch (Exception ignored) {
        }
    }

    private static Vibrator vibrator(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibratorManager manager = (VibratorManager) context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
            return manager != null ? manager.getDefaultVibrator() : null;
        }
        return (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
    }

    private static void send(Vibrator v, VibrationEffect effect) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_MEDIA));
        } else {
            v.vibrate(effect, new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build());
        }
    }
}
