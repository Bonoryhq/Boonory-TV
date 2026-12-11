package com.gathin.tvhome;

import org.junit.Test;
import java.util.HashSet;
import java.util.Set;
import static org.junit.Assert.*;

public class WidgetVisibilityTest {
    @Test public void keysAreIndependentAcrossHomeAndSleep() {
        Set<String> keys = new HashSet<>();
        for (WidgetVisibility widget : WidgetVisibility.home()) assertTrue(keys.add(widget.key));
        for (WidgetVisibility widget : WidgetVisibility.sleep()) assertTrue(keys.add(widget.key));
        assertEquals(7, keys.size());
    }

    @Test public void defaultsPreserveExistingTheme() {
        for (WidgetVisibility widget : WidgetVisibility.values()) assertTrue(widget.defaultValue(true));
        assertFalse(WidgetVisibility.HOME_GREETING.defaultValue(false));
        assertFalse(WidgetVisibility.HOME_WEATHER.defaultValue(false));
        assertTrue(WidgetVisibility.HOME_TIME.defaultValue(false));
        assertFalse(WidgetVisibility.SLEEP_WEATHER.defaultValue(false)); // Hebrew previously had no weather
    }
}
