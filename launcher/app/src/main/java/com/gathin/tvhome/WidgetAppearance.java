package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;

/** Additive preferences: the original seven visibility keys are never migrated or overwritten. */
final class WidgetAppearance {
    static final int TOP_LEFT = 0, TOP_CENTER = 1, TOP_RIGHT = 2,
            BOTTOM_LEFT = 3, BOTTOM_CENTER = 4, BOTTOM_RIGHT = 5;
    static final String[] BUTTONS = {"inputs", "network", "vpn", "reorder", "library", "airplay", "apps"};
    final int position, size, opacity;

    WidgetAppearance(int position, int size, int opacity) {
        this.position = clamp(position, 0, 5);
        this.size = clamp(size, 60, 150);
        this.opacity = clamp(opacity, 25, 100);
    }

    static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    static int defaultPosition(WidgetVisibility widget) {
        switch (widget) {
            case HOME_WEATHER: return TOP_RIGHT;
            case SLEEP_TIME: case SLEEP_DATE: return BOTTOM_LEFT;
            case SLEEP_WEATHER: return BOTTOM_RIGHT;
            default: return TOP_LEFT;
        }
    }

    static String key(WidgetVisibility widget, String field) {
        return "appearance_" + widget.key + "_" + field;
    }

    static WidgetAppearance read(Context context, WidgetVisibility widget) {
        SharedPreferences prefs = WidgetVisibility.prefs(context);
        return new WidgetAppearance(prefs.getInt(key(widget, "position"), defaultPosition(widget)),
                prefs.getInt(key(widget, "size"), 100), prefs.getInt(key(widget, "opacity"), 100));
    }

    static boolean customized(Context context, boolean sleep) {
        SharedPreferences prefs = WidgetVisibility.prefs(context);
        for (WidgetVisibility widget : sleep ? WidgetVisibility.sleep() : WidgetVisibility.home()) {
            for (String field : new String[]{"position", "size", "opacity"}) {
                if (prefs.contains(key(widget, field))) return true;
            }
        }
        return false;
    }

    static void reset(SharedPreferences.Editor edit, WidgetVisibility widget) {
        for (String field : new String[]{"position", "size", "opacity"}) edit.remove(key(widget, field));
    }

    static boolean button(Context context, String name) {
        return WidgetVisibility.prefs(context).getBoolean("panel_" + name, true);
    }

    static String buttonKey(String name) { return "panel_" + name; }
}
