package com.xposed.relay;

import android.content.ContentResolver;
import android.content.Intent;
import android.os.Binder;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XSharedPreferences;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 启动组内任一应用时，把同组其他应用解冻。
 * 在 ActivityStarter.execute() 的 before 阶段同步执行，解冻完成后原启动流程继续。
 *
 * 配置只在本次开机第一次启动应用时读一次文件，之后全部走内存。
 * 改完组必须重启系统（或软重启框架）才会重新加载。
 */
final class RelayHook {

    private static final String STARTER = "com.android.server.wm.ActivityStarter";
    private static final long BEAT_GAP = 60_000L;

    private static boolean sDone;
    private static long sBeatAt;
    private static List<List<String>> sGroups = new ArrayList<>();

    private RelayHook() {
    }

    static void install(ClassLoader cl) {
        try {
            Class<?> cls = XposedHelpers.findClass(STARTER, cl);
            XposedBridge.hookAllMethods(cls, "execute", new Callback());
        } catch (Throwable t) {
            Log.w(Util.TAG, "hook 失败: " + t);
        }
    }

    /** 整个进程只读一次文件，成功失败都不再重试 */
    private static void loadOnce() {
        if (sDone) {
            return;
        }
        sDone = true;
        try {
            File file = new XSharedPreferences(RelayEntry.MODULE_PKG, Config.PREFS).getFile();
            if (file == null) {
                return;
            }
            String raw = Config.readRaw(file);
            if (raw == null) {
                return;
            }
            sGroups = Config.parse(raw);
        } catch (Throwable t) {
            Log.w(Util.TAG, "读配置失败: " + t);
        }
    }

    private static void beat() {
        try {
            long now = SystemClock.uptimeMillis();
            if (sBeatAt != 0 && now - sBeatAt <= BEAT_GAP) {
                return;
            }
            ContentResolver cr = Util.cr();
            if (cr == null) {
                return;
            }
            sBeatAt = now;
            // 启动可能是 shell 发起的，不清身份会被 SettingsProvider 拒掉
            long token = Binder.clearCallingIdentity();
            try {
                Settings.System.putLong(cr, Config.BEAT, System.currentTimeMillis());
            } finally {
                Binder.restoreCallingIdentity(token);
            }
        } catch (Throwable ignored) {
        }
    }

    private static final class Callback extends XC_MethodHook {
        @Override
        protected void beforeHookedMethod(MethodHookParam param) {
            try {
                Object request = XposedHelpers.getObjectField(param.thisObject, "mRequest");
                Intent intent = (Intent) XposedHelpers.getObjectField(request, "intent");
                String target = Util.targetOf(intent);
                if (target == null) {
                    return;
                }

                loadOnce();
                beat();

                for (List<String> g : sGroups) {
                    if (!g.contains(target)) {
                        continue;
                    }
                    for (String p : g) {
                        if (!p.equals(target)) {
                            Util.enable(p);
                        }
                    }
                    return;
                }
            } catch (Throwable ignored) {
            }
        }
    }
}
