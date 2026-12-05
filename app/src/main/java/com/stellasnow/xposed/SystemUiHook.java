package com.stellasnow.xposed;

import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.WindowManager;
import android.widget.FrameLayout;

import com.stellasnow.config.ConfigClient;
import com.stellasnow.config.ConfigStore;
import com.stellasnow.config.SnowConfig;
import com.stellasnow.render.BitmapLoader;
import com.stellasnow.render.SnowView;
import com.stellasnow.util.Logx;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam;

/**
 * MIUI 14 SystemUI integration.
 *
 * Primary channel: inject a SnowView into the MIUI notification panel root.
 * Fallback channel (manual): add a system overlay window from the SystemUI
 * process. The fallback can cover lock-screen camera previews, so it is not
 * selected automatically.
 */
public final class SystemUiHook {

    private static final String TAG = "stella_snow_lock_view";
    private static final String PANEL_CLASS =
            "com.android.systemui.statusbar.phone.MiuiNotificationPanelViewController";

    private SystemUiHook() {
    }

    public static void install(LoadPackageParam lpparam) {
        try {
            Class<?> appClass = XposedHelpers.findClassIfExists(
                    "com.android.systemui.SystemUIApplication", lpparam.classLoader);
            if (appClass == null) {
                Logx.e("SystemUIApplication not found", null);
                return;
            }
            XposedHelpers.findAndHookMethod(appClass, "onCreate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Context context = (Context) param.thisObject;
                        new Controller(context, lpparam.classLoader).start();
                    } catch (Throwable t) {
                        XposedBridge.log(t);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
    }

    private static final class Controller {
        private final Context context;
        private final ClassLoader classLoader;
        private final Handler main = new Handler(Looper.getMainLooper());
        private final PowerManager power;
        private final KeyguardManager keyguard;
        private final WindowManager windowManager;

        private SnowConfig config;
        private List<Bitmap> bitmaps;
        private boolean ready;
        private boolean panic;
        private int loadGeneration;

        private final List<ViewGroup> pendingRoots = new ArrayList<ViewGroup>();
        private final List<SnowView> views = new ArrayList<SnowView>();
        private ViewGroup lastRoot;
        private boolean primaryAttached;

        private SnowView overlayView;
        private boolean overlayAdded;
        private boolean overlayTried;
        private boolean removingViews;

        private Object panelController;
        private Method onShadeMethod;

        private ContentObserver observer;
        private BroadcastReceiver screenReceiver;
        private boolean polling;

        Controller(Context context, ClassLoader classLoader) {
            this.context = context;
            this.classLoader = classLoader;
            this.power = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            this.keyguard = (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
            this.windowManager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        }

        void start() {
            main.post(new Runnable() {
                @Override
                public void run() {
                    try {
                        if (ConfigStore.isPanic()) {
                            panic = true;
                            return;
                        }
                        installHooks();
                        startPolling();
                        registerScreenReceiver();
                        observer = ConfigClient.watch(context, new Runnable() {
                            @Override
                            public void run() {
                                loadConfig();
                            }
                        });
                        loadConfig();
                    } catch (Throwable t) {
                        XposedBridge.log(t);
                    }
                }
            });
        }

        private void installHooks() {
            Class<?> panelClass = XposedHelpers.findClassIfExists(PANEL_CLASS, classLoader);
            if (panelClass != null) {
                try {
                    XposedBridge.hookAllConstructors(panelClass, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            final Object panel = param.thisObject;
                            main.post(new Runnable() {
                                @Override
                                public void run() {
                                    attachPanelWithRetry(panel, 0);
                                }
                            });
                        }
                    });
                    Logx.i("MIUI panel hook installed");
                } catch (Throwable t) {
                    Logx.w("hook MIUI panel failed", t);
                }
            } else {
                Logx.w("MIUI panel class not found", null);
            }

            String[] shadeClasses = new String[]{
                    "com.android.systemui.statusbar.phone.NotificationShadeWindowView",
                    "com.android.systemui.shade.NotificationShadeWindowView",
                    "com.android.systemui.statusbar.phone.MiuiNotificationShadeWindowView"
            };
            for (String name : shadeClasses) {
                Class<?> shadeClass = XposedHelpers.findClassIfExists(name, classLoader);
                if (shadeClass == null) continue;
                try {
                    XposedHelpers.findAndHookMethod(shadeClass, "onFinishInflate",
                            new XC_MethodHook() {
                                @Override
                                protected void afterHookedMethod(MethodHookParam param) {
                                    final ViewGroup root = param.thisObject instanceof ViewGroup
                                            ? (ViewGroup) param.thisObject : null;
                                    if (root == null) return;
                                    main.post(new Runnable() {
                                        @Override
                                        public void run() {
                                            attachRoot(root, "shade:" + name);
                                        }
                                    });
                                }
                            });
                    Logx.i("shade hook installed: " + name);
                } catch (Throwable t) {
                    Logx.w("hook shade failed: " + name, t);
                }
            }
        }

        private void attachPanelWithRetry(final Object panel, final int attempt) {
            if (panic) return;
            try {
                ViewGroup root = findPanelRoot(panel);
                if (root != null) {
                    lastRoot = root;
                    if (panelController == null) {
                        panelController = panel;
                        onShadeMethod = findShadeMethod(panel.getClass());
                    }
                    attachRoot(root, "panel");
                    return;
                }
            } catch (Throwable t) {
                Logx.w("attachPanel failed", t);
            }
            if (attempt < 20) {
                main.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        attachPanelWithRetry(panel, attempt + 1);
                    }
                }, 100);
            } else {
                Logx.w("MIUI panel root not found", null);
            }
        }

        private ViewGroup findPanelRoot(Object panel) {
            String[] fields = new String[]{"mView", "mNotificationPanelView", "mPanelView", "mPanel"};
            for (String field : fields) {
                try {
                    Object value = XposedHelpers.getObjectField(panel, field);
                    ViewGroup group = asGroup(value);
                    if (group != null) {
                        Logx.i("panel root via field " + field);
                        return group;
                    }
                } catch (Throwable ignored) {
                }
            }
            String[] methods = new String[]{"getView", "getPanelView", "getNotificationPanelView"};
            for (String method : methods) {
                try {
                    Object value = XposedHelpers.callMethod(panel, method);
                    ViewGroup group = asGroup(value);
                    if (group != null) {
                        Logx.i("panel root via method " + method);
                        return group;
                    }
                } catch (Throwable ignored) {
                }
            }
            return null;
        }

        private ViewGroup asGroup(Object value) {
            if (value instanceof ViewGroup) {
                return (ViewGroup) value;
            }
            if (value instanceof View) {
                ViewParent parent = ((View) value).getParent();
                if (parent instanceof ViewGroup) {
                    return (ViewGroup) parent;
                }
            }
            return null;
        }

        private void attachRoot(ViewGroup root, String source) {
            try {
            if (root == null || panic) return;
            if (config == null || !config.enabled || !config.lockEnabled) return;
            if ("overlay".equals(config.injectionMode)) return;
            if (primaryAttached) return;
            if (root.getWindowToken() == null) {
                addPendingRoot(root);
                return;
            }
            if (root.findViewWithTag(TAG) != null) {
                primaryAttached = true;
                return;
            }
            if (bitmaps == null) {
                addPendingRoot(root);
                return;
            }
            SnowView view = new SnowView(context);
            view.setTag(TAG);
            view.setBitmaps(bitmaps);
            bitmaps = null;
            view.setConfig(config);
            view.setTestMode(config.testMode);
            root.addView(view, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            views.add(view);
            primaryAttached = true;
            lastRoot = root;
            view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(View v) {
                }

                @Override
                public void onViewDetachedFromWindow(View v) {
                    SnowView detached = (SnowView) v;
                    views.remove(detached);
                    if (views.isEmpty()) {
                        primaryAttached = false;
                        if (!removingViews && config != null && config.enabled
                                && !panic && !"overlay".equals(config.injectionMode)) {
                            loadConfig();
                        }
                    }
                    detached.release();
                }
            });
            Logx.i("lock view attached: " + source);
            updateVisibility();
            } catch (Throwable t) {
                Logx.w("attachRoot failed", t);
            }
        }

        private void addPendingRoot(ViewGroup root) {
            for (int i = 0; i < pendingRoots.size(); i++) {
                if (pendingRoots.get(i) == root) return;
            }
            pendingRoots.add(root);
        }

        private void loadConfig() {
            if (panic) return;
            final int generation = ++loadGeneration;
            new Thread(new Runnable() {
                @Override
                public void run() {
                    final SnowConfig loaded = ConfigClient.read(context);
                    List<Bitmap> loadedBitmaps = null;
                    if (loaded.enabled && loaded.lockEnabled) {
                        loadedBitmaps = ConfigClient.loadBitmaps(context, loaded);
                    }
                    final List<Bitmap> bitmapsFinal = loadedBitmaps;
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            applyConfig(generation, loaded, bitmapsFinal);
                        }
                    });
                }
            }, "StellaSnow-lock-load").start();
        }

        private void applyConfig(int generation, SnowConfig loaded, List<Bitmap> loadedBitmaps) {
            try {
            if (generation != loadGeneration) {
                BitmapLoader.safeRecycle(loadedBitmaps);
                return;
            }
            if (panic) {
                BitmapLoader.safeRecycle(loadedBitmaps);
                return;
            }
            ready = true;
            config = loaded;
            bitmaps = loadedBitmaps;
            overlayTried = false;

            if (!loaded.enabled || !loaded.lockEnabled) {
                removeAllViews();
                removeOverlay();
                pendingRoots.clear();
                if (bitmaps != null) {
                    BitmapLoader.safeRecycle(bitmaps);
                    bitmaps = null;
                }
                return;
            }

            if ("overlay".equals(loaded.injectionMode)) {
                removeAllViews();
                if (overlayAdded) {
                    updateOverlay();
                } else {
                    addOverlay();
                }
                updateVisibility();
                return;
            }

            removeOverlay();
            if (views.isEmpty() && bitmaps == null) {
                // The overlay owned the previous bitmap set; reload for the view channel.
                loadConfig();
                return;
            }
            if (views.isEmpty()) {
                List<ViewGroup> roots = new ArrayList<ViewGroup>(pendingRoots);
                pendingRoots.clear();
                for (int i = 0; i < roots.size(); i++) {
                    ViewGroup root = roots.get(i);
                    attachRoot(root, "pending");
                    if (primaryAttached) break;
                }
                if (!primaryAttached && lastRoot != null) {
                    attachRoot(lastRoot, "stored");
                }
            }
            for (int i = 0; i < views.size(); i++) {
                SnowView view = views.get(i);
                if (bitmaps != null) {
                    view.setBitmaps(bitmaps);
                    bitmaps = null;
                }
                view.setConfig(loaded);
                view.setTestMode(loaded.testMode);
            }
            updateVisibility();
            } catch (Throwable t) {
                Logx.w("applyConfig failed", t);
            }
        }

        private void addOverlay() {
            if (overlayAdded || overlayView != null || config == null || panic) return;
            if (windowManager == null || bitmaps == null) return;
            try {
                SnowView view = new SnowView(context);
                view.setTag(TAG);
                view.setBitmaps(bitmaps);
                bitmaps = null;
                view.setConfig(config);
                view.setTestMode(config.testMode);

                WindowManager.LayoutParams params = buildOverlayParams(
                        WindowManager.LayoutParams.TYPE_SYSTEM_ERROR);
                try {
                    windowManager.addView(view, params);
                    overlayAdded = true;
                    overlayView = view;
                    view.setVisibility(View.GONE);
                    Logx.i("overlay added: TYPE_SYSTEM_ERROR");
                } catch (Throwable first) {
                    Logx.w("TYPE_SYSTEM_ERROR overlay failed", first);
                    try {
                        params = buildOverlayParams(
                                WindowManager.LayoutParams.TYPE_KEYGUARD_DIALOG);
                        windowManager.addView(view, params);
                        overlayAdded = true;
                        overlayView = view;
                        view.setVisibility(View.GONE);
                        Logx.i("overlay added: TYPE_KEYGUARD_DIALOG");
                    } catch (Throwable second) {
                        Logx.w("TYPE_KEYGUARD_DIALOG overlay failed", second);
                        view.release();
                    }
                }
                updateOverlayVisibility();
            } catch (Throwable t) {
                Logx.w("addOverlay failed", t);
            }
        }

        private WindowManager.LayoutParams buildOverlayParams(int type) {
            WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    type,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                    PixelFormat.TRANSLUCENT);
            params.gravity = Gravity.TOP | Gravity.START;
            params.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            params.setTitle("StellaSnow");
            return params;
        }

        private void updateOverlay() {
            if (!overlayAdded || overlayView == null || config == null) return;
            if (bitmaps != null) {
                overlayView.setBitmaps(bitmaps);
                bitmaps = null;
            }
            overlayView.setConfig(config);
            overlayView.setTestMode(config.testMode);
            updateOverlayVisibility();
        }

        private void removeOverlay() {
            if (overlayView != null) {
                try {
                    if (windowManager != null) {
                        windowManager.removeView(overlayView);
                    }
                } catch (Throwable ignored) {
                }
                overlayView.release();
                overlayView = null;
            }
            overlayAdded = false;
        }

        private void removeAllViews() {
            removingViews = true;
            try {
                for (int i = views.size() - 1; i >= 0; i--) {
                    SnowView view = views.get(i);
                    ViewGroup parent = view.getParent() instanceof ViewGroup
                            ? (ViewGroup) view.getParent() : null;
                    if (parent != null) {
                        parent.removeView(view);
                    }
                    view.release();
                }
                views.clear();
                primaryAttached = false;
            } finally {
                removingViews = false;
            }
        }

        private void startPolling() {
            if (polling) return;
            polling = true;
            main.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        if (ConfigStore.isPanic()) {
                            panic = true;
                            removeAllViews();
                            removeOverlay();
                            if (bitmaps != null) {
                                BitmapLoader.safeRecycle(bitmaps);
                                bitmaps = null;
                            }
                            return;
                        }
                        updateVisibility();
                    } catch (Throwable t) {
                        Logx.w("poll failed", t);
                    }
                    long delay = (config != null && config.enabled && config.lockEnabled)
                            ? 500L : 5000L;
                    main.postDelayed(this, delay);
                }
            }, 500);
        }

        private void updateVisibility() {
            if (panic) return;
            if (config != null && config.enabled && config.lockEnabled
                    && !"overlay".equals(config.injectionMode)
                    && views.isEmpty() && lastRoot != null && bitmaps != null) {
                attachRoot(lastRoot, "poll");
            }
            boolean interactive = power != null && power.isInteractive();
            boolean onShade = isOnShade();
            for (int i = 0; i < views.size(); i++) {
                SnowView view = views.get(i);
                View parent = view.getParent() instanceof View ? (View) view.getParent() : null;
                boolean parentShown = parent != null && parent.isShown();
                boolean visible = interactive && parentShown && !onShade;
                view.setVisibility(visible ? View.VISIBLE : View.GONE);
                if (visible) {
                    view.start();
                } else {
                    view.stop();
                }
            }
            updateOverlayVisibility();
        }

        private void updateOverlayVisibility() {
            if (!overlayAdded || overlayView == null) return;
            boolean interactive = power != null && power.isInteractive();
            boolean locked = keyguard != null
                    && (keyguard.isKeyguardLocked() || keyguard.isDeviceLocked());
            boolean visible = interactive && locked;
            overlayView.setVisibility(visible ? View.VISIBLE : View.GONE);
            if (visible) {
                overlayView.start();
            } else {
                overlayView.stop();
            }
        }

        private boolean isOnShade() {
            if (onShadeMethod != null && panelController != null) {
                try {
                    Object result = onShadeMethod.invoke(panelController);
                    return result instanceof Boolean && (Boolean) result;
                } catch (Throwable ignored) {
                }
            }
            // The injected view is a child of the keyguard panel. If MIUI does not
            // expose a shade state method, the panel's own visibility is the best
            // signal, so do not hide based on KeyguardManager here.
            return false;
        }

        private Method findShadeMethod(Class<?> panelClass) {
            String[] names = new String[]{"isOnShade", "isPanelExpanded", "isFullyExpanded", "isExpanded"};
            Class<?> current = panelClass;
            while (current != null) {
                for (String name : names) {
                    try {
                        Method method = current.getDeclaredMethod(name);
                        method.setAccessible(true);
                        Logx.i("shade state method: " + name);
                        return method;
                    } catch (Throwable ignored) {
                    }
                }
                current = current.getSuperclass();
            }
            return null;
        }

        private void registerScreenReceiver() {
            try {
                IntentFilter filter = new IntentFilter();
                filter.addAction(Intent.ACTION_SCREEN_ON);
                filter.addAction(Intent.ACTION_SCREEN_OFF);
                filter.addAction(Intent.ACTION_USER_PRESENT);
                screenReceiver = new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context context, Intent intent) {
                        try {
                            updateVisibility();
                        } catch (Throwable t) {
                            Logx.w("screen receiver failed", t);
                        }
                    }
                };
                if (Build.VERSION.SDK_INT >= 33) {
                    context.registerReceiver(screenReceiver, filter, Context.RECEIVER_EXPORTED);
                } else {
                    context.registerReceiver(screenReceiver, filter);
                }
            } catch (Throwable t) {
                Logx.w("register screen receiver failed", t);
            }
        }
    }
}
