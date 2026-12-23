package com.campfinder.app;

import android.content.Context;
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
        v.vibrate(VibrationEffect.createOneShot(millis, amplitude));
    }
}
