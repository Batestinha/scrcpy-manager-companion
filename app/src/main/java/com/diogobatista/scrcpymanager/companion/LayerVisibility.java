package com.diogobatista.scrcpymanager.companion;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Front-end visibility remains current when physical display composition is disabled. */
final class LayerVisibility {
    private static final Pattern LAYER = Pattern.compile("^  Layer \\[(\\d+)\\] .*$");

    static Set<Long> onDefaultDisplay(String dump) {
        if (dump == null) return null;
        int start = dump.indexOf("\nComposition list (top to bottom)\n");
        if (start < 0) return null;
        int end = dump.indexOf("\nInput list\n", start);
        if (end < 0) return null;
        Set<Long> visible = new HashSet<>();
        boolean defaultStack = false, sawDefault = false;
        Long layer = null;
        for (String line : dump.substring(start, end).split("\n")) {
            if (line.startsWith("LayerStack=")) {
                defaultStack = line.equals("LayerStack=0");
                sawDefault |= defaultStack;
                layer = null;
            } else if (line.startsWith("  Layer ")) {
                Matcher match = LAYER.matcher(line);
                if (defaultStack && !match.matches()) return null;
                layer = defaultStack ? Long.parseLong(match.group(1)) : null;
            } else if (layer != null && line.startsWith("    visible reason=")) {
                visible.add(layer);
                layer = null;
            } else if (layer != null && line.startsWith("    invisible reason=")) {
                layer = null;
            }
        }
        return sawDefault && !visible.isEmpty() ? visible : null;
    }
}
