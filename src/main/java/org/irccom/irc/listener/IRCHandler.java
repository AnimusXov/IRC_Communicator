package org.irccom.irc.listener;

import net.engio.mbassy.listener.Handler;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.irccom.controller.MainWindowController;
import org.irccom.controller.factory.MessageCompomentFactory;
import org.irccom.controller.model.PrefixUser;
import org.irccom.helper.Validator;
import org.irccom.irc.model.Message;
import org.kitteh.irc.client.library.element.Channel;
import org.kitteh.irc.client.library.element.User;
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
 * Kitteh event handlers (MBassador {@code @Handler}); they translate IRC events into
 * calls on {@link MainWindowController}, which updates the UI on the FX thread.
 */
public class IRCHandler {
    private static final Logger logger = LogManager.getLogger(IRCHandler.class);
    private static final Map<String, Integer> CTCP_QUERIES = Map.of("VERSION", 1, "TIME", 2, "FINGER", 3, "PING", 4, "PONG", 5);
    /** NAMES replies are reflected in the user list, no need to print them. */
    private static final Set<Integer> HIDDEN_NUMERICS = Set.of(353, 366);
    private static final int RPL_AWAY = 301;

    private final MainWindowController controller;

    public IRCHandler(MainWindowController controller) {
        this.controller = controller;
    }

    private String time() {
        return controller.time();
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
        controller.onConnected(event.getServerInfo().getAddress().orElse(""));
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
            controller.queryOrServer(nick, Message.of(Message.Kind.EVENT, null,
                    nick + " jest nieobecny: " + params.get(2), time()));
            return;
        }
        // the first parameter is our own nick
        List<String> shown = params.size() > 1 ? params.subList(1, params.size()) : params;
        controller.serverLine(String.join(" ", shown));
    }

    @Handler
    public void onServerNotice(ServerNoticeEvent event) {
        controller.serverMessage(Message.of(Message.Kind.NOTICE, event.getActor().getName(), event.getMessage(), time()));
    }

    // The nick switch itself is done by NickFallbackListener; this only reports it
    @Handler
    public void onNicknameRejected(NickRejectedEvent event) {
        controller.serverLine("Nick " + event.getAttemptedNick() + " jest niedostępny, używam " + event.getNewNick());
    }

    // ---------------------------------------------------------------- messages

    @Handler
    public void onPrivateMessage(PrivateMessageEvent event) {
        String nick = event.getActor().getNick();
        if (controller.isIgnored(nick)) {
            return;
        }
        controller.queryMessage(nick, Message.of(Message.Kind.MESSAGE, nick, event.getMessage(), time()));
    }

    @Handler
    public void onChannelMessage(ChannelMessageEvent event) {
        User actor = event.getActor();
        if (controller.isIgnored(actor.getNick())) {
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
        controller.channelMessage(event.getChannel().getName(), message);
    }

    // /me in a channel
    @Handler
    public void onChannelCtcp(ChannelCtcpEvent event) {
        if (isAction(event.getMessage()) && !controller.isIgnored(event.getActor().getNick())) {
            controller.channelMessage(event.getChannel().getName(),
                    Message.of(Message.Kind.ACTION, event.getActor().getNick(), actionText(event.getMessage()), time()));
        }
    }

    @Handler
    public void onChannelNotice(ChannelNoticeEvent event) {
        if (!controller.isIgnored(event.getActor().getNick())) {
            controller.channelMessage(event.getChannel().getName(),
                    Message.of(Message.Kind.NOTICE, event.getActor().getNick(), event.getMessage(), time()));
        }
    }

    // Notices from users (NickServ, ChanServ, ...): their conversation tab if open, else the server tab
    @Handler
    public void onPrivateNotice(PrivateNoticeEvent event) {
        String nick = event.getActor().getNick();
        if (!controller.isIgnored(nick)) {
            controller.queryOrServer(nick, Message.of(Message.Kind.NOTICE, nick, event.getMessage(), time()));
        }
    }

    // ---------------------------------------------------------------- channel membership

    @Handler
    public void onChannelJoin(RequestedChannelJoinCompleteEvent event) {
        controller.channelJoined(event.getChannel().getName());
    }

    @Handler
    public void onUserChannelJoin(ChannelJoinEvent event) {
        if (event instanceof RequestedChannelJoinCompleteEvent || isSelf(event.getUser())) {
            return;
        }
        User user = event.getUser();
        String channel = event.getChannel().getName();
        controller.channelEvent(channel, "→ " + user.getNick() + " (" + user.getUserString() + "@" + user.getHost()
                + ") dołączył do " + channel);
        controller.usersChanged(channel);
    }

    @Handler
    public void onUserDepartChannel(ChannelPartEvent event) {
        String channel = event.getChannel().getName();
        if (isSelf(event.getUser())) {
            controller.channelLeft(channel, "Opuściłeś kanał " + channel + reason(event.getMessage()));
            return;
        }
        controller.channelEvent(channel, "← " + event.getUser().getNick() + " opuścił " + channel + reason(event.getMessage()));
        controller.usersChanged(channel);
    }

    @Handler
    public void onUserQuitServer(UserQuitEvent event) {
        User user = event.getUser();
        String text = "← " + user.getNick() + " rozłączył się" + reason(event.getMessage());
        for (String channel : user.getChannels()) {
            controller.channelEvent(channel, text);
            controller.usersChanged(channel);
        }
        controller.queryEvent(user.getNick(), text);
    }

    @Handler
    public void onUserKick(ChannelKickEvent event) {
        String channel = event.getChannel().getName();
        User target = event.getTarget();
        String text = target.getNick() + " został wyrzucony z " + channel + " przez " + event.getActor().getName()
                + reason(event.getMessage());
        if (isSelf(target)) {
            controller.channelLeft(channel, text);
            return;
        }
        controller.channelEvent(channel, text);
        controller.usersChanged(channel);
    }

    @Handler
    public void onUserNicknameChanged(UserNickChangeEvent event) {
        String oldNick = event.getOldUser().getNick();
        String newNick = event.getNewUser().getNick();
        for (String channel : event.getNewUser().getChannels()) {
            controller.channelEvent(channel, oldNick + " jest teraz znany jako " + newNick);
        }
        if (isSelf(event.getNewUser())) {
            controller.serverLine("Twój nick to teraz " + newNick);
        }
        controller.nickChanged(oldNick, newNick);
    }

    @Handler
    public void onChannelMode(ChannelModeEvent event) {
        String channel = event.getChannel().getName();
        controller.channelEvent(channel, event.getActor().getName() + " ustawia tryb " + event.getStatusList().getAsString());
        controller.usersChanged(channel);
    }

    @Handler
    public void onChannelTopicUpdated(ChannelTopicEvent event) {
        Channel channel = event.getChannel();
        String topic = event.getNewTopic().getValue().orElse("");
        controller.topicChanged(channel.getName(), topic);
        if (event.isNew()) {
            String setter = event.getNewTopic().getSetter().map(actor -> actor.getName()).orElse("?");
            controller.channelEvent(channel.getName(), setter + " zmienił temat na: " + topic);
        }
    }

    @Handler
    public void onUserInviteToChannel(ChannelInviteEvent event) {
        if (event.getTarget().equalsIgnoreCase(event.getClient().getNick())) {
            String channel = event.getChannel().getName();
            controller.serverLine(event.getActor().getName() + " zaprasza cię na kanał " + channel
                    + ". Wpisz /join " + channel + ", aby dołączyć.");
        }
    }

    // Ban list replies requested from the "Kanał" menu
    @Handler
    public void onModeInfoList(ChannelModeInfoListEvent event) {
        if (event.getMode().getChar() == 'b') {
            controller.showBanList(event.getChannel(), event.getModeInfo());
        }
    }

    // ---------------------------------------------------------------- CTCP

    @Handler
    public void onCTCPQuery(PrivateCtcpQueryEvent event) {
        String nick = event.getActor().getNick();
        if (isAction(event.getMessage())) {
            if (!controller.isIgnored(nick)) {
                controller.queryMessage(nick, Message.of(Message.Kind.ACTION, nick, actionText(event.getMessage()), time()));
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
