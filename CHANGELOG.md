# Changelog

## Unreleased

- Fixed: pressing Enter in a price field without changing it saved the rounded price on screen, so 15,250 became 15,300. Preset prices that don't fit the short form are now shown in full.
- Fixed: after right clicking a delay slider to type a number, other text fields got no key presses until you pressed Enter or Escape. Clicking elsewhere now saves the number.
- Fixed: with no preset selected, the arrow in AH Seller skipped the first one.
- New: the Statistics tab shows the profit of the last 30 days as a small bar chart. Losses go below the line, and pointing at a bar shows the date and the exact amount. It fills up from this version on.
- Fixed: when two items you sell have the same name, a sale is matched by its price too, so each one gets its own cost and the profit is right.
- Fixed: a typed price that can be read two ways, like `1,5k` or `12.500`, is refused instead of saved as something else. `1.5k`, `15,250` and `15000` work as before.
- Fixed: while the seller waits on full auction slots, one missed answer from long ago no longer counts towards stopping it.

## 1.1.0

- New: server profiles (General, Server profile). A profile is the sell command and the chat lines the seller and the tracker read. Standard is the default for new installs, DonutSMP is a preset with that server's extra lines, and Custom file reads `config/ahtools/profile.json` for any other server.
- Existing installs keep working as before: a config from an older version is switched to the DonutSMP preset on first start. Nothing else in your files changes.
- Added a build for Minecraft 26.4 and 26.4.1.
- Fixed: the seller reads the listing confirmation with the `(+$X tax)` suffix that DonutSMP now adds. Without this it saw no answer, timed out twice and stopped.
- New: optional restock (AH Seller, Restock hotbar), off by default. When the hotbar has none of the preset's item left, it opens your inventory and puts one item in each empty hotbar slot, so every listing sells one. Turn off One item per slot to move a whole stack into one slot instead. A warning is shown once before it can be switched on.
- Restock shows a cursor moving from slot to slot. Moving your mouse takes the screen back, and closing the inventory stops the seller.
- New: Discord button in the settings panel and on the notice shown before the seller or the spammer first runs.
- Fixed: the seller sat on "picking a slot" forever when the item was typed the way the game names it, like `map`. You can now type a name or an id, or click "Use the item in my hand", and an unknown name is refused. With nothing to sell, the panel and the chat say so.
- Fixed: clicking away from a text field threw away what you typed. It now saves it.
- Fixed: the panel jumped back to its old place after Reposition HUD.
- Easier panel: buttons look like buttons, empty space no longer lights up, the preset in use has a check mark, and settings the current mode ignores are hidden. "Set hotkeys" opens the game's key binds.
- Removed the price cap setting.
- The seller now selects the hotbar slot first, waits a quarter of a second, then sends the sell command. Before, both went out in the same moment.
- Long errors in the seller panel continue on the next line instead of being cut off.

## 1.0.1

- Reworded the notice shown before the seller or the spammer first runs, and the mod description. No behaviour changes.

## 1.0.0

First public release.

- Builds for Minecraft 1.21.11, 26.1.x, 26.2 and 26.3.
- Hover tooltips on every setting and button, in English and Polish.
- A notice before the seller or the spammer first runs. Neither starts until it is accepted, from the GUI or from a key binding.
- Polish translation.
- Settings, presets, statistics and the ledger are written atomically and carry a schemaVersion. A file written by a newer version is never overwritten, and an unreadable one is copied aside before it is replaced.
- The seller only sells slots holding the preset's expected item, and checks the slot again in the tick it sends, so a scroll of the mouse wheel can no longer list the wrong item. A preset with no expected item shows a red warning.
- Whispers and player chat can no longer stop, wake or fool the seller, and can no longer add fake sales to the statistics.
- The seller understands "You cannot sell air." and the server's command cooldown instead of timing out and stopping.
- Long preset delays no longer send a duplicate command, and nothing is sent after the seller stops.
- "You earned $N from auction got delivered N items" now counts as revenue.
- A preset can no longer be overwritten by adding or renaming another one to the same name.
- Automation stops on a world change (server switch, restart limbo), and a seller that stops on an error says so in chat.
- Expected item ignores case and surrounding spaces.
