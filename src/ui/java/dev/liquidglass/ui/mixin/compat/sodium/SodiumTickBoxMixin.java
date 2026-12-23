package dev.liquidglass.ui.mixin.compat.sodium;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import dev.liquidglass.GlassMotion;
import dev.liquidglass.ui.GlassUiConfig;
import net.caffeinemc.mods.sodium.client.config.structure.BooleanOption;
import net.caffeinemc.mods.sodium.client.gui.options.control.StatefulControlElement;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.caffeinemc.mods.sodium.client.gui.options.control.TickBoxControl$TickBoxControlElement", remap = false)
abstract class SodiumTickBoxMixin {
    @Shadow @Final private BooleanOption option;
    @Unique private final GlassMotion liquidglass$switchMotion = new GlassMotion();

    @Inject(method = "extractRenderState", at = @At(value = "INVOKE",
        target = "Lnet/caffeinemc/mods/sodium/client/gui/options/control/StatefulControlElement;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",
        shift = At.Shift.AFTER), cancellable = true, remap = false)
    private void liquidglass$switch(GuiGraphicsExtractor gui, CallbackInfo ci) {
        if (!GlassUiConfig.modCompatEnabled()) return;
        StatefulControlElement self = (StatefulControlElement) (Object) this;
        if (option.shouldHideControl() || self.isResetOverlayActive()) {
            ci.cancel();
            return;
        }
        boolean checked = Boolean.TRUE.equals(option.getValidatedValue());
        int switchH = 11;
        int switchW = Math.round(switchH * 137f / 60f);
        // The element's own accessors include the list scroll offset. getDimensions() is the unscrolled layout.
        liquidglass$switchMotion.toggle(
            gui, self.getLimitX() - switchW - 6, self.getCenterY() - switchH / 2,
            switchH, false, false, checked ? 1 : 0, false, option.isEnabled() ? 1.0f : 0.45f
        );
        if (self.isHovered()) gui.requestCursor(CursorTypes.POINTING_HAND);
        ci.cancel();
    }
}
