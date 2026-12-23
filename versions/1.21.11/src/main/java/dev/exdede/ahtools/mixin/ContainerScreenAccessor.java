package dev.exdede.ahtools.mixin;

import net.minecraft.client.gui.screen.ingame.HandledScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Where an inventory screen sits, which moves when the recipe book is open. */
@Mixin(HandledScreen.class)
public interface ContainerScreenAccessor {
    @Accessor("x")
    int ahtools$leftPos();

    @Accessor("y")
    int ahtools$topPos();
}
