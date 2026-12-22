package dev.liquidglass.ui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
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
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;

/**
 * Collects live search suggestions for vanilla search boxes across screens so EditBoxMixin can
 * provide inline completion and a Liquid Glass dropdown without replacing the live filtered screen.
 */
public final class SearchSuggestionProvider {
    public record Result(List<Component> matches, Component completion, String category) {
        public static final Result EMPTY = new Result(List.of(), Component.empty(), "");
    }

    private SearchSuggestionProvider() {}

    public static Result query(Screen screen, String term, int limit) {
        if (screen == null || term == null || term.isBlank()) return Result.EMPTY;
        String needle = term.trim().toLowerCase(Locale.ROOT);
        if (needle.isEmpty()) return Result.EMPTY;

        List<Component> pool;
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

        List<Component> prefix = new ArrayList<>();
        List<Component> contains = new ArrayList<>();
        for (Component candidate : pool) {
            if (candidate == null) continue;
            String plain = candidate.getString();
            if (plain.isEmpty()) continue;
            String lower = plain.toLowerCase(Locale.ROOT);
            if (lower.startsWith(needle)) {
                prefix.add(candidate);
                if (prefix.size() >= limit) break;
            } else if (contains.size() < limit && lower.contains(needle)) {
                contains.add(candidate);
            }
        }
        List<Component> matches = new ArrayList<>(Math.min(limit, prefix.size() + contains.size()));
        matches.addAll(prefix);
        for (Component c : contains) {
            if (matches.size() >= limit) break;
            matches.add(c);
        }
        if (matches.isEmpty()) return Result.EMPTY;

        Component best = matches.getFirst();
        String bestPlain = best.getString();
        Component completion = bestPlain.regionMatches(true, 0, term, 0, term.length())
            ? suffixComponent(best, term.length())
            : Component.empty();
        return new Result(matches, completion, category);
    }

    /** Slices a suffix in logical order so explicit Component styles/fonts (including child parts) are preserved. */
    private static Component suffixComponent(Component source, int skipChars) {
        var out = Component.empty();
        int[] remaining = { Math.max(0, skipChars) };
        source.visitWithoutResult((style, text) -> {
            if (remaining[0] >= text.length()) {
                remaining[0] -= text.length();
            } else {
                String part = remaining[0] > 0 ? text.substring(remaining[0]) : text;
                remaining[0] = 0;
                if (!part.isEmpty()) out.append(Component.literal(part).withStyle(style));
            }
            return java.util.Optional.empty();
        }, Style.EMPTY);
        return out;
    }

    private static List<Component> worldNames(Screen screen) {
        var names = new LinkedHashMap<String, Component>();
        for (GuiEventListener child : screen.children()) {
            if (child instanceof AbstractSelectionList<?> list) {
                for (Object entry : list.children()) {
                    if (entry instanceof WorldSelectionList.WorldListEntry w) {
                        String name = w.getLevelName();
                        if (name != null && !name.isEmpty()) names.putIfAbsent(name, Component.literal(name));
                    }
                }
            }
        }
        return List.copyOf(names.values());
    }

    private static List<Component> recipeBookItemNames() {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return List.of();
        var names = new LinkedHashMap<String, Component>();
        try {
            var book = mc.player.getRecipeBook();
            var collections = book.getCollections();
            if (collections != null) {
                var ctx = net.minecraft.world.item.crafting.display.SlotDisplayContext.fromLevel(mc.level);
                for (var collection : collections) {
                    for (var entry : collection.getRecipes()) {
                        ItemStack stack = entry.resultItems(ctx).stream().findFirst().orElse(ItemStack.EMPTY);
                        if (!stack.isEmpty()) {
                            Component hover = stack.getHoverName();
                            String plain = hover.getString();
                            if (!plain.isEmpty()) names.putIfAbsent(plain, hover);
                        }
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // Fall back cleanly if context or recipes are unavailable.
        }
        return List.copyOf(names.values());
    }

    private static List<Component> packNames() {
        var mc = Minecraft.getInstance();
        var names = new LinkedHashMap<String, Component>();
        for (var pack : mc.getResourcePackRepository().getAvailablePacks()) {
            Component title = pack.getTitle();
            String plain = title.getString();
            if (!plain.isEmpty()) names.putIfAbsent(plain, title);
        }
        return List.copyOf(names.values());
    }

    private static List<Component> languageNames() {
        var mc = Minecraft.getInstance();
        var names = new LinkedHashMap<String, Component>();
        for (LanguageInfo info : mc.getLanguageManager().getLanguages().values()) {
            Component comp = info.toComponent();
            String plain = comp.getString();
            if (!plain.isEmpty()) names.putIfAbsent(plain, comp);
        }
        return List.copyOf(names.values());
    }

    private static List<Component> keyBindNames() {
        var mc = Minecraft.getInstance();
        var names = new LinkedHashMap<String, Component>();
        for (KeyMapping mapping : mc.options.keyMappings) {
            Component comp = Component.translatable(mapping.getName());
            String plain = comp.getString();
            if (!plain.isEmpty()) names.putIfAbsent(plain, comp);
        }
        return List.copyOf(names.values());
    }
}
