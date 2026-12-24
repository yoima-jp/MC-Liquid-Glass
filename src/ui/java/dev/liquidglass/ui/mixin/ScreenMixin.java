package dev.liquidglass.ui.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.liquidglass.ui.GlassUi;
import dev.liquidglass.ui.SearchBoxHook;
import dev.liquidglass.ui.SearchDropdownOverlay;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Renders the active Liquid Glass search suggestion dropdown above screen widgets and lets Esc
 * clear an active search box before closing the screen.
 */
@Mixin(Screen.class)
abstract class ScreenMixin {
    @Shadow public int height;

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void liquidglass$escClearsSearchFirst(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (event.key() != InputConstants.KEY_ESCAPE) return;
        GuiEventListener focused = ((Screen) (Object) this).getFocused();
        if (focused instanceof SearchBoxHook hook && hook.liquidglass$clearSearchOnEscape()) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("HEAD"))
    private void liquidglass$clearTextLenses(GuiGraphicsExtractor gui, CallbackInfo ci) {
        GlassUi.clearTextLenses();
    }

    // Flush any text lenses queued during extractBackground (e.g. GlassPopup rendering its parent
    // screen behind the popup) before foreground widgets draw over them.
    @Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/screens/Screen;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"))
    private void liquidglass$flushBackgroundTextLenses(GuiGraphicsExtractor gui, CallbackInfo ci) {
        GlassUi.flushTextLenses(gui);
    }

    @Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;extractDeferredElements()V"))
    private void liquidglass$renderSearchDropdown(GuiGraphicsExtractor gui, CallbackInfo ci) {
        GlassUi.flushTextLenses(gui);
        SearchDropdownOverlay.render(gui, height);
    }
}
