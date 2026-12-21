# c0ral 

c0ral is a lightweight Paper 26.3 plugin suite for small survival servers. It adds PermissionsEX-style roles with prefixes and name colors, a visitor mode for new players, nicknames, profiles, AFK handling, an optional chat head on player messages, and a configurable tab list, plus admin tools and manual or automatic backups that can upload to S3-compatible or HTTP cloud storage.

 [Get c0ral for Paper servers](https://github.com/postworlddiary/c0ral/releases) 

[Get c0ral for Pumpkin servers](https://github.com/postworlddiary/c0ral/tree/pumpkin) (Experimental)

## Requirements

- Paper **26.3** (build 277 is used for development)
- Java **25**

## Commands and permissions

Roles in `roles.json` control access to c0ral's commands. Operators and the console always have access as a safety net.

| Command | Permission | Description |
| --- | --- | --- |
| `/about` | everyone | Show the c0ral version link, server uptime, plugin count, and available updates |
| `/c0ral (or /coral, /help c0ral, /help coral)` | everyone | Show the c0ral command help page |
| `/c0ral update` | `c0ral.admin.update` | Download, verify, and install the latest c0ral jar |
| `/tps` | `c0ral.tps` | Show 1m / 5m / 15m TPS |
| `/name set <nickname> (or /nick set <nickname>)` | `c0ral.name` | Set your nickname |
| `/name remove (or /nick remove)` | `c0ral.name` | Remove your nickname |
| `/realname <nickname>` | `c0ral.realname` | Show the real IGN behind a nickname, linked to NameMC |
| `/seen <player>` | `c0ral.seen` | Show a player's role, visitor state, nickname, and join/last-seen times |
| `/profile [user]` | `c0ral.profile` | Show a player's profile |
| `/profile setup` | `c0ral.profile` | Set up your profile |
| `/profile clear` | `c0ral.profile` | Clear your pronouns, Discord, country, and bio |
| `/afk [reason]` | `c0ral.afk` | Toggle AFK status |
| `/visitor <username> [on\|off]` | `c0ral.visitor` | Toggle a player's visitor mode |
| `/visitor list` | `c0ral.visitor` | List every player currently flagged as a visitor |
| `/role [username] [role]` | `c0ral.admin.roles` | Show a player's role or assign one from `roles.json` |
| `/role list` | `c0ral.admin.roles` | List the roles configured in `roles.json` |
| `/backup [create\|list]` | `c0ral.backup` | Create a manual backup or list existing backups |
| `/amnesia (or /clearchat, /chat clear)` | `c0ral.amnesia` | Flood chat with 60 blank lines and clear it for everyone |
| `/admin (or /spectate)` | `c0ral.admin.spectate` | Enter or leave admin mode |
| `/target [player\|x z\|x y z\|x y z world]` | `c0ral.admin.spectate` | Teleport in admin mode |
| `/spawn (or /targetspawn)` | `c0ral.admin.spectate` | Enter admin mode at a world spawn |
| `/back`, `/forward` | `c0ral.admin.spectate` | Navigate admin teleport history |
| `/reveal (or /show)` | `c0ral.admin.spectate` | Reveal yourself while in admin mode |
| `/fullbright (or /nightvision)` | `c0ral.admin.spectate` | Toggle fullbright in admin mode |
| `/yell <player> <message>` | `c0ral.admin.yell` | Show a large title to a player |
| `/freeze <player>` | `c0ral.admin.freeze` | Freeze a player |
| `/unfreeze <player>` | `c0ral.admin.freeze` | Unfreeze a player |
| `/monitor` | `c0ral.admin.monitor` | Toggle chest monitoring alerts for non-owned chests |

Nicknames are 1 to 16 characters and may only contain letters, numbers, and underscores. They are saved in `plugins/c0ral/nicknames.yml`.

Chat messages render as `[prefix] <username> message`. The sender's nickname replaces their username, and the role prefix sits outside the angle brackets. Visitors show a blue `[Visitor]` prefix. When the sender is AFK, a gray `[AFK]` tag appears before the prefix.

Profiles store first join, last seen, pronouns, Discord, country, and bio in `plugins/c0ral/profiles.yml`. `/profile setup` uses Paper's native Dialog API. The first screen takes your nickname (which replaces your IGN), Discord, country, and bio, and the Next button opens pronoun checkboxes (`he/him`, `she/her`, `they/them`, `ze/zim`, `xe/xem`), with a Skip option for no pronouns. While the setup dialog is open the player is temporarily in spectator mode. Their previous gamemode is restored when they save, cancel, quit, or disconnect.

Admin mode gives the player a temporary inventory and puts them in spectator mode. Exiting restores their location, gamemode, inventory, flight state, and night-vision state. `/reveal` switches to survival at the current location while keeping the temporary inventory and damage immunity. Staff alerts go to players whose role has `c0ral.admin.alerts`.

Chests, barrels, and shulker boxes placed while c0ral is installed are recorded in `plugins/c0ral/chest-owners.yml`. Chests placed before c0ral was installed have no recorded owner and are not monitored. Running `/monitor` toggles chest monitoring on or off. While it is on, staff with `c0ral.admin.alerts` get a chat alert and a ping sound when a player takes items from a chest they do not own.

## Roles

`plugins/c0ral/roles.json` is edited by hand and supports `//` line comments plus block comments. It ships with a `default` role for basic commands, an `admin` role with the `*` wildcard, and a commented-out moderator example.

Each role supports:

- `prefix`: text shown before the player's name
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

## Visitor mode

New players with no profile yet start as visitors. A visitor has a blue `[Visitor]` tag before their name, is in adventure mode, cannot take damage, break or place blocks, open containers, pick up items, craft, or use items and buckets. They keep their inventory and can still drop items.

Admins toggle visitor mode with:

- `/visitor <username> off`: whitelists the player and restores their previous gamemode and role display
- `/visitor <username> on`: puts them back into visitor mode without touching their inventory
- `/visitor <username>`: shows whether they are currently a visitor
- `/visitor list`: lists all current visitors

When a new player joins as a visitor, staff whose role has `c0ral.admin.alerts` get a chat notice with the player's name and the command to whitelist them.

## Backups

`config.yml` under `backups:` controls backups. Files are written to `backups/` relative to the server root, with names like `server-august-26-2029-1015am.zip`. The zip contains world folders, `plugins/`, and server config files.

- `/backup` or `/backup create`: start a manual backup
- `/backup list`: list recent backups with size and timestamp
- `backups.auto.enabled`: turn automatic backups on or off
- `backups.auto.interval-minutes`: minutes between automatic backups (default 360)
- `backups.auto.initial-delay-minutes`: delay before the first automatic backup
- `backups.keep`: number of backups to keep (0 keeps all)
- `backups.include.worlds`, `plugins`, `server-files`: choose what is included
- `backups.server-name`: filename prefix

Cloud uploads are configured only in `config.yml`, not through in-game commands:

- `backups.cloud.provider: "s3"`: any S3-compatible service (AWS S3, Cloudflare R2, Backblaze B2, MinIO, DigitalOcean Spaces) using SigV4. Set `endpoint`, `region`, `bucket`, `key-prefix`, `access-key-id`, `secret-access-key`, and `path-style` as needed.
- `backups.cloud.provider: "http"`: generic HTTP or HTTPS PUT/POST upload endpoint. `%filename%` in the URL is replaced with the backup name. Custom `headers` are supported, for example Azure Blob SAS with `x-ms-blob-type: BlockBlob`.

## Configuration

`config.yml` controls the tab list, chat heads, skins, profile limits, and backups. Chat heads are off by default. Set `chat.player-heads: true` to prepend each sender's player head to their chat messages. The tab list address is `auto` by default, which uses the server's bind address and port, falling back to the machine's LAN address and then `localhost`. Set `tablist.server-ip` to a domain to override it. Header lines accept MiniMessage plus `%server-ip%`, `%players%`, `%max-players%`, and `%tps%`. Footer lines are shown below the player list and default to one blank line for spacing.

## Experimental Pumpkin port

An experimental port of c0ral for [Pumpkin](https://docs.pumpkinmc.org/) servers lives on the `pumpkin` branch. It is a native Rust plugin built against `pumpkin-plugin-api`, and it ships as a `.so` on Linux or a `.dll` on Windows. It carries the same commands and data files as the Paper version where the Pumpkin plugin API allows it.

## Versioning and updates

Versions use the scheme `year.release.patch-stageN`. For example, `2026.1.0-a2` is the second alpha of 2026.1, `2026.2.0-b2` is the second beta of 2026.2, and `2026.2.0-rc2` is the second release candidate of 2026.2. Older releases used short tags such as `2026.1a2`; c0ral still reads those tags when checking for updates.

c0ral checks the GitHub releases page in the background when the plugin starts and hourly after that. If a newer version is available, `/about` adds a clickable line that links to the release.

Admins with `c0ral.admin.update` can run `/c0ral update` to check GitHub fresh, download the latest release jar, verify its SHA-256 digest from the release asset, and install it. The old jar is kept as a `.backup` file. Restart the server to load the new jar; c0ral does not hot-reload itself. If the running jar cannot be replaced automatically, the verified jar is saved under `plugins/c0ral/update/`.

## Building

```bash
./gradlew build
```

The plugin jar is written to `build/libs/c0ral-2026.2.0-rc3.jar`.

Gradle finds Java 25 through `org.gradle.java.installations.paths` in `gradle.properties`. If Java 25 is installed somewhere else, update that path. If you remove the path, the foojay resolver will download Java 25 automatically.

## Dev server

The project uses [Run-Paper](https://github.com/jpenilla/run-task) to download Paper, build the plugin, install it, and start a test server:

```bash
./gradlew runServer
```

The server runs in `run/` and is configured for offline mode so you can join with any username. It also has RCON enabled on port `25575` with password `c0ral` for automated testing. Stop the server with `stop` in its console or Ctrl+C.
