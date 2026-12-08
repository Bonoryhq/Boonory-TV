package com.gathin.tvhome;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

/** Integrates the TV's receiving apps. Installed/enabled is not proof of network discovery. */
public final class ScreenMirroringActivity extends Activity {
    private static final String AIRPLAY_PROJECT = "https://f-droid.org/packages/io.github.jqssun.airplay/";
    private TextView castStatus, airplayStatus, castAction, airplayAction;

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_screen_mirroring);
        castStatus = findViewById(R.id.castStatus);
        airplayStatus = findViewById(R.id.airplayStatus);
        castAction = findViewById(R.id.castAction);
        airplayAction = findViewById(R.id.airplayAction);
        castAction.setOnClickListener(v -> openAppInfo(MirroringReceivers.GOOGLE_CAST));
        airplayAction.setOnClickListener(v -> openAirplay());
        findViewById(R.id.mirrorClose).setOnClickListener(v -> finish());
        refresh();
        (castAction.getVisibility() == View.VISIBLE ? castAction : airplayAction).requestFocus();
    }

    @Override protected void onResume() {
        super.onResume();
        refresh();
    }

    private MirroringReceivers.State receiver(String pkg) {
        try {
            ApplicationInfo info = getPackageManager().getApplicationInfo(pkg, 0);
            return MirroringReceivers.state((info.flags & ApplicationInfo.FLAG_INSTALLED) != 0, info.enabled);
        } catch (PackageManager.NameNotFoundException e) {
            return MirroringReceivers.State.MISSING;
        }
    }

    private int status(MirroringReceivers.State state) {
        switch (state) {
            case ENABLED: return R.string.mirror_receiver_enabled;
            case DISABLED: return R.string.mirror_receiver_disabled;
            default: return R.string.mirror_receiver_missing;
        }
    }

    private void refresh() {
        MirroringReceivers.State cast = receiver(MirroringReceivers.GOOGLE_CAST);
        MirroringReceivers.State airplay = receiver(MirroringReceivers.AIRPLAY);
        castStatus.setText(status(cast));
        airplayStatus.setText(status(airplay));
        castAction.setVisibility(cast == MirroringReceivers.State.MISSING ? View.GONE : View.VISIBLE);
        airplayAction.setText(airplay == MirroringReceivers.State.MISSING
                ? R.string.mirror_airplay_project
                : airplay == MirroringReceivers.State.DISABLED
                    ? R.string.mirror_receiver_settings : R.string.mirror_airplay_open);
    }

    private void openAppInfo(String pkg) {
        Intent target = SystemSettings.appInfo(this, pkg);
        if (target == null) Toast.makeText(this, R.string.not_available, Toast.LENGTH_SHORT).show();
        else open(target);
    }

    private void openAirplay() {
        MirroringReceivers.State state = receiver(MirroringReceivers.AIRPLAY);
        if (state == MirroringReceivers.State.MISSING) {
            // Prefer the TV store; fall back to the official independent distribution.
            Intent store = new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + MirroringReceivers.AIRPLAY));
            try {
                startActivity(store);
            } catch (ActivityNotFoundException | SecurityException e) {
                open(new Intent(Intent.ACTION_VIEW, Uri.parse(AIRPLAY_PROJECT)));
            }
            return;
        }
        if (state == MirroringReceivers.State.ENABLED) {
            PackageManager pm = getPackageManager();
            Intent target = pm.getLeanbackLaunchIntentForPackage(MirroringReceivers.AIRPLAY);
            if (target == null) target = pm.getLaunchIntentForPackage(MirroringReceivers.AIRPLAY);
            if (target != null && open(target)) return;
        }
        openAppInfo(MirroringReceivers.AIRPLAY);
    }

    private boolean open(Intent intent) {
        try {
            startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, R.string.not_available, Toast.LENGTH_SHORT).show();
            return false;
        }
    }
}
