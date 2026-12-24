package dev.liquidglass.ui.mixin;

import dev.liquidglass.ui.DialogScreenHook;
import dev.liquidglass.ui.GlassDialogUi;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PopupScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Replaces the dark stone panel of vanilla's own popups with a glass dialog. */
@Mixin(PopupScreen.class)
abstract class PopupScreenMixin extends Screen implements DialogScreenHook {
    @Shadow @Final private Screen backgroundScreen;
    @Unique private final GlassDialogUi liquidglass$dialog = new GlassDialogUi();

    protected PopupScreenMixin(Component title) {
        super(title);
    }

    @Override
    public GlassDialogUi liquidglass$dialog() {
        return liquidglass$dialog;
    }

    // Vanilla already knows the parent, and also resizes and updates it. Whatever was open before is irrelevant.
    @Override
    public Screen liquidglass$backgroundScreen() {
        return backgroundScreen;
    }

    @Override
    public void liquidglass$setBackgroundScreen(Screen background) {}

    @Inject(method = "repositionElements", at = @At("RETURN"))
    private void liquidglass$layout(CallbackInfo ci) {
        liquidglass$dialog.layout(this);
    }

    // Replaces vanilla as a whole: it would add its own gradient and the stone panel.
    @Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
    private void liquidglass$background(GuiGraphicsExtractor gui, CallbackInfo ci) {
        if (!liquidglass$dialog.active()) return;
        if (!GlassDialogUi.extractBackground(this, backgroundScreen, gui)) super.extractBackground(gui);
        ci.cancel();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor gui) {
        if (!liquidglass$dialog.render(this, gui)) super.extractRenderState(gui);
    }
}
