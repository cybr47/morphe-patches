/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.patches.utils;

import androidx.annotation.Nullable;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import app.morphe.extension.shared.Logger;

/**
 * Logs the structure of the feed cards that keep the layout of YouTube, so a new kind of card can be supported.
 * Only the field numbers, the numbers and the template names are logged. The texts, such as the titles,
 * the channels and the video ids, are never logged.
 */
public final class FeedCardDiagnostics {

    /** Read only when an element is logged, as the settings are not available in the unit tests. */
    private static final class Debugging {
        static final boolean ENABLED = Logger.isDebugEnabled();
    }

    private static final int MAX_LOGGED = 12;
    private static final int MAX_LENGTH = 9000;
    private static final int LINE_LENGTH = 3000;
    private static final int MAX_DEPTH = 24;

    private static final Set<String> logged = Collections.synchronizedSet(new HashSet<>());

    private FeedCardDiagnostics() {
    }

    /**
     * Logs an element once for each result and template.
     *
     * @param result What was done with the element.
     * @param classicUri Version of the classic template, or null if it's not known.
     */
    public static void log(String result, byte[] bytes, @Nullable String classicUri) {
        if (!Debugging.ENABLED || logged.size() >= MAX_LOGGED) {
            return;
        }
        try {
            List<ProtoNode> element = ProtoNode.parse(bytes);
            if (element == null) {
                return;
            }
            String template = findTemplate(element);
            if (!logged.add(result + template)) {
                return;
            }
            String structure = describe(element);
            Logger.printDebug(() -> "Feed card: " + result + " template: " + template
                    + " classic template: " + classicUri);
            for (int start = 0; start < structure.length(); start += LINE_LENGTH) {
                String line = structure.substring(start, Math.min(structure.length(), start + LINE_LENGTH));
                Logger.printDebug(() -> "Feed card structure: " + line);
            }
        } catch (Exception ex) {
            Logger.printException(() -> "FeedCardDiagnostics failure", ex);
        }
    }

    private static String findTemplate(List<ProtoNode> element) {
        for (ProtoNode node : ProtoNode.textNodes(element)) {
            String text = node.getText();
            if (isTemplateName(text)) {
                return text;
            }
        }
        return "none";
    }

    /**
     * @return If the text is only the name and the version of a template, such as "lockup.eml-fe|a8d3a40ddfa892c1".
     */
    static boolean isTemplateName(String text) {
        return text.length() < 120 && text.matches("[a-z0-9_]+\\.e(?:ml)?[a-z0-9-]*\\|[0-9a-z]+");
    }

    static String describe(List<ProtoNode> message) {
        StringBuilder builder = new StringBuilder();
        describe(message, builder, 0);
        return builder.toString();
    }

    private static void describe(List<ProtoNode> message, StringBuilder builder, int depth) {
        for (ProtoNode node : message) {
            if (builder.length() > MAX_LENGTH) {
                return;
            }
            builder.append(node.getFieldNumber());
            List<ProtoNode> children = node.children;
            Long varint = node.getVarint();
            if (node.isText()) {
                String text = node.getText();
                builder.append(isTemplateName(text) ? "=" + text : "=text" + text.length());
            } else if (children != null) {
                builder.append('{');
                if (depth < MAX_DEPTH) {
                    describe(children, builder, depth + 1);
                }
                builder.append('}');
            } else if (varint != null) {
                builder.append('=').append(varint);
            }
            builder.append(' ');
        }
    }
}
