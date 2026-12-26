package nabu.iris.keyboard.latin.settings;

import android.content.SharedPreferences;
import android.os.Bundle;

import nabu.iris.keyboard.R;
import nabu.iris.keyboard.keyboard.KeyboardLayoutSet;

/** Settings for the optional GIF browser and independent media providers. */
public final class GifSettingsFragment extends SubScreenFragment {
    @Override
    public void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        addPreferencesFromResource(R.xml.prefs_screen_gif);
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
        if (Settings.PREF_UTILITY_SHOW_GIF.equals(key)) {
            KeyboardLayoutSet.onKeyboardThemeChanged();
        }
        // Provider requests are made only after the user opens the GIF browser.
    }
}
