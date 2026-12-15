package dev.liquidglass.verify;

import dev.liquidglass.Shots;

import com.mojang.blaze3d.pipeline.RenderTarget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderTarget.class)
abstract class Backdrop {
    @Inject(method = "copyColorFrom", at = @At("TAIL"))
    private void captureBackground(RenderTarget source, CallbackInfo ci) {
        var target = (RenderTarget)(Object)this;
        if (Shots.isolated && target.getColorTexture().getLabel().contains("Liquid Glass")) {
            Shots.save(target, "background");
        }
    }
}
