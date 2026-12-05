package com.stellasnow.config;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.FileNotFoundException;
import java.util.List;

/**
 * Read-only provider used by SystemUI and the launcher to read config and
 * images. It is exported but contains no sensitive data.
 */
public class ConfigProvider extends ContentProvider {

    public static final String MIME_JSON = "application/json";
    public static final String MIME_IMAGE = "image/png";

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        if (uri == null || !"config".equals(uri.getLastPathSegment())) {
            return null;
        }
        SnowConfig config = ConfigStore.load(getContext());
        MatrixCursor cursor = new MatrixCursor(
                new String[]{ConfigContract.COLUMN_JSON, ConfigContract.COLUMN_VERSION}, 1);
        cursor.addRow(new Object[]{config.toJson(), config.version});
        return cursor;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (uri == null) throw new FileNotFoundException("uri is null");
        List<String> segments = uri.getPathSegments();
        if (segments.size() != 2 || !"image".equals(segments.get(0))) {
            throw new FileNotFoundException("bad uri: " + uri);
        }
        String name = segments.get(1);
        try {
            return ConfigStore.openImage(getContext(), name);
        } catch (Throwable t) {
            throw new FileNotFoundException("image not found: " + name);
        }
    }

    @Override
    public String getType(Uri uri) {
        if (uri == null) return null;
        List<String> segments = uri.getPathSegments();
        if (segments.size() == 2 && "image".equals(segments.get(0))) {
            return MIME_IMAGE;
        }
        if (segments.size() == 1 && "config".equals(segments.get(0))) {
            return MIME_JSON;
        }
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("read-only provider");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("read-only provider");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("read-only provider");
    }
}
