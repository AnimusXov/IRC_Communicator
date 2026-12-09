package org.irccom.logs;

import org.irccom.chat.IrcFormatting;
import org.irccom.irc.model.Message;

/**
 * One log line per message, formatted like the chat window, without formatting codes.
 */
public final class LogLineFormat {

    private LogLineFormat() {
    }

    /** Returns the line, or null for scrollback that was read from a log. */
    public static String format(Message message) {
        if (message.isFromLog() || message.getMessage() == null) {
            return null;
        }
        String text = IrcFormatting.strip(message.getMessage()).replace('\r', ' ').replace('\n', ' ');
        String time = "[" + (message.getTime() == null ? "--:--:--" : message.getTime()) + "] ";
        String nick = message.getNickname();
        switch (message.getKind()) {
            case ACTION:
                return time + "* " + nick + " " + text;
            case NOTICE:
                return time + "-" + nick + "- " + text;
            case MESSAGE:
                return nick == null ? time + text : time + "<" + nick + "> " + text;
            default:
                return time + text;
        }
    }
}
