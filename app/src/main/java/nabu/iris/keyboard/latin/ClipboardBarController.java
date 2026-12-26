/*
 * Copyright (C) 2026 Latin IME Customizer
 */

package nabu.iris.keyboard.latin;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Vibrator;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputConnection;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

import nabu.iris.keyboard.R;
import nabu.iris.keyboard.compat.PreferenceManagerCompat;
import nabu.iris.keyboard.keyboard.KeyboardTheme;
import nabu.iris.keyboard.latin.settings.Settings;

/**
 * Controller managing the dynamic Utility Toolbar switcher and delegating specific overlays to sub-helpers.
 */
public final class ClipboardBarController {
    private static final String TAG = "ClipboardBarController";
    
    private final Context mContext;
    private final ClipboardHistoryManager mManager;
    private final OnItemClickListener mListener;
    private final Vibrator mVibrator;
    private final AiCopilotManager mAiManager;

    // View References
    private final View mInputView;
    private final View mKeyboardView;
    private final LinearLayout mUtilityToolbar;

    // ViewStubs for lazy inflation
    private android.view.ViewStub mClipboardStub;
    private android.view.ViewStub mAiStub;
    private android.view.ViewStub mAiSettingsStub;
    private android.view.ViewStub mEmojiStub;
    private android.view.ViewStub mGifStub;
    private android.view.ViewStub mTranslateStub;

    // Dynamically inflated panels
    private LinearLayout mClipboardPanel;
    private LinearLayout mAiPanel;
    private LinearLayout mAiSettingsPanel;
    private View mEmojiPanel;
    private View mGifPanel;
    private LinearLayout mTranslatePanel;

    // Toolbar Buttons (ImageView Vectors)
    private final ImageView mTbKeysBtn;
    private final ImageView mTbClipboardBtn;
    private final ImageView mTbAiBtn;
    private final ImageView mTbEmojiBtn;
    private final ImageView mTbGifBtn;
    private final ImageView mTbTranslateBtn;
    private final ImageView mTbSettingsBtn;
    
    // In-console AI config trigger (tune icon inside AI panel header)
    private ImageView mAiOpenSettingsBtn;

    // Sub-panel helpers (Lazy loaded)
    private final ClipboardSuggestionHelper mSuggestionHelper;
    private ClipboardPanelHelper mClipboardPanelHelper;
    private AiPanelHelper mAiPanelHelper;
    private AiSettingsHelper mAiSettingsHelper;
    private EmojiPanelHelper mEmojiPanelHelper;
    private GifPanelHelper mGifPanelHelper;
    private TranslationPanelHelper mTranslationPanelHelper;

    private EditText mActiveInput = null;

    private enum Mode { KEYS, CLIPBOARD, AI, AI_SETTINGS, EMOJI, GIF, TRANSLATE }
    private Mode mMode = Mode.KEYS;
    /** A panel text field is being edited, so the keys are shown below the panel. */
    private boolean mTyping;
    private boolean mToolbarHasButtons = true;
    private final android.widget.HorizontalScrollView mQuickBar;

    public interface OnItemClickListener {
        void onItemClick(String text);
    }

    public ClipboardBarController(Context context, View inputView, ClipboardHistoryManager manager, OnItemClickListener listener) {
        mContext = context;
        mInputView = inputView;
        mManager = manager;
        mListener = listener;

        mVibrator = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
        mAiManager = new AiCopilotManager(context);

        // Resolve Layout Elements
        mKeyboardView = inputView.findViewById(R.id.keyboard_view);
        mUtilityToolbar = inputView.findViewById(R.id.utility_toolbar);
        mQuickBar = inputView.findViewById(R.id.emoji_quick_bar);

        // Resolve ViewStubs for lazy panel inflation
        mClipboardStub = inputView.findViewById(R.id.clipboard_panel_stub);
        mAiStub = inputView.findViewById(R.id.ai_panel_stub);
        mAiSettingsStub = inputView.findViewById(R.id.ai_settings_panel_stub);
        mEmojiStub = inputView.findViewById(R.id.emoji_panel_stub);
        mGifStub = inputView.findViewById(R.id.gif_panel_stub);
        mTranslateStub = inputView.findViewById(R.id.translate_panel_stub);

        // Resolve Toolbar Button Views
        mTbKeysBtn = inputView.findViewById(R.id.tb_keys_btn);
        mTbClipboardBtn = inputView.findViewById(R.id.tb_clipboard_btn);
        mTbAiBtn = inputView.findViewById(R.id.tb_ai_btn);
        mTbEmojiBtn = inputView.findViewById(R.id.tb_emoji_btn);
        mTbGifBtn = inputView.findViewById(R.id.tb_gif_btn);
        mTbTranslateBtn = inputView.findViewById(R.id.tb_translate_btn);
        mTbSettingsBtn = inputView.findViewById(R.id.tb_settings_btn);

        // Initialize suggestion helper (uses toolbar chip)
        mSuggestionHelper = new ClipboardSuggestionHelper(this, inputView);

        // Attach Quick-Access Toolbar Click Actions
        if (mTbKeysBtn != null) {
            mTbKeysBtn.setOnClickListener(v -> showKeyboard());
        }
        if (mTbClipboardBtn != null) {
            mTbClipboardBtn.setOnClickListener(v -> {
                ensureClipboardPanel();
                if (mClipboardPanel != null && mClipboardPanel.getVisibility() == View.VISIBLE) {
                    showKeyboard();
                } else {
                    showClipboard();
                }
            });
        }
        if (mTbAiBtn != null) {
            mTbAiBtn.setOnClickListener(v -> {
                ensureAiPanel();
                if (mAiPanel != null && mAiPanel.getVisibility() == View.VISIBLE) {
                    showKeyboard();
                } else {
                    showAiCopilot();
                }
            });
            mTbAiBtn.setOnLongClickListener(v -> {
                ensureAiPanel();
                if (mAiPanelHelper != null) {
                    mAiPanelHelper.performAutoGrammarCorrection();
                }
                return true;
            });
        }
        if (mTbEmojiBtn != null) {
            mTbEmojiBtn.setOnClickListener(v -> {
                ensureEmojiPanel();
                if (mEmojiPanel != null && mEmojiPanel.getVisibility() == View.VISIBLE) {
                    showKeyboard();
                } else {
                    showEmojiPanel();
                }
            });
        }
        if (mTbGifBtn != null) {
            mTbGifBtn.setOnClickListener(v -> {
                ensureGifPanel();
                if (mGifPanel != null && mGifPanel.getVisibility() == View.VISIBLE) {
                    showKeyboard();
                } else {
                    showGifPanel();
                }
            });
        }
        if (mTbSettingsBtn != null) {
            mTbSettingsBtn.setOnClickListener(v -> launchSettings());
        }
        if (mTbTranslateBtn != null) {
            mTbTranslateBtn.setOnClickListener(v -> {
                ensureTranslatePanel();
                if (mTranslatePanel != null && mTranslatePanel.getVisibility() == View.VISIBLE) {
                    showKeyboard();
                } else {
                    showTranslatePanel();
                }
            });
        }

        showKeyboard();
    }

    public LinearLayout ensureClipboardPanel() {
        if (mClipboardPanel == null) {
            if (mClipboardStub != null) {
                mClipboardPanel = (LinearLayout) mClipboardStub.inflate();
                mClipboardStub = null;
            } else {
                mClipboardPanel = mInputView.findViewById(R.id.clipboard_panel);
            }
            if (mClipboardPanel != null && mClipboardPanelHelper == null) {
                mClipboardPanelHelper = new ClipboardPanelHelper(this, mInputView);
            }
        }
        return mClipboardPanel;
    }

    public LinearLayout ensureAiPanel() {
        if (mAiPanel == null) {
            if (mAiStub != null) {
                mAiPanel = (LinearLayout) mAiStub.inflate();
                mAiStub = null;
            } else {
                mAiPanel = mInputView.findViewById(R.id.ai_panel);
            }
            if (mAiPanel != null && mAiPanelHelper == null) {
                mAiPanelHelper = new AiPanelHelper(this, mInputView);
                mAiOpenSettingsBtn = mInputView.findViewById(R.id.ai_open_settings_btn);
                if (mAiOpenSettingsBtn != null) {
                    mAiOpenSettingsBtn.setOnClickListener(v -> showAiSettings());
                }
            }
        }
        return mAiPanel;
    }

    public LinearLayout ensureAiSettingsPanel() {
        if (mAiSettingsPanel == null) {
            if (mAiSettingsStub != null) {
                mAiSettingsPanel = (LinearLayout) mAiSettingsStub.inflate();
                mAiSettingsStub = null;
            } else {
                mAiSettingsPanel = mInputView.findViewById(R.id.ai_settings_panel);
            }
            if (mAiSettingsPanel != null && mAiSettingsHelper == null) {
                mAiSettingsHelper = new AiSettingsHelper(this, mInputView);
            }
        }
        return mAiSettingsPanel;
    }

    public View ensureEmojiPanel() {
        if (mEmojiPanel == null) {
            if (mEmojiStub != null) {
                mEmojiPanel = mEmojiStub.inflate();
                mEmojiStub = null;
            } else {
                mEmojiPanel = mInputView.findViewById(R.id.emoji_panel);
            }
            if (mEmojiPanel != null && mEmojiPanelHelper == null) {
                mEmojiPanelHelper = new EmojiPanelHelper(this, mInputView);
            }
        }
        return mEmojiPanel;
    }

    public View ensureGifPanel() {
        if (mGifPanel == null) {
            if (mGifStub != null) {
                mGifPanel = mGifStub.inflate();
                mGifStub = null;
            } else {
                mGifPanel = mInputView.findViewById(R.id.gif_panel);
            }
            if (mGifPanel != null && mGifPanelHelper == null) {
                mGifPanelHelper = new GifPanelHelper(this, mInputView);
            }
        }
        return mGifPanel;
    }

    public LinearLayout ensureTranslatePanel() {
        if (mTranslatePanel == null) {
            if (mTranslateStub != null) {
                mTranslatePanel = (LinearLayout) mTranslateStub.inflate();
                mTranslateStub = null;
            } else {
                mTranslatePanel = mInputView.findViewById(R.id.translate_panel);
            }
            if (mTranslatePanel != null && mTranslationPanelHelper == null) {
                mTranslationPanelHelper = new TranslationPanelHelper(this, mInputView);
            }
        }
        return mTranslatePanel;
    }

    // Accessors for helper delegates
    Context getContext() { return mContext; }
    ClipboardHistoryManager getClipboardHistoryManager() { return mManager; }
    OnItemClickListener getOnItemClickListener() { return mListener; }
    Vibrator getVibrator() { return mVibrator; }
    AiCopilotManager getAiManager() { return mAiManager; }
    View getKeyboardView() { return mKeyboardView; }
    EditText getActiveInput() { return mActiveInput; }
    
    private boolean isConfigField(EditText et) {
        if (mAiSettingsHelper == null) return false;
        return et == mAiSettingsHelper.getSetupGeminiKey()
                || et == mAiSettingsHelper.getSetupHostUrl()
                || et == mAiSettingsHelper.getSetupModelName()
                || et == mAiSettingsHelper.getSetupHeadersJson();
    }

    void setActiveInput(EditText et) {
        if (mActiveInput == et) return;
        EditText prev = mActiveInput;
        mActiveInput = et;
        if (prev != null) {
            prev.setCursorVisible(false);
            if (isConfigField(prev)) {
                styleConfigField(prev, false);
            }
        }
        if (mActiveInput != null) {
            mActiveInput.requestFocus();
            mActiveInput.setCursorVisible(true);
            if (isConfigField(mActiveInput)) {
                styleConfigField(mActiveInput, true);
            }
        }
        if (mTranslationPanelHelper != null) {
            mTranslationPanelHelper.updateInputContainerFocus();
        }
        if (mAiPanelHelper != null) {
            mAiPanelHelper.updateInputContainerFocus();
        }
        if (mMode != Mode.KEYS && mTyping != (et != null)) {
            mTyping = et != null;
            render();
        }
    }

    public static boolean handleInlineMath(InputConnection conn) {
        return InlineMathSolver.handleInlineMath(conn);
    }

    public String getMostRecentClipboardText() {
        try {
            android.content.ClipboardManager clipboard = (android.content.ClipboardManager) mContext.getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null && clipboard.hasPrimaryClip()) {
                android.content.ClipData clip = clipboard.getPrimaryClip();
                if (clip != null && clip.getItemCount() > 0) {
                    CharSequence text = clip.getItemAt(0).getText();
                    if (text != null && text.length() > 0) {
                        return text.toString();
                    }
                }
            }
        } catch (Exception e) {
            // Ignore system clipboard access errors
        }

        if (mManager != null) {
            List<ClipboardHistoryManager.ClipboardItem> items = mManager.getItems();
            if (items != null && !items.isEmpty()) {
                ClipboardHistoryManager.ClipboardItem mostRecent = null;
                for (ClipboardHistoryManager.ClipboardItem item : items) {
                    if (mostRecent == null || item.timestamp > mostRecent.timestamp) {
                        mostRecent = item;
                    }
                }
                if (mostRecent != null) {
                    return mostRecent.text;
                }
            }
        }
        return null;
    }

    public void showKeyboard() {
        setMode(Mode.KEYS);
        checkAndShowClipboardSuggestion();
    }

    public void showClipboard() {
        if (!Features.clipboard(mContext)) return;
        ensureClipboardPanel();
        hideClipboardSuggestion();
        setMode(Mode.CLIPBOARD);
        refresh();
    }

    public void showAiCopilot() {
        if (!Features.ai(mContext)) return;
        ensureAiPanel();
        hideClipboardSuggestion();
        setMode(Mode.AI);
    }

    public void showAiSettings() {
        ensureAiSettingsPanel();
        hideClipboardSuggestion();
        setMode(Mode.AI_SETTINGS);
        if (mAiSettingsHelper != null) mAiSettingsHelper.showAiSettings();
    }

    public void showEmojiPanel() {
        ensureEmojiPanel();
        hideClipboardSuggestion();
        setMode(Mode.EMOJI);
        if (mEmojiPanelHelper != null) mEmojiPanelHelper.open();
    }

    public void showTranslatePanel() {
        if (!Features.translate(mContext)) return;
        ensureTranslatePanel();
        hideClipboardSuggestion();
        setMode(Mode.TRANSLATE);
        // Focuses the source field, which brings the keys back underneath.
        if (mTranslationPanelHelper != null) mTranslationPanelHelper.showTranslatePanel();
    }

    public void showGifPanel() {
        if (!Features.gif(mContext)) return;
        ensureGifPanel();
        hideClipboardSuggestion();
        setMode(Mode.GIF);
        if (mGifPanelHelper != null) mGifPanelHelper.showGifPanel();
    }

    private View panelFor(Mode mode) {
        switch (mode) {
            case CLIPBOARD: return mClipboardPanel;
            case AI: return mAiPanel;
            case AI_SETTINGS: return mAiSettingsPanel;
            case EMOJI: return mEmojiPanel;
            case GIF: return mGifPanel;
            case TRANSLATE: return mTranslatePanel;
            default: return null;
        }
    }

    private void setMode(Mode mode) {
        final Mode old = mMode;
        mMode = mode;
        if (old != mode) {
            if (old == Mode.TRANSLATE && mTranslationPanelHelper != null) {
                mTranslationPanelHelper.hideTranslatePanel();
            }
            if (old == Mode.GIF && mGifPanelHelper != null) mGifPanelHelper.hideGifPanel();
        }
        setActiveInput(null);
        mTyping = false;
        render();
        final View panel = panelFor(mode);
        if (panel != null && old != mode) {
            panel.setAlpha(0f);
            panel.animate().alpha(1f).setDuration(120).start();
        }
    }

    /** Applies the current mode: which views are visible and how tall the panel is. */
    private void render() {
        final View active = panelFor(mMode);
        for (Mode mode : Mode.values()) {
            final View panel = panelFor(mode);
            if (panel != null) panel.setVisibility(panel == active ? View.VISIBLE : View.GONE);
        }
        if (mKeyboardView != null) {
            mKeyboardView.setVisibility(
                    mMode == Mode.KEYS || mTyping ? View.VISIBLE : View.GONE);
        }
        applyTheming();
        if (active != null) sizePanel(active);
        if (mGifPanelHelper != null) mGifPanelHelper.setCompact(mTyping);
        if (mEmojiPanelHelper != null) mEmojiPanelHelper.setCompact(mTyping);
        triggerLayoutRequest();
    }

    private int keyboardHeight() {
        if (mKeyboardView instanceof nabu.iris.keyboard.keyboard.KeyboardView) {
            final nabu.iris.keyboard.keyboard.KeyboardView kv =
                    (nabu.iris.keyboard.keyboard.KeyboardView) mKeyboardView;
            if (kv.getKeyboard() != null) {
                return kv.getKeyboard().mOccupiedHeight + kv.getPaddingTop()
                        + kv.getPaddingBottom();
            }
        }
        return dpToPx(230);
    }

    private void sizePanel(View panel) {
        // Remember the XML padding so the navigation-bar inset is not added twice.
        if (panel.getTag() == null) panel.setTag(panel.getPaddingBottom());
        final int basePadding = (Integer) panel.getTag();
        final int height;
        int inset = 0;
        if (mTyping) {
            int compact = mMode == Mode.GIF ? 52 : mMode == Mode.EMOJI ? 140
                    : mMode == Mode.AI ? 210 : 185;
            if (mContext.getResources().getConfiguration().orientation
                    == android.content.res.Configuration.ORIENTATION_LANDSCAPE) {
                compact = Math.min(compact, 120);
            }
            height = dpToPx(compact);
        } else {
            // Exactly the space the toolbar, emoji row and keys used, so nothing jumps.
            height = keyboardHeight()
                    + (mToolbarHasButtons ? dpToPx(40) : 0)
                    + (Features.emojiQuickBar(mContext) ? dpToPx(40) : 0);
            if (mKeyboardView != null) inset = mKeyboardView.getPaddingBottom();
        }
        panel.setPadding(panel.getPaddingLeft(), panel.getPaddingTop(), panel.getPaddingRight(),
                basePadding + inset);
        final ViewGroup.LayoutParams params = panel.getLayoutParams();
        params.height = height;
        panel.setLayoutParams(params);
    }

    /** Back steps out of one level: typing, then sub-screen, then the panel itself. */
    public boolean handleBack() {
        if (mMode == Mode.KEYS) return false;
        if (mTyping && mMode != Mode.TRANSLATE) {
            setActiveInput(null);
        } else if (mMode == Mode.AI_SETTINGS) {
            showAiCopilot();
        } else {
            showKeyboard();
        }
        return true;
    }

    public void hide() {
        showKeyboard();
    }

    public void show() {
        showClipboard();
    }

    public void refresh() {
        if (mClipboardPanelHelper != null) {
            mClipboardPanelHelper.refresh();
        }
    }

    public void clearGifCache() {
        if (mGifPanelHelper != null) {
            mGifPanelHelper.clearGifCache();
        }
    }

    public void checkAndShowClipboardSuggestion() {
        if (mSuggestionHelper != null) {
            mSuggestionHelper.checkAndShowClipboardSuggestion();
        }
    }

    public void hideClipboardSuggestion() {
        if (mSuggestionHelper != null) {
            mSuggestionHelper.hideClipboardSuggestion();
        }
    }

    /** True when a panel is open and the keys should stay hidden. */
    public boolean isKeyboardReplacingPanelOpen() {
        return mMode != Mode.KEYS && !mTyping;
    }

    public boolean isShown() {
        return mMode != Mode.KEYS;
    }

    /** True while key presses go to a text field inside a panel rather than to the app. */
    public boolean isCapturingInput() {
        return mMode != Mode.KEYS && mActiveInput != null;
    }

    public void moveCursor(int steps) {
        if (mActiveInput == null) return;
        final int target = mActiveInput.getSelectionEnd() + steps;
        mActiveInput.setSelection(
                Math.max(0, Math.min(mActiveInput.getText().length(), target)));
    }

    public void onDestroy() {
        if (mSuggestionHelper != null) mSuggestionHelper.onDestroy();
        if (mGifPanelHelper != null) mGifPanelHelper.onDestroy();
        if (mTranslationPanelHelper != null) mTranslationPanelHelper.onDestroy();
    }

    private void launchSettings() {
        if (mContext instanceof LatinIME) {
            ((LatinIME) mContext).launchSettings();
        }
    }

    void triggerLayoutRequest() {
        if (mUtilityToolbar != null) {
            mUtilityToolbar.post(() -> {
                mUtilityToolbar.requestLayout();
                View parent = (View) mUtilityToolbar.getParent();
                if (parent != null) {
                    parent.requestLayout();
                    if (parent.getParent() != null) {
                        ((View) parent.getParent()).requestLayout();
                    }
                }
            });
        }
    }

    private void highlightToolbarTab(String tabKey) {
        if (mTbKeysBtn == null) return;

        SharedPreferences prefs = PreferenceManagerCompat.getDeviceSharedPreferences(mContext);
        int customColor = Settings.readKeyboardColor(prefs, mContext);
        int backgroundColor = getKeyboardBackgroundColor();
        boolean isDark = isColorDark(backgroundColor);

        int normalColor = isDark ? 0xAAFFFFFF : 0x88000000;
        int activeColor = customColor;
        if (activeColor == 0 || isColorMonochromeOrTooDark(activeColor)) {
            activeColor = mContext.getResources().getColor(R.color.settings_accent);
        }

        styleToolbarButton(mTbKeysBtn, "keys".equals(tabKey), activeColor, isDark, normalColor);
        styleToolbarButton(mTbClipboardBtn, "clipboard".equals(tabKey), activeColor, isDark, normalColor);
        styleToolbarButton(mTbTranslateBtn, "translate".equals(tabKey), activeColor, isDark, normalColor);
        styleToolbarButton(mTbAiBtn, "ai".equals(tabKey), activeColor, isDark, normalColor);
        styleToolbarButton(mTbEmojiBtn, "emoji".equals(tabKey), activeColor, isDark, normalColor);
        styleToolbarButton(mTbGifBtn, "gif".equals(tabKey), activeColor, isDark, normalColor);
        styleToolbarButton(mTbSettingsBtn, false, activeColor, isDark, normalColor);
    }

    private void styleToolbarButton(ImageView view, boolean isActive, int accentColor, boolean isDark, int normalColor) {
        if (view == null) return;
        
        ViewGroup.LayoutParams params = view.getLayoutParams();
        if (params instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) params;
            lp.setMargins(dpToPx(6), dpToPx(3), dpToPx(6), dpToPx(3));
            view.setLayoutParams(lp);
        }

        view.setColorFilter(isActive ? accentColor : normalColor);

        GradientDrawable badge = new GradientDrawable();
        badge.setShape(GradientDrawable.RECTANGLE);
        badge.setCornerRadius(dpToPx(16));
        if (isActive) {
            badge.setColor(getTranslucentColor(accentColor, 24));
        } else {
            badge.setColor(Color.TRANSPARENT);
        }
        view.setBackground(badge);
    }

    private void updateToolbarLayout() {
        if (mUtilityToolbar == null) return;
        final SharedPreferences prefs = PreferenceManagerCompat.getDeviceSharedPreferences(mContext);
        final String defaults = "keys,clipboard,translate,ai,gif,emoji,settings";
        final String order = prefs.getString("pref_utility_button_order", defaults);
        mUtilityToolbar.removeAllViews();
        // Saved order first, then any button that order does not mention.
        for (String part : (order + "," + defaults).split(",")) {
            final String name = part.trim().toLowerCase(java.util.Locale.ROOT);
            final ImageView button;
            final boolean enabled;
            switch (name) {
                case "keys":
                    button = mTbKeysBtn;
                    enabled = prefs.getBoolean("pref_utility_show_keys", false);
                    break;
                case "clipboard": button = mTbClipboardBtn; enabled = Features.clipboard(mContext); break;
                case "translate": button = mTbTranslateBtn; enabled = Features.translate(mContext); break;
                case "ai": button = mTbAiBtn; enabled = Features.ai(mContext); break;
                case "gif": button = mTbGifBtn; enabled = Features.gif(mContext); break;
                case "emoji": button = mTbEmojiBtn; enabled = Features.emoji(mContext); break;
                case "settings":
                    button = mTbSettingsBtn;
                    enabled = prefs.getBoolean("pref_utility_show_settings", true);
                    break;
                default: continue;
            }
            if (enabled && button != null && button.getParent() == null) {
                button.setVisibility(View.VISIBLE);
                mUtilityToolbar.addView(button);
            }
        }
        mToolbarHasButtons = mUtilityToolbar.getChildCount() > 0;
        mUtilityToolbar.setVisibility(
                mToolbarHasButtons && mMode == Mode.KEYS ? View.VISIBLE : View.GONE);
        highlightToolbarTab(""); // Tints the icons; no tab is active while the keys show.
        updateEmojiQuickBar(prefs);
    }

    private void updateEmojiQuickBar(SharedPreferences prefs) {
        if (mQuickBar == null) return;
        final boolean show = Features.emojiQuickBar(mContext) && mMode == Mode.KEYS;
        mQuickBar.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show) return;
        final String list = prefs.getString("pref_emoji_list",
                "❤️,😂,🔥,👍,😊,✨,🙏,🎉,😍,🥺,👏,💯");
        if (list.equals(mQuickBar.getTag())) return;
        mQuickBar.setTag(list);
        final LinearLayout row = (LinearLayout) mQuickBar.getChildAt(0);
        row.removeAllViews();
        for (String raw : list.split(",")) {
            final String emoji = raw.trim();
            if (emoji.isEmpty()) continue;
            final TextView key = new TextView(mContext);
            key.setText(emoji);
            key.setTextSize(22);
            key.setGravity(android.view.Gravity.CENTER);
            key.setOnClickListener(v -> mListener.onItemClick(emoji));
            row.addView(key, new LinearLayout.LayoutParams(dpToPx(44), dpToPx(40)));
        }
    }

    public void applyTheming() {
        updateToolbarLayout();

        SharedPreferences prefs = PreferenceManagerCompat.getDeviceSharedPreferences(mContext);
        int customColor = Settings.readKeyboardColor(prefs, mContext);
        int backgroundColor = getKeyboardBackgroundColor();
        boolean isDark = isColorDark(backgroundColor);

        int accentColor = customColor;
        if (accentColor == 0 || isColorMonochromeOrTooDark(accentColor)) {
            accentColor = mContext.getResources().getColor(R.color.settings_accent);
        }
        int textColor = isDark ? 0xFFE0E0E0 : 0xFF333333;
        int hintColor = isDark ? 0x66FFFFFF : 0x66000000;

        if (mUtilityToolbar != null) {
            int tbBgColor = prefs.getInt("pref_utility_background_color", backgroundColor);
            if (tbBgColor == 0) {
                tbBgColor = backgroundColor;
            }
            GradientDrawable tbBg = new GradientDrawable();
            tbBg.setShape(GradientDrawable.RECTANGLE);
            tbBg.setColor(tbBgColor);
            mUtilityToolbar.setBackground(tbBg);
        }

        if (mClipboardPanelHelper != null) mClipboardPanelHelper.applyTheming();
        if (mQuickBar != null) mQuickBar.setBackgroundColor(backgroundColor);
        for (int id : new int[] { R.id.ai_back_btn, R.id.translate_back_btn }) {
            final ImageView back = mInputView.findViewById(id);
            if (back != null) {
                back.setColorFilter(textColor);
                back.setOnClickListener(v -> handleBack());
            }
        }
        if (mAiPanelHelper != null) mAiPanelHelper.applyTheming(accentColor, isDark);
        if (mAiSettingsHelper != null) mAiSettingsHelper.applyTheming(accentColor, isDark, textColor, hintColor);
        if (mTranslationPanelHelper != null) mTranslationPanelHelper.applyTheming(accentColor, isDark, textColor, hintColor);
        if (mEmojiPanelHelper != null) mEmojiPanelHelper.applyTheming(accentColor, isDark);
        if (mGifPanelHelper != null) mGifPanelHelper.applyTheming(accentColor, isDark, textColor, hintColor);
        if (mSuggestionHelper != null) mSuggestionHelper.applyTheming(accentColor, isDark);
    }

    public boolean onCodeInput(final int codePoint) {
        if (mActiveInput == null || !isShown()) {
            return false;
        }
        if (!isViewOrParentVisible(mActiveInput)) {
            return false;
        }

        if (codePoint == '=') {
            if (InlineMathSolver.handleInlineMathForSimulatedInput(mActiveInput)) {
                return true;
            }
        }

        if (codePoint == -5) { // Backspace
            String text = mActiveInput.getText().toString();
            if (text.length() > 0) {
                int selStart = mActiveInput.getSelectionStart();
                int selEnd = mActiveInput.getSelectionEnd();
                if (selStart >= 0 && selEnd >= 0 && selStart != selEnd) {
                    int min = Math.min(selStart, selEnd);
                    int max = Math.max(selStart, selEnd);
                    String newText = text.substring(0, min) + text.substring(max);
                    mActiveInput.setText(newText);
                    mActiveInput.setSelection(min);
                } else if (selStart > 0) {
                    String newText = text.substring(0, selStart - 1) + text.substring(selStart);
                    mActiveInput.setText(newText);
                    mActiveInput.setSelection(selStart - 1);
                } else {
                    mActiveInput.setText(text.substring(0, text.length() - 1));
                    mActiveInput.setSelection(mActiveInput.getText().length());
                }
            }
            return true;
        }

        if (codePoint == '\n') { // Enter
            if (mAiPanelHelper != null && mActiveInput == mAiPanelHelper.getAiPromptInput()) {
                mAiPanelHelper.runAiPrompt(mAiPanelHelper.getAiPromptInput().getText().toString());
                mAiPanelHelper.getAiPromptInput().setText("");
                setActiveInput(null); // Show the answer in the full-window workspace.
            } else if (mGifPanelHelper != null && mActiveInput == mGifPanelHelper.getGifSearchInput()) {
                mGifPanelHelper.submitSearch();
            } else if (mEmojiPanelHelper != null && mActiveInput == mEmojiPanelHelper.getSearchInput()) {
                setActiveInput(null);
            } else if (mTranslationPanelHelper != null && mActiveInput == mTranslationPanelHelper.getTranslateInput()) {
                mTranslationPanelHelper.triggerTranslation();
            } else if (mAiSettingsHelper != null && (mActiveInput == mAiSettingsHelper.getSetupGeminiKey()
                    || mActiveInput == mAiSettingsHelper.getSetupHostUrl()
                    || mActiveInput == mAiSettingsHelper.getSetupModelName()
                    || mActiveInput == mAiSettingsHelper.getSetupHeadersJson())) {
                if (mAiSettingsHelper.getSetupSaveBtn() != null && mAiSettingsHelper.getSetupSaveBtn().isEnabled()) {
                    mAiSettingsHelper.getSetupSaveBtn().performClick();
                }
            }
            return true;
        }

        if (codePoint < 0) {
            return false;
        }

        String textToAppend = new String(Character.toChars(codePoint));
        String text = mActiveInput.getText().toString();
        int selStart = mActiveInput.getSelectionStart();
        int selEnd = mActiveInput.getSelectionEnd();
        if (selStart >= 0 && selEnd >= 0) {
            int min = Math.min(selStart, selEnd);
            int max = Math.max(selStart, selEnd);
            String newText = text.substring(0, min) + textToAppend + text.substring(max);
            mActiveInput.setText(newText);
            mActiveInput.setSelection(min + textToAppend.length());
        } else {
            mActiveInput.append(textToAppend);
            mActiveInput.setSelection(mActiveInput.getText().length());
        }
        return true;
    }

    public boolean onTextInput(final String rawText) {
        if (mActiveInput == null || !isShown()) {
            return false;
        }
        if (!isViewOrParentVisible(mActiveInput)) {
            return false;
        }

        String text = mActiveInput.getText().toString();
        int selStart = mActiveInput.getSelectionStart();
        int selEnd = mActiveInput.getSelectionEnd();
        if (selStart >= 0 && selEnd >= 0) {
            int min = Math.min(selStart, selEnd);
            int max = Math.max(selStart, selEnd);
            String newText = text.substring(0, min) + rawText + text.substring(max);
            mActiveInput.setText(newText);
            mActiveInput.setSelection(min + rawText.length());
        } else {
            mActiveInput.append(rawText);
            mActiveInput.setSelection(mActiveInput.getText().length());
        }
        return true;
    }

    // Helper utilities for sub-controllers
    int dpToPx(int dp) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                dp,
                mContext.getResources().getDisplayMetrics()
        );
    }

    int dpToPx(float dp) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                dp,
                mContext.getResources().getDisplayMetrics()
        );
    }

    int getTranslucentColor(int color, int alphaPercent) {
        int alpha = (int) (255 * (alphaPercent / 100.0));
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    boolean isColorMonochromeOrTooDark(int color) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        return hsv[1] < 0.15f || hsv[2] < 0.20f;
    }

    int getKeyboardBackgroundColor() {
        SharedPreferences prefs = PreferenceManagerCompat.getDeviceSharedPreferences(mContext);
        int customColor = Settings.readKeyboardColor(prefs, mContext);

        if (mKeyboardView != null) {
            android.graphics.drawable.Drawable kbBg = mKeyboardView.getBackground();
            if (kbBg instanceof android.graphics.drawable.ColorDrawable) {
                return ((android.graphics.drawable.ColorDrawable) kbBg).getColor();
            } else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q
                    && kbBg instanceof android.graphics.drawable.ColorStateListDrawable) {
                android.content.res.ColorStateList csl = ((android.graphics.drawable.ColorStateListDrawable) kbBg).getColorStateList();
                if (csl != null) {
                    return csl.getDefaultColor();
                }
            }
        }

        if (customColor != 0 && customColor != Color.TRANSPARENT) {
            return customColor;
        }

        int defaultColor = Settings.readKeyboardDefaultColor(mContext);
        if (defaultColor != 0 && defaultColor != Color.TRANSPARENT) {
            return defaultColor;
        }

        int backgroundColor = 0xFF121212;
        TypedValue typedValue = new TypedValue();
        if (mContext.getTheme().resolveAttribute(android.R.attr.colorBackground, typedValue, true)) {
            backgroundColor = typedValue.data;
        }
        return backgroundColor;
    }

    boolean isColorDark(int color) {
        double darkness = 1 - (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255.0;
        return darkness >= 0.5;
    }

    boolean isViewOrParentVisible(View view) {
        if (view == null) return false;
        View current = view;
        while (current != null) {
            if (current.getVisibility() != View.VISIBLE) {
                return false;
            }
            if (current.getParent() instanceof View) {
                current = (View) current.getParent();
            } else {
                break;
            }
        }
        return true;
    }

    void styleConfigField(EditText et, boolean isActive) {
        if (et == null) return;
        SharedPreferences prefs = PreferenceManagerCompat.getDeviceSharedPreferences(mContext);
        int customColor = Settings.readKeyboardColor(prefs, mContext);
        int backgroundColor = getKeyboardBackgroundColor();
        boolean isDark = isColorDark(backgroundColor);
        
        int accentColor = customColor;
        if (accentColor == 0 || isColorMonochromeOrTooDark(accentColor)) {
            accentColor = mContext.getResources().getColor(R.color.settings_accent);
        }
        
        et.setTextColor(isDark ? 0xFFEEEEEE : 0xFF222222);
        et.setHintTextColor(isDark ? 0x55FFFFFF : 0x55000000);
        
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dpToPx(12));
        bg.setColor(isDark ? 0x14FFFFFF : 0x08000000);
        
        if (isActive) {
            bg.setStroke(dpToPx(1.5f), accentColor);
        }
        et.setBackground(bg);
    }

    void styleToolChip(TextView v, int accentColor, boolean isDark) {
        if (v == null) return;
        v.setTextSize(10.0f);
        v.setTextColor(accentColor);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dpToPx(16));
        bg.setColor(getTranslucentColor(accentColor, 12));
        v.setBackground(bg);
    }

    void configureSimulatedInput(EditText et) {
        if (et == null) return;
        et.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        et.setFocusable(true);
        et.setFocusableInTouchMode(true);
        et.setShowSoftInputOnFocus(false);
        et.setCursorVisible(true);
        et.setBackground(null);
        et.setOnClickListener(v -> setActiveInput(et));
        // A touch listener also works when the field already has focus, or has none yet.
        et.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == android.view.MotionEvent.ACTION_UP) setActiveInput(et);
            return false;
        });
    }
}
