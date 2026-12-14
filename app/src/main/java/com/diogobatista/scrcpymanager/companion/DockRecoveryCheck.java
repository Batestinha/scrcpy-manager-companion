package com.diogobatista.scrcpymanager.companion;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

final class DockRecoveryCheck {
    enum Port { OPEN, CLOSED, UNKNOWN }
    enum Result { LISTENING, WAITING_FOR_DOCK, PROBE_FAILED, REQUEST_FAILED, REQUESTED, SCHEDULE_FAILED }

    interface Pause {
        void await() throws InterruptedException;
    }

    private DockRecoveryCheck() {}

    static Result recover(BooleanSupplier hasEthernet, Supplier<Port> probe, BooleanSupplier requestStart,
                          Pause pause, int checks) throws InterruptedException {
        if (!hasEthernet.getAsBoolean()) return Result.WAITING_FOR_DOCK;
        Port initial = probe.get();
        if (initial == Port.OPEN) return Result.LISTENING;
        if (initial == Port.UNKNOWN) return Result.PROBE_FAILED;
        if (!hasEthernet.getAsBoolean()) return Result.WAITING_FOR_DOCK;
        if (!requestStart.getAsBoolean()) return Result.REQUEST_FAILED;

        for (int i = 0; i < checks; i++) {
            pause.await();
            if (!hasEthernet.getAsBoolean()) return Result.WAITING_FOR_DOCK;
            if (probe.get() == Port.OPEN) return Result.LISTENING;
        }
        return Result.REQUESTED;
    }
}
