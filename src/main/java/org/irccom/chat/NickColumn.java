package org.irccom.chat;

/**
 * Text of the fixed-width nick column in the message view.
 */
public final class NickColumn {

    /** Width of the nick column in characters (monospaced font). */
    public static final int WIDTH = 14;

    private NickColumn() {
    }

    /** Shortens {@code text} to {@code width} characters, ending with "…" when cut. */
    public static String fit(String text, int width) {
        if (text == null) {
            return "";
        }
        if (text.length() <= width) {
            return text;
        }
        return text.substring(0, Math.max(0, width - 1)) + "…";
    }
}
