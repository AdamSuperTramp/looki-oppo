package com.adam.lookiwidget;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class ComicStore {
    private static final String PREFS = "looki_widget_prefs";
    private static final String KEY_BASE_URL = "base_url";
    private static final String KEY_API_KEY = "api_key";
    private static final String KEY_INTERVAL_MIN = "interval_min";
    private static final String KEY_TYPE_DIARY = "type_diary";
    private static final String KEY_TYPE_COMIC = "type_comic";
    private static final String KEY_TYPE_PLOG = "type_plog";
    private static final String KEY_AUTO_ALBUM = "auto_album";
    private static final String KEY_LAST_SYNC_MS = "last_sync_ms";
    private static final String KEY_LAST_STATUS = "last_status";
    private static final String KEY_SEEN_KEYS = "seen_keys";

    public static final String DEFAULT_BASE_URL = "https://open.looki.tech/api/v1";
    public static final String ALBUM_NAME = "Looki漫画";

    private final Context context;
    private final SharedPreferences prefs;

    public ComicStore(Context context) {
        this.context = context.getApplicationContext();
        this.prefs = this.context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public String getBaseUrl() {
        String raw = prefs.getString(KEY_BASE_URL, DEFAULT_BASE_URL);
        if (raw == null || raw.trim().isEmpty()) return DEFAULT_BASE_URL;
        return raw.trim().replaceAll("/+$", "");
    }

    public String getApiKey() {
        String raw = prefs.getString(KEY_API_KEY, "");
        return raw == null ? "" : raw.trim();
    }

    public boolean hasApiKey() {
        return !getApiKey().isEmpty();
    }

    public void setCredentials(String baseUrl, String apiKey) {
        String normalized = (baseUrl == null || baseUrl.trim().isEmpty())
                ? DEFAULT_BASE_URL
                : baseUrl.trim().replaceAll("/+$", "");
        prefs.edit()
                .putString(KEY_BASE_URL, normalized)
                .putString(KEY_API_KEY, apiKey == null ? "" : apiKey.trim())
                .apply();
    }

    public int getIntervalMinutes() {
        int val = prefs.getInt(KEY_INTERVAL_MIN, 20);
        return Math.max(15, Math.min(180, val));
    }

    public void setIntervalMinutes(int minutes) {
        prefs.edit().putInt(KEY_INTERVAL_MIN, Math.max(15, Math.min(180, minutes))).apply();
    }

    public boolean isIncludeDiary() {
        return prefs.getBoolean(KEY_TYPE_DIARY, true);
    }

    public boolean isIncludeComicPage() {
        return prefs.getBoolean(KEY_TYPE_COMIC, true);
    }

    public boolean isIncludePlog() {
        return prefs.getBoolean(KEY_TYPE_PLOG, true);
    }

    public void setTypeFilters(boolean diary, boolean comicPage, boolean plog) {
        prefs.edit()
                .putBoolean(KEY_TYPE_DIARY, diary)
                .putBoolean(KEY_TYPE_COMIC, comicPage)
                .putBoolean(KEY_TYPE_PLOG, plog)
                .apply();
    }

    public boolean isAutoSaveToAlbum() {
        return prefs.getBoolean(KEY_AUTO_ALBUM, false);
    }

    public void setAutoSaveToAlbum(boolean enabled) {
        prefs.edit().putBoolean(KEY_AUTO_ALBUM, enabled).apply();
    }

    public long getLastSyncMs() {
        return prefs.getLong(KEY_LAST_SYNC_MS, 0L);
    }

    public String getLastStatus() {
        return prefs.getString(KEY_LAST_STATUS, "尚未同步");
    }

    public void setSyncStatus(long timeMs, String status) {
        prefs.edit()
                .putLong(KEY_LAST_SYNC_MS, timeMs)
                .putString(KEY_LAST_STATUS, status)
                .apply();
    }

    public Set<String> getAllowedTypes() {
        Set<String> types = new HashSet<>();
        if (isIncludeDiary()) types.add("DIARY");
        if (isIncludeComicPage()) types.add("COMIC_PAGE");
        if (isIncludePlog()) types.add("PLOG");
        return types;
    }

    public synchronized boolean isSeen(String key) {
        Set<String> seen = prefs.getStringSet(KEY_SEEN_KEYS, Collections.emptySet());
        return seen.contains(key);
    }

    public synchronized void markSeen(String key) {
        Set<String> seen = new HashSet<>(prefs.getStringSet(KEY_SEEN_KEYS, Collections.emptySet()));
        seen.add(key);
        prefs.edit().putStringSet(KEY_SEEN_KEYS, seen).apply();
    }

    public File getComicDir() {
        File dir = new File(context.getFilesDir(), "comics");
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    public File getImageFileForKey(String key) {
        String safe = key.replaceAll("[^a-zA-Z0-9_-]", "_");
        return new File(getComicDir(), safe + ".jpg");
    }

    private File getIndexFile() {
        return new File(context.getFilesDir(), "comics_index.json");
    }

    public synchronized List<ComicItem> loadItems() {
        File file = getIndexFile();
        if (!file.exists()) return new ArrayList<>();
        try (FileInputStream in = new FileInputStream(file)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            JSONArray arr = new JSONArray(out.toString(StandardCharsets.UTF_8.name()));
            List<ComicItem> items = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                ComicItem item = ComicItem.fromJson(o);
                if (!item.key.isEmpty() && !item.localPath.isEmpty()) {
                    items.add(item);
                }
            }
            sortDescending(items);
            return items;
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    public synchronized ComicItem getLatestItem() {
        List<ComicItem> items = loadItems();
        for (ComicItem item : items) {
            if (new File(item.localPath).exists()) {
                return item;
            }
        }
        return null;
    }

    /**
     * 阅后即焚：索引仅保留最新 1 条，并删除私有缓存目录中的所有其他旧图片。
     */
    public synchronized void replaceWithSingle(ComicItem latest) {
        if (latest == null) return;
        File keep = new File(latest.localPath);
        File[] files = getComicDir().listFiles();
        if (files != null) {
            for (File f : files) {
                if (!f.getAbsolutePath().equals(keep.getAbsolutePath())) {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
            }
        }
        List<ComicItem> onlyOne = new ArrayList<>();
        onlyOne.add(latest);
        saveItems(onlyOne);
    }

    public synchronized void upsertItems(List<ComicItem> incoming) {
        if (incoming.isEmpty()) return;
        List<ComicItem> existing = loadItems();
        List<ComicItem> merged = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        for (ComicItem item : incoming) {
            if (keys.add(item.key)) merged.add(item);
        }
        for (ComicItem item : existing) {
            if (keys.add(item.key)) merged.add(item);
        }
        sortDescending(merged);
        // 私有缓存索引保留最近 200 条（相册中不受此限制，永久保留）
        if (merged.size() > 200) {
            for (int i = 200; i < merged.size(); i++) {
                File old = new File(merged.get(i).localPath);
                if (old.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    old.delete();
                }
            }
            merged = new ArrayList<>(merged.subList(0, 200));
        }
        saveItems(merged);
    }

    private void saveItems(List<ComicItem> items) {
        try {
            JSONArray arr = new JSONArray();
            for (ComicItem item : items) {
                arr.put(item.toJson());
            }
            File tmp = new File(context.getFilesDir(), "comics_index.json.tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(arr.toString().getBytes(StandardCharsets.UTF_8));
            }
            //noinspection ResultOfMethodCallIgnored
            tmp.renameTo(getIndexFile());
        } catch (Exception ignored) {
        }
    }

    private void sortDescending(List<ComicItem> items) {
        Collections.sort(items, new Comparator<ComicItem>() {
            @Override
            public int compare(ComicItem a, ComicItem b) {
                int c = Long.compare(b.sortTimeMs, a.sortTimeMs);
                if (c != 0) return c;
                int j = b.journalId.compareTo(a.journalId);
                if (j != 0) return j;
                return Integer.compare(a.mediaIndex, b.mediaIndex);
            }
        });
    }
}
