package dev.liquidglass.ui.mixin;

import dev.liquidglass.ui.GlassUi;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Flushes queued button text lenses before drawing the cursor-carried item stack so dragged
 * inventory items are never refracted by buttons underneath them.
 */
@Mixin(AbstractContainerScreen.class)
abstract class AbstractContainerScreenMixin {
    @Inject(method = "extractCarriedItem", at = @At("HEAD"))
    private void liquidglass$flushBeforeCarriedItem(GuiGraphicsExtractor gui, CallbackInfo ci) {
        GlassUi.flushTextLenses(gui);
    }
}
