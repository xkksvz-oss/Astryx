package com.afterdarkz.astrx.runtime;

import android.app.Activity;
import android.app.Application;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Auto-start entry point injected into the Minecraft package manifest.
 * It registers against the actual Minecraft Application; it does not launch
 * a second Activity, request SYSTEM_ALERT_WINDOW, or depend on a launcher.
 */
public final class AstryxBootstrapProvider extends ContentProvider
        implements Application.ActivityLifecycleCallbacks {
    private static final String TAG = "ASTRYX";
    private static final String MINECRAFT_PACKAGE = "com.mojang.minecraftpe";

    private final Map<Activity, AstryxOverlayController> controllers = new WeakHashMap<>();
    private Application application;
    private boolean nativeReady;

    @Override
    public boolean onCreate() {
        if (getContext() == null) return false;
        application = (Application) getContext().getApplicationContext();
        boolean jniReady = AstryxNative.initialize();
        boolean modulesReady = EmbeddedModuleLoader.initialize(getContext());
        nativeReady = jniReady && modulesReady;
        application.registerActivityLifecycleCallbacks(this);
        Log.i(TAG, "Embedded bootstrap started; native=" + jniReady
                + ", modules=" + modulesReady);
        return true;
    }

    @Override
    public void onActivityResumed(Activity activity) {
        if (!MINECRAFT_PACKAGE.equals(activity.getPackageName())) return;
        AstryxOverlayController controller;
        synchronized (controllers) {
            controller = controllers.get(activity);
            if (controller == null) {
                controller = new AstryxOverlayController(activity, nativeReady);
                controllers.put(activity, controller);
            }
        }
        // ActivityLifecycleCallbacks are delivered on the main thread. Resume
        // synchronously so a fast pause cannot be overtaken by a stale posted attach.
        controller.onResume();
    }

    @Override
    public void onActivityPaused(Activity activity) {
        AstryxOverlayController controller;
        synchronized (controllers) {
            controller = controllers.get(activity);
        }
        if (controller != null) controller.detach();
    }

    @Override
    public void onActivityDestroyed(Activity activity) {
        AstryxOverlayController controller;
        synchronized (controllers) {
            controller = controllers.remove(activity);
        }
        if (controller != null) controller.dispose();
    }

    @Override public void onActivityCreated(Activity a, Bundle b) {}
    @Override public void onActivityStarted(Activity a) {}
    @Override public void onActivityStopped(Activity a) {}
    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) { return null; }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection,
                                String[] selectionArgs) { return 0; }
}
