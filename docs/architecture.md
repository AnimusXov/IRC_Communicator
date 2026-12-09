# Architecture

IRC Communicator is a single-module JavaFX application. It has no service layer:
controllers talk to the IRC client (through small interfaces where it matters for
testing) and to the DAOs.

## Startup flow

1. `Launcher.main` → `App.main` → `App.start` loads `fxml/menu.fxml` (`MenuController`).
2. `MenuController` lists saved servers from `ServerGenericDaoImpl`. On "Połącz":
   - it loads the user settings for the selected server (`UserGenericDaoImpl.get(serverId)`,
     password included via `PasswordStore`), or builds a temporary `User` from the
     nickname/username fields;
   - with "Użyj globalnych ustawień" ticked, the typed names replace the saved ones;
   - `LoginPolicy.decide(...)` says whether the saved password may be sent; for a
     plaintext connection the user is asked first (SASL needs TLS);
   - it calls `Connect.connect(...)`. This builds the Kitteh `Client`, stores it in the
     static `Connect.client`, registers `NickFallbackListener` (alternative nickname)
     and the login (server password, `SaslPlain` in the auth manager, or
     `NickServIdentifyListener`), connects, and queues the auto-join channels;
   - it closes the start screen and opens `fxml/main_window.fxml`.
3. `MainWindowController.initialize()` registers `IRCHandler` and `ConnectionListener`
   on the client's event manager and sets up tabs, lists, input field and clock.
4. Every window's scene goes through `Theme.apply(scene)` (JMetro light plus
   `stylesheet/theme-overrides.css`).
5. Quitting goes through `App.exit()` / `App.stop()`, which disconnects the client.

## Packages

| Package | Responsibility |
|---------|----------------|
| `org.irccom` | `App` (JavaFX `Application`) and `Launcher` (plain main class for the shaded jar). |
| `org.irccom.chat` | UI-independent chat logic: `IrcFormatting` (mIRC codes → spans / stripping), `Highlight` (nick mentions), `NickCompleter` (Tab completion), `InputHistory` (Up/Down), `UnreadTracker` (unread counts and mentions), `IgnoreList`. |
| `org.irccom.controller` | FXML controllers. `MenuController`: start screen, server list, connect. `NewServerController`: add/edit a server (TLS), its user settings (login method) and auto-join channels. `MainWindowController`: chat window; implements `CommandContext`. `SettingsController`: nickname colours. |
| `org.irccom.controller.factory` | `JFXDialogFactory` (add channel, topic, channel key, ban list and NickServ registration dialogs), `DialogWindowFactory` (confirm/info/error alerts), `SceneFactory` (secondary windows), `MessageCompomentFactory` (image previews for links). |
| `org.irccom.controller.custom` | `MessageCell` (renders a chat line), editable channel list cell for the server editor, server comparator. |
| `org.irccom.controller.model` | `PrefixUser`: a Kitteh `User` with its channel mode prefix. |
| `org.irccom.controller.preset` | `Config`: default and user colour maps, and the rank order of mode prefixes. |
| `org.irccom.helper` | `Theme`, `Converter`, `Validator`, `GlobalInstances` (state shared between the start screen and the server editor). |
| `org.irccom.irc` | `Connect` (client construction, TLS and login), `LoginPolicy`, `UserCommand` (slash command parsing and execution), `CommandContext` and `IrcActions` (what a command may use; `KittehIrcActions` is the real implementation), `ReconnectPolicy` (backoff), `ChannelModes` (ban masks, key validation). |
| `org.irccom.irc.listener` | `IRCHandler` (messages, notices, actions, joins/parts/quits/kicks, nick/mode/topic changes, invites, numerics), `ConnectionListener` (disconnect messages, backoff, re-joining after reconnect), `NickFallbackListener`, `NickServIdentifyListener`. All are MBassador `@Handler` classes. |
| `org.irccom.irc.model` | `Message`: one chat line (kind, sender, text, highlight flag, optional image). |
| `org.irccom.passwords` | `PasswordStore` (all password access), `Passwords` (picks the store at startup and migrates old plain-text passwords), `KeyringPasswordStore` over a `SecretBackend` (`JavaKeyringBackend` = OS keyring), `SessionPasswordStore` (memory-only fallback), `LegacyPasswordColumn` (the old `user.password` column; read/clear only). |
| `org.irccom.sqlite` | `ConfigLocation` (per-user folder for `config.db`), `SchemaMigration` (creates and upgrades the schema, cleans up user rows), `JdbcConnection` (single shared connection), DAOs for `server`, `user` and `preference`, `AuthMethod`. |

## Chat window model

`MainWindowController` keeps one `ObservableList<Message>` per channel and per
private conversation, keyed by lower-case name, plus the server buffer. The message
list shows the buffer of the selected tab ("Serwer", "Kanał" = the channel picked
in the channel list, or a conversation tab). Kitteh `Channel` objects are snapshots,
so the controller looks up the current state by name (`channelState()`) whenever it
needs users, topic or modes. Buffers are trimmed to 2000 lines.

Slash commands: `onEnterKeyPress` → `UserCommand.run(line, this)`. A command reads
its arguments, uses `CommandContext` for the active conversation and local output,
and `IrcActions` for anything sent to the server. Errors become local messages.

## Threading

Kitteh delivers events on its own threads. `IRCHandler` and `ConnectionListener`
only call controller methods that hand the work to the FX thread with
`Platform.runLater`; buffers, tabs and the unread tracker are only touched on the FX
thread. `joinedChannels()` is backed by a concurrent set so the reconnect listener
can read it.

## Reconnect

Kitteh fires `ClientConnectionEndedEvent` and, by default, reconnects after a fixed
delay. `ConnectionListener` sets the delay from `ReconnectPolicy` (5 s doubling to
5 min, reset after a successful registration) or cancels the reconnect after
`/quit`. Kitteh doesn't re-join channels after reconnecting, so the listener joins
every channel still open in the window once the new connection has registered.

## Data model

```
server(id INTEGER PRIMARY KEY, name, ip, port, secure)
user(id → server.id, nickname, alt_nickname, real_name, username, password, channel, auth_method)
preference(id, color)          -- id 1 holds "prefix:#RRGGBBAA,..." pairs
```

`SchemaMigration` adds `secure` (TLS on for port 6697, off otherwise) and
`auth_method` (`SERVER_PASSWORD`) to databases from older versions. `user.id` is the
id of the server the settings belong to, so each server has at most one row
(unique index `user_id_unique`).

## Passwords

`UserGenericDaoImpl` loads and saves the password through `PasswordStore` and never
touches `user.password`. `Passwords.get()` decides once per run:

- `JavaKeyringBackend.open()` works → `KeyringPasswordStore` (entry `server:<id>`
  under the service `IRC_Communicator`). Passwords still in `user.password` are
  written to the keyring, read back, and cleared in the database.
- no keyring → `SessionPasswordStore`: memory only; old plain-text passwords are
  still readable until the user deletes them (the start screen offers that) or
  replaces them. `MenuController` asks for a missing password before connecting.

The keyring is behind the `SecretBackend` interface, so tests use an in-memory
fake; one test does a real round trip and is skipped when no keyring exists.

Two servers count as duplicates when they have the same name (case-insensitive),
or the same host (case-insensitive) and port. See `Server.conflictsWith`.
