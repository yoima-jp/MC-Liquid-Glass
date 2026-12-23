package dev.liquidglass.ui.mixin;

import dev.liquidglass.ui.*;

import dev.liquidglass.api.Glass;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.Toast;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds the Liquid Glass gather/ripple pull wave behind vanilla Minecraft toasts as they appear.
 */
@Mixin(targets = "net.minecraft.client.gui.components.toasts.ToastManager$ToastInstance")
abstract class ToastInstanceMixin<T extends Toast> {
    @Shadow @Final private T toast;
    @Shadow @Final private int firstSlotIndex;
    @Shadow private float visiblePortion;
    @Shadow protected boolean hasFinishedRendering;

    @Unique private long liquidglass$waveStart;

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void liquidglass$toastRipple(GuiGraphicsExtractor gui, int screenWidth, CallbackInfo ci) {
        if (!GlassUiConfig.toastsEnabled() || hasFinishedRendering) return;
        if (liquidglass$waveStart == 0) {
            liquidglass$waveStart = System.nanoTime();
        }
        double elapsedMs = (System.nanoTime() - liquidglass$waveStart) * 1e-6 - 48.0;
        if (elapsedMs >= 0 && elapsedMs < 1460.0) {
            int cx = Math.round(toast.xPos(screenWidth, visiblePortion) + toast.width() * 0.5f);
            int cy = Math.round(toast.yPos(firstSlotIndex) + toast.height() * 0.5f);
            Glass.gather(gui, cx, cy, elapsedMs);
        }
    }
}
