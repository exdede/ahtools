package dev.exdede.ahtools.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Screens read the mouse from the graphics they draw into, so that is where the drawn cursor goes. */
@Mixin(GuiGraphicsExtractor.class)
public interface GuiMouseAccessor {
    @Mutable
    @Accessor("mouseX")
    void ahtools$setMouseX(int mouseX);

    @Mutable
    @Accessor("mouseY")
    void ahtools$setMouseY(int mouseY);
}
