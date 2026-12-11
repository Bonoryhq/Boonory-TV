package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;

/** Independent screen overlays. No preference write or visual change until the user chooses. */
enum WidgetVisibility {
    HOME_TIME("home_time", true),
    HOME_DATE("home_date", true),
    HOME_GREETING("home_greeting", true),
    HOME_WEATHER("home_weather", true),
    SLEEP_TIME("sleep_time", true),
    SLEEP_DATE("sleep_date", true),
    SLEEP_WEATHER("sleep_weather", true);

    static final String PREFS = "widget_visibility";
    final String key;
    final boolean enabledByDefault;

    WidgetVisibility(String key, boolean enabledByDefault) {
        this.key = key;
        this.enabledByDefault = enabledByDefault;
    }

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    boolean defaultValue(boolean themeGreeting) {
        return (this == HOME_GREETING || this == HOME_WEATHER || this == SLEEP_WEATHER) ? themeGreeting : enabledByDefault;
    }

    boolean enabled(Context context, boolean themeGreeting) {
        return prefs(context).getBoolean(key, defaultValue(themeGreeting));
    }

    static WidgetVisibility[] home() {
        return new WidgetVisibility[]{HOME_TIME, HOME_DATE, HOME_GREETING, HOME_WEATHER};
    }

    static WidgetVisibility[] sleep() {
        return new WidgetVisibility[]{SLEEP_TIME, SLEEP_DATE, SLEEP_WEATHER};
    }
}
