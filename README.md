# AHTools

Auction house tools as a client-side Fabric mod: a hotbar seller, a sales
tracker and a profit HUD. The sell command and the chat lines it reads are
set per server, with a built-in Standard profile, presets for specific servers
and a custom profile file for any other server.

## Features

- **AH Seller** lists the items in your hotbar with the profile's sell command
  (`/ah sell <price>` by default), one slot at a time, at a fixed price or a random price from a range. Set the
  preset's expected item and it only ever sells that item. An optional
  restock (off by default) refills the hotbar from the inventory, one item per
  slot or a whole stack at a time.
- **Presets** keep a price, a delay and a cost per item for each thing you sell.
- **Sales tracker** reads the server's sale lines and keeps revenue, cost and
  profit for the session, the day and all time, per preset. A small chart shows
  the profit of each of the last 30 days.
- **Profit HUD** keeps session profit, the hourly rate and the sale count on
  screen.
- **Command spammer** repeats a list of commands in order.

The seller and the tracker only understand the chat lines of the active server
profile (see below). On a server whose lines match none of them, pick the custom
profile and describe them.

## Supported versions

| Minecraft | Jar |
| --- | --- |
| 1.21.11 | `ahtools-<version>+1.21.11.jar` |
| 26.1, 26.1.1, 26.1.2 | `ahtools-<version>+26.1.2.jar` |
| 26.2 | `ahtools-<version>+26.2.jar` |
| 26.3 | `ahtools-<version>+26.3.jar` |
| 26.4, 26.4.1 | `ahtools-<version>+26.4.1.jar` |

## Requirements

- Fabric Loader 0.19.0 or newer
- Fabric API
- Mod Menu (optional, adds a config button)

## Using it

Bind the keys in Options, Controls, AHTools. The GUI key opens a draggable
panel with tabs down the left edge: General, AH Seller, Presets, Statistics and
Spammer. Hover any setting or button for a short explanation. Session profit
shows at the top of the screen; move it from General, Reposition HUD.

## Server profiles

A profile is the sell command plus the chat lines the mod reads: a sale, a
listing confirmation, a full listing book, a refused price, an empty hand and,
where a server has them, a command cooldown. Pick one in the General tab,
Server profile:

- **Standard** (default for new installs): `/ah sell <price>` and the basic
  auction house lines.
- **DonutSMP**: Standard plus that server's extra lines (command cooldown,
  unknown command message, offline auction payouts). Installs from before
  profiles existed are switched to this preset automatically, so nothing
  changes for them.
- **Custom file**: reads `.minecraft/config/ahtools/profile.json`. The file is
  created with the Standard values the first time you pick it. Set only what
  differs; anything missing or invalid keeps the Standard value.

```json
{
  "name": "My server",
  "sellCommand": "/auction sell {price}",
  "patterns": {
    "sale": "^(?<buyer>\\w+) purchased (?<item>.+?) for (?<money>\\$[\\d,.]+[KMB]?)$",
    "listingsFull": ""
  }
}
```

`sellCommand` must start with `/` and hold `{price}` exactly once. Patterns are
regular expressions matched against the whole line, ignoring case. `sale` needs
the groups `item` and `money`, `listed` needs `qty`, `item` and `money`,
`auction` needs `money`, `cooldownSeconds` needs `seconds`. An empty string
switches a signal off. Cycle the profile away and back to reload the file.

## Safety

Every automated message from both features passes through one shared gate with
a hard floor of 20 ticks (one second) between sends. The floor is enforced
where the message is sent, not only where it is configured, so no combination
of settings or hand edited files can send faster.

The seller checks the slot again in the same tick it sends, so an item you
move or swap while it waits is never listed by mistake. It only reacts to
server lines, never to player chat or whispers.

The emergency stop hotkey turns both features off and drops any queued
message. Disconnecting, changing server or world, or returning to the title
screen does the same. Nothing resumes on its own when you reconnect. If the
seller stops itself on an error, it tells you in chat with a sound.

## Configuration

Settings live in `.minecraft/config/ahtools.json`. Presets, statistics and the
listing ledger live beside it in `.minecraft/config/ahtools/`: `presets.json`,
`stats.json` and `ledger.json`.

Every file is written to a temporary file first and then moved into place, so a
crash cannot leave it half written. Each one carries a `schemaVersion`. A file
written by a newer version of the mod is read but never overwritten, and a file
that cannot be read is copied to `<name>.corrupt-<time>.json` before anything
replaces it.

## What the numbers mean

Sale lines carry no quantity, so the mod remembers what it listed and matches
each sale back to its listing, by item name and price, to recover the count and
the cost. If no listing has that price, the oldest one with the name is used.
Sales made before the mod was running, and aggregate payouts collected while
you were offline, count revenue only and appear under "(unattributed)". Money
figures are the server's own rounded display values, so every total is
approximate in the same way chat is.

## Languages

English and Polski. The mod follows the game's language setting.

## Building

Each Minecraft version is its own Gradle project. Build from inside its directory:

| Directory | Minecraft | JDK |
| --- | --- | --- |
| `versions/1.21.11` | 1.21.11 | 21 |
| `versions/26.1` | 26.1.x | 25 |
| `versions/26.2` | 26.2 | 25 |
| `versions/26.3` | 26.3 | 25 |
| `versions/26.4` | 26.4.x | 25 |

```bash
cd versions/1.21.11 && ./gradlew build
```

The jar lands in `build/libs/`. Files that do not touch Minecraft must be
identical in every version directory; `scripts/check-drift.sh` checks that, and
CI runs it on every push.

## Help

Questions, bugs or ideas: [Discord](https://discord.gg/aP2HKx6GJs) or the
[issue tracker](https://github.com/exdede/ahtools/issues).

## License

MIT.
