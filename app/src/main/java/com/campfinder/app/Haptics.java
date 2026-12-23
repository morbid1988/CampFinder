package com.campfinder.app;

import android.content.Context;
import android.media.AudioAttributes;
import android.os.Build;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;

final class Haptics {
    private Haptics() {
    }

    /** Full strength; a longer pulse is what makes it feel stronger. */
    static void tap(Context context) {
        buzz(context, 60, 255);
    }

    static void strong(Context context) {
        buzz(context, 165, 255);
    }

    private static void buzz(Context context, int millis, int strength) {
        Vibrator v = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
        if (v == null || !v.hasVibrator()) return;
        int amplitude = v.hasAmplitudeControl() ? strength : VibrationEffect.DEFAULT_AMPLITUDE;
        VibrationEffect effect = VibrationEffect.createOneShot(millis, amplitude);
        // Sent as media vibration, so it still works when the phone's "touch feedback" is off.
        if (Build.VERSION.SDK_INT >= 33) {
            v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_MEDIA));
        } else {
            v.vibrate(effect, new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build());
        }
    }
}
