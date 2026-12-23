package dev.exdede.ahtools.mc;

import dev.exdede.ahtools.AhToolsMod;
import dev.exdede.ahtools.config.Configs;
import dev.exdede.ahtools.core.ChatSendGate;
import dev.exdede.ahtools.core.DelayRule;
import dev.exdede.ahtools.core.HeldStack;
import dev.exdede.ahtools.core.HotbarScan;
import dev.exdede.ahtools.core.Restock;
import dev.exdede.ahtools.seller.SellEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;

import java.util.HashMap;
import java.util.Map;

/**
 * Real client wiring for the sell cycle: read the live hotbar, select the
 * held slot, and hand commands to the shared gate.
 *
 * Selecting a slot only sets the field. The game compares it with what the
 * server was last told once per tick and sends the slot packet itself. Sending
 * one from here as well made the server receive the same slot twice.
 */
public final class LiveSellEffects implements SellEffects {
    private final ChatSendGate gate;

    public LiveSellEffects(ChatSendGate gate) {
        this.gate = gate;
    }

    @Override
    public Map<Integer, HeldStack> readHotbar() {
        Map<Integer, HeldStack> hotbar = new HashMap<>();
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return hotbar;
        Inventory inventory = client.player.getInventory();
        for (int slot = HotbarScan.FIRST_SLOT; slot <= HotbarScan.LAST_SLOT; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack == null || stack.isEmpty()) continue;
            String itemKey = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            hotbar.put(slot, new HeldStack(itemKey, stack.getHoverName().getString(), stack.getCount()));
        }
        return hotbar;
    }

    @Override
    public int selectedSlot() {
        Minecraft client = Minecraft.getInstance();
        return client.player == null ? -1 : client.player.getInventory().getSelectedSlot();
    }

    @Override
    public void switchToSlot(int hotbarSlot) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) client.player.getInventory().setSelectedSlot(hotbarSlot);
    }

    @Override
    public Map<Integer, HeldStack> readMainInventory() {
        Map<Integer, HeldStack> inv = new HashMap<>();
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return inv;
        Inventory inventory = client.player.getInventory();
        for (int slot = Restock.FIRST_INVENTORY_SLOT; slot <= Restock.LAST_INVENTORY_SLOT; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack == null || stack.isEmpty()) continue;
            String itemKey = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            inv.put(slot, new HeldStack(itemKey, stack.getHoverName().getString(), stack.getCount()));
        }
        return inv;
    }

    @Override
    public boolean screenOpen() {
        return Minecraft.getInstance().gui.screen() != null;
    }

    /**
     * A real SWAP click on the player's own menu, the same call the inventory
     * screen makes when you press a number key over a slot. Slots 9 to 35 of
     * that menu are the main inventory, and the button is the hotbar index.
     */
    @Override
    public void swapIntoHotbar(int inventorySlot, int hotbarSlot) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.gameMode == null) return;
        client.gameMode.handleContainerInput(client.player.inventoryMenu.containerId, inventorySlot,
            hotbarSlot, ContainerInput.SWAP, client.player);
    }

    @Override
    public boolean inventoryOpen() {
        return Minecraft.getInstance().gui.screen() instanceof InventoryScreen;
    }

    @Override
    public void openInventory() {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            InventoryScreen screen = new InventoryScreen(client.player);
            client.gui.setScreen(screen);
            VirtualCursor.start(screen);
        }
    }

    @Override
    public void closeInventory() {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null && inventoryOpen()) client.player.closeContainer();
        VirtualCursor.end();
    }

    @Override
    public void aimAt(int inventorySlot, int ticks) {
        VirtualCursor.aimAt(inventorySlot, ticks);
    }

    @Override
    public HeldStack carried() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return null;
        ItemStack stack = client.player.inventoryMenu.getCarried();
        if (stack.isEmpty()) return null;
        String itemKey = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        return new HeldStack(itemKey, stack.getHoverName().getString(), stack.getCount());
    }

    @Override
    public void clickSlot(int inventorySlot) {
        click(inventorySlot, 0);
    }

    @Override
    public void placeOne(int inventorySlot) {
        click(inventorySlot, 1);
    }

    /** The hotbar sits at 36 to 44 of the player's own menu, the main inventory keeps its numbers. */
    private static void click(int inventorySlot, int button) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.gameMode == null) return;
        int menuSlot = inventorySlot <= HotbarScan.LAST_SLOT ? 36 + inventorySlot : inventorySlot;
        client.gameMode.handleContainerInput(client.player.inventoryMenu.containerId, menuSlot,
            button, ContainerInput.PICKUP, client.player);
    }

    @Override
    public long ticksSinceLastSend(long tick) {
        return gate.ticksSinceLastSend(tick);
    }

    @Override
    public boolean submit(String command, DelayRule rule) {
        return gate.submit(command, "seller", rule);
    }

    @Override
    public void log(String kind, String message) {
        if (Configs.General.DEBUG_LOGGING.get()) {
            AhToolsMod.LOGGER.info("[{}] {}", kind, message);
        }
    }
}
