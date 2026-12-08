package com.gathin.tvhome;

final class MirroringReceivers {
    static final String GOOGLE_CAST = "com.google.android.apps.mediashell";
    static final String AIRPLAY = "io.github.jqssun.airplay";
    enum State { MISSING, DISABLED, ENABLED }
    private MirroringReceivers() {}
    static State state(boolean installed, boolean enabled) {
        if (!installed) return State.MISSING;
        return enabled ? State.ENABLED : State.DISABLED;
    }
}
