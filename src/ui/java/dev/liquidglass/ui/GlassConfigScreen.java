package dev.liquidglass.ui;

import dev.liquidglass.api.Glass;
import dev.liquidglass.api.GlassButton;
import dev.liquidglass.api.GlassPopup;
import dev.liquidglass.api.GlassStyle;
import dev.liquidglass.api.GlassTabs;
import dev.liquidglass.api.GlassToggle;
import dev.liquidglass.api.RangeSlider;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Apple-style three-zone Liquid Glass settings screen:
 * floating top segmented tabs, central grouped glass sheet (scrollable on compact GUI scales),
 * and floating bottom Reset / Done buttons outside the sheet.
 */
public final class GlassConfigScreen extends Screen {
    private static final int FIXED_CONTENT_H = 186;
    private static final class ConfigSlider extends RangeSlider {
        ConfigSlider(int x, int y, int width, Component message, double value, java.util.function.DoubleConsumer change) {
            super(x, y, width, message, value, change);
        }

        void setNormalized(double v) {
            update(v, false);
        }
    }

    private record Row(AbstractWidget widget, int offsetY, int height, Component leftLabel, boolean menuRight) {}
    private record Snapshot(GlassStyle.Mode mode, float tint, float refraction, float shadow, boolean strongRefraction,
                           String fontId, boolean replaceButtons, boolean replaceInputs, boolean replaceTooltips,
                           boolean replaceToasts, boolean modCompat, boolean recipeBookScroll) {
        static Snapshot capture(GlassUiConfig c) {
            return new Snapshot(c.mode, c.tint, c.refraction, c.shadow, c.strongRefraction, c.fontId,
                c.replaceButtons, c.replaceInputs, c.replaceTooltips, c.replaceToasts, c.modCompat,
                c.recipeBookScroll);
        }
        boolean matches(GlassUiConfig c) {
            return mode == c.mode && Math.abs(tint - c.tint) <= 0.0005f && Math.abs(refraction - c.refraction) <= 0.0005f
                && Math.abs(shadow - c.shadow) <= 0.0005f && strongRefraction == c.strongRefraction
                && fontId.equals(c.fontId) && replaceButtons == c.replaceButtons && replaceInputs == c.replaceInputs
                && replaceTooltips == c.replaceTooltips && replaceToasts == c.replaceToasts && modCompat == c.modCompat
                && recipeBookScroll == c.recipeBookScroll;
        }
        void restore(GlassUiConfig c) {
            c.mode = mode; c.tint = tint; c.refraction = refraction; c.shadow = shadow; c.strongRefraction = strongRefraction;
            c.fontId = fontId; c.replaceButtons = replaceButtons; c.replaceInputs = replaceInputs;
            c.replaceTooltips = replaceTooltips; c.replaceToasts = replaceToasts; c.modCompat = modCompat;
            c.recipeBookScroll = recipeBookScroll;
            c.apply();
        }
    }

    private final Screen parent;
    private Snapshot savedSnapshot;
    private final List<Row> rows = new ArrayList<>();
    private final GlassUi.Spring scrollSpring = new GlassUi.Spring();
    private boolean optionsTab;
    private double scrollTarget;
    private ConfigSlider tintSlider;
    private GlassTabs sectionTabs;
    private GlassButton resetButton, doneButton;
    private GlassButton themeButton, fontButton;
    private int sheetX, sheetY, sheetW, sheetH, viewportTop, viewportBottom, contentH, maxScroll;

    public GlassConfigScreen(Screen parent) {
        super(Component.translatable("liquidglass_ui.title"));
        this.parent = parent;
        this.savedSnapshot = Snapshot.capture(GlassUiConfig.get());
    }

    @Override
    protected void init() {
        clearWidgets();
        rows.clear();
        computeLayout();
        int tabW = Math.min(204, sheetW);
        int tabX = (width - tabW) / 2;
        sectionTabs = new GlassTabs(
            tabX,
            outerTabY(),
            tabW,
            List.of(
                Component.translatable("liquidglass_ui.appearance").getString(),
                Component.translatable("liquidglass_ui.ui_mods").getString()
            ),
            optionsTab ? 1 : 0,
            i -> setTab(i == 1)
        );
        // Keep sectionTabs first in children() and persistent across tab switches so its lens spring animates.
        addRenderableWidget(sectionTabs);

        int footerY = outerFooterY();
        int btnW = (sheetW - 8) / 2;
        resetButton = new GlassButton(sheetX, footerY, btnW, 20, Component.translatable("liquidglass_ui.reset"), this::confirmReset);
        doneButton = new GlassButton(sheetX + btnW + 8, footerY, sheetW - btnW - 8, 20, Component.translatable("liquidglass_ui.save"), this::saveAndClose);
        addRenderableWidget(resetButton);
        addRenderableWidget(doneButton);

        rebuildContent();
    }

    private int outerTabY() {
        int gap = height < 240 ? 6 : 10;
        return sheetY - 20 - gap;
    }

    private int outerFooterY() {
        int gap = height < 240 ? 6 : 10;
        return sheetY + sheetH + gap;
    }

    private void computeLayout() {
        int padX = width < 260 ? 12 : 24;
        sheetW = Math.min(328, Math.max(196, width - padX * 2));
        int gap = height < 240 ? 6 : 10;
        int minMargin = height < 240 ? 6 : 12;
        int chromeH = 20 + gap + gap + 20;
        int maxSheetH = Math.max(60, height - minMargin * 2 - chromeH);
        int targetSheetH = FIXED_CONTENT_H + 18;
        sheetH = Math.min(targetSheetH, maxSheetH);
        int totalH = chromeH + sheetH;
        int topY = Math.max(minMargin, (height - totalH) / 2);
        sheetX = (width - sheetW) / 2;
        sheetY = topY + 20 + gap;
        viewportTop = sheetY + 8;
        viewportBottom = sheetY + sheetH - 8;
    }

    private void setTab(boolean value) {
        if (optionsTab == value) return;
        optionsTab = value;
        scrollTarget = 0;
        scrollSpring.place(0);
        rebuildContent();
    }

    private void rebuildContent() {
        for (Row r : rows) {
            removeWidget(r.widget);
        }
        rows.clear();
        themeButton = null;
        fontButton = null;
        tintSlider = null;

        GlassUiConfig c = GlassUiConfig.get();
        int pad = 14;
        int x = sheetX + pad;
        int inner = sheetW - pad * 2;
        int menuW = Math.min(88, Math.max(72, inner / 3));
        int y = 2;

        if (!optionsTab) {
            GlassStyle.Mode[] modes = GlassStyle.Mode.values();
            themeButton = GlassPopup.trigger(
                x + inner - menuW,
                viewportTop + y,
                menuW,
                Component.literal(modeLabel(c.mode) + " ⌄"),
                GlassPopup.Kind.MENU,
                List.of("Clear", "Light", "Dark"),
                i -> {
                    c.setModeWithRecommendedTint(modes[i]);
                    c.apply();
                    if (tintSlider != null) tintSlider.setNormalized(c.tint / 0.60);
                    if (themeButton != null) themeButton.setMessage(Component.literal(modeLabel(c.mode) + " ⌄"));
                }
            );
            addRow(themeButton, y, 24, Component.translatable("liquidglass_ui.theme"), true);
            y += 32;

            List<String> fonts = List.of(
                Component.translatable("liquidglass_ui.font_default").getString(),
                Component.translatable("liquidglass_ui.font_apple").getString(),
                Component.translatable("liquidglass_ui.font_uniform").getString(),
                Component.translatable("liquidglass_ui.font_alt").getString()
            );
            fontButton = GlassPopup.trigger(
                x + inner - menuW,
                viewportTop + y,
                menuW,
                Component.literal(Component.translatable(fontKey(c.fontId)).getString() + " ⌄"),
                GlassPopup.Kind.MENU,
                fonts,
                i -> {
                    c.fontId = i == 1 ? "liquidglass_ui:apple_sans" : i == 2 ? "minecraft:uniform" : i == 3 ? "minecraft:alt" : "";
                    c.apply();
                    if (fontButton != null) {
                        fontButton.setMessage(Component.literal(Component.translatable(fontKey(c.fontId)).getString() + " ⌄"));
                    }
                }
            );
            addRow(fontButton, y, 24, Component.translatable("liquidglass_ui.font"), true);
            y += 34;

            tintSlider = new ConfigSlider(x, viewportTop + y, inner, Component.translatable("liquidglass_ui.tint"), c.tint / 0.60, v -> {
                c.tint = (float) (v * 0.60);
                c.apply();
            });
            addRow(tintSlider, y, 20, null, false);
            y += 32;

            addRow(new RangeSlider(x, viewportTop + y, inner, Component.translatable("liquidglass_ui.refraction"), c.refraction / 2.0, v -> {
                c.refraction = (float) (v * 2.0);
                c.apply();
            }), y, 20, null, false);
            y += 32;

            addRow(new RangeSlider(x, viewportTop + y, inner, Component.translatable("liquidglass_ui.shadow"), c.shadow / 2.0, v -> {
                c.shadow = (float) (v * 2.0);
                c.apply();
            }), y, 20, null, false);
            y += 30;

            addRow(toggle(x, viewportTop + y, inner, "liquidglass_ui.strong_refraction", c.strongRefraction, v -> {
                c.strongRefraction = v;
                c.apply();
            }), y, 20, null, false);
            y += 24;
        } else {
            addRow(toggle(x, viewportTop + y, inner, "liquidglass_ui.buttons", c.replaceButtons, v -> {
                c.replaceButtons = v;
                c.apply();
            }), y, 20, null, false);
            y += 30;

            addRow(toggle(x, viewportTop + y, inner, "liquidglass_ui.recipe_book_scroll", c.recipeBookScroll, v -> {
                c.recipeBookScroll = v;
                c.apply();
            }), y, 20, null, false);
            y += 30;

            addRow(toggle(x, viewportTop + y, inner, "liquidglass_ui.inputs", c.replaceInputs, v -> {
                c.replaceInputs = v;
                c.apply();
            }), y, 20, null, false);
            y += 30;

            addRow(toggle(x, viewportTop + y, inner, "liquidglass_ui.tooltips", c.replaceTooltips, v -> {
                c.replaceTooltips = v;
                c.apply();
            }), y, 20, null, false);
            y += 30;

            addRow(toggle(x, viewportTop + y, inner, "liquidglass_ui.toasts", c.replaceToasts, v -> {
                c.replaceToasts = v;
                c.apply();
            }), y, 20, null, false);
            y += 30;

            addRow(toggle(x, viewportTop + y, inner, "liquidglass_ui.mod_compat", c.modCompat, v -> {
                c.modCompat = v;
                c.apply();
            }), y, 20, null, false);
            y += 24;
        }

        contentH = y;
        computeLayout();
        maxScroll = Math.max(0, contentH - (viewportBottom - viewportTop));
        scrollTarget = Math.clamp(scrollTarget, 0, maxScroll);
        updatePositions();
    }

    private void addRow(AbstractWidget widget, int offsetY, int rowH, Component leftLabel, boolean menuRight) {
        rows.add(new Row(widget, offsetY, rowH, leftLabel, menuRight));
        addRenderableWidget(widget);
    }

    private static String modeLabel(GlassStyle.Mode mode) {
        return switch (mode) {
            case CLEAR -> "Clear";
            case LIGHT -> "Light";
            case DARK -> "Dark";
        };
    }

    private static String fontKey(String id) {
        if (id.isEmpty()) return "liquidglass_ui.font_default";
        if (id.equals("liquidglass_ui:apple_sans")) return "liquidglass_ui.font_apple";
        if (id.equals("minecraft:uniform")) return "liquidglass_ui.font_uniform";
        if (id.equals("minecraft:alt")) return "liquidglass_ui.font_alt";
        return id;
    }

    private static GlassToggle toggle(int x, int y, int w, String key, boolean value, java.util.function.Consumer<Boolean> action) {
        return new GlassToggle(x, y, w, Component.translatable(key), GlassToggle.Style.SWITCH, value, action);
    }

    private void updatePositions() {
        computeLayout();
        maxScroll = Math.max(0, contentH - (viewportBottom - viewportTop));
        scrollTarget = Math.clamp(scrollTarget, 0, maxScroll);
        double scroll = maxScroll > 0 ? scrollSpring.follow(scrollTarget, 20, 0.92) : 0;
        if (maxScroll == 0) scrollSpring.place(0);

        int tabW = Math.min(204, sheetW);
        sectionTabs.setX((width - tabW) / 2);
        sectionTabs.setY(outerTabY());
        sectionTabs.setWidth(tabW);

        int footerY = outerFooterY();
        int btnW = (sheetW - 8) / 2;
        resetButton.setX(sheetX);
        resetButton.setY(footerY);
        resetButton.setWidth(btnW);
        doneButton.setX(sheetX + btnW + 8);
        doneButton.setY(footerY);
        doneButton.setWidth(sheetW - btnW - 8);

        int pad = 14;
        int x = sheetX + pad;
        int inner = sheetW - pad * 2;
        int menuW = Math.min(88, Math.max(72, inner / 3));
        int scrollPx = (int) Math.round(scroll);
        int verticalPad = maxScroll == 0 ? Math.max(0, (viewportBottom - viewportTop - contentH) / 2) : 0;
        for (Row r : rows) {
            if (r.menuRight) {
                r.widget.setX(x + inner - menuW);
                r.widget.setWidth(menuW);
            } else {
                r.widget.setX(x);
                r.widget.setWidth(inner);
            }
            r.widget.setY(viewportTop + verticalPad + r.offsetY - scrollPx);
        }
    }

    @Override
    public Optional<GuiEventListener> getChildAt(double x, double y) {
        // Outer floating controls always take priority over clipped sheet contents.
        if (sectionTabs != null && sectionTabs.isMouseOver(x, y)) return Optional.of(sectionTabs);
        if (resetButton != null && resetButton.isMouseOver(x, y)) return Optional.of(resetButton);
        if (doneButton != null && doneButton.isMouseOver(x, y)) return Optional.of(doneButton);
        if (x < sheetX || x >= sheetX + sheetW || y < viewportTop || y >= viewportBottom) {
            return Optional.empty();
        }
        for (Row r : rows) {
            if (r.widget.isMouseOver(x, y)) return Optional.of(r.widget);
        }
        return Optional.empty();
    }

    @Override
    public void setFocused(GuiEventListener focused) {
        super.setFocused(focused);
        // Keyboard only: scrolling on a click would move the pressed row out from under the pointer before release.
        if (maxScroll <= 0 || !minecraft.getLastInputType().isKeyboard()) return;
        for (Row r : rows) {
            if (r.widget != focused) continue;
            int bottom = r.offsetY + r.height;
            int viewport = viewportBottom - viewportTop;
            if (r.offsetY < scrollTarget) scrollTarget = r.offsetY;
            else if (bottom > scrollTarget + viewport) scrollTarget = bottom - viewport;
            scrollTarget = Math.clamp(scrollTarget, 0, maxScroll);
            return;
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        updatePositions();
        if (maxScroll > 0 && x >= sheetX && x < sheetX + sheetW && y >= sheetY && y < sheetY + sheetH) {
            scrollTarget = Math.clamp(scrollTarget - sy * 22, 0, maxScroll);
            return true;
        }
        return super.mouseScrolled(x, y, sx, sy);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        updatePositions();
        return super.mouseClicked(e, twice);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor gui) {
        updatePositions();

        // Central Apple-style Liquid Glass settings sheet (transparent in CLEAR via withClearPanels).
        Runnable drawSheet = () -> {
            if (Glass.style().mode() == GlassStyle.Mode.CLEAR) GlassUi.pane(gui, sheetX, sheetY, sheetW, sheetH, 0.94f, 16);
            else GlassUi.card(gui, sheetX, sheetY, sheetW, sheetH, 0.96f, 16);
        };
        if (Glass.style().mode() == GlassStyle.Mode.CLEAR) {
            Glass.withStyle(Glass.style().withClearPanels(true), drawSheet);
        } else {
            drawSheet.run();
        }
        gui.nextStratum();

        var font = Glass.font();
        int ink = Glass.ink();
        int dividerColor = GlassUi.light() ? 0x1e000000 : 0x1effffff;
        int labelX = sheetX + 16;

        gui.enableScissor(sheetX, viewportTop, sheetX + sheetW, viewportBottom);
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            if (r.leftLabel != null) {
                int ly = r.widget.getY() + (r.height - 8) / 2;
                gui.text(font, r.leftLabel, labelX, ly, ink, false);
            }
            r.widget.extractRenderState(gui);
            if (i + 1 < rows.size()) {
                int nextY = rows.get(i + 1).widget.getY();
                int lineY = (r.widget.getBottom() + nextY) / 2;
                if (lineY >= viewportTop && lineY < viewportBottom) {
                    gui.fill(sheetX + 14, lineY, sheetX + sheetW - 14, lineY + 1, dividerColor);
                }
            }
        }
        gui.disableScissor();

        if (maxScroll > 0) {
            int trackH = Math.max(12, viewportBottom - viewportTop);
            int pillH = Math.max(14, (int) Math.round(trackH * (double) trackH / (trackH + maxScroll)));
            double ratio = Math.clamp(scrollSpring.position() / Math.max(1, maxScroll), 0, 1);
            int pillY = viewportTop + (int) Math.round((trackH - pillH) * ratio);
            GlassUi.pill(gui, sheetX + sheetW - 6, pillY, 3, pillH, GlassUi.light() ? 0x55000000 : 0x66ffffff);
        }

        // Outer floating chrome (top segmented tabs + bottom Reset / Done).
        sectionTabs.extractRenderState(gui);
        resetButton.extractRenderState(gui);
        doneButton.extractRenderState(gui);
    }

    @Override
    public void onClose() {
        if (!hasUnsavedChanges()) {
            minecraft.gui.setScreen(parent);
            return;
        }
        Component title = Component.translatable("liquidglass_ui.dialog.unsaved_title");
        GlassButton anchor = new GlassButton(0, 0, 20, 20, title, () -> {});
        minecraft.gui.setScreen(GlassPopup.ofComponents(this, anchor, GlassPopup.Kind.DIALOG,
            List.of(Component.translatable("liquidglass_ui.discard"), Component.translatable("liquidglass_ui.save")), i -> {
                if (i == 0) restoreSnapshot();
                else saveCurrent();
                minecraft.gui.setScreen(parent);
            }));
    }

    private boolean hasUnsavedChanges() { return !savedSnapshot.matches(GlassUiConfig.get()); }

    private void restoreSnapshot() { savedSnapshot.restore(GlassUiConfig.get()); }

    private void saveCurrent() {
        GlassUiConfig.save();
        savedSnapshot = Snapshot.capture(GlassUiConfig.get());
    }

    private void saveAndClose() {
        saveCurrent();
        minecraft.gui.setScreen(parent);
    }

    private void confirmReset() {
        Component title = Component.translatable("liquidglass_ui.dialog.reset_title");
        GlassButton anchor = new GlassButton(0, 0, 20, 20, title, () -> {});
        minecraft.gui.setScreen(GlassPopup.ofComponents(this, anchor, GlassPopup.Kind.DIALOG,
            List.of(Component.translatable("liquidglass_ui.cancel"), Component.translatable("liquidglass_ui.reset")), i -> {
                if (i == 1) {
                    GlassUiConfig.get().resetDefaults();
                    GlassUiConfig.save();
                    savedSnapshot = Snapshot.capture(GlassUiConfig.get());
                    rebuildContent();
                }
            }));
    }
}
