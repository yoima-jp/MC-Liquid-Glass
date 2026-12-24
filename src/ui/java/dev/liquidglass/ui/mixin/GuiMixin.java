package dev.liquidglass.ui.mixin;

import dev.liquidglass.ui.DialogScreenHook;
import dev.liquidglass.ui.GlassDialogUi;
import dev.liquidglass.ui.GlassUiConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hands the screen a dialog was opened from to the dialog, which keeps it visible behind its pane. */
@Mixin(Gui.class)
abstract class GuiMixin {
    @Shadow private Screen screen;
    @Shadow @Final private Minecraft minecraft;
    @Unique private Screen liquidglass$beforeMessage;
    @Unique private boolean liquidglass$beforeMessageInWorld;

    @Inject(method = "setScreen", at = @At("HEAD"))
    private void liquidglass$rememberParent(Screen next, CallbackInfo ci) {
        Screen parent = liquidglass$currentParent();
        if (next instanceof GenericMessageScreen) {
            liquidglass$beforeMessage = parent;
            liquidglass$beforeMessageInWorld = minecraft.level != null;
            return;
        }
        liquidglass$beforeMessage = null;
        if (next instanceof DialogScreenHook dialog && next != screen && GlassUiConfig.buttonsEnabled()) {
            dialog.liquidglass$setBackgroundScreen(parent == next ? null : parent);
        }
    }

    @Unique
    private Screen liquidglass$currentParent() {
        // A dialog replacing a dialog takes over what is behind it, so panes never pile up.
        if (screen instanceof DialogScreenHook previous) return previous.liquidglass$backgroundScreen();
        // Opening a world shows "Reading world data..." for a moment before it asks about a backup.
        // That note is over by then. The list the player came from is the useful background.
        if (screen instanceof GenericMessageScreen) {
            return liquidglass$beforeMessageInWorld == (minecraft.level != null) ? liquidglass$beforeMessage : null;
        }
        return screen;
    }

    @Inject(method = "setScreen", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/screens/Screen;removed()V", shift = At.Shift.AFTER))
    private void liquidglass$releaseIcons(Screen next, CallbackInfo ci) {
        if (screen instanceof DialogScreenHook dialog) GlassDialogUi.keepIcons(dialog.liquidglass$backgroundScreen(), false);
    }

    @Inject(method = "setScreen", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/screens/Screen;added()V", shift = At.Shift.AFTER))
    private void liquidglass$opened(Screen next, CallbackInfo ci) {
        if (!(screen instanceof DialogScreenHook dialog)) return;
        dialog.liquidglass$dialog().opened();
        // After the parent's removed(), which has just released them.
        GlassDialogUi.keepIcons(dialog.liquidglass$backgroundScreen(), true);
    }
}
