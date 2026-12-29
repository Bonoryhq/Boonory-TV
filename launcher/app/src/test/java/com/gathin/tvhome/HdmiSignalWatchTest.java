package com.gathin.tvhome;

import android.content.Intent;
import android.media.tv.TvInputManager;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class HdmiSignalWatchTest {
    @Test
    public void matchesActiveOrParentPort() {
        assertTrue(HdmiSignalWatch.matchesActiveInput("hdmi/HW5", "", "hdmi/HW5"));
        assertTrue(HdmiSignalWatch.matchesActiveInput("hdmi/HW5/1", "hdmi/HW5", "hdmi/HW5"));
        assertTrue(HdmiSignalWatch.matchesActiveInput("hdmi/HW5/1", "hdmi/HW5", "hdmi/HW5/1"));
        assertFalse(HdmiSignalWatch.matchesActiveInput("hdmi/HW5", "", "hdmi/HW6"));
        assertFalse(HdmiSignalWatch.matchesActiveInput("", "", "hdmi/HW5"));
    }

    @Test
    public void onlyConnectedStateCountsAsSignal() {
        assertTrue(HdmiSignalWatch.isSignalPresent(TvInputManager.INPUT_STATE_CONNECTED));
        assertFalse(HdmiSignalWatch.isSignalPresent(TvInputManager.INPUT_STATE_CONNECTED_STANDBY));
        assertFalse(HdmiSignalWatch.isSignalPresent(TvInputManager.INPUT_STATE_DISCONNECTED));
    }

    @Test
    public void leavesWatchWhenUserOpensAnotherApp() {
        assertTrue(HdmiSignalWatch.shouldLeaveOnPackage(
                "hdmi/HW5", "org.droidtv.playtv", "com.gathin.tvhome", "com.google.android.youtube.tv"));
        assertFalse(HdmiSignalWatch.shouldLeaveOnPackage(
                "hdmi/HW5", "org.droidtv.playtv", "com.gathin.tvhome", "org.droidtv.playtv"));
        assertFalse(HdmiSignalWatch.shouldLeaveOnPackage(
                "hdmi/HW5", "org.droidtv.playtv", "com.gathin.tvhome", "com.gathin.tvhome"));
        assertFalse(HdmiSignalWatch.shouldLeaveOnPackage(
                "hdmi/HW5", "", "com.gathin.tvhome", "com.google.android.youtube.tv"));
    }

    @Test
    public void triggersDefaultLauncherOnlyWhenSignalIsMissingAndNotOnHome() {
        assertTrue(HdmiSignalWatch.shouldTriggerHome(
                true, "hdmi/HW5", false, true, TvInputManager.INPUT_STATE_DISCONNECTED));
        assertTrue(HdmiSignalWatch.shouldTriggerHome(
                true, "hdmi/HW5", false, true, TvInputManager.INPUT_STATE_CONNECTED_STANDBY));
        assertFalse(HdmiSignalWatch.shouldTriggerHome(
                true, "hdmi/HW5", false, true, TvInputManager.INPUT_STATE_CONNECTED));
        assertFalse(HdmiSignalWatch.shouldTriggerHome(
                false, "hdmi/HW5", false, true, TvInputManager.INPUT_STATE_DISCONNECTED));
        assertFalse(HdmiSignalWatch.shouldTriggerHome(
                true, "", false, true, TvInputManager.INPUT_STATE_DISCONNECTED));
        assertFalse(HdmiSignalWatch.shouldTriggerHome(
                true, "hdmi/HW5", true, true, TvInputManager.INPUT_STATE_DISCONNECTED));
        assertFalse(HdmiSignalWatch.shouldTriggerHome(
                true, "hdmi/HW5", false, false, TvInputManager.INPUT_STATE_DISCONNECTED));
    }

    @Test
    public void defaultLauncherIntentTargetsCategoryHome() {
        Intent intent = HdmiSignalWatch.defaultLauncherIntent();
        assertEquals(Intent.ACTION_MAIN, intent.getAction());
        assertTrue(intent.hasCategory(Intent.CATEGORY_HOME));
        assertEquals(null, intent.getPackage());
    }
}
