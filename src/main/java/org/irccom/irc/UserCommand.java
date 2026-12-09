package org.irccom.irc;

import org.kitteh.irc.client.library.Client;

import java.util.Locale;
import java.util.Optional;

/**
 * Slash commands typed into the message field. Only /join is implemented so far.
 */
public enum UserCommand {
    //LEAVE, WHO, WHOIS, MSG, QUERY, QUIT, NICK, ME, TOPIC, KICK, INVITE, PING, IGNORE, NOTICE,
    JOIN {
        @Override
        public void execute(String argument, Client client) {
            String channel = argument.trim();
            if (channel.isEmpty() || channel.chars().anyMatch(Character::isWhitespace)) {
                throw new IllegalArgumentException("Usage: /join #channel");
            }
            if (!channel.startsWith("#") && !channel.startsWith("&")) {
                channel = "#" + channel;
            }
            client.addChannel(channel);
        }
    },

    ;

    /**
     * Runs the command with the text following the command name.
     *
     * @throws IllegalArgumentException when the argument is not valid for this command
     */
    public abstract void execute(String argument, Client client);

    /**
     * Looks up the command for an input line such as "/join #java".
     * Returns empty for unknown commands instead of throwing.
     */
    public static Optional<UserCommand> fromInput(String input) {
        if (input == null || !input.startsWith("/") || input.length() < 2) {
            return Optional.empty();
        }
        String name = input.substring(1).split("\s+", 2)[0].toUpperCase(Locale.ROOT);
        for (UserCommand command : values()) {
            if (command.name().equals(name)) {
                return Optional.of(command);
            }
        }
        return Optional.empty();
    }

    /** Returns the text after the command name, or an empty string. */
    public static String argumentOf(String input) {
        String[] parts = input.trim().split("\s+", 2);
        return parts.length > 1 ? parts[1] : "";
    }
}
