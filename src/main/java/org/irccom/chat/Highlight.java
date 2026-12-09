package org.irccom.chat;

/**
 * Detects messages that mention the user's nickname as a whole word
 * (case-insensitive; IRC nick characters such as _ [ ] count as part of the word).
 */
public final class Highlight {

    private Highlight() {
    }

    public static boolean mentions(String text, String nick) {
        if (text == null || nick == null || nick.isEmpty()) {
            return false;
        }
        String lowerText = IrcFormatting.strip(text).toLowerCase();
        String lowerNick = nick.toLowerCase();
        int from = 0;
        while (true) {
            int index = lowerText.indexOf(lowerNick, from);
            if (index < 0) {
                return false;
            }
            int end = index + lowerNick.length();
            boolean startOk = index == 0 || !isNickChar(lowerText.charAt(index - 1));
            boolean endOk = end == lowerText.length() || !isNickChar(lowerText.charAt(end));
            if (startOk && endOk) {
                return true;
            }
            from = index + 1;
        }
    }

    static boolean isNickChar(char c) {
        return Character.isLetterOrDigit(c) || "-_[]\\`^{}|".indexOf(c) >= 0;
    }
}
