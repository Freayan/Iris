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

/** GIPHY's documented client-side Search and Trending API. */
public final class GiphyGifSearchProvider implements GifSearchProvider {
    private static final String BASE_URL = "https://api.giphy.com/v1/gifs";
    @Override public String getId() { return "giphy"; }
    @Override public String getUnavailableMessage(String apiKey) {
        return apiKey == null || apiKey.trim().isEmpty()
                ? "Add your GIPHY API key in Settings to search GIFs." : null;
    }
    @Override public List<GifSearchEngine.GifItem> fetch(
            String apiKey, boolean highQuality, String query, int page) {
        List<GifSearchEngine.GifItem> results = new ArrayList<>();
        if (getUnavailableMessage(apiKey) != null) return results;
        HttpURLConnection connection = null;
        InputStream input = null;
        try {
            boolean searching = query != null && !query.trim().isEmpty();
            String endpoint = searching ? "/search" : "/trending";
            int offset = Math.max(0, page - 1) * 24;
            String requestUrl = BASE_URL + endpoint
                    + "?api_key=" + URLEncoder.encode(apiKey.trim(), "UTF-8")
                    + "&limit=24&offset=" + offset
                    + "&rating=g&bundle=messaging_non_clips";
            if (searching) requestUrl += "&q=" + URLEncoder.encode(query.trim(), "UTF-8");
            connection = (HttpURLConnection) new URL(requestUrl).openConnection();
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(8000);
            connection.setRequestProperty("Accept", "application/json");
            connection.connect();
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) return results;
            input = connection.getInputStream();
            String encoding = connection.getContentEncoding();
            if (encoding != null && "gzip".equalsIgnoreCase(encoding)) {
                input = new java.util.zip.GZIPInputStream(input);
            }
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            JSONArray data = new JSONObject(output.toString("UTF-8")).optJSONArray("data");
            if (data == null) return results;
            for (int i = 0; i < data.length(); i++) {
                JSONObject item = data.optJSONObject(i);
                if (item == null) continue;
                JSONObject images = item.optJSONObject("images");
                if (images == null) continue;
                JSONObject preview = highQuality
                        ? images.optJSONObject("fixed_height")
                        : images.optJSONObject("fixed_height_small");
                if (preview == null) preview = images.optJSONObject("preview_gif");
                JSONObject full = images.optJSONObject("original");
                if (preview == null || full == null) continue;
                String previewUrl = preview.optString("url", "");
                String fullUrl = full.optString("url", "");
                if (previewUrl.isEmpty() || fullUrl.isEmpty()) continue;
                results.add(new GifSearchEngine.GifItem(item.optString("id", ""), previewUrl,
                        fullUrl, preview.optInt("width", 200), preview.optInt("height", 150),
                        "giphy", false));
            }
        } catch (Exception ignored) {
            // Do not log search terms or API credentials.
        } finally {
            if (input != null) try { input.close(); } catch (Exception ignored) {}
            if (connection != null) connection.disconnect();
        }
        return results;
    }
}
