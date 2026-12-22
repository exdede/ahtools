package dev.exdede.ahtools.mc;

import dev.exdede.ahtools.AhToolsMod;
import dev.exdede.ahtools.config.Configs;
import dev.exdede.ahtools.core.ChatSendGate;
import dev.exdede.ahtools.core.DelayRule;
import dev.exdede.ahtools.core.HeldStack;
import dev.exdede.ahtools.core.HotbarScan;
import dev.exdede.ahtools.core.Restock;
import dev.exdede.ahtools.seller.SellEffects;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.SlotActionType;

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
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return hotbar;
        PlayerInventory inventory = client.player.getInventory();
        for (int slot = HotbarScan.FIRST_SLOT; slot <= HotbarScan.LAST_SLOT; slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (stack == null || stack.isEmpty()) continue;
            String itemKey = Registries.ITEM.getId(stack.getItem()).toString();
            hotbar.put(slot, new HeldStack(itemKey, stack.getName().getString(), stack.getCount()));
        }
        return hotbar;
    }

    @Override
    public int selectedSlot() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client.player == null ? -1 : client.player.getInventory().getSelectedSlot();
    }

    @Override
    public void switchToSlot(int hotbarSlot) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) client.player.getInventory().setSelectedSlot(hotbarSlot);
    }

    @Override
    public Map<Integer, HeldStack> readMainInventory() {
        Map<Integer, HeldStack> inv = new HashMap<>();
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return inv;
        PlayerInventory inventory = client.player.getInventory();
        for (int slot = Restock.FIRST_INVENTORY_SLOT; slot <= Restock.LAST_INVENTORY_SLOT; slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (stack == null || stack.isEmpty()) continue;
            String itemKey = Registries.ITEM.getId(stack.getItem()).toString();
            inv.put(slot, new HeldStack(itemKey, stack.getName().getString(), stack.getCount()));
        }
        return inv;
    }

    @Override
    public boolean screenOpen() {
        return MinecraftClient.getInstance().currentScreen != null;
    }

    /**
     * A real SWAP click on the player's own screen handler, the same call the
     * inventory screen makes when you press a number key over a slot. Slots
     * 9 to 35 of that handler are the main inventory, and the button is the
     * hotbar index.
     */
    @Override
    public void swapIntoHotbar(int inventorySlot, int hotbarSlot) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.interactionManager == null) return;
        client.interactionManager.clickSlot(client.player.playerScreenHandler.syncId, inventorySlot,
            hotbarSlot, SlotActionType.SWAP, client.player);
    }

    @Override
    public boolean inventoryOpen() {
        return MinecraftClient.getInstance().currentScreen instanceof InventoryScreen;
    }

    @Override
    public void openInventory() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            InventoryScreen screen = new InventoryScreen(client.player);
            client.setScreen(screen);
            VirtualCursor.start(screen);
        }
    }

    @Override
    public void closeInventory() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null && inventoryOpen()) client.player.closeHandledScreen();
        VirtualCursor.end();
    }

    @Override
    public void aimAt(int inventorySlot, int ticks) {
        VirtualCursor.aimAt(inventorySlot, ticks);
    }

    @Override
    public HeldStack carried() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return null;
        ItemStack stack = client.player.playerScreenHandler.getCursorStack();
        if (stack.isEmpty()) return null;
        String itemKey = Registries.ITEM.getId(stack.getItem()).toString();
        return new HeldStack(itemKey, stack.getName().getString(), stack.getCount());
    }

    @Override
    public void clickSlot(int inventorySlot) {
        click(inventorySlot, 0);
    }

    @Override
    public void placeOne(int inventorySlot) {
        click(inventorySlot, 1);
    }

    /** The hotbar sits at 36 to 44 of the player's own screen handler, the main inventory keeps its numbers. */
    private static void click(int inventorySlot, int button) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.interactionManager == null) return;
        int menuSlot = inventorySlot <= HotbarScan.LAST_SLOT ? 36 + inventorySlot : inventorySlot;
        client.interactionManager.clickSlot(client.player.playerScreenHandler.syncId, menuSlot,
            button, SlotActionType.PICKUP, client.player);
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
