package dev.liquidglass.ui;

import dev.liquidglass.GlassMotion;

/**
 * Hook implemented by ButtonMixin so CycleButtonMixin and icon button mixins can access
 * the button's shared GlassMotion instance and mark custom sprites as standard glass buttons.
 */
public interface GlassButtonHook {
    GlassMotion liquidglass$motion();
    void liquidglass$markStandard();
    boolean liquidglass$isPressed();
}
