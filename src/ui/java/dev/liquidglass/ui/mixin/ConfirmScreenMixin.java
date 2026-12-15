package dev.liquidglass.ui.mixin;

import dev.liquidglass.ui.*;

import dev.liquidglass.api.Glass;
import dev.liquidglass.api.GlassStyle;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Frames ConfirmScreen (world/server deletion, external link confirmation, etc.) inside a
 * spring-opening frosted Liquid Glass dialog card matching GlassPopup.Kind.DIALOG.
 */
@Mixin(ConfirmScreen.class)
abstract class ConfirmScreenMixin extends Screen {
    @Shadow @Final protected LinearLayout layout;
    @Unique private long liquidglass$openedAt;

    protected ConfirmScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("RETURN"))
    private void liquidglass$markOpened(CallbackInfo ci) {
        if (liquidglass$openedAt == 0) {
            liquidglass$openedAt = System.nanoTime();
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor gui) {
        super.extractBackground(gui);
        if (layout == null || layout.getWidth() <= 0 || layout.getHeight() <= 0) return;
        double elapsed = liquidglass$openedAt == 0 ? 1.0 : (System.nanoTime() - liquidglass$openedAt) * 1e-9;
        float raw = (float) Math.clamp(elapsed / 0.18, 0.0, 1.0);
        float alpha = 1f - (1f - raw) * (1f - raw);
        double response = elapsed >= 0.6 ? 1.0
            : 1.0 - Math.exp(-9.6 * elapsed) * (Math.cos(12.8 * elapsed) + 0.75 * Math.sin(12.8 * elapsed));
        float scale = (float) (0.94 + 0.06 * response);

        int padX = 20, padY = 16;
        int x = Math.max(8, layout.getX() - padX);
        int y = Math.max(8, layout.getY() - padY);
        int w = Math.min(width - 16, layout.getWidth() + padX * 2);
        int h = Math.min(height - 16, layout.getHeight() + padY * 2);
        float cx = x + w * 0.5f;
        float cy = y + h * 0.5f;

        gui.nextStratum();
        gui.pose().pushMatrix();
        gui.pose().translate(cx, cy).scale(scale, scale).translate(-cx, -cy);
        Glass.withStyle(GlassStyle.DARK, () -> GlassUi.pane(gui, x, y, w, h, alpha * 0.92f, 18));
        gui.pose().popMatrix();
    }
}
