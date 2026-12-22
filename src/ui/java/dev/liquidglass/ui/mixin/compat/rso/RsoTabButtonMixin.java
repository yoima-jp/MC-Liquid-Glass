package dev.liquidglass.ui.mixin.compat.rso;

import dev.liquidglass.api.Glass;
import dev.liquidglass.ui.GlassUiConfig;
import me.flashyreese.mods.reeses_sodium_options.client.gui.widget.BaseWidget;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "me.flashyreese.mods.reeses_sodium_options.client.gui.frame.tab.TabButtonWidget", remap = false)
abstract class RsoTabButtonMixin {
    @Shadow private boolean selected;

    @Redirect(method = "extractRenderState", at = @At(value = "INVOKE",
        target = "Lme/flashyreese/mods/reeses_sodium_options/client/gui/frame/tab/TabButtonWidget;drawRect(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIII)V",
        ordinal = 0), remap = false)
    private void liquidglass$background(@Coerce BaseWidget self, GuiGraphicsExtractor gui,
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
