# Replacing ForgeEssentials — plan

**Status:** everyday commands shipped in 2027.01.01. The rest is in progress, in the order below.

**Clean-room rule:** ForgeEssentials is GPL-3.0 and FTB Utilities has no licence. Work only from
public documentation, the files they save and what a running server does. Never open their source,
including any local clone.

## Decisions (2027-01-01)

| Topic | Decision |
|---|---|
| Groups | SUM's own. They answer Forge's `PermissionAPI`, commands and WorldEdit |
| Extra worlds | Full management, and existing ForgeEssentials worlds load from where they are |
| Extras | Graves, wallets and penalties, signs and tickets |
| Left out | Scripting, factions, IRC, remote access, vote rewards, player logging, chunk claiming |
| FTB Utilities | Absorb `/god`, `/nbtedit`, `/tpl` and `/leaderboard` with the admin commands |
| Delivery | Several pull requests, one release at the end |

Everything stands down while `forgeessentials` is loaded.

## Pull requests

- [x] **1. Groups and protection** (`permissions/`): groups, members, nodes, `/perm`, build
      protection, explosion and fire rules, WorldEdit link, import.
- [x] **2. Chat and moderation**: prefixes, nicknames, welcome and login messages, announcements,
      word filter, `/mute`, `/tempban`, `/rules`.
- [x] **3. Admin commands**: `/gamemode` shortcuts, `/fly`, `/god`, `/heal`, `/invsee`, `/repair`,
      `/tp` helpers, `/ping`, `/tpl`, `/nbtedit`, `/leaderboard`, `/seen` and the like. No `/butcher`: WorldEdit has
      one, and both would answer.
- [x] **4. Worlds and extras**: `/sum world`, graves, starting balance, death toll, wallet import,
      signs, tickets.

## How permissions resolve

1. The player's own entries, then each of their groups from highest priority to lowest (a group's
   own entries before those of the groups it includes). Operators are also in `ops`, players with no
   group and no operator rights are in `guests`, and everyone is in `everyone`.
2. Within one of those, an exact entry wins, then the nearest wildcard (`a.b.*`, `a.*`, `*`).
3. With no entry anywhere, whatever would have happened without SUM.

The file is `<world>/sum/permissions.json`. If it cannot be read, SUM keeps it, refuses building to
everyone who is not an operator, and says so, rather than opening the world up.
