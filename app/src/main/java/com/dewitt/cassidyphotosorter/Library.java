package com.dewitt.cassidyphotosorter;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.content.IntentSender;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The photo library, read from MediaStore (metadata only — no image
 * bytes are loaded during the scan, so a 10k+ library stays light).
 * Everything is on-device; there is no network code in this app.
 */
final class Library {

    private Library() {
    }

    static final class Photo {
        final long id;
        final String name;
        final long size;
        final int width;
        final int height;
        final long takenMs;
        final long addedSec;
        final String relPath;
        final String bucket;

        Photo(long id, String name, long size, int width, int height,
              long takenMs, long addedSec, String relPath, String bucket) {
            this.id = id;
            this.name = name == null ? "(no name)" : name;
            this.size = size;
            this.width = width;
            this.height = height;
            this.takenMs = takenMs;
            this.addedSec = addedSec;
            this.relPath = relPath == null ? "" : relPath;
            this.bucket = bucket == null ? "" : bucket;
        }

        Uri uri() {
            return ContentUris.withAppendedId(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id);
        }

        long dateMs() {
            return takenMs > 0 ? takenMs : addedSec * 1000L;
        }
    }

    interface Progress {
        void onProgress(int scanned);
    }

    // Shared state (one library per process; activities read from here).
    static List<Photo> all = new ArrayList<>();
    static boolean scanned = false;
    static boolean dirty = false; // set after a trash move; UI rebuilds

    static List<Photo> screenshots = new ArrayList<>();
    static List<Photo> camera = new ArrayList<>();
    static List<Photo> downloads = new ArrayList<>();
    static List<Photo> biggest = new ArrayList<>();
    static List<List<Photo>> dupGroups = new ArrayList<>();
    static LinkedHashMap<String, List<Photo>> months = new LinkedHashMap<>();
    static long totalBytes = 0;
    static long dupWastedBytes = 0;
    static int dupExtraCount = 0;

    static final String BUCKET_SCREENSHOTS = "screenshots";
    static final String BUCKET_CAMERA = "camera";
    static final String BUCKET_DOWNLOADS = "downloads";
    static final String BUCKET_BIGGEST = "biggest";
    static final String BUCKET_ALL = "all";

    /**
     * Full MediaStore scan. Call on a background thread. Projection
     * only (id/name/size/dimensions/dates/path) — thumbnails load
     * later, per visible cell, downsampled by the system.
     */
    static void scan(Context ctx, Progress progress) {
        String[] projection = {
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.SIZE,
                MediaStore.Images.Media.WIDTH,
                MediaStore.Images.Media.HEIGHT,
                MediaStore.Images.Media.DATE_TAKEN,
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.RELATIVE_PATH,
                MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
        };
        List<Photo> out = new ArrayList<>();
        ContentResolver resolver = ctx.getContentResolver();
        try (Cursor c = resolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection, null, null,
                MediaStore.Images.Media.DATE_TAKEN + " DESC")) {
            if (c != null) {
                int iId = c.getColumnIndexOrThrow(projection[0]);
                int iName = c.getColumnIndexOrThrow(projection[1]);
                int iSize = c.getColumnIndexOrThrow(projection[2]);
                int iW = c.getColumnIndexOrThrow(projection[3]);
                int iH = c.getColumnIndexOrThrow(projection[4]);
                int iTaken = c.getColumnIndexOrThrow(projection[5]);
                int iAdded = c.getColumnIndexOrThrow(projection[6]);
                int iPath = c.getColumnIndexOrThrow(projection[7]);
                int iBucket = c.getColumnIndexOrThrow(projection[8]);
                while (c.moveToNext()) {
                    out.add(new Photo(
                            c.getLong(iId), c.getString(iName),
                            c.getLong(iSize), c.getInt(iW), c.getInt(iH),
                            c.getLong(iTaken), c.getLong(iAdded),
                            c.getString(iPath), c.getString(iBucket)));
                    if (progress != null && out.size() % 1000 == 0) {
                        progress.onProgress(out.size());
                    }
                }
            }
        }
        // Newest first by real date (DATE_TAKEN can be 0 for saves).
        Collections.sort(out, (a, b) -> Long.compare(b.dateMs(), a.dateMs()));
        all = out;
        scanned = true;
        dirty = false;
        rebuild();
    }

    /** Recompute every bucket/month/duplicate group from {@link #all}. */
    static synchronized void rebuild() {
        screenshots = new ArrayList<>();
        camera = new ArrayList<>();
        downloads = new ArrayList<>();
        months = new LinkedHashMap<>();
        totalBytes = 0;

        Map<String, List<Photo>> byKey = new HashMap<>();
        for (Photo p : all) {
            totalBytes += Math.max(0, p.size);
            String hay = (p.relPath + " " + p.bucket + " " + p.name)
                    .toLowerCase(Locale.US);
            if (hay.contains("screenshot")) {
                screenshots.add(p);
            } else if (hay.contains("whatsapp") || hay.contains("download")) {
                downloads.add(p);
            } else if (p.relPath.toLowerCase(Locale.US).contains("dcim")
                    || p.bucket.equalsIgnoreCase("Camera")) {
                camera.add(p);
            }
            long ms = p.dateMs();
            String key = ms > 0 ? Fmt.monthKey(ms) : "0000-00";
            List<Photo> month = months.get(key);
            if (month == null) {
                month = new ArrayList<>();
                months.put(key, month);
            }
            month.add(p);
            if (p.size > 0 && p.width > 0 && p.height > 0) {
                String dupKey = p.size + "x" + p.width + "x" + p.height;
                List<Photo> group = byKey.get(dupKey);
                if (group == null) {
                    group = new ArrayList<>();
                    byKey.put(dupKey, group);
                }
                group.add(p);
            }
        }

        // Months newest first ("0000-00" unknown-date bucket last).
        List<String> keys = new ArrayList<>(months.keySet());
        Collections.sort(keys, Comparator.reverseOrder());
        LinkedHashMap<String, List<Photo>> sorted = new LinkedHashMap<>();
        for (String k : keys) sorted.put(k, months.get(k));
        months = sorted;

        List<Photo> bySize = new ArrayList<>(all);
        Collections.sort(bySize, (a, b) -> Long.compare(b.size, a.size));
        biggest = new ArrayList<>(bySize.subList(0, Math.min(100, bySize.size())));

        dupGroups = new ArrayList<>();
        dupWastedBytes = 0;
        dupExtraCount = 0;
        for (List<Photo> group : byKey.values()) {
            if (group.size() > 1) {
                // Oldest first inside the group (the keeper).
                Collections.sort(group,
                        (a, b) -> Long.compare(a.dateMs(), b.dateMs()));
                dupGroups.add(group);
                dupExtraCount += group.size() - 1;
                dupWastedBytes += group.get(0).size * (group.size() - 1);
            }
        }
        // Biggest waste first.
        Collections.sort(dupGroups, (a, b) -> Long.compare(
                b.get(0).size * (b.size() - 1),
                a.get(0).size * (a.size() - 1)));
    }

    static List<Photo> bucket(String key) {
        if (BUCKET_SCREENSHOTS.equals(key)) return screenshots;
        if (BUCKET_CAMERA.equals(key)) return camera;
        if (BUCKET_DOWNLOADS.equals(key)) return downloads;
        if (BUCKET_BIGGEST.equals(key)) return biggest;
        if (key != null && key.startsWith("month:")) {
            List<Photo> m = months.get(key.substring(6));
            return m == null ? new ArrayList<>() : m;
        }
        return all;
    }

    static long bytesOf(List<Photo> photos) {
        long sum = 0;
        for (Photo p : photos) sum += Math.max(0, p.size);
        return sum;
    }

    static Photo byId(long id) {
        for (Photo p : all) if (p.id == id) return p;
        return null;
    }

    /** Drop trashed photos from local state and rebuild every view. */
    static synchronized void removeIds(Set<Long> ids) {
        List<Photo> kept = new ArrayList<>(all.size());
        for (Photo p : all) if (!ids.contains(p.id)) kept.add(p);
        all = kept;
        rebuild();
        dirty = true;
    }

    /**
     * Ask Android to move photos to the system trash. This ALWAYS
     * shows Android's own confirmation dialog — the app cannot move
     * or delete anything silently. Trashed items stay recoverable
     * for 30 days. Result arrives in onActivityResult(requestCode).
     */
    static void requestTrash(Activity activity, List<Photo> photos,
                             int requestCode) {
        List<Uri> uris = new ArrayList<>(photos.size());
        for (Photo p : photos) uris.add(p.uri());
        PendingIntent pending = MediaStore.createTrashRequest(
                activity.getContentResolver(), uris, true);
        try {
            activity.startIntentSenderForResult(
                    pending.getIntentSender(), requestCode,
                    null, 0, 0, 0);
        } catch (IntentSender.SendIntentException e) {
            Ui.toast(activity,
                    "Android couldn't open the trash dialog. Nothing was moved.");
        }
    }

    static Set<Long> idsOf(List<Photo> photos) {
        Set<Long> ids = new HashSet<>();
        for (Photo p : photos) ids.add(p.id);
        return ids;
    }
}
