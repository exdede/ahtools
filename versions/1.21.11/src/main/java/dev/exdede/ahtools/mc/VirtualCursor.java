package dev.exdede.ahtools.mc;

import dev.exdede.ahtools.core.CursorPath;
import dev.exdede.ahtools.core.HotbarScan;
import dev.exdede.ahtools.mixin.ContainerScreenAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.screen.slot.Slot;
import org.lwjgl.glfw.GLFW;

import java.util.Random;

/**
 * The cursor drawn on the inventory screen while restock works, gliding from
 * slot to slot. The screen is told the mouse is where this cursor is, so the
 * slot highlight and the carried stack follow it. It is display only: the
 * clicks name their slot themselves and the real mouse is never moved.
 *
 * Moving the real mouse hands the screen back to the player.
 */
public final class VirtualCursor {
    /** How far the real mouse may jitter, in GUI pixels, before it counts as the player's. */
    private static final int REAL_MOUSE_SLACK = 3;

    /** The pointer, one string per row: X is the outline, o is the fill. */
    private static final String[] POINTER = {
        "X",
        "XX",
        "XoX",
        "XooX",
        "XoooX",
        "XooooX",
        "XoooooX",
        "XooXXXX",
        "XoX",
        "XX",
    };

    private static final Random RNG = new Random();

    private static InventoryScreen screen;
    private static CursorPath path;
    private static int aimedSlot;
    private static boolean realMouseKnown;
    private static int realX;
    private static int realY;

    private VirtualCursor() {}

    /** Takes over the screen restock has just opened, starting in its middle as the game's mouse does. */
    public static void start(InventoryScreen opened) {
        screen = opened;
        path = new CursorPath(opened.width / 2f, opened.height / 2f);
        aimedSlot = -1;
        realMouseKnown = false;
        setCursorMode(GLFW.GLFW_CURSOR_HIDDEN);
    }

    public static void aimAt(int inventorySlot, int ticks) {
        if (screen == null || inventorySlot == aimedSlot) return;
        aimedSlot = inventorySlot;
        int menuSlot = inventorySlot <= HotbarScan.LAST_SLOT ? 36 + inventorySlot : inventorySlot;
        Slot slot = screen.getScreenHandler().getSlot(menuSlot);
        ContainerScreenAccessor at = (ContainerScreenAccessor) screen;
        path.aim(at.ahtools$leftPos() + slot.x + 8, at.ahtools$topPos() + slot.y + 8,
            now(), ticks * 50L, RNG);
    }

    /** Lets go of the screen. Safe to call at any time. */
    public static void end() {
        if (screen == null) return;
        screen = null;
        path = null;
        // A grabbed mouse is already hidden by the game, and showing it would undo that.
        if (!MinecraftClient.getInstance().mouse.isCursorLocked()) setCursorMode(GLFW.GLFW_CURSOR_NORMAL);
    }

    /** Called every tick: the screen can be closed or replaced by someone else. */
    public static void tick() {
        if (screen != null && MinecraftClient.getInstance().currentScreen != screen) end();
    }

    /**
     * Where the screen being drawn should think the mouse is, as x and y, or
     * null to leave the real mouse in charge.
     */
    public static int[] override(Screen drawing, int mouseX, int mouseY) {
        if (screen == null || drawing != screen) return null;
        if (!realMouseKnown) {
            realMouseKnown = true;
            realX = mouseX;
            realY = mouseY;
        } else if (Math.abs(mouseX - realX) > REAL_MOUSE_SLACK || Math.abs(mouseY - realY) > REAL_MOUSE_SLACK) {
            end();
            return null;
        }
        long now = now();
        return new int[] {Math.round(path.x(now)), Math.round(path.y(now))};
    }

    public static void draw(DrawContext context, int x, int y) {
        context.createNewRootLayer();
        for (int row = 0; row < POINTER.length; row++) {
            for (int column = 0; column < POINTER[row].length(); column++) {
                int color = POINTER[row].charAt(column) == 'X' ? 0xFF000000 : 0xFFFFFFFF;
                context.fill(x + column, y + row, x + column + 1, y + row + 1, color);
            }
        }
    }

    private static void setCursorMode(int mode) {
        GLFW.glfwSetInputMode(MinecraftClient.getInstance().getWindow().getHandle(), GLFW.GLFW_CURSOR, mode);
    }

    private static long now() {
        return System.nanoTime() / 1_000_000L;
    }
}
