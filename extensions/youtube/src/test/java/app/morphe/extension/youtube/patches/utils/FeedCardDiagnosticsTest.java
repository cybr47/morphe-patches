/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.patches.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FeedCardDiagnosticsTest {

    @Test
    public void logsTemplatesAndNeverTexts() throws Exception {
        byte[] message = ProtoNode.concat(
                ProtoNode.encodeString(1, "lockup_css.e|a8d3a40ddfa892c1"),
                ProtoNode.encodeString(2, "Title of a video"),
                ProtoNode.encodeString(3, "https://i.ytimg.com/vi/dQw4w9WgXcQ/hq720.jpg"));
        assertEquals("1=lockup_css.e|a8d3a40ddfa892c1 2=text16 3=text44 ",
                FeedCardDiagnostics.describe(ProtoNode.parse(message)));
    }

    @Test
    public void findsCssCards() {
        assertTrue(ElementTemplate.isCssCard("lockup_pure_css.eml-fe|ac6591726e1aa2e8"));
        assertTrue(ElementTemplate.isCssCard("lockup_css.e|a8d3a40d"));
        assertTrue(ElementTemplate.isCssCard("lockup_css.eml-fe|a8d3a40d"));
        assertFalse(ElementTemplate.isCssCard("lockup.eml-fe|4f8793e00876d6eb"));
        assertFalse(ElementTemplate.isCssCard("shorts_lockup_css.e|a8d3a40d"));
        assertFalse(ElementTemplate.isCssCard("lockup_metadata.e|a8d3a40d"));
        assertFalse(ElementTemplate.isTemplate("lockup_pure_css.eml-fe|ac6591726e1aa2e8", "lockup.e"));
    }
}
