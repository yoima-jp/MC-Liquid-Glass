package dev.liquidglass;

import com.mojang.blaze3d.platform.InputConstants;
import dev.liquidglass.api.GlassTabBar;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.InputType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.tabs.TabManager;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.recipebook.OverlayRecipeComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeBookPage;
import net.minecraft.client.gui.screens.recipebook.RecipeButton;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/**
 * Runs with -PverifyRecipeBook. The recipe book needs a player, so unlike MenuDriver this creates a throwaway world in
 * run/verify, unlocks every recipe and drives the inventory through all three layouts.
 */
public final class RecipeBookCheck {
    private static final String WORLD = "recipe-book-check";
    private static int step, waited;
    private static MouseButtonEvent press;
    private static Object placedBefore;

    private RecipeBookCheck() {}

    public static void tick(Minecraft mc) {
        if (step == 0) {
            if (!(mc.gui.screen() instanceof TitleScreen)) mc.gui.setScreen(new TitleScreen());
            deleteWorld(mc);
            step = 1;
            // The window rarely has the focus during a check, and the pause screen would replace the inventory.
            mc.options.pauseOnLostFocus = false;
            mc.createWorldOpenFlows().createFreshLevel(WORLD,
                new LevelSettings(WORLD, GameType.SURVIVAL, LevelSettings.DifficultySettings.DEFAULT, true, WorldDataConfiguration.DEFAULT),
                WorldOptions.testWorldWithRandomSeed(), WorldPresets::createNormalWorldDimensions, new TitleScreen());
            return;
        }
        if (mc.player == null || mc.level == null) return;
        if (step == 1) {
            if (mc.gui.screen() != null) return;
            mc.player.connection.sendCommand("recipe give @s *");
            mc.player.connection.sendCommand("give @s oak_planks 64");
            step = 2;
            return;
        }
        if (step == 2) {
            if (mc.player.getRecipeBook().getCollections().size() < 200 || mc.player.getInventory().isEmpty()) {
                expect(++waited < 400, "The recipes were not unlocked");
                return;
            }
            // Unlock toasts would cover the screenshots.
            mc.gui.toastManager().clear();
            open(mc, true, false);
            step = 10;
            return;
        }
        step++;
        if (step != 290) mc.setLastInputType(InputType.MOUSE);
        run(mc);
    }

    private static void run(Minecraft mc) {
        switch (step) {
            case 40 -> {
                List<RecipeButton> buttons = field(page(mc), "buttons");
                List<?> recipes = field(page(mc), "recipeCollections");
                expect(buttons.stream().filter(AbstractWidget::isVisible).count() == 20, "A page does not have 20 recipes");
                expect((int) field(page(mc), "totalPages") == Math.ceilDiv(recipes.size(), 20), "Wrong page count");
                var arrow = (AbstractWidget) field(page(mc), "forwardButton");
                AbstractWidget filter = field(book(mc), "filterButton");
                int top = book(mc).getY();
                expect(buttons.getFirst().getY() == top + 26 && buttons.getLast().getBottom() == top + 126, "The grid moved");
                expect(arrow.getY() == top + 7 && arrow.getBottom() <= buttons.getFirst().getY()
                    && arrow.getRight() < filter.getX() && filter.getY() == top + 7, "The header overlaps");
                expect(bar(mc).getY() == top + 132 && bar(mc).getBottom() == top + 158, "The bar is not at the bottom");
                expect(!search(mc).isVisible() && field(book(mc), "magnifierIconPlacement") == null, "The search box is still at the top");
                List<?> children = field(book(mc), "children");
                expect(!children.contains(field(book(mc), "tabBar")), "The side tabs still take input");
                expect(bar(mc).tabs().size() == 5, "Expected 5 categories, got " + bar(mc).tabs().size());
                Shots.request = "recipePaged";
            }
            case 50 -> {
                var arrow = (AbstractWidget) field(page(mc), "forwardButton");
                click(mc, arrow.getX() + 6, arrow.getY() + 8);
                expect((int) field(page(mc), "currentPage") == 1, "The next page did not open");
                var back = (AbstractWidget) field(page(mc), "backButton");
                click(mc, back.getX() + 6, back.getY() + 8);
                expect((int) field(page(mc), "currentPage") == 0, "The previous page did not open");
                click(mc, arrow.getX() + 6, arrow.getY() + 8);
                click(mc, book(mc).getX() + 13, book(mc).getY() + 15);
                expect(!search(mc).isFocused(), "The old magnifier still focuses the search box");
                move(mc, tabX(mc, 1), tabY(mc));
            }
            case 60 -> Shots.request = "recipeTabTooltip";
            case 70 -> {
                press = move(mc, tabX(mc, 0), tabY(mc));
                expect(mc.gui.screen().mouseClicked(press, false), "The category bar ignored a press");
            }
            case 72 -> drag(mc, tabX(mc, 2), tabY(mc));
            case 74 -> drag(mc, tabX(mc, 3) - 8, tabY(mc) + 4);
            case 76 -> Shots.request = "recipeTabDrag";
            case 82 -> {
                expect(currentTab(mc) == 0, "The category changed before the release");
                mc.gui.screen().mouseReleased(press);
                expect(currentTab(mc) == 3 && bar(mc).selected() == 3, "Dragging did not select the category");
                expect((int) field(page(mc), "currentPage") == 0, "Changing the category kept the page");
            }
            case 100 -> {
                // The bar still has the focus from the drag.
                key(mc, InputConstants.KEY_RIGHT);
                expect(currentTab(mc) == 4, "The right arrow key did not select the next category");
                key(mc, InputConstants.KEY_HOME);
                expect(currentTab(mc) == 0, "Home did not select the first category");
            }
            case 110 -> openVariants(mc);
            case 125 -> Shots.request = "recipeVariants";
            case 135 -> {
                int before = currentTab(mc);
                click(mc, tabX(mc, 2), tabY(mc));
                expect(!overlay(mc).isVisible() && currentTab(mc) == before, "The variants overlay did not take the click first");
            }
            case 137 -> click(mc, book(mc).getX() + 5, book(mc).getY() + 5);
            case 138 -> move(mc, searchX(mc), tabY(mc));
            case 141 -> Shots.request = "recipeSearchTooltip";
            case 143 -> click(mc, tabX(mc, 3), tabY(mc));
            case 145 -> {
                expect(currentTab(mc) == 3, "The category was not selected before the search");
                Shots.record("recipeSearchMorph", 0, 0, 1280, 720);
                click(mc, searchX(mc), tabY(mc));
                expect(searching(mc) && search(mc).isFocused(), "The search button did not open and focus the search box");
                expect(currentTab(mc) == 0 && bar(mc).selected() == 3, "The search is not looking through all recipes");
                placedBefore = recipes(mc).size();
                type(mc, "チェ");
                expect(!recipes(mc).isEmpty() && recipes(mc).size() < (int) placedBefore, "Typing did not filter the recipes");
            }
            case 165 -> {
                move(mc, book(mc).getX() + 70, book(mc).getY() + 3);
                expect(search(mc).getX() == book(mc).getX() + 34 && search(mc).getBottom() == book(mc).getY() + 155, "The search box is misplaced");
                Shots.request = "recipeSearchOpen";
            }
            case 170 -> {
                // Crafting from the results keeps them open. An outside click only takes the focus away.
                List<RecipeButton> buttons = field(page(mc), "buttons");
                click(mc, buttons.getFirst().getX() + 12, buttons.getFirst().getY() + 12);
                expect(searching(mc) && search(mc).getValue().equals("チェ"), "Clicking a recipe closed the search");
                click(mc, search(mc).getX() + 40, search(mc).getY() + 10);
                expect(search(mc).isFocused(), "The search box did not take a click");
                click(mc, 10, 10);
                expect(searching(mc) && !search(mc).isFocused(), "An outside click did not only remove the focus");
                click(mc, bar(mc).getX() + 11, tabY(mc));
                expectBrowsing(mc, 3);
            }
            case 190 -> {
                Shots.request = "recipeSearchClosed";
                expect(bar(mc).getWidth() == 135, "The search button did not come back");
                click(mc, searchX(mc), tabY(mc));
                type(mc, "木");
                key(mc, InputConstants.KEY_ESCAPE);
                expect(mc.gui.screen() instanceof InventoryScreen, "Esc closed the inventory");
                expectBrowsing(mc, 3);
            }
            case 210 -> {
                click(mc, searchX(mc), tabY(mc));
                click(mc, 10, 10);
                expectBrowsing(mc, 3);
                // The chat key opens the search as well, and a resize or reopening the book keeps the query.
                key(mc, InputConstants.KEY_T);
                expect(searching(mc) && search(mc).isFocused(), "The chat key did not open the search");
                type(mc, "t");
                expect(search(mc).getValue().isEmpty(), "The shortcut was typed into the search box");
                mc.gui.screen().keyReleased(new KeyEvent(InputConstants.KEY_T, 0, 0, false));
                type(mc, "鉄");
                mc.gui.screen().resize(mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
                expect(searching(mc) && search(mc).getValue().equals("鉄") && bar(mc).minimized(), "A resize lost the search");
            }
            case 215 -> book(mc).toggleVisibility();
            case 235 -> book(mc).toggleVisibility();
            case 260 -> {
                expect(searching(mc) && search(mc).getValue().equals("鉄") && !search(mc).isFocused(), "Reopening lost the search");
                Shots.request = "recipeSearchReopened";
            }
            case 265 -> {
                key(mc, InputConstants.KEY_ESCAPE);
                expectBrowsing(mc, 3);
            }
            case 280 -> open(mc, true, true);
            case 290 -> {
                var grid = grid(mc);
                expect(target(grid) == 0 && max(grid) > 0 && !bar(mc).minimized(), "The scroll layout did not start at the top");
                List<?> children = field(page(mc), "children");
                expect(children.equals(List.of(grid)), "The page controls are still active");
                // Walk below the fold with the keyboard. Focus must stay above the bar.
                mc.setLastInputType(InputType.KEYBOARD_TAB);
                book(mc).setFocused(page(mc));
                page(mc).setFocused(grid);
                grid.setFocused((RecipeButton) grid.children().getFirst());
                mc.gui.screen().setFocused(book(mc));
                for (int i = 0; i < 12; i++) key(mc, InputConstants.KEY_DOWN);
                var focused = (AbstractWidget) grid.getFocused();
                expect(focused != null && target(grid) == 12 * 25 + 25 + 33 - 134, "The down arrow key did not scroll the grid");
                expect(focused.getBottom() <= bar(mc).getY(), "The focused recipe is behind the bar");
                grid.setFocused(null);
                scroll(mc, 100);
                expect(target(grid) == 0 && !bar(mc).minimized(), "Scrolling to the top did not expand the bar");
            }
            case 310 -> Shots.request = "recipeScrollTop";
            case 320 -> {
                scroll(mc, -3);
                expect(target(grid(mc)) == 66 && bar(mc).minimized(), "Scrolling down did not minimize the bar");
            }
            case 340 -> Shots.request = "recipeScrollMinimized";
            case 350 -> {
                // A recipe next to the pill, at the height of the bar.
                int x = bar(mc).getX() + 100, y = tabY(mc);
                var button = (RecipeButton) grid(mc).getChildAt(x, y).orElseThrow();
                click(mc, x, y);
                expect(field(book(mc), "lastRecipeCollection") == button.getCollection(), "The recipe next to the pill was not clicked");
                placedBefore = field(book(mc), "lastRecipeCollection");
                click(mc, bar(mc).getX() + 12, y);
                expect(!bar(mc).minimized() && field(book(mc), "lastRecipeCollection") == placedBefore, "The pill did not take its click");
            }
            case 365 -> {
                move(mc, tabX(mc, 2), tabY(mc));
                Shots.request = "recipeScrollExpanded";
            }
            // The recipes with variants are near the top. One notch still leaves the grid between two rows.
            case 368 -> {
                scroll(mc, 100);
                scroll(mc, -1);
            }
            case 380 -> openVariants(mc);
            case 390 -> {
                double before = target(grid(mc));
                scroll(mc, -3);
                expect(target(grid(mc)) == before, "The grid scrolled below the variants overlay");
                Shots.request = "recipeScrollVariants";
            }
            case 400 -> {
                click(mc, book(mc).getX() + 5, book(mc).getY() + 5);
                scroll(mc, -1000);
            }
            case 440 -> {
                var grid = grid(mc);
                List<?> recipes = field(grid, "recipes");
                var last = grid.children().stream().map(RecipeButton.class::cast)
                    .filter(b -> b.getCollection() == recipes.getLast()).findFirst().orElseThrow();
                expect(target(grid) == max(grid) && last.getBottom() <= bar(mc).getY(), "The last recipe stays behind the bar");
                Shots.request = "recipeScrollEnd";
            }
            // The tabs can only be hit once the bar has visibly expanded.
            case 444 -> bar(mc).setMinimized(false);
            case 456 -> {
                click(mc, tabX(mc, 3), tabY(mc));
                expect(currentTab(mc) == 3 && target(grid(mc)) == 0 && !bar(mc).minimized(), "Changing the category did not reset the scroll");
                scroll(mc, -2);
                AbstractWidget filter = field(book(mc), "filterButton");
                click(mc, filter.getX() + 13, filter.getY() + 8);
                expect(target(grid(mc)) == 0 && !bar(mc).minimized(), "The craftable filter did not reset the scroll");
                click(mc, filter.getX() + 13, filter.getY() + 8);
            }
            case 470 -> {
                scroll(mc, -4);
                expect(bar(mc).minimized(), "The bar is not minimized before the search");
            }
            case 485 -> {
                click(mc, searchX(mc), tabY(mc));
                expect(searching(mc) && search(mc).isFocused() && target(grid(mc)) == 0, "The minimized search button did not work");
                type(mc, "の");
                scroll(mc, -4);
                expect(target(grid(mc)) > 0, "The results do not scroll");
                type(mc, "板");
                expect(target(grid(mc)) == 0 && bar(mc).minimized(), "Typing did not reset the scroll or opened the tabs");
                scroll(mc, -2);
                scroll(mc, 100);
                expect(bar(mc).minimized(), "Scrolling the results opened the tabs");
            }
            case 500 -> Shots.request = "recipeScrollSearch";
            case 505 -> {
                key(mc, InputConstants.KEY_ESCAPE);
                expectBrowsing(mc, 3);
                scroll(mc, -2);
                expect(bar(mc).minimized(), "The bar no longer minimizes after a search");
                scroll(mc, 100);
            }
            case 546 -> Shots.record("recipeClose", 0, 0, 1280, 720);
            case 547 -> book(mc).toggleVisibility();
            case 565 -> {
                expect(!book(mc).isVisible(), "The recipe book did not close");
                Shots.record("recipeOpen", 0, 0, 1280, 720);
                book(mc).toggleVisibility();
            }
            case 585 -> open(mc, false, true);
            case 610 -> {
                List<RecipeButton> buttons = field(page(mc), "buttons");
                List<?> children = field(book(mc), "children");
                expect(bar(mc) == null && search(mc).isVisible() && search(mc).getY() == book(mc).getY() + 13 && children.contains(field(book(mc), "tabBar")), "The side tabs did not come back");
                expect(buttons.stream().filter(AbstractWidget::isVisible).count() == 20, "The vanilla page does not have 20 recipes");
                Shots.request = "recipeVanilla";
            }
            case 620 -> {
                config("replaceButtons", true);
                config("recipeBookScroll", false);
                System.out.println("Recipe book verified");
                mc.stop();
            }
            default -> {}
        }
    }

    private static void open(Minecraft mc, boolean buttons, boolean scroll) {
        config("replaceButtons", buttons);
        config("recipeBookScroll", scroll);
        mc.gui.setScreen(new InventoryScreen(mc.player));
        if (!book(mc).isVisible()) book(mc).toggleVisibility();
    }

    /** Right-clicks the first fully visible recipe with variants. */
    private static void openVariants(Minecraft mc) {
        ContainerEventHandler grid = grid(mc);
        var buttons = grid.children().stream().map(RecipeButton.class::cast);
        var button = buttons.filter(b -> b.isVisible() && !b.isOnlyOption() && b.getY() >= page(mc).getY()
            && b.getBottom() < bar(mc).getY()).findFirst().orElseThrow();
        mc.gui.screen().mouseClicked(new MouseButtonEvent(button.getX() + 12, button.getY() + 12,
            new MouseButtonInfo(InputConstants.MOUSE_BUTTON_RIGHT, 0)), false);
        expect(overlay(mc).isVisible() && overlay(mc).getOpener() == button, "Right click did not open the variants");
    }

    private static MouseButtonEvent move(Minecraft mc, int x, int y) {
        var window = mc.getWindow();
        int scale = window.getGuiScale();
        mc.mouseHandler.setIgnoreFirstMove();
        mc.mouseHandler.onMove(window.handle(), x * scale, y * scale, 0, 0);
        return new MouseButtonEvent(x, y, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
    }

    private static void click(Minecraft mc, int x, int y) {
        var event = move(mc, x, y);
        mc.gui.screen().mouseClicked(event, false);
        mc.gui.screen().mouseReleased(event);
    }

    private static void drag(Minecraft mc, int x, int y) {
        double fromX = press.x(), fromY = press.y();
        press = move(mc, x, y);
        expect(mc.gui.screen().mouseDragged(press, x - fromX, y - fromY), "The category bar ignored a drag");
    }

    private static void scroll(Minecraft mc, double amount) {
        expect(mc.gui.screen().mouseScrolled(book(mc).getX() + 70, book(mc).getY() + 60, 0, amount), "The wheel did not reach the recipe book");
    }

    private static void key(Minecraft mc, int key) {
        mc.setLastInputType(InputType.KEYBOARD_ARROW);
        mc.gui.screen().keyPressed(new KeyEvent(key, key == InputConstants.KEY_DOWN ? InputConstants.KEYCODE_DOWN : 0, 0, false));
    }

    private static void type(Minecraft mc, String text) {
        text.codePoints().forEach(c -> mc.gui.screen().charTyped(new CharacterEvent(c)));
    }

    private static void expectBrowsing(Minecraft mc, int tab) {
        expect(!search(mc).isVisible() && !search(mc).isFocused() && search(mc).getValue().isEmpty(), "The search is still open");
        expect(!bar(mc).minimized() && currentTab(mc) == tab && bar(mc).selected() == tab, "The search did not return to the category");
    }

    private static int tabX(Minecraft mc, int tab) { return bar(mc).getX() + 2 + (int) ((tab + 0.5) * 101 / bar(mc).tabs().size()); }
    private static int tabY(Minecraft mc) { return bar(mc).getY() + 13; }
    private static int searchX(Minecraft mc) { return book(mc).getX() + 128; }
    private static EditBox search(Minecraft mc) { return field(book(mc), "searchBox"); }
    private static List<?> recipes(Minecraft mc) { return field(page(mc), "recipeCollections"); }

    private static boolean searching(Minecraft mc) {
        return search(mc).isVisible() && bar(mc).minimized();
    }

    private static RecipeBookComponent<?> book(Minecraft mc) {
        return field(AbstractRecipeBookScreen.class, mc.gui.screen(), "recipeBookComponent");
    }

    private static RecipeBookPage page(Minecraft mc) { return field(book(mc), "recipeBookPage"); }
    private static OverlayRecipeComponent overlay(Minecraft mc) { return field(book(mc), "overlay"); }
    private static ContainerEventHandler grid(Minecraft mc) { return field(page(mc), "recipeGridWidget"); }
    private static double target(Object grid) { return RecipeBookCheck.<Double>field(grid, "target"); }

    private static int max(Object grid) {
        try {
            return (int) grid.getClass().getMethod("maxScroll").invoke(grid);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("RecipeScrollGrid changed", e);
        }
    }

    private static GlassTabBar bar(Minecraft mc) {
        List<?> children = field(book(mc), "children");
        return (GlassTabBar) children.stream().filter(GlassTabBar.class::isInstance).findFirst().orElse(null);
    }

    private static int currentTab(Minecraft mc) {
        TabManager manager = field(book(mc), "tabManager");
        TabNavigationBar tabs = field(book(mc), "tabBar");
        return tabs.getTabs().indexOf(manager.getCurrentTab());
    }

    private static <T> T field(Object owner, String name) {
        Class<?> type = owner instanceof RecipeBookComponent<?> ? RecipeBookComponent.class : owner.getClass();
        return field(type, owner, name);
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(Class<?> type, Object owner, String name) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return (T) field.get(owner);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(type.getSimpleName() + "." + name + " changed", e);
        }
    }

    // The UI mod is not on the compile classpath of the verify sources.
    private static void config(String name, boolean value) {
        try {
            var type = Class.forName("dev.liquidglass.ui.GlassUiConfig");
            type.getField(name).setBoolean(type.getMethod("get").invoke(null), value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("GlassUiConfig changed", e);
        }
    }

    private static void deleteWorld(Minecraft mc) {
        var dir = mc.getLevelSource().getBaseDir().resolve(WORLD);
        if (!Files.exists(dir)) return;
        try (var files = Files.walk(dir)) {
            for (var file : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static void expect(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
