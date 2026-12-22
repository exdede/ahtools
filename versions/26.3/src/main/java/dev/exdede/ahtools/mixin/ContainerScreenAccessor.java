package dev.exdede.ahtools.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Where an inventory screen sits, which moves when the recipe book is open. */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccessor {
    @Accessor("leftPos")
    int ahtools$leftPos();

    @Accessor("topPos")
    int ahtools$topPos();
}
