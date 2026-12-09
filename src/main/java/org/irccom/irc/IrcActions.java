package org.irccom.irc;

/**
 * IRC operations used by slash commands. {@link KittehIrcActions} implements them on top
 * of the Kitteh client; tests use a recording fake.
 */
public interface IrcActions {

    /** Joins a channel; a non-empty key is remembered for re-joining after a reconnect. */
    void join(String channel, String key);

    void part(String channel, String reason);

    void sendMessage(String target, String text);

    void sendNotice(String target, String text);

    /** CTCP ACTION (/me). */
    void sendAction(String target, String text);

    void setNick(String nick);

    /** Disconnects without reconnecting; the application stays open. */
    void quit(String reason);

    void reconnect();

    void setTopic(String channel, String topic);

    void requestTopic(String channel);

    void whois(String nick);

    void kick(String channel, String nick, String reason);

    /** Bans nick!*@host (nick!*@* when the host is unknown), see {@link ChannelModes#banMask}. */
    void ban(String channel, String nick);

    void setAway(String message);

    void back();

    /** Sends a raw protocol line; callers make sure it has no CR/LF. */
    void sendRaw(String line);
}
