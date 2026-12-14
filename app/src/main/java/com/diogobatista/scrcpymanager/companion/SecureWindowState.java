package com.diogobatista.scrcpymanager.companion;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads metadata only. Secure pixels are never captured or inspected. */
final class SecureWindowState {
    private static final Pattern HEADER = Pattern.compile("(?m)^  Window #[0-9]+ Window\\{[^\\r\\n]*");
    private static final Pattern FLAGS = Pattern.compile("(?m)^\\s{6}fl=([^\\r\\n}]*)");
    private static final Pattern SECURE = Pattern.compile("(?:^|\\s)(?:FLAG_)?SECURE(?:\\s|$)");
    private static final Pattern HEX = Pattern.compile("^(?:0x)?([0-9a-fA-F]+)$");

    static Boolean visibleSecure(String dump) {
        if (dump == null) return null;
        Matcher headers = HEADER.matcher(dump);
        int start = -1, count = 0;
        boolean unknown = false;
        while (headers.find()) {
            if (start >= 0) {
                Boolean secure = window(dump.substring(start, headers.start()));
                if (Boolean.TRUE.equals(secure)) return true;
                unknown |= secure == null;
            }
            start = headers.start();
            count++;
        }
        if (start >= 0) {
            Boolean secure = window(dump.substring(start));
            if (Boolean.TRUE.equals(secure)) return true;
            unknown |= secure == null;
        }
        return count == 0 || unknown ? null : false;
    }

    private static Boolean window(String block) {
        if (!Pattern.compile("\\bmDisplayId=0\\b").matcher(block).find()) return false;
        if (block.contains("isVisible=false") || block.contains("isOnScreen=false")
                || block.contains("mHasSurface=false") || block.contains("mObscured=true")) return false;
        if (!block.contains("isVisible=true") || !block.contains("isOnScreen=true")
                || !block.contains("mHasSurface=true")) return null;
        // Only the current mAttrs flags: last-reported configurations can be stale.
        int attrs = block.indexOf("mAttrs=");
        int end = block.indexOf("mViewVisibility=", attrs);
        if (attrs < 0 || end < 0) return null;
        Matcher flags = FLAGS.matcher(block.substring(attrs, end));
        if (!flags.find()) return null;
        String value = flags.group(1).trim();
        if (SECURE.matcher(value).find()) return true;
        Matcher hex = HEX.matcher(value);
        if (hex.matches()) {
            try { return (Long.parseLong(hex.group(1), 16) & 0x2000) != 0; }
            catch (NumberFormatException ignored) { return null; }
        }
        return false;
    }
}
