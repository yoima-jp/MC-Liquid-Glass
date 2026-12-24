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
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSequence;

/**
 * Shared shader primitives and damped springs for the vanilla UI replacement mod.
 * Built on the public API (dev.liquidglass.api.*) and on internal classes of the API module (GlassQuad, GuiAccess, ...).
 * The internals may change without notice, so the UI mod must ship in the same version as the API.
 */
public final class GlassUi {
    private static final ThreadLocal<Font> VANILLA_GLASS_FONT = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> CHECKBOX_EXPLICIT_MAX_WIDTH = new ThreadLocal<>();

    private static final java.util.List<GlassQuad> pendingTextLenses = new java.util.ArrayList<>();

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

    /** Label colour inside a dialog. Vanilla text collectors always draw white text with a shadow. */
    public record DialogText(int rgb, boolean keepColors) {}

    private static final ThreadLocal<DialogText> DIALOG_TEXT = new ThreadLocal<>();

    public static DialogText dialogText() {
        return DIALOG_TEXT.get();
    }

    /**
     * Makes vanilla text collectors draw in the given colour without a shadow. Explicit colours in the text are
     * kept, adjusted by {@link #readable}, unless keepColors is false.
     */
    public static void withDialogText(int rgb, boolean keepColors, Runnable draw) {
        DialogText previous = DIALOG_TEXT.get();
        DIALOG_TEXT.set(new DialogText(rgb & 0xffffff, keepColors));
        try {
            draw.run();
        } finally {
            if (previous != null) DIALOG_TEXT.set(previous);
            else DIALOG_TEXT.remove();
        }
    }

    /** Drops explicit colours so the text takes the colour it is drawn with. */
    public static FormattedCharSequence uncolored(FormattedCharSequence text) {
        return out -> text.accept((index, style, codePoint) ->
            out.accept(index, style.withColor((TextColor) null), codePoint));
    }

    /**
     * Vanilla picks its text colours for a dark background. Keeps their hue but moves them to a brightness that can be
     * read on the current pane. Whites and greys carry no meaning there and fall back to the colour of the label.
     */
    public static FormattedCharSequence readable(FormattedCharSequence text) {
        boolean light = lightPanel();
        return out -> text.accept((index, style, codePoint) -> {
            var color = style.getColor();
            return out.accept(index, color == null ? style : style.withColor(readable(color, light)), codePoint);
        });
    }

    private static TextColor readable(TextColor color, boolean light) {
        int rgb = color.getValue();
        double surface = luminance(light ? 0xe8e8e8 : 0x2c2c2e);
        if (contrast(luminance(rgb), surface) >= 4.5) return color;
        float[] hsv = java.awt.Color.RGBtoHSB(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, null);
        if (hsv[1] < 0.12f || hsv[2] < 0.12f) return null;
        float hue = hsv[0];
        // Darkened yellow turns olive. Amber still reads as a warning.
        if (light && hue > 0.11f && hue < 0.2f) hue = 0.1f;
        float saturation = light ? Math.max(hsv[1], 0.8f) : hsv[1];
        float value = hsv[2];
        for (int i = 0; i < 20 && contrast(luminance(rgb), surface) < 4.5; i++) {
            if (light) value *= 0.93f;
            else if (value < 1) value = Math.min(1, value + 0.08f);
            else saturation *= 0.88f;
            rgb = java.awt.Color.HSBtoRGB(hue, saturation, value) & 0xffffff;
        }
        return TextColor.fromRgb(rgb);
    }

    private static double contrast(double a, double b) {
        return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
    }

    private static double luminance(int rgb) {
        return 0.2126 * linear(rgb >> 16 & 255) + 0.7152 * linear(rgb >> 8 & 255) + 0.0722 * linear(rgb & 255);
    }

    private static double linear(int channel) {
        double c = channel / 255.0;
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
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

    /** Checkbox for a light pane. It does not refract, see CheckboxMixin. */
    public static void plainCheckbox(GuiGraphicsExtractor gui, int x, int y, int size, boolean checked, float opacity) {
        int alpha = Math.round(opacity * 255) << 24;
        roundedBox(gui, x, y, size, alpha | (checked ? 0x0088ff : 0x5b616b));
        if (!checked) {
            roundedBox(gui, x + 1, y + 1, size - 2, alpha | 0xf4f4f6);
            return;
        }
        // Both arms of the tick start at its lower corner.
        gui.pose().pushMatrix();
        gui.pose().translate(x + size * 0.42f, y + size * 0.72f).rotate((float) Math.toRadians(-50));
        pill(gui, -1, -1, Math.round(size * 0.58f), 2, alpha | 0xffffff);
        gui.pose().rotate((float) Math.toRadians(-90));
        pill(gui, -1, -1, Math.round(size * 0.32f), 2, alpha | 0xffffff);
        gui.pose().popMatrix();
    }

    /** The shader has no solid rounded rectangle, only capsules. Two of them and a strip make one for opaque colours. */
    private static void roundedBox(GuiGraphicsExtractor gui, int x, int y, int size, int argb) {
        int cap = size / 2;
        pill(gui, x, y, size, cap, argb);
        pill(gui, x, y + size - cap, size, cap, argb);
        gui.fill(x, y + cap / 2, x + size, y + size - cap / 2, argb);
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

    /** Queues a button text-refraction overlay so all buttons share a single foreground copy per screen. */
    public static void queueTextLens(GlassQuad quad) {
        if (quad != null && pendingTextLenses.size() < 256) {
            pendingTextLenses.add(quad);
        }
    }

    /** Submits all queued button text-refraction overlays in one foreground stratum pass. */
    public static void flushTextLenses(GuiGraphicsExtractor gui) {
        if (pendingTextLenses.isEmpty()) return;
        gui.nextStratum();
        var state = ((GuiAccess) gui).liquidglass$state();
        for (int i = 0; i < pendingTextLenses.size(); i++) {
            state.addGuiElement(pendingTextLenses.get(i));
        }
        pendingTextLenses.clear();
    }

    public static void clearTextLenses() {
        pendingTextLenses.clear();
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
