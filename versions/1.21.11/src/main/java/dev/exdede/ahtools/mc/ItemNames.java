package dev.exdede.ahtools.mc;

import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;

import java.util.Locale;

/**
 * Turns what a player types into an item id. The name the game shows wins over
 * the id, because "map" is what a filled map is called on screen while
 * minecraft:map is the empty one.
 */
public final class ItemNames {
    private ItemNames() {}

    /** The id without "minecraft:", an empty string for empty text, or null when no such item exists. */
    public static String resolve(String typed) {
        String name = typed == null ? "" : typed.trim();
        if (name.isEmpty()) return "";
        String id = name.toLowerCase(Locale.ROOT).replace(' ', '_');
        if (id.indexOf(':') < 0) id = "minecraft:" + id;
        String byName = null;
        boolean ambiguous = false;
        boolean idExists = false;
        for (Item item : Registries.ITEM) {
            String key = Registries.ITEM.getId(item).toString();
            if (key.equals(id)) idExists = true;
            if (new ItemStack(item).getName().getString().equalsIgnoreCase(name)) {
                ambiguous |= byName != null;
                byName = key;
            }
        }
        if (byName != null && !ambiguous) return shorten(byName);
        return idExists ? shorten(id) : null;
    }

    /** The id of the item in the player's main hand, or null with an empty hand. */
    public static String held() {
        var player = MinecraftClient.getInstance().player;
        if (player == null || player.getMainHandStack().isEmpty()) return null;
        return shorten(Registries.ITEM.getId(player.getMainHandStack().getItem()).toString());
    }

    private static String shorten(String id) {
        return id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
    }
}
