package dev.liquidglass.ui.mixin;

import dev.liquidglass.ui.DialogScreenHook;
import dev.liquidglass.ui.GlassDialogUi;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shows notices with a single button as a glass dialog. */
@Mixin(AlertScreen.class)
abstract class AlertScreenMixin extends Screen implements DialogScreenHook {
    @Shadow @Final private Component messageText;
    @Unique private final GlassDialogUi liquidglass$dialog = new GlassDialogUi();

    protected AlertScreenMixin(Component title) {
        super(title);
    }

    @Override
    public GlassDialogUi liquidglass$dialog() {
        return liquidglass$dialog;
    }

    @Inject(method = "init", at = @At("RETURN"))
    private void liquidglass$layout(CallbackInfo ci) {
        liquidglass$dialog.layout(this, messageText);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor gui) {
        if (!liquidglass$dialog.extractBackground(this, gui)) super.extractBackground(gui);
    }

    // Replaces vanilla as a whole: it paints more than its widgets.
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void liquidglass$render(GuiGraphicsExtractor gui, CallbackInfo ci) {
        if (liquidglass$dialog.render(this, gui)) ci.cancel();
    }
}
