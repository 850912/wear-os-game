package com.example.wearboardgames;

import android.content.SharedPreferences;
import android.os.Build;
import android.view.HapticFeedbackConstants;
import android.view.View;

/** Single gate for haptic feedback so every game honors the global toggle. */
public final class HapticsManager {
    private HapticsManager() {}

    public static boolean perform(View view, SharedPreferences prefs, int constant) {
        return AppSettings.haptics(prefs) && view.performHapticFeedback(constant);
    }

    /** Crisp detent tick for rotary crown / bezel steps (API 34+ segment tick with fallback). */
    public static boolean rotaryTick(View view, SharedPreferences prefs) {
        int constant = Build.VERSION.SDK_INT >= 34
                ? HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
                : HapticFeedbackConstants.CLOCK_TICK;
        return perform(view, prefs, constant);
    }
}
