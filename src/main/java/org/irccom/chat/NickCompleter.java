package org.irccom.chat;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Tab completion of nicknames in the input field. Pressing Tab again right after a
 * completion cycles through the other matches.
 */
public class NickCompleter {

    /** New field text and caret position. */
    public static final class Result {
        public final String text;
        public final int caret;

        Result(String text, int caret) {
            this.text = text;
            this.caret = caret;
        }
    }

    private List<String> matches;
    private int index;
    private int wordStart;
    private String lastText;
    private int lastCaret;

    /** Returns null when there is nothing to complete. */
    public Result complete(String text, int caret, Collection<String> nicks) {
        if (text == null) {
            return null;
        }
        caret = Math.max(0, Math.min(caret, text.length()));
        boolean cycling = matches != null && text.equals(lastText) && caret == lastCaret;
        if (cycling) {
            index = (index + 1) % matches.size();
        } else {
            int start = caret;
            while (start > 0 && !Character.isWhitespace(text.charAt(start - 1))) {
                start--;
            }
            String prefix = text.substring(start, caret).toLowerCase(Locale.ROOT);
            if (prefix.isEmpty()) {
                reset();
                return null;
            }
            List<String> found = new ArrayList<>();
            for (String nick : nicks) {
                if (nick.toLowerCase(Locale.ROOT).startsWith(prefix)) {
                    found.add(nick);
                }
            }
            if (found.isEmpty()) {
                reset();
                return null;
            }
            found.sort(String.CASE_INSENSITIVE_ORDER);
            matches = found;
            index = 0;
            wordStart = start;
        }
        String suffix = wordStart == 0 ? ": " : " ";
        String completion = matches.get(index) + suffix;
        String after = text.substring(cycling ? lastCaret : caret);
        String result = text.substring(0, wordStart) + completion + after;
        lastText = result;
        lastCaret = wordStart + completion.length();
        return new Result(result, lastCaret);
    }

    public void reset() {
        matches = null;
        lastText = null;
    }
}
