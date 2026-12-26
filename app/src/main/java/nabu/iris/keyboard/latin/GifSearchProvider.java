package nabu.iris.keyboard.latin;

import java.util.List;

/** Contract for an independently implemented GIF source. */
public interface GifSearchProvider {
    String getId();
    String getUnavailableMessage(String apiKey);
    List<GifSearchEngine.GifItem> fetch(String apiKey, boolean highQuality, String query, int page);
}
