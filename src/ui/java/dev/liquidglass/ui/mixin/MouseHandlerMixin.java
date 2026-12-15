package dev.liquidglass.ui.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.InputConstants;
import dev.liquidglass.ui.MouseState;
import dev.liquidglass.ui.SearchDropdownOverlay;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tracks physical left mouse button press/release state and lets an open Liquid Glass search
 * suggestion dropdown capture clicks before they fall through to underlying screen widgets.
 */
@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
    @Inject(method = "onButton", at = @At("HEAD"))
    private void liquidglass$trackLeftButton(long window, MouseButtonInfo info, int action, CallbackInfo ci) {
        if (info.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            MouseState.setLeftDown(action == InputConstants.PRESS);
        }
    }

    @WrapOperation(method = "onButton", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/screens/Screen;mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z"))
    private boolean liquidglass$interceptSearchDropdownClick(Screen screen, MouseButtonEvent event, boolean doubleClick,
                                                             Operation<Boolean> original) {
        if (SearchDropdownOverlay.handleClick(event)) {
            return true;
        }
        return original.call(screen, event, doubleClick);
    }
}
