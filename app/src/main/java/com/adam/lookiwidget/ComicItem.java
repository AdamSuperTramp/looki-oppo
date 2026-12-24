package com.adam.lookiwidget;

import org.json.JSONException;
import org.json.JSONObject;

public class ComicItem {
    public final String key;          // journalId + "_" + mediaIndex
    public final String journalId;
    public final int mediaIndex;
    public final int mediaTotal;
    public final String type;         // DIARY | COMIC_PAGE | PLOG
    public final String title;
    public final String description;
    public final String date;
    public final String recordedAt;
    public final String createdAt;
    public final long sortTimeMs;
    public final String localPath;    // 私有缓存文件绝对路径
    public final boolean savedToAlbum;
    public final String albumUri;

    public ComicItem(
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
            String localPath,
            boolean savedToAlbum,
            String albumUri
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
        this.localPath = localPath;
        this.savedToAlbum = savedToAlbum;
        this.albumUri = albumUri;
    }

    public String typeLabel() {
        if ("COMIC_PAGE".equals(type)) return "综合";
        if ("PLOG".equals(type)) return "PLOG";
        return "日记";
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("key", key);
        o.put("journalId", journalId);
        o.put("mediaIndex", mediaIndex);
        o.put("mediaTotal", mediaTotal);
        o.put("type", type);
        o.put("title", title);
        o.put("description", description);
        o.put("date", date);
        o.put("recordedAt", recordedAt);
        o.put("createdAt", createdAt);
        o.put("sortTimeMs", sortTimeMs);
        o.put("localPath", localPath);
        o.put("savedToAlbum", savedToAlbum);
        o.put("albumUri", albumUri == null ? "" : albumUri);
        return o;
    }

    public static ComicItem fromJson(JSONObject o) {
        return new ComicItem(
                o.optString("key"),
                o.optString("journalId"),
                o.optInt("mediaIndex", 0),
                o.optInt("mediaTotal", 1),
                o.optString("type", "DIARY"),
                o.optString("title", ""),
                o.optString("description", ""),
                o.optString("date", ""),
                o.optString("recordedAt", ""),
                o.optString("createdAt", ""),
                o.optLong("sortTimeMs", 0L),
                o.optString("localPath", ""),
                o.optBoolean("savedToAlbum", false),
                o.optString("albumUri", "")
        );
    }
}
