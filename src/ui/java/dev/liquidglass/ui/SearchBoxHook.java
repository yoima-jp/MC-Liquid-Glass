package dev.liquidglass.ui;

/**
 * Hook implemented by EditBoxMixin to coordinate search dropdown selection and recipe book search styling.
 */
public interface SearchBoxHook {
    void liquidglass$setHighlight(int index);
    void liquidglass$acceptSuggestion(String value);
    void liquidglass$markAsRecipeSearch();
    boolean liquidglass$clearSearchOnEscape();
}
