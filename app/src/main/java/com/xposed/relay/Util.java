package com.xposed.relay;

import android.app.Application;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Binder;
import android.util.Log;

final class Util {

    static final String TAG = "VecRelay";

    private static PackageManager sPm;
    private static ContentResolver sCr;

    private Util() {
    }

    private static Application app() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object app = at.getMethod("currentApplication").invoke(null);
            if (app instanceof Application) {
                return (Application) app;
            }
        } catch (Throwable t) {
            Log.w(TAG, "拿不到 Application: " + t);
        }
        return null;
    }

    static ContentResolver cr() {
        if (sCr != null) {
            return sCr;
        }
        Application a = app();
        if (a != null) {
            sCr = a.getContentResolver();
        }
        return sCr;
    }

    private static PackageManager pm() {
        if (sPm != null) {
            return sPm;
        }
        Application a = app();
        if (a != null) {
            sPm = a.getPackageManager();
        }
        return sPm;
    }

    static String targetOf(Intent intent) {
        if (intent == null) {
            return null;
        }
        if (intent.getComponent() != null) {
            return intent.getComponent().getPackageName();
        }
        return intent.getPackage();
    }

    /** system_server 内部调用要清掉调用方身份，否则会被包可见性过滤 */
    static void enable(String pkg) {
        long token = Binder.clearCallingIdentity();
        try {
            PackageManager pm = pm();
            if (pm != null) {
                pm.setApplicationEnabledSetting(pkg,
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                        PackageManager.DONT_KILL_APP);
            }
        } catch (Throwable t) {
            Log.w(TAG, "解冻 " + pkg + " 失败: " + t);
        } finally {
            Binder.restoreCallingIdentity(token);
        }
    }
}
