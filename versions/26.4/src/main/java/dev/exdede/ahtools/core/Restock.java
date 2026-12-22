package dev.exdede.ahtools.core;

import java.util.Map;
import java.util.Random;

/** Pure decisions for moving the next stack from the main inventory into the hotbar. */
public final class Restock {
    public static final int FIRST_INVENTORY_SLOT = 9;
    public static final int LAST_INVENTORY_SLOT = 35;
    public static final int MIN_WAIT_TICKS = 4;
    public static final int MAX_WAIT_TICKS = 12;

    public enum Toggle { ON, OFF, ASK }

    private Restock() {}

    /**
     * The lowest main inventory slot (9 to 35) holding expectedItem, or null.
     * A blank item never matches: restock must not move something the preset
     * does not name.
     */
    public static Integer sourceSlot(Map<Integer, HeldStack> inventory, String expectedItem) {
        if (expectedItem == null || expectedItem.isBlank()) return null;
        String expected = HotbarScan.normalize(expectedItem);
        for (int slot = FIRST_INVENTORY_SLOT; slot <= LAST_INVENTORY_SLOT; slot++) {
            HeldStack held = inventory.get(slot);
            if (held != null && held.amount() > 0 && expected.equals(held.itemKey())) return slot;
        }
        return null;
    }

    /** The lowest empty hotbar slot, or null when the hotbar is full. */
    public static Integer emptyHotbarSlot(Map<Integer, HeldStack> hotbar) {
        for (int slot = HotbarScan.FIRST_SLOT; slot <= HotbarScan.LAST_SLOT; slot++) {
            HeldStack held = hotbar.get(slot);
            if (held == null || held.amount() <= 0) return slot;
        }
        return null;
    }

    /** Ticks to leave alone after a click. Not a DelayRule: that one floors at 20 for chat. */
    public static int waitTicks(Random rng) {
        return MIN_WAIT_TICKS + rng.nextInt(MAX_WAIT_TICKS - MIN_WAIT_TICKS + 1);
    }

    /** What flipping the setting does: ASK means show the one-time warning first. */
    public static Toggle toggle(boolean enabled, boolean warningAccepted) {
        if (enabled) return Toggle.OFF;
        return warningAccepted ? Toggle.ON : Toggle.ASK;
    }
}
