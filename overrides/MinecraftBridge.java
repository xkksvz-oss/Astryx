package com.afterdarkz.astrx;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import java.util.Locale;

public final class MinecraftBridge {
    public static final String PACKAGE_NAME = "com.mojang.minecraftpe";

    private MinecraftBridge() {}

    public static boolean isInstalled(Context context) {
        try {
            context.getPackageManager().getPackageInfo(PACKAGE_NAME, 0);
            return true;
        } catch (PackageManager.NameNotFoundException | RuntimeException error) {
            return false;
        }
    }

    public static String getVersionName(Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(PACKAGE_NAME, 0);
            return info.versionName == null ? "Versión no disponible" : info.versionName;
        } catch (PackageManager.NameNotFoundException | RuntimeException error) {
            return "No detectado";
        }
    }

    public static boolean launch(Context context) {
        try {
            Intent launchIntent = context.getPackageManager()
                .getLaunchIntentForPackage(PACKAGE_NAME);
            if (launchIntent == null) return false;
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(launchIntent);
            return true;
        } catch (ActivityNotFoundException | RuntimeException error) {
            return false;
        }
    }

    public static boolean isSupportedResource(Context context, Uri uri) {
        if (uri == null) return false;

        String name = null;
        Cursor cursor = null;
        try {
            cursor = context.getContentResolver().query(
                uri, new String[]{OpenableColumns.DISPLAY_NAME},
                null, null, null
            );
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) name = cursor.getString(index);
            }
        } catch (RuntimeException ignored) {
            // Fall back to the URI path below.
        } finally {
            if (cursor != null) cursor.close();
        }

        if (name == null) name = uri.getLastPathSegment();
        if (name == null) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".mcpack")
            || lower.endsWith(".mcaddon")
            || lower.endsWith(".mcworld");
    }

    public static boolean openResourceInMinecraft(Activity activity, Uri uri) {
        if (!isInstalled(activity) || uri == null) return false;

        String mime = activity.getContentResolver().getType(uri);
        if (mime == null || mime.trim().isEmpty()) {
            mime = "application/octet-stream";
        }

        String[] mimeTypes = new String[]{mime, "application/octet-stream", "*/*"};
        for (String type : mimeTypes) {
            try {
                Intent view = new Intent(Intent.ACTION_VIEW);
                view.setDataAndType(uri, type);
                view.setPackage(PACKAGE_NAME);
                view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                activity.startActivity(view);
                return true;
            } catch (ActivityNotFoundException | RuntimeException ignored) {
                // Try the next compatible content type.
            }
        }

        try {
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType(mime);
            share.putExtra(Intent.EXTRA_STREAM, uri);
            share.setPackage(PACKAGE_NAME);
            share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.startActivity(share);
            return true;
        } catch (ActivityNotFoundException | RuntimeException ignored) {
            return false;
        }
    }
}
