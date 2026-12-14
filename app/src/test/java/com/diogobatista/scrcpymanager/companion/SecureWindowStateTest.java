package com.diogobatista.scrcpymanager.companion;

import org.junit.Test;
import static org.junit.Assert.*;

public class SecureWindowStateTest {
    private String window(String flags, String visibility) {
        return "  Window #0 Window{123 u0 Test}:\n    mDisplayId=0\n    mAttrs={type=BASE_APPLICATION\n      fl=" + flags + "}\n    mViewVisibility=0x0 mObscured=false\n    mHasSurface=true\n    isOnScreen=true\n    isVisible=" + visibility + "\n";
    }
    @Test public void detectsSecureFlagWithoutInspectingPixels() { assertEquals(true, SecureWindowState.visibleSecure(window("LAYOUT_IN_SCREEN SECURE", "true"))); }
    @Test public void acceptsNumericFlags() { assertEquals(true, SecureWindowState.visibleSecure(window("0x2000", "true"))); }
    @Test public void hiddenOrOccludedSecureWindowDoesNotHoldScreenOn() {
        assertEquals(false, SecureWindowState.visibleSecure(window("SECURE", "false")));
        assertEquals(false, SecureWindowState.visibleSecure(window("SECURE", "true").replace("mObscured=false", "mObscured=true")));
    }
    @Test public void ignoresOtherDisplayAndStaleFlagCopies() {
        assertEquals(false, SecureWindowState.visibleSecure(window("SECURE", "true").replace("mDisplayId=0", "mDisplayId=2")));
        assertEquals(false, SecureWindowState.visibleSecure(window("LAYOUT_IN_SCREEN", "true") + "    last configuration fl=SECURE\n"));
    }
    @Test public void malformedProbeIsUnknownNotNormalContent() {
        assertNull(SecureWindowState.visibleSecure("Permission denied"));
        assertNull(SecureWindowState.visibleSecure(window("SECURE", "true").replace("      fl=", "      missing=")));
    }
}
