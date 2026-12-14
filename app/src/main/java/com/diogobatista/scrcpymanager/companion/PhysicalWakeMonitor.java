package com.diogobatista.scrcpymanager.companion;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/** Only physical wake/power key presses are consumed; other input is discarded. */
final class PhysicalWakeMonitor {
    private static final Pattern WAKE = Pattern.compile(".*\\bEV_KEY\\s+(KEY_POWER|KEY_WAKEUP)\\s+DOWN\\s*$");
    private volatile java.lang.Process process;
    private volatile boolean stopping;
    private volatile boolean available;
    private Thread worker;

    static boolean isWake(String line) { return WAKE.matcher(line).matches(); }
    boolean available() { return available && process != null && process.isAlive(); }
    void start(Runnable wake) {
        worker = new Thread(() -> {
            try {
                process = new ProcessBuilder("/system/bin/getevent", "-lt").redirectErrorStream(true).start();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                    available = true;
                    String line;
                    while (!stopping && (line = reader.readLine()) != null) {
                        if (line.contains("Permission denied")) { available = false; break; }
                        if (isWake(line)) wake.run();
                    }
                }
            } catch (Exception ignored) {
                // Policy refuses automatic blanking if deliberate wakes cannot be observed.
            } finally {
                available = false;
                if (process != null) process.destroy();
            }
        }, "display-physical-wake");
        worker.setDaemon(true);
        worker.start();
    }
    void shutdown() {
        stopping = true;
        if (process != null) process.destroy();
        if (worker != null) worker.interrupt();
    }
}
