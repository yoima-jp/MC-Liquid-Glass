package dev.liquidglass.ui.mixin.compat.iris;

import dev.liquidglass.api.Glass;
import dev.liquidglass.api.GlassStyle;
import dev.liquidglass.ui.GlassUi;
import dev.liquidglass.ui.GlassUiConfig;
import net.irisshaders.iris.gui.GuiUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GuiUtil.class, remap = false)
abstract class IrisGuiUtilMixin {
    @Inject(method = "drawButton", at = @At("HEAD"), cancellable = true, remap = false)
    private static void liquidglass$button(GuiGraphicsExtractor gui, int x, int y, int width, int height,
                                           boolean hovered, boolean disabled, CallbackInfo ci) {
        if (!GlassUiConfig.modCompatEnabled()) return;
        if (width > 0 && height > 0) {
            Glass.draw(gui, x, y, width, height, true, disabled ? 0.45f : hovered ? 0.96f : 0.80f);
        }
        ci.cancel();
    }

    @Inject(method = "drawPanel", at = @At("HEAD"), cancellable = true, remap = false)
    private static void liquidglass$panel(GuiGraphicsExtractor gui, int x, int y, int width, int height,
                                          CallbackInfo ci) {
        if (!GlassUiConfig.modCompatEnabled()) return;
        if (width > 0 && height > 0) {
            Runnable pane = () -> GlassUi.pane(gui, x, y, width, height, 0.94f, Math.min(10, Math.min(width, height) / 2));
            // Iris always writes white text on this panel, so the white frost of CLEAR and LIGHT would hide it.
            // Plain ifs: an enum switch would emit a synthetic helper class inside the mixin package.
            GlassStyle style = Glass.style();
            if (style.mode() == GlassStyle.Mode.CLEAR) Glass.withStyle(style.withClearPanels(true), pane);
            else if (style.mode() == GlassStyle.Mode.LIGHT) Glass.withStyle(GlassStyle.DARK.withTint(0.50f), pane);
            else pane.run();
        }
        ci.cancel();
    }
}
