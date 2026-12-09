# IRC Communicator

A desktop IRC client written in Java with JavaFX. The user interface is in Polish.

> **Status: unfinished / work in progress.** You can connect to a network, join
> channels and chat. Many menu entries are still placeholders, and the
> app has had little testing. Don't rely on it as your everyday IRC client.

## Features that work

- **Server list** (start screen "Sieci"): add, edit, delete and sort saved networks
  (name, host, port).
- **Per-server user settings** ("Dane Użytkownika"): nickname, real name, username,
  password and a list of channels to join automatically on connect.
- **Quick connect**: if a server has no saved user settings, the nickname and
  username typed on the start screen are used. When they are empty, a random
  `GuestNNNN` name is used.
- **Main window**
  - "Serwer" tab with server messages (MOTD, notices, WHOIS replies, ...).
  - "Kanał" tab: double-click a channel in the left list to show it. Right-click a
    channel to leave it ("Odłącz"). The "Dodaj" button joins a new channel.
  - User list with mode prefixes (`~ & @ % +`) and configurable colours. Right-click
    a user to open a private conversation, request WHOIS, kick, or give operator
    status (+o). "Zbanuj" (ban) does nothing yet.
  - Private conversations open in their own tabs, both incoming and outgoing.
  - Change the channel topic (menu "Kanał" → "Zmień Temat").
  - Register the current nickname with NickServ (menu "Serwer" → "Zarejestruj").
    This sends `REGISTER <password> <email>` and then `CONFIRM <code>`.
  - Inline previews for PNG/JPEG links posted in a channel.
  - Nickname colour preferences (menu "Ustawienia" → "Preferencje"), saved in the
    local database.
- Replies to CTCP `VERSION`, `TIME`, `FINGER` and `PING` queries.

### Commands

Type commands into the message field:

| Command          | Effect                                          |
|------------------|-------------------------------------------------|
| `/join #channel` | Join a channel (`#` is added if it's missing).  |

Only `/join` is implemented. Other commands show "Nieznana komenda" (unknown
command) in the server tab. They aren't sent to the server.

## Tech stack

- Java 17, JavaFX 17 (FXML)
- [Kitteh IRC Client Library](https://github.com/KittehOrg/KittehIRCClientLib) 7.4.0
- JFoenix 9.0.10 and JMetro 11 (UI controls and styling)
- SQLite through `sqlite-jdbc`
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

On first start the app creates a SQLite database called `config.db` in the
**current working directory** and sets up its tables. It stores:

| Table        | Contents                                                                        |
|--------------|---------------------------------------------------------------------------------|
| `server`     | id, display name, host, port                                                    |
| `user`       | settings per server id: nickname, alternative nickname, real name, username, **password**, auto-join channels |
| `preference` | nickname colour settings                                                        |

> **Warning: passwords are stored in plain text.** The password from the user
> settings is saved in `config.db` without encryption. Anyone who can read the
> file can read the password. To avoid storing a password, leave the field empty.
> When you delete a server, its user settings, including the password, are
> deleted too. `*.db` is in `.gitignore`. Never commit or share this file.

The saved password is sent as the IRC **server password** (`PASS`) when you
connect. Many networks accept this as a NickServ login.

## Connection security

The `server` table doesn't have a TLS setting, so the port decides:

- port **6697** (the standard IRC-over-TLS port): TLS
- any other port (for example 6667): **plaintext**

An empty or invalid port means 6697 with TLS. Use 6697 when the network supports
it. On a plaintext connection, everything is sent unencrypted, including the
server password and NickServ commands. The app logs a warning when it sends a
password over plaintext.

Link previews are fetched automatically. When someone posts an http(s) link in a
channel you've joined, your machine sends a request to that host. Downloads have
a 5 second timeout and a 10 MB limit, but only when the server reports the size.

## Logging

Logs go to the console through Log4j 2 (`src/main/resources/log4j2.xml`). To see
the raw IRC traffic, set the `org.irccom.irc.Connect` logger to `debug`. The
traffic includes NickServ commands, so don't share that log.

## Known limitations / TODO

- Most of the "Kanał" menu is not implemented: protected topic, channel key,
  no external messages, ban list. "Pomoc → O programie" isn't either.
- Ban from the user list does nothing.
- The alternative nickname is saved but not used when the nickname is taken.
  Nickname rejections aren't handled.
- Only one network connection at a time. Disconnects and reconnects aren't
  shown in the UI.
- Join/part/quit/nick events aren't shown as messages. The user list updates only
  for joins, kicks and nick changes in the channel you're viewing.
- Text typed in the "Serwer" tab is ignored (only `/` commands work there).
- Image previews are downloaded on the IRC event thread or the UI thread. A slow
  host can delay the UI for up to the timeout.
- Commands other than `/join` aren't implemented yet.
- `config.db` is created in the working directory, not in a per-user folder.
- No automated UI tests. The unit tests cover only small helpers.

## Project structure

```
src/main/java/org/irccom/
├── App.java, Launcher.java     JavaFX application and plain main class for the jar
├── controller/                 FXML controllers (start screen, main window, server editor, settings)
│   ├── custom/                 list cells / comparators
│   ├── factory/                dialogs, windows, image previews
│   ├── model/                  UI model (user + mode prefix)
│   └── preset/                 colour configuration
├── helper/                     small utilities (colour conversion, URL validation, shared state)
├── irc/                        connection setup (Connect), slash commands (UserCommand)
│   ├── listener/               Kitteh event handlers (IRCHandler)
│   └── model/                  chat message / channel models
└── sqlite/                     JDBC connection, schema and DAOs for server/user/preference
src/main/resources/
├── fxml/                       window layouts
├── stylesheet/                 CSS
└── log4j2.xml                  logging configuration
```

See [docs/architecture.md](docs/architecture.md) for more detail.
