package com.diogobatista.scrcpymanager.companion;

import org.junit.Test;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

public class SecureStateProbeTest {
    private DisplayPolicy policy() {
        DisplayPolicy policy = new DisplayPolicy();
        policy.setIntent(DisplayPolicy.Intent.MANAGED);
        return policy;
    }
    @Test public void transientLaunchMetadataGapDoesNotWakePhysicalPanel() throws Exception {
        AtomicInteger reads = new AtomicInteger();
        Boolean observed = SecureStateProbe.read(() -> reads.getAndIncrement() < 2 ? null : Boolean.FALSE);
        assertEquals(DisplayPolicy.Action.NONE, policy().evaluate(observed, true, true, true));
    }
    @Test public void secureAppearanceStillRestoresPowerOnFirstKnownObservation() throws Exception {
        AtomicInteger reads = new AtomicInteger();
        Boolean observed = SecureStateProbe.read(() -> {
            if (reads.getAndIncrement() > 0) fail("Known secure state must not wait for another sample");
            return Boolean.TRUE;
        });
        assertEquals(DisplayPolicy.Action.NORMAL, policy().evaluate(observed, true, true, true));
        reads.set(0);
        observed = SecureStateProbe.read(() -> reads.getAndIncrement() == 0 ? null : Boolean.TRUE);
        assertEquals(DisplayPolicy.Action.NORMAL, policy().evaluate(observed, true, true, true));
    }
    @Test public void persistentUnknownStillRestoresPowerWithBoundedReads() throws Exception {
        AtomicInteger reads = new AtomicInteger();
        Boolean observed = SecureStateProbe.read(() -> {
            assertTrue("Uncertainty must not retry indefinitely", reads.incrementAndGet() <= 3);
            return null;
        });
        assertEquals(DisplayPolicy.Action.NORMAL, policy().evaluate(observed, true, true, true));
    }
}
