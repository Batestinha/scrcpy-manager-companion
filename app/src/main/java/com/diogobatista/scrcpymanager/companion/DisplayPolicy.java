package com.diogobatista.scrcpymanager.companion;

/** Desired panel power is independent of Android's logical display power. */
final class DisplayPolicy {
    enum Intent { DISABLED, MANAGED, USER }
    enum Action { NONE, OFF, NORMAL }
    private Intent intent = Intent.DISABLED;
    private int clearSamples;
    private boolean secureHeld;
    private String reason = "disabled";

    static Boolean combineSecure(Boolean window, Boolean layer) {
        if (Boolean.TRUE.equals(window) || Boolean.TRUE.equals(layer)) return Boolean.TRUE;
        if (window == null || layer == null) return null;
        return Boolean.FALSE;
    }

    synchronized void setIntent(Intent value) {
        intent = value;
        clearSamples = 0;
        secureHeld = false;
        reason = value.name().toLowerCase(java.util.Locale.ROOT);
    }
    synchronized Intent intent() { return intent; }
    synchronized String reason() { return reason; }

    synchronized Action evaluate(Boolean secure, boolean logicalOn, Boolean panelOff, boolean inputAvailable) {
        if (intent == Intent.DISABLED) { reason = "disabled"; return Action.NONE; }
        // Never wake real sleep or defeat the telephone's proximity policy.
        if (!logicalOn) { reason = "logical-display-off"; clearSamples = 0; return Action.NONE; }
        if (intent == Intent.USER) { reason = "user-override"; return Action.NONE; }
        if (!inputAvailable) { reason = "input-monitor-unavailable"; return Boolean.TRUE.equals(panelOff) ? Action.NORMAL : Action.NONE; }
        if (secure == null || secure) {
            secureHeld = true;
            clearSamples = 0;
            reason = secure == null ? "secure-state-unknown" : "secure-content";
            return Boolean.FALSE.equals(panelOff) ? Action.NONE : Action.NORMAL;
        }
        if (secureHeld && ++clearSamples < 2) { reason = "secure-clear-pending"; return Action.NONE; }
        secureHeld = false;
        reason = "normal-content";
        return Boolean.TRUE.equals(panelOff) ? Action.NONE : Action.OFF;
    }
}
