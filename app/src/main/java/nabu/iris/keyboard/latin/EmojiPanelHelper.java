/*
 * Copyright (C) 2026 Iris Keyboard Project
 * Licensed under the Apache License, Version 2.0
 */
package nabu.iris.keyboard.latin;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputConnection;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import nabu.iris.keyboard.R;
import nabu.iris.keyboard.compat.PreferenceManagerCompat;
import nabu.iris.keyboard.latin.common.Constants;
import nabu.iris.keyboard.latin.settings.Settings;
import nabu.iris.keyboard.latin.settings.SettingsValues;

/** Full-window emoji browser with recents, categories and offline search. */
public final class EmojiPanelHelper {
    private static final String PREF_RECENT = "pref_emoji_recent";
    private static final int MAX_RECENT = 32;
    private static final String[] CATEGORIES =
            { "recent", "sticky", "smileys", "people", "animals", "food", "activities",
              "objects", "symbols" };
    private static final String[] ICONS =
            { "🕘", "📌", "😀", "👋", "🐶", "🍕", "⚽", "💡", "❤️" };
    /** Everyday words that the official Unicode names do not use. */
    private static final String[][] SYNONYMS = {
            { "😂", "laugh lol haha funny" }, { "🤣", "laugh lol rofl haha funny" },
            { "❤️", "love heart" }, { "😍", "love heart eyes" }, { "🥰", "love" },
            { "😭", "cry sad" }, { "😢", "sad cry" }, { "😊", "happy smile" },
            { "😀", "happy smile" }, { "😡", "angry mad" }, { "👍", "like yes ok" },
            { "👎", "dislike no" }, { "🙏", "thanks please pray" }, { "🔥", "lit hot" },
            { "🎉", "party celebrate congrats" }, { "👏", "clap applause" },
            { "🤔", "think hmm" }, { "💯", "hundred perfect" }, { "😎", "cool" } };
    private static final String EMOJIS_STICKY_DEFAULT = "❤️,😂,🔥,👍,😊,✨,🙏,🎉,😍,🥺,👏,💯,🤣,😎,🥳,🥰,🤔,💀,🙌,😭,🚀";
    private static final String EMOJIS_SMILEYS = "😀,😁,😂,🤣,😃,😄,😅,😆,😉,😊,😋,😎,😍,😘,🥰,😗,😙,😚,🙂,🤗,🤩,🤔,🤨,😐,😑,😶,🙄,😏,😣,😥,😮,🤐,😯,😪,😫,🥱,😴,😌,😛,😜,🤪,😝,🤤,😒,😓,😔,😕,🙃,🫠,🤑,😲,☹️,🙁,😖,😞,😟,😤,😢,😭,😦,😧,😨,😩,🤯,😬,😮‍💨,😰,😱,🥵,🥶,😳,😵,😵‍💫,🥴,😠,😡,🤬,😷,🤒,🤕,🤢,🤮,🤧,😇,🥳,🥸,🥺,🥹,🤠,🤡,👻,💀,☠️,👽,👾,🤖,🎃";
    private static final String EMOJIS_PEOPLE = "👍,👎,👏,🙌,👐,🤲,🤝,🙏,✌️,🤞,🤟,🤘,🤙,👈,👉,👆,🖕,👇,☝️,🖐️,✋,🖖,👋,✍️,💪,🦾,🦿,🦵,🦶,👂,🦻,👃,🧠,🫀,🫁,🦷,🦴,👀,👁️,👅,👄,💋,🫂,👶,👧,🧒,👦,👩,🧑,👨,👩‍🦱,🧑‍🦱,👨‍🦱,👩‍🦰,🧑‍🦰,👨‍🦰,👱‍♀️,👱,👱‍♂️,👩‍🦳,🧑‍🦳,👨‍🦳,👩‍🦲,🧑‍🦲,👨‍🦲,🧔‍♀️,🧔,🧔‍♂️";
    private static final String EMOJIS_ANIMALS = "🐶,🐱,🐭,🐹,🐰,🦊,🐻,🐼,🐻‍❄️,🐨,🐯,🦁,🐮,🐷,🐽,🐸,🐵,🙈,🙉,🙊,🐒,🐔,🐧,🐦,🐤,🐣,🐥,🦆,🦅,🦉,🦇,🐺,🐗,🐴,🦄,🐝,🪱,🐛,🦋,🐌,🐞,🐜,🪰,🪲,🪳,🦟,🦗,🕷️,🕸️,🦂,🐢,🐍,🦎,🦖,🦕,🐙,🦑,🦐,🦞,🦀,🐡,🐠,🐟,🐬,🐳,🐋,🦈,🦭,🐊,🐅,🐆,🦓,🦍,🦧,🦣,🐘,🦛,🦏,🐪,🐫,🦒,🦘,🦬,🐃,🐂,🐄,🐎,🐖,🐏,🐑,🦙,🐐,🦌,🐕,🐩,🦮,🐕‍🦺,🐈,🐈‍⬛,🐓,🦃,🦚,🦜,🦢,🦩,🕊️,🐇,🦝,🦨,🦡,🦫,🦦,🦥,🐁,🐀,🐿️,🦔,🌲,🌳,🌴,🌵,🌾,🌿,☘️,🍀,🍁,🍂,🍃,🍄,🌰,🐚,🪨";
    private static final String EMOJIS_FOOD = "🍏,🍎,🍐,🍊,🍋,🍌,🍉,🍇,🍓,🫐,🍈,🍒,🍑,🥭,🍍,🥥,🥝,🍅,🍆,🥑,🥦,🥬,🥒,🌶️,🫑,🌽,🥕,🫒,🧄,🧅,🥔,🍠,🥐,🥯,🍞,🥖,🥨,🧀,🥚,🍳,🧈,🥞,🧇,🥓,🥩,🍗,🍖,🌭,🍔,🍟,🍕,🫓,🥪,🥙,🧆,🌮,🌯,🫔,🥗,🥘,🫕,🥫,🍝,🍜,🍲,🍛,🍣,🍱,🥟,🦪,🍤,🍙,🍚,🍘,🍥,🥠,🥮,🍢,🍡,🍧,🍨,🍦,🥧,🧁,🍰,🎂,🍮,🍭,🍬,🍫,🍿,🍩,🍪,🥜,🍯,🥛,🍼,☕,🫖,🍵,🍶,🍾,🍷,🍸,🍹,🍺,🍻,🥂,🥃,🧃,🧉,🧊";
    private static final String EMOJIS_ACTIVITIES = "⚽,🏀,🏈,⚾,🥎,🎾,🏐,🏉,🥏,🎱,🪀,🏓,🏸,🏒,🏑,🥍,🏏,🪃,🥅,⛳,🪁,🏹,🎣,🤿,🥊,🥋,🎽,🛹,🛼,🛷,⛸️,🥌,🎿,⛷️,🏂,🪂,🏋️‍♀️,🏋️,🏋️‍♂️,🤼‍♀️,🤼,🤼‍♂️,🤸‍♀️,🤸,🤸‍♂️,⛹️‍♀️,⛹️,⛹️‍♂️,🤺,🤾‍♀️,🤾,🤾‍♂️,🏌️‍♀️,🏌️,🏌️‍♂️,🏇,🧘‍♀️,🧘,🧘‍♂️,🏄‍♀️,🏄,🏄‍♂️,🏊‍♀️,🏊,🏊‍♂️,🤽‍♀️,🤽,🤽‍♂️,🚣‍♀️,🚣,🚣‍♂️,🧗‍♀️,🧗,🧗‍♂️,🚵‍♀️,🚵,🚵‍♂️,🚴‍♀️,🚴,🚴‍♂️,🏆,🥇,🥈,🥉,🏅,🎖️,🏵️,🎗️,🎫,🎟️,🎪,🤹,🎭,🩰,🎨,🎬,🎤,🎧,🎼,🎹,🥁,🪘,🎷,🎺,🪗,🎸,🪕,🎻,🎲,♟️,🎯,🎳,🎮,🎰,🧩";
    private static final String EMOJIS_OBJECTS = "💡,🔦,🕯️,📱,💻,⌨️,🖥️,🖨️,🖱️,🔋,🔌,💸,💵,🪙,💎,🔥,✨,🌟,⭐,🌈,⚡,❄️,☀️,🌙,⌚,📷,📸,📹,📼,🔍,🔎,🔮,🧿,🪬,📿,💈,⚗️,🔭,🔬,🕳️,🩹,🩺,💊,💉,🩸,🧬,🚪,🛗,🪞,🪟,🛏️,🛋️,🪑,🚽,🪠,🚿,🛁,🪤,🪒,🧴,🧷,🧹,🧺,🧻,🪣,🧼,🪥,🧽,🧯,🛒,🚬,⚰️,🪦,⚱️";
    private static final String EMOJIS_SYMBOLS = "❤️,🧡,💛,💚,💙,💜,🖤,🤍,🤎,💔,❤️‍🔥,❤️‍🩹,❣️,💕,💞,💓,💗,💖,💘,💝,💟,☮️,✝️,☪️,🕉️,☸️,✡️,🔯,🕎,☯️,☦️,🛐,⛎,♈,♉,♊,♋,♌,♍,♎,♏,♐,♑,♒,♓,🆔,⚛️,🈳,🈹,☢️,☣️,📴,📳,🈶,🈚,🈸,🈺,🈷️,✴️,VS,💮,🉐,㊙️,祝,㊗️,🈴,🈵,🈲,🅰️,🅱️,🆎,🆑,🅾️,🆘,❌,⭕,🛑,⛔,📛,🚫,💯,💢,♨️,🚷,🚯,🚳,🚱,🔞,📵,🚭,❗,❕,❓,❔,‼️,⁉️,🔅,🔆,〽️,⚠️,🚸,🔱,⚜️,🔰,♻️,✅,🈯,💹,❇️,✳️,❎,🌐,💠,Ⓜ️,🩵,🩶,🩷";

    private final ClipboardBarController mController;
    private final Context mContext;
    private final View mPanel;
    private final View mCategoryScroll;
    private final LinearLayout mCategoryRow;
    private final View mSearchBar;
    private final EditText mSearch;
    private final ImageView mBack;
    private final ImageView mDelete;
    private final GridView mGrid;
    private final TextView mEmpty;
    private final List<String> mShown = new ArrayList<>();
    private final GridAdapter mAdapter = new GridAdapter();
    private final Handler mRepeat = new Handler(Looper.getMainLooper());
    private final Runnable mRepeatDelete = new Runnable() {
        @Override
        public void run() {
            delete();
            mRepeat.postDelayed(this, 60);
        }
    };
    /** Lazily built "emoji -> searchable words" table. */
    private List<String[]> mIndex;
    private String mCategory = "smileys";
    private int mAccent;
    private int mText;

    public EmojiPanelHelper(ClipboardBarController controller, View inputView) {
        mController = controller;
        mContext = controller.getContext();
        mPanel = inputView.findViewById(R.id.emoji_panel);
        mCategoryScroll = inputView.findViewById(R.id.emoji_category_scroll);
        mCategoryRow = inputView.findViewById(R.id.emoji_category_container);
        mSearchBar = inputView.findViewById(R.id.emoji_search_bar);
        mSearch = inputView.findViewById(R.id.emoji_search_input);
        mBack = inputView.findViewById(R.id.emoji_back_btn);
        mDelete = inputView.findViewById(R.id.emoji_delete_btn);
        mGrid = inputView.findViewById(R.id.emoji_grid);
        mEmpty = inputView.findViewById(R.id.emoji_empty);
        mGrid.setAdapter(mAdapter);
        mGrid.setEmptyView(mEmpty);
        mController.configureSimulatedInput(mSearch);
        mSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                refresh();
            }
        });
        mBack.setOnClickListener(v -> mController.handleBack());
        mDelete.setOnClickListener(v -> delete()); // Accessibility and hardware activation.
        mDelete.setOnTouchListener((v, event) -> {
            final int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                v.setPressed(true);
                delete();
                mRepeat.postDelayed(mRepeatDelete, 400);
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                v.setPressed(false);
                mRepeat.removeCallbacks(mRepeatDelete);
            }
            return true;
        });
    }

    public EditText getSearchInput() {
        return mSearch;
    }

    /** Opens on recently used emoji, or smileys the first time. */
    public void open() {
        mSearch.setText("");
        mCategory = recent().isEmpty() ? "smileys" : "recent";
        styleCategories();
        refresh();
    }

    void setCompact(boolean compact) {
        mCategoryScroll.setVisibility(compact ? View.GONE : View.VISIBLE);
    }

    private SharedPreferences prefs() {
        return PreferenceManagerCompat.getDeviceSharedPreferences(mContext);
    }

    private List<String> split(String list) {
        final List<String> out = new ArrayList<>();
        for (String raw : list.split(",")) {
            if (!raw.trim().isEmpty()) out.add(raw.trim());
        }
        return out;
    }

    private List<String> recent() {
        return split(prefs().getString(PREF_RECENT, ""));
    }

    private List<String> category(String name) {
        switch (name) {
            case "recent": return recent();
            case "sticky": {
                final SettingsValues values = Settings.getInstance().getCurrent();
                return split(values != null && values.mEmojiList != null
                        && !values.mEmojiList.trim().isEmpty()
                        ? values.mEmojiList : EMOJIS_STICKY_DEFAULT);
            }
            case "people": return split(EMOJIS_PEOPLE);
            case "animals": return split(EMOJIS_ANIMALS);
            case "food": return split(EMOJIS_FOOD);
            case "activities": return split(EMOJIS_ACTIVITIES);
            case "objects": return split(EMOJIS_OBJECTS);
            case "symbols": return split(EMOJIS_SYMBOLS);
            default: return split(EMOJIS_SMILEYS);
        }
    }

    private void refresh() {
        final String query = mSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
        mShown.clear();
        mShown.addAll(query.isEmpty() ? category(mCategory) : search(query));
        mEmpty.setText(query.isEmpty() ? "Emoji you use will appear here." : "No matching emoji");
        mAdapter.notifyDataSetChanged();
        mGrid.setSelection(0);
    }

    private List<String> search(String query) {
        if (mIndex == null) {
            final Set<String> all = new LinkedHashSet<>();
            for (int i = 2; i < CATEGORIES.length; i++) all.addAll(category(CATEGORIES[i]));
            mIndex = new ArrayList<>();
            for (String emoji : all) {
                final String name = Character.getName(emoji.codePointAt(0));
                final StringBuilder words =
                        new StringBuilder(name == null ? "" : name.toLowerCase(Locale.ROOT));
                for (String[] synonym : SYNONYMS) {
                    if (synonym[0].equals(emoji)) words.append(' ').append(synonym[1]);
                }
                mIndex.add(new String[] { emoji, words.toString() });
            }
        }
        final String[] terms = query.split("\\s+");
        final List<String> out = new ArrayList<>();
        outer:
        for (String[] entry : mIndex) {
            for (String term : terms) {
                if (!entry[1].contains(term)) continue outer;
            }
            out.add(entry[0]);
        }
        return out;
    }

    private void commit(String emoji) {
        if (!(mContext instanceof LatinIME)) return;
        final InputConnection conn = ((LatinIME) mContext).getCurrentInputConnection();
        if (conn == null) return;
        conn.commitText(emoji, 1);
        final List<String> recent = recent();
        recent.remove(emoji);
        recent.add(0, emoji);
        while (recent.size() > MAX_RECENT) recent.remove(recent.size() - 1);
        prefs().edit().putString(PREF_RECENT, android.text.TextUtils.join(",", recent)).apply();
        final AudioAndHapticFeedbackManager feedback = AudioAndHapticFeedbackManager.getInstance();
        feedback.performAudioFeedback(0);
        feedback.performHapticFeedback(mPanel);
    }

    private void delete() {
        if (!(mContext instanceof LatinIME)) return;
        ((LatinIME) mContext).sendDownUpKeyEvents(android.view.KeyEvent.KEYCODE_DEL);
        final AudioAndHapticFeedbackManager feedback = AudioAndHapticFeedbackManager.getInstance();
        feedback.performAudioFeedback(Constants.CODE_DELETE);
        feedback.performHapticFeedback(mPanel);
    }

    private void styleCategories() {
        mCategoryRow.removeAllViews();
        for (int i = 0; i < CATEGORIES.length; i++) {
            final String name = CATEGORIES[i];
            final TextView tab = new TextView(mContext);
            tab.setText(ICONS[i]);
            tab.setTextSize(18);
            tab.setGravity(Gravity.CENTER);
            tab.setContentDescription(name);
            tab.setSelected(name.equals(mCategory));
            final GradientDrawable background = new GradientDrawable();
            background.setCornerRadius(mController.dpToPx(16));
            background.setColor(name.equals(mCategory)
                    ? mController.getTranslucentColor(mAccent, 24) : 0);
            tab.setBackground(background);
            tab.setOnClickListener(v -> {
                mCategory = name;
                mSearch.setText("");
                styleCategories();
                refresh();
            });
            mCategoryRow.addView(tab, new LinearLayout.LayoutParams(
                    mController.dpToPx(40), mController.dpToPx(32)));
        }
    }

    public void applyTheming(int accentColor, boolean isDark) {
        mAccent = accentColor;
        mText = isDark ? 0xFFEEEEEE : 0xFF1D1B20;
        mPanel.setBackgroundColor(mController.getKeyboardBackgroundColor());
        final GradientDrawable pill = new GradientDrawable();
        pill.setCornerRadius(mController.dpToPx(20));
        pill.setColor(isDark ? 0x1AFFFFFF : 0x10000000);
        mSearchBar.setBackground(pill);
        mSearch.setTextColor(mText);
        mSearch.setHintTextColor(isDark ? 0x80FFFFFF : 0x80000000);
        mEmpty.setTextColor(mText);
        mBack.setColorFilter(mText);
        mDelete.setColorFilter(mText);
        styleCategories();
    }

    private final class GridAdapter extends BaseAdapter {
        @Override public int getCount() { return mShown.size(); }
        @Override public Object getItem(int position) { return mShown.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convert, ViewGroup parent) {
            TextView cell = (TextView) convert;
            if (cell == null) {
                cell = new TextView(mContext);
                cell.setTextSize(25);
                cell.setTextColor(mText);
                cell.setGravity(Gravity.CENTER);
                cell.setLayoutParams(new AbsListView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, mController.dpToPx(44)));
            }
            final String emoji = mShown.get(position);
            cell.setText(emoji);
            cell.setOnClickListener(v -> commit(emoji));
            return cell;
        }
    }
}
