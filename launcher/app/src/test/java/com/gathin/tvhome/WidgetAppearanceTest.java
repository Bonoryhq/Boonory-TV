package com.gathin.tvhome;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.HashSet;
import java.util.Set;

public class WidgetAppearanceTest {
    @Test public void boundsKeepWidgetsVisible() {
        WidgetAppearance a = new WidgetAppearance(-1, 500, 0);
        assertEquals(0, a.position);
        assertEquals(150, a.size);
        assertEquals(25, a.opacity);
        a = new WidgetAppearance(99, 0, 150);
        assertEquals(5, a.position);
        assertEquals(60, a.size);
        assertEquals(100, a.opacity);
    }

    @Test public void keysAreAdditiveAndIndependent() {
        Set<String> keys = new HashSet<>();
        for (WidgetVisibility widget : WidgetVisibility.values()) {
            assertTrue(keys.add(widget.key));
            for (String field : new String[]{"position", "size", "opacity"})
                assertTrue(keys.add(WidgetAppearance.key(widget, field)));
        }
        for (String button : WidgetAppearance.BUTTONS) assertTrue(keys.add(WidgetAppearance.buttonKey(button)));
        assertEquals(35, keys.size());
        assertFalse(java.util.Arrays.asList(WidgetAppearance.BUTTONS).contains("settings"));
    }

    @Test public void defaultsKeepHomeAndSleepSeparate() {
        assertEquals(WidgetAppearance.TOP_LEFT, WidgetAppearance.defaultPosition(WidgetVisibility.HOME_TIME));
        assertEquals(WidgetAppearance.TOP_RIGHT, WidgetAppearance.defaultPosition(WidgetVisibility.HOME_WEATHER));
        assertEquals(WidgetAppearance.BOTTOM_LEFT, WidgetAppearance.defaultPosition(WidgetVisibility.SLEEP_TIME));
        assertEquals(WidgetAppearance.BOTTOM_RIGHT, WidgetAppearance.defaultPosition(WidgetVisibility.SLEEP_WEATHER));
    }
}
