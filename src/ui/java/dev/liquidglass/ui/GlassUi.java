package dev.liquidglass.ui;

import dev.liquidglass.GlassQuad;
import dev.liquidglass.api.Glass;
import dev.liquidglass.api.GlassPopup;
import dev.liquidglass.api.GlassStyle;
import dev.liquidglass.mixin.GuiAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.network.chat.Component;

/**
 * Shared shader primitives and damped springs for the vanilla UI replacement mod.
 * Built solely on top of public API classes (Glass, GlassQuad, GuiAccess) so the API core stays untouched.
 */
public final class GlassUi {
    private static final ThreadLocal<Font> VANILLA_GLASS_FONT = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> CHECKBOX_EXPLICIT_MAX_WIDTH = new ThreadLocal<>();

    private GlassUi() {}

    public static boolean checkboxExplicitMaxWidth() {
        return Boolean.TRUE.equals(CHECKBOX_EXPLICIT_MAX_WIDTH.get());
    }

    public static <T> T withCheckboxExplicitMaxWidth(boolean explicit, java.util.function.Supplier<T> action) {
        Boolean previous = CHECKBOX_EXPLICIT_MAX_WIDTH.get();
        CHECKBOX_EXPLICIT_MAX_WIDTH.set(explicit);
        try {
            return action.get();
        } finally {
            if (previous != null) CHECKBOX_EXPLICIT_MAX_WIDTH.set(previous);
            else CHECKBOX_EXPLICIT_MAX_WIDTH.remove();
        }
    }

    public static Font vanillaGlassTextFont() {
        return VANILLA_GLASS_FONT.get();
    }

    /** Enables Glass.font() inside RenderingTextCollector only for Liquid Glass replaced controls. */
    public static void withVanillaGlassFont(Runnable draw) {
        withVanillaGlassFont(font(), draw);
    }

    /** Routes RenderingTextCollector to the given font only while drawing a Liquid Glass replaced control. */
    public static void withVanillaGlassFont(Font activeFont, Runnable draw) {
        Font previous = VANILLA_GLASS_FONT.get();
        VANILLA_GLASS_FONT.set(activeFont);
        try {
            draw.run();
        } finally {
            if (previous != null) VANILLA_GLASS_FONT.set(previous);
            else VANILLA_GLASS_FONT.remove();
        }
    }

    public static boolean dark() {
        return Glass.dark();
    }

    public static boolean light() {
        GlassStyle.Mode mode = Glass.style().mode();
        if (mode != GlassStyle.Mode.CLEAR) return mode == GlassStyle.Mode.LIGHT;
        return Glass.ink() == 0xff171717;
    }

    public static int ink() {
        return Glass.ink();
    }

    public static int panelInk() {
        return lightPanel() ? 0x171717 : 0xffffff;
    }

    public static boolean lightPanel() {
        var s = Glass.style();
        if (s.mode() == GlassStyle.Mode.DARK) return false;
        if (s.mode() == GlassStyle.Mode.CLEAR && s.clearPanels()) return light();
        return true;
    }

    public static int panelText() {
        return 0xff000000 | panelInk();
    }

    public static int muted(int lightColor) {
        return lightPanel() ? lightColor : 0xffdfdfdf;
    }

    public static int fieldMuted(int lightColor) {
        return light() ? lightColor : 0xffdfdfdf;
    }

    public static void centered(GuiGraphicsExtractor gui, Font font, Component label, int cx, int y, int color) {
        gui.text(font, label, cx - font.width(label) / 2, y, color, false);
    }

    public static void centered(GuiGraphicsExtractor gui, Font font, String label, int cx, int y, int color) {
        gui.text(font, label, cx - font.width(label) / 2, y, color, false);
    }

    public static Font font() {
        return Glass.font();
    }

    public static void searchIcon(GuiGraphicsExtractor gui, int cx, int cy, int color) {
        searchIcon(gui, font(), cx, cy, color);
    }

    public static void searchIcon(GuiGraphicsExtractor gui, Font font, int cx, int cy, int color) {
        gui.text(font, "○", cx - 4, cy - 5, color, false);
        for (int i = 0; i < 3; i++) {
            gui.fill(cx + 1 + i, cy + 1 + i, cx + 2 + i, cy + 2 + i, color);
        }
    }

    public static void pill(GuiGraphicsExtractor gui, int x, int y, int w, int h, int argb) {
        surface(gui, x, y, w, h, -7,
            (argb >>> 24) / 255f,
            (argb >> 16 & 255) / 255f,
            (argb >> 8 & 255) / 255f,
            (argb & 255) / 255f,
            0, 0, 0, 0, 0);
    }

    public static void pane(GuiGraphicsExtractor gui, int x, int y, int w, int h, float alpha, int radius) {
        surface(gui, x, y, w, h, GlassQuad.PANE, alpha, 0, 0, 0, radius, 0, 0, 0, 0);
    }

    public static void card(GuiGraphicsExtractor gui, int x, int y, int w, int h, float alpha, int radius) {
        surface(gui, x, y, w, h, GlassQuad.PANE, alpha, 0, 0, 1, radius, 0, 0, 0, 0);
    }

    public static void panel(GuiGraphicsExtractor gui, double cx, double cy, double hw, double hh, double radius, double frost) {
        int pw = Math.max(1, (int) Math.round(hw * 2));
        int ph = Math.max(1, (int) Math.round(hh * 2));
        var pose = gui.pose();
        pose.pushMatrix();
        pose.translate((float) (cx - hw), (float) (cy - hh)).scale((float) (hw * 2 / pw), (float) (hh * 2 / ph));
        gui.nextStratum();
        surface(gui, 0, 0, pw, ph, GlassQuad.PANEL, 1, 0, (float) (1 - frost), 0, (float) radius, 0, 0, 0, 0);
        pose.popMatrix();
    }

    public static void lens(GuiGraphicsExtractor gui, double cx, double cy, double width, double height,
                     double open, double bud, float highlight,
                     float hitX, float hitY, float light, float glow, float spread) {
        gui.nextStratum();
        int w = Math.max(1, (int) Math.round(width));
        int h = Math.max(1, (int) Math.round(height));
        int x = (int) Math.floor(cx - width / 2);
        int y = (int) Math.floor(cy - height / 2);
        var pose = gui.pose();
        pose.pushMatrix();
        pose.translate((float) (cx - width / 2), (float) (cy - height / 2));
        pose.scale((float) (width / w), (float) (height / h));
        pose.translate(-x, -y);
        surface(gui, x, y, w, h, GlassQuad.TAB_LENS, 1, (float) open, (float) bud, highlight, hitX, hitY, light, glow, spread);
        pose.popMatrix();
    }

    public static void soften(GuiGraphicsExtractor gui, int x, int y, int w, int h, double sigma, double radius) {
        if (sigma < 0.25 && radius <= 0) return;
        gui.nextStratum();
        surface(gui, x, y, w, h, GlassQuad.SOFTEN, 1, 0, 0, 0, (float) sigma, (float) radius, 0, 0, 0);
        gui.nextStratum();
    }

    public static boolean isAnchoredByActivePopup(AbstractWidget widget) {
        var screen = Minecraft.getInstance().gui.screen();
        return screen instanceof GlassPopup && PopupAnchorTracker.isAnchor(screen, widget);
    }

    private static void surface(GuiGraphicsExtractor gui, int x, int y, int width, int height, float mode,
                                float alpha, float a, float b, float c, float shapeX, float shapeY,
                                float light, float glow, float spread) {
        if (width <= 0 || height <= 0 || alpha <= 0) return;
        var access = (GuiAccess) gui;
        var params = access.liquidglass$poseAndClip(alpha);
        var rect = new ScreenRectangle(x, y, width, height);
        var bounds = rect.transformMaxBounds(params.pose());
        if (params.scissor() != null) bounds = bounds.intersection(params.scissor());
        if (bounds == null) return;
        access.liquidglass$state().addGuiElement(new GlassQuad(
            rect, params.pose(), params.scissor(), bounds,
            gui.mouseX() - x - width / 2, gui.mouseY() - y - height / 2,
            mode, mode == GlassQuad.TAB_LENS ? (light() ? (Glass.lightBackground() ? 1 : 2) : 0) : 0, a,
            0, 0, 1, 1, b, c, shapeX, shapeY, light, glow, spread, 1,
            Math.min(alpha, 1), Glass.style()
        ));
    }

    public static double smooth(double a, double b, double x) {
        double t = Math.clamp((x - a) / (b - a), 0, 1);
        return t * t * (3 - 2 * t);
    }

    public static double easeOut(double progress) {
        return bezier(progress, 0, 0, 0.58, 1);
    }

    public static double bezier(double time, double x1, double y1, double x2, double y2) {
        if (time <= 0 || time >= 1) return Math.clamp(time, 0, 1);
        double lo = 0, hi = 1;
        for (int i = 0; i < 12; i++) {
            double t = (lo + hi) / 2, u = 1 - t;
            if (3 * t * u * (x1 * u + x2 * t) + t * t * t < time) lo = t; else hi = t;
        }
        double u = 1 - lo;
        return 3 * lo * u * (y1 * u + y2 * lo) + lo * lo * lo;
    }

    public record Axis(double mid, double half) {}

    /** Matches GlassPopup's menu axis interpolation where leading edge and size spring independently. */
    public static Axis axis(double c0, double h0, double c1, double h1, double e, double s) {
        double dh = h1 - h0;
        double weight = Math.clamp(Math.abs(c1 - c0) / Math.max(Math.abs(dh), 1), 0, 1);
        double q = e + (s - e) * weight;
        return new Axis(
            c0 + (c1 - c0) * e + weight * Math.signum(c1 - c0) * dh * (e - q),
            Math.max(h0 + dh * q, 0.5)
        );
    }

    /** Closed-form damped spring mirroring GlassLens. */
    public static final class Spring {
        private double x, velocity;
        private long last;

        public void place(double value) {
            x = value;
            velocity = 0;
            last = System.nanoTime();
        }

        public void kick(double delta) {
            velocity += delta;
        }

        public double position() {
            return x;
        }

        public double speed() {
            return velocity;
        }

        public double follow(double target, double omega, double zeta) {
            long now = System.nanoTime();
            if (last == 0) x = target;
            double t = Math.min((now - last) * 1e-9, 1.0 / 30);
            last = now;
            double d = x - target;
            if (zeta > 0.9995) {
                double b = velocity + omega * d, e = Math.exp(-omega * t);
                x = target + (d + b * t) * e;
                velocity = (velocity - omega * b * t) * e;
            } else {
                double wd = omega * Math.sqrt(1 - zeta * zeta), k = omega * zeta;
                double b = (velocity + k * d) / wd;
                double c = Math.cos(wd * t), s = Math.sin(wd * t), decay = Math.exp(-k * t);
                x = target + decay * (d * c + b * s);
                velocity = decay * wd * (b * c - d * s) - k * (x - target);
            }
            double scale = Math.max(1, Math.abs(target));
            if (Math.abs(x - target) < 0.0005 * scale && Math.abs(velocity) < 0.005 * scale) {
                x = target;
                velocity = 0;
            }
            return x;
        }
    }
}
