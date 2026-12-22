package dev.liquidglass.ui.mixin;

import dev.liquidglass.ui.*;

import com.google.common.collect.ImmutableList;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.TabButton;
import net.minecraft.client.gui.components.tabs.MenuTabBar;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces vanilla MenuTabBar (e.g. Create World tabs: Game / World / More) with a cohesive
 * Liquid Glass pill track and dragging refraction lens.
 */
@Mixin(MenuTabBar.class)
abstract class MenuTabBarMixin extends TabNavigationBar {
    @Unique private final GlassTabsController liquidglass$tabs = new GlassTabsController();

    protected MenuTabBarMixin() {
        super(0, 0, 0, 0, null, 0, null, null, null);
    }

    @Unique
    private int[] liquidglass$bounds() {
        ImmutableList<TabButton> buttons = tabButtons;
        if (buttons == null || buttons.size() < 2) return null;
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        for (TabButton btn : buttons) {
            minX = Math.min(minX, btn.getX());
            maxX = Math.max(maxX, btn.getRight());
            minY = Math.min(minY, btn.getY());
            maxY = Math.max(maxY, btn.getBottom());
        }
        if (maxX <= minX || maxY <= minY) return null;
        int h = Math.min(22, Math.max(18, maxY - minY - 2));
        int y = minY + (maxY - minY - h) / 2;
        return new int[]{minX, y, maxX - minX, h};
    }

    @Unique
    private int liquidglass$selectedIndex() {
        for (int i = 0; i < tabButtons.size(); i++) {
            if (tabButtons.get(i).isSelected()) return i;
        }
        return 0;
    }

    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"), cancellable = true)
    private void liquidglass$renderTabBar(GuiGraphicsExtractor gui, CallbackInfo ci) {
        if (!GlassUiConfig.buttonsEnabled()) return;
        int[] b = liquidglass$bounds();
        if (b == null) return;
        List<Component> labels = new ArrayList<>(tabButtons.size());
        for (TabButton btn : tabButtons) {
            labels.add(btn.getMessage());
        }
        int selected = liquidglass$selectedIndex();
        boolean focused = isFocused() || tabButtons.stream().anyMatch(TabButton::isFocused);
        // Draw subtle glass hairline separator below the tab bar.
        int sepY = b[1] + b[3] + 2;
        gui.fill(0, sepY, getWidth(), sepY + 1, GlassUi.dark() ? 0x26ffffff : 0x22ffffff);
        liquidglass$tabs.draw(gui, b[0], b[1], b[2], b[3], labels, selected, isActive(), focused);
        // Keep vanilla hover/tooltip refresh on each TabButton without painting vanilla sprites.
        for (TabButton btn : tabButtons) {
            btn.extractRenderState(gui);
        }
        if (gui.mouseX() >= b[0] && gui.mouseX() < b[0] + b[2] && gui.mouseY() >= b[1] && gui.mouseY() < b[1] + b[3]) {
            handleCursor(gui);
        }
        ci.cancel();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!GlassUiConfig.buttonsEnabled()) return super.mouseClicked(event, doubleClick);
        int[] b = liquidglass$bounds();
        if (b != null && event.isLeftMouse() && isActive()) {
            int selected = liquidglass$selectedIndex();
            if (liquidglass$tabs.beginClick(event, b[0], b[1], b[2], b[3], selected, tabButtons.size())) {
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!GlassUiConfig.buttonsEnabled()) return super.mouseDragged(event, dx, dy);
        int[] b = liquidglass$bounds();
        if (b != null && liquidglass$tabs.isHeld()) {
            return liquidglass$tabs.drag(event, b[0], b[1], b[3]);
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        int[] b = liquidglass$bounds();
        if (b != null && liquidglass$tabs.isHeld()) {
            int selected = liquidglass$selectedIndex();
            return liquidglass$tabs.release(event, b[0], b[1], b[2], b[3], selected, tabButtons.size(), isActive(), next -> {
                if (next >= 0 && next < tabButtons.size() && tabButtons.get(next).isActive()) {
                    selectTab(next, true);
                    tabButtons.get(next).playDownSound(Minecraft.getInstance().getSoundManager());
                }
            });
        }
        return super.mouseReleased(event);
    }
}
