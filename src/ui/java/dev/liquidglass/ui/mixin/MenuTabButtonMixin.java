package dev.liquidglass.ui.mixin;

import dev.liquidglass.ui.*;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.tabs.MenuTabBar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Suppresses vanilla tab sprite & underline painting on MenuTabButton since MenuTabBarMixin
 * renders the unified Liquid Glass pill bar and refracting lens across all tabs.
 */
@Mixin(MenuTabBar.MenuTabButton.class)
abstract class MenuTabButtonMixin {
    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"), cancellable = true)
    private void liquidglass$skipVanillaTab(GuiGraphicsExtractor gui, CallbackInfo ci) {
        if (!GlassUiConfig.buttonsEnabled()) return;
        ci.cancel();
    }
}
