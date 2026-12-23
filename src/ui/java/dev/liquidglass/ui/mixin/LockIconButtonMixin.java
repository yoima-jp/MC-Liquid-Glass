package dev.liquidglass.ui.mixin;

import dev.liquidglass.ui.*;

import dev.liquidglass.GlassMotion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.LockIconButton;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Gives the difficulty LockIconButton the same Liquid Glass pill & press physics as standard buttons
 * while drawing a clean padlock glyph on top.
 */
@Mixin(LockIconButton.class)
abstract class LockIconButtonMixin {
    @Shadow public abstract boolean isLocked();

    @Inject(method = "extractContents", at = @At("HEAD"), cancellable = true)
    private void liquidglass$lockButton(GuiGraphicsExtractor gui, CallbackInfo ci) {
        if (!GlassUiConfig.buttonsEnabled()) return;
        var self = (LockIconButton) (Object) this;
        var screen = Minecraft.getInstance().gui.screen();
        GlassMotion motion = this instanceof GlassButtonHook hook ? hook.liquidglass$motion() : null;
        if (motion == null) return;
        ((GlassButtonHook) this).liquidglass$markStandard();
        boolean held = screen != null && screen.isDragging() && self.isFocused();
        motion.draw(gui, self, self.isHighlighted(), held, -1);

        // Draw crisp vanilla lock icon centered inside the glass button (without its opaque stone box).
        int cx = self.getX() + self.getWidth() / 2;
        int cy = self.getY() + self.getHeight() / 2;
        int ink = self.isActive() ? GlassUi.ink() : 0xff9a9a9a;
        // Padlock body
        gui.fill(cx - 4, cy - 1, cx + 4, cy + 5, ink);
        // Keyhole dot
        gui.fill(cx - 1, cy + 1, cx + 1, cy + 3, GlassUi.dark() ? 0xff222222 : 0xaa303030);
        // Shackle (closed when locked, raised/open on right when unlocked)
        gui.fill(cx - 3, cy - 5, cx - 2, cy - 1, ink);
        gui.fill(cx - 2, cy - 6, cx + 2, cy - 5, ink);
        if (isLocked()) {
            gui.fill(cx + 2, cy - 5, cx + 3, cy - 1, ink);
        } else {
            gui.fill(cx + 2, cy - 5, cx + 3, cy - 3, ink);
        }
        ci.cancel();
    }
}
