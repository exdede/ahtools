package dev.exdede.ahtools.gui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

/** One-time warning before restock can be switched on. Accepting runs the callback that stores it. */
public class RestockWarningScreen extends Screen {
    private static final int TEXT_WIDTH = 300;
    private static final int LINE_HEIGHT = 11;

    private final Screen parent;
    private final Runnable onAccept;

    public RestockWarningScreen(Screen parent, Runnable onAccept) {
        super(Text.translatable("ahtools.restock.title"));
        this.parent = parent;
        this.onAccept = onAccept;
    }

    @Override
    protected void init() {
        int y = this.height / 2 + 60;
        addDrawableChild(ButtonWidget.builder(Text.translatable("ahtools.risk.accept"), button -> accept())
            .dimensions(this.width / 2 - 154, y, 150, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.translatable("ahtools.risk.cancel"), button -> close())
            .dimensions(this.width / 2 + 4, y, 150, 20).build());
    }

    private void accept() {
        this.client.setScreen(parent);
        onAccept.run();
    }

    @Override
    public void close() {
        this.client.setScreen(parent);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, this.width, this.height, Theme.OVERLAY_DIM);
        super.render(context, mouseX, mouseY, delta);
        int y = this.height / 2 - 90;
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, y, Theme.PROFIT_NEGATIVE);
        y += 20;
        for (OrderedText line : this.textRenderer.wrapLines(Text.translatable("ahtools.restock.body"), TEXT_WIDTH)) {
            context.drawCenteredTextWithShadow(this.textRenderer, line, this.width / 2, y, Theme.TEXT);
            y += LINE_HEIGHT;
        }
    }
}
