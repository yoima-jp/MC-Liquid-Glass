package dev.liquidglass.ui.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.liquidglass.ui.GlassUi;
import net.minecraft.client.gui.components.Checkbox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Records whether Checkbox.Builder#maxWidth was explicitly called so CheckboxMixin never guesses from width equality. */
@Mixin(Checkbox.Builder.class)
abstract class CheckboxBuilderMixin {
    @Unique private boolean liquidglass$explicitMaxWidth;

    @Inject(method = "maxWidth", at = @At("HEAD"))
    private void liquidglass$markExplicitMaxWidth(int maxWidth, CallbackInfoReturnable<Checkbox.Builder> cir) {
        liquidglass$explicitMaxWidth = true;
    }

    @WrapMethod(method = "build")
    private Checkbox liquidglass$wrapBuild(Operation<Checkbox> original) {
        return GlassUi.withCheckboxExplicitMaxWidth(liquidglass$explicitMaxWidth, original::call);
    }
}
