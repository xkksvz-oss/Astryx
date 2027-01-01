package com.sirius;

import android.app.Application;
import android.util.Log;

import com.sirius.core.SiriusCore;

public final class Sirius extends Application {
    private static final String TAG = "SIRIUS";
    private SiriusCore core;

    static {
        System.loadLibrary("sirius_native");
    }

    public static native String nativeVersion();

    @Override
    public void onCreate() {
        super.onCreate();
        core = new SiriusCore(this);
        Log.i(TAG, "SIRIUS core initialized: " + nativeVersion());
    }

    public SiriusCore getCore() { return core; }

    @Override
    public void onTerminate() {
        if (core != null) core.shutdown();
        super.onTerminate();
    }
}
