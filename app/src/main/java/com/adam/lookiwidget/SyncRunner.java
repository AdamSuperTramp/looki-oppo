package com.adam.lookiwidget;

import android.content.Context;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

public class SyncRunner {
    public static class SyncResult {
        public final boolean ok;
        public final int addedCount;
        public final String message;

        public SyncResult(boolean ok, int addedCount, String message) {
            this.ok = ok;
            this.addedCount = addedCount;
            this.message = message;
        }
    }

    public static synchronized SyncResult sync(Context context, int maxDays) {
        ComicStore store = new ComicStore(context);
        long now = System.currentTimeMillis();
        if (!store.hasApiKey()) {
            store.setSyncStatus(now, "未配置 API Key");
            ComicWidgetProvider.updateAll(context);
            return new SyncResult(false, 0, "未配置 API Key");
        }

        Set<String> allowedTypes = store.getAllowedTypes();
        if (allowedTypes.isEmpty()) {
            store.setSyncStatus(now, "未勾选任何漫画类型");
            return new SyncResult(true, 0, "未勾选任何漫画类型");
        }

        try {
            List<LookiApiClient.RemoteComic> remoteList = LookiApiClient.fetchRecentComics(
                    store.getBaseUrl(),
                    store.getApiKey(),
                    maxDays,
                    allowedTypes
            );

            // 按时间正序下载写入，确保相册文件生成顺序自然
            Collections.sort(remoteList, new Comparator<LookiApiClient.RemoteComic>() {
                @Override
                public int compare(LookiApiClient.RemoteComic a, LookiApiClient.RemoteComic b) {
                    int c = Long.compare(a.sortTimeMs, b.sortTimeMs);
                    if (c != 0) return c;
                    return Integer.compare(a.mediaIndex, b.mediaIndex);
                }
            });

            List<ComicItem> newItems = new ArrayList<>();
            boolean autoAlbum = store.isAutoSaveToAlbum();
            for (LookiApiClient.RemoteComic rc : remoteList) {
                File target = store.getImageFileForKey(rc.key);
                if (store.isSeen(rc.key) && target.exists()) {
                    continue;
                }
                LookiApiClient.downloadToFile(rc.temporaryUrl, target);
                String albumUri = null;
                if (autoAlbum) {
                    albumUri = AlbumSaver.saveToLookiAlbum(context, target, rc);
                }
                store.markSeen(rc.key);
                newItems.add(new ComicItem(
                        rc.key,
                        rc.journalId,
                        rc.mediaIndex,
                        rc.mediaTotal,
                        rc.type,
                        rc.title,
                        rc.description,
                        rc.date,
                        rc.recordedAt,
                        rc.createdAt,
                        rc.sortTimeMs,
                        target.getAbsolutePath(),
                        albumUri != null,
                        albumUri
                ));
            }

            if (!newItems.isEmpty()) {
                store.upsertItems(newItems);
            }

            String msg = newItems.isEmpty()
                    ? "已是最新（检查 " + remoteList.size() + " 张）"
                    : "新增 " + newItems.size() + " 张漫画";
            store.setSyncStatus(now, msg);
            ComicWidgetProvider.updateAll(context);
            return new SyncResult(true, newItems.size(), msg);
        } catch (Exception e) {
            String msg = "同步失败：" + (e.getMessage() == null ? "网络异常" : e.getMessage());
            store.setSyncStatus(now, msg);
            return new SyncResult(false, 0, msg);
        }
    }
}
