package dev.liquidglass.mixin;

import net.minecraft.client.gui.components.EditBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Prevents EditBox.scrollTo() from landing displayPos on the trailing half of a UTF-16 surrogate pair. */
@Mixin(EditBox.class)
abstract class EditBoxScrollMixin {
    @Shadow private String value;
    @Shadow private int displayPos;

    @Inject(method = "scrollTo", at = @At("RETURN"))
    private void liquidglass$avoidSplitSurrogate(int pos, CallbackInfo ci) {
        if (value == null || displayPos <= 0 || displayPos >= value.length()) return;
        if (Character.isLowSurrogate(value.charAt(displayPos))
            && Character.isHighSurrogate(value.charAt(displayPos - 1))) {
            displayPos++;
        }
    }
}
