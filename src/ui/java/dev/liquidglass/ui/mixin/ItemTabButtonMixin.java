package dev.liquidglass.ui.mixin;

import dev.liquidglass.ui.*;

import dev.liquidglass.api.Glass;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.ItemTabButton;
import net.minecraft.client.gui.components.TabButton;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Replaces the brown vanilla Recipe Book side tab sprites with smooth Liquid Glass capsules.
 */
@Mixin(ItemTabButton.class)
abstract class ItemTabButtonMixin {
    @Redirect(method = "extractWidgetRenderState", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void liquidglass$sideTab(GuiGraphicsExtractor gui, GuiPipeline pipeline, Identifier sprite,
                                     int x, int y, int width, int height) {
        // Only style Recipe Book side tabs; leave Creative inventory category tabs vanilla.
        if (!sprite.getPath().startsWith("recipe_book/")) {
            gui.blitSprite(pipeline, sprite, x, y, width, height);
            return;
        }
        var self = (TabButton) (Object) this;
        boolean selected = self.isSelected();
        boolean hovered = self.isHovered() || self.isFocused();
        int padY = 2;
        if (selected) {
            GlassUi.card(gui, x + 2, y + padY, width - 2, height - padY * 2, 0.96f, 9);
        } else {
            Glass.draw(gui, x + 4, y + padY, width - 5, height - padY * 2, true, hovered ? 0.92f : 0.72f);
        }
    }
}
