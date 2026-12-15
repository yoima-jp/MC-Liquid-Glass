package dev.liquidglass.gallery.mixin;

import dev.liquidglass.gallery.GalleryScreen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class GalleryKey {
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void gallery(long window, int action, KeyEvent event, CallbackInfo ci) {
        if (event.key() != InputConstants.KEY_F8) return;
        var mc = Minecraft.getInstance();
        if (window != mc.getWindow().handle() || !mc.isGameLoadFinished()) return;
        if (action == 1) {
            if (mc.gui.screen() instanceof GalleryScreen gallery) gallery.onClose();
            else mc.gui.setScreen(new GalleryScreen(mc.gui.screen()));
        }
        ci.cancel();
    }
}
