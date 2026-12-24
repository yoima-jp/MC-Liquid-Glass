package dev.liquidglass.ui;

import net.minecraft.client.gui.screens.Screen;

/** Implemented by the mixins of every vanilla confirmation or warning screen shown as a Liquid Glass dialog. */
public interface DialogScreenHook {
    GlassDialogUi liquidglass$dialog();

    /** The screen kept visible behind the dialog, or null when the dialog floats over the world or the panorama. */
    default Screen liquidglass$backgroundScreen() {
        return liquidglass$dialog().background();
    }

    default void liquidglass$setBackgroundScreen(Screen background) {
        liquidglass$dialog().setBackground(background);
    }
}
