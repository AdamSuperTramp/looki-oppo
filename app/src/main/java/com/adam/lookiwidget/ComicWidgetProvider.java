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
        int minHeight = options == null ? 240 : options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 240);
        // 只有高度很矮（如 2x2 小方卡）时才使用纯图模式；2x4、4x4 等均展示「上图 + 下文」
        boolean isSmall = minHeight < 180;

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
                views.setViewVisibility(R.id.widget_text_area, View.GONE);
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
                views.setViewVisibility(R.id.widget_text_area, View.GONE);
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
                String timeText = formatDisplayTime(latest);
                String titleText = latest.title == null ? "" : latest.title.trim();
                String descText = latest.description == null ? "" : latest.description.trim();

                String meta = timeText;
                if (!titleText.isEmpty()) {
                    meta = meta.isEmpty() ? titleText : (meta + " · " + titleText);
                }

                if (meta.isEmpty() && descText.isEmpty()) {
                    views.setViewVisibility(R.id.widget_text_area, View.GONE);
                } else {
                    views.setViewVisibility(R.id.widget_text_area, View.VISIBLE);
                    if (meta.isEmpty()) {
                        views.setViewVisibility(R.id.widget_meta, View.GONE);
                    } else {
                        views.setViewVisibility(R.id.widget_meta, View.VISIBLE);
                        views.setTextViewText(R.id.widget_meta, meta);
                    }
                    if (descText.isEmpty()) {
                        views.setViewVisibility(R.id.widget_desc, View.GONE);
                    } else {
                        views.setViewVisibility(R.id.widget_desc, View.VISIBLE);
                        views.setTextViewText(R.id.widget_desc, descText);
                    }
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

    private static String formatDisplayTime(ComicItem item) {
        // 优先用 recordedAt（更接近实际发生时间），没有再回退 createdAt / date
        String iso = (item.recordedAt != null && !item.recordedAt.isEmpty())
                ? item.recordedAt
                : item.createdAt;
        if (iso != null && iso.length() >= 16) {
            int t = iso.indexOf('T');
            if (t >= 10 && iso.length() >= t + 6) {
                String md = iso.substring(5, 10);
                String hm = iso.substring(t + 1, t + 6);
                return md + " " + hm;
            }
        }
        if (item.date != null && item.date.length() >= 10) {
            return item.date.substring(5, 10);
        }
        return item.date == null ? "" : item.date;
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
