package dev.liquidglass.ui;

import dev.liquidglass.GlassMotion;

/**
 * Hook implemented by ButtonMixin so CycleButtonMixin and icon button mixins can access
 * the button's shared GlassMotion instance and mark custom sprites as standard glass buttons.
 */
public interface GlassButtonHook {
    /** Looks of the capsules inside a dialog. NONE is the regular glass button. */
    enum DialogRole { NONE, QUIET, SOLID, DESTRUCTIVE }

    GlassMotion liquidglass$motion();
    void liquidglass$markStandard();
    boolean liquidglass$isPressed();
    /** The capsule follows the widget's alpha, which the dialog animates while it opens. */
    void liquidglass$setDialogRole(DialogRole role);
}
