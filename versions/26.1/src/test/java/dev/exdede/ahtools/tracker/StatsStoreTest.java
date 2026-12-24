package dev.exdede.ahtools.tracker;

import dev.exdede.ahtools.config.CorruptCopies;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class StatsStoreTest {
    @TempDir Path dir;

    private final AtomicReference<String> day = new AtomicReference<>("2026-08-17");

    private StatsStore store(Path file) {
        return new StatsStore(file, day::get);
    }

    @Test
    void profitIsRevenueMinusCost() {
        StatBucket bucket = StatBucket.EMPTY.plus(20_000L, 7_500L, 5L);
        assertEquals(20_000L, bucket.revenue());
        assertEquals(7_500L, bucket.cost());
        assertEquals(12_500L, bucket.profit());
        assertEquals(5L, bucket.items());
        assertEquals(1L, bucket.sales());
    }

    @Test
    void recordsIntoAllThreeHorizons() {
        StatsStore store = store(dir.resolve("stats.json"));
        store.recordSale("Observer", 20_000L, 7_500L, 5L);

        assertEquals(20_000L, store.session("Observer").revenue());
        assertEquals(20_000L, store.today("Observer").revenue());
        assertEquals(20_000L, store.lifetime("Observer").revenue());
        assertEquals(12_500L, store.lifetime("Observer").profit());
    }

    @Test
    void keepsPresetsApartAndSumsTheGlobalTotal() {
        StatsStore store = store(dir.resolve("stats.json"));
        store.recordSale("Observer", 20_000L, 7_500L, 5L);
        store.recordSale("Map", 9_000L, 1_000L, 1L);

        assertEquals(20_000L, store.lifetime("Observer").revenue());
        assertEquals(9_000L, store.lifetime("Map").revenue());
        assertEquals(29_000L, store.lifetime(null).revenue());
        assertEquals(2L, store.lifetime(null).sales());
        assertEquals(6L, store.lifetime(null).items());
    }

    @Test
    void unattributedSalesLandInTheirOwnBucket() {
        StatsStore store = store(dir.resolve("stats.json"));
        store.recordSale(StatsStore.UNATTRIBUTED, 23_000L, 0L, 0L);
        assertEquals(23_000L, store.lifetime(StatsStore.UNATTRIBUTED).revenue());
        assertEquals(0L, store.lifetime(StatsStore.UNATTRIBUTED).cost());
        assertEquals(23_000L, store.lifetime(null).revenue());
    }

    @Test
    void todayRollsOverOnADateChangeButLifetimeDoesNot() {
        StatsStore store = store(dir.resolve("stats.json"));
        store.recordSale("Observer", 20_000L, 7_500L, 5L);

        day.set("2026-08-18");
        assertEquals(0L, store.today("Observer").revenue());
        assertEquals(20_000L, store.lifetime("Observer").revenue());

        store.recordSale("Observer", 1_000L, 0L, 1L);
        assertEquals(1_000L, store.today("Observer").revenue());
        assertEquals(21_000L, store.lifetime("Observer").revenue());
    }

    @Test
    void sessionIsNotPersistedButLifetimeAndTodayAre() {
        Path file = dir.resolve("stats.json");
        StatsStore store = store(file);
        store.recordSale("Observer", 20_000L, 7_500L, 5L);
        store.save();

        StatsStore reloaded = store(file);
        reloaded.load();
        assertEquals(0L, reloaded.session("Observer").revenue());
        assertEquals(20_000L, reloaded.today("Observer").revenue());
        assertEquals(20_000L, reloaded.lifetime("Observer").revenue());
    }

    @Test
    void aStaleStoredDayIsNotCountedAsToday() {
        Path file = dir.resolve("stats.json");
        StatsStore store = store(file);
        store.recordSale("Observer", 20_000L, 7_500L, 5L);
        store.save();

        day.set("2026-08-19");
        StatsStore reloaded = store(file);
        reloaded.load();
        assertEquals(0L, reloaded.today("Observer").revenue());
        assertEquals(20_000L, reloaded.lifetime("Observer").revenue());
    }

    @Test
    void resetsClearOnlyWhatTheyName() {
        StatsStore store = store(dir.resolve("stats.json"));
        store.recordSale("Observer", 20_000L, 7_500L, 5L);

        store.resetSession();
        assertEquals(0L, store.session("Observer").revenue());
        assertEquals(20_000L, store.today("Observer").revenue());

        store.resetToday();
        assertEquals(0L, store.today("Observer").revenue());
        assertEquals(20_000L, store.lifetime("Observer").revenue());

        store.recordSale("Map", 5_000L, 0L, 1L);
        store.resetPreset("Map");
        assertEquals(0L, store.lifetime("Map").revenue());
        assertEquals(20_000L, store.lifetime("Observer").revenue());
    }

    @Test
    void lifetimeResetBacksUpTheFileFirst() throws Exception {
        Path file = dir.resolve("stats.json");
        StatsStore store = store(file);
        store.recordSale("Observer", 20_000L, 7_500L, 5L);
        store.save();

        store.resetLifetime();
        assertEquals(0L, store.lifetime("Observer").revenue());
        assertEquals(0L, store.today("Observer").revenue());

        long backups = Files.list(dir)
            .filter(p -> p.getFileName().toString().startsWith("stats-backup-"))
            .count();
        assertEquals(1L, backups, "lifetime reset did not write a backup");
    }

    @Test
    void listsEveryPresetItHasSeen() {
        StatsStore store = store(dir.resolve("stats.json"));
        store.recordSale("Observer", 1L, 0L, 1L);
        store.recordSale("Map", 1L, 0L, 1L);
        assertTrue(store.presetNames().containsAll(java.util.List.of("Map", "Observer")));
    }

    @Test
    void malformedFileLoadsEmpty() throws Exception {
        Path file = dir.resolve("stats.json");
        Files.writeString(file, "]not json[");
        StatsStore store = store(file);
        store.load();
        assertEquals(0L, store.lifetime(null).revenue());
    }

    @Test
    void aFileFromANewerBuildIsNeverOverwritten() throws IOException {
        Path file = dir.resolve("stats.json");
        String original = "{\"schemaVersion\":99,\"day\":\"2026-08-17\",\"lifetime\":{}}";
        Files.writeString(file, original, StandardCharsets.UTF_8);
        StatsStore store = store(file);
        store.load();
        store.recordSale("p", 100L, 10L, 1L);
        store.save();
        assertEquals(original, Files.readString(file, StandardCharsets.UTF_8));
    }

    @Test
    void aCorruptFileIsCopiedAsideBeforeAnythingOverwritesIt() throws IOException {
        Path file = dir.resolve("stats.json");
        String original = "{\"lifetime\":{\"p\":{\"revenue\":";
        Files.writeString(file, original, StandardCharsets.UTF_8);
        StatsStore store = store(file);
        store.load();
        assertEquals(original, CorruptCopies.content(dir, "stats"));
        store.recordSale("p", 100L, 10L, 1L);
        store.save();
        assertEquals(100L, lifetimeRevenueAfterReload(file, day.get()));
    }

    @Test
    void aSavedFileCarriesItsSchemaVersion() throws IOException {
        Path file = dir.resolve("stats.json");
        StatsStore store = store(file);
        store.recordSale("p", 100L, 10L, 1L);
        store.save();
        assertTrue(Files.readString(file, StandardCharsets.UTF_8).contains("\"schemaVersion\":1"));
    }

    // Profit per day.

    private static void assertDays(StatsStore store, Object... dayThenProfit) {
        Map<String, Long> expected = new LinkedHashMap<>();
        for (int i = 0; i < dayThenProfit.length; i += 2) {
            expected.put((String) dayThenProfit[i], ((Integer) dayThenProfit[i + 1]).longValue());
        }
        Map<String, Long> actual = new LinkedHashMap<>();
        store.daily().forEach((date, bucket) -> actual.put(date, bucket.profit()));
        assertEquals(new ArrayList<>(expected.entrySet()), new ArrayList<>(actual.entrySet()));
    }

    @Test
    void yesterdayIsKeptWhenTheDayChangesWhileTheGameIsOpen() {
        StatsStore store = store(dir.resolve("stats.json"));
        store.recordSale("Observer", 500L, 100L, 1L);
        store.recordSale("Map", 90L, 100L, 1L);
        assertDays(store, "2026-08-17", 390);

        day.set("2026-08-18");
        assertDays(store, "2026-08-17", 390);
        store.recordSale("Map", 10L, 30L, 1L);
        assertDays(store, "2026-08-17", 390, "2026-08-18", -20);
        assertEquals(2L, store.daily().get("2026-08-17").sales());
    }

    @Test
    void daysWithoutSalesAreAbsentButADayThatBrokeEvenIsNot() {
        StatsStore store = store(dir.resolve("stats.json"));
        store.recordSale("Map", 50L, 50L, 1L);
        day.set("2026-08-18");
        store.today(null);
        day.set("2026-08-20");
        assertDays(store, "2026-08-17", 0);
    }

    @Test
    void theDayTheGameWasClosedOnIsKeptAtTheNextStart() {
        Path file = dir.resolve("stats.json");
        StatsStore store = store(file);
        store.recordSale("Map", 500L, 100L, 1L);
        store.save();

        day.set("2026-08-20");
        StatsStore reloaded = store(file);
        reloaded.load();
        assertTrue(reloaded.dirty());
        reloaded.recordSale("Map", 7L, 0L, 1L);
        reloaded.save();

        StatsStore again = store(file);
        again.load();
        assertDays(again, "2026-08-17", 400, "2026-08-20", 7);
        assertEquals(7L, again.today(null).revenue());
    }

    @Test
    void aFileFrom110KeepsEveryNumberAndItsLastDay() throws IOException {
        Path file = dir.resolve("stats.json");
        String bucket = "{\"revenue\":500,\"cost\":100,\"items\":3,\"sales\":2}";
        Files.writeString(file, "{\"schemaVersion\":1,\"day\":\"2026-08-16\",\"today\":{\"Map\":" + bucket
            + "},\"lifetime\":{\"Map\":" + bucket + "}}", StandardCharsets.UTF_8);
        StatsStore store = store(file);
        store.load();
        assertEquals(new StatBucket(500L, 100L, 3L, 2L), store.lifetime("Map"));
        assertDays(store, "2026-08-16", 400);
    }

    @Test
    void onlyTheLastThirtyDaysAreKept() {
        Path file = dir.resolve("stats.json");
        StatsStore store = store(file);
        LocalDate first = LocalDate.parse("2026-08-17");
        for (int i = 0; i < 35; i++) {
            day.set(first.plusDays(i).toString());
            store.recordSale("Map", 1L, 0L, 1L);
        }
        assertEquals(StatsStore.HISTORY_DAYS, store.daily().size());
        assertEquals("2026-08-22", store.daily().firstKey());
        assertEquals("2026-09-20", store.daily().lastKey());
        store.save();
        StatsStore reloaded = store(file);
        reloaded.load();
        assertEquals(store.daily(), reloaded.daily());
    }

    @Test
    void aClockSetBackAndForthNeitherLosesNorDoublesADay() {
        Path file = dir.resolve("stats.json");
        StatsStore store = store(file);
        store.recordSale("Map", 100L, 0L, 1L);
        day.set("2026-08-16");
        store.recordSale("Map", 5L, 0L, 1L);
        store.save();
        store.load();
        day.set("2026-08-17");
        store.recordSale("Map", 20L, 0L, 1L);
        store.save();
        store.load();
        assertDays(store, "2026-08-16", 5, "2026-08-17", 120);
        assertEquals(125L, store.lifetime(null).revenue());
    }

    @Test
    void aClockThatJumpsYearsAheadDoesNotWipeTheHistory() {
        StatsStore store = store(dir.resolve("stats.json"));
        store.recordSale("Map", 100L, 0L, 1L);
        day.set("2031-01-01");
        store.recordSale("Map", 1L, 0L, 1L);
        day.set("2026-08-18");
        assertEquals(100L, store.daily().get("2026-08-17").profit());
    }

    @Test
    void aDamagedDayIsSkippedAndNothingElseIsLost() throws IOException {
        Path file = dir.resolve("stats.json");
        String good = "{\"revenue\":5,\"cost\":1,\"items\":1,\"sales\":1}";
        for (String days : new String[] {
            "{\"2026-08-15\":" + good + ",\"2026-08-14\":{\"revenue\":5},\"2026-08-13\":7,\"2026-08-12\":null,"
                + "\"2026-08-11\":{\"revenue\":\"x\",\"cost\":1,\"items\":1,\"sales\":1},"
                + "\"2026-02-31\":" + good + ",\"someday\":" + good + "}",
            "[1,2]", "null", "\"x\""}) {
            Files.writeString(file, "{\"schemaVersion\":1,\"day\":\"2026-08-17\",\"today\":{\"Map\":" + good
                + "},\"lifetime\":{\"Map\":" + good + "},\"days\":" + days + "}", StandardCharsets.UTF_8);
            StatsStore store = store(file);
            store.load();
            assertEquals(5L, store.lifetime("Map").revenue(), days);
            assertEquals(5L, store.today("Map").revenue(), days);
            if (days.startsWith("{")) assertDays(store, "2026-08-15", 4, "2026-08-17", 4);
            else assertDays(store, "2026-08-17", 4);
        }
        assertEquals(0, CorruptCopies.count(dir, "stats"));
    }

    @Test
    void aDamagedLastDayDoesNotCostTheLifetimeTotals() throws IOException {
        Path file = dir.resolve("stats.json");
        for (String last : new String[] {"{\"Map\":{\"revenue\":5}}", "7", "null"}) {
            Files.writeString(file, "{\"schemaVersion\":1,\"day\":\"2026-08-16\",\"today\":" + last
                + ",\"lifetime\":{\"Map\":{\"revenue\":5,\"cost\":1,\"items\":1,\"sales\":1}}}", StandardCharsets.UTF_8);
            StatsStore store = store(file);
            store.load();
            assertEquals(5L, store.lifetime("Map").revenue(), last);
            assertTrue(store.daily().isEmpty(), last);
        }
    }

    @Test
    void resetTodayLeavesEarlierDaysAlone() {
        StatsStore store = store(dir.resolve("stats.json"));
        store.recordSale("Map", 100L, 0L, 1L);
        // Midnight passed and nothing has asked for the numbers since.
        day.set("2026-08-18");
        store.resetToday();
        assertDays(store, "2026-08-17", 100);

        store.recordSale("Map", 5L, 0L, 1L);
        store.resetToday();
        assertDays(store, "2026-08-17", 100);
    }

    @Test
    void resetLifetimeClearsTheDaysToo() {
        StatsStore store = store(dir.resolve("stats.json"));
        store.recordSale("Map", 100L, 0L, 1L);
        day.set("2026-08-18");
        store.recordSale("Map", 100L, 0L, 1L);
        assertEquals(2, store.daily().size());
        store.resetLifetime();
        assertTrue(store.daily().isEmpty());
    }

    /** Reloads a file in a fresh store, the way the next launch would. */
    private static long lifetimeRevenueAfterReload(Path file, String today) {
        StatsStore fresh = new StatsStore(file, () -> today);
        fresh.load();
        return fresh.lifetime(null).revenue();
    }
}
