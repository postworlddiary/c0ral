# c0ral

c0ral is a Paper 26.3+ plugin suite for small survival servers. It adds PermissionsEX-style roles, visitor mode, moderation, nicknames, profiles, private messages and mail, AFK, an optional Discord bridge, a configurable tab list, admin tools, and manual or automatic backups to S3 or an HTTP endpoint.

<p align="center">
<strong>Quick Links</strong><br>
<a href="#quick-start">Quick Start</a> · <a href="#commands">Commands</a> · <a href="#roles-and-permissions">Roles &amp; Permissions</a> · <a href="#visitor-mode">Visitor Mode</a> · <a href="#moderation">Moderation</a> · <a href="#messaging-and-mail">Messaging &amp; Mail</a> · <a href="#discord">Discord</a> · <a href="#backups">Backups</a> · <a href="#configuration">Configuration</a> · <a href="#versioning-and-updates">Updates</a>
</p>

[Get c0ral for Paper servers](https://github.com/postworlddiary/c0ral/releases)

## Requirements

- Paper **26.3** or newer (built against 26.3 build 277; tested on 26.4.1)
- Java **25**

## Quick Start

1. Drop the c0ral jar into your server's `plugins/` folder and restart the server.
2. Run `/c0ral setup` in game to toggle features and configure the tab list and profile limits.
3. Run `/role manage` to create roles and adjust prefixes, colors, and permissions.
4. Decide how new players should join with `/c0ral setup` and the visitor mode toggle. See [Visitor Mode](#visitor-mode).
5. Run `/discord configure` if you want a Discord bridge. It is optional and off by default.
6. Run `/backup setup` to configure manual backup retention, automatic backups, restart warnings, and cloud uploads.

## Commands

Roles in `roles.json` control access to c0ral's commands. Operators and the console always have access as a safety net. The default role ships with the basic player permissions (`c0ral.tps`, `c0ral.name`, `c0ral.realname`, `c0ral.seen`, `c0ral.profile`, `c0ral.afk`, `c0ral.msg`, `c0ral.mail`). `/discord disable`, `/discord enable`, and `/discord status` are available to everyone so any player can opt out of Discord message mirroring.

### Player commands

| Command | Permission | Description |
| --- | --- | --- |
| `/about` | everyone | Show the c0ral version link, server uptime, plugin count, and available updates |
| `/c0ral` (or `/coral`, `/help c0ral`, `/help coral`) | everyone | Show the paginated c0ral command help page. `/c0ral help <page>` opens a specific page |
| `/tps` | `c0ral.tps` | Show 1m / 5m / 15m TPS |
| `/afk [reason]` / `/afk auto [on\|off]` | `c0ral.afk` | Toggle AFK status or automatic AFK. AFK players cannot be damaged, and mobs cannot target or push them. Manual toggles count down 5 seconds. Auto AFK is on by default after 5 minutes of inactivity and can be turned off per player with `/afk auto off`. Moving, chatting, or interacting clears AFK and announces it |
| `/pvp` | everyone | Toggle harmless player-vs-player combat on or off (`/pvp on` and `/pvp off` still work) |
| `/name set <nickname>` / `/name remove` (alias `/nick`) | `c0ral.name` | Set or remove your nickname. Legacy color codes like `&4&l` work. Admins with `c0ral.name.admin` can use `/name set <player> <nickname>` or `/name remove <player>` |
| `/realname <nickname>` | `c0ral.realname` | Show the real IGN behind a nickname, linked to NameMC |
| `/seen <player>` | `c0ral.seen` | Show a player's role, visitor state, nickname, join/last-seen times, and for admins their last logout location |
| `/profile [user]` / `/profile setup` / `/profile clear` | `c0ral.profile` | View or edit profiles |
| `/msg <player> <message>` (aliases `/tell`, `/whisper`, `/w`) | `c0ral.msg` | Send a private message to an online player |
| `/r <message>` (alias `/reply`) | `c0ral.msg` | Reply to the last player who messaged you |
| `/mail [read\|clear\|<player> <message>]` | `c0ral.mail` | Send mail to an online or offline player, or read your inbox |
| `/dnd [on\|off]` | everyone | Toggle do not disturb for staff system notifications |
| `/locker` (or `/l`) | everyone | Toggle locker mode for right-clicking your own containers |
| `/locker allow\|remove <player>` (or `/l allow\|remove <player>`) | everyone | Allow or remove a player's access to your locked containers |
| `/discord [status\|disable\|enable]` | everyone | Hide your chat messages from Discord mirroring, show them again, or check integration status |

### Roles and visitor commands

| Command | Permission | Description |
| --- | --- | --- |
| `/role [username] [role]` | `c0ral.admin.roles` | Show a player's role or assign one from `roles.json` |
| `/role manage [role]` | `c0ral.admin.roles` | Open the dialog role manager to edit, create, or delete roles |
| `/role help` | `c0ral.admin.roles` | Show the PEX-style commands (`list`, `info`, `create`, `delete`, `setprefix`, `setcolor`, `setprefixcolor`, `addperm`, `removeperm`) |
| `/visitor <username> [on\|off]` | `c0ral.visitor` | Toggle a player's visitor mode (disabled when `visitor-mode.enabled: false`) |
| `/visitor list` | `c0ral.visitor` | List every player currently flagged as a visitor |
| `/gate open\|close` | `c0ral.visitor` | Turn the whitelist off (open) or on (close); visitors stay whitelisted |

### Moderation commands

| Command | Permission | Description |
| --- | --- | --- |
| `/ban <player> [duration\|permanent] [reason]` | `c0ral.moderation.ban` | Ban a player permanently or for a duration like `1d1hr2m`, `300d`, or `5yr` |
| `/ipban <player> [duration\|permanent] [reason]` | `c0ral.moderation.ban` | Ban the player and every IP they have used, blocking new accounts on that IP |
| `/unban <player>` (or `/pardon`) | `c0ral.moderation.ban` | Unban a player and lift their IP bans |
| `/kick <player> [reason]` | `c0ral.moderation.kick` | Kick a player |
| `/mute <player> [duration\|permanent] [reason]` / `/unmute <player>` | `c0ral.moderation.mute` | Mute or unmute a player (no duration means permanent) |
| `/warn <player> [duration\|permanent] [reason]` | `c0ral.moderation.warn` | Warn a player; warnings expire after 30 days by default |
| `/history <player>` | `c0ral.moderation.history` | Show a player's profile, moderation history, last IP, aliases, and alts |

### Admin tool commands

| Command | Permission | Description |
| --- | --- | --- |
| `/admin` (or `/spectate`) | `c0ral.admin.spectate` | Enter or leave admin mode |
| `/target [player\|x z\|x y z\|x y z world]` | `c0ral.admin.spectate` | Teleport in admin mode |
| `/spawn` (or `/targetspawn`) | `c0ral.admin.spectate` | Enter admin mode at a world spawn |
| `/back`, `/forward` | `c0ral.admin.spectate` | Navigate admin teleport history |
| `/reveal` (or `/show`) | `c0ral.admin.spectate` | Reveal yourself while in admin mode |
| `/fullbright` (or `/nightvision`) | `c0ral.admin.spectate` | Toggle fullbright in admin mode |
| `/yell <player> <message>` | `c0ral.admin.yell` | Show a large title to a player |
| `/freeze <player>` / `/unfreeze <player>` | `c0ral.admin.freeze` | Freeze or unfreeze a player |
| `/amnesia` (or `/clearchat`, `/chat clear`) | `c0ral.amnesia` | Flood chat with 60 blank lines and clear it for everyone |
| `/monitor` | `c0ral.admin.monitor` | Toggle chest monitoring alerts for non-owned chests |

### Server and backup commands

| Command | Permission | Description |
| --- | --- | --- |
| `/c0ral setup` | `c0ral.admin.setup` | Open the 5-step feature wizard (tab list, profiles, PvP, veinminer, visitor mode) |
| `/c0ral update` | `c0ral.admin.update` | Download, verify, and install the latest c0ral jar |
| `/backup [create\|list]` | `c0ral.backup` | Create a manual backup or list existing backups |
| `/backup setup` | `c0ral.backup` | Open backup setup for schedule, retention, restart, warning times, contents, storage, and cloud uploads |
| `/discord configure` | `c0ral.discord.admin` | Open the Discord setup dialog for the bot token, channel ID, and features |
| `/discord silence` | `c0ral.discord.admin` | Disconnect the Discord bot temporarily, or reconnect it if already silenced |
| `/stop` | `c0ral.admin.stop` | Stop the server immediately |
| `/stop warn <duration>` | `c0ral.admin.stop` | Warn players and schedule a shutdown, for example `30s`, `5m`, or `5hr` |
| `/stop cancel` | `c0ral.admin.stop` | Cancel a scheduled warned shutdown |

Permission categories: `c0ral.admin` covers the admin tools, moderation, setup, update, Discord setup, and stop permissions. `c0ral.moderation` covers all moderation commands. `c0ral.moderation.ban`, `.kick`, `.mute`, `.warn`, and `.history` grant individual moderation commands. `c0ral.locker.admin` lets staff open locked containers. Wildcards `*` and `c0ral.*` work in `roles.json`. `/help role`, `/help moderation`, and `/help visitor` show quick command references in game.

Every c0ral command has a detailed help page. Run `/help <command>` for syntax, permissions, notes, and clickable examples (for example `/help warn`, `/help ban`, `/help discord`, or `/help target`). `/c0ral help <command>` opens the same page. The command list is split into pages that fit on screen, with clickable `[Prev]` and `[Next]` buttons, and `/help <topic>` works in the server console too.

## Roles and Permissions

`plugins/c0ral/roles.json` is edited by hand and supports `//` line comments plus block comments. It ships with a `default` role for basic commands, an `admin` role with the `*` wildcard, and a commented-out moderator example. In-game role changes from `/role` rewrite `roles.json` in a clean format with a short comment header.

Each role supports:

- `prefix`: text shown before the player's name. Legacy color codes like `&4&l` work here.
- `prefix-color`: named color (`red`, `aqua`, etc.) or hex (`#ff8800`). Defaults to `color`.
- `color`: color of the player's name
- `permissions`: exact nodes (`c0ral.tps`) or wildcards (`*`, `c0ral.*`)

`plugins/c0ral/players.json` is written automatically and maps each UUID to a role and visitor flag. You can edit the `role` there by hand and restart. Changing `/visitor` writes it for you:

```json
{
  "players": {
    "00000000-0000-0000-0000-000000000000": {
      "role": "admin",
      "visitor": false
    }
  }
}
```

`/role` or `/role manage` opens the in-game role manager dialog. Pick a role to edit its prefix, colors, and permissions, create a new role, delete a role, or assign the role to a player from the edit screen. Color fields use hex color codes like `#FFFFFF` or `#FF8559` (named colors are still accepted). Changes are saved to `roles.json` right away and refresh online players' prefixes, name tags, and tab list. The `default` and `admin` roles cannot be deleted; players on a deleted role are moved back to `default`. `/role help` lists the PEX-style commands (`/role create`, `/role delete`, `/role info`, `/role setprefix`, `/role setcolor`, `/role setprefixcolor`, `/role addperm`, `/role removeperm`, `/role list`). `/role create` starts a new role with the `default` role's permissions.

## Visitor Mode

Visitor mode is controlled by `visitor-mode.enabled` in `config.yml` or the Visitor mode toggle in `/c0ral setup`. When it is **off**, new players join as normal `default`-role survival players with no `[Visitor]` tag or restrictions, existing visitors are promoted and their saved gamemode is restored, and `/visitor` and `/gate` are disabled. Whitelist stays a normal server setting (`white-list=false` in `server.properties` for a classic public server).

When it is **on**, new players with no profile yet start as visitors. A visitor has a blue `[Visitor]` tag before their name, is in adventure mode, cannot take damage, break or place blocks, open containers, pick up items, craft, or use items and buckets. They keep their inventory and can still drop items. Visitors also cannot move into chunks that would require generating new terrain; they can only roam already-generated areas, keeping an unattended visitor from expanding the world map.

Admins manage visitors with:

- `/visitor <username> off`: whitelists the player and restores their previous gamemode and role display
- `/visitor <username> on`: puts them back into visitor mode without touching their inventory
- `/visitor <username>`: shows whether they are currently a visitor
- `/visitor list`: lists all current visitors
- `/gate open`: turns the whitelist off so new players can join as visitors
- `/gate close`: adds all visitors to the whitelist and turns the whitelist on

Visitors are automatically added to the whitelist file when they join or are put into visitor mode, so closing the gate does not lock them out.

When a new player joins as a visitor, staff whose role has `c0ral.visitor` get a chat notice with a clickable `/visitor <name> off` command to whitelist them. The first time a player ever joins the server, everyone online sees a welcome message.

## Moderation

Moderation state lives in `plugins/c0ral/moderation.yml`. Every player's known usernames and IP addresses are recorded when they connect, which powers `/history`.

- `/ban <player> [duration|permanent] [reason]`: no duration is a permanent ban. Durations combine units, for example `1d1hr2m`, `300d`, `5yr`, or `5yr300d2hr2min`.
- `/ipban <player> [duration|permanent] [reason]`: bans the player and every IP address they have connected from. New accounts from those IPs are blocked on join.
- `/unban <player>` or `/pardon <player>`: lifts the player's ban and any IP bans tied to their account.
- `/kick <player> [reason]`: kicks an online player and records the kick in their history.
- `/mute <player> [duration|permanent] [reason]` and `/unmute <player>`: muted players cannot chat until the mute expires or is lifted.
- `/warn <player> [duration|permanent] [reason]`: warnings expire after 30 days unless `permanent` is used.
- `/history <player>`: shows the player's profile, every past ban, IP ban, mute, warning, and kick, their last IP and last seen time, any other usernames tied to the account, and other accounts that connected from the same IP address.

Banned players see a bold red `You have been banned!` or `You have been temp banned!` screen with the reason and expiry when they try to join. All moderation commands are granted by `c0ral.moderation` (also included in `c0ral.admin`), with per-command nodes such as `c0ral.moderation.ban`. `/help moderation` shows a quick reference.

Chest monitoring is part of `/monitor`. Chests, barrels, and shulker boxes placed while c0ral is installed are recorded in `plugins/c0ral/chest-owners.yml`. Chests placed before c0ral was installed have no recorded owner and are not monitored. Running `/monitor` toggles chest monitoring on or off. While it is on, staff with `c0ral.admin.alerts` get a chat alert and a ping sound when a player takes items from a chest they do not own.

When a banned or IP-banned player tries to join, staff with `c0ral.admin.alerts` get a chat alert with the name, ban status, IP, and reason. Players can run `/dnd` (or `/dnd on` / `/dnd off`) to silence these and all other staff system notifications, including admin alerts, monitor alerts, and new visitor notices. DND does not block server-wide backup, shutdown, or chat messages. The preference is stored in `plugins/c0ral/dnd.yml`.

## Discord

c0ral can bridge the server to a Discord channel with either a bot token and channel ID, or a Discord webhook URL. It is off by default (`discord.enabled: false`). Run `/discord configure` as an admin to open a 2-step Paper Dialog wizard for the bot token, channel ID, webhook URL, and features. Credentials are saved only in `config.yml` and never shown in game.

Mode comparison:

- Bot mode: requires a bot token and channel ID. Supports every feature, including the `/list` and `/recent` Discord slash commands.
- Webhook mode: requires only a Discord webhook URL, in the format `https://discord.com/api/webhooks/{id}/{token}`. Supports chat mirroring, join/leave notices, server start/stop notices, and the live status message. Discord slash commands `/list` and `/recent` require a bot token.

Bot setup steps:

1. Create a bot in the Discord Developer Portal and copy its bot token.
2. Invite the bot to your Discord server with the `bot` and `applications.commands` scopes and Send Messages and Embed Links permissions.
3. Enable Developer Mode in Discord, right-click the target text channel, and copy its channel ID.
4. Run `/discord configure` in game, enter the token and channel ID, choose the features, and save. c0ral connects the bot and registers the `/list` and `/recent` slash commands automatically.

Webhook setup steps:

1. In Discord, open the target channel settings, go to Integrations, create a webhook, and copy its URL.
2. Run `/discord configure` in game, paste the webhook URL (or paste it into the token field, which detects it automatically), choose the features, and save.
3. Webhook mode posts messages through the webhook and edits its own live status message. Discord slash commands are unavailable in webhook mode.

Features configured in the wizard:

- Only log join/leave events: ignores chat mirroring, server start/stop notices, and the live status message.
- Forward in-game chat: sends each chat message as an embed with the sender's username, player-head icon, message, and timestamp. Players get a join chat warning with a clickable `click here` link and can always run `/discord disable` (or `/discord hide`), then `/discord enable` (or `/discord show`) to restore their messages. `/discord` or `/discord status` shows the current setting with a clickable toggle button. When hidden, the message still appears but the content is replaced with `Message contents hidden.` and a note that they chose to keep their messages hidden.
- Show Discord messages in Minecraft chat: messages from Discord users in the configured channel appear in Minecraft as `[Discord] <username> message`. This only works while Forward in-game chat is enabled, requires bot mode, and requires the Message Content Intent enabled for the bot in the Discord Developer Portal. Webhook mode cannot read Discord messages.
- Post join and leave notices: embeds with the player's username and player-head icon.
- Post server start and stop messages: sent when the bot connects to a running server and when the server shuts down.
- Live status message: keeps one message in the channel edited in realtime with the number of online players and their IGNs. The refresh interval is `discord.status-message.interval-seconds` (default 30).
- Silence: admins with `c0ral.discord.admin` can run `/discord silence` to disconnect the bot temporarily. It posts `Bot temporarily disconnected by admin.` in Discord and stops the bot connection, chat mirroring, join/leave notices, slash commands, and status updates. Running `/discord silence` again posts `Bot re-enabled by admin.` in Discord and reconnects the bot.

Discord slash commands:

- `/list`: show all players currently online on the server.
- `/recent`: show the last 3 join/leave events, most recent first, with no duplicates.

Data files: `plugins/c0ral/discord-hidden.yml` stores players who hid their messages, and `plugins/c0ral/discord-state.yml` stores the live status message ID and recent join/leave history. The bot requests the Message Content Intent only while Show Discord messages in Minecraft is enabled. Webhook mode uses `discord.webhook-url` in `config.yml` and never needs a bot token.

## Locker

Run `/locker` (alias `/l`) to toggle locker mode. While locker mode is on, right-click your own chests, barrels, or shulker boxes placed while c0ral was installed to lock or unlock them. Right-clicking a container in locker mode does not open it. Running `/locker` again turns locker mode off and returns you to normal gameplay.

Locked containers cannot be opened by other players. The owner can always open them, and staff with `c0ral.locker.admin` (including operators and the admin role) can still open them. Trusted players can also open your locked containers:

- `/l allow <player>` or `/locker allow <player>`: allow a player to open your locked containers
- `/l remove <player>` or `/locker remove <player>`: remove that access

Locker data is stored in `plugins/c0ral/locker.yml`. Chest ownership comes from `chest-owners.yml`, so containers placed before c0ral was installed cannot be locked.

## PvP

Every player can run `/pvp` to toggle PvP on or off (`/pvp on` and `/pvp off` also work). PvP is off by default. When either player has PvP off, they cannot damage each other. When both have PvP on, they can damage and kill each other, but a PvP death is harmless: the victim respawns instantly at the death location and keeps their inventory, armor, XP, and hunger. Nothing drops. Admins can turn c0ral's opt-in PvP system off with the PvP toggle in `/c0ral setup` or `pvp.enabled: false` in `config.yml`; when it is off, `/pvp` is unavailable and the server uses normal vanilla PvP (players can kill each other and die normally).

## AFK

Run `/afk [reason]` to go AFK. Manual toggles show a 5-second countdown in the action bar; moving with player movement input, chatting, or running `/afk` again during the countdown cancels it. Players are marked AFK automatically after 5 minutes without movement, chat, or interactions. Automatic AFK is on for every player by default; players can turn it off for themselves with `/afk auto off` and back on with `/afk auto on` or `/afk auto`. The choice is saved in `players.json` as `auto-afk`. Timers live in `config.yml` under `afk.auto-minutes` (default 5) and `afk.countdown-seconds` (default 5).

Automatic AFK uses the same chat message as manual `/afk`, so the player sees `You are now AFK.` and other players see `* name is now AFK.`. When an AFK player moves, chats, or interacts, they return with the same messages as a manual toggle off, including `* name is no longer AFK.` in chat.

AFK players are completely invincible: all damage is cancelled, mobs cannot target them, existing mob targets are cleared, knockback is cancelled, and they stop colliding with entities so nothing can push them or cram them out of AFK. External pushes and entity cramming do not count as movement. Moving with WASD or jump, chatting, or interacting clears AFK normally. AFK players show a gray `[AFK]` tag in chat. The tab list shows one gray `[AFK]` label. It starts as plain `[AFK]` and refreshes every 5 minutes, adding the elapsed time in 5 minute steps such as `[AFK 5m]`, `[AFK 10m]`, or `[AFK 1h]`.

## Veinminer

Veinminer is off by default (`veinminer.enabled: false`) and can be toggled in `/c0ral setup`. When enabled, breaking a log, stem, ore, or ancient debris while sneaking breaks connected blocks of the same type for that player, up to `veinminer.max-blocks` (default 64), and consumes the same tool durability as mining each block by hand. It does not run in creative or spectator mode.

## Backups

`config.yml` under `backups:` controls backups. Files are written to `backups/` relative to the server root, with names like `server-august-26-2029-1015am.zip`. The zip contains world folders, `plugins/`, and server config files.

- `/backup` or `/backup create`: start a manual backup (never restarts the server)
- `/backup list`: list recent backups with size and timestamp
- `/backup setup`: open the 3-step dialog for automatic backups, interval, initial delay, retention, restart, warning times, contents, storage folder, and cloud uploads. Warning times include checkboxes for 30m, 15m, 5m, and 1m plus custom durations like `2hr`, `45m`, or `10s`; uncheck everything or disable warnings to skip them.
- `backups.auto.enabled`: turn automatic backups on or off (off by default)
- `backups.auto.interval-minutes`: minutes between automatic backups (default 360)
- `backups.auto.initial-delay-minutes`: delay before the first automatic backup
- `backups.auto.restart`: restart the server after each automatic backup (default true)
- `backups.auto.warnings.enabled`: play chat warnings before automatic backups (default true)
- `backups.auto.warnings.times`: list of warning times like `30m`, `15m`, `5m`, `1m` (set `enabled: false` or an empty list to skip warnings)
- `backups.keep`: number of backups to keep before older ones are automatically deleted (default 10; set 3 to keep only the last 3, or 0 to keep all)
- `backups.include.worlds`, `plugins`, `server-files`: choose what is included
- `backups.server-name`: filename prefix

When `backups.auto.restart` is on, players get chat warnings with a `block.note_block.hat` sound at the configured warning times (30, 15, 5, and 1 minutes by default). At the backup time the server announces `Restarting!` with a low-pitched `block.note_block.chime`, blocks new logins with a maintenance message, runs the backup, then kicks remaining players and restarts. If the backup fails, the restart is cancelled and maintenance mode is cleared. After a restart, the next backup is scheduled from the newest backup timestamp plus the interval. Restart uses Paper's native `Server.restart()`; the server must be launched through a script or panel that starts it again after shutdown.

Cloud uploads are configured only in `config.yml`, not through in-game commands:

- `backups.cloud.provider: "s3"`: any S3-compatible service (AWS S3, Cloudflare R2, Backblaze B2, MinIO, DigitalOcean Spaces) using SigV4. Set `endpoint`, `region`, `bucket`, `key-prefix`, `access-key-id`, `secret-access-key`, and `path-style` as needed.
- `backups.cloud.provider: "http"`: generic HTTP or HTTPS PUT/POST upload endpoint. `%filename%` in the URL is replaced with the backup name. Custom `headers` are supported, for example Azure Blob SAS with `x-ms-blob-type: BlockBlob`.

## Messaging and Mail

Each player can receive a private Essentials-style join message that only they see. It is enabled by default with `join-message.enabled: true` and supports the placeholders `%player%`, `%online%`, `%max-players%`, and `%mail%`. `join-message.lines` is used for returning players, `join-message.first-join-lines` is used the first time a player joins (falling back to `lines` when empty), and `join-message.mail-lines` is added only when the player has unread mail. Edit the text in `config.yml`.

- `/msg <player> <message>` (aliases `/tell`, `/whisper`, `/w`): send a private message to an online player. The sender sees `[You -> player]` and the receiver sees `[player -> You]`.
- `/r <message>` (alias `/reply`): reply to the last player you exchanged private messages with. If they are offline, use `/mail`.
- `/mail <player> <message>` or `/mail send <player> <message>`: send mail to an online or offline player who has joined before. Online players get a notice that they have new mail.
- `/mail` or `/mail read`: show your inbox with sender, time, and message, then mark everything read.
- `/mail clear`: delete all of your mail.

Mail is stored in `plugins/c0ral/mail.yml`. Unread mail is counted in the private join message. Legacy color codes work in join message lines, regular chat, `/msg`, `/r`, `/mail` messages, nicknames, and role prefixes, for example `&4&lHi` shows bold red `Hi`, and `&#FF8559` sets a hex color. Message length is limited by `messages.max-length` in `config.yml`.

## Chat and Profiles

Nicknames are 1 to 16 visible characters and may only contain letters, numbers, and underscores after legacy color codes are removed. Legacy color codes like `&4&l` work in nicknames and role prefixes. Nicknames are saved in `plugins/c0ral/nicknames.yml`.

Chat messages render as `[prefix] <username> message`. The sender's nickname replaces their username, and the role prefix sits outside the angle brackets. Visitors show a blue `[Visitor]` prefix. When the sender is AFK, a gray `[AFK]` tag appears before the prefix. HTTP(S) and `www.` links are automatically shown as clickable underlined links in the message's normal color with a hover tooltip, and hovering player names shows the player entity tooltip with their UUID info and a clickable `/tell` action. Legacy color codes like `&4&l` work in chat messages, nicknames, and role prefixes.

Profiles store first join, last seen, pronouns, Discord, country, and bio in `plugins/c0ral/profiles.yml`. `/profile setup` uses Paper's native Dialog API. The first screen takes your nickname (which replaces your IGN), Discord, country, and bio, and the Next button opens pronoun checkboxes (`he/him`, `she/her`, `they/them`, `ze/zim`, `xe/xem`), with a Skip option for no pronouns. While the setup dialog is open the player is temporarily in spectator mode. Their previous gamemode is restored when they save, cancel, quit, or disconnect.

Join messages are private to the joining player and are configured under `join-message` in `config.yml`. Legacy color codes and the placeholders listed under [Messaging and Mail](#messaging-and-mail) are supported.

Admin mode gives the player a temporary inventory and puts them in spectator mode. Exiting restores their location, gamemode, inventory, flight state, and night-vision state. `/reveal` switches to survival at the current location while keeping the temporary inventory and damage immunity. Staff alerts go to players whose role has `c0ral.admin.alerts`.

## Configuration

`/c0ral setup` opens a 5-step Paper Dialog wizard: feature toggles (tab list, tab list heads, chat heads, offline skins, PvP, veinminer, visitor mode, private join message), tab list layout, tab list header/footer messages, profile limits, and a review screen. Applying saves to `config.yml` and reloads the tab list. Join message text is edited under `join-message` in `config.yml`. Backup settings live in `/backup setup`, Discord settings live in `/discord configure`, and role management is prompted with a clickable chat link to `/role manage` instead of launching automatically. Cloud upload credentials and the Discord bot token stay in `config.yml` and are never shown in game.

`config.yml` controls the tab list, chat heads, skins, join message, private message length, profile limits, AFK timers, PvP, veinminer, visitor mode, Discord, and backups. Tab list player heads are on by default (`tablist.player-heads: true`). On offline-mode servers c0ral prepends the player head to each tab list entry; on online-mode servers Minecraft already renders the native tab list head, so c0ral leaves it alone to avoid showing it twice. Chat heads are off by default. Set `chat.player-heads: true` to prepend each sender's player head to their chat messages. The tab list address is `auto` by default, which uses the server's bind address and port, falling back to the machine's LAN address and then `localhost`. Set `tablist.server-ip` to a domain to override it. Header lines accept MiniMessage plus `%server-ip%`, `%players%`, `%max-players%`, and `%tps%`. Footer lines are shown below the player list and default to one blank line for spacing.

## Data Files

All data files live in `plugins/c0ral/`:

| File | Purpose |
| --- | --- |
| `config.yml` | Feature toggles, tab list, profiles, AFK, PvP, veinminer, visitor mode, Discord, and backup settings |
| `roles.json` | Role definitions, prefixes, colors, and permissions. Supports comments |
| `players.json` | Player UUID to role, visitor flag, PvP opt-in state, and auto-AFK preference |
| `nicknames.yml` | Player nicknames |
| `profiles.yml` | Player profiles and timestamps |
| `mail.yml` | Player mail messages and read state |
| `moderation.yml` | Bans, IP bans, mutes, warnings, known usernames, and IPs |
| `chest-owners.yml` | Container ownership for monitoring and locking |
| `locker.yml` | Locked containers and trusted players |
| `discord-hidden.yml` | Players who hid their messages from Discord |
| `discord-state.yml` | Live Discord status message ID and recent join/leave history |
| `dnd.yml` | Staff do-not-disturb preferences |

## Versioning and Updates

Versions use the scheme `year.release.patch-stageN`. For example, `2026.1.0-a2` is the second alpha of 2026.1, `2026.2.0-b2` is the second beta of 2026.2, and `2026.2.0-rc2` is the second release candidate of 2026.2. Older releases used short tags such as `2026.1a2`; c0ral still reads those tags when checking for updates.

c0ral checks the GitHub releases page in the background when the plugin starts and hourly after that. If a newer version is available, `/about` adds a clickable line that links to the release.

Admins with `c0ral.admin.update` can run `/c0ral update` to check GitHub immediately, download the latest release jar, verify its SHA-256 digest from the release asset, and install it. The old jar is kept as a `.backup` file. Restart the server to load the new jar; c0ral does not hot-reload itself. If the running jar cannot be replaced automatically, the verified jar is saved under `plugins/c0ral/update/`.

## Building

```bash
./gradlew build
```

The plugin jar is written to `build/libs/c0ral-<version>.jar`.

Gradle finds Java 25 through `org.gradle.java.installations.paths` in `gradle.properties`. If Java 25 is installed somewhere else, update that path. If you remove the path, the foojay resolver will download Java 25 automatically.

## Dev Server

The project uses [Run-Paper](https://github.com/jpenilla/run-task) to download Paper, build the plugin, install it, and start a test server:

```bash
./gradlew runServer
```

The server runs in `run/` and is configured for offline mode so you can join with any username. It also has RCON enabled on port `25575` with password `c0ral` for automated testing. Stop the server with `stop` in its console or Ctrl+C.
