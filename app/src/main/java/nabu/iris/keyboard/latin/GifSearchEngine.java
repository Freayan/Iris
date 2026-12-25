package nabu.iris.keyboard.latin;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

public final class GifSearchEngine {

    public static class GifItem {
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

    private static final String GIPHY_BASE = "https://api.giphy.com/v1/gifs";

    private GifSearchEngine() {}

    /**
     * Returns a user-facing explanation instead of making unsupported or malformed requests.
     * Tenor's public developer API was sunset in June 2026. KLIPY now has a separate
     * API and media-delivery contract; the old Tenor-compatible route is not a valid integration.
     */
    public static String getProviderUnavailableMessage(String provider, String giphyKey, String klipyKey) {
        if ("tenor".equalsIgnoreCase(provider)) {
            return "Tenor's public developer API ended on June 30, 2026. Choose another provider.";
        }
        if ("klipy".equalsIgnoreCase(provider)) {
            return "KLIPY needs its official API and media-delivery integration. This build's old Tenor-style route has been disabled.";
        }
        if ("giphy".equalsIgnoreCase(provider)
                && (giphyKey == null || giphyKey.trim().isEmpty())) {
            return "Add your GIPHY API key in Settings to search GIFs.";
        }
        if (!"giphy".equalsIgnoreCase(provider)) {
            return "This GIF provider is not configured.";
        }
        return null;
    }

    public static List<GifItem> fetchGifs(String provider, String giphyKey, String klipyKey,
            boolean highQuality, String query) {
        List<GifItem> list = new ArrayList<>();
        if (!"giphy".equalsIgnoreCase(provider) || giphyKey == null || giphyKey.trim().isEmpty()) {
            return list;
        }

        HttpURLConnection conn = null;
        InputStream in = null;
        try {
            final boolean isSearch = query != null && !query.trim().isEmpty();
            String endpoint = isSearch ? "/search" : "/trending";
            String urlStr = GIPHY_BASE + endpoint
                    + "?api_key=" + URLEncoder.encode(giphyKey.trim(), "UTF-8")
                    + "&limit=24&offset=0&rating=g";
            if (isSearch) {
                urlStr += "&q=" + URLEncoder.encode(query.trim(), "UTF-8");
            }

            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("Accept", "application/json");
            conn.connect();

            if (conn.getResponseCode() != HttpURLConnection.HTTP_OK) {
                return list;
            }

            in = conn.getInputStream();
            String encoding = conn.getContentEncoding();
            if (encoding != null && "gzip".equalsIgnoreCase(encoding)) {
                in = new java.util.zip.GZIPInputStream(in);
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int length;
            while ((length = in.read(buffer)) != -1) {
                out.write(buffer, 0, length);
            }

            JSONObject root = new JSONObject(out.toString("UTF-8"));
            JSONArray data = root.optJSONArray("data");
            if (data == null) return list;

            for (int i = 0; i < data.length(); i++) {
                JSONObject item = data.optJSONObject(i);
                if (item == null) continue;
                String id = item.optString("id", "");
                JSONObject images = item.optJSONObject("images");
                if (images == null) continue;

                JSONObject preview = highQuality
                        ? images.optJSONObject("fixed_height")
                        : images.optJSONObject("fixed_height_small");
                if (preview == null) preview = images.optJSONObject("preview_gif");
                JSONObject original = images.optJSONObject("original");
                if (preview == null || original == null) continue;

                String previewUrl = preview.optString("url", "");
                String fullUrl = original.optString("url", "");
                if (previewUrl.isEmpty() || fullUrl.isEmpty()) continue;

                list.add(new GifItem(id, previewUrl, fullUrl,
                        preview.optInt("width", 200), preview.optInt("height", 150)));
            }
        } catch (Exception ignored) {
            // The UI displays an empty/error state; do not log query text or user input.
        } finally {
            if (in != null) {
                try { in.close(); } catch (Exception ignored) {}
            }
            if (conn != null) conn.disconnect();
        }
        return list;
    }
}