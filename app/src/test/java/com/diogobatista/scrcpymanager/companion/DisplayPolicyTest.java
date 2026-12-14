package com.diogobatista.scrcpymanager.companion;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.diogobatista.scrcpymanager.companion.DisplayPolicy.Action.*;

public class DisplayPolicyTest {
    private DisplayPolicy managed() { DisplayPolicy p = new DisplayPolicy(); p.setIntent(DisplayPolicy.Intent.MANAGED); return p; }
    @Test public void combinesMissingMetadataWithoutUnboxingNull() {
        assertEquals(Boolean.TRUE, DisplayPolicy.combineSecure(true, true));
        assertEquals(Boolean.TRUE, DisplayPolicy.combineSecure(true, false));
        assertEquals(Boolean.TRUE, DisplayPolicy.combineSecure(false, true));
        assertEquals(Boolean.TRUE, DisplayPolicy.combineSecure(null, true));
        assertEquals(Boolean.TRUE, DisplayPolicy.combineSecure(true, null));
        assertEquals(Boolean.FALSE, DisplayPolicy.combineSecure(false, false));
        assertNull(DisplayPolicy.combineSecure(null, false));
        assertNull(DisplayPolicy.combineSecure(false, null));
        assertNull(DisplayPolicy.combineSecure(null, null));
    }
    @Test public void normalSecureNormalPreservesVideoAndDebouncesSecureExit() {
        DisplayPolicy p = managed();
        assertEquals(OFF, p.evaluate(false, true, false, true));
        assertEquals(NONE, p.evaluate(false, true, true, true));
        assertEquals(NORMAL, p.evaluate(true, true, true, true));
        assertEquals(NONE, p.evaluate(false, true, false, true));
        assertEquals(OFF, p.evaluate(false, true, false, true));
    }
    @Test public void proximityPauseThenAutomaticWakeReappliesPanelOff() {
        DisplayPolicy p = managed();
        assertEquals(NONE, p.evaluate(false, false, true, true));
        assertEquals(OFF, p.evaluate(false, true, false, true));
    }
    @Test public void manualWakeWinsAcrossCallsSecureExitAndUnknownSamples() {
        DisplayPolicy p = managed(); p.setIntent(DisplayPolicy.Intent.USER);
        assertEquals(NONE, p.evaluate(false, true, false, true));
        assertEquals(NONE, p.evaluate(true, true, false, true));
        assertEquals(NONE, p.evaluate(null, true, true, true));
        p.setIntent(DisplayPolicy.Intent.MANAGED);
        assertEquals(OFF, p.evaluate(false, true, false, true));
    }
    @Test public void uncertainDetectionAndLostInputMonitorNeverBlankPhone() {
        DisplayPolicy p = managed();
        assertEquals(NORMAL, p.evaluate(null, true, true, true));
        assertEquals(NONE, p.evaluate(false, true, false, true));
        assertEquals(NORMAL, p.evaluate(false, true, true, false));
        assertEquals(NONE, p.evaluate(true, false, true, true));
    }
    @Test public void physicalWakeOnlyAcceptsKeyDownAndNeverTouchOrKeyUp() {
        assertTrue(PhysicalWakeMonitor.isWake("[ 123.45] /dev/input/event0: EV_KEY KEY_POWER DOWN"));
        assertTrue(PhysicalWakeMonitor.isWake("/dev/input/event3: EV_KEY KEY_WAKEUP DOWN"));
        assertFalse(PhysicalWakeMonitor.isWake("/dev/input/event0: EV_KEY KEY_POWER UP"));
        assertFalse(PhysicalWakeMonitor.isWake("/dev/input/event3: EV_KEY BTN_TOUCH DOWN"));
    }
}
