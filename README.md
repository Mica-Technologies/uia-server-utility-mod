# UIA SUM (Server Utility Mod)

The UIA SUM (Server Utility Mod) is a server-specific mod developed for and intended for use only on the UIA/Alto Minecraft server.

![GitHub Release](https://img.shields.io/github/v/release/Mica-Technologies/uia-server-utility-mod?sort=semver&display_name=tag&style=for-the-badge&logo=GitHub)
![GitHub Downloads (all assets, latest release)](https://img.shields.io/github/downloads/Mica-Technologies/uia-server-utility-mod/latest/total?style=for-the-badge&label=Downloads)
![GitHub Downloads (all assets, all releases)](https://img.shields.io/github/downloads/Mica-Technologies/uia-server-utility-mod/total?style=for-the-badge&label=Downloads%20(All))

## Features

### Economy

- SUM-native player balance capability (`ISumMoney`) with NBT persistence and login/respawn sync.
- Eight bill items ($1, $2, $5, $10, $20, $50, $100, $200, $500) plus matching packet items (each packet = 64 bills of one denomination).
- ATM block family — kiosk, wall-mounted, and drive-thru variants.
- Bank counter, safe deposit box (per-player 3×3 inventory), passcode-locked vault door, decorative velvet rope stanchions.
- Bill changer (bundle/unbundle bills into packets) and decorative bills display tray (TESR-rendered).
- Player-shop block (vending-machine style, NBT-exact item matching, optional admin infinite-stock flag).
- Bills appear naturally in 13 vanilla chest loot tables (small denominations weighted heavily).
- `/balance` (self) and `/sum econ <balance|add|set>` (admin) commands.
- EconomyInc compatibility bridge plus `/sum migrate-economy` to move balances + bill items off EconomyInc.

### Server-utility blocks

- Auto dropper — vanilla dropper inventory/UI but ticks on its own and dispenses without item scatter; halts when redstone-powered (inverse of vanilla).
- Trash can with ephemeral 9-slot inventory (contents destroyed on close).
- Wall-mounted storm-shelter sign that registers itself with the Roamer storm-AI's preferred-shelter cache.
- Sleep voting — configurable percentage of online players asleep ends the night.
- Business cards (NBT-bound profile exchange item).
- Mailbox + postal system (claim-on-first-right-click, 9-slot inbox with deposit-only slots for non-owners).
- Job board (server-wide listings, paginated browse GUI, `/sum job post` to add).

### Plots / land claims

- 3D bounding-box claims with per-dimension persistence and chunk-indexed fast lookup.
- Plot wand — sneak+right-click for corner A, right-click for corner B; selection persists in NBT.
- `/sum plots <create|delete|list|info|buy|sell|trust|untrust|transfer>` commands.
- Protection handler cancels block break/place from non-owners, mob-driven destruction, and filters owned blocks out of explosions.
- Op bypass via `sum.plots.bypass` permission node (auto-granted at op-2+).

### Picture frames

- Wall-mounted frame that shows an image from a link: PNG, JPEG, GIF (animated), WebP (lossy, lossless, animated), SVG and BMP. No LittleTiles or other dependency; WebP decoding is TwelveMonkeys ImageIO and SVG drawing is JSVG, both shaded and relocated inside the SUM jar. An SVG may not load anything from outside itself.
- Right-click (placer or op) to set the link, size (up to `picture_frame.maxSizeBlocks`, default 16), offset, rotation, fit (Fit / Fill / Stretch), opacity, glow and view distance. "Match image shape" sizes the frame to the picture.
- Cached twice on each client: textures shared by every frame showing the same link and freed when unused, and the downloaded files on disk under `sum/picture-cache` (size cap and re-check age in the SUM OneConfig page, with a Clear button), so pictures load without the network after a restart.
- Clients never fetch from their own machine or private network, redirects included. Operators can restrict hosts with `picture_frame.allowedHosts`; every link change is logged with who made it.

### Celebrations

- Holiday greetings in chat. New Year and Lunar New Year follow midnight around the world, naming two or three places as it reaches them ("Happy New Year, Sydney and Melbourne!"); other holidays are greeted when the day begins on the server (`celebrations.timeZone`).
- On by default: New Year, Lunar New Year, Christmas, Halloween, US Independence Day and Thanksgiving. Seventeen more (Diwali, Eid, Hanukkah, Easter, Valentine's Day, St. Patrick's Day, Canada Day…) can be turned on one by one, and `celebrations.custom` adds your own dates.
- Celebration Firework — op-only block that fires large fireworks, visible from 256 blocks, on holidays, by remote, or on a redstone pulse.
- Firework Remote — op-only; sneak+right-click launchers to link them, right-click for a screen that fires one, all, or a timed show in any holiday's colors.
- Each player also gets a short show of small fireworks nearby, once per holiday, when outdoors. Greetings, launcher shows and player shows each have their own switch.
- `/sum celebrate <holiday>|upcoming|stop` (op) tries one out, lists what is coming, or stops every show.

### Everyday commands

- `/spawn`, `/home`, `/warp`, `/tpa`, `/tpahere`, `/back`, `/kit`, `/mail` and `/r`, with a warm-up and cooldown on teleports. `essentials.access` sets each to everyone, ops or off.
- While ForgeEssentials is installed SUM leaves all of them to it. Take ForgeEssentials out and, on the next start, SUM brings that world's spawn, warps, homes, personal warps, kits, mail and teleport settings over, once, without changing its files. Groups, building rights, extra worlds and wallets come over too (see below). Portals do not, and signs that run a command have to be written again by somebody allowed to make them.
- A command another mod already provides (FTB Utilities, for one) is left to that mod unless `essentials.replaceOtherMods` is on. Importing from ForgeEssentials turns it on.

### Admin commands
- For players: `/ping`, `/afk`, `/seen`, `/bed`, `/modlist` and `/leaderboard` (play time, distance, deaths and more, from the game's own statistics).
- For operators: `/fly`, `/god`, `/vanish`, `/heal`, `/burn`, `/gm`, `/speed`, `/top`, `/jump`, `/tppos`, `/tphere`, `/repair`, `/rename`, `/craft`, `/enderchest`, `/invsee`, `/uuid`, and `/tpl` to go where a player logged out. `essentials.access` or a group permission such as `command.fly` opens one to others; using it on somebody else still takes an operator.
- `/nbtedit` shows the data of the item in hand, or of the block or entity in front of you, as a tree to edit. Players can't be edited.

### Extra worlds
- `/sum world create <name> [kind] [seed]` adds a world next to the usual three: `void`, `flat`, `default` or any other world type. `/sum world visit`, `list` and `spawn` do what they say. Operators only, or `sum.world.teleport` to visit and `sum.world.manage` for the rest.
- `/sum world delete` never erases anything. The files go to `sum/deleted_worlds` in the save.
- Worlds made with ForgeEssentials are taken over where they are, with the same dimension number and seed. Players need SUM on their side too.

### Graves, money, signs and tickets
- Graves (`graves.enabled`, off by default) keep what a player had on them when they died, and a share of the experience. Only the owner and operators can open one until `graves.protectedSeconds` is over. Nothing else breaks it.
- `essentials.startingBalance` is for new players, and `essentials.deathToll` is what dying costs, as a share or an amount.
- `&c`-style colors on signs. Sneak and right-click a sign with a sign in hand to change it. With `[command]` on the first line, a sign runs the lines below for whoever clicks it, with that player's own rights. `essentials.access` has `signcolors`, `signedit` and `signcommands`.
- `/ticket new <message>` asks for help; operators, or those with `sum.tickets`, get told, and can `/ticket list`, `tp` and `close`. `essentials.ticketCategories` sets what tickets can be about.

### Groups and building rights
- Groups of players with a priority, a prefix and permissions, managed in game with `/perm` and kept with the world in `sum/permissions.json`. `guests` are players in no other group, `ops` are the operators, and `everyone` is everyone. Until you set something, nothing changes.
- Permissions cover commands (`command.give`), WorldEdit (`worldedit.*`) and any mod that asks Forge. `*` stands for everything below a point, a player's own entries beat their groups', and `/perm check <player> <permission>` says which entry decides.
- Building rights: `/perm group guests deny sum.protect.break` and `sum.protect.place` keep newcomers from building. `sum.protect.interact.minecraft.chest` and the like cover single blocks, and `sum.protect.explosion` what explosions may break. Plot owners can always build on their own plot.
- If ForgeEssentials was there before, its groups, members, prefixes and building rights are brought over once. While it is installed SUM leaves all of this to it.

### Chat and moderation
- Group prefixes and suffixes in chat, `&c`-style colors for those who may use them (`sum.chat.color`), links that work, and a word filter.
- Messages on joining and on a first visit, announcements in turn, and `/rules`. Everything is under `chat` in `sum.cfg`.
- `/nick`, `/announce`, `/mute`, `/unmute` and `/tempban`. A temporary ban is an ordinary one with an end date, so `/pardon` and `/banlist` know it.
- ForgeEssentials' chat settings and `rules.txt` are taken over with the rest.

### Jail

- Jail wand — sneak+right-click for corner A, right-click for corner B, then stand inside and `/setjail <name>`; where you stand is where inmates are put.
- `/jail <player> [cell] [duration]` — jails a player (online, or offline and held on next login) in the named or least-occupied cell; durations like `30m`, `2h`, `1d`, or open-ended until `/unjail`.
- `/unjail <player>` releases them where they stand: privileges come back, but they walk out on their own.
- `/jails [cell]` lists cells and inmates with time left; `/deljail <name>` removes an empty cell.
- Jail Control Tool — right-click for a screen listing every cell, its inmates and time left, with release, open/close doors, go-to-cell and silence-alarm buttons; sneak+right-click a door (vanilla or modded door, trapdoor, fence gate, or CSM's Holding Cell Door) or a Jail Alarm Relay to link it to the chosen cell.
- Linked doors close on `/jail`, stay locked to non-ops while the cell is occupied, and open when its last inmate is released.
- Jailbreak alarm — an inmate caught outside their cell powers the cell's linked Jail Alarm Relays for `jail.alarmSeconds` (default 30; wire them to CSM bells, sirens or a panel's storm input, lamps…) and alerts online ops.
- Inmates can't break, place, open or use blocks, hit or use entities, use items other than food, ender-pearl, chat, or run commands outside `jail.allowedCommands`; anyone who leaves the cell is put back within a second. Ops only; `jail.enabled` turns it all off.

### NPCs

- Roamer wandering passive entity with role enum (GENERIC, BANK_TELLER) and theme-aware greetings.
- Storm-shelter AI prefers signed shelters (within 48h / 6v range) when already indoors.

### World / movement

- Roadrunner — per-block speed multipliers configured via string-array (`block=multiplier`).
- Pretty Beaches — breaking sand (or other configured blocks) adjacent to water replaces it with water and animates flooding the column at sea level, eliminating ugly partial-flow artifacts. Optional `realisticErosion` config flag also affects dirt, grass, gravel, clay, mycelium, soul sand, and snow — water carves through soft riverbanks, not just sand.
- Pausing an empty server moved to [LDFX](https://github.com/Mica-Technologies/LDFX) (`server_pauser` in `ldfx.cfg`).
- `/lightning [player]` (op) — harmless, effect-only lightning on the block you're looking at, or on a named player. No fire, no damage.
- World border — per-dimension square borders with bounce-back or Pac-Man-style loop modes; configurable per dim via `<dimId>=<radius>:<mode>` strings.
- Lag-tolerant movement — relaxes vanilla's "moved too quickly" rubberband threshold in `NetHandlerPlayServer` via Mixin (`@ModifyConstant`); configurable multiplier (default 10× vanilla).

### Player UX

- Creative-tab favorites with optional gold-star overlay on favorited slots.
- Refocus click gobble — the click that brings the game window back into focus is discarded, so it can't break, place or pick a block, or press a pause-menu button. Toggle under Controls on the SUM OneConfig page.
- `/sum help` paginated command listing.
- Loyalty rewards — playtime-milestone bonuses (money via `EconomyBridge` or arbitrary console commands with `{player}` substitution). Two tracks: lifetime (`milestones`) fires once per player ever, persisted in NBT; session (`sessionMilestones`) fires once per session and resets on every login.
- Pocket — three filtered slots (phone / debit card / bills) backed by a server-authoritative capability that survives death/respawn/dimension change. Opens via a keybind (default `P`) into a small GUI that respects shift-click and number-key swap filters. Contents render as a HUD overlay (driven by OneConfig — `cc.polyfrost`) above the hotbar by default; position, scale, background, and border are drag-to-reposition customizable through OneConfig's standard editor (R-SHIFT, or the SUM keybind, or the "Edit HUD…" button on the pocket GUI). The SUM settings page is gated to singleplayer or operator-level players on multiplayer servers.

## Inspirations

SUM has absorbed or been informed by the following upstream mods. License is noted so contributors know whether code may be paraphrased or only behaviorally referenced:

| Upstream mod | License | How SUM uses it |
|---|---|---|
| [EconomyInc](https://www.curseforge.com/minecraft/mc-mods/economy-inc) | upstream license unspecified — treated as ARR | Replaced. SUM's economy started as a runtime-compat layer (`EconomyBridge`) and now ships its own currency, bill items, ATMs, shops, and migration command. SUM-native code was clean-roomed, not copied. |
| [Pretty Beaches](https://modrinth.com/mod/pretty-beaches) by BlayTheNinth | MIT | Inspired the `beaches` feature — sand-near-water flooding behavior. MIT permitted close paraphrase of the algorithm; SUM's `BeachesHandler` follows the same approach (HarvestDropsEvent + scheduled-tick flood) with SUM-style structure. |
| [Moving Quickly](https://www.curseforge.com/minecraft/mc-mods/movingquickly) / [GottaGoFast](https://github.com/thiakil/GottaGoFast) | upstream sources not pulled (closed CF, ARR-equivalent) | Inspired the `movement` feature — relaxes vanilla's "moved too quickly" thresholds in `NetHandlerPlayServer` so lag doesn't rubberband players. Upstream patches `100.0F`/`300.0F` constants via ASM; SUM uses `@ModifyConstant` Mixins on `processPlayer` and `processVehicleMove`, gated by config and using a configurable multiplier instead of fixed replacement. No upstream code referenced — the only fact taken from the published Moving Quickly jar is its numeric factor (`×1024`, read from the bytecode of `MovingQuicklyTransformer` in 1.12.2_1.0.0), adopted as SUM's default so behavior matches the mod it replaced. Moving Quickly patched `processPlayer` only; SUM also covers `processVehicleMove`. |
| [Loyalty Rewards](https://modrinth.com/mod/loyalty-rewards) by Mrbysco | MIT | Inspired the `loyalty` feature — playtime-milestone rewards. Upstream's 1.12.2 source isn't in the repo (earliest branch is 1.15) so reference was architectural only. SUM replaces the upstream CraftTweaker dependency with native string-array config, persists per-player fired-milestone state in `PlayerPersisted` NBT, and routes money rewards through `EconomyBridge` so they work on either backend. |
| [Auto Dropper](https://modrinth.com/mod/auto-dropper) by Ruuubi | unknown — no public source | Inspired the `auto_dropper` block — drops continuously unless redstone-powered, items land without scatter. No public source available; SUM-native code is clean-room based on the project page description. Extends `BlockDropper` for vanilla GUI/inventory, overrides `neighborChanged` to disable vanilla's pulse-trigger, and adds an `ITickable` TE. |
| [JSVG](https://github.com/weisJ/jsvg) by Jannis Weis | MIT | Shaded and relocated inside the SUM jar. Draws SVG picture frames. |
| [EnderCore](https://github.com/SleepyTrousers/EnderCore) by SleepyTrousers | public domain (CC0) | Its New Year fireworks around each player prompted the `celebrate` feature. No code reused. |
| [ForgeEssentials](https://github.com/ForgeEssentials/ForgeEssentials) | GPL-3.0 | The `essentials` commands replace its everyday ones. Clean-room: written from its public documentation and from the files and replies of a running server, never from its source. |
| [World Border](https://github.com/Serilum/World-Border) by Serilum / Natamus | All Rights Reserved | Inspired the `border` feature — per-dim configurable borders with bounce or loop modes. License is restrictive so SUM does not reference upstream code; clean-room implementation works from a `PlayerTickEvent`, supports per-dim radius + mode, and throttles bounce/loop chat notifications to once every 3 seconds per player. |
| [Universal Tweaks](https://github.com/ACGaming/UniversalTweaks) by ACGaming | LGPL-3.0 | Reference only — no code absorbed. SUM examined UT's source to confirm UT's `B:"No Redstone Lighting"` toggle already covers the Dark Redstone use case, so SUM does not duplicate it. |
| [OneConfig](https://github.com/Polyfrost/OneConfig) by Polyfrost | LGPL-3.0 + Additional Terms | Hard runtime dependency (`cc.polyfrost:oneconfig-1.12.2-forge:0.2.2-alpha+`). SUM uses OneConfig for client-side config storage and HUD layout management — the pocket HUD extends `BasicHud`, and the SUM mod page registers via `cc.polyfrost.oneconfig.config.Config`. Pinned to the same 0.2.x alpha line that EvergreenHUD 2.x for 1.12.2 uses to avoid version drift in the standard UIA modpack. |
| [EvergreenHUD](https://github.com/Polyfrost/EvergreenHUD) by Polyfrost | GPL-3.0 | Reference for the HUD-element catalog. SUM's general-purpose HUDs (coordinates, clock, FPS, health, counters, custom text and the rest) followed EvergreenHUD's pattern of one OneConfig HUD module per piece of information; they have since moved to [LDIC](https://github.com/Mica-Technologies/LDIC), which copies a player's saved layout for them from `sum.json`. SUM keeps the HUDs that read its own data (wallet, bank, vault, phone number, pocket text, plot info, jobs, loyalty, nearest roamer, border distance, now playing). No code reused (upstream is Kotlin); the design is reused. |

Other mods are evaluated periodically — see `docs/agent_progress/MERGE_MASTER_PLAN.md` for the current absorption queue.

## Developer Information

### IDE

The preferred development environment/IDE for the UIA SUM
is [IntelliJ IDEA](https://www.jetbrains.com/idea/download). It is recommended to use the latest
version of IntelliJ IDEA for the best development experience.

### Making Changes

To make changes to the UIA SUM, you will need to clone the project from the GitHub repository
and open it in your preferred IDE.

To learn more about the version control system, Git, please
see [https://git-scm.com/doc](https://git-scm.com/doc).

If you are using IntelliJ IDEA as your preferred IDE, you may use the built-in Git integration to
clone the project from the GitHub repository. To learn more about using Git integration with
IntelliJ IDEA, please see
[https://www.jetbrains.com/help/idea/using-git-integration.html](https://www.jetbrains.com/help/idea/using-git-integration.html).

### Submitting Changes

After making changes, you can push your modifications to GitHub on a new branch. To protect the
working code, modification of the `main` branch is not permitted except through pull request.

## Credits

### Active Developers

<img src="https://minotar.net/armor/bust/Akselhok/100.png" width="50"/>

**Name:** Alex<br/>
**GitHub Username:** mica-alex<br/>
**Minecraft Username:** Akselhok


<img src="https://minotar.net/armor/bust/AngelWingsPanda/100.png" width="50"/>

**Name:** Brandon<br />
**GitHub Username:** AngelWingsPanda<br />
**Minecraft Username:** AngelWingsPanda



