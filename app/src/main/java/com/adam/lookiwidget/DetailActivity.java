package com.adam.lookiwidget;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class DetailActivity extends Activity {
    public static final String EXTRA_KEY = "comic_key";
    private static final String LOOKI_PACKAGE = "ai.looki.lifelog";

    private final List<ComicItem> items = new ArrayList<>();
    private int currentIndex = 0;

    private ImageView imageView;
    private LinearLayout infoPanel;
    private TextView titleView;
    private TextView metaView;
    private TextView descView;
    private boolean infoVisible = true;
    private GestureDetector gestureDetector;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ComicStore store = new ComicStore(this);
        for (ComicItem ci : store.loadItems()) {
            if (new File(ci.localPath).exists()) {
                items.add(ci);
            }
        }
        String targetKey = getIntent().getStringExtra(EXTRA_KEY);
        if (targetKey != null) {
            for (int i = 0; i < items.size(); i++) {
                if (targetKey.equals(items.get(i).key)) {
                    currentIndex = i;
                    break;
                }
            }
        }

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        imageView = new ImageView(this);
        imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        root.addView(imageView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        infoPanel = new LinearLayout(this);
        infoPanel.setOrientation(LinearLayout.VERTICAL);
        infoPanel.setBackgroundColor(Color.parseColor("#B3000000"));
        infoPanel.setPadding(dp(20), dp(16), dp(20), dp(24));

        titleView = new TextView(this);
        titleView.setTextColor(Color.WHITE);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        infoPanel.addView(titleView);

        metaView = new TextView(this);
        metaView.setTextColor(Color.parseColor("#B3FFFFFF"));
        metaView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        metaView.setPadding(0, dp(4), 0, dp(8));
        infoPanel.addView(metaView);

        descView = new TextView(this);
        descView.setTextColor(Color.parseColor("#E6FFFFFF"));
        descView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        descView.setLineSpacing(dp(3), 1.0f);
        infoPanel.addView(descView);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(12), 0, 0);

        Button btnSave = makeButton("存相册");
        btnSave.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveCurrentToAlbum();
            }
        });
        actions.addView(btnSave, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button btnShare = makeButton("分享");
        btnShare.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                shareCurrent();
            }
        });
        actions.addView(btnShare, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button btnLooki = makeButton("Looki");
        btnLooki.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openLookiApp();
            }
        });
        actions.addView(btnLooki, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        infoPanel.addView(actions);

        root.addView(infoPanel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        gestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                infoVisible = !infoVisible;
                infoPanel.setVisibility(infoVisible ? View.VISIBLE : View.GONE);
                return true;
            }

            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                if (e1 == null || e2 == null || items.isEmpty()) return false;
                float dx = e2.getX() - e1.getX();
                if (Math.abs(dx) > 100 && Math.abs(vx) > 200) {
                    if (dx < 0 && currentIndex + 1 < items.size()) {
                        currentIndex++;
                        render();
                        return true;
                    } else if (dx > 0 && currentIndex > 0) {
                        currentIndex--;
                        render();
                        return true;
                    }
                }
                return false;
            }
        });

        imageView.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                gestureDetector.onTouchEvent(event);
                return true;
            }
        });

        setContentView(root);
        render();
    }

    private void render() {
        if (items.isEmpty()) {
            finish();
            return;
        }
        ComicItem item = items.get(currentIndex);
        Bitmap bmp = BitmapFactory.decodeFile(item.localPath);
        imageView.setImageBitmap(bmp);

        titleView.setText(item.title.isEmpty() ? item.typeLabel() : item.title);
        String timeStr = item.date;
        if (item.createdAt != null && item.createdAt.length() >= 16) {
            int t = item.createdAt.indexOf('T');
            if (t >= 0) timeStr = item.date + " " + item.createdAt.substring(t + 1, t + 6);
        }
        String albumState = item.savedToAlbum ? ("已存至 " + ComicStore.ALBUM_NAME) : "仅本地缓存";
        metaView.setText(item.typeLabel() + " · " + timeStr + " · " + (currentIndex + 1) + "/" + items.size() + " · " + albumState);
        if (item.description.isEmpty()) {
            descView.setVisibility(View.GONE);
        } else {
            descView.setVisibility(View.VISIBLE);
            descView.setText(item.description);
        }
    }

    private void saveCurrentToAlbum() {
        if (items.isEmpty()) return;
        ComicItem item = items.get(currentIndex);
        String uri = AlbumSaver.saveLocalItemToAlbum(this, item);
        if (uri != null) {
            Toast.makeText(this, "已保存至 " + ComicStore.ALBUM_NAME, Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "保存失败", Toast.LENGTH_SHORT).show();
        }
    }

    private void shareCurrent() {
        if (items.isEmpty()) return;
        ComicItem item = items.get(currentIndex);
        File f = new File(item.localPath);
        if (!f.exists()) return;
        Uri uri = ComicFileProvider.getUriForFile(getPackageName() + ".files", f);
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("image/jpeg");
        intent.putExtra(Intent.EXTRA_STREAM, uri);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(intent, "分享漫画"));
    }

    private void openLookiApp() {
        Intent launch = getPackageManager().getLaunchIntentForPackage(LOOKI_PACKAGE);
        if (launch != null) {
            startActivity(launch);
        } else {
            Toast.makeText(this, "未找到 Looki App", Toast.LENGTH_SHORT).show();
        }
    }

    private Button makeButton(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        b.setBackgroundColor(Color.TRANSPARENT);
        b.setAllCaps(false);
        return b;
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }
}
