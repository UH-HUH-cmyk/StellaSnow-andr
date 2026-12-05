package com.stellasnow.config;

import android.graphics.Color;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

/**
 * All user-facing settings. The default is intentionally disabled so that simply
 * installing the module cannot change the system UI.
 */
public final class SnowConfig {

    public boolean enabled = false;
    public boolean lockEnabled = true;
    public boolean homeEnabled = true;
    public boolean testMode = false;

    /** auto, view, overlay */
    public String injectionMode = "auto";

    public String tint = "#FFFFFF";
    public float sizeDp = 24f;
    public float speedDp = 80f;
    public int count = 60;
    public float windDp = 0f;
    public float opacity = 0.9f;
    public boolean rotate = true;
    public boolean sway = true;
    public int fps = 60;

    public final ArrayList<String> images = new ArrayList<String>();
    public int version = 1;

    public static SnowConfig defaults() {
        return new SnowConfig();
    }

    public SnowConfig copy() {
        SnowConfig c = new SnowConfig();
        c.enabled = enabled;
        c.lockEnabled = lockEnabled;
        c.homeEnabled = homeEnabled;
        c.testMode = testMode;
        c.injectionMode = injectionMode;
        c.tint = tint;
        c.sizeDp = sizeDp;
        c.speedDp = speedDp;
        c.count = count;
        c.windDp = windDp;
        c.opacity = opacity;
        c.rotate = rotate;
        c.sway = sway;
        c.fps = fps;
        c.images.addAll(images);
        c.version = version;
        return c;
    }

    public int color() {
        try {
            return Color.parseColor(tint);
        } catch (Throwable ignored) {
            return Color.WHITE;
        }
    }

    public void clamp() {
        if (sizeDp < 4f) sizeDp = 4f;
        if (sizeDp > 80f) sizeDp = 80f;
        if (speedDp < 10f) speedDp = 10f;
        if (speedDp > 300f) speedDp = 300f;
        if (count < 5) count = 5;
        if (count > 200) count = 200;
        if (windDp < -100f) windDp = -100f;
        if (windDp > 100f) windDp = 100f;
        if (opacity < 0.1f) opacity = 0.1f;
        if (opacity > 1f) opacity = 1f;
        if (fps != 30 && fps != 60) fps = 60;
        if (injectionMode == null) injectionMode = "auto";
        if (!"auto".equals(injectionMode) && !"view".equals(injectionMode)
                && !"overlay".equals(injectionMode)) {
            injectionMode = "auto";
        }
        if (tint == null || tint.length() == 0) {
            tint = "#FFFFFF";
        }
        // Drop unsafe or malformed image names.
        for (int i = images.size() - 1; i >= 0; i--) {
            if (!isSafeImageName(images.get(i))) {
                images.remove(i);
            }
        }
    }

    public void touch() {
        version++;
    }

    static boolean isSafeImageName(String name) {
        if (name == null) return false;
        int len = name.length();
        if (len < 1 || len > 96) return false;
        if (name.contains("/") || name.contains("\\") || name.contains("..")) return false;
        for (int i = 0; i < len; i++) {
            char ch = name.charAt(i);
            if (ch < 0x20 || ch == 0x7f) return false;
        }
        return true;
    }

    public String toJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("enabled", enabled);
            o.put("lockEnabled", lockEnabled);
            o.put("homeEnabled", homeEnabled);
            o.put("testMode", testMode);
            o.put("injectionMode", injectionMode);
            o.put("tint", tint);
            o.put("sizeDp", sizeDp);
            o.put("speedDp", speedDp);
            o.put("count", count);
            o.put("windDp", windDp);
            o.put("opacity", opacity);
            o.put("rotate", rotate);
            o.put("sway", sway);
            o.put("fps", fps);
            JSONArray arr = new JSONArray();
            for (String name : images) {
                if (isSafeImageName(name)) arr.put(name);
            }
            o.put("images", arr);
            o.put("version", version);
            return o.toString();
        } catch (Throwable t) {
            return "{}";
        }
    }

    public static SnowConfig fromJson(String json) {
        SnowConfig c = new SnowConfig();
        if (json == null || json.length() == 0) {
            return c;
        }
        try {
            JSONObject o = new JSONObject(json);
            c.enabled = o.optBoolean("enabled", false);
            c.lockEnabled = o.optBoolean("lockEnabled", true);
            c.homeEnabled = o.optBoolean("homeEnabled", true);
            c.testMode = o.optBoolean("testMode", false);
            c.injectionMode = o.optString("injectionMode", "auto");
            c.tint = o.optString("tint", "#FFFFFF");
            c.sizeDp = (float) o.optDouble("sizeDp", 24d);
            c.speedDp = (float) o.optDouble("speedDp", 80d);
            c.count = o.optInt("count", 60);
            c.windDp = (float) o.optDouble("windDp", 0d);
            c.opacity = (float) o.optDouble("opacity", 0.9d);
            c.rotate = o.optBoolean("rotate", true);
            c.sway = o.optBoolean("sway", true);
            c.fps = o.optInt("fps", 60);
            c.version = o.optInt("version", 1);
            JSONArray arr = o.optJSONArray("images");
            if (arr != null) {
                for (int i = 0; i < arr.length() && c.images.size() < 8; i++) {
                    String name = arr.optString(i, null);
                    if (isSafeImageName(name)) {
                        c.images.add(name);
                    }
                }
            }
            c.clamp();
        } catch (Throwable t) {
            return new SnowConfig();
        }
        return c;
    }
}
