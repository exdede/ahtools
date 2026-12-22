package dev.exdede.ahtools.gui.tabs;

import dev.exdede.ahtools.config.Configs;
import dev.exdede.ahtools.gui.row.Row;
import dev.exdede.ahtools.gui.row.Rows;
import dev.exdede.ahtools.hud.HudPositionScreen;
import dev.exdede.ahtools.mc.Tr;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.option.KeybindsScreen;

import java.util.List;

/**
 * The hotkey row opens the game's own controls screen instead of binding keys
 * here: a second binder would only be a second place to look.
 */
public final class GeneralTab {
    private GeneralTab() {}

    public static List<Row> build() {
        return List.of(
            Rows.toggle(Tr.t("ahtools.general.debug_logging"), Configs.General.DEBUG_LOGGING)
                .withTooltip(Tr.t("ahtools.tip.debug_logging")),
            Rows.cycle(Tr.t("ahtools.general.accent"), Configs.General.GUI_ACCENT, "ahtools.accent.")
                .withTooltip(Tr.t("ahtools.tip.accent")),
            Rows.cycle(Tr.t("ahtools.general.server_profile"), Configs.General.SERVER_PROFILE, "ahtools.profile.")
                .withTooltip(Tr.t("ahtools.tip.server_profile")),
            Rows.toggle(Tr.t("ahtools.general.hud"), Configs.General.HUD_ENABLED)
                .withTooltip(Tr.t("ahtools.tip.hud")),
            Rows.toggle(Tr.t("ahtools.general.hud_rate"), Configs.General.HUD_SHOW_RATE)
                .withTooltip(Tr.t("ahtools.tip.hud_rate")),
            Rows.toggle(Tr.t("ahtools.general.hud_sales"), Configs.General.HUD_SHOW_SALES)
                .withTooltip(Tr.t("ahtools.tip.hud_sales")),
            Rows.action(Tr.t("ahtools.general.reposition_hud"), () -> {
                MinecraftClient client = MinecraftClient.getInstance();
                client.setScreen(new HudPositionScreen(client.currentScreen));
            }).withTooltip(Tr.t("ahtools.tip.reposition_hud")),
            Rows.action(Tr.t("ahtools.general.hotkeys"), () -> {
                MinecraftClient client = MinecraftClient.getInstance();
                client.setScreen(new KeybindsScreen(client.currentScreen, client.options));
            }).withTooltip(Tr.t("ahtools.tip.hotkeys")));
    }
}
