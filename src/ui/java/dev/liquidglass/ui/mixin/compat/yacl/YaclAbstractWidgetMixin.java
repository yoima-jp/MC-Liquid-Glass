package dev.liquidglass.ui.mixin.compat.yacl;

import dev.isxander.yacl3.gui.AbstractWidget;
import dev.liquidglass.api.Glass;
import dev.liquidglass.ui.GlassUiConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = AbstractWidget.class, remap = false)
abstract class YaclAbstractWidgetMixin {
    @Inject(method = "drawButtonRect", at = @At("HEAD"), cancellable = true, remap = false)
    protected void liquidglass$button(GuiGraphicsExtractor gui, int x1, int y1, int x2, int y2,
                                      boolean hovered, boolean enabled, CallbackInfo ci) {
        if (!GlassUiConfig.modCompatEnabled()) return;
        int left = Math.min(x1, x2), right = Math.max(x1, x2);
        int top = Math.min(y1, y2), bottom = Math.max(y1, y2);
        int w = right - left, h = bottom - top;
        if (w > 0 && h > 0) {
            Glass.draw(gui, left, top, w, h, true, !enabled ? 0.45f : hovered ? 0.96f : 0.80f);
        }
        ci.cancel();
    }
}
