package dev.liquidglass.ui.mixin;

import dev.liquidglass.ui.DialogScreenHook;
import dev.liquidglass.ui.GlassDialogUi;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shows yes/no questions (deleting a world or server, opening a link, server resource packs) as a glass dialog. */
@Mixin(ConfirmScreen.class)
abstract class ConfirmScreenMixin extends Screen implements DialogScreenHook {
    @Unique private final GlassDialogUi liquidglass$dialog = new GlassDialogUi();

    protected ConfirmScreenMixin(Component title) {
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

    @Override
    public void extractRenderState(GuiGraphicsExtractor gui) {
        if (!liquidglass$dialog.render(this, gui)) super.extractRenderState(gui);
    }
}
