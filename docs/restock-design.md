# Restock design

Goal: when the sell slot is empty, move the next stack from the main inventory into the hotbar so the seller keeps going while unattended. Off by default.

## Behaviour
- New preset-independent setting `restock` (default `false`), with a tooltip in en and pl.
- First time it is switched on, show once (persisted flag next to the other accepted notices): "This may not be allowed on the server. Use at your own risk." Not enabled until accepted.
- In `SellCycle.tickIdle`, when no hotbar slot matches the preset item and `restock` is on, ask `SellEffects.restock(expectedItem)` to pull one matching stack from inventory slots 9-35 into the first empty hotbar slot.
- Use a normal container click (`SWAP` with a hotbar button, one click per tick), never a packet shortcut. Wait a random 4-12 ticks after the click (reuse `DelayRule`), and do nothing while any screen is open.
- Sell one item per command: with `quantity = 1` the existing listing line carries the count, so the ledger is unchanged.

## One item per slot (2026-12-22)
`restockOnePerSlot`, on by default. A whole stack in the hand got no answer from `/ah sell` on DonutSMP, and where it does work it lists the stack at the price of one. So restock opens the inventory screen and spreads stacks over the empty hotbar slots: take a stack, right click one item into each empty slot, put the rest back, close. One click per step with the same 4 to 12 tick wait. Closing the inventory by hand stops the seller; the server puts the carried stack back.

## Drawn cursor (2026-12-22)
While restock has the inventory open, a drawn cursor glides to the slot of the next click and the screen treats it as the mouse, so the highlight and the carried stack follow it. It is display only: click timing and order are unchanged, the cursor is fitted into the wait that was already there, and nothing about it reaches the server. Moving the real mouse drops the drawn one.

## Cost of adding it
- New `SellEffects` method, implemented per Minecraft version (1.21.11, 26.1, 26.2, 26.3 each have their own `SellEffects` implementation), plus a fake in `SellCycleTest`.
- Needs an in-game test on each version; unit tests cannot cover the click path. That is why it is left out of this fix.

## Risk
Automated inventory moves are easier for servers to flag than a chat command. Hence off by default and the warning above.
