package dev.liquidglass.ui.mixin;

import dev.liquidglass.api.Glass;
import dev.liquidglass.ui.GlassUi;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.recipebook.RecipeButton;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Styles Recipe Book item grid cells and hover highlights as translucent Liquid Glass pills.
 */
@Mixin(RecipeButton.class)
abstract class RecipeButtonMixin {
    @Shadow private RecipeCollection collection;
    @Shadow protected abstract boolean hasMultipleRecipes();

    @Redirect(method = "extractContents", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void liquidglass$recipeCell(GuiGraphicsExtractor gui, GuiPipeline pipeline, Identifier sprite,
                                        int x, int y, int width, int height) {
        var self = (RecipeButton) (Object) this;
        boolean craftable = collection != null && collection.hasCraftable();
        boolean hovered = self.isHovered() || self.isFocused();
        if (craftable) {
            Glass.draw(gui, x + 1, y + 1, width - 2, height - 2, false, hovered ? 0.96f : 0.78f);
        } else {
            GlassUi.pill(gui, x + 1, y + 1, width - 2, height - 2, hovered ? 0x55d84c5c : 0x3ad84c5c);
        }
        if (hasMultipleRecipes()) {
            gui.fill(x + width - 5, y + 3, x + width - 3, y + 5, craftable ? 0xccffffff : 0xbbffaaaa);
        }
    }

    @Inject(method = "extractHighlight", at = @At("HEAD"), cancellable = true)
    private void liquidglass$recipeHighlight(GuiGraphicsExtractor gui, Identifier sprite, CallbackInfo ci) {
        var self = (RecipeButton) (Object) this;
        if (sprite.getPath().contains("back")) {
            GlassUi.pill(gui, self.getX() + 1, self.getY() + 1, self.getWidth() - 2, self.getHeight() - 2, 0x38ffffff);
        }
        ci.cancel();
    }
}
