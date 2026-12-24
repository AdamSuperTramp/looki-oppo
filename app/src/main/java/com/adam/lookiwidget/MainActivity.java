package com.adam.lookiwidget;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int MENU_REFRESH = 1;
    private static final int MENU_SETTINGS = 2;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final List<ComicItem> items = new ArrayList<>();
    private ComicStore store;
    private ComicAdapter adapter;
    private TextView statusBar;
    private TextView emptyView;
    private boolean syncing = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new ComicStore(this);
        setTitle("Looki 漫画");

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#111113"));

        statusBar = new TextView(this);
        statusBar.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        statusBar.setTextColor(Color.parseColor("#A1A1AA"));
        statusBar.setPadding(dp(16), dp(10), dp(16), dp(8));
        root.addView(statusBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout content = new FrameLayout(this);
        GridView grid = new GridView(this);
        grid.setNumColumns(2);
        grid.setHorizontalSpacing(dp(8));
        grid.setVerticalSpacing(dp(8));
        grid.setPadding(dp(12), dp(4), dp(12), dp(16));
        grid.setClipToPadding(false);
        adapter = new ComicAdapter();
        grid.setAdapter(adapter);
        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                ComicItem item = items.get(position);
                Intent intent = new Intent(MainActivity.this, DetailActivity.class);
                intent.putExtra(DetailActivity.EXTRA_KEY, item.key);
                startActivity(intent);
            }
        });
        content.addView(grid, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        emptyView = new TextView(this);
        emptyView.setTextColor(Color.parseColor("#A1A1AA"));
        emptyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setPadding(dp(32), dp(32), dp(32), dp(32));
        emptyView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!store.hasApiKey()) {
                    startActivity(new Intent(MainActivity.this, SettingsActivity.class));
                } else {
                    triggerSync(7);
                }
            }
        });
        content.addView(emptyView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        root.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);

        if (store.hasApiKey()) {
            SyncJobService.schedule(this);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        reloadList();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(0, MENU_REFRESH, 0, "刷新").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        menu.add(0, MENU_SETTINGS, 1, "设置").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == MENU_REFRESH) {
            if (!store.hasApiKey()) {
                startActivity(new Intent(this, SettingsActivity.class));
            } else {
                triggerSync(3);
            }
            return true;
        }
        if (item.getItemId() == MENU_SETTINGS) {
            startActivity(new Intent(this, SettingsActivity.class));
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void reloadList() {
        items.clear();
        for (ComicItem ci : store.loadItems()) {
            if (new File(ci.localPath).exists()) {
                items.add(ci);
            }
        }
        adapter.notifyDataSetChanged();
        if (!store.hasApiKey()) {
            emptyView.setVisibility(View.VISIBLE);
            emptyView.setText("点击配置 Looki API Key");
            statusBar.setText("未配置 · 配置后将每 " + store.getIntervalMinutes() + " 分钟自动同步");
        } else if (items.isEmpty()) {
            emptyView.setVisibility(View.VISIBLE);
            emptyView.setText("暂无本地漫画\n点击此处立即同步最近 7 天");
            statusBar.setText(store.getLastStatus());
        } else {
            emptyView.setVisibility(View.GONE);
            statusBar.setText(items.size() + " 张 · " + store.getLastStatus());
        }
    }

    private void triggerSync(final int maxDays) {
        if (syncing) return;
        syncing = true;
        statusBar.setText("正在同步…");
        executor.execute(new Runnable() {
            @Override
            public void run() {
                final SyncRunner.SyncResult result = SyncRunner.sync(getApplicationContext(), maxDays);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        syncing = false;
                        reloadList();
                        Toast.makeText(MainActivity.this, result.message, Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private class ComicAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return items.size();
        }

        @Override
        public Object getItem(int position) {
            return items.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            FrameLayout card;
            ImageView iv;
            TextView tv;
            if (convertView instanceof FrameLayout) {
                card = (FrameLayout) convertView;
                iv = (ImageView) card.getChildAt(0);
                tv = (TextView) card.getChildAt(1);
            } else {
                card = new FrameLayout(MainActivity.this);
                int side = Math.max(dp(150), (getResources().getDisplayMetrics().widthPixels - dp(32)) / 2);
                card.setLayoutParams(new GridView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, side));
                card.setBackgroundColor(Color.parseColor("#1C1C1E"));

                iv = new ImageView(MainActivity.this);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                card.addView(iv, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

                tv = new TextView(MainActivity.this);
                tv.setTextColor(Color.parseColor("#F2FFFFFF"));
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                tv.setSingleLine(true);
                tv.setPadding(dp(8), dp(6), dp(8), dp(6));
                tv.setBackgroundColor(Color.parseColor("#66000000"));
                FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
                card.addView(tv, tlp);
            }

            ComicItem item = items.get(position);
            Bitmap bmp = decodeThumb(new File(item.localPath), 420);
            iv.setImageBitmap(bmp);
            String title = item.title.isEmpty() ? item.date : item.title;
            tv.setText(title);
            return card;
        }

        private Bitmap decodeThumb(File f, int maxPx) {
            if (!f.exists()) return null;
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), bounds);
            int sample = 1;
            int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
            while (maxDim / sample > maxPx) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            return BitmapFactory.decodeFile(f.getAbsolutePath(), opts);
        }
    }
}
