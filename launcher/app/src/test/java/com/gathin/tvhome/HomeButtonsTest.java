package com.gathin.tvhome;

import android.view.KeyEvent;

import org.junit.Test;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.*;

/** Exercise the same policy and DOWN/UP gate as the Settings dialog and MainActivity. */
public class HomeButtonsTest {
    @Test public void keepNavigationAndSystemKeysEvenWhenTheScanLooksLikeAnAppButton() {
        for (int code : new int[]{KeyEvent.KEYCODE_UNKNOWN, KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE,
                KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_POWER, KeyEvent.KEYCODE_TV_POWER,
                KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE,
                KeyEvent.KEYCODE_MUTE, KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_SETTINGS,
                KeyEvent.KEYCODE_TV_INPUT, KeyEvent.KEYCODE_ALL_APPS}) {
            assertFalse("Reserved " + code, HomeButtons.available(code, 490,
                    Collections.emptySet(), Collections.emptySet()));
        }
    }

    @Test public void themeAndScanReservationsWinWithoutDisablingTheOtherButton() {
        Set<Integer> codes = Collections.singleton(4062);
        Set<Integer> scans = Collections.singleton(490);
        assertFalse(HomeButtons.available(4062, 0, codes, scans));
        assertFalse(HomeButtons.available(196, 490, codes, scans));
        assertTrue(HomeButtons.available(196, 485, codes, scans));
        assertTrue(HomeButtons.available(KeyEvent.KEYCODE_PROG_RED, 0, codes, scans));
        assertTrue(HomeButtons.available(KeyEvent.KEYCODE_9, 0, codes, scans));
        assertTrue(HomeButtons.available(KeyEvent.KEYCODE_VIDEO_APP_1, 0, codes, scans));
        assertTrue(HomeButtons.available(4063, 0, codes, scans));
        assertNotEquals(HomeButtons.id(196, 485), HomeButtons.id(196, 490));
        assertNotEquals(HomeButtons.id(196, 0), HomeButtons.id(196, 490));
    }

    @Test public void diagnosticsDistinguishReservedMissingAndPausedBindings() {
        int red = KeyEvent.KEYCODE_PROG_RED;
        assertEquals(HomeButtons.Check.PROTECTED, HomeButtons.check(KeyEvent.KEYCODE_BACK, false, null, false, true));
        assertEquals(HomeButtons.Check.RESERVED, HomeButtons.check(red, false, "tv.one", true, true));
        assertEquals(HomeButtons.Check.FREE, HomeButtons.check(red, true, null, false, true));
        assertEquals(HomeButtons.Check.UNAVAILABLE, HomeButtons.check(red, true, "tv.one", false, true));
        assertEquals(HomeButtons.Check.PAUSED, HomeButtons.check(red, true, "tv.one", true, false));
        assertEquals(HomeButtons.Check.ASSIGNED, HomeButtons.check(red, true, "tv.one", true, true));
    }

    @Test public void actualReleasePicksOneAppAtTheHalfSecondBoundary() {
        HomeButtons.Targets<String> routes = HomeButtons.Targets.of("tap", "hold", true);
        assertEquals("tap", routes.release(499));
        assertEquals("hold", routes.release(500));
        assertEquals("hold", routes.release(2000));
        assertEquals("tap", HomeButtons.Targets.of("tap", null, false).release(5000));
    }

    @Test public void onlyOneGestureOrMissingTargetNeverLaunchesTheWrongApp() {
        assertNull(HomeButtons.Targets.of(null, null, true));
        assertNull(HomeButtons.Targets.of(null, "hold", true).release(499));
        assertEquals("hold", HomeButtons.Targets.of(null, "hold", true).release(500));
        assertNull(HomeButtons.Targets.of("tap", null, true).release(500));
        assertEquals("tap", HomeButtons.Targets.of("tap", null, true).release(499));
        assertEquals("196:490", HomeButtons.buttonId("196:490"));
        assertEquals("196:490", HomeButtons.buttonId(HomeButtons.holdId("196:490")));
    }

    private final HomeButtons.Press<String> press = new HomeButtons.Press<>();
    private final List<String> opened = new ArrayList<>();
    private final String button = HomeButtons.id(196, 490);

    private boolean down(int device, int repeat, String app) {
        return press.handle(KeyEvent.ACTION_DOWN, device, button, repeat, false, () -> app, opened::add);
    }

    private boolean up(int device, String id, boolean canceled) {
        return press.handle(KeyEvent.ACTION_UP, device, id, 0, canceled, () -> "never", opened::add);
    }

    @Test public void holdAndRepeatLaunchOnlyOnceOnRelease() {
        assertTrue(down(1, 0, "tv.one"));
        assertTrue(down(1, 1, "tv.two"));
        assertTrue(down(1, 2, "tv.two"));
        assertTrue(opened.isEmpty());
        assertTrue(up(1, button, false));
        assertFalse(up(1, button, false));
        assertEquals(Collections.singletonList("tv.one"), opened);
    }

    @Test public void canceledOrInterruptedPressCannotFireOnReturn() {
        assertTrue(down(1, 0, "tv.one"));
        assertTrue(up(1, button, true));
        assertTrue(down(1, 0, "tv.one"));
        press.cancel();
        assertFalse(down(1, 1, "tv.one"));
        assertFalse(up(1, button, false));
        assertTrue(opened.isEmpty());
    }

    @Test public void differentDeviceOrScanCannotCompleteAnEarlierPress() {
        assertTrue(down(1, 0, "tv.one"));
        assertFalse(up(2, button, false));
        assertFalse(up(1, HomeButtons.id(196, 485), false));
        assertTrue(opened.isEmpty());
        assertTrue(up(1, button, false));
        assertEquals(Collections.singletonList("tv.one"), opened);
    }

    @Test public void missingAppPassesThroughAndReassignmentIsImmediate() {
        assertFalse(down(1, 0, null));
        assertFalse(up(1, button, false));
        assertTrue(down(1, 0, "tv.next"));
        assertTrue(up(1, button, false));
        assertEquals(Collections.singletonList("tv.next"), opened);
    }
}
