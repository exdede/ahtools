package dev.exdede.ahtools.mc;

import dev.exdede.ahtools.gui.RestockWarningScreen;
import dev.exdede.ahtools.gui.RiskWarningScreen;
import net.minecraft.client.Minecraft;

/** Opening screens from code that should not know about Minecraft. */
public final class Screens {
    private Screens() {}

    public static void openRestockWarning(Runnable onAccept) {
        Minecraft client = Minecraft.getInstance();
        client.setScreen(new RestockWarningScreen(client.screen, onAccept));
    }

    public static void openRiskWarning(Runnable onAccept) {
        Minecraft client = Minecraft.getInstance();
        client.setScreen(new RiskWarningScreen(client.screen, onAccept));
    }
}
