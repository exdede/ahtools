package dev.exdede.ahtools.core;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RestockTest {
    private static HeldStack stack(String key) { return new HeldStack(key, key, 64); }

    @Test
    void sourceIsTheFirstMatchingMainInventorySlot() {
        Map<Integer, HeldStack> inv = new HashMap<>();
        inv.put(10, stack("minecraft:dirt"));
        inv.put(14, stack("minecraft:observer"));
        inv.put(20, stack("minecraft:observer"));
        assertEquals(14, Restock.sourceSlot(inv, "observer"));
        assertEquals(14, Restock.sourceSlot(inv, "minecraft:observer"));
    }

    @Test
    void sourceIgnoresHotbarArmorAndOutOfRangeSlots() {
        Map<Integer, HeldStack> inv = new HashMap<>();
        inv.put(3, stack("minecraft:observer"));
        inv.put(36, stack("minecraft:observer"));
        inv.put(8, stack("minecraft:observer"));
        assertNull(Restock.sourceSlot(inv, "observer"));
        inv.put(35, stack("minecraft:observer"));
        assertEquals(35, Restock.sourceSlot(inv, "observer"));
    }

    @Test
    void blankExpectedItemNeverMovesAnything() {
        Map<Integer, HeldStack> inv = Map.of(10, stack("minecraft:dirt"));
        assertNull(Restock.sourceSlot(inv, ""));
        assertNull(Restock.sourceSlot(inv, null));
    }

    @Test
    void emptyStacksDoNotCount() {
        Map<Integer, HeldStack> inv = Map.of(10, new HeldStack("minecraft:observer", "Observer", 0));
        assertNull(Restock.sourceSlot(inv, "observer"));
    }

    @Test
    void targetIsTheFirstEmptyHotbarSlot() {
        Map<Integer, HeldStack> hotbar = new HashMap<>();
        hotbar.put(0, stack("minecraft:dirt"));
        hotbar.put(1, stack("minecraft:dirt"));
        assertEquals(2, Restock.emptyHotbarSlot(hotbar));
        for (int i = 2; i <= 8; i++) hotbar.put(i, stack("minecraft:dirt"));
        assertNull(Restock.emptyHotbarSlot(hotbar));
    }

    @Test
    void waitIsFourToTwelveTicks() {
        java.util.Random rng = new java.util.Random(1);
        boolean sawMin = false, sawMax = false;
        for (int i = 0; i < 2000; i++) {
            int w = Restock.waitTicks(rng);
            assertTrue(w >= 4 && w <= 12, "wait " + w);
            sawMin |= w == 4;
            sawMax |= w == 12;
        }
        assertTrue(sawMin && sawMax);
    }

    @Test
    void switchingOnNeedsTheWarningOnlyOnce() {
        assertEquals(Restock.Toggle.OFF, Restock.toggle(true, true));
        assertEquals(Restock.Toggle.OFF, Restock.toggle(true, false));
        assertEquals(Restock.Toggle.ASK, Restock.toggle(false, false));
        assertEquals(Restock.Toggle.ON, Restock.toggle(false, true));
    }
}
