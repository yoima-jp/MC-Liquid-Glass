package dev.liquidglass.ui.mixin;

import dev.liquidglass.ui.*;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.liquidglass.GlassMotion;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractSliderButton.class)
abstract class SliderMixin {
    @Shadow protected double value;
    @Shadow private boolean dragging;
    @Unique private final GlassMotion liquidglass$motion = new GlassMotion();
    @Unique private double liquidglass$grabOffset;

    @Inject(method = "onClick", at = @At("HEAD"))
    private void liquidglass$grab(MouseButtonEvent event, boolean doubleClick, CallbackInfo ci) {
        if (!GlassUiConfig.buttonsEnabled()) { liquidglass$grabOffset = 0; return; }
        var slider = (AbstractSliderButton)(Object)this;
        double x = event.x() - slider.getX();
        liquidglass$grabOffset = liquidglass$motion.grabThumb(x, slider.getWidth(), slider.getHeight())
            ? value - x / slider.getWidth() : 0;
    }

    @ModifyArg(method = "setValueFromMouse", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/components/AbstractSliderButton;setValue(D)V"), index = 0)
    private double liquidglass$relativeDrag(double vanilla, @Local(argsOnly = true) MouseButtonEvent event) {
        if (!GlassUiConfig.buttonsEnabled()) return vanilla;
        var slider = (AbstractSliderButton)(Object)this;
        return (event.x() - slider.getX()) / slider.getWidth() + liquidglass$grabOffset;
    }

    @WrapMethod(method = "extractWidgetRenderState")
    private void liquidglass$wrapFont(GuiGraphicsExtractor gui, Operation<Void> original) {
        if (!GlassUiConfig.buttonsEnabled()) { original.call(gui); return; }
        GlassUi.withVanillaGlassFont(() -> original.call(gui));
    }

    @ModifyExpressionValue(method = "extractWidgetRenderState", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;textRendererForWidget(Lnet/minecraft/client/gui/components/AbstractWidget;Lnet/minecraft/client/gui/GuiGraphicsExtractor$HoveredTextEffects;)Lnet/minecraft/client/gui/ActiveTextCollector;"))
    private ActiveTextCollector liquidglass$label(ActiveTextCollector text) {
        if (!GlassUiConfig.buttonsEnabled()) return text;
        var params = text.defaultParameters();
        text.defaultParameters(params.withPose(new Matrix3x2f(params.pose()).translate(0, -6)));
        return text;
    }

    // The track and thumb share one quad. Vanilla still extracts the text and cursor.
    @Redirect(method = "extractWidgetRenderState", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIIII)V"), require = 2)
    private void liquidglass$slider(GuiGraphicsExtractor gui, GuiPipeline pipeline, Identifier sprite,
                                     int x, int y, int width, int height, int color) {
        if (!GlassUiConfig.buttonsEnabled()) { gui.blitSprite(pipeline, sprite, x, y, width, height, color); return; }
        if (!sprite.getPath().startsWith("widget/slider_handle")) {
            var slider = (AbstractSliderButton)(Object)this;
            liquidglass$motion.draw(gui, slider, slider.isHighlighted(), dragging, value);
        }
    }
}
