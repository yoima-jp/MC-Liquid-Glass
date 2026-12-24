package dev.liquidglass.ui.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.liquidglass.ui.GlassUi;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Routes ActiveTextCollector labels through the active Liquid Glass font only while rendering a
 * Liquid Glass replaced control, leaving vanilla chat, books, and custom non-Glass widgets untouched.
 * Inside a dialog it also replaces the fixed white, shadowed text, which cannot be read on a light pane.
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

    // Covers every widget that draws through a collector (button, checkbox, text) without a mixin for each of them.
    @WrapOperation(method = "accept(Lnet/minecraft/client/gui/TextAlignment;IILnet/minecraft/client/gui/ActiveTextCollector$Parameters;Lnet/minecraft/util/FormattedCharSequence;)V",
        at = @At(value = "NEW", target = "net/minecraft/client/renderer/state/gui/GuiTextRenderState"))
    private GuiTextRenderState liquidglass$dialogText(Font font, FormattedCharSequence text, Matrix3x2fc pose, int x, int y,
                                                      int color, int backgroundColor, boolean shadow, boolean includeEmpty,
                                                      ScreenRectangle scissor, Operation<GuiTextRenderState> original) {
        var dialog = GlassUi.dialogText();
        if (dialog != null) {
            text = dialog.keepColors() ? GlassUi.readable(text) : GlassUi.uncolored(text);
            // The collector has already put the widget's opacity into the alpha channel.
            color = color & 0xff000000 | dialog.rgb();
            shadow = false;
        }
        return original.call(font, text, pose, x, y, color, backgroundColor, shadow, includeEmpty, scissor);
    }
}
