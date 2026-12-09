# Architecture

IRC Communicator is a single-module JavaFX application. Controllers talk to
per-server connection objects (`ServerConnection`, owned by `ConnectionManager`) and
to the DAOs. `App` holds the application-wide objects: the connection manager, the
chat logger, the log settings and the single chat window.

## Startup flow

1. `Launcher.main` → `App.main` → `App.start` shows `fxml/menu.fxml` (`MenuController`).
2. On "Połącz", `MenuController`:
   - focuses the existing connection if the server is already connected;
   - loads the user settings (`UserGenericDaoImpl.get(serverId)`, password via
     `PasswordStore`) or builds a temporary `User` from the start screen fields;
   - checks `LoginPolicy` (asks before sending a password without TLS);
   - calls `App.connections().connect(...)`. The manager creates a `ServerConnection`,
     lets `Connect` build the Kitteh `Client`, registers that client's own
     `IRCHandler`, `ConnectionListener`, `NickFallbackListener` and login before
     connecting, and notifies listeners;
   - opens (or focuses) the chat window with `App.showMainWindow(connection)` and
     closes the start screen. "Serwer → Połącz z…" opens another start screen.
3. `MainWindowController` registers itself as `ConnectionManager.Listener` and as the
   `ConnectionView` of every connection; it adds one tab per connection.
4. Every window's scene goes through `Theme.apply(scene)`.
5. Quitting goes through `App.exit()` / `App.stop()`: all connections are shut down
   and the chat logs flushed and closed.

## Connection model

```
ConnectionManager ──* ServerConnection ── Client (Kitteh) ── IRCHandler, ConnectionListener
                        ├─ Server, User models
                        ├─ IrcActions (KittehIrcActions)   ← slash commands
                        ├─ ReconnectPolicy, ChannelKeys, IgnoreList (saved per server)
                        └─ conversations: ConversationKey → ObservableList<Message>, UnreadTracker
```

- At most one `ServerConnection` per saved server id.
- `ConversationKey` identifies the server buffer, a channel or a private conversation
  (case-insensitive).
- `ConnectionView` is how a connection tells the window about changes (message added,
  conversations changed, users/topic changed, ban list); `isDisplayed` decides what
  counts as unread.
- `ConversationLog` is where every buffered message is also written (`ChatLogger`),
  and where scrollback comes from.

## Packages

| Package | Responsibility |
|---------|----------------|
| `org.irccom` | `App` (JavaFX `Application`, application-wide objects) and `Launcher` (plain main class for the shaded jar). |
| `org.irccom.connection` | `ServerConnection`, `ConnectionManager`, `ConversationKey`, `ChannelKeys`, `ConnectionView`, `ConversationLog`. |
| `org.irccom.logs` | `ChatLogger` (implements `ConversationLog`), `ChatLogWriter` (background writer, scrollback reads), `LogPaths` (file names), `LogLineFormat`, `LogRedactor` (masks secrets in outgoing lines), `LogSettings`. |
| `org.irccom.chat` | UI-independent chat logic: `IrcFormatting` (mIRC codes → spans / stripping), `Highlight` (nick mentions), `NickCompleter` (Tab completion), `InputHistory` (Up/Down), `UnreadTracker` (unread counts and mentions), `IgnoreList`. |
| `org.irccom.controller` | FXML controllers. `MenuController`: start screen, server list, connect. `NewServerController`: add/edit a server (TLS), its user settings (login method) and auto-join channels. `MainWindowController`: chat window; implements `CommandContext`. `SettingsController`: nickname colours. |
| `org.irccom.controller.factory` | `JFXDialogFactory` (add channel, topic, channel key, ban list and NickServ registration dialogs), `DialogWindowFactory` (confirm/info/error alerts), `SceneFactory` (secondary windows), `MessageCompomentFactory` (image previews for links). |
| `org.irccom.controller.custom` | `MessageCell` (renders a chat line), editable channel list cell for the server editor, server comparator. |
| `org.irccom.controller.model` | `PrefixUser`: a Kitteh `User` with its channel mode prefix. |
| `org.irccom.controller.preset` | `Config`: default and user colour maps, and the rank order of mode prefixes. |
| `org.irccom.helper` | `Theme`, `Converter`, `Validator`. |
| `org.irccom.irc` | `Connect` (client factory: TLS and login), `LoginPolicy`, `UserCommand` (slash command parsing and execution), `CommandContext` and `IrcActions` (what a command may use; `KittehIrcActions` is the real implementation), `ReconnectPolicy` (backoff), `ChannelModes` (ban masks, key validation). |
| `org.irccom.irc.listener` | `IRCHandler` (messages, notices, actions, joins/parts/quits/kicks, nick/mode/topic changes, invites, numerics), `ConnectionListener` (disconnect messages, backoff, re-joining after reconnect), `NickFallbackListener`, `NickServIdentifyListener`. All are MBassador `@Handler` classes. |
| `org.irccom.irc.model` | `Message`: one chat line (kind, sender, text, highlight flag, optional image). |
| `org.irccom.passwords` | `PasswordStore` (all password access), `Passwords` (picks the store at startup and migrates old plain-text passwords), `KeyringPasswordStore` over a `SecretBackend` (`JavaKeyringBackend` = OS keyring), `SessionPasswordStore` (memory-only fallback), `LegacyPasswordColumn` (the old `user.password` column; read/clear only). |
| `org.irccom.sqlite` | `ConfigLocation` (per-user folder for `config.db` and logs), `SchemaMigration` (creates and upgrades the schema, cleans up user rows), `JdbcConnection` (single shared connection), DAOs for `server`, `user`, `preference`, `SqliteIgnoreStore`, `SettingsDao`, `AuthMethod`. |

## Chat window

`fxml/main_window.fxml` + `MainWindowController`, styled by `stylesheet/hexchat.css`
(on top of JMetro). Layout:

```
menu bar (IRC Communicator, Widok, Serwer, Ustawienia, Okno, Pomoc)
┌ tree ─┬ topic bar: topic field + T N S I P M B L K ┬ user list ┐
│server │ message list (MessageCell: time │ nick │ text) │ header    │
│ #chan │ bottom tabs (when "Karty na dole")            │ buttons   │
└───────┴ input row: nick button, input, lag meter      ┴───────────┘
```

- The switcher (tree or bottom tabs) is built from `NavModel.build(connections)`;
  it is only rebuilt when conversations are added or removed, otherwise repainted
  for unread counts and status dots. Next/previous (Ctrl+PgDn/PgUp) use the same
  order.
- `show(key)` puts a conversation of the selected connection on screen: buffer,
  topic, mode buttons (`ChannelModeState` from the channel's current modes), user
  list (`PolishPlural` header), nick button and lag meter.
- Kitteh `Channel` objects are snapshots, so the current state is looked up by name
  (`ServerConnection.channel(name)`) every time.
- "Widok" choices are stored in the `setting` table (`view.tree`, `view.users`,
  `view.topic`).
- Slash commands: `onEnterKeyPress` → `UserCommand.run(line, this)`. The controller's
  `CommandContext` methods use the selected connection (`irc()` returns its
  `IrcActions`, or one that reports "Brak połączenia z serwerem").

## Connection state and lag

`ServerConnection.State` (connecting, connected, reconnecting, disconnected) is set
by `ConnectionListener` and shown as the server's status dot. The lag meter sends
`PING :lag<millis>` right after connecting and every 30 s (one shared daemon
scheduler in `ConnectionManager`); `IRCHandler.onCommand` passes PONGs to
`ServerConnection.pongReceived`, and `LagMeter` parses the token and picks the
colour.

## Threading

- Kitteh delivers events on its own threads. Each client's `IRCHandler` and
  `ConnectionListener` call only their own `ServerConnection`, whose public methods
  hand the work to the UI executor (`Platform.runLater`). Buffers, conversation
  lists and unread counts are only changed on the FX thread.
- `joinedChannels()`, channel keys, the ignore list and the reconnect policy are
  thread-safe, because handlers read them on IRC threads.
- `ChatLogWriter` owns one daemon thread: log lines are queued from the FX thread,
  written there, flushed every 2 s; scrollback is read on the same thread (after
  pending writes) and handed back to the FX thread.

## Reconnect

Kitteh fires `ClientConnectionEndedEvent` and, by default, reconnects after a fixed
delay. `ConnectionListener` sets the delay from the connection's `ReconnectPolicy`
(5 s doubling to 5 min) or cancels it after `/quit` or a disconnect. Kitteh doesn't
re-join channels, so after a successful reconnect the listener joins every channel
still open, using `ChannelKeys` for keyed channels.

## Chat logs

`ServerConnection.append` passes every new buffer line to `ConversationLog.log`
(`ChatLogger`), which formats it (`LogLineFormat`), picks the file (`LogPaths`) and
queues it on `ChatLogWriter`. Scrollback lines are `Message.fromLog` and are never
logged again. Outgoing text is redacted (`LogRedactor`) before the message is created,
so the window and the log never see service passwords.

## Data model

```
server(id INTEGER PRIMARY KEY, name, ip, port, secure)
user(id → server.id, nickname, alt_nickname, real_name, username, password, channel, auth_method)
preference(id, color)          -- id 1 holds "prefix:#RRGGBBAA,..." pairs
ignore_list(server_id → server.id, nick_key, nick)
setting(key PRIMARY KEY, value) -- log.enabled, log.serverTab, view.tree, view.users, view.topic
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
