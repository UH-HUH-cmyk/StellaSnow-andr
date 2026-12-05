package com.stellasnow.config;

import android.content.Context;
import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import com.stellasnow.render.BitmapLoader;
import com.stellasnow.util.Logx;

import java.util.List;
import android.graphics.Bitmap;

/**
 * Read access for hooked processes. Falls back to a disabled config, so a
 * missing module UI or provider can never turn the effect on by accident.
 */
public final class ConfigClient {

    private ConfigClient() {
    }

    public static SnowConfig read(Context context) {
        if (context == null) return new SnowConfig();
        Cursor cursor = null;
        try {
            cursor = context.getContentResolver().query(
                    ConfigContract.CONFIG_URI, null, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(ConfigContract.COLUMN_JSON);
                if (index >= 0) {
                    String json = cursor.getString(index);
                    return SnowConfig.fromJson(json);
                }
            }
        } catch (Throwable t) {
            Logx.w("read config via provider failed", t);
        } finally {
            if (cursor != null) {
                try {
                    cursor.close();
                } catch (Throwable ignored) {
                }
            }
        }
        return new SnowConfig();
    }

    public static List<Bitmap> loadBitmaps(Context context, SnowConfig config) {
        return BitmapLoader.load(context, config);
    }

    public static ContentObserver watch(Context context, final Runnable onChange) {
        if (context == null || onChange == null) return null;
        try {
            ContentObserver observer = new ContentObserver(new Handler(Looper.getMainLooper())) {
                @Override
                public void onChange(boolean selfChange) {
                    onChange.run();
                }

                @Override
                public void onChange(boolean selfChange, Uri uri) {
                    onChange.run();
                }
            };
            context.getContentResolver().registerContentObserver(
                    ConfigContract.CONFIG_URI, false, observer);
            return observer;
        } catch (Throwable t) {
            Logx.w("register config observer failed", t);
            return null;
        }
    }

    public static void unwatch(Context context, ContentObserver observer) {
        if (context == null || observer == null) return;
        try {
            context.getContentResolver().unregisterContentObserver(observer);
        } catch (Throwable ignored) {
        }
    }
}
