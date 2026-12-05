package com.stellasnow.xposed;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam;

import com.stellasnow.config.ConfigStore;

public class XposedInit implements IXposedHookLoadPackage {

    @Override
    public void handleLoadPackage(LoadPackageParam lpparam) throws Throwable {
        try {
            if (lpparam == null || lpparam.packageName == null) return;
            if (ConfigStore.isPanic()) {
                XposedBridge.log("StellaSnow: panic file found, module skipped");
                return;
            }
            if ("com.android.systemui".equals(lpparam.packageName)) {
                SystemUiHook.install(lpparam);
            } else if ("com.miui.home".equals(lpparam.packageName)) {
                HomeHook.install(lpparam);
            }
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
    }
}
