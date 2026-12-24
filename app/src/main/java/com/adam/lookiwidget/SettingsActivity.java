package com.adam.lookiwidget;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SettingsActivity extends Activity {
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private ComicStore store;

    private EditText baseUrlInput;
    private EditText apiKeyInput;
    private EditText intervalInput;
    private CheckBox cbDiary;
    private CheckBox cbComic;
    private CheckBox cbPlog;
    private CheckBox cbAutoAlbum;
    private TextView statusText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new ComicStore(this);
        setTitle("Looki 设置");

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#111113"));

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(20), dp(16), dp(20), dp(32));

        layout.addView(label("API Base URL"));
        baseUrlInput = input(store.getBaseUrl(), InputType.TYPE_TEXT_VARIATION_URI);
        layout.addView(baseUrlInput);

        layout.addView(label("X-API-Key（仅存在手机本地）"));
        apiKeyInput = input(store.getApiKey(), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        layout.addView(apiKeyInput);

        layout.addView(label("后台同步周期（分钟，最小 15，默认 20）"));
        intervalInput = input(String.valueOf(store.getIntervalMinutes()), InputType.TYPE_CLASS_NUMBER);
        layout.addView(intervalInput);

        layout.addView(label("同步内容"));
        cbDiary = checkbox("DIARY（分段事件漫画/日记）", store.isIncludeDiary());
        cbComic = checkbox("COMIC_PAGE（每日综合漫画）", store.isIncludeComicPage());
        cbPlog = checkbox("PLOG（多图故事拼贴）", store.isIncludePlog());
        layout.addView(cbDiary);
        layout.addView(cbComic);
        layout.addView(cbPlog);

        layout.addView(label("相册（阅后即焚模式默认关闭）"));
        cbAutoAlbum = checkbox("同时自动存入相册：Pictures/" + ComicStore.ALBUM_NAME, store.isAutoSaveToAlbum());
        layout.addView(cbAutoAlbum);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setPadding(0, dp(16), 0, dp(8));

        Button btnSave = primaryButton("保存配置");
        btnSave.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveSettings();
                Toast.makeText(SettingsActivity.this, "已保存", Toast.LENGTH_SHORT).show();
            }
        });
        btnRow.addView(btnSave, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button btnTest = secondaryButton("测试连接");
        btnTest.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveSettings();
                testConn();
            }
        });
        btnRow.addView(btnTest, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        layout.addView(btnRow);

        Button btnBackfill = secondaryButton("立即同步 / 回补最近 7 天");
        btnBackfill.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveSettings();
                runSync(7);
            }
        });
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.topMargin = dp(8);
        layout.addView(btnBackfill, bLp);

        statusText = new TextView(this);
        statusText.setTextColor(Color.parseColor("#A1A1AA"));
        statusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        statusText.setPadding(0, dp(16), 0, 0);
        refreshStatus();
        layout.addView(statusText);

        scroll.addView(layout);
        setContentView(scroll);
    }

    private void saveSettings() {
        store.setCredentials(baseUrlInput.getText().toString(), apiKeyInput.getText().toString());
        int interval = 20;
        try {
            interval = Integer.parseInt(intervalInput.getText().toString().trim());
        } catch (Exception ignored) {
        }
        store.setIntervalMinutes(interval);
        store.setTypeFilters(cbDiary.isChecked(), cbComic.isChecked(), cbPlog.isChecked());
        store.setAutoSaveToAlbum(cbAutoAlbum.isChecked());
        if (store.hasApiKey()) {
            SyncJobService.schedule(this);
        } else {
            SyncJobService.cancel(this);
        }
        ComicWidgetProvider.updateAll(this);
        refreshStatus();
    }

    private void testConn() {
        statusText.setText("正在测试连接…");
        final String base = store.getBaseUrl();
        final String key = store.getApiKey();
        executor.execute(new Runnable() {
            @Override
            public void run() {
                String msg;
                try {
                    msg = "连接成功：" + LookiApiClient.testConnection(base, key);
                } catch (Exception e) {
                    msg = "连接失败：" + e.getMessage();
                }
                final String finalMsg = msg;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        statusText.setText(finalMsg);
                    }
                });
            }
        });
    }

    private void runSync(final int days) {
        statusText.setText("正在同步最近 " + days + " 天…");
        executor.execute(new Runnable() {
            @Override
            public void run() {
                final SyncRunner.SyncResult result = SyncRunner.sync(getApplicationContext(), days);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        refreshStatus();
                        Toast.makeText(SettingsActivity.this, result.message, Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private void refreshStatus() {
        long ts = store.getLastSyncMs();
        String when = ts == 0 ? "从未" : new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(new Date(ts));
        statusText.setText("上次同步：" + when + "\n状态：" + store.getLastStatus());
    }

    private TextView label(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.parseColor("#D4D4D8"));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setPadding(0, dp(12), 0, dp(4));
        return tv;
    }

    private EditText input(String value, int inputType) {
        EditText et = new EditText(this);
        et.setText(value);
        et.setInputType(inputType);
        et.setTextColor(Color.WHITE);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        et.setBackgroundColor(Color.parseColor("#1C1C1E"));
        et.setPadding(dp(12), dp(10), dp(12), dp(10));
        return et;
    }

    private CheckBox checkbox(String text, boolean checked) {
        CheckBox cb = new CheckBox(this);
        cb.setText(text);
        cb.setChecked(checked);
        cb.setTextColor(Color.parseColor("#F4F4F5"));
        cb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        return cb;
    }

    private Button primaryButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(Color.BLACK);
        b.setBackgroundColor(Color.parseColor("#F4F4F5"));
        return b;
    }

    private Button secondaryButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setBackgroundColor(Color.parseColor("#27272A"));
        return b;
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }
}
