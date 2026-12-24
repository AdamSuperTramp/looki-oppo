package com.adam.lookiwidget;

import android.content.Context;

import java.io.File;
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

            if (remoteList.isEmpty()) {
                store.setSyncStatus(now, "暂无新漫画");
                ComicWidgetProvider.updateAll(context);
                return new SyncResult(true, 0, "暂无新漫画");
            }

            // 按时间倒序排列，只取最新 1 张（阅后即焚）
            Collections.sort(remoteList, new Comparator<LookiApiClient.RemoteComic>() {
                @Override
                public int compare(LookiApiClient.RemoteComic a, LookiApiClient.RemoteComic b) {
                    int c = Long.compare(b.sortTimeMs, a.sortTimeMs);
                    if (c != 0) return c;
                    int j = b.journalId.compareTo(a.journalId);
                    if (j != 0) return j;
                    return Integer.compare(a.mediaIndex, b.mediaIndex);
                }
            });

            // 将更早的条目记入已读 ID，避免以后重复拉取
            for (int i = 1; i < remoteList.size(); i++) {
                store.markSeen(remoteList.get(i).key);
            }

            LookiApiClient.RemoteComic newest = remoteList.get(0);
            File target = store.getImageFileForKey(newest.key);
            ComicItem current = store.getLatestItem();
            if (current != null && newest.key.equals(current.key) && target.exists()) {
                // 顺手清理可能残留的旧缓存文件
                store.replaceWithSingle(current);
                store.setSyncStatus(now, "已是最新");
                ComicWidgetProvider.updateAll(context);
                return new SyncResult(true, 0, "已是最新");
            }

            LookiApiClient.downloadToFile(newest.temporaryUrl, target);
            String albumUri = null;
            if (store.isAutoSaveToAlbum()) {
                albumUri = AlbumSaver.saveToLookiAlbum(context, target, newest);
            }
            store.markSeen(newest.key);

            ComicItem item = new ComicItem(
                    newest.key,
                    newest.journalId,
                    newest.mediaIndex,
                    newest.mediaTotal,
                    newest.type,
                    newest.title,
                    newest.description,
                    newest.date,
                    newest.recordedAt,
                    newest.createdAt,
                    newest.sortTimeMs,
                    target.getAbsolutePath(),
                    albumUri != null,
                    albumUri
            );
            // 仅保留最新这一张，立刻删掉前一张私有缓存
            store.replaceWithSingle(item);

            String msg = "已更新最新 1 张";
            store.setSyncStatus(now, msg);
            ComicWidgetProvider.updateAll(context);
            return new SyncResult(true, 1, msg);
        } catch (Exception e) {
            String msg = "同步失败：" + (e.getMessage() == null ? "网络异常" : e.getMessage());
            store.setSyncStatus(now, msg);
            return new SyncResult(false, 0, msg);
        }
    }
}
