package dev.liquidglass.ui.mixin.compat.sodium;

import dev.liquidglass.ui.GlassUiConfig;
import net.caffeinemc.mods.sodium.client.gui.widgets.SearchWidget;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = SearchWidget.class, remap = false)
abstract class SodiumSearchWidgetMixin {
    @Redirect(method = "extractRenderState", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"), remap = false)
    private void liquidglass$fill(GuiGraphicsExtractor gui, int x1, int y1, int x2, int y2, int color) {
        // The inner EditBox only gets its glass background while input replacement is on.
        if (!GlassUiConfig.modCompatEnabled() || !GlassUiConfig.inputsEnabled()) {
            gui.fill(x1, y1, x2, y2, color);
        }
    }
}
