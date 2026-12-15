package dev.liquidglass.ui;

import java.lang.ref.WeakReference;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;

/**
 * Renders the spring-animated Liquid Glass suggestion dropdown for the currently focused search
 * EditBox on top of the active screen and intercepts pointer clicks inside the dropdown.
 */
public final class SearchDropdownOverlay {
    private static final int ROW_H = 18;
    private static final int PAD = 4;

    private static WeakReference<EditBox> activeBox;
    private static List<String> activeMatches = List.of();
    private static String activeCategory = "";
    private static int activeHighlight;
    private static final GlassUi.Spring heightSpring = new GlassUi.Spring();
    private static int boxX, boxY, boxW, boxH;
    private static int dropX, dropY, dropW, dropH;
    private static int lastMouseX = Integer.MIN_VALUE, lastMouseY = Integer.MIN_VALUE;
    private static boolean drawnThisFrame;

    private SearchDropdownOverlay() {}

    public static void update(EditBox box, List<String> matches, String category, int highlight) {
        EditBox prev = activeBox == null ? null : activeBox.get();
        if (prev != box) {
            heightSpring.place(0);
        }
        activeBox = new WeakReference<>(box);
        activeMatches = matches;
        activeCategory = category;
        activeHighlight = Math.clamp(highlight, 0, Math.max(0, matches.size() - 1));
        boxX = box.getX();
        boxY = box.getY();
        boxW = box.getWidth();
        boxH = box.getHeight();
        drawnThisFrame = true;
    }

    public static void clearIf(EditBox box) {
        if (activeBox != null && activeBox.get() == box) {
            activeMatches = List.of();
        }
    }

    public static void render(GuiGraphicsExtractor gui, int screenHeight) {
        EditBox box = activeBox == null ? null : activeBox.get();
        boolean open = drawnThisFrame && box != null && box.isFocused() && box.isVisible() && !activeMatches.isEmpty();
        drawnThisFrame = false;

        int targetH = open ? Math.min(activeMatches.size(), 5) * ROW_H + PAD * 2 : 0;
        boolean grow = targetH > heightSpring.position();
        double mass = grow ? 7 : 4, k = grow ? 586 : 307;
        int visibleH = (int) Math.round(heightSpring.follow(targetH, Math.sqrt(k / mass), 132 / (2 * Math.sqrt(k * mass))));
        if (visibleH < 3) {
            dropH = 0;
            return;
        }

        dropW = Math.max(boxW, 132);
        dropX = Math.clamp(boxX, 4, Math.max(4, gui.guiWidth() - dropW - 4));
        int belowY = boxY + boxH + 3;
        dropY = (belowY + visibleH <= screenHeight - 4) ? belowY : Math.max(4, boxY - visibleH - 3);
        dropH = visibleH;

        gui.nextStratum();
        GlassUi.pane(gui, dropX, dropY, dropW, dropH, 0.96f, 10);
        gui.enableScissor(dropX, dropY, dropX + dropW, dropY + dropH);

        var font = Minecraft.getInstance().font;
        int mx = gui.mouseX(), my = gui.mouseY();
        boolean mouseMoved = mx != lastMouseX || my != lastMouseY;
        lastMouseX = mx;
        lastMouseY = my;
        int count = Math.min(activeMatches.size(), 5);
        for (int i = 0; i < count; i++) {
            int ry = dropY + PAD + i * ROW_H;
            boolean hovered = mx >= dropX + 3 && mx < dropX + dropW - 3 && my >= ry && my < ry + ROW_H;
            if (hovered && mouseMoved) {
                activeHighlight = i;
                if (box instanceof SearchBoxHook hook) hook.liquidglass$setHighlight(i);
            }
            if (i == activeHighlight) {
                GlassUi.pill(gui, dropX + 3, ry, dropW - 6, ROW_H,
                    GlassUi.dark() ? 0x26ffffff : 0x1c000000);
            }
            String text = activeMatches.get(i);
            int catW = activeCategory.isEmpty() ? 0 : font.width(activeCategory) + 8;
            int maxTextW = Math.max(24, dropW - 26 - catW);
            if (font.width(text) > maxTextW) {
                text = font.plainSubstrByWidth(text, Math.max(8, maxTextW - font.width("…"))) + "…";
            }
            gui.text(font, "◆", dropX + 8, ry + 5, GlassUi.panelText(), false);
            gui.text(font, text, dropX + 20, ry + 5, GlassUi.panelText(), false);
            if (!activeCategory.isEmpty() && dropW - 8 - font.width(activeCategory) > dropX + 24 + font.width(text) - dropX) {
                gui.text(font, activeCategory, dropX + dropW - 8 - font.width(activeCategory), ry + 5,
                    GlassUi.muted(0xff787878), false);
            }
        }
        gui.disableScissor();
    }

    public static boolean handleClick(MouseButtonEvent event) {
        if (dropH < 4 || activeMatches.isEmpty() || activeBox == null) return false;
        EditBox box = activeBox.get();
        if (box == null || !box.isFocused() || !box.isVisible()) return false;
        double mx = event.x(), my = event.y();
        if (mx < dropX || mx >= dropX + dropW || my < dropY || my >= dropY + dropH) return false;
        if (!event.isLeftMouse()) return true;
        double relY = my - dropY - PAD;
        if (relY < 0) return true;
        int idx = (int) (relY / ROW_H);
        int count = Math.min(activeMatches.size(), 5);
        if (idx >= 0 && idx < count) {
            String picked = activeMatches.get(idx);
            if (box instanceof SearchBoxHook hook) {
                hook.liquidglass$acceptSuggestion(picked);
            } else {
                box.setValue(picked);
            }
            activeMatches = List.of();
            return true;
        }
        return true;
    }
}
