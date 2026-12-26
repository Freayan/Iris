/*
 * Copyright (C) 2026 Iris Keyboard Project
 * Licensed under the Apache License, Version 2.0
 */
package nabu.iris.keyboard.latin;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Movie;
import android.graphics.Outline;
import android.os.Build;
import android.os.SystemClock;
import android.util.LruCache;
import android.view.View;
import android.view.ViewOutlineProvider;

import java.io.FileInputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** One animated, centre-cropped GIF thumbnail. Safe to recycle inside a grid. */
public final class GifView extends View {
    private static final ExecutorService sLoader = Executors.newFixedThreadPool(4);
    private static final int MAX_PREVIEW_BYTES = 4 * 1024 * 1024;

    private volatile String mUrl;
    private Movie mMovie;
    private long mStart;
    private volatile boolean mPending;

    public GifView(Context context) {
        super(context);
        // Movie needs a software canvas before Android 9.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) setLayerType(LAYER_TYPE_SOFTWARE, null);
        final float radius = 10 * getResources().getDisplayMetrics().density;
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });
        setClipToOutline(true);
    }

    /** {@code url} is an https URL or an absolute file path. */
    public void load(final String url, final LruCache<String, byte[]> cache) {
        if (url != null && url.equals(mUrl) && (mMovie != null || mPending)) return;
        mUrl = url;
        mMovie = null;
        invalidate();
        mPending = url != null;
        if (url == null) return;
        sLoader.execute(() -> {
            if (!url.equals(mUrl)) return; // Recycled while queued.
            try {
                byte[] data = cache.get(url);
                if (data == null) {
                    data = read(url);
                    if (data == null) {
                        if (url.equals(mUrl)) mPending = false;
                        return;
                    }
                    cache.put(url, data);
                }
                final Movie movie = Movie.decodeByteArray(data, 0, data.length);
                post(() -> {
                    if (url.equals(mUrl)) {
                        mPending = false;
                        mMovie = movie;
                        mStart = 0;
                        invalidate();
                    }
                });
            } catch (Exception e) {
                if (url.equals(mUrl)) mPending = false; // Retry on the next bind.
                // The placeholder stays; not logged because URLs can identify searches.
            }
        });
    }

    private static byte[] read(String url) throws Exception {
        if (url.startsWith("/")) {
            return GifSearchEngine.readAll(new FileInputStream(url), MAX_PREVIEW_BYTES);
        }
        final HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(6000);
        conn.setReadTimeout(6000);
        try {
            if (conn.getResponseCode() != 200) return null;
            final InputStream in = conn.getInputStream();
            return GifSearchEngine.readAll(in, MAX_PREVIEW_BYTES);
        } finally {
            conn.disconnect();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawColor(0x22888888);
        final Movie movie = mMovie;
        if (movie == null || movie.width() <= 0 || movie.height() <= 0) return;
        final long now = SystemClock.uptimeMillis();
        if (mStart == 0) mStart = now;
        final int duration = movie.duration() == 0 ? 1000 : movie.duration();
        movie.setTime((int) ((now - mStart) % duration));
        final float scale = Math.max((float) getWidth() / movie.width(),
                (float) getHeight() / movie.height());
        canvas.save();
        canvas.translate((getWidth() - movie.width() * scale) / 2f,
                (getHeight() - movie.height() * scale) / 2f);
        canvas.scale(scale, scale);
        movie.draw(canvas, 0, 0);
        canvas.restore();
        if (isShown()) postInvalidateOnAnimation();
    }
}
