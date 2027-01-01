package com.sirius;

import android.app.Application;
import android.util.Log;

public final class Sirius extends Application {
    private static final String TAG = "SIRIUS";

    static {
        System.loadLibrary("sirius_native");
    }

    public static native String nativeVersion();

    @Override
    public void onCreate() {
        super.onCreate();
        Log.i(TAG, "SIRIUS core initialized: " + nativeVersion());
    }
}
