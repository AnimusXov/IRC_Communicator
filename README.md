# IRC Communicator

A desktop IRC client written in Java with JavaFX. The user interface is in Polish.

> **Status: unfinished / work in progress.** You can connect to a network, join
> channels, chat and use the basic channel operator tools, but the app has had
> little testing against real networks. Don't rely on it as your everyday IRC
> client.

## Features that work

- **Server list** (start screen "Sieci"): add, edit, delete and sort saved networks
  (name, host, port). A server can't be saved if another saved server already has
  the same name (case-insensitive) or the same host and port. Name and host are
  required.
- **Per-server settings**: TLS on/off ("Szyfrowanie (TLS)" checkbox on the server
  tab) and, under "Dane Użytkownika", nickname, alternative nickname, real name,
  username, password, login method and a list of channels to join automatically
  on connect. Save the server first; the user settings are stored per server.
- **Login methods** (per server): none, server password (`PASS`), SASL PLAIN
  (account = saved nickname; only over TLS) or NickServ (`IDENTIFY <password>` is
  sent to NickServ after registering, and again after every reconnect). See
  [Connection security](#connection-security).
- **Quick connect**: if a server has no saved user settings, the nickname,
  alternative nickname and username typed on the start screen are used. When the
  nickname or username is empty, a random `GuestNNNN` name is used.
- **"Użyj globalnych ustawień"** (start screen checkbox): when ticked, the names
  typed on the start screen override the ones saved for the server. The saved real
  name, password and auto-join channels are still used.
- **Alternative nickname**: if the server rejects the nickname (for example because
  it's in use), the client switches to the alternative nickname. If that is
  rejected too, the IRC library appends a character to the nick.
- **Several servers at once**: "Serwer → Połącz z…" (also under "IRC Communicator")
  opens the start screen to connect to another saved server; picking a server that
  is already connected just shows it. "Serwer → Rozłącz", "Rozłącz z serwerem" in a
  server's right-click menu, or Ctrl+W on its server entry disconnects only that
  server (after a confirmation) and removes its channels and conversations. Closing
  the window disconnects everything.
- **Main window** (HexChat-style layout):
  - **Channel switcher**, two modes under "Widok": "Drzewko kanałów" (default, a
    tree on the left: each server in bold with a status dot — green connected,
    orange (re)connecting, red disconnected — and its channels and private
    conversations below) or "Karty na dole" (one row of tabs under the messages:
    a server, its channels and conversations, then the next server). Unread counts
    are shown next to each entry: blue for normal messages, red for mentions and
    private messages. Right-click an entry to leave a channel, show its ban list,
    close a conversation, join a channel or disconnect. "Okno" has Następny/Poprzedni
    kanał (Ctrl+PgDn / Ctrl+PgUp) and Zamknij kartę (Ctrl+W). The first channel
    joined is shown automatically.
  - **Topic bar** above the messages (can be hidden in "Widok"): the channel topic
    (edit it and press Enter to set it) and mode buttons T N S I P M B L K. Filled
    blue means the mode is set; clicking T/N/S/I/P/M toggles `+t +n +s +i +p +m`,
    B opens the ban list (with an option to remove a ban), L asks for a user limit
    (empty removes it) and K sets or removes the channel key. Tooltips explain each
    button.
  - **Messages** in a fixed-width font and three columns: time, nick (right-aligned,
    long nicks cut with "…") and the text, which wraps under the text column.
    Joins show `-->` in green, parts, quits and kicks `<--` in red, actions `*` in
    purple; your own nick is blue, other nicks use the colours from Preferences.
    Messages that mention your nickname (as a whole word) get a yellow background.
    mIRC formatting is rendered (bold, italic, underline, the 16 foreground
    colours; background colours and reverse are not drawn, the codes themselves
    are never shown). Inline previews for PNG/JPEG links.
  - The server entry shows numeric replies (MOTD, WHOIS, `/list`, errors, ...),
    server notices, invites and notices from services such as NickServ.
  - **User list** on the right (can be hidden in "Widok") with a header such as
    "5 osób, 1 op", coloured mode prefixes (`@` green, `%` orange, `+` blue, `~`/`&`
    purple), away users in grey italics and your own nick in blue. The buttons
    below act on the selected user: Op, DeOp, Ban (`+b nick!*@host`, or `nick!*@*`
    when the host isn't known, then kick), Kick, Głos (`+v`), Whois, Prywatna
    (private conversation) and Ignoruj. The same actions are in the right-click
    menu.
  - **Input row**: a button with your current nick (click to change it), the input
    field and a lag meter ("48 ms", or "—" when not connected; the bar is blue below
    300 ms, orange below 1 s, red above). The lag is measured every 30 s with a
    `PING`. **Tab** completes nicknames from the current channel (press again to
    cycle), **Up/Down** browse what you typed in this session. A line starting with
    `//` sends the text with one leading `/`.
  - Private conversations open automatically for incoming messages, or with
    `/query`. Away replies are shown in the conversation with that user.
  - "Serwer" menu: Zarejestruj registers the current nickname with NickServ
    (`REGISTER <password> <email>`, then `CONFIRM <code>`), Lista kanałów requests
    the channel list (printed in the server buffer), Dołącz do kanału… joins one.
  - Nickname colour preferences ("Ustawienia → Preferencje"), saved in the local
    database. The "Widok" choices are saved too.
- Every window uses the JMetro light theme, with the app's own colours on top.
- Closing the app ("Wyjście" on the start screen, "IRC Communicator → Wyjdź", or closing the
  window) disconnects from the server first.
- **Reconnect**: when the connection drops, a message appears in the server tab
  and every channel, and the client reconnects automatically after 5 s, 10 s,
  20 s, ... up to 5 minutes between attempts. Channels that were open are joined
  again, with the channel key if you joined with one or set/saw `+k`. `/quit` disconnects without reconnecting; `/reconnect` connects again.
- Replies to CTCP `VERSION`, `TIME`, `FINGER` and `PING` queries.

### Commands

Type commands into the message field. They act on the selected server; "current
channel" means the channel on screen.

| Command | Effect |
|---------|--------|
| `/join #channel [key]` | Join a channel (`#` is added if it's missing); the key is remembered for re-joining. |
| `/part [#channel] [reason]` | Leave a channel (default: current channel). |
| `/msg <nick\|#channel> <text>` | Send a message. |
| `/query <nick> [text]` | Open a private conversation, optionally sending a message. |
| `/me <action>` | Send an action (CTCP ACTION) to the current channel or conversation. |
| `/notice <target> <text>` | Send a notice. |
| `/nick <newnick>` | Change your nickname. |
| `/topic [#channel] [text]` | Show the topic, or set it when text is given. |
| `/whois <nick>` | Request WHOIS (the reply appears in the server tab). |
| `/kick <nick> [reason]` | Kick from the current channel. |
| `/ban <nick>` | Ban `nick!*@host` (`nick!*@*` if the host is unknown) in the current channel. |
| `/mode <target> [modes...]` | Show or change modes (sent as `MODE`). |
| `/invite <nick> [#channel]` | Invite to a channel (default: current channel). |
| `/away [message]` | Set away; without a message, mark yourself back. |
| `/list [params]` | Request the channel list (printed in the server tab). |
| `/ignore [nick]` | Ignore a nick on this server (saved; without a nick: show the list). |
| `/unignore <nick>` | Stop ignoring a nick. |
| `/quote <line>`, `/raw <line>` | Send a raw IRC line (echoed with passwords masked). |
| `/quit [reason]` | Disconnect the selected server; its entries and the application stay open. |
| `/reconnect` | Connect again after `/quit` or a failed reconnect. |
| `/help` | List the commands. |

Commands are case-insensitive. Lines containing CR/LF are rejected. Unknown
commands show "Nieznana komenda" in the current conversation and are not sent.

## Tech stack

- Java 17, JavaFX 17 (FXML)
- [Kitteh IRC Client Library](https://github.com/KittehOrg/KittehIRCClientLib) 7.4.0
- JFoenix 9.0.10 and JMetro 11 (UI controls and styling)
- SQLite through `sqlite-jdbc`
- java-keyring (OS password store, uses JNA)
- Lombok, Log4j 2, Apache Commons Validator
- Maven

## Requirements

- JDK 17 or newer
- Maven 3.6+

Maven downloads JavaFX for your platform. You don't need to install it separately.

## Build and run

Run from the source tree:

```sh
mvn javafx:run
```

Build a runnable jar and start it:

```sh
mvn package
java -jar target/IRC_Communicator-1.0-SNAPSHOT.jar
```

The jar bundles JavaFX and its native libraries **for the platform it was built
on**, so build it on the operating system you want to run it on.

On Windows you can also build an `.exe` wrapper around the jar with
[launch4j](https://launch4j.sourceforge.net/). It still needs Java 17 installed:

```sh
mvn -Pexe package    # creates target/IRC_Communicator.exe
```

### Notes on the JavaFX/JFoenix setup

JFoenix 9.0.10 is no longer maintained. It uses reflection on JavaFX internals,
which needs some JVM flags:

- `javafx:run` passes the needed `--add-opens`/`--add-exports` options (see `pom.xml`).
- The jar's manifest contains `Add-Opens: java.base/java.lang.reflect`. JavaFX is on
  the classpath there, so no other flags are needed. On startup JavaFX logs
  `Unsupported JavaFX configuration: classes were loaded from 'unnamed module'`.
  This warning is expected and harmless.
- The jar's main class is `org.irccom.Launcher`, a plain class that calls
  `App.main`. This is needed because the Java launcher refuses to start an
  `Application` subclass directly when JavaFX is on the classpath.

## Local data: `config.db`

On first start the app creates a SQLite database called `config.db` in a per-user
folder and sets up its tables:

| OS            | Location                                                                 |
|---------------|--------------------------------------------------------------------------|
| Windows       | `%APPDATA%\IRC_Communicator\config.db`                                   |
| Linux, macOS  | `$XDG_CONFIG_HOME/irc-communicator/config.db`, or `~/.config/irc-communicator/config.db` when `XDG_CONFIG_HOME` isn't set |

The folder is created when it's missing. On Linux and macOS it gets `0700`
permissions. The log shows the database path on startup (`Using database ...`).

Older versions created `config.db` in the working directory. If such a file
exists and there's no database in the new folder yet, it's copied over once.
The old file is left in place, so delete it yourself once you've checked the
copy, because it may contain plain-text passwords.

The database stores:

| Table        | Contents                                                                        |
|--------------|---------------------------------------------------------------------------------|
| `server`     | id, display name, host, port, TLS flag                                          |
| `user`       | settings per server id: nickname, alternative nickname, real name, username, auto-join channels, login method (the `password` column is only kept for migrating old databases, see below) |
| `preference` | nickname colour settings                                                        |
| `ignore_list`| ignored nicks per server                                                        |
| `setting`    | application settings (chat log options)                                         |

When you delete a server, its user settings, ignore list and saved password are
deleted too.
On startup the app also removes user settings that no longer belong to any server
(older versions could leave these behind). `*.db` is in `.gitignore`. Never commit
or share this file.

## Saved passwords

Passwords are **not** stored in `config.db`. They go into the operating system's
password store, through the [java-keyring](https://github.com/javakeyring/java-keyring)
library:

| OS | Where |
|----|-------|
| Windows | Windows Credential Manager (Control Panel → Credential Manager → Windows Credentials) |
| macOS | Keychain |
| Linux | Secret Service API over D-Bus: GNOME Keyring, KWallet or another compatible service |

There's one entry per server, under the service name `IRC_Communicator` and the
account `server:<id>`. It's deleted together with the server.

In the server editor the password field stays empty when a password is saved and
shows "(zapisane w systemowym magazynie haseł)". Typing a new password replaces the
saved one; leaving the field empty keeps it; "Usuń zapisane hasło" removes it.

**No keyring available** (for example Linux without a running Secret Service): the
app never falls back to storing passwords on disk. It tells you once why, keeps a
password you type only until the app closes, and asks for it in a dialog when you
connect to a server that uses a login method.

**Migration from older versions**: older versions kept passwords in plain text in
the `user.password` column. On startup each such password is copied into the
keyring, read back to check it, and then removed from the database (set to NULL).
If there's no keyring, the old passwords stay in the database (and are still used
for logging in) and the start screen asks once whether to delete them. Passwords
are never written to the log.

## Connection security

TLS is a per-server checkbox ("Szyfrowanie (TLS)"). Servers saved by older
versions are migrated with TLS on for port 6697 and off for every other port,
which is how the port used to be interpreted. An empty or invalid port means 6697
with TLS and 6667 without.

| Login method | What is sent | Without TLS |
|--------------|--------------|-------------|
| Brak (none) | nothing | - |
| Hasło serwera (PASS) | the password as the server password; many networks treat it as a NickServ login | asks for confirmation first |
| SASL PLAIN | SASL login with the saved nickname as account | not used: you're asked whether to connect without logging in |
| NickServ IDENTIFY | `IDENTIFY <password>` to NickServ after connecting | asks for confirmation first |

On a plaintext connection everything is sent unencrypted, including passwords and
NickServ commands. Use TLS whenever the network supports it.

Link previews are fetched automatically. When someone posts an http(s) link in a
channel you've joined, your machine sends a request to that host. Downloads have
a 5 second timeout and a 10 MB limit, but only when the server reports the size.

## Chat logs

Conversations are written to plain-text UTF-8 files next to `config.db`:

```
<config folder>/logs/<server name>/<#channel or nick>/YYYY-MM-DD.log
```

The server tab is logged to `<server name>/(server)/` if enabled. Names are
lower-cased; characters Windows doesn't allow in file names (and `%`) are written as
`%XX`, so `#c++` and `#c__` get separate folders. One line per message:

```
[14:03:12] <bob> hello
[14:03:20] * bob waves
[14:03:31] -ChanServ- notice text
[14:04:02] → alice (a@host) dołączył do #java
```

Formatting codes are removed. Files are written by a background thread, flushed
every 2 seconds and on disconnect/exit.

When a channel or conversation opens, the last 200 lines of yesterday's and today's
log are shown dimmed above a "— wcześniejsza historia —" line.

Settings ("Ustawienia → Preferencje"): "Zapisuj historię rozmów na dysku" (default
on) and "Zapisuj także zakładkę Serwer" (default off). "IRC Communicator → Otwórz folder
logów" opens the folder.

**Privacy**: logs contain everything said in your channels and private
conversations, unencrypted. Lines you send that carry secrets are masked before
they are shown or logged: commands to services such as `NickServ IDENTIFY`,
`REGISTER`, `GHOST`, `SET PASSWORD` become e.g. `IDENTIFY ****`, and raw `PASS`,
`AUTHENTICATE` and `OPER` lines sent with `/quote` are masked too. SASL and the
automatic NickServ login are never shown or logged.

## Application log

Logs go to the console through Log4j 2 (`src/main/resources/log4j2.xml`). To see
the raw IRC traffic, set the `org.irccom.irc.Connect` logger to `debug`. Outgoing
`PASS`, `AUTHENTICATE`, `OPER` and service password commands are masked there, but
the traffic still contains your conversations, so don't share that log.

## Known limitations / TODO

- Most IRC behaviour (operator actions, SASL/NickServ login, reconnect, event
  display, several servers at once) is unit-tested against fakes but hasn't been
  tested against a live IRC server.
- No channel list browser window (`/list` prints to the server tab), no DCC.
- Logs are never deleted or rotated by the app.
- The keyring integration was tested on Windows (Credential Manager). macOS
  Keychain and Linux Secret Service are supported by the library but haven't been
  tried with this app.
- The +t/+n menu items toggle based on the modes the client knows about. They
  don't show the current state.
- Text typed in a server buffer is not sent (use `/msg` or `/quote`).
- The topic field and mode buttons don't check your channel rights; the server
  rejects changes you're not allowed to make.
- Image previews are downloaded on the IRC event thread or the UI thread. A slow
  host can delay the UI for up to the timeout.
- Message buffers keep the last 2000 lines per conversation in memory; older
  history is only in the log files.

## Project structure

```
src/main/java/org/irccom/
├── App.java, Launcher.java     JavaFX application and plain main class for the jar
├── chat/                       formatting codes, highlights, nick completion, input history, unread counts, ignore list
├── connection/                 ServerConnection (one per server), ConnectionManager, conversation keys, channel keys
├── controller/                 FXML controllers (start screen, main window, server editor, settings)
│   ├── custom/                 list cells (incl. MessageCell) / comparators
│   ├── factory/                dialogs, windows, image previews
│   ├── model/                  UI model (user + mode prefix)
│   └── preset/                 colour configuration
├── helper/                     small utilities (theme, colour conversion, URL validation, shared state)
├── irc/                        connection setup (Connect), login policy, slash commands (UserCommand, CommandContext, IrcActions), reconnect policy
│   ├── listener/               Kitteh event handlers (IRCHandler, ConnectionListener, NickFallbackListener, NickServIdentifyListener)
│   └── model/                  chat message / channel models
├── logs/                       chat log files: paths, line format, redaction, background writer, scrollback
├── passwords/                  PasswordStore, OS keyring backend, session-only fallback, migration of old passwords
└── sqlite/                     config.db location, schema migration, DAOs
src/main/resources/
├── fxml/                       window layouts
├── stylesheet/                 CSS
└── log4j2.xml                  logging configuration
```

See [docs/architecture.md](docs/architecture.md) for more detail.

## License

MIT, see [LICENSE](LICENSE).
