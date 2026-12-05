package com.stellasnow.xposed;

import android.app.Activity;
import android.content.Intent;
import android.database.ContentObserver;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import com.stellasnow.config.ConfigClient;
import com.stellasnow.config.ConfigStore;
import com.stellasnow.config.SnowConfig;
import com.stellasnow.render.BitmapLoader;
import com.stellasnow.render.SnowView;
import com.stellasnow.util.Logx;

import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam;

/**
 * Adds the SnowView to the MIUI launcher's home activity, above its icons.
 */
public final class HomeHook {

    private static final String VIEW_TAG = "stella_snow_home_view";
    private static final String PACKAGE = "com.miui.home";
    private static final Map<Activity, HomeSession> SESSIONS =
            Collections.synchronizedMap(new WeakHashMap<Activity, HomeSession>());

    private HomeHook() {
    }

    public static void install(LoadPackageParam lpparam) {
        try {
            XposedHelpers.findAndHookMethod(Activity.class, "onCreate", Bundle.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                Activity activity = (Activity) param.thisObject;
                                if (!isHome(activity)) return;
                                if (SESSIONS.containsKey(activity)) return;
                                HomeSession session = new HomeSession(activity);
                                SESSIONS.put(activity, session);
                                session.start();
                            } catch (Throwable t) {
                                Logx.w("home onCreate hook", t);
                            }
                        }
                    });

            XposedHelpers.findAndHookMethod(Activity.class, "onResume",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                Activity activity = (Activity) param.thisObject;
                                if (!isHome(activity)) return;
                                HomeSession session = SESSIONS.get(activity);
                                if (session != null) session.onResume();
                            } catch (Throwable t) {
                                Logx.w("home onResume hook", t);
                            }
                        }
                    });

            XposedHelpers.findAndHookMethod(Activity.class, "onPause",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                Activity activity = (Activity) param.thisObject;
                                if (!isHome(activity)) return;
                                HomeSession session = SESSIONS.get(activity);
                                if (session != null) session.onPause();
                            } catch (Throwable t) {
                                Logx.w("home onPause hook", t);
                            }
                        }
                    });

            XposedHelpers.findAndHookMethod(Activity.class, "onDestroy",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                Activity activity = (Activity) param.thisObject;
                                if (!isHome(activity)) return;
                                HomeSession session = SESSIONS.remove(activity);
                                if (session != null) session.onDestroy();
                            } catch (Throwable t) {
                                Logx.w("home onDestroy hook", t);
                            }
                        }
                    });
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
    }

    private static boolean isHome(Activity activity) {
        if (activity == null) return false;
        if (!PACKAGE.equals(activity.getPackageName())) return false;
        String name = activity.getClass().getName();
        if (name.contains("Recents") || name.contains("Settings")) return false;
        Intent intent = activity.getIntent();
        if (intent != null && intent.hasCategory(Intent.CATEGORY_HOME)) return true;
        return name.contains("Launcher");
    }

    private static final class HomeSession {
        private final WeakReference<Activity> activityRef;
        private ContentObserver observer;
        private SnowView view;
        private int generation;
        private boolean destroyed;
        private boolean resumed;

        HomeSession(Activity activity) {
            this.activityRef = new WeakReference<Activity>(activity);
        }

        private Activity activity() {
            return activityRef.get();
        }

        void start() {
            Activity activity = activity();
            if (activity == null) return;
            observer = ConfigClient.watch(activity, new Runnable() {
                @Override
                public void run() {
                    load();
                }
            });
            load();
        }

        void onResume() {
            resumed = true;
            if (view != null) {
                view.setVisibility(View.VISIBLE);
                view.start();
            } else {
                load();
            }
        }

        void onPause() {
            resumed = false;
            if (view != null) {
                view.stop();
                view.setVisibility(View.GONE);
            }
        }

        void load() {
            final Activity activity = activity();
            if (activity == null || destroyed) return;
            if (ConfigStore.isPanic()) {
                detach();
                return;
            }
            final int gen = ++generation;
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        final SnowConfig config = ConfigClient.read(activity);
                        List<Bitmap> bitmaps = null;
                        if (config.enabled && config.homeEnabled) {
                            bitmaps = ConfigClient.loadBitmaps(activity, config);
                        }
                        final List<Bitmap> loaded = bitmaps;
                        activity.runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                apply(gen, config, loaded);
                            }
                        });
                    } catch (Throwable t) {
                        Logx.w("home load failed", t);
                    }
                }
            }, "StellaSnow-home-load").start();
        }

        private void apply(int gen, SnowConfig config, List<Bitmap> bitmaps) {
            try {
            if (gen != generation || destroyed) {
                BitmapLoader.safeRecycle(bitmaps);
                return;
            }
            Activity activity = activity();
            if (activity == null || activity.isFinishing()) {
                BitmapLoader.safeRecycle(bitmaps);
                return;
            }
            if (config == null || !config.enabled || !config.homeEnabled) {
                detach();
                BitmapLoader.safeRecycle(bitmaps);
                return;
            }
            View decor = activity.getWindow().getDecorView();
            if (!(decor instanceof ViewGroup)) {
                BitmapLoader.safeRecycle(bitmaps);
                return;
            }
            View content = activity.findViewById(android.R.id.content);
            if (!(content instanceof ViewGroup)) {
                // The launcher has not called setContentView yet; onResume will retry.
                BitmapLoader.safeRecycle(bitmaps);
                return;
            }
            ViewGroup parent = (ViewGroup) content;
            if (view == null) {
                SnowView created = new SnowView(activity);
                created.setTag(VIEW_TAG);
                created.setBitmaps(bitmaps);
                created.setConfig(config);
                created.setTestMode(false);
                parent.addView(created, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));
                view = created;
                Logx.i("home view attached");
            } else {
                view.setBitmaps(bitmaps);
                view.setConfig(config);
            }
            view.setVisibility(resumed ? View.VISIBLE : View.GONE);
            if (resumed) {
                view.start();
            } else {
                view.stop();
            }
            } catch (Throwable t) {
                Logx.w("home apply failed", t);
            }
        }

        void onDestroy() {
            destroyed = true;
            generation++;
            Activity activity = activity();
            if (activity != null) {
                ConfigClient.unwatch(activity, observer);
            }
            observer = null;
            detach();
        }

        private void detach() {
            if (view != null) {
                ViewGroup parent = view.getParent() instanceof ViewGroup
                        ? (ViewGroup) view.getParent() : null;
                if (parent != null) {
                    parent.removeView(view);
                }
                view.release();
                view = null;
            }
        }
    }
}
