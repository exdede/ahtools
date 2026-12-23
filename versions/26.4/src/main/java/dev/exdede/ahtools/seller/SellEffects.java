package dev.exdede.ahtools.seller;

import dev.exdede.ahtools.core.DelayRule;
import dev.exdede.ahtools.core.HeldStack;

import java.util.Map;

/**
 * Everything the sell cycle can do to the outside world. The cycle only ever
 * acts through this interface, so the real Minecraft wiring and a test fake
 * are interchangeable and every transition below is testable without a client.
 */
public interface SellEffects {
    /** Hotbar snapshot keyed by index 0 to 8. Empty slots are absent. */
    Map<Integer, HeldStack> readHotbar();

    /** The hotbar index the player holds right now. */
    int selectedSlot();

    /** Selects this hotbar index as the held item. The game tells the server on its next tick. */
    void switchToSlot(int hotbarSlot);

    /** Ticks since the shared gate last sent anything, from either feature. */
    long ticksSinceLastSend(long tick);

    /** Queues a command on the shared send gate. False means the gate is busy; try again next tick. */
    boolean submit(String command, DelayRule rule);

    /** Main inventory (container slots 9 to 35) keyed by that index. Empty slots are absent. */
    default Map<Integer, HeldStack> readMainInventory() { return Map.of(); }

    /** True while any screen is open; restock must not click then. */
    default boolean screenOpen() { return false; }

    /** One normal container click: SWAP the main inventory slot with this hotbar button. */
    default void swapIntoHotbar(int inventorySlot, int hotbarSlot) { }

    /** True while the player's own inventory screen is the open one. */
    default boolean inventoryOpen() { return false; }

    /** Opens the player's own inventory screen. */
    default void openInventory() { }

    /** Closes it. The server puts a stack still on the cursor back into the inventory. */
    default void closeInventory() { }

    /** The stack on the mouse cursor, or null. */
    default HeldStack carried() { return null; }

    /**
     * Shows the player where the next restock click lands, this many ticks from
     * now. Display only: nothing about the click itself depends on it.
     */
    default void aimAt(int inventorySlot, int ticks) { }

    /** Left click on an inventory slot (0 to 35): takes the whole stack, or puts the carried one down. */
    default void clickSlot(int inventorySlot) { }

    /** Right click on an inventory slot (0 to 35): puts down one item of the carried stack. */
    default void placeOne(int inventorySlot) { }

    void log(String kind, String message);
}
