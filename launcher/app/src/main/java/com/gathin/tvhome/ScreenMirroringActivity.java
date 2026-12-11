package com.gathin.tvhome;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

/** Integrates the TV's receiving apps. Installed/enabled is not proof of network discovery. */
public final class ScreenMirroringActivity extends Activity {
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
        airplayAction.setOnClickListener(v -> AirPlayPanelActivity.open(this));
        findViewById(R.id.mirrorClose).setOnClickListener(v -> finish());
        findViewById(R.id.mirrorLicenses).setOnClickListener(v -> showLicenses());
        refresh();
        (castAction.getVisibility() == View.VISIBLE ? castAction :
                airplayAction.getVisibility() == View.VISIBLE ? airplayAction : findViewById(R.id.mirrorLicenses)).requestFocus();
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
        boolean airplay = AirPlayPanelActivity.available(this);
        castStatus.setText(status(cast));
        airplayStatus.setText(airplay ? R.string.airplay_built_in : R.string.airplay_core_only);
        castAction.setVisibility(cast == MirroringReceivers.State.MISSING ? View.GONE : View.VISIBLE);
        airplayAction.setText(R.string.mirror_airplay_open);
        airplayAction.setVisibility(airplay ? View.VISIBLE : View.GONE);
    }

    private void showLicenses() {
        String text = getString(AirPlayPanelActivity.available(this)
                ? R.string.airplay_full_license : R.string.airplay_core_license);
        new android.app.AlertDialog.Builder(this)
                .setTitle(R.string.airplay_licenses).setMessage(text)
                .setPositiveButton(android.R.string.ok, null).show();
    }

    private void openAppInfo(String pkg) {
        Intent target = SystemSettings.appInfo(this, pkg);
        if (target == null) Toast.makeText(this, R.string.not_available, Toast.LENGTH_SHORT).show();
        else open(target);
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
