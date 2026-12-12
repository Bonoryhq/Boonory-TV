package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** Compatibility entry point; all launcher settings are rendered by the hub. */
public final class LauncherSettingsActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        startActivity(WallpaperHubActivity.settingsIntent(this)
                .addFlags(Intent.FLAG_ACTIVITY_FORWARD_RESULT));
        finish();
    }
}
