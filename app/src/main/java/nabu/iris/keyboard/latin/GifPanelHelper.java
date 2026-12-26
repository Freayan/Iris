/*
 * Copyright (C) 2026 Iris Keyboard Project
 * Licensed under the Apache License, Version 2.0
 */
package nabu.iris.keyboard.latin;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.LruCache;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputContentInfo;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import nabu.iris.keyboard.R;
import nabu.iris.keyboard.compat.PreferenceManagerCompat;
import nabu.iris.keyboard.latin.settings.Settings;

/** Drives the GIF browser: providers, categories, recents, favourites, paging and sending. */
public final class GifPanelHelper {
    private static final String PREF_RECENT = "pref_gif_history";
    private static final String PREF_FAVOURITES = "pref_gif_favorites";
    private static final String TAB_TRENDING = "Trending";
    private static final String TAB_RECENT = "Recent";
    private static final String TAB_FAVOURITES = "Favourites";
    private static final String[] TABS = { TAB_TRENDING, TAB_RECENT, TAB_FAVOURITES,
            "Laugh", "Love", "Clap", "Dance", "Cry", "Party", "Wow" };
    private static final int MAX_FULL_BYTES = 20 * 1024 * 1024;
    private static final int MAX_CACHED_FILES = 30;
    private static final ExecutorService sNetwork = Executors.newFixedThreadPool(2);

    private final ClipboardBarController mController;
    private final Context mContext;
    private final Handler mMain = new Handler(Looper.getMainLooper());

    private final View mPanel;
    private final View mBody;
    private final View mSearchBar;
    private final ImageView mSearchIcon;
    private final ImageView mBack;
    private final ImageView mClear;
    private final EditText mSearch;
    private final LinearLayout mChips;
    private final TextView mBanner;
    private final GridView mGrid;
    private final View mState;
    private final ProgressBar mProgress;
    private final ProgressBar mMoreProgress;
    private final TextView mStateText;
    private final TextView mStateAction;

    private final LruCache<String, byte[]> mCache = new LruCache<String, byte[]>(8 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, byte[] value) {
            return value.length;
        }
    };

    private final List<GifSearchEngine.GifItem> mItems = new ArrayList<>();
    private final Set<String> mFavouriteIds = new HashSet<>();
    private final GridAdapter mAdapter = new GridAdapter();

    private GifSearchEngine.Source mSource;
    private String mTab = TAB_TRENDING;
    private String mQuery = "";
    private String mNext;
    private boolean mLoading;
    /** Bumped on every new request so that late responses are dropped. */
    private int mGeneration;
    private int mAccent;
    private int mText;
    private boolean mDark;

    public GifPanelHelper(ClipboardBarController controller, View inputView) {
        mController = controller;
        mContext = controller.getContext();
        mPanel = inputView.findViewById(R.id.gif_panel);
        mBody = inputView.findViewById(R.id.gif_body);
        mSearchBar = inputView.findViewById(R.id.gif_search_bar_container);
        mSearchIcon = inputView.findViewById(R.id.gif_search_icon);
        mBack = inputView.findViewById(R.id.gif_back_btn);
        mClear = inputView.findViewById(R.id.gif_clear_btn);
        mSearch = inputView.findViewById(R.id.gif_search_input);
        mChips = inputView.findViewById(R.id.gif_chips_container);
        mBanner = inputView.findViewById(R.id.gif_banner);
        mGrid = inputView.findViewById(R.id.gif_grid);
        mState = inputView.findViewById(R.id.gif_state);
        mProgress = inputView.findViewById(R.id.gif_progress);
        mMoreProgress = inputView.findViewById(R.id.gif_more_progress);
        mStateText = inputView.findViewById(R.id.gif_state_text);
        mStateAction = inputView.findViewById(R.id.gif_state_action);

        mController.configureSimulatedInput(mSearch);
        mBack.setOnClickListener(v -> mController.handleBack());
        mClear.setOnClickListener(v -> {
            mSearch.setText("");
            selectTab(TAB_TRENDING);
        });
        mSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                mClear.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
            }
        });
        // Queries are only sent when the user presses search, never while typing.
        mSearch.setOnEditorActionListener((v, actionId, event) -> {
            submitSearch();
            return true;
        });
        mGrid.setAdapter(mAdapter);
        mGrid.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override public void onScrollStateChanged(AbsListView view, int state) {}
            @Override public void onScroll(AbsListView view, int first, int visible, int total) {
                if (total > 0 && first + visible >= total - 4 && mNext != null && !mLoading) {
                    fetch(true);
                }
            }
        });
    }

    public EditText getGifSearchInput() {
        return mSearch;
    }

    /** Hides everything but the search row while the keys are up. */
    void setCompact(boolean compact) {
        mBody.setVisibility(compact ? View.GONE : View.VISIBLE);
    }

    public void showGifPanel() {
        final boolean landscape = mContext.getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
        mGrid.setNumColumns(landscape ? 4 : 2);
        mSource = initialSource();
        mBanner.setVisibility(supportsGifInsertion() ? View.GONE : View.VISIBLE);
        mSearch.setText("");
        selectTab(TAB_TRENDING);
    }

    public void hideGifPanel() {
        mGeneration++;
        mLoading = false;
        mItems.clear();
        mAdapter.notifyDataSetChanged();
        // Detach the cells so their animations stop.
        mGrid.setAdapter(mAdapter);
        mCache.evictAll();
        mPanel.setVisibility(View.GONE);
    }

    void submitSearch() {
        final String query = mSearch.getText().toString().trim();
        mController.setActiveInput(null); // Back to the full-window grid.
        if (query.isEmpty()) {
            selectTab(TAB_TRENDING);
            return;
        }
        mTab = "";
        mQuery = query;
        styleChips();
        fetch(false);
    }

    private SharedPreferences prefs() {
        return PreferenceManagerCompat.getDeviceSharedPreferences(mContext);
    }

    private String key(GifSearchEngine.Source source) {
        return source.keyPref() == null ? "" : prefs().getString(source.keyPref(), "").trim();
    }

    private GifSearchEngine.Source initialSource() {
        final GifSearchEngine.Source saved =
                GifSearchEngine.find(prefs().getString("pref_gif_provider", "klipy"));
        if (saved != null && saved.unavailableReason() == null) return saved;
        for (GifSearchEngine.Source s : GifSearchEngine.SOURCES) {
            if (s.unavailableReason() == null && !key(s).isEmpty()) return s;
        }
        return GifSearchEngine.SOURCES[0];
    }

    private void selectSource(GifSearchEngine.Source source) {
        mSource = source;
        if (source.unavailableReason() == null) {
            prefs().edit().putString("pref_gif_provider", source.id()).apply();
        }
        if (TAB_RECENT.equals(mTab) || TAB_FAVOURITES.equals(mTab)) mTab = TAB_TRENDING;
        styleChips();
        fetch(false);
    }

    private void selectTab(String tab) {
        mTab = tab;
        mQuery = TAB_TRENDING.equals(tab) ? "" : tab.toLowerCase(java.util.Locale.ROOT);
        styleChips();
        if (TAB_RECENT.equals(tab) || TAB_FAVOURITES.equals(tab)) {
            showSaved();
        } else {
            fetch(false);
        }
    }

    private void showSaved() {
        mGeneration++;
        mLoading = false;
        mNext = null;
        final boolean recent = TAB_RECENT.equals(mTab);
        replaceItems(readList(recent ? PREF_RECENT : PREF_FAVOURITES));
        if (mItems.isEmpty()) {
            showMessage(recent ? "GIFs you send will appear here."
                    : "Tap the heart on a GIF to keep it here.", null, null);
        } else {
            mState.setVisibility(View.GONE);
        }
    }

    private void fetch(boolean more) {
        final int generation = ++mGeneration;
        final GifSearchEngine.Source source = mSource;
        if (!more) {
            mNext = null;
            replaceItems(new ArrayList<>());
        }
        if (source.unavailableReason() != null) {
            showMessage(source.unavailableReason(), null, null);
            return;
        }
        final String key = key(source);
        final String query = mQuery;
        final String cursor = more ? mNext : null;
        final boolean hq = Settings.readGifHighQuality(prefs());
        mLoading = true;
        if (more) {
            mMoreProgress.setVisibility(View.VISIBLE);
        } else {
            mState.setVisibility(View.VISIBLE);
            mProgress.setVisibility(View.VISIBLE);
            mStateText.setVisibility(View.GONE);
            mStateAction.setVisibility(View.GONE);
        }
        sNetwork.execute(() -> {
            final GifSearchEngine.Result result =
                    GifSearchEngine.fetch(source, key, hq, query, cursor);
            mMain.post(() -> {
                if (generation != mGeneration) return;
                mLoading = false;
                mMoreProgress.setVisibility(View.GONE);
                if (result.error != GifSearchEngine.Error.NONE) {
                    if (more) {
                        mNext = null; // Don't hammer a failing endpoint while scrolling.
                        toast("Couldn’t load more GIFs");
                    } else {
                        showError(result.error, source);
                    }
                    return;
                }
                mNext = result.next;
                mItems.addAll(result.items);
                mAdapter.notifyDataSetChanged();
                if (mItems.isEmpty()) {
                    showMessage("No GIFs found. Try a different search.", null, null);
                } else {
                    mState.setVisibility(View.GONE);
                }
            });
        });
    }

    private void showError(GifSearchEngine.Error error, GifSearchEngine.Source source) {
        final String name = source.label();
        switch (error) {
            case NO_KEY:
                showMessage(name + " needs a free API key. Add it under Settings › GIF search.",
                        "Open settings", v -> openSettings());
                break;
            case BAD_KEY:
                showMessage(name + " rejected your API key. Check it in Settings › GIF search.",
                        "Open settings", v -> openSettings());
                break;
            case RATE_LIMIT:
                showMessage(name + " is limiting requests for your key. Wait a moment.",
                        "Retry", v -> fetch(false));
                break;
            case NETWORK:
                showMessage("Can’t reach " + name + ". Check your connection.",
                        "Retry", v -> fetch(false));
                break;
            default:
                showMessage(name + " isn’t responding properly right now.",
                        "Retry", v -> fetch(false));
        }
    }

    private void showMessage(String text, String action, View.OnClickListener listener) {
        mState.setVisibility(View.VISIBLE);
        mProgress.setVisibility(View.GONE);
        mStateText.setVisibility(View.VISIBLE);
        mStateText.setText(text);
        mStateAction.setVisibility(action == null ? View.GONE : View.VISIBLE);
        mStateAction.setText(action);
        mStateAction.setOnClickListener(listener);
    }

    private void openSettings() {
        if (mContext instanceof LatinIME) ((LatinIME) mContext).launchSettings();
    }

    private void toast(String text) {
        Toast.makeText(mContext, text, Toast.LENGTH_SHORT).show();
    }

    private void replaceItems(List<GifSearchEngine.GifItem> items) {
        mFavouriteIds.clear();
        for (GifSearchEngine.GifItem f : readList(PREF_FAVOURITES)) mFavouriteIds.add(f.id);
        mItems.clear();
        mItems.addAll(items);
        mAdapter.notifyDataSetChanged();
        mGrid.setSelection(0);
    }

    private List<GifSearchEngine.GifItem> readList(String pref) {
        final List<GifSearchEngine.GifItem> list = new ArrayList<>();
        try {
            final JSONArray array = new JSONArray(prefs().getString(pref, "[]"));
            for (int i = 0; i < array.length(); i++) {
                final JSONObject o = array.getJSONObject(i);
                list.add(new GifSearchEngine.GifItem(o.getString("id"), o.getString("previewUrl"),
                        o.getString("fullUrl"), o.optInt("width", 200), o.optInt("height", 150)));
            }
        } catch (Exception e) {
            // A corrupt list is treated as empty.
        }
        return list;
    }

    /** Moves {@code item} to the front of a saved list, or removes it. */
    private void updateList(String pref, GifSearchEngine.GifItem item, boolean add, int max) {
        final List<GifSearchEngine.GifItem> list = readList(pref);
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i).id.equals(item.id)) list.remove(i);
        }
        if (add) list.add(0, item);
        try {
            final JSONArray array = new JSONArray();
            for (int i = 0; i < Math.min(max, list.size()); i++) {
                final GifSearchEngine.GifItem g = list.get(i);
                array.put(new JSONObject().put("id", g.id).put("previewUrl", g.previewUrl)
                        .put("fullUrl", g.fullUrl).put("width", g.width).put("height", g.height));
            }
            prefs().edit().putString(pref, array.toString()).apply();
        } catch (Exception e) {
            // Nothing useful to do; the list simply isn't updated.
        }
    }

    private File cacheFile(GifSearchEngine.GifItem item) {
        final String safe = item.id.replaceAll("[^A-Za-z0-9_-]", "_");
        return new File(new File(mContext.getCacheDir(), "gifs"), safe + ".gif");
    }

    private boolean supportsGifInsertion() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return false;
        if (!(mContext instanceof LatinIME)) return false;
        final EditorInfo info = ((LatinIME) mContext).getCurrentInputEditorInfo();
        if (info == null || info.contentMimeTypes == null) return false;
        for (String mime : info.contentMimeTypes) {
            if (ClipDescription.compareMimeTypes("image/gif", mime)) return true;
        }
        return false;
    }

    private void copyLink(GifSearchEngine.GifItem item) {
        final ClipboardManager clipboard =
                (ClipboardManager) mContext.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null) return;
        clipboard.setPrimaryClip(ClipData.newPlainText("GIF link", item.fullUrl));
        toast("GIF link copied");
    }

    private void send(final GifSearchEngine.GifItem item) {
        if (!supportsGifInsertion()) {
            copyLink(item);
            return;
        }
        toast("Sending GIF…");
        // Remember the field the tap happened in, so a slow download can't land elsewhere.
        final InputConnection target = ((LatinIME) mContext).getCurrentInputConnection();
        sNetwork.execute(() -> {
            final File file = cacheFile(item);
            final boolean ok = file.exists() || download(item.fullUrl, file);
            mMain.post(() -> {
                if (!ok) {
                    toast("Couldn’t download that GIF");
                } else if (target != ((LatinIME) mContext).getCurrentInputConnection()) {
                    toast("GIF not sent: the text field changed");
                } else if (commit(file)) {
                    updateList(PREF_RECENT, item, true, 20);
                } else {
                    copyLink(item);
                }
            });
        });
    }

    private static boolean download(String url, File file) {
        HttpURLConnection conn = null;
        try {
            final File dir = file.getParentFile();
            if (!dir.isDirectory() && !dir.mkdirs()) return false;
            prune(dir);
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(12000);
            conn.setReadTimeout(12000);
            if (conn.getResponseCode() != 200) return false;
            final byte[] data = GifSearchEngine.readAll(conn.getInputStream(), MAX_FULL_BYTES);
            // Write aside first so an interrupted write is never mistaken for a cached GIF.
            final File part = new File(dir, file.getName() + ".part");
            try (FileOutputStream out = new FileOutputStream(part)) {
                out.write(data);
            }
            return part.renameTo(file);
        } catch (Exception e) {
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static void prune(File dir) {
        final File[] files = dir.listFiles();
        if (files == null || files.length < MAX_CACHED_FILES) return;
        Arrays.sort(files, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
        for (int i = 0; i <= files.length - MAX_CACHED_FILES; i++) files[i].delete();
    }

    private boolean commit(File file) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return false;
        final LatinIME ime = (LatinIME) mContext;
        final InputConnection conn = ime.getCurrentInputConnection();
        if (conn == null) return false;
        try {
            final Uri uri = new Uri.Builder().scheme("content")
                    .authority("nabu.iris.keyboard.gifprovider").appendPath(file.getName()).build();
            return conn.commitContent(new InputContentInfo(uri,
                    new ClipDescription("GIF", new String[] { "image/gif" }), null),
                    InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null);
        } catch (Exception e) {
            return false;
        }
    }

    public void clearGifCache() {
        mCache.evictAll();
    }

    public void onDestroy() {
        mGeneration++;
        mCache.evictAll();
    }

    private int dp(float v) {
        return mController.dpToPx(v);
    }

    private GradientDrawable pill(int color) {
        final GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(20));
        d.setColor(color);
        return d;
    }

    private void styleChips() {
        mChips.removeAllViews();
        for (GifSearchEngine.Source s : GifSearchEngine.SOURCES) {
            addChip(s.label(), s == mSource, s.unavailableReason() != null, v -> selectSource(s));
        }
        final View divider = new View(mContext);
        divider.setBackgroundColor(mDark ? 0x33FFFFFF : 0x22000000);
        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(1), dp(20));
        lp.setMargins(dp(4), 0, dp(10), 0);
        mChips.addView(divider, lp);
        for (String tab : TABS) {
            addChip(tab, tab.equals(mTab), false, v -> {
                mSearch.setText("");
                selectTab(tab);
            });
        }
        mSearch.setHint(mSource == null || mSource.unavailableReason() != null
                ? "Search GIFs" : "Search " + mSource.label());
    }

    private void addChip(String label, boolean selected, boolean faded, View.OnClickListener l) {
        final TextView chip = new TextView(mContext);
        chip.setText(label);
        chip.setTextSize(13);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(14), 0, dp(14), 0);
        chip.setTextColor(selected ? mAccent : mText);
        chip.setAlpha(faded ? 0.5f : 1f);
        chip.setSelected(selected);
        chip.setBackground(pill(selected ? mController.getTranslucentColor(mAccent, 22)
                : (mDark ? 0x14FFFFFF : 0x0C000000)));
        chip.setOnClickListener(l);
        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(32));
        lp.setMarginEnd(dp(6));
        mChips.addView(chip, lp);
    }

    public void applyTheming(int accentColor, boolean isDark, int textColor, int hintColor) {
        mAccent = accentColor;
        mDark = isDark;
        mText = textColor;
        mPanel.setBackgroundColor(mController.getKeyboardBackgroundColor());
        mSearchBar.setBackground(pill(isDark ? 0x1AFFFFFF : 0x10000000));
        mSearch.setTextColor(textColor);
        mSearch.setHintTextColor(hintColor);
        mSearchIcon.setColorFilter(hintColor);
        mBack.setColorFilter(textColor);
        mClear.setColorFilter(textColor);
        mBanner.setTextColor(textColor);
        mStateText.setTextColor(textColor);
        mStateAction.setTextColor(accentColor);
        mStateAction.setBackground(pill(mController.getTranslucentColor(accentColor, 18)));
        mProgress.setIndeterminateTintList(ColorStateList.valueOf(accentColor));
        mMoreProgress.setIndeterminateTintList(ColorStateList.valueOf(accentColor));
        if (mSource != null) styleChips();
    }

    private final class GridAdapter extends BaseAdapter {
        @Override public int getCount() { return mItems.size(); }
        @Override public Object getItem(int position) { return mItems.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convert, ViewGroup parent) {
            FrameLayout cell = (FrameLayout) convert;
            if (cell == null) {
                cell = new FrameLayout(mContext);
                cell.setLayoutParams(new AbsListView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(104)));
                cell.addView(new GifView(mContext));
                final ImageView heart = new ImageView(mContext);
                heart.setPadding(dp(7), dp(7), dp(7), dp(7));
                final GradientDrawable scrim = new GradientDrawable();
                scrim.setShape(GradientDrawable.OVAL);
                scrim.setColor(0x66000000);
                heart.setBackground(scrim);
                heart.setFocusable(false);
                final FrameLayout.LayoutParams lp =
                        new FrameLayout.LayoutParams(dp(32), dp(32), Gravity.TOP | Gravity.END);
                lp.setMargins(dp(4), dp(4), dp(4), dp(4));
                cell.addView(heart, lp);
            }
            final GifSearchEngine.GifItem item = mItems.get(position);
            final GifView gif = (GifView) cell.getChildAt(0);
            final ImageView heart = (ImageView) cell.getChildAt(1);
            final File local = cacheFile(item);
            gif.load(local.exists() ? local.getAbsolutePath() : item.previewUrl, mCache);
            gif.setContentDescription("GIF " + (position + 1));
            gif.setOnClickListener(v -> send(item));
            gif.setOnLongClickListener(v -> {
                if (!TAB_RECENT.equals(mTab)) return false;
                updateList(PREF_RECENT, item, false, 20);
                showSaved();
                toast("Removed from recent");
                return true;
            });
            final boolean favourite = mFavouriteIds.contains(item.id);
            heart.setImageResource(favourite ? R.drawable.ic_heart_filled : R.drawable.ic_heart);
            heart.setContentDescription(favourite ? "Remove favourite" : "Add favourite");
            heart.setOnClickListener(v -> {
                updateList(PREF_FAVOURITES, item, !favourite, 100);
                if (favourite) mFavouriteIds.remove(item.id); else mFavouriteIds.add(item.id);
                if (TAB_FAVOURITES.equals(mTab)) showSaved(); else notifyDataSetChanged();
            });
            return cell;
        }
    }
}
