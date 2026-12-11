package com.gathin.tvhome;

/** Dock position at rest depends on the viewport and dock height, not on the number of scrollable rows. */
final class DockLayout {
    private DockLayout() {}
    static int restingTop(int viewport, int dockHeight, int bottomRoom) {
        return Math.max(0, viewport - dockHeight - bottomRoom);
    }
}
