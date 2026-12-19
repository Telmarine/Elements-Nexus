# Elements: Nexus

![Minecraft](https://img.shields.io/badge/Minecraft-1.21.1--26.3-62B47A?style=for-the-badge) ![NeoForge](https://img.shields.io/badge/NeoForge-21.1.x--26.3.x-E68A2E?style=for-the-badge) ![Side](https://img.shields.io/badge/Side-Server-5865F2?style=for-the-badge) ![Type](https://img.shields.io/badge/Type-Server%20Essentials-8A2BE2?style=for-the-badge) [![Source](https://img.shields.io/badge/Source-GitHub-181717?style=for-the-badge&logo=github)](https://github.com/TAC5-Studios/Elements-Nexus)

Elements: Nexus is a Server-side essentials all-in-one mod. Nexus covers ranks, the tab list, chat, homes, kits, moderation and more. It fixes a lot of issues that, in my opinion, had either never been addressed or updated, despite their options being available in the config files.
In this mod, I have added a Master Control File. Every feature and subcommand has its own on/off switch in `config/elements_nexus/features.toml`. A feature that is switched off doesn't load at all.

## Versions

Every jar has the same features, configs and commands. Grab the one for your Minecraft version.

| Minecraft | Jar |
| --- | --- |
| 1.21.1 | `elements_nexus-<version>.jar` |
| 1.21.3 - 1.21.10 | `elements_nexus-<version>-1.21.3-10.jar` |
| 1.21.11 | `elements_nexus-<version>-1.21.11.jar` |
| 26.1.x | `elements_nexus-<version>-26.1.jar` |
| 26.2.x | `elements_nexus-<version>-26.2.jar` |
| 26.3.x | `elements_nexus-<version>-26.3.jar` |

1.21.2 isn't supported (NeoForge only had beta builds for it).

## Features

- **Ranks & permissions:** groups, inheritance, prefixes and `nexus.*` nodes. Nexus registers as the NeoForge permission handler, so other mods see your ranks. Ranks can also hand number values to other mods (`node=value`, e.g. claim limits). Rank-ups can run commands on promotion.
- **Web editor:** `/nexus editor` (owner only) gives a one-time link to a page where ranks, permissions and players are edited in the browser. Every installed mod's permissions are listed under that mod, so nothing is typed by hand. Player ranks inherit up the ladder; staff ranks never inherit and have an access tier (staff, OP 3, OP 4) that decides which nodes they can be given. Save applies the changes right away. Sessions are encrypted before they leave the server and the key only lives in the link. Rank backups before each Save are optional (off by default).
- **Tab list:** rank tags, nametags, sorting, a header and footer, and an AFK marker.
- **Side panel:** shows name, rank, balance (from an economy mod that works through Elements: Vault, such as Elements: Economy, or from auto-detected coin mods; one currency per line, with its colors and layout set in sidepanel.toml) and claim location (Elements: Claims / OPAC / FTB Chunks), with custom styles per claim or dimension. The name follows the rank color, or the title color when one is on.
- **Chat:** format, filter, mentions and links, plus `/msg`, `/r`, `/ignore`, social spy and staff chat. A Title Scrolls `{title}` hook is included (with the title's icons), and chat can use the title's color.
- **Title Scrolls rank tags:** with Title Scrolls installed, rank tags can be designed in its designer. A designed rank shows that tag on nametags and in chat instead of the Nexus prefix; ranks without a design keep the prefix. Switch: features.toml `[tablist] title_scrolls_rank_tags`.
- **Teams:** with Elements: Teams, FTB Teams (party teams) or Argonauts (guilds) installed, `{team}` shows the player's team in chat, the tab list, nametags and the side panel. Elements: Teams' team and ally chat use Nexus's chat style and never go to Discord. Hovering the team tag in chat shows the team's name, leader, members (and how many are online) and allies; the lines are set with `hover` under `[teams]`. Formats are under `[teams]` in chat.toml.
- **Show items in chat:** type `[item]` to show the item in your hand, or shift + right-click an item in your inventory to show it off. Hover it in chat to see the full tooltip.
- **Travel:** homes with per-rank limits, warps, spawn, back, teleport requests and staff teleports, with warmup and a combat lock. Homes can be blocked in chosen worlds (e.g. resource worlds), and elytra gliding can be stopped in chosen worlds (e.g. spawn).
- **World:** the Ender Dragon respawns on its own a set time after it dies (vanilla respawn). Where the exit portal is and where the End Crystals go can be set in `dragon.toml`, so it fits custom End layouts.
- **Waystone rules:** per-dimension control over placing, activating and teleporting with waystones (Waystones and similar mods). Chosen types, like warp plates, can be let through.
- **Entity limits:** per-chunk caps for pets, passive mobs, monsters and villagers (breeding, spawn eggs and spawners stop at the cap), and for placed armor stands, item frames, paintings, minecarts, boats and any entity or tag you add. Off by default; numbers in `limits.toml`. Turns itself off when Elements: Claims is installed, since Claims has the same limits.
- **Block limits:** per-chunk caps for hoppers, observers, pistons, comparators, repeaters, droppers and dispensers, redstone lamps, furnaces, beacons, spawners and any block or tag you add. Only new placements are refused. Off by default; numbers in `limits.toml`. Turns itself off when Elements: Claims is installed.
- **Kits:** one-time and cooldown kits.
- **AFK:** automatic AFK detection.
- **Player toggles:** `/pvp` lets players opt out of PvP (only damage is blocked, so riding and other right-clicks still work), with a server-wide switch for staff. `/phantoms` turns phantom spawning on or off per player.
- **Moderation:** warn, mute, kick, ban, tempban, IP ban, freeze and jail, plus inventory view/edit, history and a rolling staff log. Vanish hides staff everywhere.
- **Messages:** nicknames, `/rules`, `/vote`, `/help` (lists only the commands a player can use), `/broadcast`, announcements, `/restartwarn`, and join, leave, first-join and MOTD messages. The text players see from commands (homes, teleports, kits, chat, moderation and more) can be reworded in `messages.toml`. Links in any of them are clickable (`https://...` or `[Text](https://...)`).
- **Holograms:** vanilla text displays with lines, animation, scale and facing options. They can be made and moved by coordinates from the console.
- **Discord bridge:** event feed, two-way chat, staff chat, `/link`, rank-to-role sync, a status channel that shows the player count, and go-live announcements for registered creators (in game and in Discord).
- **Migration:** imports from NeoEssentials, FTB Ranks, FTB Essentials, LuckPerms and TAB, with a preview before anything is written.
- **Storage:** JSON (default), YAML, SQLite or MySQL. Switch between them with `/nexus storage convert`. SQLite and MySQL need their driver jar in `elements_nexus/drivers` (not included).
- **Overlap guard:** turns off Nexus features that another installed mod already provides.

## Install

1. Drop the jar for your Minecraft version (see Versions) into the server's `mods/` folder. On 1.21.1 use the full jar, not `-slim`.
2. Start the server once to generate `config/elements_nexus/`.
3. In `config/neoforge-server.toml`, set `permissionHandler = "elements_nexus:permissions"`.
4. Restart the server.

To use the rank permissions, set the handler in step 3.

## Commands

| Command | What it does |
| --- | --- |
| `/nexus version \| reload` | Show the version, or reload every settings and data file (on/off switches still need a restart). |
| `/nexus editor [close]` | Owner: open the web editor for ranks and permissions, or close the open session. |
| `/nexus dragon status \| respawn \| spots` | Staff: Ender Dragon respawn status, respawn now, show the crystal spots. |
| `/nexus migrate <source> [confirm]` | Import data from another mod. |
| `/nexus storage convert <type>` | Move data to another storage type. |
| `/rank set \| info \| check \| group …` | Manage ranks and groups. |
| `/pvp [on \| off]` | Turn your own PvP on or off. |
| `/pvp server on \| off` | Staff: turn PvP on or off for everyone. |
| `/phantoms` | Turn phantom spawning on or off for yourself. |
| `/vote` | Show the vote sites. |
| `/holo move <id> <x> <y> <z> [world]` | Move a hologram (works from the console). |

The full command and permission list is in [docs/SPEC.md](docs/SPEC.md).

## Building

All jars land in `build/libs/`.

- 1.21.1: `gradlew build` (Java 21)
- 1.21.3 and up: `gradlew -p versions assemble` (the 26.x jars need JDK 25; Gradle downloads it if it's missing)

The 1.21.1 code is in `src/`. The newer versions share the code in `versions/common`; the calls that differ per version are in `versions/v3`, `v5`, `v6`, `v9`, `v11` and `v26`, and the rename lists for 1.21.11 and 26.x are in `versions/common11` and `versions/mc26_*`.

## License

Free to use in any modpack, paid or free, with credit to **Telmarine**. It may not be resold or repackaged as a paid product on its own. See [LICENSE](LICENSE).
