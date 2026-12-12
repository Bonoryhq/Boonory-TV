package com.gathin.tvhome;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.InputDevice;
import android.view.KeyEvent;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Per-install app shortcuts. Nothing here changes app_keys or an accessibility service: only the
 * focused Home activity dispatches a binding. The learning dialog uses the same policy and press gate.
 */
final class HomeButtons {
    private static final String FILE = "home_remote_buttons";
    private static final String ENABLED = "enabled";
    final SharedPreferences prefs;
    private final Context context;
    private final Set<String> excluded = new HashSet<>();
    private final boolean allowGamepad;
    private final Set<Integer> codes = new HashSet<>(), scans = new HashSet<>();
    private static final String HOLD = "hold:";
    private final Press<Targets<Intent>> press = new Press<>();

    HomeButtons(Context context, Config cfg) {
        this.context = context;
        prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        allowGamepad = !cfg.gamepadPassthrough;
        excluded.add(context.getPackageName());
        excluded.addAll(cfg.hiddenApps);
        excluded.addAll(cfg.libraryExcludedApps);
        // Keep configured remote actions first, even if an optional helper is currently disabled.
        for (int c : cfg.settingsKeycodes) codes.add(c);
        for (int c : cfg.inputKeycodes) codes.add(c);
        for (int scan : context.getResources().getIntArray(R.array.settings_key_scancodes)) scans.add(scan);
        if (cfg.homeIgnoreChannelKeys) {
            codes.add(KeyEvent.KEYCODE_CHANNEL_UP);
            codes.add(KeyEvent.KEYCODE_CHANNEL_DOWN);
        }
        codes.addAll(RemoteKeys.parseAppKeys(cfg.appKeys).keySet());
        codes.addAll(RemoteKeys.parseHoldAppKeys(cfg.appKeys).keySet());
        codes.addAll(RemoteKeys.parseFrontAppKeys(cfg.appKeys).keySet());
        scans.addAll(RemoteKeys.parseAppScancodes(cfg.appKeys).keySet());
        scans.addAll(RemoteKeys.parseHoldAppScancodes(cfg.appKeys).keySet());
        scans.addAll(RemoteKeys.parseFrontAppScancodes(cfg.appKeys).keySet());
    }

    // Allow known shortcut families, not arbitrary system, navigation, volume or confirmation keys.
    // Manufacturer codes (e.g. TCL 4062) are delivered only on some TVs.
    static boolean supported(int c) {
        return c >= KeyEvent.KEYCODE_0 && c <= KeyEvent.KEYCODE_9
                || c >= KeyEvent.KEYCODE_PROG_RED && c <= KeyEvent.KEYCODE_PROG_BLUE
                || c >= KeyEvent.KEYCODE_BUTTON_1 && c <= KeyEvent.KEYCODE_BUTTON_16
                || c >= KeyEvent.KEYCODE_F1 && c <= KeyEvent.KEYCODE_F12
                || c >= KeyEvent.KEYCODE_VIDEO_APP_1 && c <= KeyEvent.KEYCODE_DEMO_APP_4
                || c == KeyEvent.KEYCODE_GUIDE || c == KeyEvent.KEYCODE_INFO
                || c == KeyEvent.KEYCODE_BOOKMARK || c == KeyEvent.KEYCODE_CAPTIONS
                || c == KeyEvent.KEYCODE_CHANNEL_UP || c == KeyEvent.KEYCODE_CHANNEL_DOWN
                || c >= 1000;
    }

    static boolean available(int code, int scan, Set<Integer> codes, Set<Integer> scans) {
        return supported(code) && scan >= 0 && !codes.contains(code) && (scan == 0 || !scans.contains(scan));
    }

    boolean available(int code, int scan) { return available(code, scan, codes, scans); }

    boolean accepts(KeyEvent event) {
        return available(event.getKeyCode(), event.getScanCode())
                && (allowGamepad || !event.isFromSource(InputDevice.SOURCE_GAMEPAD));
    }

    static String id(int code, int scan) {
        // Device IDs can change after a reboot. Same code + scan across remotes means the same binding.
        return code + ":" + scan;
    }

    boolean allowedApp(String pkg) {
        return LibraryApps.validPackage(pkg) && !excluded.contains(pkg);
    }

    Intent resolve(String pkg) {
        if (!allowedApp(pkg)) return null;
        try {
            return RemoteKeys.appIntent(context, pkg);
        } catch (SecurityException unavailable) {
            return null;
        }
    }

    boolean enabled() { return prefs.getBoolean(ENABLED, true); }

    void setEnabled(boolean enabled) {
        cancel();
        prefs.edit().putBoolean(ENABLED, enabled).apply();
    }

    static String holdId(String id) { return HOLD + id; }

    static String buttonId(String binding) {
        return binding.startsWith(HOLD) ? binding.substring(HOLD.length()) : binding;
    }

    Set<String> assignedIds() {
        Set<String> ids = new HashSet<>();
        for (String id : prefs.getAll().keySet()) {
            if (!ENABLED.equals(id)) ids.add(buttonId(id));
        }
        return ids;
    }

    enum Check { PROTECTED, RESERVED, FREE, UNAVAILABLE, PAUSED, ASSIGNED }

    // Diagnostic mode must never dispatch a key, write a binding or start an activity.
    static Check check(int code, boolean accepted, String pkg, boolean launchable, boolean enabled) {
        if (!supported(code)) return Check.PROTECTED;
        if (!accepted) return Check.RESERVED;
        if (pkg == null) return Check.FREE;
        if (!launchable) return Check.UNAVAILABLE;
        return enabled ? Check.ASSIGNED : Check.PAUSED;
    }

    void cancel() { press.cancel(); }

    boolean dispatch(KeyEvent event, boolean active, Consumer<Intent> open) {
        if (!active || !enabled()) {
            cancel();
            return false;
        }
        if (!accepts(event)) return false;
        String id = id(event.getKeyCode(), event.getScanCode());
        return press.handle(event.getAction(), event.getDeviceId(), id, event.getRepeatCount(),
                event.isCanceled(), () -> {
                    String hold = prefs.getString(holdId(id), null);
                    return Targets.of(resolve(prefs.getString(id, null)), resolve(hold), hold != null);
                }, targets -> {
                    Intent target = targets.release(event.getEventTime() - event.getDownTime());
                    if (target != null) open.accept(target);
                });
    }

    static final class Targets<T> {
        private final T tap, hold;
        private final boolean holdAssigned;

        private Targets(T tap, T hold, boolean holdAssigned) {
            this.tap = tap;
            this.hold = hold;
            this.holdAssigned = holdAssigned;
        }

        static <T> Targets<T> of(T tap, T hold, boolean holdAssigned) {
            return tap == null && hold == null ? null : new Targets<>(tap, hold, holdAssigned);
        }

        T release(long elapsedMs) {
            // No hold binding: a slow tap still opens the original app. A removed hold app,
            // however, must never silently open the tap app in its place.
            return holdAssigned && elapsedMs >= RemoteKeys.HOLD_MS ? hold : tap;
        }
    }

    /**
     * Only a matching release in the same foreground window may act. No timer, no launch while
     * held, no action on a stray release. Resolve on first DOWN; missing apps pass through.
     */
    static final class Press<T> {
        private int device;
        private String id;
        private T pending;

        void cancel() {
            pending = null;
            id = null;
        }

        boolean handle(int action, int device, String id, int repeat, boolean canceled,
                       Supplier<T> resolve, Consumer<T> fire) {
            boolean matches = pending != null && this.device == device && id.equals(this.id);
            if (action == KeyEvent.ACTION_DOWN) {
                if (repeat != 0) return matches;
                cancel();
                if (canceled) return false;
                pending = resolve.get();
                if (pending == null) return false;
                this.device = device;
                this.id = id;
                return true;
            }
            if (action != KeyEvent.ACTION_UP || !matches) return false;
            T target = pending;
            cancel();
            if (!canceled) fire.accept(target);
            return true;
        }
    }
}
