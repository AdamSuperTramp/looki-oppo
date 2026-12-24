package com.adam.lookiwidget;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.util.Locale;

public class AlbumSaver {
    public static String saveToLookiAlbum(Context context, File imageFile, LookiApiClient.RemoteComic comic) {
        if (!imageFile.exists()) return null;
        String displayName = buildFileName(comic);
        ContentResolver resolver = context.getContentResolver();
        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME, displayName);
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        values.put(
                MediaStore.Images.Media.RELATIVE_PATH,
                Environment.DIRECTORY_PICTURES + "/" + ComicStore.ALBUM_NAME
        );
        values.put(MediaStore.Images.Media.IS_PENDING, 1);

        Uri uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
        if (uri == null) return null;

        try (FileInputStream in = new FileInputStream(imageFile);
             OutputStream out = resolver.openOutputStream(uri)) {
            if (out == null) {
                resolver.delete(uri, null, null);
                return null;
            }
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            out.flush();
        } catch (Exception e) {
            resolver.delete(uri, null, null);
            return null;
        }

        ContentValues done = new ContentValues();
        done.put(MediaStore.Images.Media.IS_PENDING, 0);
        resolver.update(uri, done, null, null);
        return uri.toString();
    }

    public static String saveLocalItemToAlbum(Context context, ComicItem item) {
        File imageFile = new File(item.localPath);
        LookiApiClient.RemoteComic rc = new LookiApiClient.RemoteComic(
                item.key,
                item.journalId,
                item.mediaIndex,
                item.mediaTotal,
                item.type,
                item.title,
                item.description,
                item.date,
                item.recordedAt,
                item.createdAt,
                item.sortTimeMs,
                ""
        );
        return saveToLookiAlbum(context, imageFile, rc);
    }

    private static String buildFileName(LookiApiClient.RemoteComic comic) {
        String datePart = comic.date == null || comic.date.isEmpty() ? "unknown" : comic.date;
        String timePart = "0000";
        if (comic.createdAt != null && comic.createdAt.length() >= 16) {
            int t = comic.createdAt.indexOf('T');
            if (t >= 0 && comic.createdAt.length() >= t + 6) {
                timePart = comic.createdAt.substring(t + 1, t + 3) + comic.createdAt.substring(t + 4, t + 6);
            }
        }
        String rawTitle = comic.title == null ? "" : comic.title.trim();
        String safeTitle = rawTitle.replaceAll("[\\\\/:*?\"<>|\\s]+", "_");
        if (safeTitle.length() > 24) safeTitle = safeTitle.substring(0, 24);
        String suffix = comic.mediaTotal > 1
                ? String.format(Locale.US, "_%02d", comic.mediaIndex + 1)
                : "";
        String core = safeTitle.isEmpty() ? comic.type : (comic.type + "_" + safeTitle);
        return datePart + "_" + timePart + "_" + core + suffix + ".jpg";
    }
}
