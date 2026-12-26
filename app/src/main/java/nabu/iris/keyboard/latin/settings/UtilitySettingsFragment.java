package nabu.iris.keyboard.latin.settings;

import android.content.SharedPreferences;
import android.os.Bundle;

import nabu.iris.keyboard.R;
import nabu.iris.keyboard.keyboard.KeyboardLayoutSet;

/** Toolbar shortcuts and optional keyboard tools. */
public final class UtilitySettingsFragment extends SubScreenFragment {
    @Override
    public void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        addPreferencesFromResource(R.xml.prefs_screen_utility);
        setupToolbarBackground();
    }

    private void setupToolbarBackground() {
        final ColorDialogPreference preference = (ColorDialogPreference) findPreference(
                Settings.PREF_UTILITY_BACKGROUND_COLOR);
        if (preference == null || getActivity() == null) return;
        final SharedPreferences prefs = getSharedPreferences();
        preference.setInterface(new ColorDialogPreference.ValueProxy() {
            @Override
            public void writeValue(int value, String key) {
                prefs.edit().putInt(key, value).apply();
            }

            @Override
            public int readValue(String key) {
                return prefs.getInt(key, Settings.readKeyboardColor(prefs, getActivity()));
            }

            @Override
            public void writeDefaultValue(String key) {
                prefs.edit().remove(key).apply();
            }
        });
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
        if (key == null) return;
        if (key.equals(Settings.PREF_UTILITY_SHOW_KEYS)
                || key.equals(Settings.PREF_UTILITY_SHOW_AI)
                || key.equals(Settings.PREF_UTILITY_SHOW_EMOJI)
                || key.equals(Settings.PREF_UTILITY_SHOW_SETTINGS)
                || key.equals(Settings.PREF_UTILITY_BUTTON_ORDER)
                || key.equals(Settings.PREF_EMOJI_LIST)
                || key.equals(Settings.PREF_UTILITY_BACKGROUND_COLOR)) {
            KeyboardLayoutSet.onKeyboardThemeChanged();
        }
    }
}
