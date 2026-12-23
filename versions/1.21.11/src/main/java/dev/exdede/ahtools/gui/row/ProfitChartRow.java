package dev.exdede.ahtools.gui.row;

import dev.exdede.ahtools.gui.ProfitChart;
import dev.exdede.ahtools.gui.Theme;
import dev.exdede.ahtools.mc.Tr;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

import java.util.function.Supplier;

/**
 * The profit per day chart. All the arithmetic lives in ProfitChart; this only
 * draws its rectangles. The chart is built anew every time it is needed, so a
 * sale or midnight shows up at once. Without sales it is one line of text.
 */
public final class ProfitChartRow extends BaseRow {
    private static final int PADDING = 6;
    private static final int TITLE_HEIGHT = 17;
    private static final int BOTTOM_GAP = 9;

    private final Supplier<ProfitChart> chart;
    /** What the hovered day made, found while drawing, since only then the mouse is known. */
    private String hoveredDay;

    public ProfitChartRow(String title, Supplier<ProfitChart> chart) {
        super(title);
        this.chart = chart;
    }

    @Override
    public int height() {
        return (chart.get().isEmpty() ? ROW_HEIGHT : TITLE_HEIGHT + ProfitChart.HEIGHT) + BOTTOM_GAP;
    }

    @Override
    protected boolean interactive() { return false; }

    /** The screen's own tooltip, showing the day under the mouse instead of one fixed text. */
    @Override
    public String tooltip() {
        if (hoveredDay != null) return hoveredDay;
        return chart.get().isEmpty() ? null : super.tooltip();
    }

    @Override
    public void render(DrawContext context, TextRenderer font, int x, int y, int width, int mouseX, int mouseY) {
        ProfitChart current = chart.get();
        hoveredDay = null;
        int textY = y + (ROW_HEIGHT - font.fontHeight) / 2 + 1;
        if (current.isEmpty()) {
            context.drawText(font, Tr.t("ahtools.stats.chart_empty"), x + PADDING, textY, Theme.TEXT_DIM, false);
            return;
        }
        context.drawText(font, label(), x + PADDING, textY, Theme.TEXT_MUTED, false);

        int left = x + PADDING;
        int top = y + TITLE_HEIGHT;
        int hovered = ProfitChart.slotAt(mouseX - left, mouseY - top);
        if (hovered >= 0) {
            int slotLeft = left + hovered * ProfitChart.SLOT_WIDTH;
            context.fill(slotLeft, top, slotLeft + ProfitChart.BAR_WIDTH, top + ProfitChart.HEIGHT, Theme.ROW_HOVER);
            hoveredDay = describe(current, hovered);
        }
        int zero = top + current.zeroY();
        context.fill(left, zero, left + ProfitChart.WIDTH, zero + 1, Theme.SEPARATOR);
        for (int slot = 0; slot < ProfitChart.SLOTS; slot++) {
            ProfitChart.Bar bar = current.bar(slot);
            if (bar == null) continue;
            long profit = current.profit(slot);
            int color = profit > 0 ? Theme.PROFIT_POSITIVE : profit < 0 ? Theme.PROFIT_NEGATIVE : Theme.TEXT_MUTED;
            context.fill(left + bar.left(), top + bar.top(), left + bar.right(), top + bar.bottom(), color);
        }
        // Today is always the last column; the mark says so even before its first sale.
        int todayLeft = left + (ProfitChart.SLOTS - 1) * ProfitChart.SLOT_WIDTH;
        int markY = top + ProfitChart.HEIGHT + 2;
        context.fill(todayLeft, markY, todayLeft + ProfitChart.BAR_WIDTH, markY + 1, Theme.accent());
    }

    private static String describe(ProfitChart chart, int slot) {
        String date = chart.date(slot);
        if (ProfitChart.isToday(slot)) date = Tr.t("ahtools.stats.today") + ", " + date;
        return date + ": " + (chart.hasSales(slot)
            ? ProfitChart.exact(chart.profit(slot)) : Tr.t("ahtools.stats.chart_no_sales"));
    }
}
