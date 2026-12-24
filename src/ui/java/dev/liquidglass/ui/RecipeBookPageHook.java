package dev.liquidglass.ui;

import dev.liquidglass.api.GlassTabBar;

/** Lets RecipeBookComponentMixin drive the grid layout that RecipeBookPageMixin adds to RecipeBookPage. */
public interface RecipeBookPageHook {
    enum Layout {
        /** Side tabs and the page controls below the grid, used while button replacement is off. */
        VANILLA,
        /** The same 4 rows, with the page controls in the header to make room for the bottom bar. */
        PAGED,
        /** One continuous grid that scrolls behind the floating tab bar. */
        SCROLL
    }

    /** Fixed when the page is initialised, so the page and the tabs cannot disagree after a settings change. */
    Layout liquidglass$layout();
    /** While false, the header is free for the category title. */
    boolean liquidglass$showsPageControls();
    /** In SCROLL the bar minimizes and expands with the grid. */
    void liquidglass$bindTabs(GlassTabBar tabs);
    /** Makes the next collection update start from the top. Has no effect outside SCROLL. */
    void liquidglass$requestScrollReset();
    /** Stops an in-flight scroll spring at its current offset so an open variant overlay does not drift off its button. */
    void liquidglass$freezeScroll();
}
