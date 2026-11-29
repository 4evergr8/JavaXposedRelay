package com.xposed.relay;

import android.app.Activity;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class GroupActivity extends Activity {

    private static final class App {
        String pkg;
        String label;
    }

    private final List<App> all = new ArrayList<>();
    private final List<App> shown = new ArrayList<>();
    private final Set<String> selected = new HashSet<>();

    private int index;
    private List<List<String>> groups;
    private BaseAdapter adapter;
    private EditText search;
    private FrameLayout bar;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);

        index = getIntent().getIntExtra("index", -1);
        groups = Config.load(Config.prefs(this));
        if (index < 0 || index >= groups.size()) {
            index = -1;
        }
        if (index >= 0) {
            selected.addAll(groups.get(index));
        }

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(Color.WHITE);

        bar = buildBar();
        col.addView(bar, new LinearLayout.LayoutParams(-1, dp(56)));

        search = new EditText(this);
        search.setHint("搜索应用名或包名");
        search.setSingleLine(true);
        search.setTextColor(Color.BLACK);
        search.setHintTextColor(0xFF999999);
        search.setBackgroundColor(0xFFF2F2F2);
        search.setPadding(dp(24), dp(14), dp(24), dp(14));
        col.addView(search, new LinearLayout.LayoutParams(-1, -2));

        ListView list = new ListView(this);
        list.setDividerHeight(0);
        col.addView(list, new LinearLayout.LayoutParams(-1, -1));
        setContentView(col);

        col.setOnApplyWindowInsetsListener((v, insets) -> {
            applyBarInset(insets.getSystemWindowInsetTop());
            return insets;
        });

        adapter = new Adapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, pos, id) -> toggle(shown.get(pos)));

        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                filter(s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        loadApps();
    }

    private FrameLayout buildBar() {
        FrameLayout box = new FrameLayout(this);
        box.setBackgroundColor(0xFF3F51B5);

        TextView back = new TextView(this);
        back.setText("←");
        back.setTextSize(22);
        back.setTextColor(Color.WHITE);
        back.setGravity(Gravity.CENTER);
        back.setOnClickListener(v -> finish());
        box.addView(back, new FrameLayout.LayoutParams(dp(56), dp(56)));

        TextView title = new TextView(this);
        title.setText(Config.name(index < 0 ? groups.size() : index));
        title.setTextSize(17);
        title.setTextColor(Color.WHITE);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setSingleLine(true);
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(-1, dp(56));
        tp.setMargins(dp(56), 0, dp(76), 0);
        box.addView(title, tp);

        TextView ok = new TextView(this);
        ok.setText("确定");
        ok.setTextSize(16);
        ok.setTextColor(Color.WHITE);
        ok.setGravity(Gravity.CENTER);
        ok.setOnClickListener(v -> confirm());
        FrameLayout.LayoutParams op = new FrameLayout.LayoutParams(dp(76), dp(56));
        op.gravity = Gravity.END;
        box.addView(ok, op);

        return box;
    }

    private void applyBarInset(int top) {
        bar.setPadding(0, top, 0, 0);
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) bar.getLayoutParams();
        lp.height = dp(56) + top;
        bar.setLayoutParams(lp);
    }

    private void confirm() {
        List<String> pkgs = new ArrayList<>(selected);
        if (pkgs.isEmpty()) {
            // 组里没应用就不留这个组
            if (index >= 0) {
                groups.remove(index);
            }
        } else if (index < 0) {
            groups.add(pkgs);
        } else {
            groups.set(index, pkgs);
        }
        Config.save(this, groups);
        finish();
    }

    private void loadApps() {
        new Thread(() -> {
            PackageManager pm = getPackageManager();
            Set<String> taken = new HashSet<>();
            for (int i = 0; i < groups.size(); i++) {
                if (i != index) {
                    taken.addAll(groups.get(i));
                }
            }
            List<App> loaded = new ArrayList<>();
            for (ApplicationInfo ai : pm.getInstalledApplications(0)) {
                if (taken.contains(ai.packageName)) {
                    continue;
                }
                App a = new App();
                a.pkg = ai.packageName;
                a.label = String.valueOf(ai.loadLabel(pm));
                loaded.add(a);
            }
            Collections.sort(loaded, (x, y) -> x.label.compareToIgnoreCase(y.label));
            runOnUiThread(() -> {
                all.clear();
                all.addAll(loaded);
                filter(search.getText().toString());
            });
        }).start();
    }

    private void filter(String q) {
        String key = q.trim().toLowerCase();
        shown.clear();
        // 已选中的排在最前面
        for (App a : all) {
            if (matches(a, key) && selected.contains(a.pkg)) {
                shown.add(a);
            }
        }
        for (App a : all) {
            if (matches(a, key) && !selected.contains(a.pkg)) {
                shown.add(a);
            }
        }
        adapter.notifyDataSetChanged();
    }

    private static boolean matches(App a, String key) {
        return key.isEmpty()
                || a.label.toLowerCase().contains(key)
                || a.pkg.toLowerCase().contains(key);
    }

    private void toggle(App a) {
        if (!selected.remove(a.pkg)) {
            selected.add(a.pkg);
        }
        filter(search.getText().toString());
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private final class Adapter extends BaseAdapter {

        @Override
        public int getCount() {
            return shown.size();
        }

        @Override
        public Object getItem(int pos) {
            return shown.get(pos);
        }

        @Override
        public long getItemId(int pos) {
            return pos;
        }

        @Override
        public View getView(int pos, View convert, ViewGroup parent) {
            App a = shown.get(pos);
            boolean on = selected.contains(a.pkg);

            LinearLayout row = new LinearLayout(GroupActivity.this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(24), dp(14), dp(24), dp(14));

            TextView name = new TextView(GroupActivity.this);
            name.setText(on ? "✓ " + a.label : a.label);
            name.setTextSize(16);
            name.setTextColor(on ? 0xFF3F51B5 : Color.BLACK);
            row.addView(name);

            TextView pkg = new TextView(GroupActivity.this);
            pkg.setText(a.pkg);
            pkg.setTextSize(12);
            pkg.setTextColor(0xFF888888);
            pkg.setPadding(0, dp(3), 0, 0);
            row.addView(pkg);

            return row;
        }
    }
}
