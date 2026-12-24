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
import java.lang.reflect.Modifier;

@Mixin(targets = "me.flashyreese.mods.reeses_sodium_options.client.gui.frame.option.BooleanOptionRow", remap = false)
abstract class RsoBooleanRowMixin {
    @Shadow @Final private BooleanOption option;
    @Unique private final GlassMotion liquidglass$switchMotion = new GlassMotion();
    @Unique private static boolean liquidglass$accessorChecked;
    @Unique private static boolean liquidglass$accessorReady;

    @Inject(method = "renderControl", at = @At("HEAD"), cancellable = true, remap = false)
    private void liquidglass$switch(GuiGraphicsExtractor gui, int x, int y, CallbackInfo ci) {
        if (!GlassUiConfig.modCompatEnabled()) return;
        // Under required: false, Mixin adds RsoOptionRowAccessor in pass 0 before @Invoker resolution in pass 3.
        // If controlLimitX() changed, instanceof still passes while calling the invoker throws AbstractMethodError,
        // so verify once that a concrete implementation was actually generated on this class.
        if (!liquidglass$accessorChecked) {
            liquidglass$accessorChecked = true;
            if ((Object) this instanceof RsoOptionRowAccessor) {
                try {
                    liquidglass$accessorReady = !Modifier.isAbstract(
                        this.getClass().getMethod("liquidglass$controlLimitX").getModifiers()
                    );
                } catch (NoSuchMethodException ignored) {
                    liquidglass$accessorReady = false;
                }
            }
        }
        if (!liquidglass$accessorReady) return;
        RsoOptionRowAccessor accessor = (RsoOptionRowAccessor) (Object) this;
        if (option.shouldHideControl()) {
            ci.cancel();
            return;
        }
        BaseWidget self = (BaseWidget) (Object) this;
        int limitX = accessor.liquidglass$controlLimitX();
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
