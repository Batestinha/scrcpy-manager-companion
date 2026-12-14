package com.diogobatista.scrcpymanager.companion;

import org.junit.Test;
import java.util.Collections;
import static org.junit.Assert.*;

public class LayerVisibilityTest {
    @Test public void usesOnlyDefaultDisplayComposition() {
        String dump = "\nComposition list (top to bottom)\nLayerStack=13\n"
                + "  Layer [12 mirrored from 3,] (Secure) remote\n    visible reason= buffer=1\n"
                + "LayerStack=0\n  Layer [17] (Secure) actual\n    visible reason= buffer=2\n"
                + "  Layer [18] hidden\n    invisible reason=hidden\n"
                + "\nInput list\nLayerStack=0\n  Layer [19] input-only\n    visible reason=buffer\n";
        assertEquals(Collections.singleton(17L), LayerVisibility.onDefaultDisplay(dump));
    }
    @Test public void incompleteOrUnsupportedDumpIsUnknown() {
        assertNull(LayerVisibility.onDefaultDisplay(""));
        assertNull(LayerVisibility.onDefaultDisplay("\nComposition list (top to bottom)\nLayerStack=0\n"));
        assertNull(LayerVisibility.onDefaultDisplay("\nComposition list (top to bottom)\nLayerStack=0\n  Layer [changed] name\n\nInput list\n"));
    }
}
