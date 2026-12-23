package dev.exdede.ahtools.gui;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProfitChartTest {
    private static final String TODAY = "2026-03-02";
    private static final int LAST = ProfitChart.SLOTS - 1;

    private static ProfitChart chart(Object... dayThenProfit) {
        Map<String, Long> days = new HashMap<>();
        for (int i = 0; i < dayThenProfit.length; i += 2) {
            days.put((String) dayThenProfit[i], ((Number) dayThenProfit[i + 1]).longValue());
        }
        return new ProfitChart(days, TODAY);
    }

    private static int height(ProfitChart chart, int slot) {
        ProfitChart.Bar bar = chart.bar(slot);
        return bar.bottom() - bar.top();
    }

    /** Whatever the numbers, a bar stays in the plot and on its own side of the zero line. */
    private static void assertBarsFit(ProfitChart chart) {
        assertTrue(chart.zeroY() >= 0 && chart.zeroY() < ProfitChart.HEIGHT);
        for (int slot = 0; slot < ProfitChart.SLOTS; slot++) {
            ProfitChart.Bar bar = chart.bar(slot);
            if (bar == null) continue;
            assertTrue(bar.left() >= 0 && bar.right() <= ProfitChart.WIDTH, bar.toString());
            assertTrue(bar.top() >= 0 && bar.bottom() <= ProfitChart.HEIGHT, bar.toString());
            assertTrue(bar.bottom() > bar.top(), bar.toString());
            if (chart.profit(slot) > 0) assertTrue(bar.bottom() <= chart.zeroY(), bar.toString());
            if (chart.profit(slot) < 0) assertTrue(bar.top() > chart.zeroY(), bar.toString());
        }
    }

    @Test
    void todayIsLastAndAMissingDayLeavesAGap() {
        ProfitChart chart = chart("2026-03-02", 10, "2026-02-28", 20);
        assertEquals(10L, chart.profit(LAST));
        assertFalse(chart.hasSales(LAST - 1));
        assertNull(chart.bar(LAST - 1));
        assertEquals(20L, chart.profit(LAST - 2));
        assertEquals("2026-03-01", chart.date(LAST - 1));
        assertEquals("2026-02-28", chart.date(LAST - 2));
        assertTrue(ProfitChart.isToday(LAST));
        assertFalse(ProfitChart.isToday(LAST - 1));
    }

    @Test
    void showsThirtyDaysAndNothingOlderOrFromTheFuture() {
        assertTrue(chart("2026-02-01", 5).hasSales(0));
        assertEquals("2026-02-01", chart().date(0));
        assertTrue(chart("2026-01-31", 5, "2026-03-03", 5).isEmpty());
    }

    @Test
    void aBadDateIsLeftOut() {
        ProfitChart chart = chart("someday", 5_000, "2026-03-02", 1);
        assertBarsFit(chart);
        assertEquals(ProfitChart.HEIGHT - 1, height(chart, LAST));
        assertTrue(new ProfitChart(Map.of(TODAY, 1L), "?").isEmpty());
    }

    @Test
    void noSalesIsEmptyButBreakingEvenIsNot() {
        assertTrue(chart().isEmpty());
        ProfitChart even = chart("2026-03-02", 0, "2026-03-01", 0);
        assertFalse(even.isEmpty());
        assertBarsFit(even);
        assertEquals(even.zeroY(), even.bar(LAST).top());
        assertEquals(1, height(even, LAST));
    }

    @Test
    void profitAloneUsesTheWholeHeight() {
        ProfitChart chart = chart("2026-03-02", 100, "2026-03-01", 50);
        assertBarsFit(chart);
        assertEquals(ProfitChart.HEIGHT - 1, chart.zeroY());
        assertEquals(0, chart.bar(LAST).top());
        assertEquals(18, height(chart, LAST - 1));
    }

    @Test
    void lossAloneHangsFromTheTop() {
        ProfitChart chart = chart("2026-03-02", -100, "2026-03-01", -1);
        assertBarsFit(chart);
        assertEquals(0, chart.zeroY());
        assertEquals(ProfitChart.HEIGHT, chart.bar(LAST).bottom());
        assertEquals(1, height(chart, LAST - 1));
    }

    @Test
    void profitAndLossShareOneScale() {
        ProfitChart chart = chart("2026-03-02", 300, "2026-03-01", -100, "2026-02-28", 100);
        assertBarsFit(chart);
        assertEquals(3.0, (double) height(chart, LAST) / height(chart, LAST - 1), 0.4);
        assertEquals(height(chart, LAST - 1), height(chart, LAST - 2));
    }

    @Test
    void oneHugeDayLeavesTheOthersVisible() {
        ProfitChart up = chart("2026-03-02", 5_000_000_000_000L, "2026-03-01", 1, "2026-02-28", -1);
        assertBarsFit(up);
        assertEquals(1, height(up, LAST - 1));
        assertEquals(1, height(up, LAST - 2));
        ProfitChart down = chart("2026-03-02", -5_000_000_000_000L, "2026-03-01", 1);
        assertBarsFit(down);
        assertEquals(1, height(down, LAST - 1));
        assertBarsFit(chart("2026-03-02", Long.MAX_VALUE, "2026-03-01", Long.MIN_VALUE));
    }

    @Test
    void everyPixelOfTheChartBelongsToTheRightDay() {
        ProfitChart chart = chart("2026-03-02", 1, "2026-02-01", 1);
        for (int slot : new int[] {0, LAST}) {
            ProfitChart.Bar bar = chart.bar(slot);
            assertNotNull(bar);
            assertEquals(slot, ProfitChart.slotAt(bar.left(), 0));
            assertEquals(slot, ProfitChart.slotAt(bar.right() - 1, ProfitChart.HEIGHT - 1));
        }
        assertEquals(-1, ProfitChart.slotAt(-1, 0));
        assertEquals(-1, ProfitChart.slotAt(ProfitChart.WIDTH, 0));
        assertEquals(-1, ProfitChart.slotAt(0, -1));
        assertEquals(-1, ProfitChart.slotAt(0, ProfitChart.HEIGHT));
    }

    @Test
    void theExactAmountHasEveryDigit() {
        assertEquals("$1,234,567", ProfitChart.exact(1_234_567L));
        assertEquals("-$15,250", ProfitChart.exact(-15_250L));
        assertEquals("$0", ProfitChart.exact(0L));
    }
}
