package org.irccom.irc;

import org.irccom.chat.IgnoreList;

import java.util.Optional;

/**
 * What a slash command can see and do besides talking to the server: the conversation
 * it was typed in and the local output. Implemented by the main window.
 */
public interface CommandContext {

    IrcActions irc();

    /** Channel shown in the active tab, if the active tab is the channel tab. */
    Optional<String> currentChannel();

    /** Nick of the active private conversation tab, if any. */
    Optional<String> currentQuery();

    default Optional<String> activeTarget() {
        Optional<String> channel = currentChannel();
        return channel.isPresent() ? channel : currentQuery();
    }

    String ownNick();

    /** Known topic of a joined channel. */
    Optional<String> topic(String channel);

    /** Shows an informational line in the active tab (server tab if none). */
    void echo(String text);

    /** Shows a message the user sent to {@code target}. */
    void echoMessage(String target, String text);

    /** Shows an action ("* nick text") the user sent to {@code target}. */
    void echoAction(String target, String text);

    /** Opens (or focuses) the private conversation tab for a nick. */
    void openQuery(String nick);

    IgnoreList ignoreList();
}
