package com.stellasnow.util;

import android.util.Log;

public final class Logx {
    public static final String TAG = "StellaSnow";

    private Logx() {
    }

    public static void i(String message) {
        Log.i(TAG, message);
    }

    public static void w(String message, Throwable t) {
        Log.w(TAG, message, t);
    }

    public static void e(String message, Throwable t) {
        Log.e(TAG, message, t);
    }
}
