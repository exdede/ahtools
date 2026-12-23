package dev.exdede.ahtools.seller;

import dev.exdede.ahtools.core.DelayRule;
import dev.exdede.ahtools.core.HeldStack;
import dev.exdede.ahtools.core.HotbarScan;
import dev.exdede.ahtools.core.Restock;

import java.util.Map;
import java.util.Random;
import java.util.function.BooleanSupplier;

/**
 * The seller's state machine.
 *
 * IDLE reads the live hotbar every tick and never remembers a slot list, since
 * a successful listing empties the slot it sold from. It only picks a slot
 * holding the preset's item; anything else in the hotbar is left alone.
 *
 * WAIT_GATE is where the preset's delay is served, and the command is built
 * only once it is over. "/ah sell" lists whatever is in hand at the moment
 * the server reads it, so the slot is selected first and has to stay selected
 * for {@link #HELD_SETTLE_TICKS} before the command goes out, and both the slot
 * and its item are checked again in the tick that sends. A scroll of the mouse
 * wheel in between starts that wait over instead of listing a sword at the
 * price of a map. A slot that is already in hand is not selected again: a slot
 * packet right next to the command leaves the server to sort out the order.
 * DonutSMP also leaves the command unanswered when a stack is in the hand.
 *
 * RESTOCK spreads stacks over the empty hotbar slots, one item in each, with
 * the inventory screen open and one click per step. Every step looks at the
 * live slots and the cursor instead of following a list made up front, so a
 * click the server corrects does not derail it. Closing the inventory by hand
 * stops the seller, which is also how a player takes over.
 *
 * WAIT_FOR_SALE deliberately never times out into STOPPED. A full listing book
 * with slow buyers is a normal market state, not a fault, and buyers arrive in
 * waves, so giving up after a few minutes would miss a flood that lands much
 * later. It wakes on either a sale line or a periodic re-probe. The re-probe is
 * required rather than optional because simultaneous sales get collapsed into
 * one aggregate line, so individual sale lines are missed exactly when the
 * market is moving fastest. One probe every few minutes carries no rate risk.
 *
 * STOPPED is only the "something is broken" path: a price the server refuses,
 * a price the local caps refuse, no /ah on this server, a hand the server keeps
 * calling empty, or no chat response at all after the retry.
 */
public final class SellCycle {
    public enum Phase { IDLE, RESTOCK, WAIT_GATE, WAIT_RESULT, WAIT_FOR_SALE, STOPPED }

    /** How long to wait for any chat response after sending, in ticks (8 seconds). */
    public static final long RESULT_TIMEOUT_TICKS = 160L;
    /** How often to re-probe while parked on a full listing book, in ticks (3 minutes). */
    public static final long REPROBE_INTERVAL_TICKS = 3600L;
    public static final int NO_FEEDBACK_RETRY_LIMIT = 1;
    /** How long the slot must have been in hand before a command is sent, in ticks (a quarter second). */
    public static final long HELD_SETTLE_TICKS = 5L;
    /** More clicks than filling an empty hotbar can take; past it the server is undoing them. */
    public static final int RESTOCK_CLICK_LIMIT = 40;
    /** "You cannot sell air." this many times in a row means the hotbar and the server disagree. */
    public static final int EMPTY_HAND_LIMIT = 3;

    /**
     * What the gate is told. The preset's own delay has already been served
     * here before submitting, so the gate only has to hold its floor, and it
     * sends in the same tick.
     */
    private static final DelayRule SEND_NOW = DelayRule.fixed(DelayRule.MIN_DELAY_TICKS);

    private final SellEffects effects;
    private final Random rng;
    private final BooleanSupplier restockOn;
    private final BooleanSupplier onePerSlot;

    private boolean running;
    private Phase phase = Phase.IDLE;
    private Preset preset;
    private String lastError = "";

    private int currentSlot = -1;
    private String currentItemKey;
    private long currentPrice;
    private long waitTicks;
    private long cooldownUntilTick;
    private long phaseStartedAtTick;
    private long lastReprobeAtTick;
    private int noFeedbackRetries;
    private int emptyHandStreak;
    private long restockAfterTick;
    private int restockSource = -1;
    private int restockClicks;
    private int heldSlot = -1;
    private long heldSinceTick = Long.MIN_VALUE / 2;
    private String lastOverlay = "";

    public SellCycle(SellEffects effects, Random rng) {
        this(effects, rng, () -> false);
    }

    public SellCycle(SellEffects effects, Random rng, BooleanSupplier restockOn) {
        this(effects, rng, restockOn, () -> false);
    }

    public SellCycle(SellEffects effects, Random rng, BooleanSupplier restockOn, BooleanSupplier onePerSlot) {
        this.effects = effects;
        this.rng = rng;
        this.restockOn = restockOn;
        this.onePerSlot = onePerSlot;
    }

    public boolean running() { return running; }
    public Phase phase() { return phase; }
    public String lastError() { return lastError; }
    public long currentPrice() { return currentPrice; }
    public int currentSlot() { return currentSlot; }
    public Preset preset() { return preset; }

    /**
     * Arms the cycle. Hotbar validation runs here, once, and only here: a
     * player who picks something up mid-run should not silently halt the
     * seller, which is why nothing re-validates during the run. Items that do
     * not match are skipped by IDLE instead.
     *
     * @return false when validation refused the start; see {@link #lastError()}.
     */
    public boolean start(Preset preset, long tick) {
        this.preset = preset;
        this.lastError = "";
        if (preset.validateHotbar()) {
            HotbarScan.Violation violation = HotbarScan.validate(effects.readHotbar(), preset.expectedItem());
            if (violation != null) {
                lastError = "hotbar slot " + (violation.slot() + 1) + " holds " + violation.itemKey()
                    + ", expected " + preset.expectedItem();
                effects.log("ERROR", lastError);
                running = false;
                phase = Phase.IDLE;
                return false;
            }
        }
        if (!PricingStrategy.usable(preset)) {
            lastError = "check the prices: they must be above 0, and the maximum not below the minimum";
            effects.log("ERROR", lastError);
            running = false;
            phase = Phase.IDLE;
            return false;
        }
        running = true;
        phase = Phase.IDLE;
        currentSlot = -1;
        currentItemKey = null;
        currentPrice = 0L;
        noFeedbackRetries = 0;
        emptyHandStreak = 0;
        cooldownUntilTick = 0L;
        restockAfterTick = 0L;
        phaseStartedAtTick = tick;
        effects.log("STATE", "seller started with preset " + preset.name());
        return true;
    }

    public void stop() {
        if (phase == Phase.RESTOCK) effects.closeInventory();
        running = false;
        phase = Phase.IDLE;
        currentSlot = -1;
        currentItemKey = null;
        noFeedbackRetries = 0;
        emptyHandStreak = 0;
        effects.log("STATE", "seller stopped");
    }

    public void tick(long tick) {
        trackHeldSlot(tick);
        if (!running || preset == null) return;
        switch (phase) {
            case IDLE -> tickIdle(tick);
            case RESTOCK -> tickRestock(tick);
            case WAIT_GATE -> tickWaitGate(tick);
            case WAIT_RESULT -> tickWaitResult(tick);
            case WAIT_FOR_SALE -> tickWaitForSale(tick);
            case STOPPED -> { }
        }
    }

    /** Runs whether or not the seller does, so a slot changed just before the start counts too. */
    private void trackHeldSlot(long tick) {
        int selected = effects.selectedSlot();
        if (selected == heldSlot) return;
        // The very first look says nothing about when the slot was chosen.
        if (heldSlot >= 0) heldSinceTick = tick;
        heldSlot = selected;
    }

    /** True while idle only because nothing in the hotbar matches the preset's item. */
    public boolean missingItem() {
        return running && phase == Phase.IDLE
            && HotbarScan.firstMatchingSlot(effects.readHotbar(), preset.expectedItem()) == null;
    }

    private void tickIdle(long tick) {
        Map<Integer, HeldStack> hotbar = effects.readHotbar();
        boolean spread = restockOn.getAsBoolean() && onePerSlot.getAsBoolean() && !preset.expectedItem().isBlank();
        Integer slot = spread ? Restock.singleSlot(hotbar, preset.expectedItem())
            : HotbarScan.firstMatchingSlot(hotbar, preset.expectedItem());
        if (slot == null) {
            if (spread) startSpreading(tick, hotbar);
            else tryRestock(tick);
            return;
        }
        Long price = PricingStrategy.resolve(preset, rng);
        if (price == null) return;
        currentSlot = slot;
        currentItemKey = hotbar.get(slot).itemKey();
        currentPrice = price;
        noFeedbackRetries = 0;
        effects.log("ITEM", "picked hotbar slot " + slot + " (" + currentItemKey + ") at " + price);
        enterWaitGate(tick);
    }

    /** One container click per attempt, then a random 4 to 12 tick pause; never while a screen is open. */
    private void tryRestock(long tick) {
        if (!restockOn.getAsBoolean() || tick < restockAfterTick || effects.screenOpen()) return;
        Integer source = Restock.sourceSlot(effects.readMainInventory(), preset.expectedItem());
        Integer target = Restock.emptyHotbarSlot(effects.readHotbar());
        if (source == null || target == null) return;
        effects.swapIntoHotbar(source, target);
        restockAfterTick = tick + Restock.waitTicks(rng);
        effects.log("ITEM", "restock: inventory slot " + source + " to hotbar slot " + target);
    }

    private void startSpreading(long tick, Map<Integer, HeldStack> hotbar) {
        if (tick < restockAfterTick || effects.screenOpen()) return;
        if (Restock.spreadSource(hotbar, effects.readMainInventory(), preset.expectedItem()) == null) {
            Integer stacked = Restock.stackedSlot(hotbar, preset.expectedItem());
            if (stacked != null) {
                stopWithError("hotbar slot " + (stacked + 1) + " holds a stack, empty another hotbar slot to spread it");
            }
            return;
        }
        effects.openInventory();
        effects.log("ITEM", "restock: opened the inventory");
        phase = Phase.RESTOCK;
        restockSource = -1;
        restockClicks = 0;
        restockAfterTick = tick + Restock.waitTicks(rng);
        aimAtNextStep(tick);
    }

    /** One step: take a stack, put one of it down, put the rest back, or close when nothing is left to do. */
    private void tickRestock(long tick) {
        if (!effects.inventoryOpen()) {
            stopWithError("the inventory was closed while restocking");
            return;
        }
        if (tick < restockAfterTick) return;
        restockAfterTick = tick + Restock.waitTicks(rng);

        RestockStep step = nextRestockStep();
        if (step == null) {
            effects.closeInventory();
            effects.log("ITEM", "restock: done");
            phase = Phase.IDLE;
            return;
        }
        boolean taking = effects.carried() == null;
        if (!countRestockClick()) return;
        // Normally the cursor is already on its way here. This catches it up
        // when the server changed the slots after it set off.
        effects.aimAt(step.slot(), 0);
        if (step.oneItem()) {
            effects.placeOne(step.slot());
        } else {
            if (taking) restockSource = step.slot();
            effects.clickSlot(step.slot());
            if (taking) effects.log("ITEM", "restock: took the stack from inventory slot " + step.slot());
        }
        aimAtNextStep(tick);
    }

    /** A click on one slot: a right click putting one item down, or a left click moving the whole stack. */
    private record RestockStep(int slot, boolean oneItem) {}

    /** What the live slots and cursor ask for next, or null when there is nothing left to do. */
    private RestockStep nextRestockStep() {
        Map<Integer, HeldStack> hotbar = effects.readHotbar();
        HeldStack carried = effects.carried();
        if (carried == null) {
            Integer source = Restock.spreadSource(hotbar, effects.readMainInventory(), preset.expectedItem());
            return source == null ? null : new RestockStep(source, false);
        }
        // A stack that came from the hotbar leaves its last item where it was.
        boolean fromHotbar = restockSource <= HotbarScan.LAST_SLOT;
        if (fromHotbar) hotbar.put(restockSource, carried);
        Integer target = fromHotbar && carried.amount() == 1 ? null : Restock.emptyHotbarSlot(hotbar);
        return target != null ? new RestockStep(target, true) : new RestockStep(restockSource, false);
    }

    private void aimAtNextStep(long tick) {
        RestockStep next = nextRestockStep();
        if (next != null) effects.aimAt(next.slot(), (int) (restockAfterTick - tick));
    }

    private boolean countRestockClick() {
        if (++restockClicks <= RESTOCK_CLICK_LIMIT) return true;
        effects.closeInventory();
        stopWithError("the server keeps undoing the restock");
        return false;
    }

    private void enterWaitGate(long tick) {
        waitTicks = preset.delayRule().nextDelayTicks(rng);
        phase = Phase.WAIT_GATE;
        phaseStartedAtTick = tick;
    }

    private void tickWaitGate(long tick) {
        long left = Math.max(waitTicks - effects.ticksSinceLastSend(tick), cooldownUntilTick - tick);
        // The hand is taken only for the last moment of the delay, not for all of it.
        if (left > HELD_SETTLE_TICKS) return;

        HeldStack held = effects.readHotbar().get(currentSlot);
        if (held == null || held.amount() <= 0 || !held.itemKey().equals(currentItemKey)) {
            effects.log("ITEM", "slot " + currentSlot + " changed before sending, picking again");
            phase = Phase.IDLE;
            return;
        }
        if (heldSlot != currentSlot) {
            effects.switchToSlot(currentSlot);
            trackHeldSlot(tick);
            return;
        }
        if (left > 0 || tick - heldSinceTick < HELD_SETTLE_TICKS) return;

        String command;
        try {
            command = SellCommand.sell(currentPrice, preset.maxPriceCap());
        }
        catch (IllegalArgumentException e) {
            stopWithError("refusing to send: " + e.getMessage());
            return;
        }
        if (!effects.submit(command, SEND_NOW)) return;
        lastOverlay = "";
        effects.log("COMMAND", command);
        phase = Phase.WAIT_RESULT;
        phaseStartedAtTick = tick;
    }

    private void tickWaitResult(long tick) {
        if (tick - phaseStartedAtTick <= RESULT_TIMEOUT_TICKS) return;
        noFeedbackRetries++;
        if (noFeedbackRetries > NO_FEEDBACK_RETRY_LIMIT) {
            stopWithError("the server did not answer, tried " + noFeedbackRetries + " times");
            return;
        }
        effects.log("ERROR", "no chat response, retrying");
        enterWaitGate(tick);
    }

    private void tickWaitForSale(long tick) {
        if (tick - lastReprobeAtTick < REPROBE_INTERVAL_TICKS) return;
        lastReprobeAtTick = tick;
        effects.log("STATE", "re-probing a full listing book");
        enterWaitGate(tick);
        tickWaitGate(tick);
    }

    private void stopWithError(String message) {
        lastError = message;
        effects.log("ERROR", message);
        phase = Phase.STOPPED;
        running = false;
    }

    /**
     * Text the server shows above the hotbar. It decides nothing; it is only
     * logged while a command waits for its answer, because a refusal shown
     * there appears nowhere else.
     */
    public void onOverlayLine(String line) {
        if (phase != Phase.WAIT_RESULT || line.equals(lastOverlay)) return;
        lastOverlay = line;
        effects.log("ACTIONBAR", line);
    }

    /** Fed every chat line while the mod runs. Ignored unless the cycle is waiting on one. */
    public void onChatLine(String line, long tick) {
        if (!running) return;
        ChatSignals.Kind kind = ChatSignals.classify(line);
        if (kind == ChatSignals.Kind.NONE) return;

        if (phase == Phase.WAIT_RESULT) {
            switch (kind) {
                case LISTINGS_FULL -> {
                    effects.log("CHAT", line);
                    emptyHandStreak = 0;
                    // The next probe can come hours after a miss and must not be
                    // blamed for it. Not on a cooldown: that line can answer
                    // another command, and a dead seller would never stop.
                    noFeedbackRetries = 0;
                    phase = Phase.WAIT_FOR_SALE;
                    lastReprobeAtTick = tick;
                }
                case LISTED_OK -> {
                    effects.log("CHAT", line);
                    emptyHandStreak = 0;
                    phase = Phase.IDLE;
                }
                // A sale of an older listing says nothing about the one in
                // flight, so the wait for its own answer carries on.
                case SALE -> effects.log("CHAT", line);
                case CANNOT_SELL_AIR -> {
                    effects.log("CHAT", line);
                    emptyHandStreak++;
                    if (emptyHandStreak >= EMPTY_HAND_LIMIT) {
                        stopWithError("the server keeps saying the hand is empty");
                    }
                    else {
                        phase = Phase.IDLE;
                    }
                }
                case COOLDOWN -> {
                    effects.log("CHAT", line);
                    cooldownUntilTick = tick + ChatSignals.cooldownTicks(line);
                    phase = Phase.WAIT_GATE;
                    waitTicks = 0L;
                    phaseStartedAtTick = tick;
                }
                case INVALID_PRICE -> stopWithError(line);
                case COMMAND_UNAVAILABLE -> stopWithError("/ah is not available here: " + line);
                default -> { }
            }
        }
        else if (phase == Phase.WAIT_FOR_SALE) {
            switch (kind) {
                case SALE, LISTED_OK -> {
                    effects.log("CHAT", line);
                    phase = Phase.IDLE;
                }
                case LISTINGS_FULL -> lastReprobeAtTick = tick;
                default -> { }
            }
        }
    }
}
