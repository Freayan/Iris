package nabu.iris.keyboard.latin;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Serves cached GIPHY files and direct HTTPS streams for KLIPY media.
 * KLIPY content is streamed to the receiving editor rather than persisted locally.
 */
public final class GifProvider extends ContentProvider {
    private static final String AUTHORITY = "nabu.iris.keyboard.gifprovider";
    private static final int MAX_REMOTE_URLS = 32;
    private static final Map<String, String> REMOTE_URLS = new LinkedHashMap<>();
    private static final ExecutorService STREAM_EXECUTOR = Executors.newCachedThreadPool();

    public static Uri registerRemoteGifUrl(String url) {
        if (url == null || !url.startsWith("https://")) {
            throw new IllegalArgumentException("GIF media URL must use HTTPS");
        }
        String id = UUID.randomUUID().toString();
        synchronized (REMOTE_URLS) {
            while (REMOTE_URLS.size() >= MAX_REMOTE_URLS) {
                String oldest = REMOTE_URLS.keySet().iterator().next();
                REMOTE_URLS.remove(oldest);
            }
            REMOTE_URLS.put(id, url);
        }
        return Uri.parse("content://" + AUTHORITY + "/remote/" + id);
    }

    @Override public boolean onCreate() { return true; }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (getContext() == null) throw new FileNotFoundException("Context is null");
        String path = uri.getPath();
        if (path != null && path.startsWith("/remote/")) {
            String id = uri.getLastPathSegment();
            String remoteUrl;
            synchronized (REMOTE_URLS) {
                remoteUrl = REMOTE_URLS.get(id);
            }
            if (remoteUrl == null) throw new FileNotFoundException("Remote GIF request expired");
            try {
                ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
                STREAM_EXECUTOR.execute(() -> streamRemoteGif(remoteUrl, pipe[1]));
                return pipe[0];
            } catch (Exception e) {
                throw new FileNotFoundException("Unable to open remote GIF stream");
            }
        }

        File gifsDir = new File(getContext().getCacheDir(), "gifs");
        String fileName = uri.getLastPathSegment();
        if (fileName == null || fileName.isEmpty()) throw new FileNotFoundException("Empty file name");
        File file = new File(gifsDir, fileName);
        if (file.exists()) return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
        throw new FileNotFoundException("GIF cache file not found");
    }

    private static void streamRemoteGif(String url, ParcelFileDescriptor pipeEnd) {
        HttpURLConnection connection = null;
        try (ParcelFileDescriptor.AutoCloseOutputStream output =
                     new ParcelFileDescriptor.AutoCloseOutputStream(pipeEnd)) {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(12000);
            connection.setReadTimeout(20000);
            connection.setRequestProperty("Accept", "image/gif");
            connection.connect();
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) return;
            try (InputStream input = connection.getInputStream()) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                output.flush();
            }
        } catch (Exception ignored) {
            // A failed direct stream closes the pipe; it does not create a cached media file.
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection,
            String[] selectionArgs, String sortOrder) { return null; }
    @Override public String getType(Uri uri) { return "image/gif"; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { return 0; }
}
