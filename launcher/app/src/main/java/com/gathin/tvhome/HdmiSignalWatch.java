package com.gathin.tvhome;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;

/**
 * Watches the currently active HDMI input and opens the default launcher when it loses signal
 * (disconnected or standby) for {@link #NO_SIGNAL_DELAY_MS}. The delay avoids interrupting a CEC
 * wake-up or a brief resolution / HDR mode switch.
 */
final class HdmiSignalWatch {
    /** Grace period before returning Home after an HDMI input reports no signal. */
    static final long NO_SIGNAL_DELAY_MS = 4000L;

    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static String activeInputId = "";
    private static String activeParentId = "";
    private static String activePackage = "";
    private static boolean enabled = true;
    private static Runnable pendingReturn;

    private HdmiSignalWatch() {
    }

    static boolean isEnabled(Context context, Config config) {
        boolean fallback = config == null || config.hdmiNoSignalHome;
        if (context == null) return fallback;
        SharedPreferences prefs = context.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(Config.HDMI_NO_SIGNAL_HOME_KEY, fallback);
    }

    static void setEnabled(boolean enable) {
        enabled = enable;
        if (!enable) clear();
    }

    static boolean isHdmiInput(TvInputManager tim, String inputId) {
        if (tim == null || inputId == null || inputId.isEmpty()) return false;
        try {
            TvInputInfo info = tim.getTvInputInfo(inputId);
            if (info == null) return false;
            if (info.getType() == TvInputInfo.TYPE_HDMI) return true;
            String parentId = info.getParentId();
            if (parentId != null) {
                TvInputInfo parent = tim.getTvInputInfo(parentId);
                return parent != null && parent.getType() == TvInputInfo.TYPE_HDMI;
            }
        } catch (RuntimeException ignored) {
        }
        return false;
    }

    static String parentInputId(TvInputManager tim, String inputId) {
        if (tim == null || inputId == null || inputId.isEmpty()) return "";
        try {
            TvInputInfo info = tim.getTvInputInfo(inputId);
            String parent = info != null ? info.getParentId() : null;
            return parent != null ? parent : "";
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    static void onInputOpened(Context context, TvInputManager tim, String inputId, String targetPackage) {
        if (!enabled || context == null || !isHdmiInput(tim, inputId)) {
            clear();
            return;
        }
        activeInputId = inputId;
        activeParentId = parentInputId(tim, inputId);
        activePackage = targetPackage != null ? targetPackage : "";
        cancelPending();
        try {
            int state = tim.getInputState(inputId);
            if (!isSignalPresent(state)) {
                scheduleReturn(context.getApplicationContext());
            }
        } catch (RuntimeException ignored) {
        }
    }

    static void onHomeResumed() {
        clear();
    }

    static void onWindowChanged(Context context, String foregroundPackage) {
        if (context == null) return;
        if (shouldLeaveOnPackage(activeInputId, activePackage, context.getPackageName(), foregroundPackage)) {
            clear();
        }
    }

    static void onInputStateChanged(Context context, String inputId, int state) {
        if (!enabled || context == null || !matchesActiveInput(activeInputId, activeParentId, inputId)) return;
        if (isSignalPresent(state)) {
            cancelPending();
        } else if (pendingReturn == null) {
            scheduleReturn(context.getApplicationContext());
        }
    }

    static void clear() {
        activeInputId = "";
        activeParentId = "";
        activePackage = "";
        cancelPending();
    }

    private static void cancelPending() {
        if (pendingReturn != null) {
            handler.removeCallbacks(pendingReturn);
            pendingReturn = null;
        }
    }

    private static void scheduleReturn(Context appContext) {
        cancelPending();
        pendingReturn = () -> {
            pendingReturn = null;
            TvInputManager tim = (TvInputManager) appContext.getSystemService(Context.TV_INPUT_SERVICE);
            int state = currentInputState(tim, activeInputId, activeParentId);
            if (!shouldTriggerHome(enabled, activeInputId, MainActivity.inFront, isInteractive(appContext), state)) {
                return;
            }
            clear();
            openDefaultLauncher(appContext);
        };
        handler.postDelayed(pendingReturn, NO_SIGNAL_DELAY_MS);
    }

    private static int currentInputState(TvInputManager tim, String inputId, String parentId) {
        if (tim == null || inputId == null || inputId.isEmpty()) return TvInputManager.INPUT_STATE_CONNECTED;
        try {
            int state = tim.getInputState(inputId);
            if (isSignalPresent(state)) return state;
            if (parentId != null && !parentId.isEmpty()) {
                int parentState = tim.getInputState(parentId);
                if (isSignalPresent(parentState)) return parentState;
            }
            return state;
        } catch (RuntimeException ignored) {
            return TvInputManager.INPUT_STATE_CONNECTED;
        }
    }

    private static boolean isInteractive(Context context) {
        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        return pm == null || pm.isInteractive();
    }

    private static void openDefaultLauncher(Context appContext) {
        HomeKeyService service = HomeKeyService.running;
        if (service != null && service.shouldUseDirectHome()) {
            service.openHomeFromWatch();
            return;
        }
        Context launcherCtx = service != null ? service : appContext;
        try {
            launcherCtx.startActivity(defaultLauncherIntent());
        } catch (ActivityNotFoundException | SecurityException ignored) {
        }
    }

    static Intent defaultLauncherIntent() {
        return new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
    }

    static boolean matchesActiveInput(String activeId, String parentId, String eventId) {
        if (eventId == null || eventId.isEmpty() || activeId == null || activeId.isEmpty()) return false;
        return eventId.equals(activeId) || (parentId != null && !parentId.isEmpty() && eventId.equals(parentId));
    }

    static boolean isSignalPresent(int state) {
        return state == TvInputManager.INPUT_STATE_CONNECTED;
    }

    static boolean shouldLeaveOnPackage(String activeId, String inputPkg, String ownPkg, String foregroundPkg) {
        if (activeId == null || activeId.isEmpty()) return false;
        if (foregroundPkg == null || foregroundPkg.isEmpty()) return false;
        if (foregroundPkg.equals(ownPkg)) return false;
        if (inputPkg == null || inputPkg.isEmpty()) return false;
        return !foregroundPkg.equals(inputPkg);
    }

    static boolean shouldTriggerHome(boolean isEnabled, String activeId, boolean homeInFront,
                                     boolean screenInteractive, int currentState) {
        return isEnabled
                && activeId != null && !activeId.isEmpty()
                && !homeInFront
                && screenInteractive
                && !isSignalPresent(currentState);
    }
}
