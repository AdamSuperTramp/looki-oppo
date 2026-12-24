package com.adam.lookiwidget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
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
                views.setViewVisibility(R.id.widget_line, View.GONE);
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
                views.setViewVisibility(R.id.widget_line, View.GONE);
            }
            Intent intent = new Intent(context, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pi = PendingIntent.getActivity(
                    context, widgetId, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            views.setOnClickPendingIntent(R.id.widget_root, pi);
        } else {
            Bitmap raw = decodeSampledBitmap(new File(latest.localPath), MAX_WIDGET_BITMAP_PX);
            if (raw != null) {
                Bitmap display = isSmall ? raw : roundCorners(raw, Math.round(Math.min(raw.getWidth(), raw.getHeight()) * 0.042f));
                views.setImageViewBitmap(R.id.widget_image, display);
                views.setViewVisibility(R.id.widget_placeholder, View.GONE);
            } else {
                views.setViewVisibility(R.id.widget_placeholder, View.VISIBLE);
                views.setTextViewText(R.id.widget_placeholder, "点击查看");
            }

            if (!isSmall) {
                CharSequence line = buildSingleLine(latest);
                if (line.length() == 0) {
                    views.setViewVisibility(R.id.widget_line, View.GONE);
                } else {
                    views.setViewVisibility(R.id.widget_line, View.VISIBLE);
                    views.setTextViewText(R.id.widget_line, line);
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

    private static CharSequence buildSingleLine(ComicItem item) {
        String timeText = formatDisplayTime(item);
        String body = (item.description != null && !item.description.trim().isEmpty())
                ? item.description.trim()
                : (item.title == null ? "" : item.title.trim());

        SpannableStringBuilder sb = new SpannableStringBuilder();
        if (!timeText.isEmpty()) {
            int start = sb.length();
            sb.append(timeText);
            int end = sb.length();
            sb.setSpan(new AbsoluteSizeSpan(10, true), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new ForegroundColorSpan(Color.parseColor("#8E8E93")), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if (!body.isEmpty()) {
            if (sb.length() > 0) sb.append("  ");
            int start = sb.length();
            sb.append(body);
            int end = sb.length();
            sb.setSpan(new AbsoluteSizeSpan(12, true), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new ForegroundColorSpan(Color.parseColor("#1C1C1E")), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return sb;
    }

    private static String formatDisplayTime(ComicItem item) {
        String iso = (item.recordedAt != null && !item.recordedAt.isEmpty())
                ? item.recordedAt
                : item.createdAt;
        if (iso != null && iso.length() >= 16) {
            int t = iso.indexOf('T');
            if (t >= 10 && iso.length() >= t + 6) {
                return iso.substring(5, 10) + " " + iso.substring(t + 1, t + 6);
            }
        }
        if (item.date != null && item.date.length() >= 10) {
            return item.date.substring(5, 10);
        }
        return item.date == null ? "" : item.date;
    }

    private static Bitmap roundCorners(Bitmap src, float radiusPx) {
        int w = src.getWidth();
        int h = src.getHeight();
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(new RectF(0, 0, w, h), radiusPx, radiusPx, paint);
        return out;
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
