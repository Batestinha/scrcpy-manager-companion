package com.diogobatista.scrcpymanager.companion;

import android.util.Log;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import java.util.function.Supplier;
import org.json.JSONObject;

/** Session-bound phone-side policy. WATCH updates for audio never change display intent. */
final class DisplayPolicyGuard {
    private static final String TAG = "ScrcpyDisplayPolicy";
    private static final File MARKER = new File("/data/local/tmp/scrcpy-manager-companion.display-policy");
    private final Supplier<String> liveSession;
    private final DisplayPolicy policy = new DisplayPolicy();
    private final PhysicalWakeMonitor input = new PhysicalWakeMonitor();
    private String session;
    private volatile boolean stopping;
    private Thread worker;
    private Boolean secure, panelOff;
    private boolean logicalOn;
    private String lastError;
    private long sampledAt;

    DisplayPolicyGuard(Supplier<String> liveSession) { this.liveSession = liveSession; }

    synchronized void start() {
        try {
            if (MARKER.exists()) {
                String[] fields = new String(Files.readAllBytes(MARKER.toPath()), StandardCharsets.UTF_8).trim().split(" ");
                if (fields.length == 2 && fields[0].equals(liveSession.get())) {
                    UUID.fromString(fields[0]);
                    session = fields[0]; policy.setIntent(DisplayPolicy.Intent.valueOf(fields[1]));
                } else Files.deleteIfExists(MARKER.toPath());
            }
        } catch (Exception error) { Log.w(TAG, "Cannot reload display intent", error); }
        input.start(this::physicalWake);
        worker = new Thread(this::monitor, "display-policy");
        worker.setDaemon(true); worker.start();
    }

    synchronized void setIntent(String requestedSession, String value) throws Exception {
        if (!requestedSession.equals(liveSession.get())) throw new IllegalStateException("Display policy requires this live wired video session");
        DisplayPolicy.Intent intent;
        if ("managed".equals(value)) intent = DisplayPolicy.Intent.MANAGED;
        else if ("user".equals(value)) intent = DisplayPolicy.Intent.USER;
        else throw new IllegalArgumentException("Invalid display intent");
        session = requestedSession;
        policy.setIntent(intent);
        persist();
        // The scrcpy panel write precedes this message. A sample may have raced
        // between them, so taking manual ownership must also restore its power.
        if (intent == DisplayPolicy.Intent.USER && DisplayPower.isLogicalOn()
                && !DisplayPower.restoreNormal())
            throw new IllegalStateException("Cannot restore manual display power");
        Log.i(TAG, "Intent=" + value + " session=" + session);
    }

    private synchronized void physicalWake() {
        if (session == null || !session.equals(liveSession.get())) return;
        policy.setIntent(DisplayPolicy.Intent.USER);
        try { persist(); }
        catch (Exception error) { Log.e(TAG, "Cannot persist physical wake override", error); }
        // Close a possible race with a panel-off write; do not wake actual sleep.
        try { if (DisplayPower.isLogicalOn()) DisplayPower.restoreNormal(); }
        catch (Exception error) { Log.w(TAG, "Cannot verify physical wake", error); }
        Log.i(TAG, "Intent=user physical-wake");
    }

    private void monitor() {
        while (!stopping) {
            try { sample(); }
            catch (Exception error) {
                synchronized (this) {
                    if (lastError == null) Log.w(TAG, "Display policy probe failed", error);
                    lastError = error.getClass().getSimpleName();
                    // Metadata loss must not strand a secure foreground app on a dark panel.
                    try {
                        if (!stopping && session != null && session.equals(liveSession.get())
                                && policy.intent() == DisplayPolicy.Intent.MANAGED && DisplayPower.isLogicalOn())
                            DisplayPower.restoreNormal();
                    } catch (Exception ignored) { }
                }
            }
            try { Thread.sleep(500); }
            catch (InterruptedException ignored) { return; }
        }
    }

    private void sample() throws Exception {
        String observedSession;
        synchronized (this) {
            if (session == null) return;
            observedSession = session;
        }
        String owner = liveSession.get();
        if (!observedSession.equals(owner)) {
            synchronized (this) {
                if (observedSession.equals(session)) {
                    session = null; policy.setIntent(DisplayPolicy.Intent.DISABLED);
                    Files.deleteIfExists(MARKER.toPath());
                }
            }
            return;
        }
        boolean observedLogical = DisplayPower.isLogicalOn();
        Boolean observedSecure = observedLogical ? SecureStateProbe.read(this::readSecureState) : null;
        if (observedLogical && !DisplayPower.isLogicalOn()) {
            // Proximity/sleep may change while the metadata is being sampled.
            observedLogical = false;
            observedSecure = null;
        }
        Boolean observedOff = DisplayPower.panelOff();
        synchronized (this) {
            if (stopping || !observedSession.equals(session) || !observedSession.equals(liveSession.get())) return;
            logicalOn = observedLogical; secure = observedSecure; panelOff = observedOff;
            sampledAt = System.currentTimeMillis();
            DisplayPolicy.Action action = policy.evaluate(secure, logicalOn, panelOff, input.available());
            if (action != DisplayPolicy.Action.NONE) {
                boolean on = action == DisplayPolicy.Action.NORMAL;
                if (!DisplayPower.setPower(on)) throw new IllegalStateException("Panel power request failed");
                Boolean verifiedOff = DisplayPower.panelOff();
                if (verifiedOff == null || verifiedOff == on) throw new IllegalStateException("Panel power verification failed");
                panelOff = verifiedOff;
                Log.i(TAG, "Panel=" + (on ? "normal" : "off") + " reason=" + policy.reason());
            }
            lastError = null;
        }
    }

    private Boolean readSecureState() throws Exception {
        Boolean windowSecure = SecureWindowState.visibleSecure(
                ShellCommand.run("/system/bin/dumpsys", "window", "windows"));
        if (Boolean.TRUE.equals(windowSecure)) return Boolean.TRUE;
        Boolean layerSecure = SecureLayerState.visibleSecure(ShellCommand.runBytes(
                "/system/bin/dumpsys", "SurfaceFlinger", "--proto"),
                ShellCommand.run("/system/bin/dumpsys", "SurfaceFlinger"));
        return DisplayPolicy.combineSecure(windowSecure, layerSecure);
    }

    synchronized String status() throws Exception {
        return new JSONObject().put("schemaVersion", 1).put("session", session == null ? JSONObject.NULL : session)
                .put("intent", policy.intent().name().toLowerCase(java.util.Locale.ROOT)).put("reason", policy.reason())
                .put("secure", secure == null ? JSONObject.NULL : secure).put("logicalOn", logicalOn)
                .put("panelOff", panelOff == null ? JSONObject.NULL : panelOff).put("inputMonitor", input.available())
                .put("sampledAt", sampledAt).put("error", lastError == null ? JSONObject.NULL : lastError).toString();
    }
    private void persist() throws Exception {
        File temp = new File(MARKER.getPath() + ".tmp");
        try (java.io.FileOutputStream output = new java.io.FileOutputStream(temp)) {
            output.write((session + " " + policy.intent().name() + "\n").getBytes(StandardCharsets.UTF_8));
            output.getFD().sync();
        }
        Files.move(temp.toPath(), MARKER.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
    void shutdown() {
        synchronized (this) { stopping = true; }
        input.shutdown();
        if (worker != null) worker.interrupt();
        // Preserve intent across daemon replacement; the cable watch owns final cleanup.
    }
}
