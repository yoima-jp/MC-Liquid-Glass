package dev.liquidglass.ui.mixin;

import dev.liquidglass.ui.*;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Replaces the sharp black-and-white vanilla selection rectangle in lists (worlds, servers,
 * packs, languages, options) with a soft rounded Liquid Glass highlight card.
 */
@Mixin(AbstractSelectionList.class)
abstract class SelectionListMixin {
    @Redirect(method = "extractSelection", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V", ordinal = 0))
    private void liquidglass$selectionOuter(GuiGraphicsExtractor gui, int x1, int y1, int x2, int y2, int color) {
        boolean focused = (color & 0x00ffffff) == 0x00ffffff;
        GlassUi.pill(gui, x1, y1, x2 - x1, y2 - y1, focused ? 0x36ffffff : 0x22ffffff);
    }

    @Redirect(method = "extractSelection", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V", ordinal = 1))
    private void liquidglass$selectionInner(GuiGraphicsExtractor gui, int x1, int y1, int x2, int y2, int color) {
        GlassUi.pill(gui, x1, y1, Math.max(2, x2 - x1), Math.max(2, y2 - y1),
            GlassUi.dark() ? 0x30000000 : 0x24000000);
    }
}
