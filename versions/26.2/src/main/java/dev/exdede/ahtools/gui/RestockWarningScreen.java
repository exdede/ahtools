package dev.exdede.ahtools.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.network.chat.Component;

/** One-time warning before restock can be switched on. Accepting runs the callback that stores it. */
public class RestockWarningScreen extends Screen {
    private static final int TEXT_WIDTH = 300;
    private static final int LINE_HEIGHT = 11;

    private final Screen parent;
    private final Runnable onAccept;

    public RestockWarningScreen(Screen parent, Runnable onAccept) {
        super(Component.translatable("ahtools.restock.title"));
        this.parent = parent;
        this.onAccept = onAccept;
    }

    @Override
    protected void init() {
        int y = this.height / 2 + 60;
        addRenderableWidget(Button.builder(Component.translatable("ahtools.risk.accept"), button -> accept())
            .bounds(this.width / 2 - 154, y, 150, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("ahtools.risk.cancel"), button -> onClose())
            .bounds(this.width / 2 + 4, y, 150, 20).build());
    }

    private void accept() {
        this.minecraft.gui.setScreen(parent);
        onAccept.run();
    }

    @Override
    public void onClose() {
        this.minecraft.gui.setScreen(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, this.width, this.height, Theme.OVERLAY_DIM);
        super.extractRenderState(context, mouseX, mouseY, delta);
        int y = this.height / 2 - 90;
        context.centeredText(this.font, this.title, this.width / 2, y, Theme.PROFIT_NEGATIVE);
        y += 20;
        for (FormattedCharSequence line : this.font.split(Component.translatable("ahtools.restock.body"), TEXT_WIDTH)) {
            context.centeredText(this.font, line, this.width / 2, y, Theme.TEXT);
            y += LINE_HEIGHT;
        }
    }
}
