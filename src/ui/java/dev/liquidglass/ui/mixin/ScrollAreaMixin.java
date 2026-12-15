package dev.liquidglass.ui.mixin;

import dev.liquidglass.ui.*;

import dev.liquidglass.api.Glass;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Turns vanilla scrollbar tracks and thumbs across all selection lists & scroll areas into
 * rounded translucent Liquid Glass pills.
 */
@Mixin(AbstractScrollArea.class)
abstract class ScrollAreaMixin extends AbstractWidget {
    @Shadow private boolean scrolling;
    @Shadow protected abstract boolean scrollable();
    @Shadow protected abstract boolean isOverScrollbar(double x, double y);

    protected ScrollAreaMixin(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Redirect(method = "extractBackground", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void liquidglass$track(GuiGraphicsExtractor gui, GuiPipeline pipeline, Identifier sprite,
                                   int x, int y, int width, int height) {
        GlassUi.pill(gui, x + 1, y, Math.max(2, width - 2), height,
            GlassUi.dark() ? 0x1cffffff : 0x22000000);
    }

    @Redirect(method = "extractScrollbar", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void liquidglass$thumb(GuiGraphicsExtractor gui, GuiPipeline pipeline, Identifier sprite,
                                   int x, int y, int width, int height) {
        if (!scrollable()) {
            GlassUi.pill(gui, x + 1, y, Math.max(2, width - 2), height, 0x22ffffff);
            return;
        }
        boolean activeThumb = scrolling || isOverScrollbar(gui.mouseX(), gui.mouseY());
        int inset = activeThumb ? 0 : 1;
        Glass.draw(gui, x + inset, y, Math.max(4, width - inset * 2), height, false, activeThumb ? 0.98f : 0.78f);
    }
}
