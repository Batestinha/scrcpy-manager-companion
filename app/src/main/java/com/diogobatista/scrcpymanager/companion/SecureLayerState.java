package com.diogobatista.scrcpymanager.companion;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Metadata-only reader for AOSP/Perfetto surfaceflinger_layers.proto. Unknown formats fail open. */
final class SecureLayerState {
    private static final long MAGIC = 0x454341525452594cL;
    static Boolean visibleSecure(byte[] bytes) {
        return visibleSecure(bytes, null, false);
    }
    static Boolean visibleSecure(byte[] bytes, String compositionDump) {
        Set<Long> visible = LayerVisibility.onDefaultDisplay(compositionDump);
        if (visible == null) return null;
        return visibleSecure(bytes, visible, true);
    }
    private static Boolean visibleSecure(byte[] bytes, Set<Long> frontEndVisible, boolean useFrontEnd) {
        try {
            List<Field> file = fields(bytes);
            if (number(file, 1, -1) != MAGIC) return null;
            List<Field> snapshot = null;
            for (Field field : file) if (field.id == 2 && field.wire == 2) snapshot = fields(field.bytes);
            if (snapshot == null || number(snapshot, 5, 0) != 0) return null;
            Map<Long, Layer> layers = new HashMap<>();
            for (Field field : fields(message(snapshot, 3))) if (field.id == 1 && field.wire == 2) {
                List<Field> values = fields(field.bytes, true);
                // Detached/other-display layers cannot affect the default display.
                if (number(values, 9, 0) != 0) continue;
                Layer layer = new Layer();
                layer.id = number(values, 1, -1); layer.parent = number(values, 25, -1);
                layer.stack = number(values, 9, 0); layer.flags = number(values, 22, 0);
                layer.protectedBuffer = number(values, 36, 0) != 0;
                layer.visible = useFrontEnd ? frontEndVisible.contains(layer.id) : hasArea(message(values, 7));
                if (layer.id < 0) return null;
                layers.put(layer.id, layer);
            }
            if (layers.isEmpty()) return null;
            if (useFrontEnd && !layers.keySet().containsAll(frontEndVisible)) return null;
            for (Layer layer : layers.values()) {
                if (!layer.visible || layer.stack != 0) continue;
                boolean secure = layer.protectedBuffer;
                boolean hidden = false;
                Set<Long> seen = new HashSet<>();
                Layer ancestor = layer;
                while (ancestor != null) {
                    if (!seen.add(ancestor.id)) return null;
                    secure |= (ancestor.flags & 0x80) != 0;
                    hidden |= (ancestor.flags & 1) != 0;
                    ancestor = layers.get(ancestor.parent);
                }
                if (secure && !hidden) return true;
            }
            return false;
        } catch (Exception malformed) { return null; }
    }

    private static boolean hasArea(byte[] region) {
        for (Field field : fields(region)) if (field.id == 2 && field.wire == 2) {
            List<Field> rect = fields(field.bytes);
            if ((int) number(rect, 3, 0) > (int) number(rect, 1, 0)
                    && (int) number(rect, 4, 0) > (int) number(rect, 2, 0)) return true;
        }
        return false;
    }
    private static byte[] message(List<Field> fields, int id) {
        for (Field field : fields) if (field.id == id && field.wire == 2) return field.bytes;
        return new byte[0];
    }
    private static long number(List<Field> fields, int id, long fallback) {
        for (Field field : fields) if (field.id == id && field.wire != 2) return field.number;
        return fallback;
    }
    private static List<Field> fields(byte[] bytes) { return fields(bytes, false); }
    private static List<Field> fields(byte[] bytes, boolean stopAtOtherStack) {
        List<Field> result = new ArrayList<>();
        Reader reader = new Reader(bytes);
        while (reader.offset < bytes.length) {
            long tag = reader.varint();
            Field field = new Field(); field.id = (int) (tag >>> 3); field.wire = (int) (tag & 7);
            if (field.id == 0) throw new IllegalArgumentException("Invalid protobuf field");
            if (field.wire == 0) field.number = reader.varint();
            else if (field.wire == 1 || field.wire == 5) {
                int length = field.wire == 1 ? 8 : 4;
                reader.require(length);
                for (int i = 0; i < length; i++) field.number |= (long) (bytes[reader.offset++] & 255) << (8 * i);
            } else if (field.wire == 2) {
                long size = reader.varint();
                if (size > Integer.MAX_VALUE || size < 0) throw new IllegalArgumentException("Oversized message");
                reader.require((int) size);
                field.bytes = java.util.Arrays.copyOfRange(bytes, reader.offset, reader.offset + (int) size);
                reader.offset += (int) size;
            } else throw new IllegalArgumentException("Unsupported protobuf wire type");
            result.add(field);
            if (stopAtOtherStack && field.id == 9 && field.wire == 0 && field.number != 0) return result;
        }
        return result;
    }
    private static final class Reader {
        final byte[] bytes; int offset;
        Reader(byte[] bytes) { this.bytes = bytes; }
        void require(int count) { if (count < 0 || count > bytes.length - offset) throw new IllegalArgumentException("Truncated message"); }
        long varint() {
            long result = 0;
            for (int shift = 0; shift < 64; shift += 7) {
                require(1); int value = bytes[offset++] & 255;
                if (shift == 63 && value > 1) throw new IllegalArgumentException("Oversized varint");
                result |= (long) (value & 127) << shift;
                if ((value & 128) == 0) return result;
            }
            throw new IllegalArgumentException("Invalid varint");
        }
    }
    private static final class Field { int id, wire; long number; byte[] bytes; }
    private static final class Layer { long id, parent, flags, stack; boolean visible, protectedBuffer; }
}
