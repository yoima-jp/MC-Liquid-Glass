package dev.liquidglass.ui.mixin.compat.yacl;

import dev.isxander.yacl3.api.Controller;
import dev.isxander.yacl3.api.utils.Dimension;
import dev.isxander.yacl3.gui.controllers.TickBoxController;
import dev.liquidglass.GlassMotion;
import dev.liquidglass.ui.GlassUiConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = TickBoxController.TickBoxControllerElement.class, remap = false)
abstract class YaclTickBoxMixin {
    // Matches ControllerWidget's erased field descriptor Ldev/isxander/yacl3/api/Controller;.
    @Shadow @Final protected Controller<Boolean> control;
    @Shadow public abstract Dimension<Integer> getDimension();
    @Shadow protected abstract int getXPadding();
    @Shadow protected abstract boolean isAvailable();

    @Unique private final GlassMotion liquidglass$switchMotion = new GlassMotion();

    @Inject(method = "extractValueText", at = @At("HEAD"), cancellable = true, remap = false)
    protected void liquidglass$switch(GuiGraphicsExtractor gui, CallbackInfo ci) {
        if (!GlassUiConfig.modCompatEnabled()) return;
        var d = getDimension();
        int switchH = 11;
        int switchW = Math.round(switchH * 137f / 60f);
        int x = d.xLimit() - getXPadding() - switchW;
        int y = d.y() + (d.height() - switchH) / 2;
        liquidglass$switchMotion.toggle(
            gui, x, y, switchH, false, false,
            Boolean.TRUE.equals(control.option().pendingValue()) ? 1 : 0,
            false, isAvailable() ? 1.0f : 0.45f
        );
        ci.cancel();
    }
}
