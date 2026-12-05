package com.stellasnow.render;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.net.Uri;

import com.stellasnow.config.ConfigContract;
import com.stellasnow.config.SnowConfig;
import com.stellasnow.util.Logx;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Decodes custom images (or draws the built-in snowflake) at a bounded size.
 */
public final class BitmapLoader {

    private static final int MAX_EDGE = 512;
    private static final int BUILTIN_SIZE = 160;

    private BitmapLoader() {
    }

    public static List<Bitmap> load(Context context, SnowConfig config) {
        List<Bitmap> result = new ArrayList<Bitmap>();
        if (config == null || context == null) {
            return result;
        }
        if (!config.testMode) {
            for (String name : config.images) {
                Bitmap bitmap = decode(context, name);
                if (bitmap != null) {
                    result.add(bitmap);
                }
            }
        }
        if (result.isEmpty()) {
            result.add(createSnowflake(BUILTIN_SIZE, config.color()));
        }
        return result;
    }

    private static Bitmap decode(Context context, String name) {
        Uri uri = ConfigContract.imageUri(name);
        InputStream in = null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            in = context.getContentResolver().openInputStream(uri);
            if (in == null) return null;
            BitmapFactory.decodeStream(in, null, bounds);
            closeQuietly(in);
            in = null;
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            int sample = 1;
            while (bounds.outWidth / sample > MAX_EDGE
                    || bounds.outHeight / sample > MAX_EDGE) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            in = context.getContentResolver().openInputStream(uri);
            if (in == null) return null;
            return BitmapFactory.decodeStream(in, null, opts);
        } catch (Throwable t) {
            Logx.w("decode custom image failed: " + name, t);
            return null;
        } finally {
            closeQuietly(in);
        }
    }

    public static Bitmap createSnowflake(int size, int color) {
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(color == 0 ? Color.WHITE : color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(size * 0.052f);
        paint.setStrokeCap(Paint.Cap.ROUND);

        float cx = size / 2f;
        float cy = size / 2f;
        float r = size * 0.40f;
        for (int i = 0; i < 6; i++) {
            double angle = Math.toRadians(i * 60d);
            float ex = cx + (float) Math.cos(angle) * r;
            float ey = cy + (float) Math.sin(angle) * r;
            canvas.drawLine(cx, cy, ex, ey, paint);
            for (float f : new float[]{0.56f, 0.76f}) {
                float bx = cx + (float) Math.cos(angle) * r * f;
                float by = cy + (float) Math.sin(angle) * r * f;
                float branch = r * 0.22f;
                for (int sign : new int[]{-1, 1}) {
                    double ba = angle + sign * Math.toRadians(38d);
                    canvas.drawLine(bx, by,
                            bx + (float) Math.cos(ba) * branch,
                            by + (float) Math.sin(ba) * branch,
                            paint);
                }
            }
        }
        return bitmap;
    }

    public static void safeRecycle(List<Bitmap> bitmaps) {
        if (bitmaps == null) return;
        for (Bitmap b : bitmaps) {
            if (b != null && !b.isRecycled()) {
                b.recycle();
            }
        }
        bitmaps.clear();
    }

    private static void closeQuietly(java.io.Closeable c) {
        if (c != null) {
            try {
                c.close();
            } catch (Throwable ignored) {
            }
        }
    }
}
