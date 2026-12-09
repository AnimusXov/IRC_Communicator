package org.irccom.irc;

import org.irccom.connection.ChannelKeys;
import org.kitteh.irc.client.library.Client;
import org.kitteh.irc.client.library.element.Channel;
import org.kitteh.irc.client.library.element.mode.ModeStatus;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * {@link IrcActions} on top of the current Kitteh client.
 */
public class KittehIrcActions implements IrcActions {

    private final Supplier<Client> client;
    private final ReconnectPolicy reconnectPolicy;
    private final ChannelKeys channelKeys;

    public KittehIrcActions(Supplier<Client> client, ReconnectPolicy reconnectPolicy, ChannelKeys channelKeys) {
        this.client = client;
        this.reconnectPolicy = reconnectPolicy;
        this.channelKeys = channelKeys;
    }

    private Client client() {
        Client current = client.get();
        if (current == null) {
            throw new IllegalArgumentException("Brak połączenia z serwerem");
        }
        return current;
    }

    private Channel channel(String name) {
        return client().getChannel(name)
                .orElseThrow(() -> new IllegalArgumentException("Nie jesteś na kanale " + name));
    }

    @Override
    public void join(String channel, String key) {
        if (key == null || key.isEmpty()) {
            client().addChannel(channel);
        } else {
            channelKeys.remember(channel, key);
            client().addKeyProtectedChannel(channel, key);
        }
    }

    @Override
    public void part(String channel, String reason) {
        if (reason == null || reason.isEmpty()) {
            client().removeChannel(channel);
        } else {
            client().removeChannel(channel, reason);
        }
        channelKeys.forget(channel);
    }

    @Override
    public void sendMessage(String target, String text) {
        client().sendMultiLineMessage(target, text);
    }

    @Override
    public void sendNotice(String target, String text) {
        client().sendMultiLineNotice(target, text);
    }

    @Override
    public void sendAction(String target, String text) {
        client().sendCtcpMessage(target, "ACTION " + text);
    }

    @Override
    public void setNick(String nick) {
        client().setNick(nick);
    }

    @Override
    public void quit(String reason) {
        reconnectPolicy.setEnabled(false);
        client().sendRawLineImmediately("QUIT :" + reason);
    }

    @Override
    public void reconnect() {
        reconnectPolicy.setEnabled(true);
        client().reconnect();
    }

    @Override
    public void setTopic(String channel, String topic) {
        channel(channel).setTopic(topic);
    }

    @Override
    public void requestTopic(String channel) {
        client().sendRawLine("TOPIC " + channel);
    }

    @Override
    public void whois(String nick) {
        client().commands().whois().target(nick).execute();
    }

    @Override
    public void kick(String channel, String nick, String reason) {
        org.kitteh.irc.client.library.command.KickCommand kick = client().commands().kick(channel(channel)).target(nick);
        if (reason != null && !reason.isEmpty()) {
            kick.reason(reason);
        }
        kick.execute();
    }

    @Override
    public void ban(String channel, String nick) {
        Channel target = channel(channel);
        Optional<String> host = target.getUser(nick).map(org.kitteh.irc.client.library.element.User::getHost);
        String mask = ChannelModes.banMask(nick, host.orElse(null));
        client().getServerInfo().getChannelMode('b').ifPresent(banMode ->
                target.commands().mode().add(ModeStatus.Action.ADD, banMode, mask).execute());
    }

    @Override
    public void setAway(String message) {
        client().commands().away().away(message).execute();
    }

    @Override
    public void back() {
        client().commands().away().notAway().execute();
    }

    @Override
    public void sendRaw(String line) {
        client().sendRawLine(line);
    }
}
