package dev.liquidglass.ui.mixin;

import dev.liquidglass.ui.DialogScreenHook;
import dev.liquidglass.ui.GlassDialogUi;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.reporting.DiscardReportWarningScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shows the unsent player report question as a glass dialog. It does not extend WarningScreen. */
@Mixin(DiscardReportWarningScreen.class)
abstract class DiscardReportWarningScreenMixin extends Screen implements DialogScreenHook {
    @Unique private final GlassDialogUi liquidglass$dialog = new GlassDialogUi();

    protected DiscardReportWarningScreenMixin(Component title) {
        super(title);
    }

    @Override
    public GlassDialogUi liquidglass$dialog() {
        return liquidglass$dialog;
    }

    @Inject(method = "repositionElements", at = @At("RETURN"))
    private void liquidglass$layout(CallbackInfo ci) {
        liquidglass$dialog.layout(this);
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
