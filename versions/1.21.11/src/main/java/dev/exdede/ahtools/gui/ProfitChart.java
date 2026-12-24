package dev.exdede.ahtools.gui;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Map;

/**
 * The profit per day chart as plain numbers: which days it shows, where each
 * bar goes and which day the mouse is on. Everything is relative to the top
 * left corner of the plot, and nothing here touches Minecraft, so the row that
 * draws it only copies rectangles to the screen.
 *
 * Every calendar day has its own slot, today in the last one, so a gap means a
 * day without sales. Bars share one linear scale above and below the zero line.
 */
public final class ProfitChart {
    public static final int SLOTS = 30;
    public static final int SLOT_WIDTH = 6;
    public static final int BAR_WIDTH = 5;
    /** The gap after the last bar is not part of the plot. */
    public static final int WIDTH = SLOTS * SLOT_WIDTH - (SLOT_WIDTH - BAR_WIDTH);
    public static final int HEIGHT = 36;
    /** A side of the zero line that has any bars gets at least this much room. */
    private static final int MIN_SIDE = 3;

    /** top is inclusive, bottom exclusive, the way the game fills rectangles. */
    public record Bar(int left, int top, int right, int bottom) {}

    private final LocalDate today;
    /** Null where a day had no sales. */
    private final Long[] profits = new Long[SLOTS];
    private final int zeroY;
    private final double pixelsPerUnit;
    private final boolean empty;

    /** Days are ISO dates. One that is not, or is outside the last SLOTS days, is left out. */
    public ProfitChart(Map<String, Long> profitByDay, String todayIso) {
        today = parse(todayIso);
        double highest = 0;
        double lowest = 0;
        boolean any = false;
        for (Map.Entry<String, Long> entry : profitByDay.entrySet()) {
            LocalDate date = parse(entry.getKey());
            if (today == null || date == null) continue;
            long daysAgo = ChronoUnit.DAYS.between(date, today);
            if (daysAgo < 0 || daysAgo >= SLOTS) continue;
            profits[SLOTS - 1 - (int) daysAgo] = entry.getValue();
            highest = Math.max(highest, entry.getValue());
            lowest = Math.min(lowest, entry.getValue());
            any = true;
        }
        empty = !any;

        int room = HEIGHT - 1;
        double range = highest - lowest;
        int above = range == 0 ? room : (int) Math.round(room * (highest / range));
        if (highest > 0) above = Math.max(MIN_SIDE, above);
        if (lowest < 0) above = Math.min(room - MIN_SIDE, above);
        zeroY = above;
        // Making room for a tiny side squeezes the other one, so both have to fit.
        double scale = Double.MAX_VALUE;
        if (highest > 0) scale = Math.min(scale, above / highest);
        if (lowest < 0) scale = Math.min(scale, (room - above) / -lowest);
        pixelsPerUnit = range == 0 ? 0 : scale;
    }

    private static LocalDate parse(String iso) {
        try {
            return LocalDate.parse(iso);
        }
        catch (DateTimeParseException e) {
            return null;
        }
    }

    /** True when none of the shown days had a sale. */
    public boolean isEmpty() { return empty; }

    /** The one pixel high line that profit rises from and losses hang under. */
    public int zeroY() { return zeroY; }

    public boolean hasSales(int slot) { return profits[slot] != null; }

    /** Zero for a day without sales; ask hasSales to tell that from breaking even. */
    public long profit(int slot) { return profits[slot] == null ? 0L : profits[slot]; }

    public String date(int slot) { return today.minusDays(SLOTS - 1L - slot).toString(); }

    public static boolean isToday(int slot) { return slot == SLOTS - 1; }

    /**
     * The bar of a day, or null when it had no sales. A day that made or lost
     * anything is at least one pixel high next to a huge one, and a day that
     * broke even is a mark on the zero line itself.
     */
    public Bar bar(int slot) {
        if (profits[slot] == null) return null;
        long profit = profits[slot];
        int left = slot * SLOT_WIDTH;
        int right = left + BAR_WIDTH;
        if (profit == 0) return new Bar(left, zeroY, right, zeroY + 1);
        int height = Math.max(1, (int) Math.round(Math.abs((double) profit) * pixelsPerUnit));
        return profit > 0
            ? new Bar(left, zeroY - height, right, zeroY)
            : new Bar(left, zeroY + 1, right, zeroY + 1 + height);
    }

    /** The day under the mouse, or -1. The whole column counts, so a one pixel bar is as easy to hit as a tall one. */
    public static int slotAt(int x, int y) {
        if (x < 0 || x >= WIDTH || y < 0 || y >= HEIGHT) return -1;
        return x / SLOT_WIDTH;
    }

    /** Every digit, unlike Money.format, which shortens. */
    public static String exact(long value) {
        String digits = String.format(Locale.ROOT, "%,d", value);
        return value < 0 ? "-$" + digits.substring(1) : "$" + digits;
    }
}
