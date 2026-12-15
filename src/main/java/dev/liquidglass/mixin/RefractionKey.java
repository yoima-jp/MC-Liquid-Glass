package dev.liquidglass.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.liquidglass.GlassQuad;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class RefractionKey {
    @Inject(method = "keyPress", at = @At("HEAD"))
    private void toggleRefraction(long window, int action, KeyEvent event, CallbackInfo ci) {
        if (action != 1 || event.key() != InputConstants.KEY_F9 || event.modifiers() != 0) return;
        var mc = Minecraft.getInstance();
        if (window == mc.getWindow().handle() && mc.gui.screen() != null) {
            GlassQuad.strongRefraction = !GlassQuad.strongRefraction;
        }
    }
}
