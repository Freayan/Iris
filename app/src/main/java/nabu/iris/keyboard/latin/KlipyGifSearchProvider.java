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

/** KLIPY's app-key API. Returned media URLs are preserved and not cached locally. */
public final class KlipyGifSearchProvider implements GifSearchProvider {
    private static final String BASE_URL = "https://api.klipy.com/api/v1/";
    @Override public String getId() { return "klipy"; }
    @Override public String getUnavailableMessage(String apiKey) {
        return apiKey == null || apiKey.trim().isEmpty()
                ? "Add your KLIPY app key in Settings to browse GIFs." : null;
    }
    @Override public List<GifSearchEngine.GifItem> fetch(
            String apiKey, boolean highQuality, String query, int page) {
        List<GifSearchEngine.GifItem> results = new ArrayList<>();
        if (getUnavailableMessage(apiKey) != null) return results;
        HttpURLConnection connection = null;
        InputStream input = null;
        try {
            boolean searching = query != null && !query.trim().isEmpty();
            String endpoint = searching ? "gifs/search" : "gifs/trending";
            StringBuilder requestUrl = new StringBuilder(BASE_URL)
                    .append(URLEncoder.encode(apiKey.trim(), "UTF-8").replace("+", "%20"))
                    .append("/").append(endpoint)
                    .append("?page=").append(Math.max(1, page))
                    .append("&per_page=24&format_filter=gif&content_filter=high&locale=en_IN");
            if (searching) requestUrl.append("&q=").append(URLEncoder.encode(query.trim(), "UTF-8"));
            connection = (HttpURLConnection) new URL(requestUrl.toString()).openConnection();
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(10000);
            connection.setRequestProperty("Accept", "application/json");
            connection.connect();
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) return results;
            input = connection.getInputStream();
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            JSONObject root = new JSONObject(output.toString("UTF-8"));
            if (!root.optBoolean("result", false)) return results;
            JSONObject payload = root.optJSONObject("data");
            if (payload == null) return results;
            JSONArray data = payload.optJSONArray("data");
            if (data == null) return results;
            for (int i = 0; i < data.length(); i++) {
                JSONObject item = data.optJSONObject(i);
                if (item == null) continue;
                JSONObject file = item.optJSONObject("file");
                if (file == null) continue;
                JSONObject previewFormat = file.optJSONObject(highQuality ? "hd" : "md");
                JSONObject highFormat = file.optJSONObject("hd");
                if (previewFormat == null) previewFormat = highFormat;
                if (highFormat == null) highFormat = previewFormat;
                if (previewFormat == null || highFormat == null) continue;
                JSONObject previewGif = previewFormat.optJSONObject("gif");
                JSONObject fullGif = highFormat.optJSONObject("gif");
                if (previewGif == null) previewGif = highFormat.optJSONObject("gif");
                if (fullGif == null) fullGif = previewGif;
                if (previewGif == null || fullGif == null) continue;
                String previewUrl = previewGif.optString("url", "");
                String fullUrl = fullGif.optString("url", "");
                if (previewUrl.isEmpty() || fullUrl.isEmpty()) continue;
                results.add(new GifSearchEngine.GifItem(
                        item.optString("slug", "klipy-" + i), previewUrl, fullUrl,
                        previewGif.optInt("width", 200), previewGif.optInt("height", 150),
                        "klipy", true));
            }
        } catch (Exception ignored) {
            // Never log API keys, search terms, or returned media URLs.
        } finally {
            if (input != null) try { input.close(); } catch (Exception ignored) {}
            if (connection != null) connection.disconnect();
        }
        return results;
    }
}
