package dev.liquidglass.ui.mixin.compat.yacl;

import dev.isxander.yacl3.api.utils.Dimension;
import dev.isxander.yacl3.gui.YACLScreen;
import dev.isxander.yacl3.gui.controllers.ControllerWidget;
import dev.isxander.yacl3.gui.controllers.TickBoxController;
import dev.liquidglass.GlassMotion;
import dev.liquidglass.ui.GlassUiConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = TickBoxController.TickBoxControllerElement.class, remap = false)
abstract class YaclTickBoxMixin extends ControllerWidget<TickBoxController> {
    @Unique private static final int SWITCH_HEIGHT = 11;
    @Unique private static final int SWITCH_WIDTH = Math.round(SWITCH_HEIGHT * 137f / 60f);
    @Unique private final GlassMotion liquidglass$switchMotion = new GlassMotion();

    private YaclTickBoxMixin(TickBoxController control, YACLScreen screen, Dimension<Integer> dim) {
        super(control, screen, dim);
    }

    // YACL shortens the option name by this width. Its 10px checkbox would let long names run under the switch.
    @Inject(method = {"getHoveredControlWidth", "getUnhoveredControlWidth"}, at = @At("HEAD"), cancellable = true, remap = false)
    private void liquidglass$switchWidth(CallbackInfoReturnable<Integer> cir) {
        if (GlassUiConfig.modCompatEnabled()) cir.setReturnValue(SWITCH_WIDTH);
    }

    @Inject(method = "extractValueText", at = @At("HEAD"), cancellable = true, remap = false)
    protected void liquidglass$switch(GuiGraphicsExtractor gui, CallbackInfo ci) {
        if (!GlassUiConfig.modCompatEnabled()) return;
        var d = getDimension();
        int x = d.xLimit() - getXPadding() - SWITCH_WIDTH;
        int y = d.y() + (d.height() - SWITCH_HEIGHT) / 2;
        liquidglass$switchMotion.toggle(
            gui, x, y, SWITCH_HEIGHT, false, false,
            Boolean.TRUE.equals(control.option().pendingValue()) ? 1 : 0,
            false, isAvailable() ? 1.0f : 0.45f
        );
        ci.cancel();
    }
}
