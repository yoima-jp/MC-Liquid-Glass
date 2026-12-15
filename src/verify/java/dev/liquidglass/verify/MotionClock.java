package dev.liquidglass.verify;

import dev.liquidglass.GlassMotion;
import dev.liquidglass.Shots;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

// Only the timed press and fade use the same 60 Hz clock as the WebGL test.
@Mixin(GlassMotion.class)
abstract class MotionClock {
    @Redirect(method = "draw", at = @At(value = "INVOKE", target = "Ljava/lang/System;nanoTime()J"))
    private long liquidglass$now() {
        return Shots.frameTime == 0 ? System.nanoTime() : Shots.frameTime;
    }
}
