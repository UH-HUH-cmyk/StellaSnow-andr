package com.stellasnow.config;

import android.net.Uri;

public final class ConfigContract {

    public static final String AUTHORITY = "com.stellasnow.config";

    public static final Uri CONFIG_URI =
            Uri.parse("content://" + AUTHORITY + "/config");

    public static final Uri IMAGE_BASE =
            Uri.parse("content://" + AUTHORITY + "/image");

    public static final String COLUMN_JSON = "json";
    public static final String COLUMN_VERSION = "version";

    private ConfigContract() {
    }

    public static Uri imageUri(String name) {
        return Uri.withAppendedPath(IMAGE_BASE, name);
    }
}
