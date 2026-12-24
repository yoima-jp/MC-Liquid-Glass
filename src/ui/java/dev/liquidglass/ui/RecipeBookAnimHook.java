package dev.liquidglass.ui;

import net.minecraft.client.gui.components.AbstractWidget;

/**
 * Coordinates the Menu-style spring open/close animation between AbstractRecipeBookScreen
 * and RecipeBookComponent without modifying the Liquid Glass API core.
 */
public interface RecipeBookAnimHook {
    void liquidglass$bindAnchor(AbstractWidget button);
    void liquidglass$syncInitialState();
    boolean liquidglass$isEffectivelyOpen();
    boolean liquidglass$isClosing();
    boolean liquidglass$isAnimating();
    void liquidglass$finishClosingImmediately();
    /** Clears the search and brings the category tabs back. Returns false when there was no search to leave. */
    boolean liquidglass$exitSearch();
}
