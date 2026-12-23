package dev.liquidglass.ui.mixin.compat.rso;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Exposes the right edge left for the control once the Undo / Reset action buttons are laid out. */
@Mixin(targets = "me.flashyreese.mods.reeses_sodium_options.client.gui.frame.option.AbstractOptionRow", remap = false)
public interface RsoOptionRowAccessor {
    @Invoker("controlLimitX")
    int liquidglass$controlLimitX();
}
