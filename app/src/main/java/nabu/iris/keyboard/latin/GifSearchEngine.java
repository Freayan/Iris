/*
 * Copyright (C) 2026 Iris Keyboard Project
 * Licensed under the Apache License, Version 2.0
 */
package nabu.iris.keyboard.latin;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;

/**
 * GIF search client. Each provider is a {@link Source}; to add one, implement the interface and
 * add it to {@link #SOURCES}. The GIF panel builds its provider list from that array.
 * No API keys are bundled: every provider uses the key the user entered in settings.
 */
public final class GifSearchEngine {

    public static final class GifItem {
        public final String id;
        public final String previewUrl;
        public final String fullUrl;
        public final int width;
        public final int height;

        public GifItem(String id, String previewUrl, String fullUrl, int width, int height) {
            this.id = id;
            this.previewUrl = previewUrl;
            this.fullUrl = fullUrl;
            this.width = width;
            this.height = height;
        }
    }

    public enum Error { NONE, NO_KEY, BAD_KEY, RATE_LIMIT, NETWORK, SERVER, UNAVAILABLE }

    public static final class Result {
        public final List<GifItem> items;
        /** Cursor for the next page, or null when there are no more results. */
        public final String next;
        public final Error error;

        Result(List<GifItem> items, String next, Error error) {
            this.items = items;
            this.next = next;
            this.error = error;
        }

        static Result fail(Error error) {
            return new Result(new ArrayList<GifItem>(), null, error);
        }
    }

    public interface Source {
        String id();
        String label();
        /** Preference holding the user's API key. */
        String keyPref();
        /** Non-null if the provider cannot be used at all; shown to the user as-is. */
        String unavailableReason();
        String url(String key, String query, String cursor) throws IOException;
        Result parse(JSONObject root, boolean highQuality) throws JSONException;
    }

    private static final int PAGE_SIZE = 24;

    private static String enc(String s) throws IOException {
        return URLEncoder.encode(s, "UTF-8");
    }

    static final class Giphy implements Source {
        @Override public String id() { return "giphy"; }
        @Override public String label() { return "GIPHY"; }
        @Override public String keyPref() { return "pref_giphy_api_key"; }
        @Override public String unavailableReason() { return null; }

        @Override
        public String url(String key, String query, String cursor) throws IOException {
            final StringBuilder b = new StringBuilder("https://api.giphy.com/v1/gifs/");
            b.append(query.isEmpty() ? "trending" : "search");
            b.append("?api_key=").append(enc(key)).append("&rating=g&limit=").append(PAGE_SIZE);
            if (!query.isEmpty()) b.append("&q=").append(enc(query));
            if (cursor != null) b.append("&offset=").append(enc(cursor));
            return b.toString();
        }

        @Override
        public Result parse(JSONObject root, boolean hq) throws JSONException {
            final List<GifItem> list = new ArrayList<>();
            final JSONArray data = root.getJSONArray("data");
            for (int i = 0; i < data.length(); i++) {
                final JSONObject item = data.getJSONObject(i);
                final JSONObject images = item.optJSONObject("images");
                if (images == null) continue;
                JSONObject preview = hq ? images.optJSONObject("fixed_height") : null;
                if (preview == null) preview = images.optJSONObject("fixed_height_small");
                if (preview == null) preview = images.optJSONObject("preview_gif");
                final JSONObject full = images.optJSONObject("original");
                if (preview == null || full == null) continue;
                list.add(new GifItem(item.optString("id"), preview.optString("url"),
                        full.optString("url"), preview.optInt("width", 200),
                        preview.optInt("height", 150)));
            }
            String next = null;
            final JSONObject page = root.optJSONObject("pagination");
            if (page != null) {
                final int end = page.optInt("offset") + page.optInt("count");
                if (page.optInt("count") > 0 && end < page.optInt("total_count")) {
                    next = String.valueOf(end);
                }
            }
            return new Result(list, next, Error.NONE);
        }
    }

    /** KLIPY through its Tenor-compatible v2 endpoints. */
    static final class Klipy implements Source {
        @Override public String id() { return "klipy"; }
        @Override public String label() { return "KLIPY"; }
        @Override public String keyPref() { return "pref_klipy_api_key"; }
        @Override public String unavailableReason() { return null; }

        @Override
        public String url(String key, String query, String cursor) throws IOException {
            final StringBuilder b = new StringBuilder("https://api.klipy.com/v2/");
            b.append(query.isEmpty() ? "featured" : "search");
            b.append("?key=").append(enc(key))
                    .append("&client_key=iris_keyboard&media_filter=gif%2Ctinygif%2Cmediumgif")
                    .append("&contentfilter=low&limit=").append(PAGE_SIZE);
            if (!query.isEmpty()) b.append("&q=").append(enc(query));
            if (cursor != null) b.append("&pos=").append(enc(cursor));
            return b.toString();
        }

        @Override
        public Result parse(JSONObject root, boolean hq) throws JSONException {
            final List<GifItem> list = new ArrayList<>();
            final JSONArray results = root.getJSONArray("results");
            for (int i = 0; i < results.length(); i++) {
                final JSONObject item = results.getJSONObject(i);
                final JSONObject formats = item.optJSONObject("media_formats");
                if (formats == null) continue;
                JSONObject preview = hq ? formats.optJSONObject("mediumgif") : null;
                if (preview == null) preview = formats.optJSONObject("tinygif");
                final JSONObject full = formats.optJSONObject("gif");
                if (preview == null || full == null) continue;
                final JSONArray dims = preview.optJSONArray("dims");
                list.add(new GifItem(item.optString("id"), preview.optString("url"),
                        full.optString("url"), dims == null ? 200 : dims.optInt(0, 200),
                        dims == null ? 150 : dims.optInt(1, 150)));
            }
            final String next = root.optString("next", "");
            return new Result(list, next.isEmpty() || "0".equals(next) ? null : next, Error.NONE);
        }
    }

    /** Listed so that users who had Tenor selected learn why it stopped working. */
    static final class Tenor implements Source {
        @Override public String id() { return "tenor"; }
        @Override public String label() { return "Tenor"; }
        @Override public String keyPref() { return null; }
        @Override public String unavailableReason() {
            return "Google shut down the Tenor API on 30 June 2026, so Tenor search no longer "
                    + "works. Choose KLIPY or GIPHY.";
        }
        @Override public String url(String key, String query, String cursor) { return null; }
        @Override public Result parse(JSONObject root, boolean hq) {
            return Result.fail(Error.UNAVAILABLE);
        }
    }

    public static final Source[] SOURCES = { new Klipy(), new Giphy(), new Tenor() };

    public static Source find(String id) {
        for (Source s : SOURCES) {
            if (s.id().equals(id)) return s;
        }
        return null;
    }

    static Error errorForStatus(int status, String body) {
        if (status == 429) return Error.RATE_LIMIT;
        // KLIPY answers an invalid key with 404 and an explanatory body.
        if (status == 401 || status == 403
                || (body != null && body.toLowerCase(java.util.Locale.ROOT).contains("api key"))) {
            return Error.BAD_KEY;
        }
        return Error.SERVER;
    }

    /** Blocking; call from a background thread. */
    public static Result fetch(Source source, String key, boolean highQuality, String query,
            String cursor) {
        if (source.unavailableReason() != null) return Result.fail(Error.UNAVAILABLE);
        if (key == null || key.trim().isEmpty()) return Result.fail(Error.NO_KEY);
        HttpURLConnection conn = null;
        try {
            final String q = query == null ? "" : query.trim();
            conn = (HttpURLConnection) new URL(source.url(key.trim(), q, cursor)).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("Accept-Encoding", "gzip");
            final int status = conn.getResponseCode();
            InputStream in = status == 200 ? conn.getInputStream() : conn.getErrorStream();
            String body = "";
            if (in != null) {
                if ("gzip".equalsIgnoreCase(conn.getContentEncoding())) in = new GZIPInputStream(in);
                body = new String(readAll(in, 4 * 1024 * 1024), "UTF-8");
            }
            if (status != 200) return Result.fail(errorForStatus(status, body));
            return source.parse(new JSONObject(body), highQuality);
        } catch (JSONException e) {
            return Result.fail(Error.SERVER);
        } catch (IOException | RuntimeException e) {
            // Deliberately not logged: request URLs contain the query and the API key.
            return Result.fail(Error.NETWORK);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** Reads and closes {@code in}, failing if it is larger than {@code max} bytes. */
    static byte[] readAll(InputStream in, int max) throws IOException {
        try (InputStream stream = in) {
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            final byte[] buf = new byte[8192];
            int len;
            while ((len = stream.read(buf)) != -1) {
                if (out.size() + len > max) throw new IOException("Response too large");
                out.write(buf, 0, len);
            }
            return out.toByteArray();
        }
    }
}
