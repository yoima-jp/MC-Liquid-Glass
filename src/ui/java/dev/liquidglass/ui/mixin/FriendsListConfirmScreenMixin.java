package dev.liquidglass.ui.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.liquidglass.ui.DialogScreenHook;
import dev.liquidglass.ui.GlassUi;
import dev.liquidglass.ui.GlassUiConfig;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.friends.FriendsListConfirmScreen;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The dialog itself comes from ConfirmScreenMixin. This removes what the subclass adds on top. */
@Mixin(FriendsListConfirmScreen.class)
abstract class FriendsListConfirmScreenMixin {
    @WrapWithCondition(method = "extractBackground", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private boolean liquidglass$hidePanel(GuiGraphicsExtractor gui, GuiPipeline pipeline, Identifier sprite,
                                          int x, int y, int width, int height) {
        return !((DialogScreenHook) this).liquidglass$dialog().active();
    }

    // This text widget stays because it holds a link. It wraps with the font it was built with but is drawn with the
    // glass font, so both have to be the same.
    @ModifyExpressionValue(method = "addMessage", at = @At(value = "FIELD",
        target = "Lnet/minecraft/client/gui/screens/friends/FriendsListConfirmScreen;font:Lnet/minecraft/client/gui/Font;"))
    private Font liquidglass$font(Font original) {
        return GlassUiConfig.buttonsEnabled() ? GlassUi.font() : original;
    }
}
