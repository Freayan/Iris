package nabu.iris.keyboard.latin.settings;

import android.content.SharedPreferences;
import android.os.Bundle;

import nabu.iris.keyboard.R;

/** Settings for the optional GIF browser and independent media providers. */
public final class GifSettingsFragment extends SubScreenFragment {
    @Override
    public void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        addPreferencesFromResource(R.xml.prefs_screen_gif);
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
        // Provider requests are made only after the user opens the GIF browser.
    }
}
