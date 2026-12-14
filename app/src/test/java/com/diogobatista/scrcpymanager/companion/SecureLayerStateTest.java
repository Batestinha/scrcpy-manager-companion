package com.diogobatista.scrcpymanager.companion;

import org.junit.Test;
import java.io.ByteArrayOutputStream;
import static org.junit.Assert.*;

public class SecureLayerStateTest {
    private byte[] join(byte[]... values) { ByteArrayOutputStream out = new ByteArrayOutputStream(); for (byte[] value : values) out.write(value, 0, value.length); return out.toByteArray(); }
    private byte[] v(long value) { ByteArrayOutputStream out = new ByteArrayOutputStream(); do { int next = (int) value & 127; value >>>= 7; out.write(next | (value == 0 ? 0 : 128)); } while (value != 0); return out.toByteArray(); }
    private byte[] n(int field, long value) { return join(v(field << 3), v(value)); }
    private byte[] m(int field, byte[] value) { return join(v((field << 3) | 2), v(value.length), value); }
    private byte[] layer(int id, int flags, int parent, boolean visible, boolean protectedContent) {
        byte[] rect = join(n(3, 100), n(4, 100));
        return m(1, join(n(1, id), visible ? m(7, m(2, rect)) : new byte[0], n(9, 0), n(22, flags), n(25, parent), n(36, protectedContent ? 1 : 0)));
    }
    private byte[] trace(byte[]... layers) {
        return join(new byte[] {9, 0x4c, 0x59, 0x52, 0x54, 0x52, 0x41, 0x43, 0x45}, m(2, m(3, join(layers))));
    }
    @Test public void detectsSecureAndProtectedSurfaceWithoutWindowFlag() {
        assertEquals(true, SecureLayerState.visibleSecure(trace(layer(1, 0x80, -1, true, false))));
        assertEquals(true, SecureLayerState.visibleSecure(trace(layer(1, 0, -1, true, true))));
    }
    @Test public void inheritsSecurityButNotHiddenAncestors() {
        assertEquals(true, SecureLayerState.visibleSecure(trace(layer(1, 0x80, -1, false, false), layer(2, 0, 1, true, false))));
        assertEquals(false, SecureLayerState.visibleSecure(trace(layer(1, 0x81, -1, false, false), layer(2, 0, 1, true, false))));
    }
    @Test public void invisibleSecureSurfaceDoesNotKeepPanelOn() {
        assertEquals(false, SecureLayerState.visibleSecure(trace(layer(1, 0x80, -1, false, false))));
    }
    @Test public void rejectsTruncatedAndUnsupportedMetadata() {
        assertNull(SecureLayerState.visibleSecure(new byte[] {1, 2, 3}));
        byte[] value = trace(layer(1, 0x80, -1, true, false));
        assertNull(SecureLayerState.visibleSecure(java.util.Arrays.copyOf(value, value.length - 1)));
    }
    private String composed(int id) {
        return "\nComposition list (top to bottom)\nLayerStack=0\n  Layer [" + id
                + "] surface\n    visible reason= buffer=1\n\nInput list\n";
    }
    @Test public void panelOffDoesNotHideSecureSurfaceFromPolicy() {
        assertEquals(true, SecureLayerState.visibleSecure(trace(layer(1, 0x80, -1, false, false)), composed(1)));
        assertEquals(true, SecureLayerState.visibleSecure(trace(layer(1, 0, -1, false, true)), composed(1)));
    }
    @Test public void frontEndVisibilityOverridesStalePhysicalComposition() {
        assertEquals(false, SecureLayerState.visibleSecure(trace(layer(1, 0x80, -1, true, false),
                layer(2, 0, -1, false, false)), composed(2)));
        assertNull(SecureLayerState.visibleSecure(trace(layer(1, 0, -1, true, false)), composed(2)));
    }
}
