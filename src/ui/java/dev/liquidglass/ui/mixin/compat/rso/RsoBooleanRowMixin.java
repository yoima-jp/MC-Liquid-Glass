package dev.liquidglass.ui.mixin.compat.rso;

import dev.liquidglass.GlassMotion;
import dev.liquidglass.ui.GlassUiConfig;
import me.flashyreese.mods.reeses_sodium_options.client.gui.widget.BaseWidget;
import net.caffeinemc.mods.sodium.client.config.structure.BooleanOption;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "me.flashyreese.mods.reeses_sodium_options.client.gui.frame.option.BooleanOptionRow", remap = false)
abstract class RsoBooleanRowMixin {
    @Shadow @Final private BooleanOption option;
    @Unique private final GlassMotion liquidglass$switchMotion = new GlassMotion();

    @Inject(method = "renderControl", at = @At("HEAD"), cancellable = true, remap = false)
    private void liquidglass$switch(GuiGraphicsExtractor gui, int x, int y, CallbackInfo ci) {
        if (!GlassUiConfig.modCompatEnabled()) return;
        if (option.shouldHideControl()) {
            ci.cancel();
            return;
        }
        BaseWidget self = (BaseWidget) (Object) this;
        int limitX = ((RsoOptionRowAccessor) this).liquidglass$controlLimitX();
        int switchH = 11;
        int switchW = Math.round(switchH * 137f / 60f);
        liquidglass$switchMotion.toggle(
            gui, limitX - switchW - 6, self.getCenterY() - switchH / 2,
            switchH, false, false, Boolean.TRUE.equals(option.getValidatedValue()) ? 1 : 0,
            false, option.isEnabled() ? 1.0f : 0.45f
        );
        ci.cancel();
    }
}
