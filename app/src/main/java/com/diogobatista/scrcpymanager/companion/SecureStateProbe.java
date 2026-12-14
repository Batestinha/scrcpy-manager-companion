package com.diogobatista.scrcpymanager.companion;

import java.util.concurrent.Callable;

/** Retry a torn metadata snapshot before it can cause a physical power change. */
final class SecureStateProbe {
    static Boolean read(Callable<Boolean> snapshot) throws Exception {
        for (int attempt = 0; attempt < 3; attempt++) {
            Boolean secure = snapshot.call();
            if (secure != null) return secure;
        }
        // Persistent uncertainty still restores the physical panel. A known
        // secure result returns on its first observation without a delay.
        return null;
    }
}
