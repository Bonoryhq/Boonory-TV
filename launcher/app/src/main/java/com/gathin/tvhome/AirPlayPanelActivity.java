package com.gathin.tvhome;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ActivityNotFoundException;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Opens the independently licensed, signature-protected receiver's translucent panel. */
public final class AirPlayPanelActivity extends Activity {
    static final String RECEIVER = "com.boonory.airplay.receiver";
    private static final String ACTIVITY = "io.github.jqssun.airplay.MainActivity";

    static void open(Activity host) {
        if (!tryOpen(host)) host.startActivity(new Intent(host, AirPlayPanelActivity.class));
    }

    private static boolean tryOpen(Activity host) {
        try {
            if (host.getPackageManager().checkSignatures(host.getPackageName(), RECEIVER)
                    != android.content.pm.PackageManager.SIGNATURE_MATCH) {
                return false;
            }
            android.content.pm.PackageInfo info = host.getPackageManager().getPackageInfo(RECEIVER, 0);
            long code = android.os.Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
            if (code < 37) return false; // old companion has only session-local pairing
            host.startActivity(new Intent().setComponent(new ComponentName(RECEIVER, ACTIVITY)));
            host.overridePendingTransition(0, 0);
            return true;
        } catch (ActivityNotFoundException | SecurityException | android.content.pm.PackageManager.NameNotFoundException unavailable) {
            return false;
        }
    }

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));
    }

    @Override protected void onResume() {
        super.onResume();
        if (tryOpen(this)) finish();
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_quick_settings);
        findViewById(R.id.scrim).setOnClickListener(v -> finish());
        LinearLayout rows = findViewById(R.id.rows);
        TextView title = new TextView(this);
        title.setText(R.string.airplay_panel_title);
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(20);
        title.setPadding(16, 12, 16, 8);
        rows.addView(title);
        TextView hint = new TextView(this);
        hint.setText(R.string.airplay_panel_missing);
        hint.setTextColor(0xBFFFFFFF);
        hint.setTextSize(14);
        hint.setMaxWidth(Math.round(258 * getResources().getDisplayMetrics().density));
        hint.setPadding(16, 8, 16, 16);
        rows.addView(hint);
        View setup = addRow(rows, R.string.airplay_panel_setup, () -> {
            if (tryOpen(this)) { finish(); return; }
            hint.setText(R.string.airplay_panel_downloading);
            AppUpdater.downloadAirPlay(this, new AppUpdater.DownloadCallback() {
                @Override public void onProgress(int percent) {
                    if (!isFinishing()) hint.setText(getString(R.string.airplay_panel_progress, percent));
                }
                @Override public void onDone(boolean ok) {
                    if (!isFinishing()) hint.setText(ok ? R.string.airplay_panel_confirm_install : R.string.airplay_panel_install_error);
                }
            });
        });
        // The old receiver remains available during the transition; never launch it implicitly.
        try {
            android.content.pm.PackageManager pm = getPackageManager();
            Intent legacy = pm.getLeanbackLaunchIntentForPackage(MirroringReceivers.AIRPLAY);
            if (legacy == null) legacy = pm.getLaunchIntentForPackage(MirroringReceivers.AIRPLAY);
            final Intent existing = legacy;
            if (existing != null) addRow(rows, R.string.airplay_panel_legacy, () -> {
                try { startActivity(existing); finish(); }
                catch (ActivityNotFoundException | SecurityException e) {
                    Toast.makeText(this, R.string.not_available, Toast.LENGTH_SHORT).show();
                }
            });
        } catch (SecurityException ignored) { }
        addRow(rows, android.R.string.cancel, this::finish);
        setup.requestFocus();
    }

    private View addRow(LinearLayout rows, int label, Runnable action) {
        View row = getLayoutInflater().inflate(R.layout.item_input, rows, false);
        ((TextView) row.findViewById(R.id.title)).setText(label);
        row.findViewById(R.id.icon).setVisibility(View.GONE);
        row.findViewById(R.id.dot).setVisibility(View.GONE);
        row.findViewById(R.id.status).setVisibility(View.GONE);
        row.setOnClickListener(v -> action.run());
        rows.addView(row);
        return row;
    }
}
