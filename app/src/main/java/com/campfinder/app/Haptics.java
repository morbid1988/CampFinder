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

    /** Crisp light tick for buttons and minor steps. */
    static void tap(Context context) {
        if (context == null) return;
        Vibrator v = vibrator(context);
        if (v == null || !hasVibratorSafe(v)) return;
        try {
            if (supportsPrimitive(v, VibrationEffect.Composition.PRIMITIVE_TICK)) {
                VibrationEffect.Composition comp = VibrationEffect.startComposition();
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.85f);
                if (send(v, comp.compose())) return;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                int amp = v.hasAmplitudeControl() ? 160 : VibrationEffect.DEFAULT_AMPLITUDE;
                if (send(v, VibrationEffect.createOneShot(24, amp))) return;
            }
            v.vibrate(24);
        } catch (Throwable ignored) {
        }
    }

    /** Gentle double-tap feel for captcha open or soft state shifts. */
    static void soft(Context context) {
        if (context == null) return;
        Vibrator v = vibrator(context);
        if (v == null || !hasVibratorSafe(v)) return;
        try {
            if (supportsPrimitive(v, VibrationEffect.Composition.PRIMITIVE_LOW_TICK)) {
                VibrationEffect.Composition comp = VibrationEffect.startComposition();
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.75f);
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.55f, 28);
                if (send(v, comp.compose())) return;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                long[] timings = {0, 18, 26, 16};
                int[] amps = v.hasAmplitudeControl()
                    ? new int[]{0, 120, 0, 90}
                    : new int[]{0, 255, 0, 255};
                if (send(v, VibrationEffect.createWaveform(timings, amps, -1))) return;
            }
            v.vibrate(26);
        } catch (Throwable ignored) {
        }
    }

    /** Smooth confirmation pulse for captcha finish, vaporize, or product rain. */
    static void strong(Context context) {
        if (context == null) return;
        Vibrator v = vibrator(context);
        if (v == null || !hasVibratorSafe(v)) return;
        try {
            if (supportsPrimitive(v, VibrationEffect.Composition.PRIMITIVE_CLICK)
                && supportsPrimitive(v, VibrationEffect.Composition.PRIMITIVE_LOW_TICK)) {
                VibrationEffect.Composition comp = VibrationEffect.startComposition();
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f);
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.7f, 35);
                if (send(v, comp.compose())) return;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                long[] timings = {0, 24, 22, 32, 36};
                int[] amps = v.hasAmplitudeControl()
                    ? new int[]{0, 150, 240, 170, 90}
                    : new int[]{0, 255, 0, 255, 0};
                if (send(v, VibrationEffect.createWaveform(timings, amps, -1))) return;
            }
            v.vibrate(75);
        } catch (Throwable ignored) {
        }
    }

    private static boolean hasVibratorSafe(Vibrator v) {
        try {
            return v.hasVibrator();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static Vibrator vibrator(Context context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                VibratorManager manager = (VibratorManager) context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                if (manager != null) {
                    Vibrator def = manager.getDefaultVibrator();
                    if (def != null) return def;
                }
            }
            return (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean send(Vibrator v, VibrationEffect effect) {
        if (effect == null) return false;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH));
                return true;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(effect, new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build());
                return true;
            }
            return false;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
