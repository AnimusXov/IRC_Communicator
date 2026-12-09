package org.irccom.chat;

import java.util.ArrayList;
import java.util.List;

/**
 * mIRC formatting codes: \x02 bold, \x03 colour (fg[,bg]), \x1D italic, \x1F underline,
 * \x1E strikethrough, \x11 monospace, \x16 reverse, \x0F reset.
 */
public final class IrcFormatting {

    public static final char BOLD = '\u0002';
    public static final char COLOR = '\u0003';
    public static final char ITALIC = '\u001D';
    public static final char UNDERLINE = '\u001F';
    public static final char STRIKE = '\u001E';
    public static final char MONOSPACE = '\u0011';
    public static final char REVERSE = '\u0016';
    public static final char RESET = '\u000F';

    /** The 16 standard mIRC colours. */
    private static final String[] PALETTE = {
            "#FFFFFF", "#000000", "#00007F", "#009300", "#FF0000", "#7F0000", "#9C009C", "#FC7F00",
            "#FFFF00", "#00FC00", "#009393", "#00FFFF", "#0000FC", "#FF00FF", "#7F7F7F", "#D2D2D2"
    };

    /** A run of text with one set of attributes. Colours are mIRC numbers or null. */
    public static final class Span {
        public final String text;
        public final boolean bold;
        public final boolean italic;
        public final boolean underline;
        public final Integer foreground;
        public final Integer background;

        Span(String text, boolean bold, boolean italic, boolean underline, Integer foreground, Integer background) {
            this.text = text;
            this.bold = bold;
            this.italic = italic;
            this.underline = underline;
            this.foreground = foreground;
            this.background = background;
        }
    }

    private IrcFormatting() {
    }

    /** Hex colour for an mIRC colour number, or null for "default" (99) and unknown numbers. */
    public static String colorHex(Integer number) {
        if (number == null || number < 0 || number >= PALETTE.length) {
            return null;
        }
        return PALETTE[number];
    }

    public static String strip(String text) {
        StringBuilder out = new StringBuilder();
        for (Span span : parse(text)) {
            out.append(span.text);
        }
        return out.toString();
    }

    public static List<Span> parse(String text) {
        List<Span> spans = new ArrayList<>();
        if (text == null) {
            return spans;
        }
        boolean bold = false;
        boolean italic = false;
        boolean underline = false;
        boolean reverse = false;
        Integer fg = null;
        Integer bg = null;
        StringBuilder current = new StringBuilder();
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            boolean isCode = c == BOLD || c == COLOR || c == ITALIC || c == UNDERLINE || c == STRIKE
                    || c == MONOSPACE || c == REVERSE || c == RESET;
            if (!isCode) {
                current.append(c);
                i++;
                continue;
            }
            flush(spans, current, bold, italic, underline, reverse, fg, bg);
            i++;
            switch (c) {
                case BOLD:
                    bold = !bold;
                    break;
                case ITALIC:
                    italic = !italic;
                    break;
                case UNDERLINE:
                    underline = !underline;
                    break;
                case REVERSE:
                    reverse = !reverse;
                    break;
                case RESET:
                    bold = italic = underline = reverse = false;
                    fg = bg = null;
                    break;
                case COLOR:
                    int[] read = readNumber(text, i);
                    if (read == null) {
                        fg = bg = null; // bare \x03 resets the colours
                    } else {
                        fg = read[0];
                        i = read[1];
                        if (i + 1 < text.length() && text.charAt(i) == ',' && Character.isDigit(text.charAt(i + 1))) {
                            int[] second = readNumber(text, i + 1);
                            bg = second[0];
                            i = second[1];
                        }
                    }
                    break;
                default:
                    break; // strikethrough / monospace are only stripped
            }
        }
        flush(spans, current, bold, italic, underline, reverse, fg, bg);
        return spans;
    }

    // up to two digits starting at index; returns {value, nextIndex} or null
    private static int[] readNumber(String text, int index) {
        int end = index;
        while (end < text.length() && end - index < 2 && Character.isDigit(text.charAt(end))) {
            end++;
        }
        if (end == index) {
            return null;
        }
        return new int[]{Integer.parseInt(text.substring(index, end)), end};
    }

    private static void flush(List<Span> spans, StringBuilder current, boolean bold, boolean italic,
                              boolean underline, boolean reverse, Integer fg, Integer bg) {
        if (current.length() == 0) {
            return;
        }
        Integer foreground = fg;
        Integer background = bg;
        if (reverse) {
            foreground = bg == null ? 0 : bg;
            background = fg == null ? 1 : fg;
        }
        spans.add(new Span(current.toString(), bold, italic, underline, foreground, background));
        current.setLength(0);
    }
}
