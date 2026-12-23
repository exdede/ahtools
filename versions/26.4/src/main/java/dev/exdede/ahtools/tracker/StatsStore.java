package dev.exdede.ahtools.tracker;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.exdede.ahtools.AhToolsMod;
import dev.exdede.ahtools.config.JsonFiles;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.Supplier;

/**
 * Revenue, cost, items and sales across three horizons and any number of
 * presets. Session lives in memory only; today and lifetime persist. When a day
 * ends, its total over all presets is kept as one line of history.
 *
 * The day is supplied rather than read from the clock so the rollover is
 * testable. Rollover is checked lazily on every read and write, which means a
 * client left running past midnight moves to the new day the moment anything
 * touches the stats rather than at some scheduled instant.
 */
public final class StatsStore {
    /** Where a sale with no matching listing goes, so the gap in cost data stays visible. */
    public static final String UNATTRIBUTED = "(unattributed)";

    /** How many days with sales are remembered, today included. */
    public static final int HISTORY_DAYS = 30;

    private final Path file;
    private final Supplier<String> todaySupplier;

    private final Map<String, StatBucket> session = new HashMap<>();
    private final Map<String, StatBucket> today = new HashMap<>();
    private final Map<String, StatBucket> lifetime = new HashMap<>();
    /** Finished days by ISO date. Holds the current day only after the clock was set back onto it. */
    private final TreeMap<String, StatBucket> history = new TreeMap<>();
    private String day = "";
    private boolean dirty;
    /** Set when the file came from a newer build, or was unreadable and could not be copied aside. */
    private boolean readOnly;

    public StatsStore(Path file, Supplier<String> todaySupplier) {
        this.file = file;
        this.todaySupplier = todaySupplier;
        this.day = todaySupplier.get();
    }

    public boolean dirty() { return dirty; }

    public void recordSale(String presetName, long revenue, long cost, long items) {
        String key = presetName == null || presetName.isBlank() ? UNATTRIBUTED : presetName;
        rollOverIfNeeded();
        session.merge(key, StatBucket.EMPTY.plus(revenue, cost, items),
            (existing, added) -> existing.merge(added));
        today.merge(key, StatBucket.EMPTY.plus(revenue, cost, items),
            (existing, added) -> existing.merge(added));
        lifetime.merge(key, StatBucket.EMPTY.plus(revenue, cost, items),
            (existing, added) -> existing.merge(added));
        dirty = true;
    }

    /** A null or blank preset name returns the total across every preset. */
    public StatBucket session(String presetName) { return read(session, presetName); }
    public StatBucket today(String presetName) { rollOverIfNeeded(); return read(today, presetName); }
    public StatBucket lifetime(String presetName) { return read(lifetime, presetName); }

    private StatBucket read(Map<String, StatBucket> map, String presetName) {
        if (presetName == null || presetName.isBlank()) {
            StatBucket total = StatBucket.EMPTY;
            for (StatBucket bucket : map.values()) total = total.merge(bucket);
            return total;
        }
        return map.getOrDefault(presetName, StatBucket.EMPTY);
    }

    /** The day "today" stands for right now, as an ISO date. */
    public String currentDay() { rollOverIfNeeded(); return day; }

    /** The total of each day that had sales, oldest first, today included. */
    public SortedMap<String, StatBucket> daily() {
        rollOverIfNeeded();
        SortedMap<String, StatBucket> days = new TreeMap<>(history);
        StatBucket total = read(today, null);
        if (total.sales() > 0) days.merge(day, total, StatBucket::merge);
        return days;
    }

    /** Every preset name any horizon has seen, sorted, so the GUI can list them. */
    public List<String> presetNames() {
        Set<String> names = new LinkedHashSet<>();
        names.addAll(lifetime.keySet());
        names.addAll(today.keySet());
        names.addAll(session.keySet());
        List<String> sorted = new ArrayList<>(names);
        sorted.sort(String::compareTo);
        return sorted;
    }

    private void rollOverIfNeeded() {
        String current = todaySupplier.get();
        if (current.equals(day)) return;
        archive(day, read(today, null));
        day = current;
        today.clear();
        dirty = true;
    }

    /**
     * Adds a finished day to the history. It adds rather than replaces, because
     * a clock set back and forth again finishes the same day twice.
     */
    private void archive(String finishedDay, StatBucket total) {
        if (total.sales() <= 0 || !isDate(finishedDay)) return;
        history.merge(finishedDay, total, StatBucket::merge);
        dropOldDays();
    }

    /**
     * Counts days instead of comparing dates with today, so a clock that is
     * wrong for a moment cannot throw away a month.
     */
    private void dropOldDays() {
        while (history.headMap(todaySupplier.get(), false).size() > HISTORY_DAYS - 1) history.pollFirstEntry();
    }

    private static boolean isDate(String text) {
        try {
            LocalDate.parse(text);
            return true;
        }
        catch (DateTimeParseException e) {
            return false;
        }
    }

    public void resetSession() {
        session.clear();
    }

    public void resetToday() {
        // First, or a reset just after midnight would throw away yesterday.
        rollOverIfNeeded();
        today.clear();
        history.remove(day);
        dirty = true;
    }

    /** The day history has no presets in it, so it stays as it was. */
    public void resetPreset(String presetName) {
        session.remove(presetName);
        today.remove(presetName);
        lifetime.remove(presetName);
        dirty = true;
    }

    /**
     * Clears everything, including lifetime. A timestamped copy of the file is
     * written first: lifetime totals are the one thing here that cannot be
     * rebuilt from anywhere, so an accidental click must stay recoverable.
     */
    public void resetLifetime() {
        backup();
        session.clear();
        today.clear();
        lifetime.clear();
        history.clear();
        day = todaySupplier.get();
        dirty = true;
        save();
    }

    private void backup() {
        if (!Files.isRegularFile(file)) return;
        Path backup = file.resolveSibling("stats-backup-" + System.currentTimeMillis() + ".json");
        try {
            Files.copy(file, backup);
            AhToolsMod.LOGGER.info("wrote a statistics backup to {}", backup);
        }
        catch (IOException e) {
            AhToolsMod.LOGGER.warn("failed to write the statistics backup {}", backup, e);
        }
    }

    public void load() {
        session.clear();
        today.clear();
        lifetime.clear();
        history.clear();
        readOnly = false;
        day = todaySupplier.get();
        if (!Files.isRegularFile(file)) return;
        try {
            JsonElement root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            if (!root.isJsonObject()) throw new IllegalStateException("not a JSON object");
            JsonObject object = root.getAsJsonObject();
            if (JsonFiles.isTooNew(object)) {
                AhToolsMod.LOGGER.warn("{} was written by a newer AHTools, reading it but never saving over it", file);
                readOnly = true;
            }
            String storedDay = object.has("day") ? object.get("day").getAsString() : "";
            if (object.has("lifetime")) readInto(object.getAsJsonObject("lifetime"), lifetime);
            readHistory(object.get("days"));
            dirty = false;
            // Yesterday's totals are not today's. Only restore the daily map
            // when the stored day is still the current one, otherwise that day
            // is over and belongs in the history.
            if (storedDay.equals(day)) {
                if (object.has("today")) readInto(object.getAsJsonObject("today"), today);
            }
            else archiveStoredDay(storedDay, object.get("today"));
        }
        catch (RuntimeException | IOException e) {
            AhToolsMod.LOGGER.warn("failed to read {}, starting with empty statistics", file, e);
            today.clear();
            lifetime.clear();
            history.clear();
            readOnly |= !JsonFiles.backupCorrupt(file);
        }
    }

    /** Like the rest of the history, not worth failing the whole file over. */
    private void archiveStoredDay(String storedDay, JsonElement stored) {
        if (stored == null || !stored.isJsonObject()) return;
        Map<String, StatBucket> buckets = new HashMap<>();
        try {
            readInto(stored.getAsJsonObject(), buckets);
        }
        catch (RuntimeException e) {
            AhToolsMod.LOGGER.warn("skipping the unreadable day {} in {}", storedDay, file);
            return;
        }
        archive(storedDay, read(buckets, null));
        dirty = !buckets.isEmpty();
    }

    /** The history is a nicety, so a damaged day is skipped and never costs the player the totals. */
    private void readHistory(JsonElement days) {
        if (days == null || !days.isJsonObject()) return;
        for (Map.Entry<String, JsonElement> entry : days.getAsJsonObject().entrySet()) {
            try {
                if (!isDate(entry.getKey())) throw new IllegalStateException("not a date");
                StatBucket total = readBucket(entry.getValue().getAsJsonObject());
                if (total.sales() > 0) history.put(entry.getKey(), total);
            }
            catch (RuntimeException e) {
                AhToolsMod.LOGGER.warn("skipping the unreadable day {} in {}", entry.getKey(), file);
            }
        }
        dropOldDays();
    }

    private static void readInto(JsonObject source, Map<String, StatBucket> target) {
        for (Map.Entry<String, JsonElement> entry : source.entrySet()) {
            if (!entry.getValue().isJsonObject()) continue;
            target.put(entry.getKey(), readBucket(entry.getValue().getAsJsonObject()));
        }
    }

    private static StatBucket readBucket(JsonObject bucket) {
        return new StatBucket(
            bucket.get("revenue").getAsLong(),
            bucket.get("cost").getAsLong(),
            bucket.get("items").getAsLong(),
            bucket.get("sales").getAsLong());
    }

    public void save() {
        if (readOnly) return;
        JsonObject root = new JsonObject();
        JsonFiles.stamp(root);
        root.addProperty("day", day);
        root.add("today", write(today));
        root.add("lifetime", write(lifetime));
        root.add("days", write(history));
        try {
            JsonFiles.writeAtomic(file, root.toString());
            dirty = false;
        }
        catch (IOException e) {
            AhToolsMod.LOGGER.warn("failed to write {}", file, e);
        }
    }

    private static JsonObject write(Map<String, StatBucket> source) {
        JsonObject object = new JsonObject();
        for (Map.Entry<String, StatBucket> entry : source.entrySet()) {
            JsonObject bucket = new JsonObject();
            bucket.addProperty("revenue", entry.getValue().revenue());
            bucket.addProperty("cost", entry.getValue().cost());
            bucket.addProperty("items", entry.getValue().items());
            bucket.addProperty("sales", entry.getValue().sales());
            object.add(entry.getKey(), bucket);
        }
        return object;
    }
}
