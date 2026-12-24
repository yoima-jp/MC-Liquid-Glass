package dev.liquidglass.ui.mixin;

import dev.liquidglass.api.Glass;
import dev.liquidglass.api.GlassTabBar;
import dev.liquidglass.ui.GlassButtonHook;
import dev.liquidglass.ui.GlassUi;
import dev.liquidglass.ui.GlassUiConfig;
import dev.liquidglass.ui.MouseState;
import dev.liquidglass.ui.RecipeBookAnimHook;
import dev.liquidglass.ui.RecipeBookPageHook;
import dev.liquidglass.ui.RecipeCategoryBar;
import dev.liquidglass.ui.SearchBoxHook;
import dev.liquidglass.ui.SearchDropdownOverlay;
import java.lang.ref.WeakReference;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractContainerWidget;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.tabs.Tab;
import net.minecraft.client.gui.components.tabs.TabManager;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.recipebook.OverlayRecipeComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeBookPage;
import net.minecraft.client.gui.screens.recipebook.SearchRecipeBookCategory;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.item.crafting.ExtendedRecipeBookCategory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Turns the Recipe Book into a Liquid Glass Menu-like surface:
 * - Expands fluidly from the recipe book button using GlassPopup.Kind.MENU's 5-spring physics
 * - Renders a frosted Liquid Glass panel, a category and search bar at its bottom edge, and blur-fade content
 * - Retracts back into the recipe book button on close (via toggle button or Esc/setVisible(false))
 *   without letting tick() cut off the animation, then greets the button with a 160ms settle swell
 */
@Mixin(RecipeBookComponent.class)
abstract class RecipeBookComponentMixin<T extends RecipeBookMenu> extends AbstractContainerWidget implements RecipeBookAnimHook {
    @Shadow protected Minecraft minecraft;
    @Shadow protected CycleButton<Boolean> filterButton;
    @Shadow private EditBox searchBox;
    @Shadow private ScreenRectangle magnifierIconPlacement;
    @Shadow private boolean ignoreTextInput;
    @Shadow @Final private List<AbstractWidget> children;
    @Shadow @Final private OverlayRecipeComponent overlay;
    @Shadow private TabNavigationBar tabBar;
    @Shadow @Final private TabManager tabManager;
    @Shadow @Final private RecipeBookPage recipeBookPage;

    @Shadow public abstract void setVisible(boolean visible);
    @Shadow protected abstract void sendUpdateSettings();
    @Shadow public abstract boolean closeOverlay();
    @Shadow protected abstract boolean hasNewRecipes(ExtendedRecipeBookCategory category, boolean isFiltering);

    @Unique private final GlassUi.Spring liquidglass$pace = new GlassUi.Spring();
    @Unique private final GlassUi.Spring liquidglass$edge = new GlassUi.Spring();
    @Unique private final GlassUi.Spring liquidglass$size = new GlassUi.Spring();
    @Unique private final GlassUi.Spring liquidglass$across = new GlassUi.Spring();
    @Unique private final GlassUi.Spring liquidglass$breadth = new GlassUi.Spring();

    @Unique private WeakReference<AbstractWidget> liquidglass$anchor;
    @Unique private boolean liquidglass$closing;
    @Unique private boolean liquidglass$suppressVisibilityHook;
    @Unique private boolean liquidglass$draggingFilter;
    /** Replaces tabBar on screen. Null while button replacement is off, which brings the side tabs back. */
    @Unique private RecipeCategoryBar liquidglass$categories;
    @Unique private boolean liquidglass$draggingCategories;
    @Unique private int liquidglass$categoryPressReleases;
    /**
     * True while the search box replaces the category tabs. Vanilla filters only the current category, but the tabs are
     * hidden during a search, so a search looks through all recipes and returns to this category afterwards.
     */
    @Unique private boolean liquidglass$searching;
    @Unique private Tab liquidglass$returnTab;
    /** 0 is the search button, 1 the search box. */
    @Unique private final GlassUi.Spring liquidglass$searchOpen = new GlassUi.Spring();
    @Unique private int liquidglass$searchButtonSize = RecipeCategoryBar.HEIGHT;
    @Unique private float liquidglass$opacity = 1f;
    @Unique private long liquidglass$lastStep;
    @Unique private int liquidglass$clipLeft, liquidglass$clipTop, liquidglass$clipRight, liquidglass$clipBottom;

    protected RecipeBookComponentMixin(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Override
    public void liquidglass$bindAnchor(AbstractWidget button) {
        liquidglass$anchor = button == null ? null : new WeakReference<>(button);
    }

    @Override
    public void liquidglass$syncInitialState() {
        liquidglass$closing = false;
        liquidglass$lastStep = System.nanoTime();
        double val = isVisible() ? 1 : 0;
        liquidglass$resetSprings(val);
        liquidglass$opacity = isVisible() ? 1f : 0f;
    }

    @Override
    public boolean liquidglass$isEffectivelyOpen() {
        return isVisible() && !liquidglass$closing;
    }

    @Override
    public boolean liquidglass$isClosing() {
        return liquidglass$closing;
    }

    @Override
    public boolean liquidglass$isAnimating() {
        return liquidglass$closing || (isVisible() && liquidglass$opacity < 0.98f);
    }

    @Override
    public void liquidglass$finishClosingImmediately() {
        if (!liquidglass$closing) return;
        liquidglass$closing = false;
        liquidglass$opacity = 0f;
        liquidglass$resetSprings(0);
        liquidglass$suppressVisibilityHook = true;
        try {
            setVisible(false);
            sendUpdateSettings();
        } finally {
            liquidglass$suppressVisibilityHook = false;
        }
    }

    @Unique
    private void liquidglass$resetSprings(double value) {
        liquidglass$pace.place(value);
        liquidglass$edge.place(value);
        liquidglass$size.place(value);
        liquidglass$across.place(value);
        liquidglass$breadth.place(value);
    }

    @Unique
    private double liquidglass$menuStep(GlassUi.Spring spring, double period, double bounce) {
        return !liquidglass$closing
            ? spring.follow(1, 2 * Math.PI / period, 1 - bounce)
            : spring.follow(0, 2 * Math.PI / 0.44, 0.9);
    }

    @Unique
    private void liquidglass$beginClosing() {
        // Defer book.setOpen(false) until retraction completes so vanilla tick() does not snap us
        // invisible mid-animation. Screen removal flushes via liquidglass$finishClosingImmediately().
        liquidglass$closing = true;
        liquidglass$draggingCategories = false;
        liquidglass$lastStep = System.nanoTime();
        closeOverlay();
        if (searchBox != null) {
            searchBox.setFocused(false);
            SearchDropdownOverlay.clearIf(searchBox);
            // A query survives until the book opens again, like in vanilla. An empty search box would only be in the way.
            if (searchBox.getValue().isEmpty()) liquidglass$exitSearch();
        }
    }

    @Inject(method = "initVisuals", at = @At("RETURN"))
    private void liquidglass$placeHeaderAndSearch(CallbackInfo ci) {
        if (searchBox instanceof SearchBoxHook hook) {
            hook.liquidglass$markAsRecipeSearch();
        }
        if (liquidglass$categories == null) return;
        // Clicks on vanilla's magnifier in the top left corner would focus the search box.
        magnifierIconPlacement = null;
        filterButton.setPosition(getX() + 110, getY() + 7);
        // Size first: only moving the box makes it place its text again.
        searchBox.setWidth(107);
        searchBox.setHeight(20);
        searchBox.setPosition(getX() + 34, getY() + 135);
        searchBox.setVisible(liquidglass$searching);
        if (!searchBox.getValue().isEmpty()) liquidglass$beginSearch();
        liquidglass$searchOpen.place(liquidglass$searching ? 1 : 0);
        if (!liquidglass$searching && !liquidglass$categories.showsSearchButton()) liquidglass$categories.showSearchButton();
    }

    @Unique
    private void liquidglass$beginSearch() {
        if (liquidglass$searching || liquidglass$categories == null) return;
        liquidglass$searching = true;
        liquidglass$returnTab = tabManager.getCurrentTab();
        var tabs = tabBar.getTabs();
        for (int i = 0; i < tabs.size(); i++) {
            if (tabs.get(i) instanceof RecipeBookComponent.TabInfo info && info.category() instanceof SearchRecipeBookCategory) {
                if (tabs.get(i) != liquidglass$returnTab) tabBar.selectTab(i, false);
                break;
            }
        }
        // Size of the button inside the minimized bar.
        liquidglass$searchButtonSize = liquidglass$categories.minimized() ? 22 : RecipeCategoryBar.HEIGHT;
        searchBox.setVisible(true);
        liquidglass$categories.setSearching(true);
        liquidglass$syncMinimizeBehavior();
    }

    @Unique
    private void liquidglass$openSearch() {
        liquidglass$beginSearch();
        setFocused(searchBox);
        // Space also presses the button, and its character event would follow into the search box.
        if (minecraft.getLastInputType().isKeyboard()) ignoreTextInput = true;
    }

    @Override
    public boolean liquidglass$exitSearch() {
        if (!liquidglass$searching) return false;
        liquidglass$searching = false;
        Tab category = liquidglass$returnTab;
        liquidglass$returnTab = null;
        if (getFocused() == searchBox) setFocused(null);
        SearchDropdownOverlay.clearIf(searchBox);
        searchBox.setVisible(false);
        // Its responder is checkSearchStringUpdate, which refreshes the recipes.
        if (!searchBox.getValue().isEmpty()) searchBox.setValue("");
        int index = tabBar.getTabs().indexOf(category);
        if (index >= 0 && category != tabManager.getCurrentTab()) tabBar.selectTab(index, false);
        liquidglass$searchButtonSize = RecipeCategoryBar.HEIGHT;
        liquidglass$categories.setSearching(false);
        liquidglass$syncMinimizeBehavior();
        liquidglass$syncSelection();
        return true;
    }

    /** Scrolling through the results must not open the tabs. */
    @Unique
    private void liquidglass$syncMinimizeBehavior() {
        var behavior = !liquidglass$searching && liquidglass$page().liquidglass$layout() == RecipeBookPageHook.Layout.SCROLL
            ? GlassTabBar.MinimizeBehavior.ON_SCROLL_DOWN : GlassTabBar.MinimizeBehavior.NEVER;
        if (liquidglass$categories.minimizeBehavior() == behavior) return;
        liquidglass$categories.setMinimizeBehavior(behavior);
        liquidglass$categories.setMinimized(false);
        // The bar forgets the scroll offset together with the behavior.
        liquidglass$page().liquidglass$bindTabs(liquidglass$categories);
    }

    @Unique
    private RecipeBookPageHook liquidglass$page() {
        return (RecipeBookPageHook) recipeBookPage;
    }

    /**
     * Mirrors the tabs vanilla has just built. tabBar stays alive outside of children: it already contains the visible
     * categories, including those of other mods, and selecting through it keeps TabManager in charge of the state.
     */
    @Inject(method = "updateTabs", at = @At("RETURN"))
    private void liquidglass$syncCategories(boolean isFiltering, CallbackInfo ci) {
        children.remove(liquidglass$categories);
        var layout = liquidglass$page().liquidglass$layout();
        if (layout == RecipeBookPageHook.Layout.VANILLA) {
            liquidglass$categories = null;
            liquidglass$draggingCategories = false;
            liquidglass$searching = false;
            liquidglass$returnTab = null;
            return;
        }
        children.remove(tabBar);
        var infos = tabBar.getTabs().stream().map(RecipeBookComponent.TabInfo.class::cast).toList();
        int x = getX() + RecipeCategoryBar.OFFSET_X, y = getY() + RecipeCategoryBar.OFFSET_Y;
        if (liquidglass$categories == null) {
            // A mouse press on the bar has already clicked, so only the keyboard needs vanilla's selection sound.
            liquidglass$categories = new RecipeCategoryBar(x, y, infos, infos.indexOf(tabManager.getCurrentTab()),
                index -> tabBar.selectTab(index, minecraft.getLastInputType().isKeyboard()),
                this::liquidglass$openSearch, this::liquidglass$exitSearch);
        } else {
            liquidglass$categories.setPosition(x, y);
            liquidglass$categories.setCategories(infos);
        }
        liquidglass$syncMinimizeBehavior();
        // Last in the list, because Tab moves through the panel from top to bottom.
        children.add(liquidglass$categories);
        liquidglass$page().liquidglass$bindTabs(liquidglass$categories);
        liquidglass$categories.announce(info -> !(info.category() instanceof SearchRecipeBookCategory)
            && hasNewRecipes(info.category(), isFiltering));
        liquidglass$syncSelection();
    }

    /** TabManager can also change through vanilla shortcuts and other mods. During a search the bar shows the way back. */
    @Unique
    private void liquidglass$syncSelection() {
        int current = tabBar.getTabs().indexOf(liquidglass$searching ? liquidglass$returnTab : tabManager.getCurrentTab());
        if (current >= 0 && current != liquidglass$categories.selected()) liquidglass$categories.selectSilently(current);
    }

    // Other mods can fill in the search box without opening it first.
    @Inject(method = "checkSearchStringUpdate", at = @At("HEAD"))
    private void liquidglass$showExternalSearch(String text, CallbackInfo ci) {
        if (!text.isEmpty()) liquidglass$beginSearch();
    }

    /** The chat key focuses the search box. */
    @Inject(method = "focusSearchBox", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/screens/recipebook/RecipeBookComponent;setFocused(Lnet/minecraft/client/gui/components/events/GuiEventListener;)V"))
    private void liquidglass$showSearchForShortcut(CallbackInfoReturnable<Boolean> cir) {
        if (!liquidglass$closing) liquidglass$beginSearch();
    }

    @Inject(method = "checkSearchStringUpdate", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/screens/recipebook/RecipeBookComponent;updateCollections(ZZ)V"))
    private void liquidglass$scrollToTopOnSearch(String text, CallbackInfo ci) {
        liquidglass$page().liquidglass$requestScrollReset();
    }

    // The invisible side tabs would otherwise swallow clicks that drop the carried stack.
    @Redirect(method = "hasClickedOutside", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/components/tabs/TabNavigationBar;isMouseOver(DD)Z"))
    private boolean liquidglass$ignoreHiddenSideTabs(TabNavigationBar tabs, double x, double y) {
        return liquidglass$categories == null && tabs.isMouseOver(x, y);
    }

    // Vanilla's Ctrl+Tab and Ctrl+number shortcuts belong to the side tabs, which no longer receive keys.
    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void liquidglass$categoryShortcuts(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (liquidglass$categories != null && !liquidglass$searching && isVisible() && !liquidglass$closing && !minecraft.player.isSpectator()
            && getFocused() == liquidglass$categories && tabBar.keyPressed(event)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "toggleVisibility", at = @At("HEAD"), cancellable = true)
    private void liquidglass$animateToggle(CallbackInfo ci) {
        if (liquidglass$suppressVisibilityHook) return;
        if (!isVisible()) {
            liquidglass$closing = false;
            liquidglass$lastStep = System.nanoTime();
            liquidglass$resetSprings(0);
            liquidglass$opacity = 0f;
            liquidglass$suppressVisibilityHook = true;
            try {
                setVisible(true);
            } finally {
                liquidglass$suppressVisibilityHook = false;
            }
            ci.cancel();
            return;
        }
        if (liquidglass$closing) {
            // Re-clicked mid-retraction: smoothly reverse back into opening.
            liquidglass$closing = false;
            liquidglass$lastStep = System.nanoTime();
            ci.cancel();
            return;
        }
        liquidglass$beginClosing();
        ci.cancel();
    }

    // Intercept direct setVisible(false) calls (e.g. Esc key) so they also retract fluidly.
    @Inject(method = "setVisible", at = @At("HEAD"), cancellable = true)
    private void liquidglass$interceptHide(boolean visible, CallbackInfo ci) {
        if (liquidglass$suppressVisibilityHook) return;
        if (!visible && isVisible()) {
            if (!liquidglass$closing) liquidglass$beginClosing();
            ci.cancel();
        } else if (visible && liquidglass$closing) {
            liquidglass$closing = false;
            ci.cancel();
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void liquidglass$ignoreClicksWhileAnimating(MouseButtonEvent event, boolean doubleClick,
                                                        CallbackInfoReturnable<Boolean> cir) {
        if (liquidglass$closing || liquidglass$opacity < 0.85f) {
            cir.setReturnValue(false);
            return;
        }
        // Let vanilla OverlayRecipeComponent handle both clicks inside it and outside-click dismissal.
        if (overlay.isVisible()) {
            return;
        }
        // The bar floats over the grid, so it takes the press before the recipes behind it.
        if (liquidglass$categories != null && !minecraft.player.isSpectator()
            && liquidglass$categories.isMouseOver(event.x(), event.y())) {
            if (liquidglass$categories.mouseClicked(event, doubleClick)) {
                setFocused(liquidglass$categories);
                liquidglass$draggingCategories = true;
                liquidglass$categoryPressReleases = MouseState.leftReleases();
            }
            cir.setReturnValue(true);
            return;
        }
        // Category side tabs sit outside the left edge of the main recipe panel; allow clicks on them.
        boolean onSideTabs = liquidglass$categories == null && tabBar != null && tabBar.isMouseOver(event.x(), event.y());
        if (!onSideTabs && (event.x() < liquidglass$clipLeft || event.x() >= liquidglass$clipRight
            || event.y() < liquidglass$clipTop || event.y() >= liquidglass$clipBottom)) {
            if (liquidglass$searching) {
                // Keys belong to the inventory again. The results of a query stay for crafting several items.
                if (getFocused() == searchBox) setFocused(null);
                SearchDropdownOverlay.clearIf(searchBox);
                if (searchBox.getValue().isEmpty()) liquidglass$exitSearch();
            }
            cir.setReturnValue(false);
            return;
        }
        // Track press on the craftable filter switch so drag & release events forward to it.
        if (event.isLeftMouse() && filterButton != null && filterButton.isVisible()
            && filterButton.isMouseOver(event.x(), event.y())) {
            liquidglass$draggingFilter = true;
        }
    }

    @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
    private void liquidglass$forwardDrag(MouseButtonEvent event, double dx, double dy,
                                         CallbackInfoReturnable<Boolean> cir) {
        if (liquidglass$draggingCategories) {
            liquidglass$categories.mouseDragged(event, dx, dy);
            cir.setReturnValue(true);
            return;
        }
        if (liquidglass$draggingFilter && filterButton != null && filterButton.isVisible()) {
            filterButton.mouseDragged(event, dx, dy);
            cir.setReturnValue(true);
        }
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (liquidglass$draggingCategories && event.isLeftMouse()) {
            liquidglass$draggingCategories = false;
            liquidglass$categories.mouseReleased(event);
            return true;
        }
        if (liquidglass$draggingFilter) {
            liquidglass$draggingFilter = false;
            if (filterButton != null && filterButton.isVisible()) {
                filterButton.mouseReleased(event);
                return true;
            }
        }
        return super.mouseReleased(event);
    }

    // AbstractScrollArea ignores the wheel unless it scrolls itself and never asks its children.
    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (liquidglass$page().liquidglass$layout() != RecipeBookPageHook.Layout.SCROLL) {
            return super.mouseScrolled(x, y, scrollX, scrollY);
        }
        if (!liquidglass$isEffectivelyOpen() || liquidglass$opacity < 0.85f || !areCoordinatesInRectangle(x, y)) return false;
        // The recipe variants overlay stays where its button was, so the grid must not move below it.
        if (!overlay.isVisible()) recipeBookPage.mouseScrolled(x, y, scrollX, scrollY);
        return true;
    }

    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"), cancellable = true)
    private void liquidglass$renderMenuPanel(GuiGraphicsExtractor gui, CallbackInfo ci) {
        if (liquidglass$draggingFilter && !MouseState.isLeftDown()) {
            liquidglass$draggingFilter = false;
        }
        if (liquidglass$draggingCategories && MouseState.leftReleases() != liquidglass$categoryPressReleases) {
            // Another component consumed the release. Dropping the focus also clears the bar's press.
            liquidglass$draggingCategories = false;
            setFocused(null);
        }
        if (liquidglass$categories != null && !liquidglass$draggingCategories) liquidglass$syncSelection();
        long now = System.nanoTime();
        double dt = liquidglass$lastStep == 0 ? 1.0 / 60.0 : Math.min(1.0 / 30.0, (now - liquidglass$lastStep) * 1e-9);
        liquidglass$lastStep = now;

        int panelX = getX();
        int panelY = getY();
        int panelW = RecipeBookComponent.IMAGE_WIDTH;
        int panelH = RecipeBookComponent.IMAGE_HEIGHT;

        AbstractWidget anchor = liquidglass$anchor == null ? null : liquidglass$anchor.get();
        double ax = anchor != null ? anchor.getX() + anchor.getWidth() * 0.5 : panelX + panelW * 0.5;
        double ay = anchor != null ? anchor.getY() + anchor.getHeight() * 0.5 : panelY + panelH * 0.5;
        double aw = anchor != null ? anchor.getWidth() * 0.5 : 10;
        double ah = anchor != null ? anchor.getHeight() * 0.5 : 9;

        double cx = panelX + panelW * 0.5;
        double cy = panelY + panelH * 0.5;
        double hw = panelW * 0.5;
        double hh = panelH * 0.5;

        double p = liquidglass$menuStep(liquidglass$pace, 0.72, 0.16);
        GlassUi.Axis xAxis = GlassUi.axis(ax, aw, cx, hw,
            liquidglass$menuStep(liquidglass$across, 0.44, 0.24),
            liquidglass$menuStep(liquidglass$breadth, 0.48, 0.18));
        GlassUi.Axis yAxis = GlassUi.axis(ay, ah, cy, hh,
            liquidglass$menuStep(liquidglass$edge, 0.36, 0.38),
            liquidglass$menuStep(liquidglass$size, 0.28, 0.0));

        double mx = xAxis.mid();
        double mhw = xAxis.half();
        double my = yAxis.mid();
        double mhh = yAxis.half();
        double minHalf = Math.min(mhw, mhh);
        double radius = Math.min(minHalf, minHalf + (12 - minHalf) * GlassUi.smooth(0.50, 0.85, p));
        double frost = GlassUi.smooth(0, 0.30, p);
        double follows = GlassUi.smooth(0.25, 0.68, p);
        liquidglass$opacity = (float) (!liquidglass$closing
            ? follows
            : Math.min(follows, Math.max(0, liquidglass$opacity - dt / 0.10)));

        double zoom = 1 + 0.16 * Math.pow(1 - Math.clamp((p - 0.45) / 0.55, 0, 1), 1.5);
        double ride = Math.signum(cy - ay) * (zoom - 1) * (panelH - 12) * 0.25;
        double blur = 3.5 * (1 - liquidglass$opacity);

        // Complete closing once the panel retracts back into the button.
        if (liquidglass$closing && p <= 0.025 && Math.abs(liquidglass$pace.speed()) <= 0.25) {
            liquidglass$finishClosingImmediately();
            if (anchor instanceof GlassButtonHook hook) {
                boolean greet = minecraft != null && minecraft.getLastInputType().isMouse();
                hook.liquidglass$motion().popupReturned(greet);
            }
            ci.cancel();
            return;
        }

        // Slide category side tabs into final position before clicks become active (opacity >= 0.85).
        if (liquidglass$categories == null && tabBar != null && liquidglass$opacity > 0.04f) {
            float tabSlide = (float) ((1.0 - GlassUi.smooth(0.22, 0.66, p)) * 22.0);
            gui.pose().pushMatrix();
            gui.pose().translate(tabSlide, 0);
            tabBar.extractRenderState(gui);
            gui.pose().popMatrix();
        }

        GlassUi.panel(gui, mx, my, mhw, mhh, radius, frost);

        if (liquidglass$opacity < 0.02f || mhh < 2) {
            ci.cancel();
            return;
        }

        int left = (int) Math.floor(mx - mhw);
        int top = (int) Math.floor(my - mhh);
        int right = (int) Math.ceil(mx + mhw);
        int bottom = (int) Math.ceil(my + mhh);
        liquidglass$clipLeft = left;
        liquidglass$clipTop = top;
        liquidglass$clipRight = right;
        liquidglass$clipBottom = bottom;

        gui.enableScissor(left, top, right, bottom);
        gui.pose().pushMatrix();
        gui.pose().translate((float) cx, (float) (cy + ride)).scale((float) zoom).translate((float) -cx, (float) -cy);

        double searchOpen = 0;
        if (liquidglass$categories != null) {
            searchOpen = Math.clamp(liquidglass$searchOpen.follow(liquidglass$searching ? 1 : 0, 2 * Math.PI / 0.34, 0.9), 0, 1);
            if (!GlassUiConfig.inputsEnabled()) searchOpen = liquidglass$searching ? 1 : 0;
            // Not during a press, which the new button would cancel.
            if (!liquidglass$searching && searchOpen < 0.04 && !liquidglass$draggingCategories
                && !liquidglass$categories.showsSearchButton()) {
                liquidglass$categories.showSearchButton();
            }
        }
        double searchShape = searchOpen;

        Runnable drawChildren = () -> {
            if (liquidglass$categories != null && !liquidglass$page().liquidglass$showsPageControls()
                && tabManager.getCurrentTab() instanceof RecipeBookComponent.TabInfo info) {
                var font = GlassUi.font();
                gui.text(font, Glass.ellipsize(font, info.name(), 93), panelX + 11, panelY + 11, GlassUi.panelText(), false);
            }
            for (AbstractWidget child : children) {
                if (child == tabBar || child == liquidglass$categories) continue;
                if (child == searchBox && liquidglass$categories != null) continue;
                // Recipes behind the bar must not light up or show a tooltip while the pointer is on it.
                if (child == recipeBookPage && liquidglass$categories != null && (liquidglass$draggingCategories
                    || liquidglass$categories.isMouseOver(gui.mouseX(), gui.mouseY())
                    || searchBox.isMouseOver(gui.mouseX(), gui.mouseY()))) {
                    gui.extractWithoutMouse(() -> child.extractRenderState(gui));
                } else {
                    child.extractRenderState(gui);
                }
            }
        };
        // GlassTabBar starts its own stratum, so it refracts the recipes drawn before it.
        Runnable drawCategories = () -> {
            if (liquidglass$categories == null) return;
            liquidglass$categories.setAlpha(liquidglass$opacity);
            liquidglass$categories.setTooltipsEnabled(!liquidglass$draggingCategories && liquidglass$opacity >= 0.85f);
            if (overlay.isVisible() || liquidglass$closing) {
                gui.extractWithoutMouse(() -> liquidglass$categories.extractRenderState(gui));
            } else {
                liquidglass$categories.extractRenderState(gui);
            }
            if (!liquidglass$categories.showsSearchButton()) {
                Glass.withStyle(RecipeCategoryBar.style(), () -> liquidglass$drawSearch(gui, searchShape));
            }
        };
        boolean moving = blur >= 0.25 || Math.abs(zoom - 1) > 0.0005 || Math.abs(ride) > 0.5;
        if (overlay.isVisible()) liquidglass$page().liquidglass$freezeScroll();
        if (overlay.isVisible() || liquidglass$closing) {
            gui.extractWithoutMouse(drawChildren);
        } else {
            drawChildren.run();
        }

        // While the panel moves, the bar is zoomed, clipped and blurred together with the rest of the content.
        if (moving) drawCategories.run();
        gui.pose().popMatrix();

        if (moving) {
            GlassUi.soften(gui, left, top, right - left, bottom - top, blur, radius);
        }
        gui.disableScissor();
        // At rest it is drawn unclipped, because the held lens bulges over the edge of the panel.
        if (!moving) drawCategories.run();

        if (!liquidglass$closing && overlay.isVisible()) {
            gui.nextStratum();
            overlay.extractRenderState(gui);
        }

        ci.cancel();
    }

    /**
     * Between the button and the search box only an empty capsule is drawn. Resizing the EditBox itself would scroll text
     * that is typed meanwhile out of view.
     */
    @Unique
    private void liquidglass$drawSearch(GuiGraphicsExtractor gui, double open) {
        if (liquidglass$searching && open > 0.97) {
            gui.nextStratum();
            // Vanilla's white text with a shadow cannot be read on the light glass, whereas turning input replacement
            // off restores vanilla's dark EditBox background where dark ink would become unreadable.
            if (dev.liquidglass.ui.GlassUiConfig.inputsEnabled()) {
                searchBox.setTextColor(GlassUi.ink());
                searchBox.setTextShadow(false);
            } else {
                searchBox.setTextColor(0xffe0e0e0);
                searchBox.setTextShadow(true);
            }
            if (overlay.isVisible() || liquidglass$closing) gui.extractWithoutMouse(() -> searchBox.extractRenderState(gui));
            else searchBox.extractRenderState(gui);
            return;
        }
        double width = liquidglass$searchButtonSize + (searchBox.getWidth() - liquidglass$searchButtonSize) * open;
        double height = liquidglass$searchButtonSize + (searchBox.getHeight() - liquidglass$searchButtonSize) * open;
        int w = (int) Math.round(width), h = (int) Math.round(height);
        var pose = gui.pose();
        pose.pushMatrix();
        pose.translate((float) (searchBox.getRight() - width), (float) (searchBox.getY() + (searchBox.getHeight() - height) / 2));
        pose.pushMatrix();
        pose.scale((float) (width / w), (float) (height / h));
        Glass.capsule(gui, 0, 0, w, h, liquidglass$opacity);
        pose.popMatrix();
        pose.translate((float) (height / 2 + open), (float) (height / 2));
        GlassUi.searchIcon(gui, 0, 0, GlassUi.ink());
        pose.popMatrix();
    }
}
