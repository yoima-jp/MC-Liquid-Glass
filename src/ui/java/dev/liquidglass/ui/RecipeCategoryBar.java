package dev.liquidglass.ui;

import dev.liquidglass.api.Glass;
import dev.liquidglass.api.GlassStyle;
import dev.liquidglass.api.GlassTabBar;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.Predicate;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Bottom bar of the Recipe Book panel: icon-only category tabs and a separate search button. While searching, the tabs
 * collapse into a circle that leads back to them, and the search box takes the place of the button.
 */
public final class RecipeCategoryBar extends GlassTabBar {
    public static final int OFFSET_X = 6, OFFSET_Y = 132, WIDTH = 135, HEIGHT = 26;
    // Matches the capsule that GlassTabBar leaves next to a trailing action. The bar narrows to it when the button goes
    // away, otherwise the tabs would widen for a moment before they collapse.
    private static final int TABS_WIDTH = 105;

    private final Action searchAction;
    private final Runnable onExitSearch;
    private boolean searching, releasing, tooltips;

    public RecipeCategoryBar(int x, int y, List<RecipeBookComponent.TabInfo> categories, int selected, IntConsumer onSelect,
                             Runnable onSearch, Runnable onExitSearch) {
        super(x, y, WIDTH, HEIGHT, tabsOf(categories), selected, onSelect);
        this.onExitSearch = onExitSearch;
        // Action.search() is narrated in English only, and its icon differs from the one in the search box.
        searchAction = Action.of((gui, cx, cy, color, highlighted) -> GlassUi.searchIcon(gui, cx, cy, color),
            Component.translatable("gui.recipebook.search_box"), onSearch);
        setTrailingAction(searchAction);
    }

    /** The search button stays away until {@link #showSearchButton()}, so that the search box can shrink back into it. */
    public void setSearching(boolean searching) {
        this.searching = searching;
        if (searching) {
            setTrailingAction(null);
            setWidth(TABS_WIDTH);
        }
        setMinimized(searching);
    }

    public boolean showsSearchButton() {
        return getWidth() == WIDTH;
    }

    /** Cancels a running press. */
    public void showSearchButton() {
        setWidth(WIDTH);
        setTrailingAction(searchAction);
    }

    // The grid expands the bar whenever its results change. Only a click on the circle may do that during a search.
    @Override
    public void setMinimized(boolean minimized) {
        if (releasing && searching && !minimized) onExitSearch.run();
        else super.setMinimized(searching || minimized);
    }

    @Override
    public void onRelease(MouseButtonEvent event) {
        // The release that presses the search button starts the search, and must not end it again.
        releasing = searching;
        try {
            super.onRelease(event);
        } finally {
            releasing = false;
        }
    }

    // The arrow keys would switch the category behind the search.
    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!searching) return super.keyPressed(event);
        if (!isActive() || !event.isSelection()) return false;
        if (!event.repeat()) onExitSearch.run();
        return true;
    }

    private static List<Tab> tabsOf(List<RecipeBookComponent.TabInfo> categories) {
        return categories.stream().map(info -> Tab.of(new CategoryIcon(info))).toList();
    }

    public List<RecipeBookComponent.TabInfo> categories() {
        return tabs().stream().map(tab -> ((CategoryIcon) tab.icon()).info).toList();
    }

    /** Replacing the tabs cancels a running press, so an unchanged list is left alone. */
    public void setCategories(List<RecipeBookComponent.TabInfo> categories) {
        if (!categories.equals(categories())) setTabs(tabsOf(categories));
    }

    /** Same squeeze as the vanilla side tabs when a category contains newly unlocked recipes. */
    public void announce(Predicate<RecipeBookComponent.TabInfo> hasNews) {
        for (Tab tab : tabs()) {
            var icon = (CategoryIcon) tab.icon();
            if (hasNews.test(icon.info)) icon.announcedAt = System.nanoTime();
        }
    }

    public void setTooltipsEnabled(boolean enabled) {
        tooltips = enabled;
    }

    // The tabs carry no label, so the base class would narrate them as "Tab 1".
    @Override
    public void selectSilently(int index) {
        super.selectSilently(index);
        setMessage(((CategoryIcon) tabs().get(selected()).icon()).info.name());
    }

    /**
     * CLEAR marks the selection with a white pill, which disappears on the white frosted panel. The light theme marks it
     * in grey. The tint stays as configured so recipes keep showing through the bar.
     */
    public static GlassStyle style() {
        var style = Glass.style();
        return style.mode() == GlassStyle.Mode.CLEAR && GlassUi.lightPanel()
            ? new GlassStyle(GlassStyle.Mode.LIGHT, style.tint(), style.refraction(), style.shadow()) : style;
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor gui) {
        Glass.withStyle(style(), () -> super.extractWidgetRenderState(gui));
        // isHovered() already leaves out the gap between the tabs and the button.
        if (tooltips && isHovered()) gui.setTooltipForNextFrame(tooltipAt(gui.mouseX() - getX()), gui.mouseX(), gui.mouseY());
    }

    private Component tooltipAt(int x) {
        if (x >= TABS_WIDTH) return searchAction.narration();
        int count = tabs().size();
        int index = minimized() ? selected() : Math.clamp((x - 2) * count / (TABS_WIDTH - 4), 0, count - 1);
        return categories().get(index).name();
    }

    private static final class CategoryIcon implements Icon {
        private static final double ANNOUNCE_SECONDS = 0.75;
        private final RecipeBookComponent.TabInfo info;
        private long announcedAt;

        CategoryIcon(RecipeBookComponent.TabInfo info) {
            this.info = info;
        }

        @Override
        public void draw(GuiGraphicsExtractor gui, int centerX, int centerY, int color, boolean selected) {
            // Items cannot be drawn translucent. They shrink with the bar's opacity instead, otherwise they
            // would pop in and out when the panel opens or the bar minimizes.
            float visibility = (color >>> 24) / 255f;
            if (visibility < 0.02f) return;
            float squeeze = 1;
            if (announcedAt != 0) {
                double progress = (System.nanoTime() - announcedAt) * 1e-9 / ANNOUNCE_SECONDS;
                if (progress < 1) squeeze += (float) (0.1 * Math.sin(progress * Math.PI));
                else announcedAt = 0;
            }
            var pose = gui.pose();
            pose.pushMatrix();
            pose.translate(centerX, centerY).scale(visibility, visibility * squeeze);
            if (info.secondaryIcon().isPresent()) {
                item(gui, info.primaryIcon(), -3.5f, -1.5f, 0.60f);
                item(gui, info.secondaryIcon().get(), 3.5f, 1.5f, 0.60f);
            } else {
                item(gui, info.primaryIcon(), 0, 0, 0.78f);
            }
            pose.popMatrix();
        }

        private static void item(GuiGraphicsExtractor gui, ItemStack stack, float x, float y, float scale) {
            var pose = gui.pose();
            pose.pushMatrix();
            pose.translate(x, y).scale(scale).translate(-8, -8);
            // Like vanilla's tabs: category icons do not belong to the player.
            gui.fakeItem(stack, 0, 0);
            pose.popMatrix();
        }
    }
}
