# c0ral — agent notes

## What this project is

c0ral is a Paper **26.3** (Java 25) server plugin for Minecraft. It is a lightweight
Essentials/AdminToolbox-style toolkit with:

- role-based permissions (`roles.json` + `players.json`) with prefixes and name colors, managed in
  game with `/role` and `/role list`
- visitor mode for new players (blue `[Visitor]` tag, adventure mode, heavy interaction/blocking),
  with `/visitor list` and staff join notices
- chat renders as `[prefix] <username> message`; nicknames appear in chat, tab list, and name tags
- `/seen` shows a player's role, visitor state, nickname, and join/last-seen times
- `/about` (c0ral version link, server uptime, plugin count, available update)
- `/tps`, 2b2t-style tab list, nicknames, profiles with Paper Dialogs, offline-mode skin lookup,
  player-head chat messages, AFK
- admin tools: `/admin`, `/target`, `/spawn`, `/back`, `/forward`, `/reveal`, `/fullbright`,
  `/yell`, `/freeze`, `/unfreeze`, `/amnesia`
- backups: manual `/backup [create|list]`, configurable automatic zips of worlds/plugins/server
  files, retention, and config-only cloud uploads (S3-compatible SigV4 or generic HTTP PUT/POST)

## Scope

- Package: `postworlddiary.c0ral`
- Main class: `postworlddiary.c0ral.C0ralPlugin`
- Build: Gradle Kotlin DSL + Run-Paper; jar output `build/libs/c0ral-2026.2.0-rc3.jar`
- API target: `io.papermc.paper:paper-api:26.3.build.277-stable` (dev server runs Paper 26.3 build 277)

## Conventions

- The plugin is branded **c0ral**. Never use any other name anywhere in
  source, resources, commands, permissions, or docs.
- Versions use the scheme `year.release.patch-stageN`. For example, `2026.1.0-a2` is
  the second alpha of 2026.1, `2026.2.0-b2` is the second beta of 2026.2, and `2026.2.0-rc2`
  is the second release candidate of 2026.2. The Pumpkin port uses the same string in
  `Cargo.toml`. The update check also accepts older short tags such as `2026.1a2`.
- Any in-game self-reference to `c0ral` must use `C0ralColors.BRAND` (`#FF8559`), never white.
- Permission nodes are `c0ral.*`; `RoleManager` is the source of truth for player permissions
  (operators and console always pass as a safety net).
- Data files live in `plugins/c0ral/`: `roles.json`, `players.json`, `nicknames.yml`,
  `profiles.yml`, `config.yml`. `roles.json` is hand-edited and supports `//` / `/* */` comments.
- Cloud backup credentials belong only in `config.yml`; never expose or accept them through
  in-game commands.
- Source edits should stay minimal and consistent with the existing Adventure/Brigadier style.

## Build / test

```bash
./gradlew compileJava
./gradlew clean build
./gradlew runServer
```

Dev server: offline mode, RCON on `25575` with password `c0ral` (see `build.gradle.kts`).
The `run/` directory and generated backups are local-only and ignored.

## Pumpkin branch

- The `pumpkin` branch holds the experimental Rust port at the repository root, with no Paper
  source files. It is developed in the `--DOCUMENTS/pumpkin-wt` worktree.
- The crate is `c0ral-pumpkin` (version `2026.2.0-rc3`) and builds against
  `pumpkin-plugin-api = "0.3.0"`. It is a native WIT plugin loaded from `plugins/` as a `.so` on
  Linux or a `.dll` on Windows.
- Modules live in `src/`: `lib.rs` (entry, command tree, schedulers), `commands.rs`, `listeners.rs`,
  `roles.rs`, `state.rs`, `config.rs`, `display.rs`, `text.rs`, `profile.rs`, `admin.rs`,
  `backup.rs`, `monitor.rs`, `help.rs`, `update.rs`, and `util.rs`. Keep new code in the matching
  module.
- Build from WSL/Linux with `cargo build --release` (for example with
  `CARGO_TARGET_DIR=/home/aether/c0ral-target`). The output is `libc0ral_pumpkin.so` (or `.dll` on
  Windows).
- Tested against Pumpkin `0.3.0+26.4-26.70`. Known API limits: no chat head/player-head chat
  objects, no offline skin lookup, profile setup uses text subcommands instead of Paper Dialogs,
  chest monitoring alerts on the first item-taking click because the API does not expose a live
  container inventory, and `/c0ral update` stages the download in `plugins/updates/` for a manual
  restart.
- The release asset is marked experimental, for example
  `c0ral-pumpkin-2026.2.0-rc3-experimental.so`.
- The repository, release notes, README, and branch must never mention the old experimental
  port; the only supported branches are `main` (Paper) and `pumpkin` (Rust).

## Repo / docs rules

- Docs and notes live under `--DOCUMENTS/` and are git-ignored. Do not commit READMEs, `.txt`
  files, `.bat` files, or docs.
- Releases: when a new version is published, archive older release assets and release notes under
  `--DOCUMENTS/archived-releases/` and delete the older GitHub releases and tags so only the newest
  version is listed.
- Commit messages are lowercase, short, and include a version tag, e.g.
  `added roles seen and visitor list commands (2026.2.0-rc3)`.
- Use the authenticated GitHub account (`postworlddiary`) when committing/pushing.
