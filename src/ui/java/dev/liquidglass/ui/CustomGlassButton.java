package dev.liquidglass.ui;

/**
 * Implemented by button subclasses (such as CycleButton in Switch/Tabs mode) that handle
 * their own pointer press/drag mechanics and rendering instead of ButtonMixin's default button.
 */
public interface CustomGlassButton {
    boolean liquidglass$handlesOwnControl();
}
