package com.xposed.relay;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {

    private final List<List<String>> groups = new ArrayList<>();
    private BaseAdapter adapter;
    private TextView bar;
    private TextView status;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);

        FrameLayout root = new FrameLayout(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(Color.WHITE);

        bar = new TextView(this);
        bar.setText("关联启动");
        bar.setTextSize(19);
        bar.setTextColor(Color.WHITE);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xFF3F51B5);
        bar.setPadding(dp(24), 0, dp(24), 0);
        col.addView(bar, new LinearLayout.LayoutParams(-1, dp(56)));

        status = new TextView(this);
        status.setTextSize(12);
        status.setPadding(dp(24), dp(8), dp(24), dp(8));
        status.setBackgroundColor(0xFFF5F5F5);
        col.addView(status, new LinearLayout.LayoutParams(-1, -2));

        TextView hint = new TextView(this);
        hint.setTextSize(12);
        hint.setTextColor(0xFFB26A00);
        hint.setText("改完组要重启系统（或软重启框架）才生效");
        hint.setPadding(dp(24), 0, dp(24), dp(8));
        hint.setBackgroundColor(0xFFF5F5F5);
        col.addView(hint, new LinearLayout.LayoutParams(-1, -2));

        ListView list = new ListView(this);
        list.setDividerHeight(0);
        col.addView(list, new LinearLayout.LayoutParams(-1, -1));
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        TextView fab = new TextView(this);
        fab.setText("+");
        fab.setTextSize(32);
        fab.setTextColor(Color.WHITE);
        fab.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(0xFF3F51B5);
        fab.setBackground(bg);
        FrameLayout.LayoutParams fp = new FrameLayout.LayoutParams(dp(56), dp(56));
        fp.gravity = Gravity.BOTTOM | Gravity.END;
        fp.setMargins(0, 0, dp(24), dp(24));
        root.addView(fab, fp);

        setContentView(root);

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            applyBarInset(insets.getSystemWindowInsetTop());
            return insets;
        });

        adapter = new Adapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, pos, id) -> {
            Intent i = new Intent(this, GroupActivity.class);
            i.putExtra("index", pos);
            startActivity(i);
        });

        fab.setOnClickListener(v -> startActivity(new Intent(this, GroupActivity.class)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        Config.openToHook(this);
        groups.clear();
        groups.addAll(Config.load(Config.prefs(this)));
        // 空组不保留，后面的组自动补位
        boolean dirty = false;
        for (int i = groups.size() - 1; i >= 0; i--) {
            if (groups.get(i).isEmpty()) {
                groups.remove(i);
                dirty = true;
            }
        }
        if (dirty) {
            Config.save(this, groups);
        }
        adapter.notifyDataSetChanged();
        updateStatus();
    }

    private void updateStatus() {
        long beat = 0;
        try {
            beat = Settings.System.getLong(getContentResolver(), Config.BEAT, 0);
        } catch (Throwable ignored) {
        }
        if (beat <= 0) {
            status.setTextColor(0xFFD32F2F);
            status.setText("模块未运行：请在框架里启用「关联启动」并勾选「系统框架」");
            status.setOnClickListener(null);
        } else {
            long sec = Math.max(0, (System.currentTimeMillis() - beat) / 1000);
            status.setTextColor(0xFF2E7D32);
            status.setText("模块运行中 · 上次活动 "
                    + (sec < 60 ? sec + " 秒前" : sec / 60 + " 分钟前"));
            status.setOnClickListener(null);
        }
    }

    private void applyBarInset(int top) {
        bar.setPadding(dp(24), top, dp(24), 0);
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) bar.getLayoutParams();
        lp.height = dp(56) + top;
        bar.setLayoutParams(lp);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private final class Adapter extends BaseAdapter {

        @Override
        public int getCount() {
            return groups.size();
        }

        @Override
        public Object getItem(int pos) {
            return groups.get(pos);
        }

        @Override
        public long getItemId(int pos) {
            return pos;
        }

        @Override
        public View getView(int pos, View convert, ViewGroup parent) {
            LinearLayout row = new LinearLayout(MainActivity.this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(24), dp(16), dp(24), dp(16));

            TextView name = new TextView(MainActivity.this);
            name.setText(Config.name(pos));
            name.setTextSize(17);
            name.setTextColor(Color.BLACK);
            row.addView(name);

            TextView sub = new TextView(MainActivity.this);
            sub.setText(groups.get(pos).size() + " 个应用");
            sub.setTextSize(13);
            sub.setTextColor(0xFF888888);
            sub.setPadding(0, dp(4), 0, 0);
            row.addView(sub);

            return row;
        }
    }
}
