package dev.exdede.ahtools.gui.row;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

import java.util.List;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** Read-only text. Statistics and status lines are these and nothing else. */
public final class LabelRow extends BaseRow {
    private static final int LINE_HEIGHT = 10;

    private final IntSupplier color;
    private boolean wrap;
    /** Counted while drawing, since only then the font and the width are known. */
    private int lines = 1;

    public LabelRow(String label, int color) {
        this(label, () -> color);
    }

    public LabelRow(String label, IntSupplier color) {
        super(label);
        this.color = color;
    }

    /** Text and colour both live, for a label whose value changes while the screen is open. */
    public LabelRow(Supplier<String> label, IntSupplier color) {
        super(label);
        this.color = color;
    }

    /** Long text continues on the next line and the row grows with it, instead of being cut off. */
    public LabelRow wrapped() {
        wrap = true;
        return this;
    }

    @Override
    public int height() { return super.height() + (lines - 1) * LINE_HEIGHT; }

    @Override
    protected boolean interactive() { return expandable(); }

    @Override
    public void render(DrawContext context, TextRenderer font, int x, int y, int width, int mouseX, int mouseY) {
        renderBackground(context, x, y, width, mouseX, mouseY);
        if (wrap) {
            List<OrderedText> parts = font.wrapLines(Text.literal(label()), width - 12);
            lines = Math.max(1, parts.size());
            int lineY = y + (ROW_HEIGHT - font.fontHeight) / 2 + 1;
            for (OrderedText part : parts) {
                context.drawText(font, part, x + 6, lineY, color.getAsInt(), false);
                lineY += LINE_HEIGHT;
            }
            return;
        }
        context.drawText(font, label(), x + 6, y + (height() - font.fontHeight) / 2 + 1, color.getAsInt(), false);
    }
}
