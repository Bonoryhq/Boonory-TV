package com.gathin.tvhome;
import org.junit.Test;
import static org.junit.Assert.*;
public class DockLayoutTest {
    @Test public void dockAtBottomWithoutSubtractingScrollableRows() {
        assertEquals(324, DockLayout.restingTop(500, 146, 30));
        assertEquals(24, DockLayout.restingTop(200, 146, 30));
        assertEquals(0, DockLayout.restingTop(100, 146, 30));
    }
    @Test public void dockTileWidthIndependentOfRowsBelow() {
        int expected = AppAdapter.tileWidthPx(1000, 5, 1f);
        for (int rows = 0; rows <= 3; rows++) {
            assertEquals(expected, AppAdapter.tileWidthPx(1000, 350, 5, rows, true, true, 1f));
        }
    }
}
