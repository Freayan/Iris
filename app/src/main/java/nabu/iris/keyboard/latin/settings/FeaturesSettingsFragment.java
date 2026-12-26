/*
 * Copyright (C) 2026 Iris Keyboard Project
 * Licensed under the Apache License, Version 2.0
 */
package nabu.iris.keyboard.latin.settings;

import android.content.SharedPreferences;
import android.os.Bundle;

import nabu.iris.keyboard.R;
import nabu.iris.keyboard.keyboard.KeyboardLayoutSet;

/** Switches for every optional feature, plus toolbar layout. */
public final class FeaturesSettingsFragment extends SubScreenFragment {
    @Override
    public void onCreate(final Bundle icicle) {
        super.onCreate(icicle);
        addPreferencesFromResource(R.xml.prefs_screen_features);
        final ColorDialogPreference color = (ColorDialogPreference) findPreference(
                Settings.PREF_UTILITY_BACKGROUND_COLOR);
        final SharedPreferences prefs = getPreferenceManager().getSharedPreferences();
        color.setInterface(new ColorDialogPreference.ValueProxy() {
            @Override
            public void writeValue(final int value, final String key) {
                prefs.edit().putInt(key, value).apply();
            }

            @Override
            public int readValue(final String key) {
                return prefs.getInt(key, Settings.readKeyboardColor(prefs, getActivity()));
            }

            @Override
            public void writeDefaultValue(final String key) {
                prefs.edit().remove(key).apply();
            }
        });
    }

    @Override
    public void onSharedPreferenceChanged(final SharedPreferences prefs, final String key) {
        // AI has a second, older master switch; keep the two in step.
        if (Settings.PREF_UTILITY_SHOW_AI.equals(key)) {
            prefs.edit().putBoolean(Settings.PREF_AI_ENABLED, prefs.getBoolean(key, true)).apply();
        }
        KeyboardLayoutSet.onKeyboardThemeChanged();
    }
}
