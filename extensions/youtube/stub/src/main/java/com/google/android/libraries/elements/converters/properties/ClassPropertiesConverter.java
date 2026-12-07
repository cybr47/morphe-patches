package com.google.android.libraries.elements.converters.properties;

/**
 * Converts the CSS classes of an Element to Litho styles.
 */
public final class ClassPropertiesConverter {
    public native long[] nativeResolveStyle(String stylesheetId, String themeKey, String classes);
}
