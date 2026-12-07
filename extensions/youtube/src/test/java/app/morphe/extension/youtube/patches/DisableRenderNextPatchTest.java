/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.patches;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.google.protobuf.ByteString;
import com.google.protobuf.BytesValue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;

public class DisableRenderNextPatchTest {
    private static final byte[] CLASS_PROPERTIES_ONLY = {
            (byte) 0xEA, (byte) 0xEB, (byte) 0xD2, (byte) 0xFF, 0x0E, 0x00
    };
    private static final byte[] STYLESHEET_ONLY = {
            (byte) 0xEA, (byte) 0x81, (byte) 0xD5, (byte) 0xB8, 0x0E, 0x00
    };

    @Test
    public void cssClassesCanUseAnExternalStylesheet() {
        assertSame(CLASS_PROPERTIES_ONLY,
                DisableRenderNextPatch.getCssRenderNextCheckElement(CLASS_PROPERTIES_ONLY));
        assertTrue(DisableRenderNextPatch.isRenderNextConfigEnabled(true, renderer(CLASS_PROPERTIES_ONLY)));
        assertTrue(DisableRenderNextPatch.shouldReturnEmptyLithoComponent(CLASS_PROPERTIES_ONLY));
    }

    @Test
    public void cssTemplateCanSupplyItsClassesLater() {
        byte[] template = "lockup_pure_css.eml-fe|7cc0018b9bd927d9".getBytes(StandardCharsets.UTF_8);
        assertSame(template, DisableRenderNextPatch.getCssRenderNextCheckElement(template));
        assertTrue(DisableRenderNextPatch.shouldReturnEmptyLithoComponent(template));
    }

    @Test
    public void anElementWithoutClassesCanUseLitho() {
        Object ordinaryRenderer = renderer(STYLESHEET_ONLY);
        assertEquals(0, DisableRenderNextPatch.getCssRenderNextCheckElement(STYLESHEET_ONLY).length);
        assertFalse(DisableRenderNextPatch.isRenderNextConfigEnabled(true, ordinaryRenderer));
        assertFalse(DisableRenderNextPatch.shouldReturnEmptyLithoComponent(STYLESHEET_ONLY));
    }

    @Test
    public void configHookPreservesStockDecisionWhenItCannotInspectTheRenderer() {
        assertTrue(DisableRenderNextPatch.isRenderNextConfigEnabled(true, new Object()));
        assertFalse(DisableRenderNextPatch.isRenderNextConfigEnabled(false, renderer(CLASS_PROPERTIES_ONLY)));
    }

    private static BytesValue renderer(byte[] element) {
        return BytesValue.newBuilder().setValue(ByteString.copyFrom(element)).build();
    }
}
