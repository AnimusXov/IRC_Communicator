package org.irccom.irc.listener;

import net.engio.mbassy.listener.Handler;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.irccom.connection.ConversationKey;
import org.irccom.connection.ServerConnection;
import org.irccom.controller.factory.MessageCompomentFactory;
import org.irccom.controller.model.PrefixUser;
import org.irccom.helper.Validator;
import org.irccom.irc.model.Message;
import org.kitteh.irc.client.library.element.Channel;
import org.kitteh.irc.client.library.element.User;
import org.kitteh.irc.client.library.element.mode.ChannelMode;
import org.kitteh.irc.client.library.element.mode.ModeStatus;
import org.kitteh.irc.client.library.event.channel.ChannelCtcpEvent;
import org.kitteh.irc.client.library.event.channel.ChannelInviteEvent;
import org.kitteh.irc.client.library.event.channel.ChannelJoinEvent;
import org.kitteh.irc.client.library.event.channel.ChannelKickEvent;
import org.kitteh.irc.client.library.event.channel.ChannelMessageEvent;
import org.kitteh.irc.client.library.event.channel.ChannelModeEvent;
import org.kitteh.irc.client.library.event.channel.ChannelModeInfoListEvent;
import org.kitteh.irc.client.library.event.channel.ChannelNoticeEvent;
import org.kitteh.irc.client.library.event.channel.ChannelPartEvent;
import org.kitteh.irc.client.library.event.channel.ChannelTopicEvent;
import org.kitteh.irc.client.library.event.channel.RequestedChannelJoinCompleteEvent;
import org.kitteh.irc.client.library.event.client.ClientNegotiationCompleteEvent;
import org.kitteh.irc.client.library.event.client.ClientReceiveCommandEvent;
import org.kitteh.irc.client.library.event.client.ClientReceiveNumericEvent;
import org.kitteh.irc.client.library.event.client.NickRejectedEvent;
import org.kitteh.irc.client.library.event.user.PrivateCtcpQueryEvent;
import org.kitteh.irc.client.library.event.user.PrivateMessageEvent;
import org.kitteh.irc.client.library.event.user.PrivateNoticeEvent;
import org.kitteh.irc.client.library.event.user.ServerNoticeEvent;
import org.kitteh.irc.client.library.event.user.UserNickChangeEvent;
import org.kitteh.irc.client.library.event.user.UserQuitEvent;

import java.io.IOException;
import java.time.LocalTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Kitteh event handlers (MBassador {@code @Handler}) of one connection; they translate
 * IRC events into changes of that {@link ServerConnection}'s conversations.
 */
public class IRCHandler {
    private static final Logger logger = LogManager.getLogger(IRCHandler.class);
    private static final Map<String, Integer> CTCP_QUERIES = Map.of("VERSION", 1, "TIME", 2, "FINGER", 3, "PING", 4, "PONG", 5);
    /** NAMES replies are reflected in the user list, no need to print them. */
    private static final Set<Integer> HIDDEN_NUMERICS = Set.of(353, 366);
    private static final int RPL_AWAY = 301;

    private final ServerConnection connection;

    public IRCHandler(ServerConnection connection) {
        this.connection = connection;
    }

    private static String time() {
        return ServerConnection.now();
    }

    private static boolean isSelf(User user) {
        return user.getNick().equalsIgnoreCase(user.getClient().getNick());
    }

    private static String reason(String text) {
        return text == null || text.isEmpty() ? "" : " (" + text + ")";
    }

    private static boolean isAction(String ctcpMessage) {
        return ctcpMessage.toUpperCase(Locale.ROOT).startsWith("ACTION");
    }

    private static String actionText(String ctcpMessage) {
        return ctcpMessage.length() > 6 ? ctcpMessage.substring(6).trim() : "";
    }

    // ---------------------------------------------------------------- connection / server

    @Handler
    public void onServerJoin(ClientNegotiationCompleteEvent event) {
        connection.connected(event.getServerInfo().getAddress().orElse(""));
    }

    // Numeric replies (MOTD, WHOIS, LIST, errors, ...) go to the server tab
    @Handler
    public void onNumeric(ClientReceiveNumericEvent event) {
        List<String> params = event.getParameters();
        if (HIDDEN_NUMERICS.contains(event.getNumeric())) {
            return;
        }
        if (event.getNumeric() == RPL_AWAY && params.size() >= 3) {
            String nick = params.get(1);
            connection.postToQueryOrServer(nick, Message.of(Message.Kind.EVENT, null,
                    nick + " jest nieobecny: " + params.get(2), time()));
            return;
        }
        // the first parameter is our own nick
        List<String> shown = params.size() > 1 ? params.subList(1, params.size()) : params;
        connection.serverLine(String.join(" ", shown));
    }

    @Handler
    public void onServerNotice(ServerNoticeEvent event) {
        connection.post(ConversationKey.server(), Message.of(Message.Kind.NOTICE, event.getActor().getName(), event.getMessage(), time()));
    }

    // The nick switch itself is done by NickFallbackListener; this only reports it
    @Handler
    public void onNicknameRejected(NickRejectedEvent event) {
        connection.serverLine("Nick " + event.getAttemptedNick() + " jest niedostępny, używam " + event.getNewNick());
    }

    // ---------------------------------------------------------------- messages

    @Handler
    public void onPrivateMessage(PrivateMessageEvent event) {
        String nick = event.getActor().getNick();
        if (connection.isIgnored(nick)) {
            return;
        }
        connection.post(ConversationKey.query(nick), Message.of(Message.Kind.MESSAGE, nick, event.getMessage(), time()));
    }

    @Handler
    public void onChannelMessage(ChannelMessageEvent event) {
        User actor = event.getActor();
        if (connection.isIgnored(actor.getNick())) {
            return;
        }
        Message message = Message.of(Message.Kind.MESSAGE, actor.getNick(), event.getMessage(), time());
        char prefix = event.getChannel().getUserModes(actor)
                .filter(modes -> !modes.isEmpty())
                .map(modes -> modes.first().getNickPrefix())
                .orElse(' ');
        message.setPrefixUser(new PrefixUser(actor, prefix));
        if (Validator.isUrlValid(event.getMessage())) {
            try {
                message.setImage(new MessageCompomentFactory().getImageFromWeb(event.getMessage()));
                message.setHasImage(message.getImage() != null);
            } catch (IOException | RuntimeException e) {
                logger.warn("Could not load image preview for {}: {}", event.getMessage(), e.toString());
            }
        }
        connection.channelMessage(event.getChannel().getName(), message);
    }

    // /me in a channel
    @Handler
    public void onChannelCtcp(ChannelCtcpEvent event) {
        if (isAction(event.getMessage()) && !connection.isIgnored(event.getActor().getNick())) {
            connection.channelMessage(event.getChannel().getName(),
                    Message.of(Message.Kind.ACTION, event.getActor().getNick(), actionText(event.getMessage()), time()));
        }
    }

    @Handler
    public void onChannelNotice(ChannelNoticeEvent event) {
        if (!connection.isIgnored(event.getActor().getNick())) {
            connection.channelMessage(event.getChannel().getName(),
                    Message.of(Message.Kind.NOTICE, event.getActor().getNick(), event.getMessage(), time()));
        }
    }

    // Notices from users (NickServ, ChanServ, ...): their conversation tab if open, else the server tab
    @Handler
    public void onPrivateNotice(PrivateNoticeEvent event) {
        String nick = event.getActor().getNick();
        if (!connection.isIgnored(nick)) {
            connection.postToQueryOrServer(nick, Message.of(Message.Kind.NOTICE, nick, event.getMessage(), time()));
        }
    }

    // ---------------------------------------------------------------- channel membership

    @Handler
    public void onChannelJoin(RequestedChannelJoinCompleteEvent event) {
        connection.channelJoined(event.getChannel().getName());
    }

    @Handler
    public void onUserChannelJoin(ChannelJoinEvent event) {
        if (event instanceof RequestedChannelJoinCompleteEvent || isSelf(event.getUser())) {
            return;
        }
        User user = event.getUser();
        String channel = event.getChannel().getName();
        connection.channelEvent(channel, Message.Kind.JOIN, "→ " + user.getNick() + " (" + user.getUserString() + "@" + user.getHost()
                + ") dołączył do " + channel);
        connection.usersChanged(channel);
    }

    @Handler
    public void onUserDepartChannel(ChannelPartEvent event) {
        String channel = event.getChannel().getName();
        if (isSelf(event.getUser())) {
            connection.channelLeft(channel, "Opuściłeś kanał " + channel + reason(event.getMessage()));
            return;
        }
        connection.channelEvent(channel, Message.Kind.PART, "← " + event.getUser().getNick() + " opuścił " + channel + reason(event.getMessage()));
        connection.usersChanged(channel);
    }

    @Handler
    public void onUserQuitServer(UserQuitEvent event) {
        User user = event.getUser();
        String text = "← " + user.getNick() + " rozłączył się" + reason(event.getMessage());
        for (String channel : user.getChannels()) {
            connection.channelEvent(channel, Message.Kind.PART, text);
            connection.usersChanged(channel);
        }
        connection.postToOpenQuery(user.getNick(), ServerConnection.event(text));
    }

    @Handler
    public void onUserKick(ChannelKickEvent event) {
        String channel = event.getChannel().getName();
        User target = event.getTarget();
        String text = target.getNick() + " został wyrzucony z " + channel + " przez " + event.getActor().getName()
                + reason(event.getMessage());
        if (isSelf(target)) {
            connection.channelLeft(channel, text);
            return;
        }
        connection.channelEvent(channel, Message.Kind.PART, text);
        connection.usersChanged(channel);
    }

    @Handler
    public void onUserNicknameChanged(UserNickChangeEvent event) {
        String oldNick = event.getOldUser().getNick();
        String newNick = event.getNewUser().getNick();
        for (String channel : event.getNewUser().getChannels()) {
            connection.channelEvent(channel, oldNick + " jest teraz znany jako " + newNick);
            connection.usersChanged(channel);
        }
        if (isSelf(event.getNewUser())) {
            connection.serverLine("Twój nick to teraz " + newNick);
        }
        connection.nickChanged(oldNick, newNick);
    }

    @Handler
    public void onChannelMode(ChannelModeEvent event) {
        String channel = event.getChannel().getName();
        connection.channelEvent(channel, event.getActor().getName() + " ustawia tryb " + event.getStatusList().getAsString());
        // remember the channel key so the channel can be re-joined after a reconnect
        for (ModeStatus<ChannelMode> status : event.getStatusList().getAll()) {
            if (status.getMode().getChar() == 'k') {
                if (status.getAction() == ModeStatus.Action.ADD) {
                    status.getParameter().ifPresent(key -> connection.channelKeys().remember(channel, key));
                } else {
                    connection.channelKeys().forget(channel);
                }
            }
        }
        connection.usersChanged(channel);
    }

    @Handler
    public void onChannelTopicUpdated(ChannelTopicEvent event) {
        Channel channel = event.getChannel();
        String topic = event.getNewTopic().getValue().orElse("");
        connection.topicChanged(channel.getName(), topic);
        if (event.isNew()) {
            String setter = event.getNewTopic().getSetter().map(actor -> actor.getName()).orElse("?");
            connection.channelEvent(channel.getName(), setter + " zmienił temat na: " + topic);
        }
    }

    @Handler
    public void onUserInviteToChannel(ChannelInviteEvent event) {
        if (event.getTarget().equalsIgnoreCase(event.getClient().getNick())) {
            String channel = event.getChannel().getName();
            connection.serverLine(event.getActor().getName() + " zaprasza cię na kanał " + channel
                    + ". Wpisz /join " + channel + ", aby dołączyć.");
        }
    }

    // Answers to the lag PING (see LagMeter); other PONGs are ignored
    @Handler
    public void onCommand(ClientReceiveCommandEvent event) {
        if ("PONG".equalsIgnoreCase(event.getCommand()) && !event.getParameters().isEmpty()) {
            List<String> params = event.getParameters();
            connection.pongReceived(params.get(params.size() - 1));
        }
    }

    // Ban list replies requested with the B button or the channel's context menu
    @Handler
    public void onModeInfoList(ChannelModeInfoListEvent event) {
        if (event.getMode().getChar() == 'b') {
            connection.banListReceived(event.getChannel().getName(), event.getModeInfo());
        }
    }

    // ---------------------------------------------------------------- CTCP

    @Handler
    public void onCTCPQuery(PrivateCtcpQueryEvent event) {
        String nick = event.getActor().getNick();
        if (isAction(event.getMessage())) {
            if (!connection.isIgnored(nick)) {
                connection.post(ConversationKey.query(nick), Message.of(Message.Kind.ACTION, nick, actionText(event.getMessage()), time()));
            }
            return;
        }
        Integer query = CTCP_QUERIES.get(event.getCommand().trim().toUpperCase(Locale.ROOT));
        if (event.getReply().isPresent() && query != null) {
            switch (query) {
                case 1:
                    event.setReply("KhIRC");
                    break;
                case 2:
                    event.setReply(LocalTime.now().toString());
                    break;
                case 3:
                    event.setReply("");
                    break;
                case 4:
                    event.setReply("PONG :ping");
                    break;
                case 5:
                    event.setReply("PING :pong");
                    break;
                default:
                    break;
            }
        }
    }
}
