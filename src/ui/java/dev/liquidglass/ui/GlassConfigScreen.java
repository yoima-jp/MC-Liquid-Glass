package dev.liquidglass.ui;

import dev.liquidglass.api.Glass;
import dev.liquidglass.api.GlassButton;
import dev.liquidglass.api.GlassPopup;
import dev.liquidglass.api.GlassStyle;
import dev.liquidglass.api.GlassTabs;
import dev.liquidglass.api.GlassToggle;
import dev.liquidglass.api.RangeSlider;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.List;

public final class GlassConfigScreen extends Screen {
    private static final class ConfigSlider extends RangeSlider {
        ConfigSlider(int x, int y, int width, Component message, double value, java.util.function.DoubleConsumer change) {
            super(x, y, width, message, value, change);
        }
        void setNormalized(double v) { update(v, false); }
    }
    private final Screen parent;
    private boolean optionsTab;
    private ConfigSlider tintSlider;
    public GlassConfigScreen(Screen parent) { super(Component.translatable("liquidglass_ui.title")); this.parent = parent; }
    @Override protected void init() { rebuildConfigWidgets(); }
    private void rebuildConfigWidgets() {
        clearWidgets();
        GlassUiConfig c = GlassUiConfig.get();
        int w = Math.min(340, width - 32), h = Math.min(254, height - 32);
        int x = (width - w) / 2, y = (height - h) / 2, left = x + 24, row = y + 52, inner = w - 48;
        addRenderableWidget(new GlassTabs(x + 24, y + 14, inner, List.of(Component.translatable("liquidglass_ui.appearance").getString(), Component.translatable("liquidglass_ui.ui_mods").getString()), optionsTab ? 1 : 0, i -> { optionsTab = i == 1; rebuildConfigWidgets(); }));
        if (!optionsTab) {
            List<String> modes = List.of("Clear", "Light", "Dark");
            GlassStyle.Mode[] values = GlassStyle.Mode.values();
            addRenderableWidget(new GlassTabs(left, row, inner, modes, c.mode.ordinal(), i -> { c.setModeWithRecommendedTint(values[i]); c.apply(); tintSlider.setNormalized(c.tint / .60); })); row += 30;
            tintSlider = new ConfigSlider(left, row, inner, Component.translatable("liquidglass_ui.tint"), c.tint / .60, v -> { c.tint = (float) (v * .60); c.apply(); }); addRenderableWidget(tintSlider); row += 28;
            addRenderableWidget(new RangeSlider(left, row, inner, Component.translatable("liquidglass_ui.refraction"), c.refraction / 2, v -> { c.refraction = (float) (v * 2); c.apply(); })); row += 28;
            addRenderableWidget(new RangeSlider(left, row, inner, Component.translatable("liquidglass_ui.shadow"), c.shadow / 2, v -> { c.shadow = (float) (v * 2); c.apply(); })); row += 28;
            addRenderableWidget(toggle(left, row, inner, "liquidglass_ui.strong_refraction", c.strongRefraction, v -> { c.strongRefraction = v; c.apply(); })); row += 26;
            List<String> fonts = List.of(Component.translatable("liquidglass_ui.font_default").getString(), Component.translatable("liquidglass_ui.font_uniform").getString(), Component.translatable("liquidglass_ui.font_alt").getString());
            addRenderableWidget(GlassPopup.trigger(left, row, inner, Component.translatable(fontKey(c.fontId)), GlassPopup.Kind.SELECT, fonts, i -> { c.fontId = i == 1 ? "minecraft:uniform" : i == 2 ? "minecraft:alt" : ""; c.apply(); }));
        } else {
            addRenderableWidget(toggle(left, row, inner, "liquidglass_ui.buttons", c.replaceButtons, v -> c.replaceButtons = v)); row += 32;
            addRenderableWidget(toggle(left, row, inner, "liquidglass_ui.inputs", c.replaceInputs, v -> c.replaceInputs = v)); row += 32;
            addRenderableWidget(toggle(left, row, inner, "liquidglass_ui.tooltips", c.replaceTooltips, v -> c.replaceTooltips = v)); row += 32;
            addRenderableWidget(toggle(left, row, inner, "liquidglass_ui.toasts", c.replaceToasts, v -> c.replaceToasts = v)); row += 32;
            addRenderableWidget(toggle(left, row, inner, "liquidglass_ui.mod_compat", c.modCompat, v -> c.modCompat = v));
        }
        int by = y + h - 32;
        addRenderableWidget(new GlassButton(left, by, (inner - 8) / 2, 20, Component.translatable("liquidglass_ui.reset"), () -> { c.resetDefaults(); rebuildConfigWidgets(); }));
        addRenderableWidget(new GlassButton(left + (inner + 8) / 2, by, (inner - 8) / 2, 20, Component.translatable("liquidglass_ui.done"), this::onClose));
    }
    private static String fontKey(String id) { return id.isEmpty() ? "liquidglass_ui.font_default" : id.equals("minecraft:uniform") ? "liquidglass_ui.font_uniform" : id.equals("minecraft:alt") ? "liquidglass_ui.font_alt" : id; }
    private static GlassToggle toggle(int x, int y, int w, String key, boolean value, java.util.function.Consumer<Boolean> action) {
        return new GlassToggle(x, y, w, Component.translatable(key), GlassToggle.Style.SWITCH, value, action);
    }
    @Override public void extractRenderState(GuiGraphicsExtractor gui) {
        int w = Math.min(340, width - 32), h = Math.min(254, height - 32);
        if (Glass.style().mode() == GlassStyle.Mode.CLEAR) {
            Glass.withStyle(Glass.style().withClearPanels(true), () -> GlassUi.pane(gui, (width-w)/2, (height-h)/2, w, h, .92f, 14));
        } else {
            GlassUi.pane(gui, (width-w)/2, (height-h)/2, w, h, .92f, 14);
        }
        gui.nextStratum();
        super.extractRenderState(gui);
    }
    @Override public void onClose() { GlassUiConfig.save(); minecraft.gui.setScreen(parent); }
}
