package nabu.iris.keyboard.latin.settings;

import android.content.SharedPreferences;
import android.os.Bundle;

import nabu.iris.keyboard.R;
import nabu.iris.keyboard.keyboard.KeyboardLayoutSet;

/** Optional clipboard history and suggestion settings. */
public final class ClipboardSettingsFragment extends SubScreenFragment {
    @Override
    public void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        addPreferencesFromResource(R.xml.prefs_screen_clipboard);
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
        if (Settings.PREF_UTILITY_SHOW_CLIPBOARD.equals(key)
                || Settings.PREF_CLIP_SUGGESTION_TIMEOUT.equals(key)) {
            KeyboardLayoutSet.onKeyboardThemeChanged();
        }
    }
}
