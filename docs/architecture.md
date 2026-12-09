# Architecture

IRC Communicator is a single-module JavaFX application. It has no service layer.
Controllers talk directly to the IRC client and the DAOs.

## Startup flow

1. `Launcher.main` → `App.main` → `App.start` loads `fxml/menu.fxml` (`MenuController`).
2. `MenuController` lists saved servers from `ServerGenericDaoImpl`. On "Połącz":
   - it loads the user settings for the selected server (`UserGenericDaoImpl.get(serverId)`),
     or builds a temporary `User` from the nickname/username fields;
   - with "Użyj globalnych ustawień" ticked, the typed names replace the saved ones;
   - it calls `Connect.connect(...)`. This builds the Kitteh `Client`, stores it in the
     static `Connect.client`, registers `NickFallbackListener` (alternative nickname),
     connects, and queues the auto-join channels;
   - it closes the start screen and opens `fxml/main_window.fxml`.
3. `MainWindowController.initialize()` registers `IRCHandler` on the client's event
   manager, sets up the list cell factories, the tabs and the clock.
4. Every window's scene goes through `Theme.apply(scene)` (JMetro light plus
   `stylesheet/theme-overrides.css`).
5. Quitting goes through `App.exit()` / `App.stop()`, which disconnects the client.

## Packages

| Package | Responsibility |
|---------|----------------|
| `org.irccom` | `App` (JavaFX `Application`, scene/root switching) and `Launcher` (plain main class for the shaded jar). |
| `org.irccom.controller` | FXML controllers. `MenuController`: start screen and server list. `NewServerController`: add/edit a server, its user settings and auto-join channels. `MainWindowController`: chat window, tabs, channel/user lists, sending messages and slash commands. `SettingsController`: nickname colours. |
| `org.irccom.controller.factory` | `JFXDialogFactory` (add channel, topic and NickServ registration dialogs), `DialogWindowFactory` (confirm dialog), `SceneFactory` (secondary windows), `MessageCompomentFactory` (image previews for links). |
| `org.irccom.controller.custom` | Editable channel list cell for the server editor, server comparator. |
| `org.irccom.controller.model` | `PrefixUser`: a Kitteh `User` with its channel mode prefix. |
| `org.irccom.controller.preset` | `Config`: default and user colour maps, and the rank order of mode prefixes. |
| `org.irccom.helper` | `Theme` (JMetro on a scene), `Converter` (colours, map ↔ string), `Validator` (URL check), `GlobalInstances` (state shared between the start screen and the server editor). |
| `org.irccom.irc` | `Connect` (client construction; TLS when the port is 6697), `UserCommand` (slash commands), `ChannelModes` (ban masks, key validation), `Session` (unused helper). |
| `org.irccom.irc.listener` | `IRCHandler`: MBassador `@Handler` methods for Kitteh events. They forward to `MainWindowController`. `NickFallbackListener`: switches to the alternative nick on `NickRejectedEvent`. |
| `org.irccom.irc.model` | `Message` (one chat line, with an optional image), `CurrentChannel` (channel + its message list). |
| `org.irccom.sqlite` | `ConfigLocation` (per-user folder for `config.db`, one-time copy of a legacy `./config.db`), `JdbcConnection` (single shared connection, creates the schema, cleans up orphaned/duplicate user rows), `GenericDao` and its implementations for `server`, `user` and `preference`. `ServerGenericDaoImpl.findConflict` detects duplicate servers. |

## Threading

Kitteh delivers events on its own threads. `IRCHandler` calls controller methods,
and those wrap UI changes in `Platform.runLater`. Message lists are kept per
channel (`setOfMessageObsList`) and per private conversation
(`setOfPrivateMessageObsLists`). The list view shows the list for the selected
tab.

## Data model

```
server(id INTEGER PRIMARY KEY, name, ip, port)
user(id → server.id, nickname, alt_nickname, real_name, username, password, channel)
preference(id, color)          -- id 1 holds "prefix:#RRGGBBAA,..." pairs
```

`user.id` is the id of the server the settings belong to, so each server has at
most one row (enforced by the unique index `user_id_unique`). The password is
stored in plain text (see README).

Two servers count as duplicates when they have the same name (case-insensitive),
or the same host (case-insensitive) and port. See `Server.conflictsWith`.
