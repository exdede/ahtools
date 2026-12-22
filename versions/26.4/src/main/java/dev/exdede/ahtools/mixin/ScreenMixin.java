package dev.exdede.ahtools.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.exdede.ahtools.mc.VirtualCursor;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;

/** Draws the restock cursor over the screen it is working on. */
@Mixin(Screen.class)
public abstract class ScreenMixin {
    @WrapMethod(method = "extractRenderStateWithTooltipAndSubtitles")
    private void ahtools$restockCursor(GuiGraphicsExtractor context, Operation<Void> original) {
        int[] at = VirtualCursor.override((Screen) (Object) this, context.mouseX(), context.mouseY());
        if (at == null) {
            original.call(context);
            return;
        }
        ((GuiMouseAccessor) context).ahtools$setMouseX(at[0]);
        ((GuiMouseAccessor) context).ahtools$setMouseY(at[1]);
        original.call(context);
        VirtualCursor.draw(context, at[0], at[1]);
    }
}
