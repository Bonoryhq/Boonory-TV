package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.content.ActivityNotFoundException;
import android.widget.Toast;

/** Opens the internal receiver in Full builds; the standalone MIT core has no receiver. */
final class AirPlayPanelActivity {
    private static final String ACTIVITY = "io.github.jqssun.airplay.MainActivity";

    private static Intent intent(Activity host) {
        return new Intent().setClassName(host.getPackageName(), ACTIVITY);
    }

    static boolean available(Activity host) {
        return intent(host).resolveActivity(host.getPackageManager()) != null;
    }

    static void open(Activity host) {
        try {
            host.startActivity(intent(host));
            host.overridePendingTransition(0, 0);
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            Toast.makeText(host, R.string.airplay_core_only, Toast.LENGTH_LONG).show();
        }
    }
}
