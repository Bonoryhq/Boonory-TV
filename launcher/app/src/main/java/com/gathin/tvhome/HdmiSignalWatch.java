package com.gathin.tvhome;

import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Watches the currently active HDMI input. When it loses signal (disconnected or standby) for
 * {@link #NO_SIGNAL_DELAY_MS}, switches to another connected HDMI input if one is active, or
 * opens the default launcher otherwise. The delay avoids interrupting a CEC wake-up or a brief
 * resolution / HDR mode switch.
 */
final class HdmiSignalWatch {
    /** Grace period before acting after an HDMI input reports no signal. */
    static final long NO_SIGNAL_DELAY_MS = 4000L;

    private static Handler mainHandler;
    private static String activeInputId = "";
    private static String activeParentId = "";
    private static String activePackage = "";
    private static boolean enabled = true;
    private static Runnable pendingReturn;

    private HdmiSignalWatch() {
    }

    private static Handler handler() {
        if (mainHandler == null) mainHandler = new Handler(Looper.getMainLooper());
        return mainHandler;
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
        if (pendingReturn != null && mainHandler != null) {
            mainHandler.removeCallbacks(pendingReturn);
        }
        pendingReturn = null;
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
            String prevInputId = activeInputId;
            String prevParentId = activeParentId;
            Config cfg = Config.load(appContext);
            String nextHdmi = findFallbackConnectedHdmi(appContext, tim, prevInputId, prevParentId, cfg.inputSources);
            if (nextHdmi != null) {
                Context launcherCtx = HomeKeyService.running != null ? HomeKeyService.running : appContext;
                String[] outPkg = new String[1];
                if (launchInput(launcherCtx, tim, nextHdmi, cfg.liveTvPackage, cfg.inputAction,
                        cfg.inputSources, cfg.inputUriScheme, outPkg)) {
                    onInputOpened(appContext, tim, nextHdmi, outPkg[0]);
                    return;
                }
            }
            clear();
            openDefaultLauncher(appContext);
        };
        handler().postDelayed(pendingReturn, NO_SIGNAL_DELAY_MS);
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

    static String findFallbackConnectedHdmi(Context context, TvInputManager tim, String currentInputId,
                                            String currentParentId, List<String> inputSources) {
        if (tim == null) return null;
        List<TvInputInfo> inputs;
        try {
            inputs = new ArrayList<>(tim.getTvInputList());
        } catch (RuntimeException ignored) {
            return null;
        }
        Set<String> inputIds = new HashSet<>();
        for (TvInputInfo info : inputs) inputIds.add(info.getId());
        Map<String, List<TvInputInfo>> cecDevices = new HashMap<>();
        for (TvInputInfo info : inputs) {
            String parent = info.getParentId();
            if (parent != null && inputIds.contains(parent)) {
                cecDevices.computeIfAbsent(parent, k -> new ArrayList<>()).add(info);
            }
        }
        List<Candidate> candidates = new ArrayList<>();
        for (TvInputInfo info : inputs) {
            if (!info.isPassthroughInput() || info.getType() != TvInputInfo.TYPE_HDMI) continue;
            if (info.isHidden(context)) continue;
            if (Integer.valueOf(-1).equals(InputSources.mapped(inputSources, info.getId()))) continue;
            if (info.getParentId() != null && inputIds.contains(info.getParentId())) continue;
            List<TvInputInfo> devices = cecDevices.get(info.getId());
            if (devices != null && !devices.isEmpty()) {
                for (TvInputInfo device : devices) {
                    candidates.add(new Candidate(device.getId(), info.getId(), tim.getInputState(device.getId())));
                }
            } else {
                candidates.add(new Candidate(info.getId(), "", tim.getInputState(info.getId())));
            }
        }
        return selectConnectedCandidate(candidates, currentInputId, currentParentId);
    }

    static final class Candidate {
        final String id;
        final String parentId;
        final int state;

        Candidate(String id, String parentId, int state) {
            this.id = id;
            this.parentId = parentId;
            this.state = state;
        }
    }

    static String selectConnectedCandidate(List<Candidate> candidates, String currentId, String currentParentId) {
        if (candidates == null) return null;
        for (Candidate c : candidates) {
            if (c == null || c.id == null || c.id.isEmpty()) continue;
            if (c.id.equals(currentId) || c.id.equals(currentParentId)) continue;
            if (c.parentId != null && !c.parentId.isEmpty()
                    && (c.parentId.equals(currentId) || c.parentId.equals(currentParentId))) continue;
            if (isSignalPresent(c.state)) return c.id;
        }
        return null;
    }

    /** Switches to a passthrough input (HDMI, AV). Returns true if an activity was started. */
    static boolean launchInput(Context context, TvInputManager tim, String inputId, String liveTvPkg,
                               String inputAction, List<String> inputSources, String inputUriScheme,
                               String[] outTargetPackage) {
        String sourceId = inputId;
        if (tim != null) {
            try {
                TvInputInfo info = tim.getTvInputInfo(inputId);
                if (info != null && info.getParentId() != null) sourceId = info.getParentId();
            } catch (RuntimeException ignored) {
            }
        }
        Integer source = InputSources.mapped(inputSources, sourceId);
        if (source != null && source >= 0 && !inputAction.isEmpty()) {
            Intent intent = inputActionIntent(inputAction).putExtra("input", source.intValue())
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (tryStart(context, intent, liveTvPkg, outTargetPackage)) return true;
        } else if (source == null && InputSources.isComponent(inputAction)) {
            Intent intent = inputActionIntent(inputAction).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (tryStart(context, intent, liveTvPkg, outTargetPackage)) return true;
        }
        Uri uri = TvContract.buildChannelUriForPassthroughInput(inputId);
        Intent view = (inputUriScheme.isEmpty()
                ? new Intent(Intent.ACTION_VIEW).setDataAndType(uri, "vnd.android.cursor.item/channel")
                : new Intent(Intent.ACTION_VIEW, uri.buildUpon().scheme(inputUriScheme).build()))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (!liveTvPkg.isEmpty()) {
            if (tryStart(context, new Intent(view).setPackage(liveTvPkg), liveTvPkg, outTargetPackage)) return true;
        }
        if (tryStart(context, view, liveTvPkg, outTargetPackage)) return true;
        if (inputAction.isEmpty()) return false;
        Intent fallback = inputActionIntent(inputAction).setDataAndType(uri, "vnd.android.cursor.item/channel")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return tryStart(context, fallback, liveTvPkg, outTargetPackage);
    }

    private static boolean tryStart(Context context, Intent intent, String liveTvPkg, String[] outTargetPackage) {
        try {
            context.startActivity(intent);
            if (outTargetPackage != null && outTargetPackage.length > 0) {
                ComponentName comp = intent.resolveActivity(context.getPackageManager());
                if (comp != null) outTargetPackage[0] = comp.getPackageName();
                else outTargetPackage[0] = intent.getPackage() != null ? intent.getPackage() : liveTvPkg;
            }
            return true;
        } catch (ActivityNotFoundException | SecurityException ignored) {
            return false;
        }
    }

    private static Intent inputActionIntent(String inputAction) {
        ComponentName component = InputSources.isComponent(inputAction)
                ? ComponentName.unflattenFromString(inputAction) : null;
        return component != null ? new Intent().setComponent(component) : new Intent(inputAction);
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
