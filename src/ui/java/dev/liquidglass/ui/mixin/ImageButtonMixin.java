package dev.liquidglass.ui.mixin;

import dev.liquidglass.GlassMotion;
import dev.liquidglass.ui.GlassButtonHook;
import dev.liquidglass.ui.GlassUiConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Styles AbstractRecipeBookScreen$RecipeBookToggleButton as a standard Liquid Glass button
 * supporting press-hold, pull-drag, and Menu-style opening on release (with InventoryScreenMixin
 * neutralizing vanilla's stale buttonClicked flag).
 */
@Mixin(ImageButton.class)
abstract class ImageButtonMixin {
    @Unique private static ItemStack liquidglass$bookIcon;

    @Unique
    private boolean liquidglass$isRecipeToggle() {
        return getClass().getName().endsWith("$RecipeBookToggleButton");
    }

    @Inject(method = "extractContents", at = @At("HEAD"), cancellable = true)
    private void liquidglass$drawRecipeMenuButton(GuiGraphicsExtractor gui, CallbackInfo ci) {
        if (!GlassUiConfig.buttonsEnabled() || !liquidglass$isRecipeToggle()) return;
        var self = (ImageButton) (Object) this;
        if (!(this instanceof GlassButtonHook hook)) return;
        hook.liquidglass$markStandard();
        GlassMotion motion = hook.liquidglass$motion();
        motion.draw(gui, self, self.isHighlighted(), hook.liquidglass$isPressed(), -1);

        if (liquidglass$bookIcon == null) {
            liquidglass$bookIcon = new ItemStack(Items.KNOWLEDGE_BOOK);
        }
        float cx = self.getX() + self.getWidth() * 0.5f;
        float cy = self.getY() + self.getHeight() * 0.5f;
        var pose = gui.pose();
        pose.pushMatrix();
        pose.translate(cx, cy).scale(0.82f).translate(-8f, -8f);
        gui.fakeItem(liquidglass$bookIcon, 0, 0);
        pose.popMatrix();
        ci.cancel();
    }
}
