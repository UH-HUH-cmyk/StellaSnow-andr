package com.stellasnow.config;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import com.stellasnow.util.Logx;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Random;

/**
 * Config and image storage. Everything lives in device-protected storage so the
 * lock screen can read it before the first unlock after a reboot.
 */
public final class ConfigStore {

    private static final String CONFIG_FILE = "config.json";
    private static final String IMAGES_DIR = "images";
    private static final String PANIC_FILE = "/data/local/tmp/stella.disable";
    private static final int MAX_IMAGE_EDGE = 512;

    private ConfigStore() {
    }

    public static Context protectedContext(Context context) {
        if (context == null) return null;
        try {
            Context de = context.createDeviceProtectedStorageContext();
            return de != null ? de : context;
        } catch (Throwable t) {
            return context;
        }
    }

    public static File filesDir(Context context) {
        Context c = protectedContext(context);
        File dir = c.getFilesDir();
        if (dir != null && !dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    public static File imagesDir(Context context) {
        File dir = new File(filesDir(context), IMAGES_DIR);
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    public static File configFile(Context context) {
        return new File(filesDir(context), CONFIG_FILE);
    }

    public static File imageFile(Context context, String name) {
        if (!SnowConfig.isSafeImageName(name)) return null;
        return new File(imagesDir(context), name);
    }

    public static synchronized SnowConfig load(Context context) {
        File file = configFile(context);
        if (file == null || !file.isFile()) {
            return new SnowConfig();
        }
        FileInputStream in = null;
        try {
            in = new FileInputStream(file);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return SnowConfig.fromJson(new String(out.toByteArray(), StandardCharsets.UTF_8));
        } catch (Throwable t) {
            Logx.w("load config failed", t);
            return new SnowConfig();
        } finally {
            closeQuietly(in);
        }
    }

    public static synchronized void save(Context context, SnowConfig config) {
        if (config == null) return;
        config.clamp();
        File dir = filesDir(context);
        if (dir == null) return;
        File tmp = new File(dir, CONFIG_FILE + ".tmp");
        File dst = new File(dir, CONFIG_FILE);
        FileOutputStream out = null;
        try {
            out = new FileOutputStream(tmp);
            out.write(config.toJson().getBytes(StandardCharsets.UTF_8));
            out.flush();
            out.getFD().sync();
        } catch (Throwable t) {
            Logx.w("write config failed", t);
            closeQuietly(out);
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            return;
        } finally {
            closeQuietly(out);
        }
        if (!tmp.renameTo(dst)) {
            copyFile(tmp, dst);
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
    }

    /**
     * Copies a picked image into private storage, downsampled to a sane size.
     * Returns the stored file name, or null.
     */
    public static String importImage(Context context, Uri uri) {
        if (uri == null) return null;
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        InputStream in = null;
        try {
            in = context.getContentResolver().openInputStream(uri);
            if (in == null) return null;
            BitmapFactory.decodeStream(in, null, bounds);
        } catch (Throwable t) {
            Logx.w("decode image bounds failed", t);
            return null;
        } finally {
            closeQuietly(in);
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null;
        }
        int sample = 1;
        while (bounds.outWidth / sample > MAX_IMAGE_EDGE
                || bounds.outHeight / sample > MAX_IMAGE_EDGE) {
            sample *= 2;
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap bitmap = null;
        try {
            in = context.getContentResolver().openInputStream(uri);
            if (in == null) return null;
            bitmap = BitmapFactory.decodeStream(in, null, opts);
        } catch (Throwable t) {
            Logx.w("decode image failed", t);
        } finally {
            closeQuietly(in);
        }
        if (bitmap == null) {
            return null;
        }
        String name = "img_" + System.currentTimeMillis() + "_"
                + Integer.toHexString(new Random().nextInt()) + ".png";
        File out = new File(imagesDir(context), name);
        FileOutputStream fos = null;
        boolean ok = false;
        try {
            fos = new FileOutputStream(out);
            ok = bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos);
            fos.flush();
        } catch (Throwable t) {
            Logx.w("save image failed", t);
        } finally {
            closeQuietly(fos);
            bitmap.recycle();
        }
        if (!ok) {
            //noinspection ResultOfMethodCallIgnored
            out.delete();
            return null;
        }
        return name;
    }

    public static void deleteImage(Context context, String name) {
        File file = imageFile(context, name);
        if (file != null && file.isFile()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    public static boolean isPanic() {
        try {
            if (new File(PANIC_FILE).exists()) return true;
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void copyFile(File src, File dst) {
        FileInputStream in = null;
        FileOutputStream out = null;
        try {
            in = new FileInputStream(src);
            out = new FileOutputStream(dst);
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            out.flush();
        } catch (Throwable t) {
            Logx.w("copy config failed", t);
        } finally {
            closeQuietly(in);
            closeQuietly(out);
        }
    }

    private static void closeQuietly(java.io.Closeable c) {
        if (c != null) {
            try {
                c.close();
            } catch (IOException ignored) {
            }
        }
    }

    /**
     * Opens an image for the renderer. Kept here so the provider and the
     * settings/preview screens use identical paths.
     */
    public static ParcelFileDescriptor openImage(Context context, String name)
            throws IOException {
        File file = imageFile(context, name);
        if (file == null || !file.isFile()) {
            throw new IOException("image not found");
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }
}
