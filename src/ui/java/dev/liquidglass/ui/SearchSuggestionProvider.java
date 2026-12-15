package dev.liquidglass.ui;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldSelectionList;
import net.minecraft.client.resources.language.LanguageInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Collects live search suggestions for vanilla search boxes across screens so EditBoxMixin can
 * provide inline completion and a Liquid Glass dropdown without replacing the live filtered screen.
 */
public final class SearchSuggestionProvider {
    public record Result(List<String> matches, String completion, String category) {
        public static final Result EMPTY = new Result(List.of(), "", "");
    }

    private SearchSuggestionProvider() {}

    public static Result query(Screen screen, String term, int limit) {
        if (screen == null || term == null || term.isBlank()) return Result.EMPTY;
        String needle = term.trim().toLowerCase(Locale.ROOT);
        if (needle.isEmpty()) return Result.EMPTY;

        List<String> pool;
        String category;
        if (screen instanceof SelectWorldScreen) {
            pool = worldNames(screen);
            category = "World";
        } else if (screen instanceof AbstractRecipeBookScreen<?>) {
            pool = recipeBookItemNames();
            category = "Recipe";
        } else if (screen instanceof PackSelectionScreen) {
            pool = packNames();
            category = "Pack";
        } else if (screen instanceof LanguageSelectScreen) {
            pool = languageNames();
            category = "Language";
        } else if (screen instanceof KeyBindsScreen) {
            pool = keyBindNames();
            category = "Key";
        } else {
            return Result.EMPTY;
        }
        if (pool.isEmpty()) return Result.EMPTY;

        List<String> prefix = new ArrayList<>();
        List<String> contains = new ArrayList<>();
        for (String candidate : pool) {
            if (candidate == null || candidate.isEmpty()) continue;
            String lower = candidate.toLowerCase(Locale.ROOT);
            if (lower.startsWith(needle)) {
                prefix.add(candidate);
                if (prefix.size() >= limit) break;
            } else if (contains.size() < limit && lower.contains(needle)) {
                contains.add(candidate);
            }
        }
        List<String> matches = new ArrayList<>(Math.min(limit, prefix.size() + contains.size()));
        matches.addAll(prefix);
        for (String c : contains) {
            if (matches.size() >= limit) break;
            matches.add(c);
        }
        if (matches.isEmpty()) return Result.EMPTY;

        String best = matches.getFirst();
        String completion = best.regionMatches(true, 0, term, 0, term.length())
            ? best.substring(term.length())
            : "";
        return new Result(matches, completion, category);
    }

    private static List<String> worldNames(Screen screen) {
        var names = new LinkedHashSet<String>();
        for (GuiEventListener child : screen.children()) {
            if (child instanceof AbstractSelectionList<?> list) {
                for (Object entry : list.children()) {
                    if (entry instanceof WorldSelectionList.WorldListEntry w) {
                        String name = w.getLevelName();
                        if (name != null && !name.isEmpty()) names.add(name);
                    }
                }
            }
        }
        return List.copyOf(names);
    }

    private static List<String> recipeBookItemNames() {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return List.of();
        var names = new LinkedHashSet<String>();
        try {
            var book = mc.player.getRecipeBook();
            var collections = book.getCollections();
            if (collections != null) {
                var ctx = net.minecraft.world.item.crafting.display.SlotDisplayContext.fromLevel(mc.level);
                for (var collection : collections) {
                    for (var entry : collection.getRecipes()) {
                        ItemStack stack = entry.resultItems(ctx).stream().findFirst().orElse(ItemStack.EMPTY);
                        if (!stack.isEmpty()) {
                            String name = stack.getHoverName().getString();
                            if (!name.isEmpty()) names.add(name);
                        }
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // Fall back cleanly if context or recipes are unavailable.
        }
        return List.copyOf(names);
    }

    private static List<String> packNames() {
        var mc = Minecraft.getInstance();
        var names = new LinkedHashSet<String>();
        for (var pack : mc.getResourcePackRepository().getAvailablePacks()) {
            String title = pack.getTitle().getString();
            if (!title.isEmpty()) names.add(title);
        }
        return List.copyOf(names);
    }

    private static List<String> languageNames() {
        var mc = Minecraft.getInstance();
        var names = new LinkedHashSet<String>();
        for (LanguageInfo info : mc.getLanguageManager().getLanguages().values()) {
            String s = info.toComponent().getString();
            if (!s.isEmpty()) names.add(s);
        }
        return List.copyOf(names);
    }

    private static List<String> keyBindNames() {
        var mc = Minecraft.getInstance();
        var names = new LinkedHashSet<String>();
        for (KeyMapping mapping : mc.options.keyMappings) {
            String s = Component.translatable(mapping.getName()).getString();
            if (!s.isEmpty()) names.add(s);
        }
        return List.copyOf(names);
    }
}
