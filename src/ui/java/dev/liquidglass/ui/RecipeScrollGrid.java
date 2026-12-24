package dev.liquidglass.ui;

import dev.liquidglass.api.GlassTabBar;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractContainerWidget;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.GroupNarration;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.narration.NarrationTrigger;
import net.minecraft.client.gui.navigation.FocusNavigationEvent;
import net.minecraft.client.gui.screens.recipebook.RecipeButton;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.network.chat.CommonComponents;

/**
 * Vertically scrolling recipe grid that continues behind the floating category bar.
 *
 * Only the rows near the viewport have buttons. A full recipe book holds hundreds of collections, and every inventory
 * change refreshes them all: one button each would resolve all their stacks and mark every new recipe as seen.
 */
public final class RecipeScrollGrid extends AbstractContainerWidget {
    public static final int COLUMNS = 5, CELL = RecipeButton.SIZE, VIEW_HEIGHT = 134;
    /** Lets the last row scroll clear of the category bar. */
    public static final int BOTTOM_PADDING = 33;
    // 134 units touch up to 7 rows. One more on either side gives arrow keys a neighbour to move to.
    private static final int POOL_ROWS = 9;
    private static final double WHEEL_STEP = 22;
    private static final GroupNarration NARRATION = GroupNarration.grid(COLUMNS, "narration.group_navigation.usage.recipe");

    private final List<RecipeButton> pool = new ArrayList<>();
    private final int[] bound = new int[POOL_ROWS * COLUMNS];
    private final BiConsumer<RecipeButton, RecipeCollection> binder;
    private final GlassUi.Spring position = new GlassUi.Spring();
    private List<RecipeCollection> recipes = List.of();
    private List<RecipeButton> ordered = List.of();
    private GlassTabBar tabs;
    private double target;

    public RecipeScrollGrid(Supplier<RecipeButton> buttons, BiConsumer<RecipeButton, RecipeCollection> binder) {
        super(0, 0, COLUMNS * CELL, VIEW_HEIGHT, CommonComponents.EMPTY);
        this.binder = binder;
        for (int i = 0; i < bound.length; i++) pool.add(buttons.get());
        Arrays.fill(bound, -1);
        position.place(0);
        allowTabNavigationInside(false);
    }

    public void bindTabs(GlassTabBar bar) {
        tabs = bar;
        // Seed the bar with the current offset, otherwise the first scroll is only recorded.
        notifyTabs();
    }

    public void setRecipes(List<RecipeCollection> collections, boolean reset) {
        recipes = List.copyOf(collections);
        if (reset) {
            target = 0;
            position.place(0);
            if (tabs != null) tabs.setMinimized(false);
        }
        target = Math.min(target, maxScroll());
        if (position.position() > maxScroll()) position.place(target);
        notifyTabs();
        layout(true);
    }

    public int maxScroll() {
        return Math.max(0, Math.ceilDiv(recipes.size(), COLUMNS) * CELL + BOTTOM_PADDING - VIEW_HEIGHT);
    }

    public double scrollTarget() {
        return target;
    }

    /** Stops an in-flight scroll spring at its current offset (e.g. while the right-click variant overlay is open). */
    public void freezeScroll() {
        double current = Math.clamp(position.position(), 0, maxScroll());
        if (target == current && position.speed() == 0) return;
        target = current;
        position.place(current);
        notifyTabs();
    }

    // The bar follows the target and not the spring, whose last small steps would count as scrolling.
    private void notifyTabs() {
        if (tabs != null) tabs.onScrollOffset(target, maxScroll());
    }

    /** Slots repeat every POOL_ROWS rows, so a button keeps its recipe, focus and animation while it is in range. */
    private void layout(boolean refresh) {
        int offset = (int) Math.round(position.position());
        int first = Math.max(0, offset / CELL - 1) * COLUMNS;
        int end = Math.min(recipes.size(), ((offset + VIEW_HEIGHT - 1) / CELL + 2) * COLUMNS);
        int[] wanted = new int[bound.length];
        Arrays.fill(wanted, -1);
        var next = new ArrayList<RecipeButton>();
        for (int i = first; i < end; i++) {
            wanted[i % wanted.length] = i;
            next.add(pool.get(i % wanted.length));
        }
        for (int slot = 0; slot < wanted.length; slot++) {
            RecipeButton button = pool.get(slot);
            int index = wanted[slot];
            boolean moved = bound[slot] != index;
            // The button now stands for another recipe. Keeping the focus would let Enter craft that one.
            if (moved && getFocused() == button) setFocused(null);
            bound[slot] = index;
            button.setVisible(index >= 0);
            if (index < 0) continue;
            if (moved || refresh) binder.accept(button, recipes.get(index));
            button.setPosition(getX() + index % COLUMNS * CELL, getY() + index / COLUMNS * CELL - offset);
            // Wheel scrolling can move the focused row out of the clipped viewport without recycling its pool slot.
            if (getFocused() == button && !inView(button)) setFocused(null);
        }
        ordered = next;
    }

    private boolean inView(AbstractWidget button) {
        return button.getBottom() > getY() && button.getY() < getBottom();
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor gui) {
        position.follow(target, 22, 1);
        layout(false);
        gui.enableScissor(getX(), getY(), getRight(), getBottom());
        for (RecipeButton button : ordered) {
            if (inView(button)) button.extractRenderState(gui);
        }
        gui.disableScissor();

        int max = maxScroll();
        if (max > 0) {
            int thumb = Math.max(14, VIEW_HEIGHT * VIEW_HEIGHT / (VIEW_HEIGHT + max));
            int y = getY() + (int) Math.round((VIEW_HEIGHT - thumb) * Math.clamp(position.position() / max, 0, 1));
            GlassUi.pill(gui, getRight() + 5, y, 3, thumb, GlassUi.lightPanel() ? 0x55000000 : 0x66ffffff);
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (!isActive() || maxScroll() == 0) return false;
        target = Math.clamp(target - scrollY * WHEEL_STEP, 0, maxScroll());
        notifyTabs();
        return true;
    }

    @Override
    public void setFocused(GuiEventListener focused) {
        super.setFocused(focused);
        // Keyboard only: moving the grid on a click would pull the recipe out from under the pointer.
        if (!(focused instanceof RecipeButton button) || !Minecraft.getInstance().getLastInputType().isKeyboard()) return;
        int slot = pool.indexOf(button);
        if (slot < 0 || bound[slot] < 0) return;
        int top = bound[slot] / COLUMNS * CELL;
        // Keep the focused row above the category bar, which covers the bottom of the viewport.
        double next = Math.min(Math.clamp(target, Math.max(0, top + CELL + BOTTOM_PADDING - VIEW_HEIGHT), top), maxScroll());
        if (next == target && position.position() == target) return;
        target = next;
        // Jump like vanilla. A key repeat outruns the spring, and the next row must already have buttons.
        position.place(next);
        notifyTabs();
        layout(false);
    }

    @Override
    public ComponentPath nextFocusPath(FocusNavigationEvent event) {
        // The list starts with the hidden row above the viewport, which Tab must not land on.
        if (isActive() && !isFocused() && event instanceof FocusNavigationEvent.TabNavigation) {
            for (RecipeButton button : ordered) {
                if (button.getY() >= getY()) return ComponentPath.path(button, this);
            }
        }
        return super.nextFocusPath(event);
    }

    @Override
    public List<? extends GuiEventListener> children() {
        return ordered;
    }

    // Scrolling is handled above. AbstractScrollArea must not add its own scrollbar.
    @Override
    protected int contentHeight() {
        return height;
    }

    private RecipeButton hoveredButton() {
        for (RecipeButton button : ordered) {
            if (inView(button) && button.isHovered()) return button;
        }
        return null;
    }

    @Override
    public NarratableEntry.NarrationPriority narrationPriority(NarrationTrigger trigger) {
        return NarratableEntry.NarrationPriority.of(isFocused(), hoveredButton() != null, trigger);
    }

    @Override
    public Collection<? extends NarratableEntry> getNarratables() {
        return List.of(this);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        RecipeButton focused = getFocused() instanceof RecipeButton button ? button : null;
        RecipeButton narrated = getNarratedChild(output.narrationTrigger(), hoveredButton(), focused);
        if (narrated != null) {
            narrated.updateNarration(output.nest());
            // Positions count all recipes, not just the pooled buttons.
            NARRATION.narratePosition(output, recipes, narrated.getCollection());
        }
        if (isFocused()) NARRATION.narrateUsage(output, recipes);
    }
}
