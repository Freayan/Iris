/*
 * Copyright (C) 2026 Iris Keyboard Project
 * Licensed under the Apache License, Version 2.0
 */
package nabu.iris.keyboard.latin.settings;

import android.os.Bundle;

import nabu.iris.keyboard.R;

/** GIF providers and preview quality. */
public final class GifSettingsFragment extends SubScreenFragment {
    @Override
    public void onCreate(final Bundle icicle) {
        super.onCreate(icicle);
        addPreferencesFromResource(R.xml.prefs_screen_gif);
    }
}
