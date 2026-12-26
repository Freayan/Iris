package nabu.iris.keyboard.latin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Routes GIF requests to independent provider adapters. */
public final class GifSearchEngine {
    public static class GifItem {
        public final String id;
        public final String previewUrl;
        public final String fullUrl;
        public final int width;
        public final int height;
        public final String provider;
        public final boolean doNotCacheMedia;

        public GifItem(String id, String previewUrl, String fullUrl, int width, int height) {
            this(id, previewUrl, fullUrl, width, height, "giphy", false);
        }
        public GifItem(String id, String previewUrl, String fullUrl, int width, int height,
                String provider, boolean doNotCacheMedia) {
            this.id = id;
            this.previewUrl = previewUrl;
            this.fullUrl = fullUrl;
            this.width = width;
            this.height = height;
            this.provider = provider == null ? "giphy" : provider;
            this.doNotCacheMedia = doNotCacheMedia;
        }
    }

    private static final Map<String, GifSearchProvider> PROVIDERS;
    static {
        Map<String, GifSearchProvider> providers = new HashMap<>();
        GifSearchProvider giphy = new GiphyGifSearchProvider();
        GifSearchProvider klipy = new KlipyGifSearchProvider();
        providers.put(giphy.getId(), giphy);
        providers.put(klipy.getId(), klipy);
        PROVIDERS = Collections.unmodifiableMap(providers);
    }
    private GifSearchEngine() {}

    /** Tenor closed its developer API on June 30, 2026. */
    public static String getProviderUnavailableMessage(String provider, String giphyKey, String klipyKey) {
        if ("tenor".equalsIgnoreCase(provider)) {
            return "Tenor's developer API was decommissioned on June 30, 2026. Choose GIPHY or KLIPY.";
        }
        GifSearchProvider client = PROVIDERS.get(provider == null ? "" : provider.toLowerCase());
        if (client == null) return "This GIF provider is not available.";
        String key = "klipy".equalsIgnoreCase(provider) ? klipyKey : giphyKey;
        return client.getUnavailableMessage(key);
    }

    public static List<GifItem> fetchGifs(String provider, String giphyKey, String klipyKey,
            boolean highQuality, String query) {
        return fetchGifs(provider, giphyKey, klipyKey, highQuality, query, 1);
    }

    public static List<GifItem> fetchGifs(String provider, String giphyKey, String klipyKey,
            boolean highQuality, String query, int page) {
        GifSearchProvider client = PROVIDERS.get(provider == null ? "" : provider.toLowerCase());
        if (client == null) return new ArrayList<>();
        String key = "klipy".equalsIgnoreCase(provider) ? klipyKey : giphyKey;
        return client.fetch(key, highQuality, query, Math.max(1, page));
    }
}
