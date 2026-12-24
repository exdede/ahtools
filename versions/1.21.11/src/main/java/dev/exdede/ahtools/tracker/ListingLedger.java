package dev.exdede.ahtools.tracker;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.exdede.ahtools.AhToolsMod;
import dev.exdede.ahtools.config.JsonFiles;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Remembers what was listed so a later sale line can be turned into a real
 * quantity and a real cost.
 *
 * This exists because of one structural fact about the chat: a sale line
 * carries no quantity. "bought your Map for $15K" is one listing sold at its
 * listed total, and that listing may have held 1 item or 64. The listing
 * confirmation line is the only place the count ever appears, so it has to be
 * captured when it happens and matched up later.
 *
 * Matching goes by item display name and total price, which is what both lines
 * carry, oldest first. Two different items can share a name (every filled map
 * is a "Map"), and then only the price says which one sold. Names are compared
 * case and space insensitively but never resolved against a registry: the
 * server names items however it likes, and an unrecognized name should still
 * count under its own name rather than be dropped.
 *
 * An entry that never sells would otherwise sit here forever and eventually
 * mis-match a much later sale of the same item, hence the expiry.
 */
public final class ListingLedger {
    /** How long an unsold listing stays claimable. */
    public static final long MAX_AGE_MS = 7L * 24L * 60L * 60L * 1000L;
    /** How far back an unattributed aggregate payout looks for a preset to credit. */
    public static final long ATTRIBUTION_WINDOW_MS = 30L * 60L * 1000L;

    /** What {@link Entry#price} holds when nobody knows it: a listing made before prices were kept. */
    public static final long UNKNOWN_PRICE = 0L;

    /** price is the total of the whole listing as chat showed it, not per item. */
    public record Entry(String itemName, int quantity, long price, String presetName, long costPerItem,
                        long listedAtMs) {}

    private final Path file;
    private final Deque<Entry> entries = new ArrayDeque<>();
    private String lastPresetName = "";
    private long lastListedAtMs = Long.MIN_VALUE / 2;
    /** Set when the file came from a newer build, or was unreadable and could not be copied aside. */
    private boolean readOnly;

    public ListingLedger(Path file) {
        this.file = file;
    }

    public int size() { return entries.size(); }

    public void record(String itemName, int quantity, long price, String presetName, long costPerItem, long nowMs) {
        pruneExpired(nowMs);
        entries.addLast(new Entry(itemName, quantity, price, presetName, costPerItem, nowMs));
        lastPresetName = presetName == null ? "" : presetName;
        lastListedAtMs = nowMs;
    }

    /**
     * Removes and returns the unsold listing of this item that fits the sale
     * best, or null when there is none. Best is the same price, then a price
     * that only differs by rounding, then a listing whose price is unknown, and
     * failing all of those any listing with the name. The oldest wins a tie.
     */
    public Entry claim(String itemName, long price, long nowMs) {
        pruneExpired(nowMs);
        String wanted = normalize(itemName);
        Entry best = null;
        int bestMismatch = Integer.MAX_VALUE;
        for (Entry entry : entries) {
            if (!normalize(entry.itemName()).equals(wanted)) continue;
            int mismatch = priceMismatch(entry.price(), price);
            if (mismatch < bestMismatch) {
                best = entry;
                bestMismatch = mismatch;
            }
        }
        // Equal records are interchangeable, so removing the first equal one is the right one.
        if (best != null) entries.removeFirstOccurrence(best);
        return best;
    }

    /** 0 is a perfect match; higher is worse. */
    private static int priceMismatch(long listed, long sold) {
        if (listed == sold) return 0;
        if (listed == UNKNOWN_PRICE) return 2;
        return Math.abs(listed - sold) < roundingStep(Math.min(listed, sold)) ? 1 : 3;
    }

    /**
     * Chat shortens amounts to one decimal ("$15.3K"). Both lines normally do,
     * and then the figures are equal, but a server may write one of them in
     * full. Whichever way it rounds, the two are less than one step apart.
     */
    private static long roundingStep(long amount) {
        if (amount >= 1_000_000_000L) return 100_000_000L;
        if (amount >= 1_000_000L) return 100_000L;
        if (amount >= 1_000L) return 100L;
        return 1L;
    }

    /**
     * The preset that most recently listed anything inside the window, or null.
     * Tracked separately from the entry list so claiming an entry does not
     * erase the attribution an aggregate payout needs moments later.
     */
    public String lastPresetWithin(long windowMs, long nowMs) {
        if (lastPresetName.isEmpty()) return null;
        return nowMs - lastListedAtMs <= windowMs ? lastPresetName : null;
    }

    public void pruneExpired(long nowMs) {
        entries.removeIf(entry -> nowMs - entry.listedAtMs() > MAX_AGE_MS);
    }

    private static String normalize(String name) {
        return name == null ? "" : name.trim().toLowerCase(java.util.Locale.ROOT);
    }

    public void load() {
        entries.clear();
        lastPresetName = "";
        lastListedAtMs = Long.MIN_VALUE / 2;
        readOnly = false;
        if (!Files.isRegularFile(file)) return;
        try {
            JsonElement root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            if (!root.isJsonObject()) throw new IllegalStateException("not a JSON object");
            JsonObject object = root.getAsJsonObject();
            if (JsonFiles.isTooNew(object)) {
                AhToolsMod.LOGGER.warn("{} was written by a newer AHTools, reading it but never saving over it", file);
                readOnly = true;
            }
            if (object.has("lastPreset")) lastPresetName = object.get("lastPreset").getAsString();
            if (object.has("lastListedAt")) lastListedAtMs = object.get("lastListedAt").getAsLong();
            if (!object.has("entries")) return;
            for (JsonElement element : object.getAsJsonArray("entries")) {
                if (!element.isJsonObject()) continue;
                JsonObject e = element.getAsJsonObject();
                entries.addLast(new Entry(
                    e.get("itemName").getAsString(),
                    e.get("quantity").getAsInt(),
                    priceOf(e),
                    e.get("presetName").getAsString(),
                    e.get("costPerItem").getAsLong(),
                    e.get("listedAt").getAsLong()));
            }
        }
        catch (RuntimeException | IOException e) {
            AhToolsMod.LOGGER.warn("failed to read {}, starting with an empty ledger", file, e);
            entries.clear();
            readOnly |= !JsonFiles.backupCorrupt(file);
        }
    }

    /** Files from before prices were kept have none, and that must not cost the player the rest of the ledger. */
    private static long priceOf(JsonObject entry) {
        try {
            return entry.has("price") ? Math.max(UNKNOWN_PRICE, entry.get("price").getAsLong()) : UNKNOWN_PRICE;
        }
        catch (RuntimeException e) {
            return UNKNOWN_PRICE;
        }
    }

    public void save() {
        if (readOnly) return;
        JsonObject root = new JsonObject();
        JsonFiles.stamp(root);
        root.addProperty("lastPreset", lastPresetName);
        root.addProperty("lastListedAt", lastListedAtMs);
        JsonArray array = new JsonArray();
        for (Entry entry : entries) {
            JsonObject e = new JsonObject();
            e.addProperty("itemName", entry.itemName());
            e.addProperty("quantity", entry.quantity());
            e.addProperty("price", entry.price());
            e.addProperty("presetName", entry.presetName());
            e.addProperty("costPerItem", entry.costPerItem());
            e.addProperty("listedAt", entry.listedAtMs());
            array.add(e);
        }
        root.add("entries", array);
        try {
            JsonFiles.writeAtomic(file, root.toString());
        }
        catch (IOException e) {
            AhToolsMod.LOGGER.warn("failed to write {}", file, e);
        }
    }
}
