package dev.liquidglass.ui;

import dev.liquidglass.api.Glass;
import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Reusable Liquid Glass segmented-tab controller mirroring GlassTabs physics and refraction lens.
 * Always slides smoothly from the current selection to the clicked/dragged target instead of
 * teleporting the lens onto the pressed tab.
 */
public final class GlassTabsController {
    private final GlassUi.Spring lens = new GlassUi.Spring();
    private final GlassUi.Spring press = new GlassUi.Spring();
    private final GlassUi.Spring light = new GlassUi.Spring();
    private final GlassUi.Spring glow = new GlassUi.Spring();
    private final GlassUi.Spring spread = new GlassUi.Spring();

    private double start, pointer, pointerY, flashLevel;
    private long flashUntil;
    private float hitX, hitY;
    private boolean held, lit, traveling, snap = true, moved;

    public boolean isHeld() {
        return held;
    }

    public void resetLens() {
        snap = true;
        press.place(0);
    }

    public void cancelHold() {
        held = false;
        lit = false;
    }

    public int nearest(double localX, int trackWidth, int count) {
        if (count <= 1 || trackWidth <= 0) return 0;
        return Math.clamp((int) (localX * count / trackWidth), 0, count - 1);
    }

    public boolean beginClick(MouseButtonEvent e, int trackX, int trackY, int trackW, int trackH, int selected, int count) {
        if (count < 2 || e.x() < trackX || e.x() >= trackX + trackW || e.y() < trackY || e.y() >= trackY + trackH) {
            return false;
        }
        held = true;
        start = pointer = e.x() - trackX;
        pointerY = e.y() - (trackY + trackH * 0.5);
        lit = false;
        moved = false;
        return true;
    }

    public boolean drag(MouseButtonEvent e, int trackX, int trackY, int trackH) {
        if (!held) return false;
        pointer = e.x() - trackX;
        pointerY = e.y() - (trackY + trackH * 0.5);
        if (Math.abs(pointer - start) >= 2) moved = true;
        return true;
    }

    public boolean release(MouseButtonEvent e, int trackX, int trackY, int trackW, int trackH,
                    int selected, int count, boolean active, IntConsumer onSelect) {
        if (!held) return false;
        boolean inside = e.x() >= trackX && e.x() < trackX + trackW && e.y() >= trackY && e.y() < trackY + trackH;
        int next = nearest(e.x() - trackX, trackW, count);
        if (active && (moved || inside) && next != selected) {
            onSelect.accept(next);
        }
        held = false;
        return true;
    }

    public void draw(GuiGraphicsExtractor gui, int trackX, int trackY, int trackW, int trackH,
              List<Component> labels, int selected, boolean active, boolean focused) {
        int count = labels.size();
        if (count == 0 || trackW <= 4 || trackH <= 4) return;
        if (held && !MouseState.isLeftDown()) {
            held = false;
            lit = false;
        }
        selected = Math.clamp(selected, 0, count - 1);

        double segW = (trackW - 2.0) / count;
        double target = 1 + (selected + 0.5) * segW;
        long now = System.nanoTime();
        if (snap) {
            lens.place(target);
            snap = false;
        }

        // Follow the pointer smoothly whenever held/dragged; always spring from the current lens
        // position so clicks and drags animate fluidly without teleporting.
        boolean open = held && active;
        double goal = open && moved
            ? Math.clamp(pointer, 1 + segW / 2, trackW - 1 - segW / 2)
            : open ? 1 + (nearest(pointer, trackW, count) + 0.5) * segW : target;

        double center = lens.follow(goal, open && moved ? 36 : 15, open && moved ? 0.96 : 0.76);
        boolean moving = !open && Math.abs(center - target) > 0.06 * Math.max(1, segW - 2);
        if (traveling && !moving && !held) {
            if (glow.position() < 0.08) spread.place(0);
            flashLevel = Math.min(3, glow.position() + 1);
            flashUntil = now + 50_000_000L;
        }
        traveling = moving;

        boolean landing = now < flashUntil;
        double brightness = glow.follow(landing ? flashLevel : 0, landing ? 90 : 11, 1);
        double reach = spread.follow(landing || brightness > 0.004 ? 1 : 0, 10, 1);
        double p = press.follow(open || moving ? 1 : 0, 16, 0.6);

        int pillH = Math.max(12, trackH - 4);
        double lw = Math.max(4, (segW - 2) * (1 + 0.12 * p));
        double lh = pillH * (1 + 0.35 * p);
        if (!held) lit = false;
        if (held && open) {
            hitX = (float) Math.clamp(pointer - center, -lw / 2, lw / 2);
            hitY = (float) Math.clamp(pointerY, -lh / 2, lh / 2);
            lit = true;
        }
        double shine = light.follow(lit ? 1 : 0, 2 * Math.PI / (lit ? 0.24 : 0.42), lit ? 0.8 : 1);

        boolean dark = GlassUi.dark();
        boolean clearMode = Glass.style().mode() == dev.liquidglass.api.GlassStyle.Mode.CLEAR;
        boolean lightTheme = GlassUi.light();
        GlassUi.pill(gui, trackX, trackY, trackW, trackH, dark ? 0x20ffffff : (clearMode && !lightTheme ? 0x20ffffff : 0x16000000));

        boolean flat = p < 0.005 && Math.abs(center - target) < 0.1;
        if (flat) {
            int selectionArgb = dark ? 0xff404040 : clearMode ? (lightTheme ? 0x24000000 : 0x38ffffff) : 0xffffffff;
            GlassUi.pill(gui, trackX + (int) Math.round(center - lw / 2), trackY + 2,
                Math.max(4, (int) Math.round(lw)), pillH, selectionArgb);
        }

        boolean hoveredTrack = gui.mouseX() >= trackX && gui.mouseX() < trackX + trackW
            && gui.mouseY() >= trackY && gui.mouseY() < trackY + trackH;
        int hoveredIndex = hoveredTrack ? nearest(gui.mouseX() - trackX, trackW, count) : -1;

        var font = GlassUi.font();
        float textScale = 14f / 16f;
        int maxTextPx = Math.max(8, (int) Math.floor((segW - 6) / textScale));
        for (int i = 0; i < count; i++) {
            float cx = trackX + 1 + (float) ((i + 0.5) * segW);
            // Preserve each tab label's Style (including custom FontDescription) while adding bold.
            Component styled = labels.get(i).copy().withStyle(s -> s.withBold(true));
            FormattedCharSequence item = Glass.ellipsize(font, styled, maxTextPx);
            int color;
            if (!active) {
                color = 0xff8c8c8c;
            } else if (dark) {
                color = i == selected || hoveredIndex == i ? -1 : 0xffa3a3a3;
            } else if (clearMode) {
                color = lightTheme ? (i == selected || hoveredIndex == i ? 0xff171717 : 0xff5a5a5a)
                    : (i == selected || hoveredIndex == i ? -1 : 0xffcccccc);
            } else if (flat && i == selected) {
                color = 0xff171717;
            } else if (lightTheme) {
                color = i != selected && hoveredIndex == i ? 0xff171717 : 0xff737373;
            } else {
                color = -1;
            }
            var pose = gui.pose();
            pose.pushMatrix();
            pose.translate(cx, trackY + trackH * 0.5f);
            pose.scale(textScale);
            gui.text(font, item, -font.width(item) / 2, -4, color, false);
            pose.popMatrix();
        }

        if (focused && active && flat) {
            int fx = trackX + (int) Math.round(center - lw / 2) + 4;
            int fw = Math.max(4, (int) Math.round(lw) - 8);
            gui.fill(fx, trackY + trackH - 3, fx + fw, trackY + trackH - 2, 0xff76d0ff);
        }

        if (!flat) {
            GlassUi.lens(gui, trackX + center, trackY + trackH * 0.5, lw, lh, p, 1.0,
                (float) Math.max(0, 1 - Math.abs(center - target) / Math.max(1, segW)),
                hitX, hitY, (float) Math.clamp(shine, 0, 1), (float) brightness, (float) reach);
        }
    }
}
