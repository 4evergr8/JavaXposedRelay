package com.xposed.relay;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Xml;

import org.json.JSONArray;
import org.xmlpull.v1.XmlPullParser;

import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 只存包名，组名按顺序现算。
 * 存在 App 自己的 SharedPreferences 里，清除数据会一起删掉。
 */
public final class Config {

    public static final String PREFS = "relay";
    public static final String KEY = "groups";
    /** hook 端写的心跳，界面用来判断模块有没有真的跑起来 */
    public static final String BEAT = "relay_beat";

    private Config() {
    }

    public static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String name(int index) {
        return "启动组" + (index + 1);
    }

    public static List<List<String>> load(SharedPreferences sp) {
        try {
            return parse(sp.getString(KEY, null));
        } catch (Throwable t) {
            return new ArrayList<>();
        }
    }

    public static void save(Context ctx, List<List<String>> groups) {
        SharedPreferences sp = prefs(ctx);
        sp.edit().putString(KEY, build(groups)).commit();
        openToHook(sp);
    }

    /** 打开界面时也修一次权限，防止上次保存后没修到 */
    public static void openToHook(Context ctx) {
        openToHook(prefs(ctx));
    }

    /**
     * App 写 prefs 会把文件重建成 0600，system_server 就读不到了（EACCES）。
     * 这里把 others 的读位补上，hook 端才能读到。
     */
    private static void openToHook(SharedPreferences sp) {
        try {
            java.lang.reflect.Field f = sp.getClass().getDeclaredField("mFile");
            f.setAccessible(true);
            File file = (File) f.get(sp);
            if (file != null) {
                file.setReadable(true, false);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 同步读出 prefs xml 里 groups 那个键的原始值，读不到返回 null，出错抛异常 */
    public static String readRaw(File f) throws Exception {
        FileInputStream in = new FileInputStream(f);
        try {
            XmlPullParser p = Xml.newPullParser();
            p.setInput(in, "utf-8");
            while (p.next() != XmlPullParser.END_DOCUMENT) {
                if (p.getEventType() == XmlPullParser.START_TAG
                        && "string".equals(p.getName())
                        && KEY.equals(p.getAttributeValue(null, "name"))) {
                    return p.nextText();
                }
            }
            return null;
        } finally {
            in.close();
        }
    }

    public static List<List<String>> parse(String raw) throws Exception {
        List<List<String>> out = new ArrayList<>();
        if (raw == null || raw.isEmpty()) {
            return out;
        }
        JSONArray arr = new JSONArray(raw);
        for (int i = 0; i < arr.length(); i++) {
            JSONArray g = arr.getJSONArray(i);
            List<String> pkgs = new ArrayList<>();
            for (int j = 0; j < g.length(); j++) {
                pkgs.add(g.getString(j));
            }
            out.add(pkgs);
        }
        return out;
    }

    private static String build(List<List<String>> groups) {
        JSONArray arr = new JSONArray();
        try {
            for (List<String> g : groups) {
                JSONArray one = new JSONArray();
                for (String p : g) {
                    one.put(p);
                }
                arr.put(one);
            }
        } catch (Throwable ignored) {
        }
        return arr.toString();
    }
}
