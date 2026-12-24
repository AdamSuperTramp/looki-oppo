package com.adam.lookiwidget;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class LookiApiClient {
    public static class RemoteComic {
        public final String key;
        public final String journalId;
        public final int mediaIndex;
        public final int mediaTotal;
        public final String type;
        public final String title;
        public final String description;
        public final String date;
        public final String recordedAt;
        public final String createdAt;
        public final long sortTimeMs;
        public final String temporaryUrl;

        public RemoteComic(
                String key,
                String journalId,
                int mediaIndex,
                int mediaTotal,
                String type,
                String title,
                String description,
                String date,
                String recordedAt,
                String createdAt,
                long sortTimeMs,
                String temporaryUrl
        ) {
            this.key = key;
            this.journalId = journalId;
            this.mediaIndex = mediaIndex;
            this.mediaTotal = mediaTotal;
            this.type = type;
            this.title = title;
            this.description = description;
            this.date = date;
            this.recordedAt = recordedAt;
            this.createdAt = createdAt;
            this.sortTimeMs = sortTimeMs;
            this.temporaryUrl = temporaryUrl;
        }
    }

    public static String testConnection(String baseUrl, String apiKey) throws IOException {
        JSONObject root = getJson(baseUrl + "/me", apiKey);
        JSONObject data = root.optJSONObject("data");
        JSONObject user = data == null ? null : data.optJSONObject("user");
        if (user == null) return "已连接";
        String first = user.optString("first_name", "").trim();
        String last = user.optString("last_name", "").trim();
        String name = (first + " " + last).trim();
        String tz = user.optString("tz", "");
        if (name.isEmpty()) return "已连接";
        return tz.isEmpty() ? name : (name + " (" + tz + ")");
    }

    public static List<RemoteComic> fetchRecentComics(
            String baseUrl,
            String apiKey,
            int maxDays,
            Set<String> allowedTypes
    ) throws IOException {
        int clampedDays = Math.max(1, Math.min(31, maxDays));
        JSONObject root = getJson(baseUrl + "/journals?max_days=" + clampedDays, apiKey);
        JSONObject data = root.optJSONObject("data");
        JSONArray groups = data == null ? null : data.optJSONArray("items");
        List<RemoteComic> result = new ArrayList<>();
        if (groups == null) return result;

        for (int g = 0; g < groups.length(); g++) {
            JSONObject group = groups.optJSONObject(g);
            if (group == null) continue;
            String groupDate = group.optString("date", group.optString("start_date", ""));
            JSONArray journals = group.optJSONArray("journals");
            if (journals == null) continue;

            for (int i = 0; i < journals.length(); i++) {
                JSONObject item = journals.optJSONObject(i);
                if (item == null) continue;
                String type = item.optString("type", "");
                if (!allowedTypes.contains(type)) continue;

                JSONArray mediaItems = item.optJSONArray("media_items");
                if (mediaItems == null || mediaItems.length() == 0) continue;

                String journalId = item.optString("id", "");
                if (journalId.isEmpty()) continue;

                String title = item.optString("title", "").trim();
                String description = item.optString("description", "").trim();
                String date = item.optString("date", groupDate);
                String recordedAt = item.optString("recorded_at", "");
                String createdAt = item.optString("created_at", "");
                long sortTimeMs = parseIsoTime(createdAt, recordedAt);

                List<String> imageUrls = new ArrayList<>();
                for (int m = 0; m < mediaItems.length(); m++) {
                    JSONObject media = mediaItems.optJSONObject(m);
                    if (media == null) continue;
                    JSONObject source = media.optJSONObject("source");
                    if (source == null) continue;
                    String mediaType = source.optString("media_type", "");
                    String url = source.optString("temporary_url", "").trim();
                    if ("IMAGE".equalsIgnoreCase(mediaType) && url.startsWith("https://")) {
                        imageUrls.add(url);
                    }
                }

                int total = imageUrls.size();
                for (int m = 0; m < total; m++) {
                    String key = journalId + "_" + m;
                    result.add(new RemoteComic(
                            key,
                            journalId,
                            m,
                            total,
                            type,
                            title,
                            description,
                            date,
                            recordedAt,
                            createdAt,
                            sortTimeMs,
                            imageUrls.get(m)
                    ));
                }
            }
        }
        return result;
    }

    public static void downloadToFile(String httpsUrl, File target) throws IOException {
        URL url = new URL(httpsUrl);
        if (!"https".equalsIgnoreCase(url.getProtocol())) {
            throw new IOException("仅允许 HTTPS 下载");
        }
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestMethod("GET");
        conn.setInstanceFollowRedirects(true);
        try {
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new IOException("图片下载失败 HTTP " + code);
            }
            File tmp = new File(target.getParentFile(), target.getName() + ".tmp");
            try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(tmp)) {
                byte[] buf = new byte[8192];
                int n;
                long total = 0;
                while ((n = in.read(buf)) != -1) {
                    out.write(buf, 0, n);
                    total += n;
                    if (total > 20L * 1024L * 1024L) {
                        throw new IOException("图片体积超出限制");
                    }
                }
            }
            if (target.exists()) {
                //noinspection ResultOfMethodCallIgnored
                target.delete();
            }
            if (!tmp.renameTo(target)) {
                throw new IOException("保存图片失败");
            }
        } finally {
            conn.disconnect();
        }
    }

    private static JSONObject getJson(String urlStr, String apiKey) throws IOException {
        URL url = new URL(urlStr);
        if (!"https".equalsIgnoreCase(url.getProtocol())) {
            throw new IOException("API 地址必须使用 HTTPS");
        }
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(20000);
        conn.setRequestMethod("GET");
        // 带 API Key 请求禁止自动重定向，避免凭据泄露到其他域
        conn.setInstanceFollowRedirects(false);
        conn.setRequestProperty("X-API-Key", apiKey);
        conn.setRequestProperty("Accept", "application/json");
        try {
            int code = conn.getResponseCode();
            InputStream stream = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
            String body = stream == null ? "" : readAll(stream);
            if (code == 429) throw new IOException("请求过于频繁 (HTTP 429)");
            if (code < 200 || code >= 300) throw new IOException("HTTP " + code);
            JSONObject obj = new JSONObject(body);
            if (obj.has("code") && obj.optInt("code", 0) != 0) {
                throw new IOException("业务错误 " + obj.optInt("code"));
            }
            return obj;
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("解析响应失败: " + e.getMessage(), e);
        } finally {
            conn.disconnect();
        }
    }

    private static String readAll(InputStream in) throws IOException {
        try (InputStream s = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = s.read(buf)) != -1) out.write(buf, 0, n);
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    private static long parseIsoTime(String createdAt, String recordedAt) {
        for (String candidate : new String[]{createdAt, recordedAt}) {
            if (candidate == null || candidate.isEmpty()) continue;
            try {
                return OffsetDateTime.parse(candidate).toInstant().toEpochMilli();
            } catch (Exception ignored) {
            }
        }
        return System.currentTimeMillis();
    }
}
