package dev.liquidglass.ui.mixin;

import dev.liquidglass.ui.GlassUiConfig;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Because RecipeBookToggleButton activates on mouse release via ButtonMixin, setting vanilla's
 * buttonClicked flag there would consume the NEXT unrelated mouseReleased in the inventory.
 * Skipping that flag keeps release-to-open and normal inventory dragging both working cleanly.
 * With button replacement off the toggle is vanilla again and fires on press, so it needs the flag.
 */
@Mixin(InventoryScreen.class)
abstract class InventoryScreenMixin {
    @Inject(method = "onRecipeBookButtonClick", at = @At("HEAD"), cancellable = true)
    private void liquidglass$skipStaleReleaseGuard(CallbackInfo ci) {
        if (GlassUiConfig.buttonsEnabled()) ci.cancel();
    }
}
