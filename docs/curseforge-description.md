Questions, bugs or ideas? Join the [Discord](https://discord.gg/nJj5aDQFTp).

# AHTools

Auction house tools for Minecraft, as a client-side Fabric mod. List the items in your hotbar for you, keep track of what sold and what you earned, and watch your profit on screen. Nothing to install on a server.

## What it does

- **AH Seller** lists the items in your hotbar with the sell command, one slot at a time, at a fixed price or a random price from a range. Give a preset an expected item and it only ever sells that item. The slot is checked again in the tick the command is sent, so scrolling the mouse wheel can never list the wrong item. An optional restock, off by default, opens your inventory and refills the hotbar, one item per slot or a whole stack at a time.
- **Presets** keep a price, a delay and a cost per item for each thing you sell.
- **Sales tracker** reads the server's sale lines and keeps revenue, cost and profit for the session, the day and all time, per preset.
- **Profit HUD** shows session profit, the hourly rate and the sale count at the top of the screen. Drag it where you want it.
- **Command spammer** repeats a list of commands in order.

## Works with your server

Servers word their auction house messages differently, so the sell command and the chat lines the mod reads are a **server profile**, picked in General > Server profile:

- **Standard**: `/ah sell <price>` and the basic auction house lines.
- **Presets** for specific servers that add that server's extra lines. DonutSMP is included.
- **Custom file**: describe any other server in `config/ahtools/profile.json`. Set the sell command and the chat patterns, and anything you leave out keeps the Standard value.

## Built-in limits

- Every automated message passes one shared gate with a hard floor of one second between sends. No setting or hand-edited file can send faster.
- The seller only reacts to server messages, never to player chat or whispers.
- An emergency stop key turns everything off and drops the queued message. Disconnecting, changing server or world does the same, and nothing resumes by itself.
- Neither the seller nor the spammer runs until you accept a notice. Some servers do not allow automated commands, so check the rules of yours first; what is sent is on you.
- Settings, presets and statistics are saved atomically and never overwritten by an older version.

## Requirements

- Fabric Loader 0.19.0 or newer
- [Fabric API](https://www.curseforge.com/minecraft/mc-mods/fabric-api)
- Optional: [Mod Menu](https://www.curseforge.com/minecraft/mc-mods/modmenu), for a settings button in the mods list

Pick the file that matches your Minecraft version: 1.21.11, 26.1, 26.2, 26.3 or 26.4.

## Using it

Bind the keys in Options > Controls > AHTools. The GUI key opens a panel with tabs for General, AH Seller, Presets, Statistics and Spammer. Hover any setting for a short explanation.

English and Polski.

## Help and links

- Discord: https://discord.gg/nJj5aDQFTp
- Source and issues: https://github.com/exdede/ahtools

MIT licensed.
