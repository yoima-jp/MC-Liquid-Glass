package dev.liquidglass.ui.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.liquidglass.GlassMotion;
import dev.liquidglass.api.Glass;
import dev.liquidglass.ui.CustomGlassButton;
import dev.liquidglass.ui.GlassButtonHook;
import dev.liquidglass.ui.GlassUi;
import dev.liquidglass.ui.MouseState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractButton.class)
abstract class ButtonMixin extends AbstractWidget.WithInactiveMessage implements GlassButtonHook {
    @Unique private final GlassMotion liquidglass$motion = new GlassMotion();
    @Unique private boolean liquidglass$standard;
    @Unique private boolean liquidglass$drewLabel;
    @Unique private MouseButtonEvent liquidglass$press;
    @Unique private int liquidglass$pressReleases;

    protected ButtonMixin(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Override
    public GlassMotion liquidglass$motion() {
        return liquidglass$motion;
    }

    @Override
    public void liquidglass$markStandard() {
        liquidglass$standard = true;
    }

    @Override
    public boolean liquidglass$isPressed() {
        var screen = Minecraft.getInstance().gui.screen();
        if (!isFocused()) liquidglass$motion.keyUp();
        if (screen == null || !screen.isDragging() || !isFocused()
            || MouseState.leftReleases() != liquidglass$pressReleases) {
            liquidglass$press = null;
        }
        return liquidglass$press != null;
    }

    @Unique
    private boolean liquidglass$isCustomControl() {
        return this instanceof CustomGlassButton custom && custom.liquidglass$handlesOwnControl();
    }

    @WrapMethod(method = "extractDefaultLabel")
    private void liquidglass$drawDefaultLabel(ActiveTextCollector collector, Operation<Void> original) {
        liquidglass$drewLabel = true;
        if (liquidglass$standard) {
            GlassUi.withVanillaGlassFont(() -> original.call(collector));
        } else {
            original.call(collector);
        }
    }

    @WrapMethod(method = "extractWidgetRenderState")
    private void liquidglass$contents(GuiGraphicsExtractor gui, Operation<Void> original) {
        if (GlassUi.isAnchoredByActivePopup(this)) return;
        liquidglass$standard = false;
        liquidglass$drewLabel = false;
        gui.pose().pushMatrix();
        original.call(gui);
        gui.pose().popMatrix();
        // Only apply horizontal edge refraction to buttons that actually rendered an overflowing
        // text label (excludes icon-only buttons like Language / Accessibility / Recipe Book).
        if (liquidglass$standard && liquidglass$drewLabel && width > height + 8 && !getMessage().getString().isEmpty()) {
            int textW = GlassUi.font().width(getMessage());
            if (textW > width - 6) {
                Glass.queueTextLens(liquidglass$motion.textLensQuad(1.0f));
            }
        }
    }

    // Opening the next screen on mouse-down would discard the button before its first pressed frame.
    @Inject(method = "onClick", at = @At("HEAD"), cancellable = true)
    private void liquidglass$grab(MouseButtonEvent event, boolean doubleClick, CallbackInfo ci) {
        if (liquidglass$isCustomControl()) return;
        if (!liquidglass$standard || !event.isLeftMouse() || !shouldTakeFocusAfterInteraction()) return;
        liquidglass$press = event;
        liquidglass$pressReleases = MouseState.leftReleases();
        liquidglass$motion.grab(this, event);
        ci.cancel();
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (event.isSelection()) liquidglass$motion.keyUp();
        return super.keyReleased(event);
    }

    @Inject(method = "keyPressed", at = @At("HEAD"))
    private void liquidglass$keyLight(KeyEvent event, CallbackInfoReturnable<Boolean> ci) {
        if (liquidglass$isCustomControl()) return;
        if (liquidglass$standard && isActive() && event.isSelection() && !event.repeat()) liquidglass$motion.keyDown();
    }

    @Override
    public void onRelease(MouseButtonEvent event) {
        super.onRelease(event);
        if (liquidglass$isCustomControl()) {
            liquidglass$press = null;
            return;
        }
        var press = liquidglass$press;
        liquidglass$press = null;
        if (press != null && event.isLeftMouse() && isActive() && areCoordinatesInRectangle(event.x(), event.y())) {
            ((AbstractButton)(Object)this).onPress(press);
        }
    }

    @Redirect(method = "extractDefaultSprite", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIIII)V"))
    private void liquidglass$button(GuiGraphicsExtractor gui, GuiPipeline pipeline, Identifier sprite,
                                     int x, int y, int width, int height, int color) {
        if (!dev.liquidglass.ui.GlassUiConfig.buttonsEnabled()) { gui.blitSprite(pipeline, sprite, x, y, width, height, color); return; }
        liquidglass$standard = true;
        liquidglass$motion.draw(gui, this, sprite.getPath().equals("widget/button_highlighted"), liquidglass$isPressed(), -1);
    }
}
