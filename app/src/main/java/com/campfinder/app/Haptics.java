package com.campfinder.app;

import android.content.Context;
import android.os.VibrationEffect;
import android.os.Vibrator;

final class Haptics {
    private Haptics() {
    }

    /** A 12 ms pulse at low strength is not felt on many phones, so use a firmer one. */
    static void tap(Context context) {
        buzz(context, 28, 180);
    }

    static void strong(Context context) {
        buzz(context, 55, 255);
    }

    private static void buzz(Context context, int millis, int strength) {
        Vibrator v = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
        if (v == null || !v.hasVibrator()) return;
        int amplitude = v.hasAmplitudeControl() ? strength : VibrationEffect.DEFAULT_AMPLITUDE;
        v.vibrate(VibrationEffect.createOneShot(millis, amplitude));
    }
}
