package com.adam.lookiwidget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.TypefaceSpan;
import android.view.View;
import android.widget.RemoteViews;

import java.io.File;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public class ComicWidgetProvider extends AppWidgetProvider {
    private static final int MAX_WIDGET_BITMAP_PX = 960;
    private static final long FRESH_WINDOW_MS = 60L * 60L * 1000L; // 1 小时内视为“刚出炉”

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
                views.setViewVisibility(R.id.widget_scrim, View.GONE);
                views.setViewVisibility(R.id.widget_line, View.GONE);
                views.setImageViewResource(R.id.widget_border, R.drawable.widget_border_light);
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
                views.setViewVisibility(R.id.widget_line, View.GONE);
                views.setImageViewResource(R.id.widget_border, R.drawable.widget_border_light);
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
            int barColor = Color.parseColor("#FAF9F6");
            if (raw != null) {
                Bitmap trimmed = trimOuterBorder(raw);
                views.setImageViewBitmap(R.id.widget_image, trimmed);
                views.setViewVisibility(R.id.widget_placeholder, View.GONE);
                barColor = extractAdaptiveBarColor(trimmed);
            } else {
                views.setViewVisibility(R.id.widget_placeholder, View.VISIBLE);
                views.setTextViewText(R.id.widget_placeholder, "点击查看");
            }

            if (!isSmall) {
                boolean isDarkBar = isDarkColor(barColor);
                views.setImageViewResource(
                        R.id.widget_border,
                        isDarkBar ? R.drawable.widget_border_dark : R.drawable.widget_border_light
                );

                CharSequence line = buildSingleLine(latest, isDarkBar);
                if (line.length() == 0) {
                    views.setViewVisibility(R.id.widget_scrim, View.GONE);
                    views.setViewVisibility(R.id.widget_line, View.GONE);
                } else {
                    views.setImageViewBitmap(R.id.widget_scrim, createGradientScrim(barColor));
                    views.setViewVisibility(R.id.widget_scrim, View.VISIBLE);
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

    /**
     * 自动识别并裁掉漫画原图四周自带的近纯白/浅单色画框边（每边最多裁 8%），
     * 避免桌面卡片边缘出现白条；原图文件本身不做修改。
     */
    private static Bitmap trimOuterBorder(Bitmap src) {
        int w = src.getWidth();
        int h = src.getHeight();
        if (w < 64 || h < 64) return src;
        int maxTrimX = Math.max(1, (int) (w * 0.08f));
        int maxTrimY = Math.max(1, (int) (h * 0.08f));

        int top = 0;
        while (top < maxTrimY && isLightSolidRow(src, top, w)) top++;
        if (top >= 4 && top + 2 < maxTrimY) top += 2;

        int bottom = h - 1;
        while (h - 1 - bottom < maxTrimY && isLightSolidRow(src, bottom, w)) bottom--;
        if (h - 1 - bottom >= 4 && h - 1 - (bottom - 2) < maxTrimY) bottom -= 2;

        int left = 0;
        while (left < maxTrimX && isLightSolidCol(src, left, h)) left++;
        if (left >= 4 && left + 2 < maxTrimX) left += 2;

        int right = w - 1;
        while (w - 1 - right < maxTrimX && isLightSolidCol(src, right, h)) right--;
        if (w - 1 - right >= 4 && w - 1 - (right - 2) < maxTrimX) right -= 2;

        if (top == 0 && left == 0 && right == w - 1 && bottom == h - 1) return src;
        int nw = right - left + 1;
        int nh = bottom - top + 1;
        if (nw < w / 2 || nh < h / 2) return src;
        return Bitmap.createBitmap(src, left, top, nw, nh);
    }

    private static boolean isLightSolidRow(Bitmap bmp, int y, int w) {
        int samples = 48;
        int step = Math.max(1, w / samples);
        long rSum = 0, gSum = 0, bSum = 0, n = 0;
        for (int x = 0; x < w; x += step) {
            int c = bmp.getPixel(x, y);
            rSum += Color.red(c);
            gSum += Color.green(c);
            bSum += Color.blue(c);
            n++;
        }
        if (n == 0) return false;
        int rAvg = (int) (rSum / n), gAvg = (int) (gSum / n), bAvg = (int) (bSum / n);
        double lum = 0.299 * rAvg + 0.587 * gAvg + 0.114 * bAvg;
        if (lum < 222) return false;
        long diffSum = 0;
        for (int x = 0; x < w; x += step) {
            int c = bmp.getPixel(x, y);
            int d = Math.max(Math.abs(Color.red(c) - rAvg),
                    Math.max(Math.abs(Color.green(c) - gAvg), Math.abs(Color.blue(c) - bAvg)));
            diffSum += d;
        }
        return (diffSum / (double) n) <= 14.0;
    }

    private static boolean isLightSolidCol(Bitmap bmp, int x, int h) {
        int samples = 48;
        int step = Math.max(1, h / samples);
        long rSum = 0, gSum = 0, bSum = 0, n = 0;
        for (int y = 0; y < h; y += step) {
            int c = bmp.getPixel(x, y);
            rSum += Color.red(c);
            gSum += Color.green(c);
            bSum += Color.blue(c);
            n++;
        }
        if (n == 0) return false;
        int rAvg = (int) (rSum / n), gAvg = (int) (gSum / n), bAvg = (int) (bSum / n);
        double lum = 0.299 * rAvg + 0.587 * gAvg + 0.114 * bAvg;
        if (lum < 222) return false;
        long diffSum = 0;
        for (int y = 0; y < h; y += step) {
            int c = bmp.getPixel(x, y);
            int d = Math.max(Math.abs(Color.red(c) - rAvg),
                    Math.max(Math.abs(Color.green(c) - gAvg), Math.abs(Color.blue(c) - bAvg)));
            diffSum += d;
        }
        return (diffSum / (double) n) <= 14.0;
    }

    /**
     * 采样图片最底部约 12% 的平均主色调，并适度降低饱和度作为底栏背景，
     * 既与画面自然融合，又保证文字可读性。
     */
    private static int extractAdaptiveBarColor(Bitmap bmp) {
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        if (w <= 0 || h <= 0) return Color.parseColor("#FAF9F6");
        int startY = Math.max(0, (int) (h * 0.88f));
        int stepX = Math.max(1, w / 24);
        int stepY = Math.max(1, (h - startY) / 8);
        long rSum = 0, gSum = 0, bSum = 0, count = 0;
        for (int y = startY; y < h; y += stepY) {
            for (int x = 0; x < w; x += stepX) {
                int c = bmp.getPixel(x, y);
                rSum += Color.red(c);
                gSum += Color.green(c);
                bSum += Color.blue(c);
                count++;
            }
        }
        if (count == 0) return Color.parseColor("#FAF9F6");
        int r = (int) (rSum / count);
        int g = (int) (gSum / count);
        int b = (int) (bSum / count);

        float[] hsv = new float[3];
        Color.RGBToHSV(r, g, b, hsv);
        // 降饱和让底栏更柔和克制
        hsv[1] = Math.min(hsv[1], 0.22f);
        if (hsv[2] >= 0.55f) {
            // 偏亮画面：略微提亮到柔和莫兰迪浅底
            hsv[2] = Math.min(0.97f, Math.max(0.88f, hsv[2] * 1.03f));
        } else {
            // 偏暗画面：收束到温润深炭底
            hsv[2] = Math.max(0.14f, Math.min(0.28f, hsv[2] * 0.92f));
        }
        return Color.HSVToColor(hsv);
    }

    /**
     * 生成 1x128 的垂直平滑渐变条，从完全透明过渡到采样出的柔和主色，消除硬切分割线。
     */
    private static Bitmap createGradientScrim(int baseColor) {
        int h = 128;
        Bitmap bmp = Bitmap.createBitmap(1, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        int r = Color.red(baseColor);
        int g = Color.green(baseColor);
        int b = Color.blue(baseColor);
        int[] colors = new int[]{
                Color.argb(0, r, g, b),
                Color.argb(46, r, g, b),
                Color.argb(150, r, g, b),
                Color.argb(232, r, g, b),
                Color.argb(252, r, g, b)
        };
        float[] positions = new float[]{0f, 0.28f, 0.56f, 0.80f, 1f};
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new LinearGradient(0, 0, 0, h, colors, positions, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, 1, h, paint);
        return bmp;
    }

    private static boolean isDarkColor(int color) {
        double lum = (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255.0;
        return lum < 0.55;
    }

    private static CharSequence buildSingleLine(ComicItem item, boolean isDarkBar) {
        String timeText = formatSmartTime(item);
        String body = (item.description != null && !item.description.trim().isEmpty())
                ? item.description.trim()
                : (item.title == null ? "" : item.title.trim());

        long now = System.currentTimeMillis();
        boolean isFresh = item.sortTimeMs > 0 && (now - item.sortTimeMs) >= 0 && (now - item.sortTimeMs) <= FRESH_WINDOW_MS;

        int dotColor = isDarkBar ? Color.parseColor("#FBBF24") : Color.parseColor("#D97706");
        int timeColor = isDarkBar ? Color.parseColor("#A8FFFFFF") : Color.parseColor("#71717A");
        int bodyColor = isDarkBar ? Color.parseColor("#F2FFFFFF") : Color.parseColor("#1C1C1E");

        SpannableStringBuilder sb = new SpannableStringBuilder();
        if (isFresh) {
            int start = sb.length();
            sb.append("• ");
            int end = sb.length();
            sb.setSpan(new AbsoluteSizeSpan(12, true), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new ForegroundColorSpan(dotColor), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if (!timeText.isEmpty()) {
            int start = sb.length();
            sb.append(timeText);
            int end = sb.length();
            // 按用户要求：时间文字稍微加大一点点（11.5sp -> int 12 偏大，用 float? AbsoluteSizeSpan 只接受 int dp/sp，故用 11.5 的近似：时间 11sp，配文 13sp 层次依然分明；或者通过 px 精确控制）
            sb.setSpan(new AbsoluteSizeSpan(11, true), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new ForegroundColorSpan(timeColor), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new TypefaceSpan("sans-serif"), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if (!body.isEmpty()) {
            if (sb.length() > 0) sb.append("  ");
            int start = sb.length();
            sb.append(body);
            int end = sb.length();
            sb.setSpan(new AbsoluteSizeSpan(13, true), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new ForegroundColorSpan(bodyColor), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new TypefaceSpan("sans-serif-medium"), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return sb;
    }

    private static String formatSmartTime(ComicItem item) {
        String iso = (item.recordedAt != null && !item.recordedAt.isEmpty())
                ? item.recordedAt
                : item.createdAt;
        if (iso != null && !iso.isEmpty()) {
            try {
                ZoneId zone = ZoneId.systemDefault();
                Instant instant = OffsetDateTime.parse(iso).toInstant();
                LocalDate itemDate = instant.atZone(zone).toLocalDate();
                LocalDate today = LocalDate.now(zone);
                String hm = instant.atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm"));
                if (itemDate.equals(today)) {
                    return hm;
                } else if (itemDate.equals(today.minusDays(1))) {
                    return "昨天 " + hm;
                } else {
                    return itemDate.format(DateTimeFormatter.ofPattern("M/d"));
                }
            } catch (Exception ignored) {
            }
        }
        if (item.date != null && item.date.length() >= 10) {
            try {
                LocalDate itemDate = LocalDate.parse(item.date.substring(0, 10));
                return itemDate.format(DateTimeFormatter.ofPattern("M/d"));
            } catch (Exception ignored) {
            }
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
