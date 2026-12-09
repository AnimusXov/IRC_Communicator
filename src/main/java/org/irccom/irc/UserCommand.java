package org.irccom.irc;

import org.irccom.logs.LogRedactor;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Slash commands typed into the message field. {@link #run} parses a line and executes
 * it against a {@link CommandContext}; invalid input is reported through
 * {@link CommandContext#echo} instead of throwing.
 */
public enum UserCommand {

    JOIN("/join #kanał [hasło]", "dołącz do kanału (hasło dla kanałów z +k)") {
        @Override
        void execute(Args args, CommandContext ctx) {
            String channel = args.requireWord(usage());
            String key = args.atEnd() ? null : args.word();
            args.requireEnd(usage());
            if (!channel.startsWith("#") && !channel.startsWith("&")) {
                channel = "#" + channel;
            }
            ctx.irc().join(channel, key);
        }
    },
    PART("/part [#kanał] [powód]", "opuść kanał (domyślnie bieżący)") {
        @Override
        void execute(Args args, CommandContext ctx) {
            String channel = args.peekIsChannel() ? args.word() : ctx.currentChannel()
                    .orElseThrow(() -> new IllegalArgumentException("Brak kanału. " + usage()));
            ctx.irc().part(channel, args.rest());
        }
    },
    MSG("/msg <nick|#kanał> <tekst>", "wyślij wiadomość") {
        @Override
        void execute(Args args, CommandContext ctx) {
            String target = args.requireWord(usage());
            String text = args.requireRest(usage());
            ctx.irc().sendMessage(target, text);
            ctx.echoMessage(target, text);
        }
    },
    QUERY("/query <nick> [tekst]", "otwórz prywatną rozmowę") {
        @Override
        void execute(Args args, CommandContext ctx) {
            String nick = args.requireWord(usage());
            ctx.openQuery(nick);
            String text = args.rest();
            if (!text.isEmpty()) {
                ctx.irc().sendMessage(nick, text);
                ctx.echoMessage(nick, text);
            }
        }
    },
    ME("/me <czynność>", "wyślij akcję (CTCP ACTION)") {
        @Override
        void execute(Args args, CommandContext ctx) {
            String text = args.requireRest(usage());
            String target = ctx.activeTarget()
                    .orElseThrow(() -> new IllegalArgumentException("/me działa tylko na kanale lub w prywatnej rozmowie"));
            ctx.irc().sendAction(target, text);
            ctx.echoAction(target, text);
        }
    },
    NOTICE("/notice <cel> <tekst>", "wyślij powiadomienie (NOTICE)") {
        @Override
        void execute(Args args, CommandContext ctx) {
            String target = args.requireWord(usage());
            String text = args.requireRest(usage());
            ctx.irc().sendNotice(target, text);
            ctx.echo("-> -" + target + "- " + LogRedactor.redactOutgoing(target, text));
        }
    },
    NICK("/nick <nowy_nick>", "zmień nick") {
        @Override
        void execute(Args args, CommandContext ctx) {
            String nick = args.requireWord(usage());
            args.requireEnd(usage());
            ctx.irc().setNick(nick);
        }
    },
    TOPIC("/topic [#kanał] [temat]", "pokaż lub ustaw temat kanału") {
        @Override
        void execute(Args args, CommandContext ctx) {
            String channel = args.peekIsChannel() ? args.word() : ctx.currentChannel()
                    .orElseThrow(() -> new IllegalArgumentException("Brak kanału. " + usage()));
            String topic = args.rest();
            if (!topic.isEmpty()) {
                ctx.irc().setTopic(channel, topic);
                return;
            }
            Optional<String> known = ctx.topic(channel);
            if (known.isPresent()) {
                ctx.echo("Temat " + channel + ": " + known.get());
            } else {
                ctx.irc().requestTopic(channel);
            }
        }
    },
    WHOIS("/whois <nick>", "informacje o użytkowniku") {
        @Override
        void execute(Args args, CommandContext ctx) {
            String nick = args.requireWord(usage());
            args.requireEnd(usage());
            ctx.irc().whois(nick);
        }
    },
    KICK("/kick <nick> [powód]", "wyrzuć użytkownika z bieżącego kanału") {
        @Override
        void execute(Args args, CommandContext ctx) {
            String nick = args.requireWord(usage());
            ctx.irc().kick(requireChannel(ctx), nick, args.rest());
        }
    },
    BAN("/ban <nick>", "zbanuj użytkownika na bieżącym kanale (nick!*@host)") {
        @Override
        void execute(Args args, CommandContext ctx) {
            String nick = args.requireWord(usage());
            args.requireEnd(usage());
            ctx.irc().ban(requireChannel(ctx), nick);
        }
    },
    MODE("/mode <cel> [tryby...]", "pokaż lub zmień tryby") {
        @Override
        void execute(Args args, CommandContext ctx) {
            String target = args.requireWord(usage());
            String modes = args.rest();
            ctx.irc().sendRaw(modes.isEmpty() ? "MODE " + target : "MODE " + target + " " + modes);
        }
    },
    INVITE("/invite <nick> [#kanał]", "zaproś użytkownika na kanał") {
        @Override
        void execute(Args args, CommandContext ctx) {
            String nick = args.requireWord(usage());
            String channel = args.peekIsChannel() ? args.word() : requireChannel(ctx);
            args.requireEnd(usage());
            ctx.irc().sendRaw("INVITE " + nick + " " + channel);
        }
    },
    AWAY("/away [wiadomość]", "ustaw status nieobecności (bez tekstu: powrót)") {
        @Override
        void execute(Args args, CommandContext ctx) {
            String message = args.rest();
            if (message.isEmpty()) {
                ctx.irc().back();
            } else {
                ctx.irc().setAway(message);
            }
        }
    },
    LIST("/list [parametry]", "lista kanałów (w zakładce Serwer)") {
        @Override
        void execute(Args args, CommandContext ctx) {
            String rest = args.rest();
            ctx.irc().sendRaw(rest.isEmpty() ? "LIST" : "LIST " + rest);
        }
    },
    IGNORE("/ignore [nick]", "ignoruj użytkownika (bez nicka: pokaż listę)") {
        @Override
        void execute(Args args, CommandContext ctx) {
            if (args.atEnd()) {
                List<String> ignored = ctx.ignoreList().list();
                ctx.echo(ignored.isEmpty() ? "Nikogo nie ignorujesz" : "Ignorowani: " + String.join(", ", ignored));
                return;
            }
            String nick = args.word();
            args.requireEnd(usage());
            ctx.echo(ctx.ignoreList().add(nick) ? "Ignorujesz " + nick : nick + " jest już ignorowany");
        }
    },
    UNIGNORE("/unignore <nick>", "przestań ignorować użytkownika") {
        @Override
        void execute(Args args, CommandContext ctx) {
            String nick = args.requireWord(usage());
            args.requireEnd(usage());
            ctx.echo(ctx.ignoreList().remove(nick) ? "Nie ignorujesz już " + nick : nick + " nie był ignorowany");
        }
    },
    QUOTE("/quote <linia>", "wyślij surową linię protokołu IRC", "raw") {
        @Override
        void execute(Args args, CommandContext ctx) {
            String line = args.requireRest(usage());
            ctx.irc().sendRaw(line);
            ctx.echo("-> " + LogRedactor.redactRaw(line)); // PASS/AUTHENTICATE/OPER/IDENTIFY are masked
        }
    },
    QUIT("/quit [powód]", "rozłącz się z serwerem (program zostaje otwarty)") {
        @Override
        void execute(Args args, CommandContext ctx) {
            String reason = args.rest();
            ctx.irc().quit(reason.isEmpty() ? "Do zobaczenia" : reason);
        }
    },
    RECONNECT("/reconnect", "połącz ponownie z serwerem") {
        @Override
        void execute(Args args, CommandContext ctx) {
            args.requireEnd(usage());
            ctx.irc().reconnect();
        }
    },
    HELP("/help", "lista komend") {
        @Override
        void execute(Args args, CommandContext ctx) {
            ctx.echo("Dostępne komendy:");
            for (UserCommand command : values()) {
                String aliases = command.aliases.isEmpty() ? "" : " (także /" + String.join(", /", command.aliases) + ")";
                ctx.echo("  " + command.usage + " - " + command.description + aliases);
            }
        }
    };

    private final String usage;
    private final String description;
    private final List<String> aliases;

    UserCommand(String usage, String description, String... aliases) {
        this.usage = usage;
        this.description = description;
        this.aliases = Arrays.asList(aliases);
    }

    abstract void execute(Args args, CommandContext ctx);

    public String usage() {
        return "Użycie: " + usage;
    }

    /**
     * Runs a line starting with "/". Unknown commands and invalid arguments are reported
     * with {@link CommandContext#echo}.
     */
    public static void run(String input, CommandContext ctx) {
        String line = input == null ? "" : input.trim();
        String name = line.split("\\s+", 2)[0];
        Optional<UserCommand> command = fromInput(line);
        if (!command.isPresent()) {
            ctx.echo("Nieznana komenda: " + name + " (wpisz /help)");
            return;
        }
        if (line.indexOf('\r') >= 0 || line.indexOf('\n') >= 0 || line.indexOf('\0') >= 0) {
            ctx.echo("Komenda nie może zawierać znaków nowej linii");
            return;
        }
        try {
            command.get().execute(new Args(argumentOf(line)), ctx);
        } catch (IllegalArgumentException e) {
            ctx.echo(e.getMessage());
        }
    }

    private static String requireChannel(CommandContext ctx) {
        return ctx.currentChannel()
                .orElseThrow(() -> new IllegalArgumentException("Ta komenda działa tylko na kanale"));
    }

    /**
     * Looks up the command for an input line such as "/join #java" (case-insensitive,
     * aliases included). Returns empty for unknown commands instead of throwing.
     */
    public static Optional<UserCommand> fromInput(String input) {
        if (input == null || !input.startsWith("/") || input.length() < 2) {
            return Optional.empty();
        }
        String name = input.substring(1).split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
        for (UserCommand command : values()) {
            if (command.name().toLowerCase(Locale.ROOT).equals(name) || command.aliases.contains(name)) {
                return Optional.of(command);
            }
        }
        return Optional.empty();
    }

    /** Returns the text after the command name, or an empty string. */
    public static String argumentOf(String input) {
        String[] parts = input.trim().split("\\s+", 2);
        return parts.length > 1 ? parts[1] : "";
    }

    /** Word-by-word reader for the argument text. */
    static final class Args {
        private String remaining;

        Args(String text) {
            this.remaining = text == null ? "" : text.trim();
        }

        boolean atEnd() {
            return remaining.isEmpty();
        }

        boolean peekIsChannel() {
            return remaining.startsWith("#") || remaining.startsWith("&");
        }

        String word() {
            String[] parts = remaining.split("\\s+", 2);
            remaining = parts.length > 1 ? parts[1].trim() : "";
            return parts[0];
        }

        String requireWord(String usage) {
            if (atEnd()) {
                throw new IllegalArgumentException(usage);
            }
            return word();
        }

        /** Everything that is left (may be empty). */
        String rest() {
            String rest = remaining;
            remaining = "";
            return rest;
        }

        String requireRest(String usage) {
            if (atEnd()) {
                throw new IllegalArgumentException(usage);
            }
            return rest();
        }

        void requireEnd(String usage) {
            if (!atEnd()) {
                throw new IllegalArgumentException(usage);
            }
        }
    }
}
