package com.gathin.tvhome;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
public class MirroringReceiversTest {
    @Test public void missingIsNeverEnabled() {
        assertEquals(MirroringReceivers.State.MISSING, MirroringReceivers.state(false, true));
        assertEquals(MirroringReceivers.State.MISSING, MirroringReceivers.state(false, false));
    }
    @Test public void installedReceiverReportsEnabledState() {
        assertEquals(MirroringReceivers.State.DISABLED, MirroringReceivers.state(true, false));
        assertEquals(MirroringReceivers.State.ENABLED, MirroringReceivers.state(true, true));
    }
}
