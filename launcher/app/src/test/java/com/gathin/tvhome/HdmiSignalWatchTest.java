package com.gathin.tvhome;

import android.media.tv.TvInputManager;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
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
    public void selectsAnotherConnectedHdmiBeforeFallingBackToHome() {
        HdmiSignalWatch.Candidate laptop = new HdmiSignalWatch.Candidate(
                "hdmi/HW5", "", TvInputManager.INPUT_STATE_DISCONNECTED);
        HdmiSignalWatch.Candidate console = new HdmiSignalWatch.Candidate(
                "hdmi/HW6/1", "hdmi/HW6", TvInputManager.INPUT_STATE_CONNECTED);
        HdmiSignalWatch.Candidate empty = new HdmiSignalWatch.Candidate(
                "hdmi/HW7", "", TvInputManager.INPUT_STATE_DISCONNECTED);

        assertEquals("hdmi/HW6/1", HdmiSignalWatch.selectConnectedCandidate(
                Arrays.asList(laptop, console, empty), "hdmi/HW5", ""));
    }

    @Test
    public void returnsNullWhenNoOtherHdmiHasSignal() {
        HdmiSignalWatch.Candidate laptop = new HdmiSignalWatch.Candidate(
                "hdmi/HW5", "", TvInputManager.INPUT_STATE_CONNECTED_STANDBY);
        HdmiSignalWatch.Candidate standbyBox = new HdmiSignalWatch.Candidate(
                "hdmi/HW6/1", "hdmi/HW6", TvInputManager.INPUT_STATE_CONNECTED_STANDBY);

        assertNull(HdmiSignalWatch.selectConnectedCandidate(
                Arrays.asList(laptop, standbyBox), "hdmi/HW5", ""));
        assertNull(HdmiSignalWatch.selectConnectedCandidate(
                Collections.singletonList(laptop), "hdmi/HW5", ""));
    }

    @Test
    public void neverSwitchesBackToSamePortOrSibling() {
        HdmiSignalWatch.Candidate sibling = new HdmiSignalWatch.Candidate(
                "hdmi/HW5/2", "hdmi/HW5", TvInputManager.INPUT_STATE_CONNECTED);
        assertNull(HdmiSignalWatch.selectConnectedCandidate(
                Collections.singletonList(sibling), "hdmi/HW5/1", "hdmi/HW5"));
    }
}
