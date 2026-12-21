package com.muse996.gameassistant.music;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** 名单管理界面：显示名单、添加、删除。名单存 SharedPreferences 供 hook 进程读。 */
public class MainActivity extends Activity {

    private static final int BG = 0xFF101418;
    private static final int CARD = 0xFF1C232C;
    private static final int TEXT = 0xFFF2F5F8;
    private static final int MUTED = 0xFF9AA7B4;
    private static final int ACCENT = 0xFF2F6FED;
    private static final int ACCENT_PRESSED = 0xFF1D4FA8;
    private static final int BTN = 0xFF2A333F;
    private static final int BTN_PRESSED = 0xFF3A4656;

    private SharedPreferences prefs;
    private LinearLayout listBox;
    private EditText input;
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE);
        if (!prefs.getBoolean(Prefs.KEY_INIT, false)) {
            // 首次打开：把默认名单写进去显示。
            save(join(Prefs.DEFAULTS));
        }
        setContentView(buildUi());
        refreshList();
        ensurePermissionAndSync();
    }


    private void save(String joined) {
        prefs.edit()
                .putString(Prefs.KEY_LIST, joined)
                .putBoolean(Prefs.KEY_INIT, true)
                .commit();
        syncSettings();
    }

    /** 把名单写进系统 Settings.Global，hook 进程读那里。 */
    private void syncSettings() {
        String comma = join(currentList()).replace('\n', ',');
        try {
            boolean ok = Settings.Global.putString(
                    getContentResolver(), Prefs.SETTINGS_KEY, comma);
            String back = Settings.Global.getString(
                    getContentResolver(), Prefs.SETTINGS_KEY);
            setStatus(ok && comma.equals(back)
                    ? "名单已写入系统" : "名单写入失败");
        } catch (SecurityException e) {
            setStatus("没权限写入，名单不生效");
        } catch (Throwable t) {
            setStatus("名单写入失败");
        }
    }

    private void setStatus(String text) {
        if (status != null) status.setText(text);
    }

    /**
     * 写 Settings.Global 要 WRITE_SECURE_SETTINGS。没权限就用 su
     * pm grant（用户有 root，会弹授权），拿到后再写名单。
     */
    private void ensurePermissionAndSync() {
        if (checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS)
                == PackageManager.PERMISSION_GRANTED) {
            syncSettings();
            return;
        }
        setStatus("正在要写入权限");
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Process proc = Runtime.getRuntime().exec(new String[]{"su", "-c",
                            "pm grant " + Prefs.MODULE_PACKAGE
                                    + " android.permission.WRITE_SECURE_SETTINGS"});
                    proc.waitFor();
                } catch (Throwable ignored) {
                }
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        syncSettings();
                    }
                });
            }
        }).start();
    }


    private List<String> currentList() {
        List<String> out = new ArrayList<>();
        String raw = prefs.getString(Prefs.KEY_LIST, "");
        if (raw != null) {
            for (String line : raw.split("\n")) {
                String p = line.trim();
                if (!p.isEmpty()) out.add(p);
            }
        }
        return out;
    }

    private static String join(String[] arr) {
        StringBuilder sb = new StringBuilder();
        for (String s : arr) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(s);
        }
        return sb.toString();
    }

    private static String join(List<String> list) {
        StringBuilder sb = new StringBuilder();
        for (String s : list) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(s);
        }
        return sb.toString();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private StateListDrawable buttonBg(int normal, int pressed) {
        GradientDrawable n = new GradientDrawable();
        n.setColor(normal);
        n.setCornerRadius(dp(12));
        GradientDrawable p = new GradientDrawable();
        p.setColor(pressed);
        p.setCornerRadius(dp(12));
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, p);
        s.addState(new int[]{}, n);
        return s;
    }

    private Button makeButton(String text, int normal, int pressed) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(TEXT);
        b.setTextSize(15);
        b.setAllCaps(false);
        b.setBackground(buttonBg(normal, pressed));
        b.setMinHeight(dp(48));
        return b;
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(20), dp(28), dp(20), dp(20));

        TextView title = new TextView(this);
        title.setText("游戏助手音乐卡片");
        title.setTextColor(TEXT);
        title.setTextSize(24);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("名单内的应用会进音乐卡片");
        sub.setTextColor(MUTED);
        sub.setTextSize(14);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(6);
        subLp.bottomMargin = dp(20);
        root.addView(sub, subLp);

        ScrollView scroll = new ScrollView(this);
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listBox);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout addRow = new LinearLayout(this);
        addRow.setOrientation(LinearLayout.HORIZONTAL);
        addRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(16);

        input = new EditText(this);
        input.setHint("输入包名");
        input.setHintTextColor(MUTED);
        input.setTextColor(TEXT);
        input.setTextSize(15);
        input.setSingleLine(true);
        input.setBackground(buttonBg(CARD, CARD));
        input.setPadding(dp(14), dp(12), dp(14), dp(12));
        addRow.addView(input, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button add = makeButton("添加", ACCENT, ACCENT_PRESSED);
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(
                dp(84), ViewGroup.LayoutParams.WRAP_CONTENT);
        addLp.leftMargin = dp(12);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                addPackage();
            }
        });
        addRow.addView(add, addLp);
        root.addView(addRow, rowLp);

        status = new TextView(this);
        status.setText("");
        status.setTextColor(MUTED);
        status.setTextSize(13);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusLp.topMargin = dp(14);
        root.addView(status, statusLp);

        TextView note = new TextView(this);
        note.setText("改完强停游戏助手或重启生效");
        note.setTextColor(MUTED);
        note.setTextSize(13);
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        noteLp.topMargin = dp(6);
        root.addView(note, noteLp);

        return root;
    }

    private void refreshList() {
        listBox.removeAllViews();
        List<String> list = currentList();
        if (list.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("名单为空");
            empty.setTextColor(MUTED);
            empty.setTextSize(15);
            empty.setPadding(dp(4), dp(16), dp(4), dp(16));
            listBox.addView(empty);
            return;
        }
        for (final String pkg : list) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(buttonBg(CARD, CARD));
            row.setPadding(dp(16), dp(10), dp(10), dp(10));
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = dp(10);

            TextView name = new TextView(this);
            name.setText(pkg);
            name.setTextColor(TEXT);
            name.setTextSize(15);
            row.addView(name, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            Button del = makeButton("删除", BTN, BTN_PRESSED);
            del.setTextSize(14);
            del.setMinHeight(dp(40));
            del.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    List<String> cur = currentList();
                    cur.remove(pkg);
                    save(join(cur));
                    refreshList();
                    toast("已删除");
                }
            });
            row.addView(del, new LinearLayout.LayoutParams(dp(72),
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            listBox.addView(row, rowLp);
        }
    }

    private void addPackage() {
        String pkg = input.getText().toString().trim();
        if (!pkg.matches("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+")) {
            toast("包名格式不对");
            return;
        }
        List<String> cur = currentList();
        if (cur.contains(pkg)) {
            toast("已在名单");
            return;
        }
        cur.add(pkg);
        save(join(cur));
        input.setText("");
        refreshList();
        toast("已添加");
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }
}
