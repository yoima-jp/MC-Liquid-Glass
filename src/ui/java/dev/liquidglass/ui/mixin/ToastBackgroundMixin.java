package dev.liquidglass.ui.mixin;

import dev.liquidglass.ui.*;

import dev.liquidglass.api.Glass;
import dev.liquidglass.api.GlassStyle;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Replaces vanilla toast background sprites with rounded frosted Liquid Glass panes.
 */
@Mixin({SystemToast.class, AdvancementToast.class, RecipeToast.class, TutorialToast.class})
abstract class ToastBackgroundMixin {
    @Redirect(method = "extractRenderState", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void liquidglass$toastPane(GuiGraphicsExtractor gui, GuiPipeline pipeline, Identifier sprite,
                                       int x, int y, int width, int height) {
        if (!GlassUiConfig.toastsEnabled() || !sprite.getPath().startsWith("toast/")) {
            gui.blitSprite(pipeline, sprite, x, y, width, height);
            return;
        }
        // Recipe/Tutorial toasts use dark ink on light toast backgrounds; Advancement/System use light ink.
        boolean darkInk = sprite.getPath().endsWith("recipe") || sprite.getPath().endsWith("tutorial");
        GlassStyle style = darkInk ? GlassStyle.LIGHT : GlassStyle.DARK;
        int radius = Math.min(11, Math.min(width, height) / 2);
        Glass.withStyle(style, () -> GlassUi.pane(gui, x, y, width, height, 0.94f, radius));
    }
}
