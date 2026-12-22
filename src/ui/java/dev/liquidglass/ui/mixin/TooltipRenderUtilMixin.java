package dev.liquidglass.ui.mixin;

import dev.liquidglass.ui.*;

import dev.liquidglass.api.Glass;
import dev.liquidglass.api.GlassStyle;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces the standard dark purple-bordered tooltip box with a rounded frosted dark Liquid Glass
 * pane so bright item & enchantment labels remain sharp while letting the scene refract through.
 */
@Mixin(TooltipRenderUtil.class)
abstract class TooltipRenderUtilMixin {
    @Inject(method = "extractTooltipBackground", at = @At("HEAD"), cancellable = true)
    private static void liquidglass$tooltipPane(GuiGraphicsExtractor gui, int x, int y, int width, int height,
                                                Identifier style, CallbackInfo ci) {
        if (!GlassUiConfig.tooltipsEnabled() || style != null) return;
        int bx = x - 6;
        int by = y - 6;
        int bw = width + 12;
        int bh = height + 12;
        int radius = Math.min(8, Math.min(bw, bh) / 2);
        Glass.withStyle(GlassStyle.DARK, () -> GlassUi.pane(gui, bx, by, bw, bh, 0.94f, radius));
        ci.cancel();
    }
}
