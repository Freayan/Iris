/*
 * Copyright (C) 2026 Latin IME Customizer
 */

package nabu.iris.keyboard.latin;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.inputmethod.InputConnection;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

import nabu.iris.keyboard.R;
import nabu.iris.keyboard.compat.PreferenceManagerCompat;
import nabu.iris.keyboard.latin.settings.Settings;

/**
 * Helper class to manage the GIF workspace panel, Giphy/Tenor integration, histories, scroll visibility handlers, and caching.
 */
public final class GifPanelHelper {
    private final ClipboardBarController mController;
    private final Context mContext;

    private final View mGifPanel;
    private final LinearLayout mGifSearchBarContainer;
    private final ImageView mGifSearchIcon;
    private final ImageView mGifBackBtn;
    private final EditText mGifSearchInput;
    private final TextView mGifClearBtn;
    private final TextView mGifProviderBtn;
    private final TextView mGifProviderCredit;
    private final LinearLayout mGifItemsContainer;
    private final ScrollView mGifScrollView;

    private final TextView mChipRecent;
    private final TextView mChipFavorites;
    private final TextView mChipTrending;
    private final TextView mChipLaugh;
    private final TextView mChipLove;
    private final TextView mChipClap;
    private final TextView mChipDance;
    private final TextView mChipCry;
    private final TextView mChipParty;
    private final TextView mChipWow;

    private final LruCache<String, byte[]> mGifCache = new LruCache<String, byte[]>(1536 * 1024) {
        @Override
        protected int sizeOf(String key, byte[] value) {
            return value != null ? value.length : 0;
        }
    };
    private final Handler mGifSearchHandler = new Handler(Looper.getMainLooper());
    private Runnable mGifSearchRunnable;
    private String mCurrentQuery = "";
    private boolean mCurrentHistoryMode = false;
    private boolean mCurrentFavoritesMode = false;
    private boolean mIsLoading = false;
    private boolean mHasMore = false;
    private int mCurrentPage = 1;
    private int mRequestGeneration = 0;
    private int mRenderedGifCount = 0;
    private int mGifColumns = 2;
    private LinearLayout mCurrentGifRow;

    private final ViewTreeObserver.OnScrollChangedListener mGifScrollListener = new ViewTreeObserver.OnScrollChangedListener() {
        @Override
        public void onScrollChanged() {
            updateGifVisibilityInScroll();
            if (mGifScrollView != null && mGifItemsContainer != null
                    && mGifScrollView.getScrollY() + mGifScrollView.getHeight()
                    >= mGifItemsContainer.getHeight() - mController.dpToPx(180)) {
                loadNextPage();
            }
        }
    };

    public GifPanelHelper(ClipboardBarController controller, View inputView) {
        mController = controller;
        mContext = controller.getContext();

        mGifPanel = inputView.findViewById(R.id.gif_panel);
        mGifSearchBarContainer = inputView.findViewById(R.id.gif_search_bar_container);
        mGifSearchIcon = inputView.findViewById(R.id.gif_search_icon);
        mGifBackBtn = inputView.findViewById(R.id.gif_back_btn);
        mGifSearchInput = inputView.findViewById(R.id.gif_search_input);
        mGifClearBtn = inputView.findViewById(R.id.gif_clear_btn);
        mGifProviderBtn = inputView.findViewById(R.id.gif_provider_btn);
        mGifProviderCredit = inputView.findViewById(R.id.gif_provider_credit);
        mGifItemsContainer = inputView.findViewById(R.id.gif_items_container);
        mGifScrollView = inputView.findViewById(R.id.gif_scroll_view);

        mChipRecent = inputView.findViewById(R.id.gif_chip_recent);
        mChipFavorites = inputView.findViewById(R.id.gif_chip_favorites);
        mChipTrending = inputView.findViewById(R.id.gif_chip_trending);
        mChipLaugh = inputView.findViewById(R.id.gif_chip_laugh);
        mChipLove = inputView.findViewById(R.id.gif_chip_love);
        mChipClap = inputView.findViewById(R.id.gif_chip_clap);
        mChipDance = inputView.findViewById(R.id.gif_chip_dance);
        mChipCry = inputView.findViewById(R.id.gif_chip_cry);
        mChipParty = inputView.findViewById(R.id.gif_chip_party);
        mChipWow = inputView.findViewById(R.id.gif_chip_wow);

        if (mGifScrollView != null) {
            mGifScrollView.getViewTreeObserver().addOnScrollChangedListener(mGifScrollListener);
        }

        mController.configureSimulatedInput(mGifSearchInput);
        updateProviderUi();
        if (mGifSearchInput != null) {
            mGifSearchInput.setOnClickListener(v -> mController.showGifSearchMode(mGifSearchInput));
        }

        setupGifPanelActions();
    }

    public EditText getGifSearchInput() {
        return mGifSearchInput;
    }

    public void clearGifCache() {
        if (mGifCache != null) {
            mGifCache.evictAll();
        }
    }

    private void setupGifPanelActions() {
        if (mGifProviderBtn != null) {
            mGifProviderBtn.setOnClickListener(v -> showProviderPicker());
        }
        if (mGifBackBtn != null) {
            mGifBackBtn.setOnClickListener(v -> mController.showKeyboard());
        }
        if (mGifClearBtn != null) {
            mGifClearBtn.setOnClickListener(v -> {
                if (mGifSearchInput != null) {
                    mGifSearchInput.setText("");
                }
                loadGifs("");
            });
        }

        if (mGifSearchInput != null) {
            mGifSearchInput.addTextChangedListener(new android.text.TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {}

                @Override
                public void afterTextChanged(final android.text.Editable s) {
                    if (mGifSearchRunnable != null) {
                        mGifSearchHandler.removeCallbacks(mGifSearchRunnable);
                    }
                    mGifSearchRunnable = () -> loadGifs(s.toString());
                    mGifSearchHandler.postDelayed(mGifSearchRunnable, 600);
                }
            });
            
            mGifSearchInput.setOnEditorActionListener((v, actionId, event) -> {
                if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH 
                        || actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE
                        || (event != null && event.getKeyCode() == android.view.KeyEvent.KEYCODE_ENTER)) {
                    if (mGifSearchRunnable != null) {
                        mGifSearchHandler.removeCallbacks(mGifSearchRunnable);
                    }
                    loadGifs(v.getText().toString());
                    return true;
                }
                return false;
            });
        }

        if (mChipRecent != null) mChipRecent.setOnClickListener(v -> loadGifs("", true, false));
        if (mChipFavorites != null) mChipFavorites.setOnClickListener(v -> loadGifs("", false, true));
        if (mChipTrending != null) mChipTrending.setOnClickListener(v -> searchCategory(""));
        if (mChipLaugh != null) mChipLaugh.setOnClickListener(v -> searchCategory("laugh"));
        if (mChipLove != null) mChipLove.setOnClickListener(v -> searchCategory("love"));
        if (mChipClap != null) mChipClap.setOnClickListener(v -> searchCategory("clap"));
        if (mChipDance != null) mChipDance.setOnClickListener(v -> searchCategory("dance"));
        if (mChipCry != null) mChipCry.setOnClickListener(v -> searchCategory("cry"));
        if (mChipParty != null) mChipParty.setOnClickListener(v -> searchCategory("party"));
        if (mChipWow != null) mChipWow.setOnClickListener(v -> searchCategory("wow"));
    }

    private void showProviderPicker() {
        final String[] names = {"Tenor (unavailable)", "KLIPY", "GIPHY"};
        final String[] values = {"tenor", "klipy", "giphy"};
        SharedPreferences prefs = PreferenceManagerCompat.getDeviceSharedPreferences(mContext);
        String selected = prefs.getString(Settings.PREF_GIF_PROVIDER, "giphy");
        int checked = 2;
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(selected)) {
                checked = i;
                break;
            }
        }
        new android.app.AlertDialog.Builder(
                nabu.iris.keyboard.latin.utils.DialogUtils.getPlatformDialogThemeContext(mContext))
                .setTitle("GIF provider")
                .setSingleChoiceItems(names, checked, (dialog, which) -> {
                    prefs.edit().putString(Settings.PREF_GIF_PROVIDER, values[which]).apply();
                    dialog.dismiss();
                    updateProviderUi();
                    loadGifs(mCurrentQuery, mCurrentHistoryMode, mCurrentFavoritesMode);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void updateProviderUi() {
        SharedPreferences prefs = PreferenceManagerCompat.getDeviceSharedPreferences(mContext);
        String provider = prefs.getString(Settings.PREF_GIF_PROVIDER, "giphy");
        String label;
        String credit;
        String searchHint;
        if ("klipy".equalsIgnoreCase(provider)) {
            label = "KLIPY";
            credit = "Powered by KLIPY";
            searchHint = "Search KLIPY";
        } else if ("tenor".equalsIgnoreCase(provider)) {
            label = "TENOR";
            credit = "Tenor's developer API is no longer available";
            searchHint = "GIF search unavailable";
        } else {
            label = "GIPHY";
            credit = "GIFs provided by GIPHY";
            searchHint = "Search GIFs";
        }
        if (mGifProviderBtn != null) mGifProviderBtn.setText(label + " ▾");
        if (mGifProviderCredit != null) mGifProviderCredit.setText(credit);
        if (mGifSearchInput != null) mGifSearchInput.setHint(searchHint);
    }

    private void searchCategory(String query) {
        if (mGifSearchInput != null) {
            mGifSearchInput.setText(query);
            if (!query.isEmpty()) {
                mGifSearchInput.setSelection(query.length());
            }
        }
        loadGifs(query);
    }

    private List<GifSearchEngine.GifItem> getGifHistory(String selectedProvider) {
        List<GifSearchEngine.GifItem> list = new ArrayList<>();
        try {
            SharedPreferences prefs = PreferenceManagerCompat.getDeviceSharedPreferences(mContext);
            String jsonStr = prefs.getString("pref_gif_history", "[]");
            JSONArray array = new JSONArray(jsonStr);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.getJSONObject(i);
                String itemProvider = obj.optString("provider", "giphy");
                if (selectedProvider != null && !itemProvider.equalsIgnoreCase(selectedProvider)) continue;
                list.add(new GifSearchEngine.GifItem(
                    obj.getString("id"),
                    obj.getString("previewUrl"),
                    obj.getString("fullUrl"),
                    obj.optInt("width", 200),
                    obj.optInt("height", 150),
                    itemProvider,
                    "klipy".equalsIgnoreCase(itemProvider)
                ));
            }
        } catch (Exception e) {
            // ignore
        }
        return list;
    }

    private void addToGifHistory(GifSearchEngine.GifItem item) {
        try {
            SharedPreferences prefs = PreferenceManagerCompat.getDeviceSharedPreferences(mContext);
            List<GifSearchEngine.GifItem> current = getGifHistory(null);
            for (int i = 0; i < current.size(); i++) {
                if (current.get(i).id.equals(item.id)
                        && current.get(i).provider.equals(item.provider)) {
                    current.remove(i);
                    break;
                }
            }
            current.add(0, item);
            while (current.size() > 20) {
                current.remove(current.size() - 1);
            }
            JSONArray array = new JSONArray();
            for (GifSearchEngine.GifItem git : current) {
                JSONObject obj = new JSONObject();
                obj.put("id", git.id);
                obj.put("previewUrl", git.previewUrl);
                obj.put("fullUrl", git.fullUrl);
                obj.put("width", git.width);
                obj.put("height", git.height);
                obj.put("provider", git.provider);
                array.put(obj);
            }
            prefs.edit().putString("pref_gif_history", array.toString()).apply();
        } catch (Exception e) {
            // ignore
        }
    }

    private List<GifSearchEngine.GifItem> getGifFavorites(String selectedProvider) {
        List<GifSearchEngine.GifItem> items = new ArrayList<>();
        try {
            SharedPreferences prefs = PreferenceManagerCompat.getDeviceSharedPreferences(mContext);
            JSONArray array = new JSONArray(prefs.getString("pref_gif_favorites", "[]"));
            for (int i = 0; i < array.length(); i++) {
                JSONObject object = array.optJSONObject(i);
                if (object == null) continue;
                String provider = object.optString("provider", "giphy");
                if (selectedProvider != null && !provider.equalsIgnoreCase(selectedProvider)) continue;
                String id = object.optString("id", "");
                String preview = object.optString("previewUrl", "");
                String full = object.optString("fullUrl", "");
                if (id.isEmpty() || preview.isEmpty() || full.isEmpty()) continue;
                items.add(new GifSearchEngine.GifItem(id, preview, full,
                        object.optInt("width", 200), object.optInt("height", 150), provider,
                        "klipy".equalsIgnoreCase(provider)));
            }
        } catch (Exception ignored) {
            // A malformed favourites value is treated as empty.
        }
        return items;
    }

    private void saveGifFavorites(List<GifSearchEngine.GifItem> items) {
        try {
            JSONArray array = new JSONArray();
            for (GifSearchEngine.GifItem item : items) {
                JSONObject object = new JSONObject();
                object.put("id", item.id);
                object.put("previewUrl", item.previewUrl);
                object.put("fullUrl", item.fullUrl);
                object.put("width", item.width);
                object.put("height", item.height);
                object.put("provider", item.provider);
                array.put(object);
            }
            PreferenceManagerCompat.getDeviceSharedPreferences(mContext).edit()
                    .putString("pref_gif_favorites", array.toString()).apply();
        } catch (Exception ignored) {
            // Favourites are optional; storage errors must not affect typing.
        }
    }

    private boolean toggleGifFavorite(GifSearchEngine.GifItem target) {
        List<GifSearchEngine.GifItem> items = getGifFavorites(null);
        boolean exists = false;
        for (int i = items.size() - 1; i >= 0; i--) {
            GifSearchEngine.GifItem item = items.get(i);
            if (item.id.equals(target.id) && item.provider.equals(target.provider)) {
                items.remove(i);
                exists = true;
            }
        }
        if (!exists) {
            items.add(0, target);
            while (items.size() > 100) items.remove(items.size() - 1);
        }
        saveGifFavorites(items);
        return !exists;
    }

    private void removeGifFavorite(GifSearchEngine.GifItem target) {
        List<GifSearchEngine.GifItem> items = getGifFavorites(null);
        for (int i = items.size() - 1; i >= 0; i--) {
            GifSearchEngine.GifItem item = items.get(i);
            if (item.id.equals(target.id) && item.provider.equals(target.provider)) {
                items.remove(i);
            }
        }
        saveGifFavorites(items);
    }

    private void removeFromGifHistory(GifSearchEngine.GifItem item) {
        try {
            SharedPreferences prefs = PreferenceManagerCompat.getDeviceSharedPreferences(mContext);
            List<GifSearchEngine.GifItem> current = getGifHistory(null);
            boolean removed = false;
            for (int i = 0; i < current.size(); i++) {
                if (current.get(i).id.equals(item.id)
                        && current.get(i).provider.equals(item.provider)) {
                    current.remove(i);
                    removed = true;
                    break;
                }
            }
            if (removed) {
                JSONArray array = new JSONArray();
                for (GifSearchEngine.GifItem git : current) {
                    JSONObject obj = new JSONObject();
                    obj.put("id", git.id);
                    obj.put("previewUrl", git.previewUrl);
                    obj.put("fullUrl", git.fullUrl);
                    obj.put("width", git.width);
                    obj.put("height", git.height);
                    obj.put("provider", git.provider);
                    array.put(obj);
                }
                prefs.edit().putString("pref_gif_history", array.toString()).apply();
                
                if (!item.doNotCacheMedia) {
                    File cacheDir = mContext.getCacheDir();
                    File gifsDir = new File(cacheDir, "gifs");
                    File gifFile = new File(gifsDir, item.id + ".gif");
                    if (gifFile.exists()) {
                        gifFile.delete();
                    }
                }
            }
        } catch (Exception e) {
            // ignore
        }
    }

    private boolean supportsGifInsertion() {
        if (!(mContext instanceof LatinIME)) return false;
        LatinIME ime = (LatinIME) mContext;
        android.view.inputmethod.EditorInfo editorInfo = ime.getCurrentInputEditorInfo();
        if (editorInfo == null) return false;
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
            String[] mimeTypes = editorInfo.contentMimeTypes;
            if (mimeTypes != null) {
                for (String mime : mimeTypes) {
                    if ("image/gif".equals(mime) || "image/*".equals(mime)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    public void showGifPanel() {
        if (mGifPanel != null) {
            mGifPanel.setVisibility(View.VISIBLE);
            if (!supportsGifInsertion()) {
                Toast.makeText(mContext, "This app may receive a GIF link instead of inline media.", Toast.LENGTH_SHORT).show();
            }
            loadGifs(mGifSearchInput != null ? mGifSearchInput.getText().toString() : "", false);
        }
    }

    public void hideGifPanel() {
        mRequestGeneration++;
        mIsLoading = false;
        mHasMore = false;
        if (mGifPanel != null) {
            mGifPanel.setVisibility(View.GONE);
            if (mGifItemsContainer != null) {
                mGifItemsContainer.removeAllViews();
            }
            clearGifCache();
        }
    }

    private void loadGifs(final String query) {
        loadGifs(query, false, false);
    }

    private void loadGifs(final String query, final boolean isHistoryMode) {
        loadGifs(query, isHistoryMode, false);
    }

    private void loadGifs(final String query, final boolean isHistoryMode,
            final boolean isFavoritesMode) {
        if (mGifItemsContainer == null) return;
        if (mGifSearchRunnable != null) mGifSearchHandler.removeCallbacks(mGifSearchRunnable);

        mCurrentQuery = query == null ? "" : query;
        mCurrentHistoryMode = isHistoryMode;
        mCurrentFavoritesMode = isFavoritesMode;
        mCurrentPage = 1;
        mHasMore = false;
        mIsLoading = true;
        mRenderedGifCount = 0;
        mCurrentGifRow = null;
        mGifColumns = getGifColumnCount();
        final String requestQuery = mCurrentQuery;
        final int requestId = ++mRequestGeneration;

        mGifItemsContainer.removeAllViews();
        mGifItemsContainer.addView(createStatusView("Loading GIFs..."));

        new Thread(() -> {
            final List<GifSearchEngine.GifItem> results;
            final String providerMessage;
            SharedPreferences prefs = PreferenceManagerCompat.getDeviceSharedPreferences(mContext);
            String provider = prefs.getString(Settings.PREF_GIF_PROVIDER, "giphy");
            if (isHistoryMode) {
                results = getGifHistory(provider);
                providerMessage = null;
            } else if (isFavoritesMode) {
                results = getGifFavorites(provider);
                providerMessage = null;
            } else {
                String giphyKey = prefs.getString(Settings.PREF_GIPHY_API_KEY, "");
                String klipyKey = prefs.getString(Settings.PREF_KLIPY_API_KEY, "");
                boolean highQuality = Settings.readGifHighQuality(prefs);
                providerMessage = GifSearchEngine.getProviderUnavailableMessage(provider, giphyKey, klipyKey);
                results = providerMessage == null
                        ? GifSearchEngine.fetchGifs(provider, giphyKey, klipyKey, highQuality, requestQuery, 1)
                        : new ArrayList<>();
            }

            mGifSearchHandler.post(() -> {
                if (requestId != mRequestGeneration || mGifItemsContainer == null) return;
                mIsLoading = false;
                mGifItemsContainer.removeAllViews();

                if (results.isEmpty()) {
                    String message;
                    if (providerMessage != null) {
                        message = providerMessage;
                    } else if (isHistoryMode) {
                        message = "No recently used GIFs yet.";
                    } else if (isFavoritesMode) {
                        message = "No favourites yet. Long-press a GIF to save it here.";
                    } else if (requestQuery.trim().isEmpty()) {
                        message = "No trending GIFs are available right now. Tap to retry.";
                    } else {
                        message = "No GIFs found. Check your connection, then tap to retry.";
                    }
                    TextView empty = createStatusView(message);
                    if (!isHistoryMode && !isFavoritesMode && providerMessage == null) {
                        empty.setOnClickListener(v -> loadGifs(requestQuery, false, false));
                        empty.setClickable(true);
                    }
                    mGifItemsContainer.addView(empty);
                    return;
                }

                appendGifItems(results, isHistoryMode, isFavoritesMode);
                mCurrentPage = 1;
                mHasMore = !isHistoryMode && !isFavoritesMode && results.size() >= 24;
                updateGifVisibilityInScroll();
            });
        }).start();
    }

    private TextView createStatusView(String message) {
        TextView status = new TextView(mContext);
        status.setText(message);
        status.setTextColor(Color.GRAY);
        status.setTextSize(13);
        status.setGravity(Gravity.CENTER);
        status.setPadding(mController.dpToPx(16), mController.dpToPx(18),
                mController.dpToPx(16), mController.dpToPx(18));
        return status;
    }

    private int getGifColumnCount() {
        int width = mGifScrollView == null ? 0 : mGifScrollView.getWidth();
        if (width <= 0) width = mContext.getResources().getDisplayMetrics().widthPixels;
        int minCellWidth = Math.max(1, mController.dpToPx(150));
        return Math.max(2, Math.min(4, width / minCellWidth));
    }

    private void loadNextPage() {
        if (mIsLoading || !mHasMore || mCurrentHistoryMode || mCurrentFavoritesMode) return;
        mIsLoading = true;
        final int requestId = mRequestGeneration;
        final int nextPage = mCurrentPage + 1;
        final String requestQuery = mCurrentQuery;
        final TextView loading = createStatusView("Loading more GIFs...");
        mGifItemsContainer.addView(loading);

        new Thread(() -> {
            SharedPreferences prefs = PreferenceManagerCompat.getDeviceSharedPreferences(mContext);
            String provider = prefs.getString(Settings.PREF_GIF_PROVIDER, "giphy");
            String giphyKey = prefs.getString(Settings.PREF_GIPHY_API_KEY, "");
            String klipyKey = prefs.getString(Settings.PREF_KLIPY_API_KEY, "");
            boolean highQuality = Settings.readGifHighQuality(prefs);
            List<GifSearchEngine.GifItem> results = GifSearchEngine.fetchGifs(
                    provider, giphyKey, klipyKey, highQuality, requestQuery, nextPage);

            mGifSearchHandler.post(() -> {
                if (requestId != mRequestGeneration || mGifItemsContainer == null) return;
                mIsLoading = false;
                mGifItemsContainer.removeView(loading);
                if (results.isEmpty()) {
                    mHasMore = false;
                    return;
                }
                mCurrentPage = nextPage;
                mHasMore = results.size() >= 24;
                appendGifItems(results, false, false);
                updateGifVisibilityInScroll();
            });
        }).start();
    }

    private void appendGifItems(List<GifSearchEngine.GifItem> results,
            boolean isHistoryMode, boolean isFavoritesMode) {
        File gifsDir = new File(mContext.getCacheDir(), "gifs");
        for (final GifSearchEngine.GifItem item : results) {
            if (mRenderedGifCount % mGifColumns == 0) {
                mCurrentGifRow = new LinearLayout(mContext);
                mCurrentGifRow.setOrientation(LinearLayout.HORIZONTAL);
                mCurrentGifRow.setGravity(Gravity.CENTER_VERTICAL);
                LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rowParams.setMargins(0, 0, 0, mController.dpToPx(8));
                mCurrentGifRow.setLayoutParams(rowParams);
                mGifItemsContainer.addView(mCurrentGifRow);
            }

            GifView gifView = new GifView(mContext);
            float aspect = item.height > 0 ? (float) item.width / item.height : 1.33f;
            aspect = Math.max(0.5f, Math.min(2.5f, aspect));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    0, mController.dpToPx(110), aspect);
            if (mRenderedGifCount % mGifColumns == 0) {
                params.setMargins(0, 0, mController.dpToPx(4), 0);
            } else {
                params.setMargins(mController.dpToPx(4), 0, 0, 0);
            }
            gifView.setLayoutParams(params);

            File localFile = new File(gifsDir, item.id + ".gif");
            String loadPath = (!item.doNotCacheMedia && localFile.exists())
                    ? localFile.getAbsolutePath() : item.previewUrl;
            gifView.loadUrl(loadPath, item.doNotCacheMedia ? null : mGifCache);
            gifView.setContentDescription("GIF from " + item.provider);
            gifView.setOnClickListener(v -> shareGif(item));
            gifView.setOnLongClickListener(v -> {
                if (isHistoryMode) {
                    removeFromGifHistory(item);
                    Toast.makeText(mContext, "Removed from recent GIFs", Toast.LENGTH_SHORT).show();
                    loadGifs("", true, false);
                } else if (isFavoritesMode) {
                    removeGifFavorite(item);
                    Toast.makeText(mContext, "Removed from favourites", Toast.LENGTH_SHORT).show();
                    loadGifs("", false, true);
                } else {
                    boolean added = toggleGifFavorite(item);
                    Toast.makeText(mContext,
                            added ? "Added to favourites" : "Removed from favourites",
                            Toast.LENGTH_SHORT).show();
                }
                return true;
            });

            if (mCurrentGifRow != null) mCurrentGifRow.addView(gifView);
            mRenderedGifCount++;
        }
    }

    private void updateGifVisibilityInScroll() {
        if (mGifScrollView == null || mGifItemsContainer == null) return;
        
        android.graphics.Rect scrollBounds = new android.graphics.Rect();
        mGifScrollView.getHitRect(scrollBounds);
        
        for (int i = 0; i < mGifItemsContainer.getChildCount(); i++) {
            View rowView = mGifItemsContainer.getChildAt(i);
            if (rowView instanceof LinearLayout) {
                LinearLayout row = (LinearLayout) rowView;
                for (int j = 0; j < row.getChildCount(); j++) {
                    View child = row.getChildAt(j);
                    if (child instanceof GifView) {
                        GifView gifView = (GifView) child;
                        if (gifView.getLocalVisibleRect(new android.graphics.Rect())) {
                            gifView.resumeAnimation();
                        } else {
                            gifView.pauseAnimation();
                        }
                    }
                }
            }
        }
    }

    private void shareGif(final GifSearchEngine.GifItem item) {
        if (item.doNotCacheMedia) {
            try {
                android.net.Uri remoteUri = GifProvider.registerRemoteGifUrl(item.fullUrl);
                if (commitGifUri(remoteUri, item.fullUrl)) addToGifHistory(item);
            } catch (Exception e) {
                Toast.makeText(mContext, "Unable to share this GIF right now.", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        new Thread(() -> {
            try {
                File cacheDir = mContext.getCacheDir();
                File gifsDir = new File(cacheDir, "gifs");
                if (!gifsDir.exists()) {
                    gifsDir.mkdirs();
                }
                
                final File gifFile = new File(gifsDir, item.id + ".gif");
                
                if (gifFile.exists()) {
                    mGifSearchHandler.post(() -> {
                        if (commitGifFile(gifFile, item.fullUrl)) addToGifHistory(item);
                    });
                    return;
                }
                
                URL u = new URL(item.fullUrl);
                HttpURLConnection conn = (HttpURLConnection) u.openConnection();
                conn.setConnectTimeout(12000);
                conn.setReadTimeout(12000);
                conn.connect();
                
                if (conn.getResponseCode() == 200) {
                    InputStream in = conn.getInputStream();
                    java.io.FileOutputStream out = new java.io.FileOutputStream(gifFile);
                    byte[] buf = new byte[4096];
                    int len;
                    while ((len = in.read(buf)) != -1) {
                        out.write(buf, 0, len);
                    }
                    in.close();
                    out.close();
                    
                    mGifSearchHandler.post(() -> {
                        if (commitGifFile(gifFile, item.fullUrl)) addToGifHistory(item);
                    });
                } else {
                    mGifSearchHandler.post(() -> 
                        Toast.makeText(mContext, "Failed to download GIF", Toast.LENGTH_SHORT).show()
                    );
                }
            } catch (Exception e) {
                mGifSearchHandler.post(() -> 
                    Toast.makeText(mContext, "Unable to download this GIF. Check your connection and retry.", Toast.LENGTH_SHORT).show()
                );
            }
        }).start();
    }

    private boolean commitGifFile(File file, String fallbackUrl) {
        android.net.Uri contentUri = android.net.Uri.parse(
                "content://nabu.iris.keyboard.gifprovider/" + file.getName());
        return commitGifUri(contentUri, fallbackUrl);
    }

    /**
     * Prefer Android rich-content insertion. If the receiving editor rejects image/gif,
     * insert the original provider URL as a plain-text fallback instead.
     */
    private boolean commitGifUri(android.net.Uri contentUri, String fallbackUrl) {
        if (!(mContext instanceof LatinIME)) return false;
        LatinIME ime = (LatinIME) mContext;
        InputConnection connection = ime.getCurrentInputConnection();
        android.view.inputmethod.EditorInfo editorInfo = ime.getCurrentInputEditorInfo();
        if (connection == null || editorInfo == null) return false;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1 && supportsGifInsertion()) {
            android.view.inputmethod.InputContentInfo contentInfo =
                    new android.view.inputmethod.InputContentInfo(
                            contentUri,
                            new android.content.ClipDescription("GIF", new String[]{"image/gif"}),
                            null);
            try {
                if (connection.commitContent(
                        contentInfo,
                        InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,
                        null)) {
                    return true;
                }
            } catch (Exception ignored) {
                // Fall through to a URL when the editor refuses rich content.
            }
        }

        boolean insertedLink = fallbackUrl != null && !fallbackUrl.trim().isEmpty()
                && connection.commitText(fallbackUrl, 1);
        Toast.makeText(mContext,
                insertedLink
                        ? "This app cannot insert GIFs inline, so a GIF link was inserted."
                        : "This app does not support GIF insertion.",
                Toast.LENGTH_SHORT).show();
        return insertedLink;
    }

    public void onDestroy() {
        mRequestGeneration++;
        if (mGifSearchRunnable != null) {
            mGifSearchHandler.removeCallbacks(mGifSearchRunnable);
        }
        if (mGifScrollView != null && mGifScrollView.getViewTreeObserver().isAlive()) {
            mGifScrollView.getViewTreeObserver().removeOnScrollChangedListener(mGifScrollListener);
        }
        if (mGifItemsContainer != null) {
            mGifItemsContainer.removeAllViews();
        }
        clearGifCache();
    }

    public void applyTheming(int accentColor, boolean isDark, int textColor, int hintColor) {
        if (mGifPanel != null) {
            mGifPanel.setBackgroundColor(mController.getKeyboardBackgroundColor());
        }

        if (mGifSearchBarContainer != null) {
            boolean isFocused = (mController.getActiveInput() == mGifSearchInput);
            GradientDrawable barBg = new GradientDrawable();
            barBg.setShape(GradientDrawable.RECTANGLE);
            barBg.setCornerRadius(mController.dpToPx(19));
            barBg.setColor(isDark ? 0x18FFFFFF : 0x0A000000);
            barBg.setStroke(mController.dpToPx(1), isFocused ? accentColor : (isDark ? 0x26FFFFFF : 0x1C000000));
            mGifSearchBarContainer.setBackground(barBg);
        }

        updateProviderUi();
        if (mGifProviderBtn != null) mGifProviderBtn.setTextColor(accentColor);
        if (mGifProviderCredit != null) mGifProviderCredit.setTextColor(hintColor);

        if (mGifSearchIcon != null) {
            mGifSearchIcon.setColorFilter(accentColor);
        }
        if (mGifBackBtn != null) {
            mGifBackBtn.setColorFilter(textColor);
        }

        if (mGifSearchInput != null) {
            mGifSearchInput.setTextColor(textColor);
            mGifSearchInput.setHintTextColor(hintColor);
        }

        if (mGifClearBtn != null) {
            GradientDrawable clrBg = new GradientDrawable();
            clrBg.setShape(GradientDrawable.RECTANGLE);
            clrBg.setCornerRadius(mController.dpToPx(13));
            clrBg.setColor(0x18FF5252);
            clrBg.setStroke(mController.dpToPx(1), 0x33FF5252);
            mGifClearBtn.setBackground(clrBg);
            mGifClearBtn.setTextColor(0xFFFF5252);
        }

        styleReactionChip(mChipRecent, accentColor, isDark);
        styleReactionChip(mChipFavorites, accentColor, isDark);
        styleReactionChip(mChipTrending, accentColor, isDark);
        styleReactionChip(mChipLaugh, accentColor, isDark);
        styleReactionChip(mChipLove, accentColor, isDark);
        styleReactionChip(mChipClap, accentColor, isDark);
        styleReactionChip(mChipDance, accentColor, isDark);
        styleReactionChip(mChipCry, accentColor, isDark);
        styleReactionChip(mChipParty, accentColor, isDark);
        styleReactionChip(mChipWow, accentColor, isDark);
    }

    private void styleReactionChip(TextView v, int accentColor, boolean isDark) {
        if (v == null) return;
        v.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        GradientDrawable chipBg = new GradientDrawable();
        chipBg.setShape(GradientDrawable.RECTANGLE);
        chipBg.setCornerRadius(mController.dpToPx(13));
        chipBg.setColor(isDark ? 0x14FFFFFF : 0x08000000);
        chipBg.setStroke(mController.dpToPx(1), isDark ? 0x20FFFFFF : 0x14000000);
        v.setBackground(chipBg);
        v.setTextColor(isDark ? 0xCCFFFFFF : 0x88000000);
    }
}
