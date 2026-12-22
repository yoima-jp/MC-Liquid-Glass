package dev.liquidglass.ui.mixin.compat.sodium;

import dev.liquidglass.api.Glass;
import dev.liquidglass.ui.GlassUiConfig;
import net.caffeinemc.mods.sodium.client.gui.widgets.CenteredFlatWidget;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = CenteredFlatWidget.class, remap = false)
abstract class SodiumCenteredFlatWidgetMixin {
    @Shadow private boolean selected;

    @Redirect(method = "extractRenderState", at = @At(value = "INVOKE",
        target = "Lnet/caffeinemc/mods/sodium/client/gui/widgets/CenteredFlatWidget;drawRect(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIII)V",
        ordinal = 0), remap = false)
    private void liquidglass$background(CenteredFlatWidget self, GuiGraphicsExtractor gui,
                                        int x1, int y1, int x2, int y2, int color) {
        if (!GlassUiConfig.modCompatEnabled()) {
            gui.fill(x1, y1, x2, y2, color);
            return;
        }
        int w = x2 - x1, h = y2 - y1;
        if (w > 0 && h > 0) {
            Glass.draw(gui, x1, y1, w, h, false, selected || self.isHovered() ? 0.94f : 0.72f);
        }
    }
}
