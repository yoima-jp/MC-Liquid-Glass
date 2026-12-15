package dev.liquidglass.ui;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.liquidglass.GlassMotion;
import net.minecraft.client.Minecraft;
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
abstract class ButtonMixin extends AbstractWidget.WithInactiveMessage {
    @Unique private final GlassMotion liquidglass$motion = new GlassMotion();
    @Unique private boolean liquidglass$standard;
    @Unique private MouseButtonEvent liquidglass$press;

    protected ButtonMixin(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @WrapMethod(method = "extractWidgetRenderState")
    private void liquidglass$contents(GuiGraphicsExtractor gui, Operation<Void> original) {
        liquidglass$standard = false;
        gui.pose().pushMatrix();
        original.call(gui);
        gui.pose().popMatrix();
    }

    // Opening the next screen on mouse-down would discard the button before its first pressed frame.
    @Inject(method = "onClick", at = @At("HEAD"), cancellable = true)
    private void liquidglass$grab(MouseButtonEvent event, boolean doubleClick, CallbackInfo ci) {
        if (!liquidglass$standard || !event.isLeftMouse() || !shouldTakeFocusAfterInteraction()) return;
        liquidglass$press = event;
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
        if (liquidglass$standard && isActive() && event.isSelection() && !event.repeat()) liquidglass$motion.keyDown();
    }

    @Override
    public void onRelease(MouseButtonEvent event) {
        super.onRelease(event);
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
        liquidglass$standard = true;
        var screen = Minecraft.getInstance().gui.screen();
        if (!isFocused()) liquidglass$motion.keyUp();
        if (screen == null || !screen.isDragging() || !isFocused()) liquidglass$press = null;
        liquidglass$motion.draw(gui, this, sprite.getPath().equals("widget/button_highlighted"), liquidglass$press != null, -1);
    }
}
