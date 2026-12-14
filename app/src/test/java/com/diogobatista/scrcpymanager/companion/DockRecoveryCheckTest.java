package com.diogobatista.scrcpymanager.companion;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;

public final class DockRecoveryCheckTest {
    @Test public void waitsForEthernetBeforeProbingOrRequestingStart() throws Exception {
        assertEquals(DockRecoveryCheck.Result.WAITING_FOR_DOCK, DockRecoveryCheck.recover(
                () -> false, () -> { throw new AssertionError("Probed away from the dock"); },
                DockRecoveryCheckTest::unexpectedStart, () -> {}, 2));
    }

    @Test public void healthyListenerDoesNotTriggerStart() throws Exception {
        assertEquals(DockRecoveryCheck.Result.LISTENING, DockRecoveryCheck.recover(
                () -> true, () -> DockRecoveryCheck.Port.OPEN, DockRecoveryCheckTest::unexpectedStart, () -> {}, 2));
    }

    @Test public void blockedProbeDoesNotTriggerStart() throws Exception {
        assertEquals(DockRecoveryCheck.Result.PROBE_FAILED, DockRecoveryCheck.recover(
                () -> true, () -> DockRecoveryCheck.Port.UNKNOWN, DockRecoveryCheckTest::unexpectedStart, () -> {}, 2));
    }

    @Test public void detectsListenerAfterOneStartRequest() throws Exception {
        AtomicInteger probes = new AtomicInteger();
        AtomicInteger requests = new AtomicInteger();
        assertEquals(DockRecoveryCheck.Result.LISTENING, DockRecoveryCheck.recover(() -> true,
                () -> probes.incrementAndGet() >= 3 ? DockRecoveryCheck.Port.OPEN : DockRecoveryCheck.Port.CLOSED,
                () -> requests.incrementAndGet() == 1, () -> {}, 3));
        assertEquals(1, requests.get());
    }

    @Test public void unconfirmedStartDoesNotReportAnOpenListener() throws Exception {
        AtomicInteger probes = new AtomicInteger();
        AtomicInteger requests = new AtomicInteger();
        assertEquals(DockRecoveryCheck.Result.REQUESTED, DockRecoveryCheck.recover(() -> true,
                () -> { probes.incrementAndGet(); return DockRecoveryCheck.Port.CLOSED; },
                () -> requests.incrementAndGet() == 1, () -> {}, 3));
        assertEquals(1, requests.get());
        assertEquals(4, probes.get());
    }

    @Test public void undockBeforeRequestPreventsStart() throws Exception {
        AtomicInteger networkChecks = new AtomicInteger();
        assertEquals(DockRecoveryCheck.Result.WAITING_FOR_DOCK, DockRecoveryCheck.recover(
                () -> networkChecks.getAndIncrement() == 0, () -> DockRecoveryCheck.Port.CLOSED,
                DockRecoveryCheckTest::unexpectedStart, () -> {}, 2));
    }

    private static boolean unexpectedStart() {
        throw new AssertionError("Unexpected Shizuku start");
    }
}
