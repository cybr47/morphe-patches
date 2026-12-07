/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5799
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to Morphe contributions.
 */

package app.morphe.extension.youtube.patches;

import androidx.annotation.Nullable;

import com.google.android.libraries.elements.converters.properties.ClassPropertiesConverter;
import com.google.protobuf.MessageLite;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.patches.components.ByteArrayFilterGroup;

@SuppressWarnings("unused")
public final class DisableRenderNextPatch {

    /**
     * Protobuf key of the ClassProperties extension (503223997) of the element properties,
     * the CSS classes of the element.
     */
    private static final ByteArrayFilterGroup CLASS_PROPERTIES = new ByteArrayFilterGroup(
            null,
            new byte[]{(byte) 0xEA, (byte) 0xEB, (byte) 0xD2, (byte) 0xFF, 0x0E}
    );

    private static final byte[] EMPTY_ELEMENT = new byte[0];

    /**
     * Litho cannot style the elements styled with CSS: resolving their CSS classes throws an exception,
     * such as "Align items must have an identifier value" or "Invalid CSSValue type `variable_ref`",
     * or crashes the app natively.
     * <p>
     * An element is styled with CSS if it declares CSS classes. The stylesheet the classes are resolved with
     * is not always declared by the element itself, such as when the classes use CSS variables
     * of a stylesheet sent with another element, so the stylesheet is not required.
     */
    private static boolean isStyledWithCss(byte[] element) {
        return CLASS_PROPERTIES.check(element).isFiltered();
    }

    /**
     * Injection point.
     * <p>
     * The stock app presents the elements styled with CSS with RenderNext, when the server enables it
     * with the enable_rendernext field of the element.
     *
     * @return The element, if it's styled with CSS, so the RenderNext enablement check reads it.
     *         Otherwise an empty element, so the element is not RenderNext and is presented with Litho.
     */
    @Nullable
    public static byte[] getRenderNextCheckElement(@Nullable byte[] element) {
        if (element == null) {
            return null;
        }

        if (isStyledWithCss(element)) {
            Logger.printDebug(() -> "Element styled with CSS, RenderNext enablement check is kept");
            return element;
        }

        return EMPTY_ELEMENT;
    }

    /**
     * Injection point.
     * <p>
     * The server can also enable RenderNext with the RenderNext field of the element config,
     * instead of the enable_rendernext field of the element. It's kept for the elements styled with CSS.
     *
     * @param enabled The RenderNext field of the element config.
     * @param element The element the config belongs to.
     * @return If the element is presented with RenderNext.
     */
    public static boolean isRenderNextConfigEnabled(boolean enabled, @Nullable Object element) {
        if (!enabled) {
            return false;
        }

        try {
            if (element instanceof MessageLite message && isStyledWithCss(message.toByteArray())) {
                Logger.printDebug(() -> "Element styled with CSS, RenderNext config is kept");
                return true;
            }
        } catch (Exception ex) {
            Logger.printException(() -> "isRenderNextConfigEnabled failure", ex);
        }

        return false;
    }

    /**
     * Injection point.
     * <p>
     * Safeguard for the elements styled with CSS that are still presented with Litho.
     * Resolving their CSS classes can throw an exception, such as "Align items must have an identifier value",
     * which crashes the app as it's thrown after the element was disposed.
     *
     * @return The resolved style, or null if it cannot be resolved, so the element is presented without
     *         the style of its CSS classes instead of crashing the app.
     */
    @Nullable
    public static long[] resolveStyle(ClassPropertiesConverter converter,
                                      String stylesheetId, String themeKey, String classes) {
        try {
            return converter.nativeResolveStyle(stylesheetId, themeKey, classes);
        } catch (RuntimeException ex) {
            Logger.printDebug(() -> "Could not resolve CSS classes: " + classes, ex);
            return null;
        }
    }
}
