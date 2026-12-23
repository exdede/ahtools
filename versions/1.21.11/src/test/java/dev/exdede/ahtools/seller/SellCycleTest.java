package dev.exdede.ahtools.seller;

import org.junit.jupiter.api.AfterEach;
import dev.exdede.ahtools.core.DelayRule;
import dev.exdede.ahtools.core.HeldStack;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class SellCycleTest {
    // These cases are the lines captured on one server, so they run against its preset.
    @BeforeEach
    void usePresetProfile() {
        ServerProfile.activate(ServerProfile.DONUTSMP);
    }

    @AfterEach
    void restoreDefaultProfile() {
        ServerProfile.activate(ServerProfile.STANDARD);
    }

    private final Map<Integer, HeldStack> hotbar = new HashMap<>();
    private final List<String> sent = new ArrayList<>();
    private final List<Integer> switched = new ArrayList<>();
    private final Map<Integer, HeldStack> inventory = new HashMap<>();
    private final List<int[]> swaps = new ArrayList<>();
    private boolean screenOpen;
    private boolean restockOn;
    private boolean onePerSlot;
    private boolean inventoryOpen;
    private boolean serverUndoes;
    private HeldStack cursor;
    private int clicks;
    private boolean gateAccepts = true;
    private int selected;
    private final List<String> logged = new ArrayList<>();
    private long sinceLastSend = 1_000_000L;

    private final SellEffects effects = new SellEffects() {
        @Override public Map<Integer, HeldStack> readHotbar() { return new HashMap<>(hotbar); }
        @Override public long ticksSinceLastSend(long tick) { return sinceLastSend; }
        @Override public int selectedSlot() { return selected; }
        @Override public void switchToSlot(int hotbarSlot) {
            switched.add(hotbarSlot);
            selected = hotbarSlot;
        }
        @Override public boolean submit(String command, DelayRule rule) {
            if (!gateAccepts) return false;
            sent.add(command);
            return true;
        }
        @Override public void log(String kind, String message) { logged.add(kind + " " + message); }
        @Override public Map<Integer, HeldStack> readMainInventory() { return new HashMap<>(inventory); }
        @Override public boolean screenOpen() { return screenOpen || inventoryOpen; }
        @Override public boolean inventoryOpen() { return inventoryOpen; }
        @Override public void openInventory() { inventoryOpen = true; }
        @Override public void closeInventory() { inventoryOpen = false; }
        @Override public HeldStack carried() { return cursor; }
        @Override public void aimAt(int slot, int ticks) {
            aimed = slot;
            if (ticks > 0) aims.add(ticks);
        }
        @Override public void clickSlot(int slot) {
            assertEquals(aimed, slot, "clicked a slot the cursor was not sent to");
            clicks++;
            if (serverUndoes) return;
            Map<Integer, HeldStack> side = slot <= 8 ? hotbar : inventory;
            HeldStack there = side.remove(slot);
            if (cursor != null) side.put(slot, cursor);
            cursor = there;
        }
        @Override public void placeOne(int slot) {
            assertEquals(aimed, slot, "clicked a slot the cursor was not sent to");
            clicks++;
            assertTrue(slot <= 8 && !hotbar.containsKey(slot), "put an item on top of another");
            hotbar.put(slot, new HeldStack(cursor.itemKey(), cursor.displayName(), 1));
            cursor = cursor.amount() == 1 ? null
                : new HeldStack(cursor.itemKey(), cursor.displayName(), cursor.amount() - 1);
        }
        @Override public void swapIntoHotbar(int inventorySlot, int hotbarSlot) {
            swaps.add(new int[] {inventorySlot, hotbarSlot});
            hotbar.put(hotbarSlot, inventory.remove(inventorySlot));
        }
    };

    private int aimed = -1;
    private final List<Integer> aims = new ArrayList<>();

    private final SellCycle cycle = new SellCycle(effects, new Random(5), () -> restockOn, () -> onePerSlot);

    private Preset preset(boolean validate, String expected) {
        return new Preset("Observer", expected, Preset.PricingMode.FIXED, 5000L, 0L, 0L, 0L,
            1_000_000L, DelayRule.Mode.FIXED, 25, 25, 40, 1500L, validate);
    }

    private void fill(int slot, String item) {
        hotbar.put(slot, new HeldStack(item, "Observer", 64));
    }

    @BeforeEach
    void reset() {
        hotbar.clear();
        inventory.clear();
        swaps.clear();
        screenOpen = false;
        restockOn = false;
        onePerSlot = false;
        inventoryOpen = false;
        serverUndoes = false;
        cursor = null;
        clicks = 0;
        sent.clear();
        switched.clear();
        gateAccepts = true;
        selected = 0;
        logged.clear();
        sinceLastSend = 1_000_000L;
    }

    /** Runs ticks from..to, both included. */
    private void run(long from, long to) {
        for (long tick = from; tick <= to; tick++) cycle.tick(tick);
    }

    @Test
    void startRefusesWhenValidationFindsAnUnexpectedItem() {
        fill(0, "minecraft:observer");
        fill(2, "minecraft:dirt");
        assertFalse(cycle.start(preset(true, "minecraft:observer"), 0L));
        assertFalse(cycle.running());
        assertTrue(cycle.lastError().contains("slot 3"), cycle.lastError());
        assertTrue(cycle.lastError().contains("minecraft:dirt"), cycle.lastError());
    }

    @Test
    void startAcceptsEmptySlotsDuringValidation() {
        fill(0, "minecraft:observer");
        fill(3, "minecraft:observer");
        assertTrue(cycle.start(preset(true, "minecraft:observer"), 0L));
        assertTrue(cycle.running());
    }

    @Test
    void startSkipsValidationWhenDisabled() {
        fill(0, "minecraft:dirt");
        assertTrue(cycle.start(preset(false, "minecraft:observer"), 0L));
    }

    @Test
    void aSlotNotInHandIsSelectedAndSettlesBeforeTheCommand() {
        fill(1, "minecraft:observer");
        cycle.start(preset(false, ""), 0L);
        cycle.tick(0L);
        assertEquals(SellCycle.Phase.WAIT_GATE, cycle.phase());

        cycle.tick(1L);
        assertEquals(List.of(1), switched);
        run(2L, SellCycle.HELD_SETTLE_TICKS);
        assertTrue(sent.isEmpty(), "sent before the server could know about the slot");

        cycle.tick(1L + SellCycle.HELD_SETTLE_TICKS);
        assertEquals(List.of(1), switched, "selected the same slot twice");
        assertEquals(List.of("/ah sell 5000"), sent);
        assertEquals(SellCycle.Phase.WAIT_RESULT, cycle.phase());
    }

    @Test
    void aSlotAlreadyInHandIsNotSelectedAgain() {
        fill(0, "minecraft:observer");
        cycle.start(preset(false, ""), 0L);
        run(0L, 1L);
        assertEquals(1, sent.size());
        assertTrue(switched.isEmpty(), "sent a slot packet along with the command");
    }

    @Test
    void scrollingAwayStartsTheSettleTimeOver() {
        fill(1, "minecraft:observer");
        cycle.start(preset(false, ""), 0L);
        run(0L, 4L);
        selected = 7;
        run(5L, 4L + SellCycle.HELD_SETTLE_TICKS);
        assertTrue(sent.isEmpty(), "sent while the scroll was still settling");
        assertEquals(List.of(1, 1), switched);
        run(5L + SellCycle.HELD_SETTLE_TICKS, 5L + SellCycle.HELD_SETTLE_TICKS);
        assertEquals(1, sent.size());
    }

    @Test
    void theHandIsLeftAloneUntilTheEndOfTheDelay() {
        fill(1, "minecraft:observer");
        cycle.start(preset(false, ""), 0L);
        cycle.tick(0L);
        sinceLastSend = 25L - SellCycle.HELD_SETTLE_TICKS - 1L;
        cycle.tick(1L);
        assertTrue(switched.isEmpty());
        sinceLastSend++;
        cycle.tick(2L);
        assertEquals(List.of(1), switched);
    }

    @Test
    void textAboveTheHotbarIsLoggedOnlyWhileWaitingForAnAnswer() {
        fill(0, "minecraft:observer");
        cycle.onOverlayLine("before");
        cycle.start(preset(false, ""), 0L);
        run(0L, 1L);
        cycle.onOverlayLine("You are in combat!");
        cycle.onOverlayLine("You are in combat!");
        assertEquals(SellCycle.Phase.WAIT_RESULT, cycle.phase());
        assertEquals(List.of("ACTIONBAR You are in combat!"),
            logged.stream().filter(line -> line.startsWith("ACTIONBAR")).toList());
    }

    @Test
    void onlySlotsHoldingThePresetItemAreSold() {
        hotbar.put(0, new HeldStack("minecraft:diamond_sword", "Diamond Sword", 1));
        fill(1, "minecraft:observer");
        cycle.start(preset(false, "observer"), 0L);
        run(0L, 6L);
        assertEquals(List.of(1), switched);
        assertEquals(1, sent.size());

        hotbar.remove(1);
        cycle.onChatLine("You listed 64 Observer for $ 5K", 7L);
        run(8L, 100L);
        assertEquals(1, sent.size(), "listed the sword");
        assertEquals(SellCycle.Phase.IDLE, cycle.phase());
    }

    @Test
    void anItemSwappedBeforeTheSendTickIsNeverSold() {
        fill(0, "minecraft:observer");
        cycle.start(preset(false, ""), 0L);
        cycle.tick(0L);
        hotbar.put(0, new HeldStack("minecraft:diamond_sword", "Diamond Sword", 1));
        cycle.tick(1L);
        assertTrue(sent.isEmpty());
        assertTrue(switched.isEmpty());
        assertEquals(SellCycle.Phase.IDLE, cycle.phase());
    }

    @Test
    void thePresetDelayIsServedBeforeSubmitting() {
        fill(0, "minecraft:observer");
        cycle.start(preset(false, ""), 0L);
        cycle.tick(0L);
        sinceLastSend = 24L;
        cycle.tick(1L);
        assertTrue(sent.isEmpty(), "sent before the preset's 25 tick delay");
        sinceLastSend = 25L;
        cycle.tick(2L);
        assertEquals(1, sent.size());
    }

    @Test
    void staysInWaitGateWhileTheGateRefuses() {
        fill(0, "minecraft:observer");
        cycle.start(preset(false, ""), 0L);
        cycle.tick(0L);
        gateAccepts = false;
        for (long tick = 1; tick < 50; tick++) cycle.tick(tick);
        assertEquals(SellCycle.Phase.WAIT_GATE, cycle.phase());
        assertTrue(sent.isEmpty());

        gateAccepts = true;
        cycle.tick(50L);
        assertEquals(SellCycle.Phase.WAIT_RESULT, cycle.phase());
    }

    @Test
    void listedOkRescansImmediately() {
        fill(0, "minecraft:observer");
        fill(1, "minecraft:observer");
        cycle.start(preset(false, ""), 0L);
        cycle.tick(0L);
        cycle.tick(1L);
        hotbar.remove(0);
        cycle.onChatLine("You listed 64 Observer for $ 5K", 2L);
        assertEquals(SellCycle.Phase.IDLE, cycle.phase());

        run(3L, 9L);
        assertEquals(List.of(1), switched);
        assertEquals(2, sent.size());
    }

    @Test
    void aTaxedListingLineKeepsTheSellerGoingPastTheFirstSale() {
        fill(0, "minecraft:filled_map");
        fill(1, "minecraft:filled_map");
        cycle.start(preset(false, ""), 0L);
        cycle.tick(0L);
        cycle.tick(1L);
        hotbar.remove(0);
        cycle.onChatLine("You listed 1 Map for $11K (+$220 tax)", 2L);
        assertEquals(SellCycle.Phase.IDLE, cycle.phase());
        run(3L, 9L);
        assertEquals(List.of(1), switched);
        assertEquals(2, sent.size());
        assertEquals(SellCycle.Phase.WAIT_RESULT, cycle.phase());
    }

    @Test
    void listingsFullParksAndTheReprobeWakesIt() {
        fill(0, "minecraft:observer");
        cycle.start(preset(false, ""), 0L);
        cycle.tick(0L);
        cycle.tick(1L);
        cycle.onChatLine("You have too many listed items!", 2L);
        assertEquals(SellCycle.Phase.WAIT_FOR_SALE, cycle.phase());

        cycle.tick(100L);
        assertEquals(1, sent.size(), "re-probed too early");

        cycle.tick(2L + SellCycle.REPROBE_INTERVAL_TICKS);
        assertEquals(2, sent.size(), "re-probe never fired");
        assertEquals(SellCycle.Phase.WAIT_RESULT, cycle.phase());
    }

    @Test
    void waitForSaleNeverStopsOnItsOwn() {
        fill(0, "minecraft:observer");
        cycle.start(preset(false, ""), 0L);
        cycle.tick(0L);
        cycle.tick(1L);
        cycle.onChatLine("You have too many listed items!", 2L);
        for (long tick = 3; tick < 3 + SellCycle.REPROBE_INTERVAL_TICKS - 1; tick++) cycle.tick(tick);
        assertNotEquals(SellCycle.Phase.STOPPED, cycle.phase());
    }

    @Test
    void saleWhileParkedGoesBackToScanning() {
        fill(0, "minecraft:observer");
        cycle.start(preset(false, ""), 0L);
        cycle.tick(0L);
        cycle.tick(1L);
        cycle.onChatLine("You have too many listed items!", 2L);
        cycle.onChatLine("Olrun bought your Observer for $5K", 3L);
        assertEquals(SellCycle.Phase.IDLE, cycle.phase());
    }

    @Test
    void invalidPriceStopsImmediately() {
        fill(0, "minecraft:observer");
        cycle.start(preset(false, ""), 0L);
        cycle.tick(0L);
        cycle.tick(1L);
        cycle.onChatLine("That is not a valid number.", 2L);
        assertEquals(SellCycle.Phase.STOPPED, cycle.phase());
        assertFalse(cycle.running());
        assertFalse(cycle.lastError().isEmpty());
    }

    @Test
    void noFeedbackRetriesOnceThenStops() {
        fill(0, "minecraft:observer");
        cycle.start(preset(false, ""), 0L);
        cycle.tick(0L);
        cycle.tick(1L);
        assertEquals(1, sent.size());

        cycle.tick(1L + SellCycle.RESULT_TIMEOUT_TICKS + 1);
        assertEquals(SellCycle.Phase.WAIT_GATE, cycle.phase());
        cycle.tick(1L + SellCycle.RESULT_TIMEOUT_TICKS + 2);
        assertEquals(2, sent.size(), "did not retry");

        long base = 1L + SellCycle.RESULT_TIMEOUT_TICKS + 2;
        cycle.tick(base + SellCycle.RESULT_TIMEOUT_TICKS + 1);
        assertEquals(SellCycle.Phase.STOPPED, cycle.phase());
        assertFalse(cycle.running());
    }

    @Test
    void anAnswerClearsTheMissedOneSoALaterProbeMayMissOnceToo() {
        fill(0, "minecraft:observer");
        cycle.start(preset(false, ""), 0L);
        run(0L, 1L);
        // One answer goes missing, the retry finds the listing book full.
        long retried = 1L + SellCycle.RESULT_TIMEOUT_TICKS + 2;
        run(2L, retried);
        assertEquals(2, sent.size());
        cycle.onChatLine("You have too many listed items.", retried);
        assertEquals(SellCycle.Phase.WAIT_FOR_SALE, cycle.phase());

        // The next probe goes unanswered as well: that is a first miss again.
        long probed = retried + SellCycle.REPROBE_INTERVAL_TICKS;
        run(retried + 1, probed + SellCycle.RESULT_TIMEOUT_TICKS + 1);
        assertTrue(cycle.running(), cycle.lastError());
        assertEquals(SellCycle.Phase.WAIT_GATE, cycle.phase());
    }

    @Test
    void cooldownLinesBetweenMissedAnswersDoNotKeepADeadSellerRunning() {
        fill(0, "minecraft:observer");
        cycle.start(preset(false, ""), 0L);
        long tick = 0L;
        // No answer ever comes, but every other wait sees the cooldown line of some other command.
        for (int wait = 0; wait < 20 && cycle.running(); wait++) {
            long end = tick + 3 * SellCycle.RESULT_TIMEOUT_TICKS;
            int before = sent.size();
            while (tick < end && cycle.running() && sent.size() == before) run(tick, ++tick);
            if (wait % 2 == 1) cycle.onChatLine("You need to wait another 3 seconds to execute a command", tick);
        }
        assertFalse(cycle.running(), "still running after " + sent.size() + " commands");
    }

    @Test
    void anEmptyHotbarJustWaits() {
        cycle.start(preset(false, ""), 0L);
        for (long tick = 0; tick < 100; tick++) cycle.tick(tick);
        assertEquals(SellCycle.Phase.IDLE, cycle.phase());
        assertTrue(sent.isEmpty());
    }

    @Test
    void anUnpriceablePresetNeverSends() {
        fill(0, "minecraft:observer");
        Preset broken = new Preset("Broken", "", Preset.PricingMode.RANDOM_RANGE, 0L, 5000L, 1000L, 100L,
            1_000_000L, DelayRule.Mode.FIXED, 25, 25, 40, 0L, false);
        cycle.start(broken, 0L);
        for (long tick = 0; tick < 50; tick++) cycle.tick(tick);
        assertTrue(sent.isEmpty());
        assertEquals(SellCycle.Phase.IDLE, cycle.phase());
    }

    @Test
    void aPriceOverThePresetCapStops() {
        fill(0, "minecraft:observer");
        Preset overCap = new Preset("Over", "", Preset.PricingMode.FIXED, 50_000L, 0L, 0L, 0L,
            10_000L, DelayRule.Mode.FIXED, 25, 25, 40, 0L, false);
        cycle.start(overCap, 0L);
        cycle.tick(0L);
        cycle.tick(1L);
        assertEquals(SellCycle.Phase.STOPPED, cycle.phase());
        assertTrue(sent.isEmpty());
    }

    @Test
    void stopHaltsEverythingAndTicksBecomeNoOps() {
        fill(0, "minecraft:observer");
        cycle.start(preset(false, ""), 0L);
        cycle.tick(0L);
        cycle.stop();
        assertFalse(cycle.running());
        assertEquals(SellCycle.Phase.IDLE, cycle.phase());
        for (long tick = 1; tick < 50; tick++) cycle.tick(tick);
        assertTrue(sent.isEmpty());
    }

    @Test
    void chatIsIgnoredWhileNotRunning() {
        cycle.onChatLine("That is not a valid number.", 1L);
        assertEquals(SellCycle.Phase.IDLE, cycle.phase());
    }

    @Test
    void aSaleOfAnOlderListingDoesNotEndTheWait() {
        fill(0, "minecraft:observer");
        cycle.start(preset(false, ""), 0L);
        cycle.tick(0L);
        cycle.tick(1L);
        cycle.onChatLine("Olrun bought your Observer for $5K", 2L);
        assertEquals(SellCycle.Phase.WAIT_RESULT, cycle.phase());
    }

    @Test
    void anEmptyHandPicksAgainAndRepeatedEmptyHandsStop() {
        fill(0, "minecraft:observer");
        cycle.start(preset(false, ""), 0L);
        long tick = 0L;
        for (int round = 1; round <= SellCycle.EMPTY_HAND_LIMIT; round++) {
            cycle.tick(tick++);
            cycle.tick(tick++);
            assertEquals(SellCycle.Phase.WAIT_RESULT, cycle.phase());
            cycle.onChatLine("You cannot sell air.", tick++);
            if (round < SellCycle.EMPTY_HAND_LIMIT) assertEquals(SellCycle.Phase.IDLE, cycle.phase());
        }
        assertEquals(SellCycle.Phase.STOPPED, cycle.phase());
        assertFalse(cycle.running());
    }

    @Test
    void aCooldownWaitsTheServersTimeAndDoesNotCountAsAFailure() {
        fill(0, "minecraft:observer");
        cycle.start(preset(false, ""), 0L);
        cycle.tick(0L);
        cycle.tick(1L);
        cycle.onChatLine("You need to wait another 2.5 seconds to execute a command", 2L);
        assertEquals(SellCycle.Phase.WAIT_GATE, cycle.phase());
        for (long tick = 3; tick < 52; tick++) cycle.tick(tick);
        assertEquals(1, sent.size(), "retried inside the server's cooldown");
        cycle.tick(52L);
        assertEquals(2, sent.size());

        // One no-response retry is still left after the cooldown.
        cycle.tick(52L + SellCycle.RESULT_TIMEOUT_TICKS + 1);
        assertEquals(SellCycle.Phase.WAIT_GATE, cycle.phase());
    }

    @Test
    void noAuctionCommandOnThisServerStops() {
        fill(0, "minecraft:observer");
        cycle.start(preset(false, ""), 0L);
        cycle.tick(0L);
        cycle.tick(1L);
        cycle.onChatLine("This command does not exist", 2L);
        assertEquals(SellCycle.Phase.STOPPED, cycle.phase());
    }

    private void stock(int slot) { inventory.put(slot, new HeldStack("minecraft:observer", "Observer", 64)); }

    @Test
    void restockMovesTheNextStackIntoTheFirstEmptyHotbarSlot() {
        restockOn = true;
        hotbar.put(0, new HeldStack("minecraft:dirt", "Dirt", 1));
        stock(12);
        cycle.start(preset(false, "observer"), 0L);
        cycle.tick(0L);
        assertEquals(1, swaps.size());
        assertArrayEquals(new int[] {12, 1}, swaps.get(0));
    }

    @Test
    void restockWaitsFourToTwelveTicksBetweenClicksAndOneClickPerTick() {
        restockOn = true;
        stock(12);
        stock(13);
        cycle.start(preset(false, "observer"), 0L);
        cycle.tick(0L);                       // click 1, hotbar slot 0 now filled
        assertEquals(1, swaps.size());
        hotbar.clear();                       // pretend it was sold at once
        for (long t = 1; t < 4; t++) cycle.tick(t);
        assertEquals(1, swaps.size(), "clicked inside the 4 tick wait");
        for (long t = 4; t <= 13; t++) cycle.tick(t);
        assertEquals(2, swaps.size(), "no second click after the wait ran out");
    }

    @Test
    void restockDoesNothingWhileAScreenIsOpen() {
        restockOn = true;
        stock(12);
        screenOpen = true;
        cycle.start(preset(false, "observer"), 0L);
        for (long t = 0; t < 50; t++) cycle.tick(t);
        assertTrue(swaps.isEmpty());
        screenOpen = false;
        cycle.tick(50L);
        assertEquals(1, swaps.size());
    }

    @Test
    void restockIsOffUnlessEnabled() {
        stock(12);
        cycle.start(preset(false, "observer"), 0L);
        for (long t = 0; t < 50; t++) cycle.tick(t);
        assertTrue(swaps.isEmpty());
    }

    @Test
    void restockNeedsAnEmptyHotbarSlotAndAMatchingStack() {
        restockOn = true;
        for (int i = 0; i <= 8; i++) hotbar.put(i, new HeldStack("minecraft:dirt", "Dirt", 1));
        stock(12);
        cycle.start(preset(false, "observer"), 0L);
        for (long t = 0; t < 30; t++) cycle.tick(t);
        assertTrue(swaps.isEmpty(), "would have swapped a stranger out of the hotbar");

        hotbar.remove(4);
        inventory.clear();
        inventory.put(12, new HeldStack("minecraft:dirt", "Dirt", 1));
        for (long t = 30; t < 60; t++) cycle.tick(t);
        assertTrue(swaps.isEmpty(), "moved a stack the preset does not name");
    }

    @Test
    void restockDoesNotRunWhenTheHotbarAlreadyHoldsTheItem() {
        restockOn = true;
        fill(0, "minecraft:observer");
        stock(12);
        cycle.start(preset(false, "observer"), 0L);
        cycle.tick(0L);
        assertTrue(swaps.isEmpty());
        assertEquals(SellCycle.Phase.WAIT_GATE, cycle.phase());
    }

    @Test
    void afterRestockTheNormalSellFollows() {
        restockOn = true;
        stock(12);
        cycle.start(preset(false, "observer"), 0L);
        cycle.tick(0L);
        cycle.tick(1L);
        assertEquals(SellCycle.Phase.WAIT_GATE, cycle.phase());
        cycle.tick(2L);
        assertEquals(List.of("/ah sell 5000"), sent);
    }

    private void spreadOn() {
        restockOn = true;
        onePerSlot = true;
    }

    private static HeldStack maps(int amount) { return new HeldStack("minecraft:filled_map", "Map", amount); }

    private int[] hotbarAmounts() {
        int[] amounts = new int[9];
        hotbar.forEach((slot, held) -> amounts[slot] = held.amount());
        return amounts;
    }

    /** Starts the seller and runs it until the restock has closed the inventory again. */
    private void spread() {
        cycle.start(preset(false, "filled_map"), 0L);
        cycle.tick(0L);
        assertTrue(inventoryOpen, "works with the inventory open");
        for (long t = 1; t < 600 && inventoryOpen; t++) cycle.tick(t);
        assertFalse(inventoryOpen);
        assertNull(cursor, "left something on the cursor");
        assertTrue(sent.isEmpty());
    }

    @Test
    void spreadPutsOneMapInEachSlotAndTheRestBack() {
        spreadOn();
        inventory.put(20, maps(15));
        spread();
        assertArrayEquals(new int[] {1, 1, 1, 1, 1, 1, 1, 1, 1}, hotbarAmounts());
        assertEquals(6, inventory.get(20).amount());
    }

    @Test
    void spreadGoesOnWithTheNextStackAndLeavesOtherItemsAlone() {
        spreadOn();
        hotbar.put(1, new HeldStack("minecraft:furnace", "Furnace", 3));
        inventory.put(12, maps(2));
        inventory.put(13, new HeldStack("minecraft:dirt", "Dirt", 9));
        inventory.put(29, maps(2));
        spread();
        assertArrayEquals(new int[] {1, 3, 1, 1, 1, 0, 0, 0, 0}, hotbarAmounts());
        assertEquals("minecraft:furnace", hotbar.get(1).itemKey());
        assertEquals(9, inventory.get(13).amount());
    }

    @Test
    void aStackAlreadyInTheHotbarIsSpreadInsteadOfSold() {
        spreadOn();
        hotbar.put(0, maps(4));
        spread();
        assertArrayEquals(new int[] {1, 1, 1, 1, 0, 0, 0, 0, 0}, hotbarAmounts());
    }

    @Test
    void aStackWithNowhereToSpreadStopsTheSeller() {
        spreadOn();
        for (int i = 1; i <= 8; i++) hotbar.put(i, new HeldStack("minecraft:dirt", "Dirt", 1));
        hotbar.put(0, maps(4));
        cycle.start(preset(false, "filled_map"), 0L);
        run(0, 60);
        assertTrue(sent.isEmpty(), "sold four maps for the price of one");
        assertTrue(cycle.lastError().contains("slot 1"), cycle.lastError());
        assertFalse(inventoryOpen);
    }

    @Test
    void closingTheInventoryStopsTheSellerAndStoppingClosesTheInventory() {
        spreadOn();
        inventory.put(20, maps(15));
        cycle.start(preset(false, "filled_map"), 0L);
        run(0, 20);
        inventoryOpen = false;
        cycle.tick(21L);
        assertFalse(cycle.running());
        assertEquals(SellCycle.Phase.STOPPED, cycle.phase());

        cursor = null;
        hotbar.clear();
        inventory.put(20, maps(15));
        cycle.start(preset(false, "filled_map"), 100L);
        run(100, 120);
        assertTrue(inventoryOpen);
        cycle.stop();
        assertFalse(inventoryOpen);
    }

    @Test
    void spreadGivesUpWhenTheServerUndoesEveryClick() {
        spreadOn();
        serverUndoes = true;
        inventory.put(20, maps(15));
        cycle.start(preset(false, "filled_map"), 0L);
        run(0, 1000);
        assertFalse(cycle.running());
        assertFalse(inventoryOpen);
        assertEquals(SellCycle.RESTOCK_CLICK_LIMIT, clicks);
    }

    @Test
    void theCursorIsSentAheadWithExactlyTheWaitThatIsLeft() {
        spreadOn();
        inventory.put(20, maps(15));
        cycle.start(preset(false, "filled_map"), 0L);
        cycle.tick(0L);
        assertEquals(20, aimed, "not aimed at the first stack on opening");
        long due = aims.get(0);
        for (long t = 1; t < due; t++) cycle.tick(t);
        assertEquals(0, clicks);
        cycle.tick(due);
        assertEquals(1, clicks, "the cursor changed the click timing");
        assertEquals(0, aimed, "not aimed at the first empty hotbar slot");
    }

    @Test
    void afterSpreadingItSellsOneMapAtATime() {
        spreadOn();
        inventory.put(20, maps(2));
        spread();
        run(600, 640);
        assertEquals(List.of("/ah sell 5000"), sent);
        assertEquals(1, hotbar.get(selected).amount());
    }

    @Test
    void saysSoWhenNothingInTheHotbarMatches() {
        fill(0, "minecraft:filled_map");
        assertTrue(cycle.start(preset(false, "map"), 0L));
        cycle.tick(1L);
        assertTrue(cycle.missingItem());
        assertTrue(sent.isEmpty());
        hotbar.put(3, new HeldStack("minecraft:map", "Empty Map", 1));
        assertFalse(cycle.missingItem());
    }

    @Test
    void refusesToStartOnPricesThatCanNeverSell() {
        fill(0, "minecraft:filled_map");
        Preset backwards = new Preset("maps", "filled_map", Preset.PricingMode.RANDOM_RANGE, 5000L, 20_000L, 3_000L,
            1_000L, 1_000_000L, DelayRule.Mode.FIXED, 25, 25, 40, 0L, false);
        assertFalse(cycle.start(backwards, 0L));
        assertFalse(cycle.running());
        assertFalse(cycle.lastError().isEmpty());
    }
}
