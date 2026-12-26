/*
 * Copyright (C) 2026 Iris Keyboard Project
 * Licensed under the Apache License, Version 2.0
 */
package nabu.iris.keyboard.latin;

import android.content.Context;
import android.content.SharedPreferences;

import nabu.iris.keyboard.compat.PreferenceManagerCompat;

/** Single source of truth for which optional features the user has switched on. */
public final class Features {
    public static final String PREF_EMOJI_QUICK_BAR = "pref_emoji_quick_bar";

    private Features() {}

    private static SharedPreferences prefs(final Context c) {
        return PreferenceManagerCompat.getDeviceSharedPreferences(c);
    }

    public static boolean gif(final Context c) {
        return prefs(c).getBoolean("pref_utility_show_gif", true);
    }

    public static boolean clipboard(final Context c) {
        return prefs(c).getBoolean("pref_utility_show_clipboard", true);
    }

    public static boolean ai(final Context c) {
        final SharedPreferences p = prefs(c);
        return p.getBoolean("pref_ai_enabled", true) && p.getBoolean("pref_utility_show_ai", true);
    }

    public static boolean translate(final Context c) {
        return prefs(c).getBoolean("pref_utility_show_translate", true);
    }

    public static boolean emoji(final Context c) {
        return prefs(c).getBoolean("pref_show_emoji_key", true);
    }

    public static boolean emojiQuickBar(final Context c) {
        return prefs(c).getBoolean(PREF_EMOJI_QUICK_BAR, false);
    }
}
