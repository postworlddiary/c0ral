# c0ral agent notes

## What this project is

c0ral is a Paper **26.3** (Java 25) server plugin for Minecraft, tested on 26.4.1. It is an
Essentials/AdminToolbox-style toolkit with:

- role-based permissions (`roles.json` + `players.json`) with prefixes and name colors, managed in
  game with the `/role` dialog manager and PEX-style commands documented by `/role help` (`create|delete|info|setprefix|setcolor|setprefixcolor|addperm|removeperm|list`)
- visitor mode for new players (blue `[Visitor]` tag, adventure mode, no damage, block changes,
  containers, pickups, crafting, or item use, and movement blocked into chunks outside the
  already-generated area around them),
  with `/visitor list`, `/gate open|close` whitelist toggling, first-join welcome broadcasts, and staff join notices for `c0ral.visitor`. Controlled by `visitor-mode.enabled` / the `/c0ral setup` toggle; disabling promotes current visitors, restores their saved gamemode, and disables `/visitor` and `/gate`.
- chat renders as `[prefix] <username> message`; nicknames appear in chat, tab list, and name tags.
  Legacy color codes like `&4&l` work in regular chat, join messages, `/msg`, `/r`, `/mail`,
  nicknames, and role prefixes
- native player heads in chat (`chat.player-heads`, off by default) and offline-mode tab list
  (`tablist.player-heads`, on by default; online-mode clients already draw their own tab list head)
- `/seen` shows a player's role, visitor state, nickname, and join/last-seen times, plus for
  players with `c0ral.admin.spectate` their last logout location as a clickable teleport to admin mode
- `/name set|remove [player] [nickname]` manages your nickname, and `c0ral.name.admin` allows
  setting or removing other players' nicknames for moderation; legacy color codes work in nicknames
  and role prefixes
- private Essentials-style join message shown only to the joining player (`join-message` in
  `config.yml`, toggle in `/c0ral setup`) with `%player%`, `%online%`, `%max-players%`, `%mail%`
  placeholders, first-join lines, and unread-mail lines
- `/msg <player> <message>` (aliases `/tell`, `/whisper`, `/w`), `/r <message>` (alias `/reply`),
  and `/mail [read|clear|<player> <message>]` with mail stored in `mail.yml` and unread mail
  counted in the private join message; legacy color codes like `&4&l` and hex `&#RRGGBB` work in
  join message lines, `/msg`, `/r`, and `/mail`
- `/about` (c0ral version link, server uptime, plugin count, available update)
- `/c0ral` help pages with clickable page navigation; `/help <topic>` works in game and from the
  console, and `/c0ral help <page>` opens a specific page
- `/tps`, 2b2t-style tab list, nicknames, profiles with Paper Dialogs, offline-mode skin lookup,
  player-head chat messages, AFK (invincible while AFK, mobs cannot target, knock back, or push
  AFK players, entity cramming cannot clear AFK, auto AFK after 5 minutes of inactivity,
  5 second countdown for manual `/afk`; auto AFK is on by default after 5 minutes, uses the
  same entry/exit chat messages as manual `/afk`, and players can turn it off per player with
  `/afk auto [on|off]` stored as `auto-afk` in `players.json`; tab list shows one
  `[AFK]` label, refreshed every 5 minutes, that adds elapsed time in 5 minute steps like
  `[AFK 5m]`; timers in `config.yml` under `afk.auto-minutes` and `afk.countdown-seconds`)
- Discord bridge (`discord.*` in config, `/discord configure` 2-step dialog): bot mode (token +
  channel ID) or webhook mode (`discord.webhook-url`, posting only) with optional chat mirroring
  as embeds with skin-head icons, join/leave notices, server start/stop notices, one live edited
  online-players status message, `/list` and `/recent` Discord slash commands (bot mode only; `/recent`
  shows the last 3 join/leave events, most recent first),
  optional Discord-to-Minecraft chat as `[Discord] <username> message` (needs forward chat, bot
  mode, and Message Content Intent), `/discord disable|enable` per-player message privacy
  stored in `discord-hidden.yml`, and `/discord silence` for admins to temporarily disconnect and
  reconnect the bot with Discord notices; state and recent history live in `discord-state.yml`.
  Off by default; credentials stay in `config.yml`
- opt-in `/pvp` toggle (`on|off` still accepted) with harmless instant respawns that keep inventory, XP, and hunger; admin
  toggle `pvp.enabled` in config.yml and `/c0ral setup`. When the system is off, normal vanilla PvP applies
- veinminer: off by default (`veinminer.enabled`, max-blocks configurable, toggle in `/c0ral setup`);
  when enabled, breaking logs/stems/ores/ancient debris while sneaking breaks connected same-type
  blocks with tool durability applied per block
- locker: `/locker` (alias `/l`) toggles right-click container locking for containers you placed;
  locked containers are blocked for other players while the owner, trusted users (`/l allow|remove`),
  and staff with `c0ral.locker.admin` can open them. Stored in `locker.yml`
- admin tools: `/admin`, `/target`, `/spawn`, `/back`, `/forward`, `/reveal`, `/fullbright`,
  `/yell`, `/freeze`, `/unfreeze`, `/amnesia`, and `/stop warn <duration>`/`/stop cancel` for a
  warned shutdown
- moderation in `moderation.yml`: `/ban`/`/ipban` with combined durations (`1d1hr2m`, `5yr`) and
  `permanent`, `/unban` (alias `/pardon`), `/kick`, `/mute`/`/unmute`, `/warn` (30 day expiry by
  default or permanent), and `/history` with profile, disciplinary actions, last IP, aliases, and
  same-IP alts; bans show bold red screens on join and IP bans block new accounts on that IP.
  Banned join attempts alert staff with `c0ral.admin.alerts` in chat; `/dnd [on|off]` mutes staff
  system notifications for that player and is stored in `dnd.yml`
- backups: manual `/backup [create|list]`, and `/backup setup` dialog for automatic backups,
  schedule, retention (`backups.keep`: number to keep before older ones are auto-deleted, default 10,
  0 keeps all), restart behavior, warning times (`backups.auto.warnings.*`, default 30/15/5/1 minutes),
  contents, storage, and config-only cloud uploads (S3-compatible SigV4 or generic HTTP PUT/POST).
  Automatic backups are off by default; when enabled (and `backups.auto.restart` is true) they
  warn at configured times with a hat sound, announce `Restarting!` with a low chime, block joins
  for maintenance, back up, and restart the server
- `/c0ral setup`: 5-step Paper Dialog wizard for feature toggles (including visitor mode and
  private join message), tab list
  layout/messages, and profiles; after applying it sends a clickable chat link to open `/role manage`
  instead of launching the dialog automatically. Backup configuration lives in `/backup setup`.

## Scope

- Package: `postworlddiary.c0ral`
- Main class: `postworlddiary.c0ral.C0ralPlugin`
- Build: Gradle Kotlin DSL + Run-Paper; jar output `build/libs/c0ral-2026.3.3_1b.jar`
- API target: `io.papermc.paper:paper-api:26.3.build.277-stable` (api-version 26.3; also works on Paper 26.4.1)
- Paper only: keep all plugin code in the Paper plugin and do not add ports for other server software.

## Conventions

- The plugin is branded **c0ral**. Never use any other name anywhere in
  source, resources, commands, permissions, or docs.
- Versions use the scheme `year.release.patch` with an optional stage or post-release letter.
  Hyphenated stages such as `2026.2.0-rc2` and `2026.1.0-a2` sort before the final version. A bare
  letter suffix such as `2026.3.3b` sorts after `2026.3.3` and before `2026.3.4`, so update checks
  treat `b` releases as newer than the matching base version. Underscore revisions such as
  `2026.3.3_1b` sort after `2026.3.3b` and before `2026.3.4`, and `_2a` sorts after `_1b`.
  Older short tags such as `2026.1a2` are also accepted.
- Any in-game self-reference to `c0ral` must use `C0ralColors.BRAND` (`#FF8559`), never white.
- Permission nodes are `c0ral.*`; `RoleManager` is the source of truth for player permissions
  (operators and console always pass as a safety net).
- Data files live in `plugins/c0ral/`: `roles.json`, `players.json`, `nicknames.yml`,
  `profiles.yml`, `mail.yml`, `moderation.yml`, `chest-owners.yml`, `locker.yml`, `discord-hidden.yml`,
  `discord-state.yml`, `dnd.yml`, `config.yml`. `roles.json` is hand-edited and supports
  `//` / `/* */` comments.
- Cloud backup credentials belong only in `config.yml`; never expose or accept them through
  in-game commands.
- Source edits should stay minimal and consistent with the existing Adventure/Brigadier style.
- Player-facing text, help pages, `README.md`, `AGENTS.md`, and release notes use plain English.
  Avoid em dashes, marketing adjectives, and AI writing patterns (negative parallelism like
  "not just X, but Y", rule-of-three padding, hedged filler). Reword by meaning and keep commands,
  placeholders, and formatting intact.

## Build / test

```bash
./gradlew compileJava
./gradlew clean build
./gradlew runServer
```

Dev server: offline mode, RCON on `25575` with password `c0ral` (see `build.gradle.kts`).
The `run/` directory and generated backups are local-only and ignored.

## Repo / docs rules

- Docs and notes live under `--DOCUMENTS/` and are git-ignored. Do not commit READMEs, `.txt`
  files, `.bat` files, or docs.
- Releases: when a new version is published, archive older release assets and release notes under
  `--DOCUMENTS/archived-releases/` and delete the older GitHub releases and tags so only the newest
  version is listed.
- Commit messages are lowercase, short, and include a version tag, e.g.
  `added roles seen and visitor list commands (2026.3.0-rc1)`.
- Use the authenticated GitHub account (`postworlddiary`) when committing/pushing.
