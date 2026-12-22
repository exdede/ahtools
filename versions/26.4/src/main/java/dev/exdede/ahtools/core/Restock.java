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

    /** The lowest hotbar slot holding exactly one of the item, or null. */
    public static Integer singleSlot(Map<Integer, HeldStack> hotbar, String expectedItem) {
        return hotbarSlot(hotbar, expectedItem, false);
    }

    /** The lowest hotbar slot holding more than one of the item, or null. */
    public static Integer stackedSlot(Map<Integer, HeldStack> hotbar, String expectedItem) {
        return hotbarSlot(hotbar, expectedItem, true);
    }

    private static Integer hotbarSlot(Map<Integer, HeldStack> hotbar, String expectedItem, boolean stacked) {
        if (expectedItem == null || expectedItem.isBlank()) return null;
        String expected = HotbarScan.normalize(expectedItem);
        for (int slot = HotbarScan.FIRST_SLOT; slot <= HotbarScan.LAST_SLOT; slot++) {
            HeldStack held = hotbar.get(slot);
            if (held == null || held.amount() <= 0 || !expected.equals(held.itemKey())) continue;
            if (stacked == held.amount() > 1) return slot;
        }
        return null;
    }

    /**
     * The next stack to spread over the hotbar one by one, or null when there
     * is nothing to spread or no empty hotbar slot to spread it to. A stack
     * already in the hotbar goes first.
     */
    public static Integer spreadSource(Map<Integer, HeldStack> hotbar, Map<Integer, HeldStack> inventory,
                                       String expectedItem) {
        if (emptyHotbarSlot(hotbar) == null) return null;
        Integer stacked = stackedSlot(hotbar, expectedItem);
        return stacked != null ? stacked : sourceSlot(inventory, expectedItem);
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
