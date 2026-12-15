package dev.liquidglass.ui.mixin;

import dev.liquidglass.ui.GlassUi;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.recipebook.OverlayRecipeComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeButton;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Turns the right-click multi-recipe OverlayRecipeComponent into a spring-popping Liquid Glass card.
 */
@Mixin(OverlayRecipeComponent.class)
abstract class OverlayRecipeComponentMixin {
    @Unique private final GlassUi.Spring liquidglass$scale = new GlassUi.Spring();

    @Inject(method = "init", at = @At("HEAD"))
    private void liquidglass$startPop(RecipeButton opener, ContextMap context, boolean isFiltering,
                                      int maxX, int maxY, CallbackInfo ci) {
        liquidglass$scale.place(0.84);
    }

    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"))
    private void liquidglass$beginPop(GuiGraphicsExtractor gui, CallbackInfo ci) {
        var self = (OverlayRecipeComponent) (Object) this;
        float s = (float) liquidglass$scale.follow(1.0, 2 * Math.PI / 0.24, 0.72);
        float cx = self.getX() + self.getWidth() * 0.5f;
        float cy = self.getY() + self.getHeight() * 0.5f;
        gui.pose().pushMatrix();
        gui.pose().translate(cx, cy).scale(s, s).translate(-cx, -cy);
    }

    @Redirect(method = "extractWidgetRenderState", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void liquidglass$overlayPane(GuiGraphicsExtractor gui, GuiPipeline pipeline, Identifier sprite,
                                         int x, int y, int width, int height) {
        GlassUi.pane(gui, x - 2, y - 2, width + 4, height + 4, 0.96f, 10);
    }

    @Inject(method = "extractWidgetRenderState", at = @At("RETURN"))
    private void liquidglass$endPop(GuiGraphicsExtractor gui, CallbackInfo ci) {
        gui.pose().popMatrix();
    }
}
