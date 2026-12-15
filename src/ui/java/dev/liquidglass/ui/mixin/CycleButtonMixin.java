package dev.liquidglass.ui.mixin;

import dev.liquidglass.GlassMotion;
import dev.liquidglass.api.Glass;
import dev.liquidglass.api.GlassButton;
import dev.liquidglass.api.GlassPopup;
import dev.liquidglass.ui.CustomGlassButton;
import dev.liquidglass.ui.GlassButtonHook;
import dev.liquidglass.ui.GlassTabsController;
import dev.liquidglass.ui.GlassUi;
import dev.liquidglass.ui.MouseState;
import dev.liquidglass.ui.PopupAnchorTracker;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractCycleButton;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Upgrades every standard CycleButton across Minecraft (options, world creation, recipe book
 * filter, command/structure blocks, etc.) to the most natural Liquid Glass control:
 * - ON/OFF booleans (including narrow SwitchGrid 44px toggles and recipe book filter) -> Glass Switch
 * - 2-4 choices when width permits -> segmented Glass Tabs with refracting lens
 * - Narrow or many-choice options -> GlassPopup.Kind.SELECT with droplet stretch animation
 */
@Mixin(CycleButton.class)
abstract class CycleButtonMixin<T> extends AbstractCycleButton<T> implements CustomGlassButton {
    @Shadow @Final private CycleButton.DisplayState displayState;
    @Shadow @Final private CycleButton.SpriteSupplier<T> spriteSupplier;

    @Unique private final GlassMotion liquidglass$switchMotion = new GlassMotion();
    @Unique private final GlassTabsController liquidglass$tabs = new GlassTabsController();
    @Unique private boolean liquidglass$switchHeld;
    @Unique private double liquidglass$switchStart, liquidglass$switchDrag, liquidglass$switchTrailX;
    @Unique private long liquidglass$switchTrailTime;

    @Unique private enum ControlKind { VANILLA, SWITCH, TABS, SELECT }

    protected CycleButtonMixin(int x, int y, int w, int h, Component name, int idx, T val,
                               java.util.function.Supplier<T> def, ValueListSupplier<T> values,
                               java.util.function.Function<T, Component> stringifier,
                               OnValueChange<T> onChange,
                               net.minecraft.client.OptionInstance.TooltipSupplier<T> tooltip) {
        super(x, y, w, h, name, idx, val, def, values, stringifier, onChange, tooltip);
    }

    @Unique
    private boolean liquidglass$isBooleanOption(List<T> list) {
        if (list.size() != 2) return false;
        T a = list.get(0), b = list.get(1);
        if (a instanceof Boolean && b instanceof Boolean) return true;
        String sa = valueStringifier.apply(a).getString();
        String sb = valueStringifier.apply(b).getString();
        String on = CommonComponents.OPTION_ON.getString();
        String off = CommonComponents.OPTION_OFF.getString();
        return (sa.equals(on) && sb.equals(off)) || (sa.equals(off) && sb.equals(on));
    }

    @Unique
    private boolean liquidglass$isOnValue(T v) {
        if (v instanceof Boolean b) return b;
        return valueStringifier.apply(v).getString().equals(CommonComponents.OPTION_ON.getString());
    }

    @Unique
    private boolean liquidglass$isCompactFilterSwitch() {
        var sprite = spriteSupplier.apply((CycleButton<T>) (Object) this, getValue());
        return sprite != null && sprite.getPath().startsWith("recipe_book/") && sprite.getPath().contains("filter");
    }

    @Unique
    private boolean liquidglass$isStandaloneSwitch() {
        if (liquidglass$isCompactFilterSwitch()) return true;
        boolean valueOnly = displayState == CycleButton.DisplayState.VALUE || name.getString().isEmpty();
        return valueOnly && width < 72;
    }

    @Unique
    private int liquidglass$tabsTrackWidth(List<T> list) {
        var font = Minecraft.getInstance().font;
        int maxItemW = 0;
        for (T v : list) {
            int w = (int) Math.ceil(font.width(valueStringifier.apply(v)) * (14.0 / 16.0));
            if (w > maxItemW) maxItemW = w;
        }
        int segMin = Math.max(24, maxItemW + 10);
        int trackMin = segMin * list.size() + 4;
        boolean showName = displayState == CycleButton.DisplayState.NAME_AND_VALUE && !name.getString().isEmpty();
        if (!showName) {
            return (trackMin <= width && width >= 72) ? width : -1;
        }
        int nameW = font.width(name);
        int avail = width - nameW - 14;
        if (avail < trackMin) return -1;
        return Math.min(avail, Math.max(trackMin, Math.min(width * 3 / 5, trackMin + 24)));
    }

    @Unique
    private ControlKind liquidglass$kind() {
        if (liquidglass$isCompactFilterSwitch()) return ControlKind.SWITCH;
        if (displayState == CycleButton.DisplayState.HIDE) return ControlKind.VANILLA;
        if (spriteSupplier.apply((CycleButton<T>) (Object) this, getValue()) != null) return ControlKind.VANILLA;
        List<T> list = values.getSelectedList();
        if (list == null || list.size() < 2) return ControlKind.VANILLA;
        if (liquidglass$isBooleanOption(list)) {
            // SwitchGrid in CreateWorldScreen uses 44px-wide value-only boolean CycleButtons.
            return width >= 32 ? ControlKind.SWITCH : ControlKind.VANILLA;
        }
        if (list.size() <= 4 && liquidglass$tabsTrackWidth(list) > 0) {
            return ControlKind.TABS;
        }
        return ControlKind.SELECT;
    }

    @Override
    public boolean liquidglass$handlesOwnControl() {
        ControlKind kind = liquidglass$kind();
        return kind == ControlKind.SWITCH || kind == ControlKind.TABS;
    }

    @Unique
    private void liquidglass$applyIndex(int targetIndex) {
        List<T> list = values.getSelectedList();
        if (list == null || list.isEmpty()) return;
        int clamped = Math.floorMod(targetIndex, list.size());
        if (clamped == index && list.get(clamped).equals(value)) return;
        index = clamped;
        T next = list.get(clamped);
        updateValue(next);
        onValueChange.onValueChange(this, next);
    }

    @Unique
    private void liquidglass$applyBoolean(boolean on) {
        List<T> list = values.getSelectedList();
        for (int i = 0; i < list.size(); i++) {
            if (liquidglass$isOnValue(list.get(i)) == on) {
                liquidglass$applyIndex(i);
                return;
            }
        }
    }

    @Unique
    private int liquidglass$tabsTrackX(int trackW) {
        return trackW >= width ? getX() : getRight() - trackW - 2;
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        ControlKind kind = liquidglass$kind();
        if (kind == ControlKind.SWITCH) {
            if (!event.isLeftMouse() || !isActive()) return;
            liquidglass$switchHeld = true;
            liquidglass$switchStart = event.x();
            liquidglass$switchTrailX = event.x();
            liquidglass$switchTrailTime = System.nanoTime();
            liquidglass$switchDrag = 0;
            return;
        }
        if (kind == ControlKind.TABS) {
            if (!event.isLeftMouse() || !isActive()) return;
            List<T> list = values.getSelectedList();
            int trackW = liquidglass$tabsTrackWidth(list);
            if (trackW > 0) {
                int trackX = liquidglass$tabsTrackX(trackW);
                int trackY = trackW >= width ? getY() : getY() + 1;
                int trackH = trackW >= width ? height : Math.max(16, height - 2);
                int cur = Math.max(0, list.indexOf(value));
                if (liquidglass$tabs.beginClick(event, trackX, trackY, trackW, trackH, cur, list.size())) {
                    return;
                }
                liquidglass$applyIndex(cur + 1);
                return;
            }
        }
        super.onClick(event, doubleClick);
    }

    @Override
    protected void onDrag(MouseButtonEvent event, double dx, double dy) {
        if (liquidglass$switchHeld) {
            long now = System.nanoTime();
            if (now - liquidglass$switchTrailTime > 80_000_000L) {
                liquidglass$switchTrailTime = now;
                liquidglass$switchTrailX = liquidglass$switchStart + liquidglass$switchDrag;
            }
            liquidglass$switchDrag = event.x() - liquidglass$switchStart;
            return;
        }
        if (liquidglass$tabs.isHeld()) {
            List<T> list = values.getSelectedList();
            int trackW = liquidglass$tabsTrackWidth(list);
            if (trackW > 0) {
                int trackX = liquidglass$tabsTrackX(trackW);
                int trackY = trackW >= width ? getY() : getY() + 1;
                int trackH = trackW >= width ? height : Math.max(16, height - 2);
                liquidglass$tabs.drag(event, trackX, trackY, trackH);
                return;
            }
        }
        super.onDrag(event, dx, dy);
    }

    @Override
    public void onRelease(MouseButtonEvent event) {
        if (liquidglass$switchHeld) {
            boolean wasOn = liquidglass$isOnValue(value);
            if (isActive()) {
                double travel = (liquidglass$isCompactFilterSwitch() ? 12.0 : 14.0) * 47.0 / 60.0;
                if (Math.abs(liquidglass$switchDrag) >= 1.5) {
                    double ms = (System.nanoTime() - liquidglass$switchTrailTime) * 1e-6;
                    double speed = ms > 0 && ms <= 160 ? (event.x() - liquidglass$switchTrailX) * 2 / ms : 0;
                    boolean next = Math.abs(speed) >= 0.11
                        ? speed > 0
                        : (wasOn ? 1 : 0) + liquidglass$switchDrag / travel > 0.5;
                    if (wasOn != next) {
                        liquidglass$applyBoolean(next);
                    }
                } else if (areCoordinatesInRectangle(event.x(), event.y())) {
                    liquidglass$applyBoolean(!wasOn);
                }
            }
            liquidglass$switchHeld = false;
            liquidglass$switchDrag = 0;
            return;
        }
        if (liquidglass$tabs.isHeld()) {
            List<T> list = values.getSelectedList();
            int trackW = liquidglass$tabsTrackWidth(list);
            int cur = Math.max(0, list.indexOf(value));
            if (trackW > 0) {
                int trackX = liquidglass$tabsTrackX(trackW);
                int trackY = trackW >= width ? getY() : getY() + 1;
                int trackH = trackW >= width ? height : Math.max(16, height - 2);
                liquidglass$tabs.release(event, trackX, trackY, trackW, trackH, cur, list.size(), isActive(), next -> {
                    liquidglass$applyIndex(next);
                });
                return;
            }
            liquidglass$tabs.cancelHold();
        }
        super.onRelease(event);
    }

    // Do NOT clear switchHeld / tabs hold in setFocused(false): ContainerObjectSelectionList$Entry
    // calls setFocused(false) -> setFocused(true) on the ALREADY-focused child right after onClick().
    // Stale holds are instead safely cleared in extractContents when the physical left button is up.

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!isActive()) return false;
        ControlKind kind = liquidglass$kind();
        if (kind == ControlKind.TABS && (event.isLeft() || event.isRight())) {
            List<T> list = values.getSelectedList();
            int cur = Math.max(0, list.indexOf(value));
            liquidglass$applyIndex(cur + (event.isLeft() ? -1 : 1));
            playDownSound(Minecraft.getInstance().getSoundManager());
            return true;
        }
        if (kind == ControlKind.SWITCH && event.isSelection()) {
            liquidglass$applyBoolean(!liquidglass$isOnValue(value));
            playDownSound(Minecraft.getInstance().getSoundManager());
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onPress(InputWithModifiers input) {
        if (liquidglass$kind() == ControlKind.SELECT) {
            liquidglass$openSelectPopup();
            return;
        }
        super.onPress(input);
    }

    @Unique
    private void liquidglass$openSelectPopup() {
        var mc = Minecraft.getInstance();
        var parent = mc.gui.screen();
        if (parent == null) return;
        List<T> list = values.getSelectedList();
        if (list == null || list.isEmpty()) return;

        List<String> labels = new ArrayList<>(list.size());
        for (T item : list) {
            labels.add(valueStringifier.apply(item).getString());
        }
        Component currentVal = valueStringifier.apply(value);
        Component fullMessage = getMessage();

        GlassButton anchorProxy = new GlassButton(getX(), getY(), getWidth(), getHeight(), currentVal, () -> {}) {
            @Override
            protected void contents(GuiGraphicsExtractor gui) {
                liquidglass$drawSelectLabel(gui, fullMessage, getX(), getY(), getWidth(), getHeight(), isActive());
            }
        };

        GlassPopup popup = new GlassPopup(parent, anchorProxy, GlassPopup.Kind.SELECT, labels, picked -> {
            if (picked >= 0 && picked < list.size()) {
                liquidglass$applyIndex(picked);
            }
        });
        GlassMotion motion = this instanceof GlassButtonHook hook ? hook.liquidglass$motion() : null;
        PopupAnchorTracker.open(popup, this, motion);
        mc.gui.setScreen(popup);
    }

    @Unique
    private static void liquidglass$drawSelectLabel(GuiGraphicsExtractor gui, Component label,
                                                    int x, int y, int width, int height, boolean active) {
        var font = Minecraft.getInstance().font;
        int color = active ? GlassUi.ink() : 0xffa0a0a0;
        int maxW = Math.max(8, width - 26);
        String text = label.getString();
        if (font.width(text) > maxW) {
            text = font.plainSubstrByWidth(text, Math.max(4, maxW - font.width("…"))) + "…";
        }
        int textY = y + (height - 8) / 2;
        gui.text(font, text, x + 9, textY, color, false);
        gui.centeredText(font, "⌄", x + width - 11, textY - 2, color);
    }

    @Inject(method = "extractContents", at = @At("HEAD"), cancellable = true)
    private void liquidglass$extractContents(GuiGraphicsExtractor gui, CallbackInfo ci) {
        if (liquidglass$switchHeld && !MouseState.isLeftDown()) {
            liquidglass$switchHeld = false;
            liquidglass$switchDrag = 0;
        }
        ControlKind kind = liquidglass$kind();
        if (kind == ControlKind.VANILLA) return;

        if (kind == ControlKind.SELECT) {
            extractDefaultSprite(gui);
            liquidglass$drawSelectLabel(gui, getMessage(), getX(), getY(), getWidth(), getHeight(), isActive());
            ci.cancel();
            return;
        }

        if (kind == ControlKind.SWITCH) {
            float alpha = getAlpha() * (isActive() ? 1f : 0.45f);
            boolean checked = liquidglass$isOnValue(value);
            boolean moving = liquidglass$switchHeld && Math.abs(liquidglass$switchDrag) >= 1.5;
            double travel = (liquidglass$isCompactFilterSwitch() ? 12.0 : 14.0) * 47.0 / 60.0;
            double pos = (checked ? 1 : 0) + (moving ? liquidglass$switchDrag / travel : 0);

            if (liquidglass$isStandaloneSwitch()) {
                int switchH = liquidglass$isCompactFilterSwitch()
                    ? Math.min(12, Math.max(10, height - 4))
                    : Math.min(14, Math.max(11, height - 6));
                int switchW = Math.round(switchH * 137f / 60f);
                liquidglass$switchMotion.toggle(
                    gui,
                    getX() + (width - switchW) / 2,
                    getY() + (height - switchH) / 2,
                    switchH,
                    false,
                    liquidglass$switchHeld,
                    Math.clamp(pos, 0, 1),
                    moving,
                    alpha
                );
                if (isFocused() && isActive()) {
                    gui.fill(getX() + 4, getBottom() - 2, getRight() - 4, getBottom() - 1, 0x8876d0ff);
                }
                ci.cancel();
                return;
            }

            Glass.draw(gui, getX(), getY(), getWidth(), getHeight(), false, isHovered() || isFocused() ? 0.95f : 0.78f);
            var font = Minecraft.getInstance().font;
            Component label = displayState == CycleButton.DisplayState.NAME_AND_VALUE && !name.getString().isEmpty()
                ? name : getMessage();
            int switchH = Math.min(14, Math.max(10, height - 6));
            int switchW = Math.round(switchH * 137f / 60f);
            int maxLabelW = Math.max(8, width - switchW - 18);
            String labelText = label.getString();
            if (font.width(labelText) > maxLabelW) {
                labelText = font.plainSubstrByWidth(labelText, Math.max(4, maxLabelW - font.width("…"))) + "…";
            }
            int labelColor = !isActive() ? 0xffa0a0a0
                : GlassUi.light() ? GlassUi.ink()
                : isHighlighted() ? 0xffd2eeff : -1;
            gui.text(font, labelText, getX() + 8, getY() + (height - 8) / 2, labelColor, false);

            liquidglass$switchMotion.toggle(
                gui,
                getRight() - switchW - 6,
                getY() + (height - switchH) / 2,
                switchH,
                false,
                liquidglass$switchHeld,
                Math.clamp(pos, 0, 1),
                moving,
                alpha
            );
            if (isFocused() && isActive()) {
                gui.fill(getX() + 10, getBottom() - 2, getRight() - switchW - 10, getBottom() - 1, 0x8876d0ff);
            }
            ci.cancel();
            return;
        }

        if (kind == ControlKind.TABS) {
            List<T> list = values.getSelectedList();
            int trackW = liquidglass$tabsTrackWidth(list);
            if (trackW <= 0) return;

            List<String> labels = new ArrayList<>(list.size());
            for (T item : list) {
                labels.add(valueStringifier.apply(item).getString());
            }
            int selectedIndex = Math.max(0, list.indexOf(value));
            boolean fullWidth = trackW >= width;
            if (!fullWidth) {
                Glass.draw(gui, getX(), getY(), getWidth(), getHeight(), false, isHovered() || isFocused() ? 0.92f : 0.78f);
                var font = Minecraft.getInstance().font;
                int maxLabelW = Math.max(8, width - trackW - 14);
                String text = name.getString();
                if (font.width(text) > maxLabelW) {
                    text = font.plainSubstrByWidth(text, Math.max(4, maxLabelW - font.width("…"))) + "…";
                }
                int color = !isActive() ? 0xffa0a0a0 : GlassUi.ink();
                gui.text(font, text, getX() + 8, getY() + (height - 8) / 2, color, false);
            }
            int trackX = liquidglass$tabsTrackX(trackW);
            int trackY = fullWidth ? getY() : getY() + 1;
            int trackH = fullWidth ? height : Math.max(16, height - 2);
            liquidglass$tabs.draw(gui, trackX, trackY, trackW, trackH, labels, selectedIndex, isActive(), isFocused());
            ci.cancel();
        }
    }
}
