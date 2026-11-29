package com.xposed.relay;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class RelayEntry implements IXposedHookLoadPackage {

    public static final String MODULE_PKG = "com.xposed.relay";

    private static final String SYSTEM = "android";

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!SYSTEM.equals(lpparam.packageName)) {
            return;
        }
        RelayHook.install(lpparam.classLoader);
    }
}
