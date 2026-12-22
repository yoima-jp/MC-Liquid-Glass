package dev.liquidglass.ui.mixin;

import dev.liquidglass.ui.GlassUi;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Routes ActiveTextCollector labels through the active Liquid Glass font only while rendering a
 * Liquid Glass replaced control, leaving vanilla chat, books, and custom non-Glass widgets untouched.
 */
@Mixin(targets = "net.minecraft.client.gui.GuiGraphicsExtractor$RenderingTextCollector")
abstract class RenderingTextCollectorMixin {
    @Redirect(method = {
        "accept(Lnet/minecraft/client/gui/TextAlignment;IILnet/minecraft/client/gui/ActiveTextCollector$Parameters;Lnet/minecraft/util/FormattedCharSequence;)V",
        "acceptScrolling(Lnet/minecraft/network/chat/Component;IIIIILnet/minecraft/client/gui/ActiveTextCollector$Parameters;)V"
    }, at = @At(value = "FIELD", target = "Lnet/minecraft/client/Minecraft;font:Lnet/minecraft/client/gui/Font;"))
    private Font liquidglass$font(Minecraft mc) {
        Font active = GlassUi.vanillaGlassTextFont();
        return active != null ? active : mc.font;
    }
}
