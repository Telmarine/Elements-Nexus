# Elements: Nexus — v1 design notes

- Folder: TAC5-Studios/elements-nexus · Mod ID: elements_nexus
- Replaces: TAB + NeoEssentials


## STANDING RULE — keep it simple
- Every setting, switch, and toggle has a short, plain name that says exactly what it does (e.g. `homes`, `tpa_accept`, `join_message`).
- Every `#` comment is one short, direct sentence. No jargon, no side notes, no "note that…".
- If a setting needs more than one line to explain, every line follows the same rule: plain words, short sentences, easy to understand.

## REQUIRED: master control file
`config/elements_nexus/features.toml` (TOML so each switch can carry a comment explaining it) — one boolean per feature and per sub-feature, all in one place, so owners/admins/devs can curate exactly what runs.
- Disabled module = its commands, listeners, permission nodes, and data files are not registered/loaded at all (zero overhead), not just hidden.
- Granular: top-level module switch + sub-switches (e.g. `chat.enabled`, `chat.socialspy`, `chat.staffchat`; `discord.events.join_leave`, `discord.chat_bridge.to_discord`, `discord.chat_bridge.to_game`).
- Covers every item below: permissions, tablist (tags / sorting / header-footer), chat, homes, kits, afk, moderation (each action), staff teleports, rules, console_name, discord (link, role sync, each event, chat bridge both directions), migration importer.
- **Every subcommand / function gets its own switch** (not just per feature), so devs can keep a feature but drop individual pieces. Hierarchy: feature switch off = everything under it off; feature on = each child switch decides. Example:
```json  (structure shown compactly; the real file is TOML with a comment above every switch)
{
  "homes":      { "enabled": true, "home": true, "sethome": true, "delhome": true, "homes_list": true, "visit_others": false },
  "tpa":        { "enabled": false, "tpa": true, "tpa_here": true, "accept": true, "deny": true },
  "teleport":   { "enabled": true, "tp_player": true, "tp_coords": true },
  "spawn":      { "enabled": true, "spawn": false, "spawn_set": true },
  "back":       { "enabled": false },
  "messaging":  { "enabled": true, "msg": true, "reply": true, "ignore": true, "socialspy": true },
  "staffchat":  { "enabled": true },
  "afk":        { "enabled": true, "auto_detect": true, "afk_command": true, "afk_kick": false },
  "kits":       { "enabled": true, "kit": true, "kit_list": true, "kit_create": true, "kit_delete": true, "kit_give": true },
  "warps":      { "enabled": true, "warp": true, "warps_list": true, "warp_set": true, "warp_delete": true },
  "teleport_safety": { "enabled": true, "warmup": true, "combat_lock": true },
  "vanish":     { "enabled": true, "hide_everywhere": true },
  "help":       { "enabled": true },
  "sidepanel":  { "enabled": true, "player_toggle": true },
  "broadcast":  { "enabled": true, "chat": true, "screen": true },
  "announcements": { "enabled": true, "restart_warnings": true },
  "nicknames":  { "enabled": true, "self_nick": false, "nick_others": true },
  "rank_check": { "enabled": true },
  "temp_ranks": { "enabled": false },
  "rules":      { "enabled": true, "view": true, "edit": true },
  "moderation": { "enabled": true, "warn": true, "mute": true, "kick": true, "ban": true, "tempban": true, "freeze": true, "jail": true, "vanish": true, "inv": true, "inv_edit": true, "history": true },
  "ranks":      { "enabled": true, "permission_handler": true, "rank_set": true, "rank_info": true, "group_admin": true },
  "tablist":    { "enabled": true, "rank_tags": true, "nametags": true, "sorting": true, "header_footer": true, "afk_marker": true },
  "chat":       { "enabled": true, "format": true, "prefixes": true, "title_scrolls_hook": true },
  "console_name": { "enabled": true, "name": "Server" },
  "discord":    { "enabled": false, "link": true, "role_sync": true, "role_to_rank": false,
                  "events": { "start_stop": true, "crash": true, "join_leave": true, "rank_up": true, "moderation": true },
                  "chat_bridge": { "to_discord": true, "to_game": true, "staff_chat": true } },
  "migration":  { "enabled": true, "neoessentials": true, "ftb_ranks": true, "ftb_essentials": true, "luckperms": true, "tab": true, "vanilla": true }
}
```
- A disabled child's command node and permission node are not registered at all.
- Safe defaults on first run; file regenerated with missing keys added (never wiping existing values) on update.
- `/nexus reload` applies changes that don't need a restart; the file notes which switches need a restart.

## v1 scope
1. Ranks/permissions — groups, inheritance, priority, prefixes, nodes; registers as NeoForge PermissionAPI handler (other mods see ranks)
2. Tab list / nametags — rank tags + sorting built in; header/footer
3. Chat — format, prefixes, Title Scrolls {active_title} hook, msg/reply/ignore, socialspy, staff chat
4. Homes w/ per-rank limits
5. Kits (one-time that actually works)
6. AFK detection
7. Moderation — kick, warn, mute, tempban, freeze, jail, vanish, invsee/enderchest
8. Staff teleports — tp, tphere, tppos, jump
9. /rules
10. Custom console name — `enabled` boolean + `name` string in config

Not included — moved to separate project **project:monopoly**: economy, auction house, chest shops, NPC shops, holograms, web dashboard, resource packs, vault API

## Commands & permissions (lean: one root per feature, subcommands, no alias spam)
Node pattern: `nexus.<feature>.<action>` · `nexus.<feature>.*` wildcard · `-node` to deny.
Default: P = all players, S = staff (helper+), A = admin/owner.

| Feature | Command | Node | Default |
|---|---|---|---|
| Homes | /home [name] · /sethome [name] · /delhome <name> · /homes | nexus.home.use | P |
| | (limit) | nexus.home.limit.<n> | per rank |
| | /home <player>:<name> (visit others) | nexus.home.others | S |
| Teleport requests | /tpa <player> · /tpa here <player> · /tpa accept · /tpa deny | nexus.tpa.use | P |
| Staff teleport | /tp <player> [target] · /tp <x y z> | nexus.tp.use | S |
| Spawn | /spawn · /spawn set | nexus.spawn.use · .spawn.set | P · A |
| Back | /back | nexus.back.use | P |
| Messaging | /msg <player> <msg> · /r <msg> · /ignore <player> | nexus.msg.use | P |
| | /msg spy (socialspy toggle) | nexus.msg.spy | S |
| Staff chat | /sc <msg> (or /sc to toggle) | nexus.staffchat.use | S |
| AFK | /afk | nexus.afk.use | P |
| | (exempt from AFK kick) | nexus.afk.exempt | S |
| Kits | /kit [name] · /kit list | nexus.kit.use + nexus.kit.<name> | P |
| | /kit create <name> · /kit delete <name> · /kit give <name> <player> | nexus.kit.admin | A |
| Warps | /warp <name> · /warps | nexus.warp.use | P |
| | /warp set <name> · /warp delete <name> | nexus.warp.admin | S |
| Help | /help (lists only commands you can use) | nexus.help | P |
| Side panel | /sidepanel (toggle for yourself) | nexus.sidepanel.toggle | P |
| Broadcast | /broadcast <msg> (chat, console name style) | nexus.broadcast | S |
| | /broadcast screen <msg> [subtitle] (big text in the center of every player's screen) | nexus.broadcast | S |
| Nicknames | /nick <name> · /nick off | nexus.nick.self | off by default |
| | /nick <player> <name> | nexus.nick.others | S |
| Rules | /rules | nexus.rules.view | P |
| | /rules edit (add/remove/set line) | nexus.rules.admin | A |
| Moderation | /warn · /mute [time] · /unmute · /kick · /ban [time] · /unban | nexus.mod.<action> | S (ban: mod+) |
| | /freeze · /jail [time] · /unjail | nexus.mod.freeze · .jail | S |
| | /vanish | nexus.mod.vanish | S |
| | /inv <player> (inventory + ender chest tabs, view; edit with node) | nexus.mod.inv · .inv.edit | S · A |
| | /history <player> (warns/mutes/bans log) | nexus.mod.history | S |
| Ranks | /rank set <player> <rank> · /rank info <player> | nexus.rank.set · .rank.info | A · S |
| | /rank group create/delete/perm add/perm remove/prefix/inherit | nexus.rank.admin | A |
| | /rank check <player> <node> (yes/no + which rank gives it) | nexus.rank.check | S |
| Discord | /link · /unlink | nexus.discord.link | P |
| Admin | `/nexus reload` · `/nexus migrate [source] [preview]` (see Migration) | nexus.admin | A |

Notes:
- Gamemode, give, enchant etc. stay vanilla (OP) — not duplicated.
- Every command above sits behind its feature switch in features.toml.

## Discord integration
- Account link: /link in game → code → enter on Discord
- Rank → role sync, real time (optional role → rank direction)

### Event feed (each event: on/off + channel ID; no raw console mirroring)
| Event | Default channel |
|---|---|
| Server start / stop | staff |
| Crash / watchdog alert | staff |
| Player join / leave | public |
| Rank-up (vote promotion or staff-set) | public |
| Moderation actions (kick, warn, mute, tempban, ban, jail, freeze) | staff |
| In-game chat → Discord | chat channel |
| Discord → in-game chat | chat channel (shows as [Discord] Name: msg) |
| Staff chat ↔ Discord staff channel | staff |

Chat bridge rules: respects mutes both ways; strips @everyone/@here and role pings from in-game messages; Discord messages filtered through the same chat filter.

## Migration (multi-source, optional)
- `/nexus migrate` — auto-detects which supported admin/permission mods' data exists on the server and lists them; `/nexus migrate <source>` runs one. Only offered if that source's data is actually present.
- Planned sources (each needs its data format verified against the 1.21.1 version before building): NeoEssentials, FTB Ranks, FTB Essentials, LuckPerms (NeoForge; via its export file), TAB (groups.yml prefixes/sorting), vanilla (ops.json, banned-players/ips.json).
- Each importer maps what it can (ranks, user→rank, nodes, prefixes, homes, warps, spawn, kits, mutes/bans) and prints a report of anything it skipped.
- Dry-run first (`migrate <source> preview`), originals never modified, backup of current Nexus data taken before writing.

### NeoEssentials specifics
- /neoessentials/store/: permission_groups, permission_users, kits, kit_usages, warps, spawn, afk_data, back locations
- /config/neoessentials/: rules_data.json, chat formats
- Bans: vanilla banned-players.json / banned-ips.json (no conversion)
- Homes: NE's shared DataStore (JSON backend) → `/neoessentials/store/playerdata_homes.json` (same pattern as playerdata_back_locations.json). Older NE versions kept `config/neoessentials/playerdata/<uuid>/homes.json` — importer checks both.
- Mutes: same DataStore → `/neoessentials/store/mutes.json`, `mute_history.json`, `ip_mutes.json`, `ip_mute_history.json`.
- These files are only created on first write, so a server may not have them yet.
- NE can also run SQLite/MySQL/YAML backends — importer reads the JSON backend only in v1 (report anything else as skipped).

## Tab window customization (config/elements_nexus/tablist.toml)
All config files use TOML (supports comments), so every setting carries a plain-English note saying what it does, with the value to change right below it. Example:

```toml
# ============================================================
#  TAB WINDOW  —  what players see when they hold the Tab key
# ============================================================

[header]
# Lines shown ABOVE the player list. One entry = one line.
# Colors: &a, &6 ... or hex like &#FFD700
lines = [
  "&6✦ MY SERVER ✦",
  "&7Welcome, {player}!"
]

[player_entry]
# How EACH player's row looks in the list.
# Available: {rank} {player}
format = "{rank} &f{player}"

[sorting]
# Order of the player list, top to bottom.
# by_rank  = highest rank first (uses rank priority)
# by_name  = alphabetical
mode = "by_rank"

[footer]
# Lines shown BELOW the player list.
# {online} = number of players online
lines = [
  "&7Players online: &a{online}"
]

[refresh]
# How often the tab window updates, in seconds.
# Lower = more up-to-date, slightly more work for the server.
seconds = 5
```
- features.toml switches decide WHETHER each part runs; tablist.toml decides HOW it looks.

## Announcements (config/elements_nexus/announcements.toml)
- A list of messages posted in chat on a timer, in order or random.
- Settings: `interval_minutes`, `order` (`in_order` / `random`), `messages = [ ... ]`.

## Center-screen broadcasts
- `/broadcast screen <msg> [subtitle]` shows big text in the middle of every player's screen (Minecraft title + subtitle), plus a chat copy so nobody misses it.
- Settings in announcements.toml: `screen_fade_in`, `screen_stay`, `screen_fade_out` (seconds), `screen_sound` (sound played with it, empty = none).
- Announcement entries can pick where they show: `chat` or `screen`.
- Built for things like: "Server restarting in 5 minutes".

## Restart warnings
- A list of times before the daily restart, shown center-screen + chat. Example: 10, 5, 1 minutes.
- Settings in announcements.toml: `restart_time` (e.g. "00:00"), `restart_timezone`, `restart_warnings_minutes = [10, 5, 1]`, message text in messages.toml.
- Only posts warnings — it does not restart the server (the panel does that).

## Nicknames
- Shown in chat, tab list, nametag, side panel and Discord, with the real name on hover in chat.
- Player self-nick is off by default (node not given to anyone until an admin adds it).

## Mute coverage
- A muted player cannot: chat, use /msg or /r, send to Discord through the bridge, write on signs, or sign books.
- Staff chat is not blocked for staff who are muted only in public chat (setting: `mute_blocks_staffchat`, default off).

## V2 (later — test for conflicts first)
- Temporary ranks and permissions that expire on their own (`/rank set <player> <rank> 7d`). Switch exists in features.toml, default **off**.

## Teleport safety (homes, warps, spawn, tpa, back)
- Warm-up: teleport starts after a short wait. Default 3 seconds. Moving or taking damage cancels it.
- Combat lock: no player teleports for a set time after hitting or being hit by a player. Default 10 seconds.
- Staff with `nexus.teleport.bypass` skip both.
- Settings: `warmup_seconds`, `combat_lock_seconds` (0 = off).

## Vanish (hidden everywhere)
- A vanished staff member is hidden from: the world, tab list, `{online}` count, side panel, join/leave messages, and the Discord feed.
- Other staff with `nexus.mod.vanish.see` still see them, marked `[V]`.

## AFK marker
- AFK players show `[AFK]` before their name in the tab list.
- Switch: `afk.tab_marker`. Text set in tablist.toml.

## Nametags (section in tablist.toml)
```toml
[nametag]
# What shows above a player's head.
# Available: {rank} {player}
format = "{rank} {player}"
```

## Build & release basics
- Target: Minecraft 1.21.1 to 26.3 on NeoForge. 1.21.1 builds from `src/`; 1.21.3 and up from `versions/` (shared code in `versions/common`, per-version calls in the `v*` adapters picked at runtime, rename lists for 1.21.11 and 26.x). One jar each for 1.21.1, 1.21.3-10, 1.21.11, 26.1, 26.2 and 26.3.
- License: same custom license as Title Scrolls (free to use, credit Telmarine, no resale).
- Every feature has a short test checklist. All checks pass on a test server before release.

## Side panel (config/elements_nexus/sidepanel.toml)
- Shows: player name · rank · active chat title · balance (balance only with project:monopoly).
- Same commented-TOML style as tablist.toml: `[title]`, `[lines]` (order + format), `[refresh] seconds`.
- Player toggle: `/sidepanel` (on/off for yourself, remembered across logins) — node `nexus.sidepanel.toggle` (P). Server default on/off set in sidepanel.toml.

## Messages file (config/elements_nexus/messages.toml)
- Player-facing text in one file, grouped by command (`[homes]`, `[warps]`, `[teleport]`, `[tpa]`, `[kits]`, `[chat]`, `[nick]`, `[help]`, `[rules]`, `[pvp]`, `[phantoms]`, `[sidepanel]`, `[vanish]`, `[link]`, `[vote]`, `[live]`, `[mod]`, `[history]`, `[waystones]`, `[elytra]`, `[general]` for shared lines): errors, confirmations, moderation notices and kick/ban screens.
- Words in `{braces}` are filled in by Nexus. Server owners can reword, recolor or translate anything; `/nexus reload` applies it.
- A line missing from the file uses the built-in text, so older messages.toml files keep working without changes.
- Admin tools (`/rank`, `/holo`, `/nexus`, `/restartwarn`, the dragon commands) keep their text in the mod. Entity and block limit messages stay in limits.toml, AFK messages in afk.toml.

## Join / leave / first-join messages & MOTD (in messages.toml + motd section)
- `join`, `leave`, `first_join` (once per new player), each with its own switch; empty = off; `vanilla` keyword = keep Minecraft's default line.
- MOTD shown on login (multi-line, placeholders).
- MUST actually work — acceptance tests before release:
  1. Custom join/leave text replaces (not duplicates) the vanilla line.
  2. Empty value hides the message entirely (no literal "none"/blank line).
  3. first_join fires exactly once per new player, never again after relog/restart.
  4. Vanished staff produce no join/leave line.
  5. Changes apply after `/nexus reload` without restart.

## Rank-ups & vote integration
- `/rank set <player> <rank>` is the single entry point Votifier (or any mod/datapack) calls — works from console, offline players included.
- Optional per-rank `on_promote` command list in ranks config (rewards, announcements); `{player}` placeholder; runs at console level.
- Per-rank `announce` switch (`/rank group announce <rank> on|off`): off = no rank-up broadcast or Discord post for that rank (on_promote still runs).
- Rank-up event fires: announcement (messages.toml), tab/nametag refresh, Discord rank_up event, staff log entry.

## Staff action log (world/elements_nexus/staff_log.jsonl)
- One line per action: time, staff member (or console), action, target, reason, duration.
- Covers: warn, mute/unmute, kick, ban/unban, tempban, freeze, jail, vanish, inv edit, rank set, group/permission edits, kit create/delete, config reload.
- Feeds `/history <player>` and the Discord staff feed. Append-only; never edited by the mod. Optional size-based rollover (setting in features.toml).

## Deferred (decide later)
- Chat config — filter DONE: see chat_filter.toml (block list ~27 words, hide list 9 mild words, allow list, trick-catching). Chat format DONE: see chat.toml (format, private messages, staff chat, cooldown, mentions, links).
- Temp ranks — possible future feature update, only if decided.

## Data storage (same model as NeoEssentials, dev picks the backend)
- One shared data store, organized by key (ranks, users, homes, mutes, kits, warps, spawn, AFK, back locations, Discord links, staff log).
- All player data lives in the store too (not inside player save files), so staff can see and edit offline players.
- Writes are batched: changed entries are marked dirty and flushed on a timer and on shutdown.

### storage.toml
```toml
# Where Nexus saves its data.
# json   = plain files, lightest, best for most servers (default)
# yaml   = plain files, same as json but YAML format
# sqlite = one database file, good for big servers
# mysql  = external database, for networks sharing data between servers
backend = "json"

# Folder for json/yaml files and the sqlite file.
folder = "elements_nexus/store"

# Seconds between saving changed data to disk.
save_interval_seconds = 60

[mysql]
# Only used when backend = "mysql".
host = "localhost"
port = 3306
database = "elements_nexus"
username = "user"
password = "change_me"
```
- If the chosen backend fails to start, Nexus logs a clear error and stops the server start (never falls back to an empty store).
- `/nexus storage convert <backend>` copies all data from the current backend to another.
- Default and lightest: json. SQLite and MySQL drivers are not bundled (since 1.0.2); they load from `elements_nexus/drivers` only when selected.

## Placeholders (only these — no extras)
| Surface | Shows |
|---|---|
| Side panel (scoreboard sidebar) | player name · rank · active chat title · balance (balance only when project:monopoly is installed) |
| Tab list | every online player listed as rank · player name; online player count in the tab footer (bottom of the tab window) |
| Discord (chat bridge + event feed) | rank · chat title · player name |

Placeholder keys: `{player}` `{rank}` `{title}` `{balance}` `{online}`. `{online}` = the online player count (a number, e.g. `12`), used in the tab footer. Each surface has its own switch in features.toml.

## Running alongside other mods (overlap guard)
- On startup, Nexus checks for mods that do the same jobs: NeoEssentials, TAB, LuckPerms, FTB Ranks, FTB Essentials.
- For each one found, it turns off its own matching features and logs a clear warning, e.g. "TAB found — Nexus tab list turned off."
  - Permission mods found → Nexus permission handler off.
  - TAB found → tab list, nametags, sorting off.
  - Essentials mods found → overlapping commands (homes, msg, kits, etc.) off.
- Any of these can be forced back on in features.toml: `force_on = ["tablist", "homes"]`.
- This lets Nexus be tested on a live server before the old mods are removed.

## Independence & interoperability (REQUIRED)
- Elements: Nexus and project:monopoly must each run fully on their own AND together. Neither lists the other as a required dependency.
- neoforge.mods.toml: the other mod is declared `type = "optional"` only (load ordering hint), never `required`.
- Integration is soft: detected at runtime with `ModList.get().isLoaded("project_monopoly" / "elements_nexus")`; integration classes are only touched when the other mod is present (no hard class references in shared code paths), so a missing mod can never crash startup.
- Permissions go through NeoForge's PermissionAPI nodes — Monopoly works with Nexus as the permission handler, with any other handler, or with plain vanilla OP levels.
- Planned touch-points when both are installed (each behind its own switch in features.toml, default on):
  - Balance placeholder from Monopoly usable in Nexus chat / tab list
  - Nexus rank available to Monopoly (e.g. rank-based shop limits)
  - Discord event feed (Nexus) can post Monopoly events (auction sold, etc.)
- Each mod ships with its own config, data, and commands; removing one never breaks the other's saved data.

## Waystone rules — exempt waystone types (1.0.1)
- Problem: the `to` / `from` rules block every Waystones teleport in a dimension, including warp plates. A server can't lock a dimension down and still offer a fixed, staff-built route in and out of it.
- New setting in waystones.toml, default empty:
  ```
  # Waystone types the teleport rules (to / from) never block.
  # The teleport is let through only when BOTH ends are one of these types.
  # Example: ["waystones:warp_plate"]
  allow_types = []
  ```
- Check: in the WaystoneTeleportEvent.Pre handler, before applying `to` / `from`, read the context's target waystone and from-waystone (`getTargetWaystone()`, `getFromWaystone()`) and their waystone type. If both types are in `allow_types`, skip the rules.
- Warp stones, scrolls and the inventory button have no from-waystone, so they stay blocked by `from`.
- `place` and `activate` are not affected: players still can't place or activate waystones (warp plates included) in a denied dimension. Staff build the plates with `nexus.waystones.bypass`.
- Read through the same reflection path as the rest of WaystoneRules. If the type can't be read, apply the rules as normal and log one warning.
- Example (resource worlds): deny = `place,activate,to,from` in each resource dimension, `allow_types = ["waystones:warp_plate"]`. A spawn hub with one warp plate per world, each paired with a plate in that world, gives one-way routing: hub → world, world → hub. Nothing else gets in or out.

## 1.0.2
### Discord status channel
- A channel name shows the player count: `online` = "🟢 Players: {online}/{max}", `offline` = "🔴 Server Offline" (set when the server stops). discord.toml: `[channels] status` (empty = off) + `[status] online / offline / update_minutes`. Switch `status_channel` under `[discord]` in features.toml.
- Discord allows 2 renames per channel per 10 minutes. Default `update_minutes = 10` (5-60) keeps one rename spare so the offline name gets through. Renames run on their own thread, only when the name changed; a 429 waits Discord's `retry_after`.
- Vanished staff aren't counted. Best as a locked voice channel (text channel names lose spaces/capitals). Bot needs Manage Channels.

### Clickable links in all Nexus text
- `Text.color` makes `https://...` clickable (underlined, hover shows the address) and `[Text](https://...)` shows only "Text". Works inside colors and gradients.
- Player-written text (chat words, nicknames, filter alerts) uses `Text.colorNoLinks`, so chat.toml `[links]` still decides for players. Discord → game chat follows the same `[links]` rules.

### /vote (vote.toml)
- `[vote] header`, `lines` (one per site, links clickable), `footer`. Reloaded by `/nexus reload`. Switch `[vote]` in features.toml, node `nexus.vote` (P).

### Show items in chat
- `[item]` / `[i]` in a public chat message → the main-hand item (rarity color, full tooltip on hover, " x{count}" when more than one). Discord gets the plain name.
- Shift + right-click an item in your own inventory → "{rank} {player} is showing off {item}" to everyone (ignore lists respected). The normal shift-click move is skipped and the server resends the slots. Muted/jailed/vanished players can't; cooldown `inventory_cooldown_seconds` (staff skip it). `any_container = false` keeps it to the player inventory (some mods use shift + right-click in their screens).
- chat.toml `[item_display]`: keywords, max_per_message (default 1), count, inventory_click, any_container, show_format, inventory_cooldown_seconds. Switch `item_display` under `[chat]`, node `nexus.chat.item` (P). Mixin: AbstractContainerMenu.clicked (QUICK_MOVE, button 1).

### No-elytra worlds (1.0.2)
- `teleport.toml` `[elytra]` list `no_elytra_worlds` (e.g. `["myserver:spawn"]`); switch features.toml `[elytra]` `enabled` + `no_elytra_worlds` (both default true; empty list = nothing blocked).
- `NoElytra.onPlayerTick` (PlayerTickEvent.Post): a gliding ServerPlayer in a listed world gets `stopFallFlying()` plus an action-bar line. The elytra stays equipped. `nexus.teleport.bypass` skips it.

### Ender Dragon auto respawn (1.0.2)
- `dragon.toml` `[respawn]`: `minutes` (default 30, 1–10080), `message` (& colors, empty = none); switch features.toml `[dragon]` `enabled` + `auto_respawn`.
- `DragonRespawn.tick` (once a second from ServerTickEvent.Post): reads `EndDragonFight.saveData()`. Dragon dead and no timer -> timer = now + minutes, saved to `<storage folder>/dragon_respawn.txt` (survives restarts). Dragon alive -> timer cleared.
- When due and a player is in The End with the portal chunk loaded: places End Crystals (no base) on the 4 portal spots that lack one (`exitPortalLocation.above(1).relative(dir, 2)`), calls `fight.tryRespawn()`, broadcasts `message`. Vanilla then runs the respawn animation (pillars, crystals, new gateway).
- Dragon egg on repeat kills is not in code: servers can add it to the `minecraft:entities/ender_dragon` loot table (the killing blow runs LivingEntity.die, so the table rolls).

### Storage drivers not bundled (1.0.2)
- Only snakeyaml is jar-in-jar now; sqlite-jdbc and mariadb-java-client removed from build.gradle / gradle.properties.
- `storage/Drivers.java`: looks for the driver class on the classpath first (another mod may bundle it), then in jars in `<server>/elements_nexus/drivers` (one URLClassLoader, kept open). Missing → SQLException naming the jar and folder; Storage.start then stops the server start.
- storage.toml backend comment lists the driver jars.

## 1.0.4

### Full `/nexus reload`
- `/nexus reload` reloads everything in Nexus except the on/off switches in `features.toml`. Switches still need a restart. Vanilla `/reload` is not touched and stays datapacks only.
- Config files: every file in `config/elements_nexus/` is re-read (tablist, teleport, afk, moderation, nicknames, commands, broadcast, sidepanel, discord, toggles, waystones, dragon, vote, limits, chat, chat_filter, rules, help, announcements, messages). Settings that only take effect at startup today must be applied live.
- Store files: every file in the storage folder is re-read (holograms, kits, warps, spawn, ranks, users, homes, back, kit usage, pvp, phantoms, Discord links, side panel, settings).
  - Before reading, Nexus saves any unsaved in-game changes, but only to store files that weren't edited on disk since its last save. A file edited by hand is read as it is on disk.
  - Holograms: all `nexus_hologram` text displays are despawned and respawned from the file, so added, changed or removed holograms show without a restart.
  - Ranks: permissions, colors and prefixes re-apply to online players (tab list, nametags, side panel) right away.
  - Kits, warps and spawn: new and changed entries are usable straight away.
  - sqlite/mysql: the cache is dropped and read again from the database.
- Restart only: `features.toml` switches and the `storage.toml` backend type. When one of these changed, the reload reply says a restart is needed for it.
- Reply: lists what was reloaded and any file that failed to load. A file that fails keeps its last good settings and is named in the reply and the log.
- The Discord bot reconnects only when the token or channels changed.

### Configurable dragon respawn
- Goal: the auto respawn works on any server and End layout (vanilla, custom End generators, moved or rebuilt exit portals) without a rebuild. Every value below lives in `dragon.toml` and applies with `/nexus reload`.
- Background: vanilla only starts a respawn when there is an End Crystal inside each of the 4 blocks at `portalLocation.above(1).relative(direction, 2)`. 1.0.2 places crystals at exactly those spots. When the saved `portalLocation` doesn't match the real portal (wrong height after a custom End or a rebuilt portal), the crystals float in the air and the respawn never starts.
- `[portal]`
  - `mode` = `"auto"` (default) | `"vanilla"` | `"fixed"`.
    - `auto`: finds the real exit portal by scanning the 0,0 column for the bedrock portal frame (exit portal blocks / bedrock ring), within `search_radius`.
    - `vanilla`: uses the dragon fight's saved portal location (1.0.2 behaviour).
    - `fixed`: uses `x`, `y`, `z` below.
  - `x`, `y`, `z`: portal centre for `fixed` mode, at the height of the outer bedrock ring.
  - `search_radius` (default 16), `search_min_y` / `search_max_y` (default -64 / 320, kept inside the world's limits). Auto takes the nearest stack of 3+ bedrock to the dragon fight's centre; the bottom of the stack is the floor, one above it is the ring height.
- `[crystals]`
  - `placement` = `"bedrock"` (default) | `"offset"` | `"list"`.
    - `bedrock`: one crystal on top of the outermost open bedrock block (2-6 out, ring height ±1) on each of the 4 sides of the portal (the spot players use by hand). Air or crystal fire above counts as open.
    - `offset`: `distance` (default 3 from the portal centre) and `height` (default 1, blocks above the outer bedrock ring) on each of the 4 sides.
    - `list`: exact positions, e.g. `positions = ["3 65 0", "-3 65 0", "0 65 3", "0 65 -3"]`.
  - `remove_misplaced` (default true): crystals within `cleanup_radius` (default 8) of the portal that are not on a configured spot are removed before placing new ones.
  - `place_missing_only` (default true): spots that already hold a crystal are left alone.
  - `show_bottom` (default false): crystal base plate shown or hidden.
- Starting the respawn
  - Nexus starts it with the crystals it placed (mixin invoker on `EndDragonFight#respawnDragon(List<EndCrystal>)`), so it no longer depends on vanilla's saved portal location.
  - `[respawn] fix_portal_location` (default true): when `auto` found the portal somewhere other than the saved location, write the found location into the dragon fight data so vanilla and hand-placed respawns line up too.
- Checks and messages
  - `[respawn] require_player_radius` (default 128): a player must be within this many blocks of the portal.
  - `[respawn] retry_seconds` (default 60): if the respawn hasn't started within this time after placing crystals, try again; after `max_retries` (default 3) log a warning, alert staff with `failed_message` (in game to staff-chat holders, and the Discord staff channel when the bot is running) and start the timer again.
  - `/nexus dragon status`: timer, saved and used portal position, crystal spots and whether each holds a crystal. Switch: `[dragon] commands`.
  - `/nexus dragon respawn` (staff): place crystals and start the respawn now.
  - `/nexus dragon spots`: shows the crystal spots with particles for 10 seconds, for checking the config.
- Defaults match a normal vanilla End, so servers that never touch `dragon.toml` see no change other than the fix.

### Holograms by coordinates
- `/holo move <id> <x> <y> <z> [world]`: moves a hologram (y is the bottom line). Switch `[holograms] move`.
- `/holo createat <id> <world> <x> <y> <z> <text>`: makes a hologram. Switch `[holograms] create_at`.
- Both work from the console (`/holo create` and `movehere` still need a player).

### Small fixes
- `/rank group perm` value-node examples are generic (`othermod.max_claims=200`) instead of naming one mod.

## Short node names
- `/rank group perm add` with a node no mod registers, when exactly one registered node ends with it (e.g. a mod that registers its nodes with its mod id first), is refused with "Did you mean <full node>?", keeping any `=value`. Wildcards and `-` (deny) entries are not checked.

## Go-live announcements
- Announces a creator's stream in game (clickable link) and in a public Discord go-live channel. Only registered creators are ever announced.
- Creators: one file per creator in `config/elements_nexus/creators/<name>.toml` with `player`, `links` (list, e.g. `"twitch.tv/name"`, `"youtube.com/@name"`) and `enabled`. Files can be made or edited by hand, then `/nexus reload`; they're also read at server start.
- Staff commands (node `nexus.live.admin`, staff): `/live creator add <player> <link>` (makes the file, or adds the link to an existing one), `/live creator remove <player>` (deletes the file), `/live creator list`. Creators manage their own links with `/live link`, `/live link add <link>` and `/live link remove <link>`.
- Two ways a stream gets announced:
  - `/live`: a registered creator announces their own stream while on the server. Node `nexus.live.use` (everyone; only registered creators get through).
  - Stream alert feed: a stream alert bot posts every stream to a hidden channel (`[channels] live`). Nexus announces a post only when it names one of a creator's links (creator enabled), contains one of `[live] keywords` (empty = no word check; e.g. `["YourServer"]` with the stream title in the bot's post), and, with `require_online` (default true), that creator is on the server. Posts from bots and webhooks are read in this channel.
- `[live] cooldown_minutes` (default 30): the same creator isn't announced again within this time, from either source.
- discord.toml: `[channels] live` (feed, empty = only /live) and `go_live` (public channel, empty = in game only); `[format] live_to_game` (default `&d&l[LIVE] &f{player} is live! &7{message} &d{link}`) and `live_to_discord` (default `:red_circle: **{player}** is live! {message}` + new line + `{link}`). `{message}` = the alert's text or embed title with pings, emoji, links and markdown taken out (empty for /live).
- Switch `live_alerts` under `[discord]` in features.toml (off by default). For the feed the bot needs read access to the feed channel and "Message Content Intent"; for go_live it needs send access.

## Web editor

`/nexus editor` (node `nexus.editor`, OP 4 by default) opens a session in the web editor. Switch: features.toml `[editor] enabled`; settings in `editor.toml`.

- **Flow:** Nexus packs the ranks, the players who have a rank (plus everyone online) and every registered permission node, encrypts them (AES-GCM, new key per session) and uploads them to the relay. The owner gets a clickable link; the key is in the link's `#` part, so the relay never sees readable data. The page decrypts, the owner edits, and Save sends the changes back encrypted, once. Nexus checks the relay every few seconds (`check_seconds`) and applies the Save as soon as it arrives.
- **Links:** work once, lock to the first device that opens them, close after Save and expire after `session_minutes` (15). One session at a time; `/nexus editor` again replaces the open one, `/nexus editor close` ends it. The relay allows one new session per minute per server.
- **Layout:** player ranks form a ladder and each inherits the rank below; staff ranks never inherit. Staff ranks have an access tier: staff (moderation and staff-assist nodes), OP 3 (admin nodes) or OP 4 (everything).
- **Node tiers:** Nexus nodes use their own defaults (player, staff, OP 3, OP 4). Other mods' nodes: allowed by default = player; otherwise guessed from the node name (admin/reload/config... = OP 3, mod/bypass/kick... = staff). Mods listed in `editor.toml [locked_mods]` are OP 3 or OP 4 only. Nexus refuses any grant above a rank's tier when a Save is applied, whatever the page sent.
- **First use:** the ranks are moved to this layout once. Every node each rank decides is checked before and after, and any difference is written into the rank, so nobody gains or loses anything. A backup is always taken first (`world/elements_nexus/editor_backups/`).
- **Saving:** only what was changed on the page is applied, on top of the ranks as they are now. A node changed in game while the page was open keeps the in-game value and is listed in the result. Wildcards and nodes no mod registers stay in the rank untouched. Each Save goes to the staff log and the Discord staff channel.
- **Backups:** features.toml `[editor] backups` (off by default) keeps a copy of the ranks before each Save; `backups_kept` (5) sets how many.
- **Addresses:** the page and relay addresses are written in the code (CurseForge policy); `editor.toml` has no address settings.
- **No relay:** if the relay can't be reached, `/nexus editor` says so; the `/rank` commands keep working.

## Block limits

Per-chunk limits on laggy blocks players place. Switch: features.toml `[block_limits] enabled` (off by default); numbers in limits.toml `[blocks]`, -1 = no limit.

- Built in: hoppers (32), observers (32), pistons and sticky pistons (32), comparators (64), repeaters (64), droppers and dispensers (32), redstone lamps (64), furnaces, blast furnaces and smokers (32), beacons (4), spawners (4).
- `custom`: any block id or block tag, e.g. `["create:mechanical_drill=16", "#minecraft:shulker_boxes=32"]`.
- Only new placements are refused (action bar message, limits.toml `[messages] blocks`); nothing already placed is removed.
- `nexus.limits.bypass` (staff) ignores the limits.
- Turns itself off when Elements: Claims is installed (overlap guard), since Claims has the same limits.

## Team tag hover

Hovering `{team}` in chat (public chat, team chat and ally chat) shows the team's details. chat.toml `[teams] hover` sets the lines; placeholders `{name} {tag} {leader} {members} {online} {allies} {level} {score}`. A line is left out when the team mod doesn't give one of its values (Elements: Teams gives all of them; FTB Teams name, leader and members; Argonauts name and members). Empty list = no hover. Servers whose chat.toml has no `hover` key get the default lines.

## CurseForge code and file safety policy (built)

Reason: CurseForge changed its Code and File Safety Policy (15 Dec 2026). Every network address a mod contacts must be written in the mod's code; addresses loaded at runtime from an outside file are not allowed. The web editor's `relay_url` and `page_url` in `editor.toml` let the address be changed from the config, which breaks that rule.

- Remove `relay_url` and `page_url` from `editor.toml`. The relay (`https://nexus-editor-relay.tempest-a2e.workers.dev`) and page (`https://tac5-studios.github.io/nexus-editor/`) addresses are written in the code only.
- The `relay=` parameter added to the page link for custom relays is removed.
- Old configs that still have the two keys: NeoForge drops the unknown keys from the file on load.
- The Discord bot (`discord.com` API and gateway) is already written in the code — no change.
- CF description: state plainly that, once a bot token and chat channel are set, game chat is sent to that Discord channel (the policy wants chat sharing explained in the description and off by default; it already is off until set up).
- Applies to the 1.21.1 src and versions/common (every version jar).

## Rank tags designed in Title Scrolls (built)

Servers that run Nexus and Codex: Title Scrolls can design rank tags in the Title Scrolls designer (plate, colours, icons). Nexus keeps the ranks, permissions and prefixes; Title Scrolls draws the tags.

- When Title Scrolls is installed and has a design for a rank, Nexus leaves that rank's prefix off the nametag; Title Scrolls draws the rank tag there instead. Ranks without a design keep Nexus's prefix.
- Chat: the prefix for a designed rank is the Title Scrolls rank tag text (colours and icons).
- Tab list and side panel: unchanged; `{title}` there shows the title without its icons.
- Nametag: the designed rank's `{rank}` and the text after it up to the next placeholder are left out; their colour codes stay so the name keeps its colour.
- Title Scrolls reads each player's rank from Nexus, and Nexus reads the rank designs from Title Scrolls, by reflection, so neither needs the other.
- Nexus adds `chat.TitleHook.handsOverRankTags()` (static, returns true while the switch below is on); Title Scrolls only draws rank tags when it returns true.
- Nexus reads `com.tac5studios.codextitlescrolls.api.TitleScrollsApi`: `hasRankDesign(rank)` and `rankTag(rank)` for the rank tag, and `chatTitle(player)` for `{title}` in chat, so title icons show in chat (the plain `display` text would show ":name:").
- Switch: features.toml `[tablist] title_scrolls_rank_tags` (on by default).
- Applies to the 1.21.1 src and versions/common (every version jar).
