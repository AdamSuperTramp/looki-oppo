package com.adam.lookiwidget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;

import java.io.File;

public class ComicWidgetProvider extends AppWidgetProvider {
    private static final int MAX_WIDGET_BITMAP_PX = 960;

    @Override
    public void onEnabled(Context context) {
        super.onEnabled(context);
        SyncJobService.schedule(context);
    }

    @Override
    public void onDisabled(Context context) {
        super.onDisabled(context);
        SyncJobService.cancel(context);
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        SyncJobService.schedule(context);
        for (int id : appWidgetIds) {
            updateWidget(context, appWidgetManager, id);
        }
    }

    @Override
    public void onAppWidgetOptionsChanged(
            Context context,
            AppWidgetManager appWidgetManager,
            int appWidgetId,
            Bundle newOptions
    ) {
        updateWidget(context, appWidgetManager, appWidgetId);
    }

    public static void updateAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        ComponentName component = new ComponentName(context, ComicWidgetProvider.class);
        int[] ids = manager.getAppWidgetIds(component);
        if (ids == null || ids.length == 0) return;
        for (int id : ids) {
            updateWidget(context, manager, id);
        }
    }

    private static void updateWidget(Context context, AppWidgetManager manager, int widgetId) {
        ComicStore store = new ComicStore(context);
        Bundle options = manager.getAppWidgetOptions(widgetId);
        int minWidth = options == null ? 240 : options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 240);
        int minHeight = options == null ? 240 : options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 240);
        // 较小的卡片（如 2x2）使用纯图模式，零文字干扰
        boolean isSmall = minWidth < 200 || minHeight < 160;

        RemoteViews views = new RemoteViews(
                context.getPackageName(),
                isSmall ? R.layout.widget_comic_small : R.layout.widget_comic
        );

        ComicItem latest = store.getLatestItem();
        if (!store.hasApiKey()) {
            views.setImageViewResource(R.id.widget_image, 0);
            views.setViewVisibility(R.id.widget_placeholder, View.VISIBLE);
            views.setTextViewText(R.id.widget_placeholder, context.getString(R.string.widget_setup_hint));
            if (!isSmall) {
                views.setViewVisibility(R.id.widget_scrim, View.GONE);
                views.setViewVisibility(R.id.widget_title, View.GONE);
            }
            Intent intent = new Intent(context, SettingsActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pi = PendingIntent.getActivity(
                    context, widgetId, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            views.setOnClickPendingIntent(R.id.widget_root, pi);
        } else if (latest == null) {
            views.setImageViewResource(R.id.widget_image, 0);
            views.setViewVisibility(R.id.widget_placeholder, View.VISIBLE);
            views.setTextViewText(R.id.widget_placeholder, "等待同步…");
            if (!isSmall) {
                views.setViewVisibility(R.id.widget_scrim, View.GONE);
                views.setViewVisibility(R.id.widget_title, View.GONE);
            }
            Intent intent = new Intent(context, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pi = PendingIntent.getActivity(
                    context, widgetId, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            views.setOnClickPendingIntent(R.id.widget_root, pi);
        } else {
            Bitmap bmp = decodeSampledBitmap(new File(latest.localPath), MAX_WIDGET_BITMAP_PX);
            if (bmp != null) {
                views.setImageViewBitmap(R.id.widget_image, bmp);
                views.setViewVisibility(R.id.widget_placeholder, View.GONE);
            } else {
                views.setViewVisibility(R.id.widget_placeholder, View.VISIBLE);
                views.setTextViewText(R.id.widget_placeholder, "点击查看");
            }

            if (!isSmall) {
                String title = latest.title == null ? "" : latest.title.trim();
                if (!title.isEmpty()) {
                    views.setTextViewText(R.id.widget_title, title);
                    views.setViewVisibility(R.id.widget_title, View.VISIBLE);
                    views.setViewVisibility(R.id.widget_scrim, View.VISIBLE);
                } else {
                    views.setViewVisibility(R.id.widget_title, View.GONE);
                    views.setViewVisibility(R.id.widget_scrim, View.GONE);
                }
            }

            Intent intent = new Intent(context, DetailActivity.class);
            intent.putExtra(DetailActivity.EXTRA_KEY, latest.key);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pi = PendingIntent.getActivity(
                    context, widgetId, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            views.setOnClickPendingIntent(R.id.widget_root, pi);
        }

        manager.updateAppWidget(widgetId, views);
    }

    private static Bitmap decodeSampledBitmap(File file, int maxSize) {
        if (!file.exists()) return null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            int sample = 1;
            int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
            while (maxDim / sample > maxSize) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
        } catch (Exception e) {
            return null;
        }
    }
}
