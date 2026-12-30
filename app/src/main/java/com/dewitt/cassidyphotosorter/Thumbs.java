package com.dewitt.cassidyphotosorter;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.util.Size;
import android.widget.ImageView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Async thumbnails via MediaStore.loadThumbnail (system-downsampled,
 * so full-size images never enter memory). Small LRU cache; a tag
 * check stops a recycled cell from showing the wrong photo.
 */
final class Thumbs {

    private Thumbs() {
    }

    private static final ExecutorService POOL = Executors.newFixedThreadPool(4);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> CACHE;

    static {
        int maxKb = (int) (Runtime.getRuntime().maxMemory() / 1024);
        CACHE = new LruCache<String, Bitmap>(Math.max(4096, maxKb / 8)) {
            @Override
            protected int sizeOf(String key, Bitmap value) {
                return value.getByteCount() / 1024;
            }
        };
    }

    static void load(Context ctx, ImageView view, Library.Photo photo, int px) {
        final String key = photo.id + "_" + px;
        view.setTag(key);
        Bitmap cached = CACHE.get(key);
        if (cached != null) {
            view.setImageBitmap(cached);
            return;
        }
        view.setImageBitmap(null);
        view.setBackgroundColor(0xFF16222F);
        final Context app = ctx.getApplicationContext();
        POOL.execute(() -> {
            Bitmap bmp = null;
            try {
                bmp = app.getContentResolver().loadThumbnail(
                        photo.uri(), new Size(px, px), null);
            } catch (Exception ignored) {
                // Unreadable/odd format: leave the dark placeholder.
            }
            if (bmp != null) CACHE.put(key, bmp);
            final Bitmap result = bmp;
            MAIN.post(() -> {
                if (key.equals(view.getTag()) && result != null) {
                    view.setImageBitmap(result);
                }
            });
        });
    }
}
