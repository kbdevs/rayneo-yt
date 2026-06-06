package com.kb.rayneotube;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;

final class ThumbnailLoader {
    private final ExecutorService executor;
    private final Handler mainHandler;
    private final LruCache<String, Bitmap> cache = new LruCache<>(24);

    ThumbnailLoader(ExecutorService executor, Handler mainHandler) {
        this.executor = executor;
        this.mainHandler = mainHandler;
    }

    void load(String url, ImageView target) {
        if (url == null || url.isEmpty()) {
            target.setImageDrawable(null);
            return;
        }

        target.setTag(url);
        Bitmap cached = cache.get(url);
        if (cached != null) {
            target.setImageBitmap(cached);
            return;
        }

        target.setImageDrawable(null);
        executor.execute(() -> {
            Bitmap bitmap = null;
            try {
                bitmap = fetch(url);
            } catch (IOException ignored) {
                // Missing thumbnails should not block video selection.
            }

            Bitmap finalBitmap = bitmap;
            if (finalBitmap != null) {
                cache.put(url, finalBitmap);
            }

            mainHandler.post(() -> {
                Object tag = target.getTag();
                if (url.equals(tag) && finalBitmap != null) {
                    target.setImageBitmap(finalBitmap);
                }
            });
        });
    }

    private static Bitmap fetch(String url) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(8_000);
        connection.setReadTimeout(8_000);
        connection.setRequestProperty("Accept", "image/*");
        try (InputStream stream = connection.getInputStream()) {
            return BitmapFactory.decodeStream(stream);
        } finally {
            connection.disconnect();
        }
    }
}
