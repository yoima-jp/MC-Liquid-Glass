package dev.liquidglass.api;

import dev.liquidglass.GlassQuad;
import dev.liquidglass.mixin.FontAccess;
import dev.liquidglass.mixin.GuiAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.font.glyphs.EffectGlyph;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;

/** Stateless backgrounds. Use button() for surfaces that should merge with neighbouring buttons. */
public final class Glass {
    private Glass() {}

    /** Opt in to dark labels on a light backdrop without changing the vanilla UI. */
    public interface LightBackground {}

    /** A screen may override the global style, including for its popup children. */
    public interface Styled {
        GlassStyle glassStyle();
    }

    /** A screen may override the font used by Liquid Glass widgets, including its popup children. */
    public interface Fonted {
        Font glassFont();
    }

    private static volatile GlassStyle defaults = GlassStyle.CLEAR;
    private static final ThreadLocal<GlassStyle> local = new ThreadLocal<>();
    private static volatile Font defaultFont;
    // Present Optional = explicit font override; empty Optional = explicitly no custom font (used for parent screens under popups).
    private static final ThreadLocal<java.util.Optional<Font>> localFont = new ThreadLocal<>();
    private static final java.util.List<GlassQuad> pendingTextLenses = new java.util.ArrayList<>();

    public static GlassStyle defaultStyle() { return defaults; }

    public static void setDefaultStyle(GlassStyle style) {
        defaults = java.util.Objects.requireNonNull(style);
    }

    public static GlassStyle style() {
        GlassStyle custom = local.get();
        if (custom!=null) return custom;
        var screen = Minecraft.getInstance().gui.screen();
        return screen instanceof Styled s ? s.glassStyle() : defaults;
    }

    /** Only affects draw calls made inside this block, even if rendering is deferred. */
    public static void withStyle(GlassStyle style,Runnable draw) {
        GlassStyle previous=local.get();
        local.set(java.util.Objects.requireNonNull(style));
        try {
            draw.run();
        } finally {
            if (previous==null) local.remove();
            else local.set(previous);
        }
    }

    public static Font defaultFont() {
        Font f = defaultFont;
        return f!=null ? f : Minecraft.getInstance().font;
    }

    static Font customDefaultFont() { return defaultFont; }

    /** Sets the default font for Liquid Glass components. Pass null to restore the Minecraft font. */
    public static void setDefaultFont(Font font) {
        defaultFont = font;
    }

    public static Font font() {
        var custom = localFont.get();
        if (custom!=null) return custom.orElse(Minecraft.getInstance().font);
        var mc = Minecraft.getInstance();
        var screen = mc.gui.screen();
        if (screen instanceof Fonted f) {
            Font screenFont = f.glassFont();
            if (screenFont!=null) return screenFont;
        }
        Font global = defaultFont;
        return global!=null ? global : mc.font;
    }

    /** Returns true when a custom font is active via withFont(), Screen Glass.Fonted, or setDefaultFont(). */
    public static boolean hasCustomFont() {
        var custom = localFont.get();
        if (custom!=null) return custom.isPresent();
        var screen = Minecraft.getInstance().gui.screen();
        if (screen instanceof Fonted f && f.glassFont()!=null) return true;
        return defaultFont!=null;
    }

    /** Temporarily overrides the active Liquid Glass font for calls made inside this block. */
    public static void withFont(Font font, Runnable draw) {
        withOptionalFont(java.util.Optional.of(java.util.Objects.requireNonNull(font)), draw);
    }

    /** Runs a block using a parent screen's own custom font (or explicitly none), preventing popup font leakage. */
    static void withScreenFont(net.minecraft.client.gui.screens.Screen screen, Runnable draw) {
        Font f = screen instanceof Fonted fonted && fonted.glassFont()!=null ? fonted.glassFont() : defaultFont;
        withOptionalFont(java.util.Optional.ofNullable(f), draw);
    }

    private static void withOptionalFont(java.util.Optional<Font> scope, Runnable draw) {
        var previous = localFont.get();
        localFont.set(scope);
        try {
            draw.run();
        } finally {
            if (previous==null) localFont.remove();
            else localFont.set(previous);
        }
    }

    /** Creates a Font backed by a resource-pack font definition (assets/&lt;ns&gt;/font/&lt;path&gt;.json). */
    public static Font resourceFont(Identifier id) {
        return resourceFont(new FontDescription.Resource(java.util.Objects.requireNonNull(id)));
    }

    /**
     * Creates a Font that redirects unstyled or {@code minecraft:default} text to the given FontDescription.
     * Explicit non-default font descriptions in a Component's Style are preserved.
     */
    public static Font resourceFont(FontDescription description) {
        java.util.Objects.requireNonNull(description);
        // Resolve the live client font provider on demand so resource-pack reloads remain effective.
        return new Font(new Font.Provider() {
            @Override public GlyphSource glyphs(FontDescription requested) {
                var provider = ((FontAccess) Minecraft.getInstance().font).liquidglass$provider();
                return provider.glyphs(FontDescription.DEFAULT.equals(requested) ? description : requested);
            }

            @Override public EffectGlyph effect() {
                return ((FontAccess) Minecraft.getInstance().font).liquidglass$provider().effect();
            }
        });
    }

    public static boolean dark() { return style().mode()==GlassStyle.Mode.DARK; }

    public static boolean lightBackground() {
        var screen = Minecraft.getInstance().gui.screen();
        return screen instanceof LightBackground || screen instanceof GlassPopup p && p.lightBackground();
    }

    static boolean light() {
        var mode=style().mode();
        if (mode!=GlassStyle.Mode.CLEAR) return mode==GlassStyle.Mode.LIGHT;
        return lightBackground();
    }

    static boolean lightPanel() {
        var s = style();
        if (s.mode() == GlassStyle.Mode.DARK) return false;
        if (s.mode() == GlassStyle.Mode.CLEAR && s.clearPanels()) return light();
        return true;
    }

    public static int ink() { return light()?0xff171717:-1; }
    static int panelInk() { return lightPanel() ? 0x171717 : 0xffffff; }
    static int panelText() { return 0xff000000|panelInk(); }
    static int muted(int lightColor) { return lightPanel() ? lightColor : 0xffdfdfdf; }
    static int fieldMuted(int lightColor) { return light() ? lightColor : 0xffdfdfdf; }

    static void centered(GuiGraphicsExtractor gui,net.minecraft.client.gui.Font font,
                         net.minecraft.network.chat.Component label,int cx,int y,int color) {
        gui.text(font,label,cx-font.width(label)/2,y,color,false);
    }
    static void centered(GuiGraphicsExtractor gui,net.minecraft.client.gui.Font font,String label,int cx,int y,int color) {
        gui.text(font,label,cx-font.width(label)/2,y,color,false);
    }

    record StyledGlyph(net.minecraft.util.FormattedCharSequence sequence, float advance) {}

    /**
     * Splits a Component into per-codepoint sequences with exact fractional advances.
     * Preserves each glyph's resolved font and text decorations; text color is cleared so callers can apply animated alpha/tint.
     */
    static java.util.List<StyledGlyph> glyphs(net.minecraft.network.chat.Component component, Font font) {
        var result = new java.util.ArrayList<StyledGlyph>();
        var splitter = font.getSplitter();
        component.getVisualOrderText().accept((index, style, codePoint) -> {
            var clean = style.withColor((net.minecraft.network.chat.TextColor) null);
            var seq = net.minecraft.util.FormattedCharSequence.forward(Character.toString(codePoint), clean);
            result.add(new StyledGlyph(seq, splitter.stringWidth(seq)));
            return true;
        });
        return result;
    }

    /** Truncates a Component to fit within maxWidth (after visual/shaping order) while preserving its Style (including custom font). */
    public static net.minecraft.util.FormattedCharSequence ellipsize(Font font, net.minecraft.network.chat.Component component, int maxWidth) {
        if (maxWidth <= 0) return net.minecraft.util.FormattedCharSequence.EMPTY;
        var full = component.getVisualOrderText();
        if (font.width(full) <= maxWidth) return full;
        var ellipsis = net.minecraft.network.chat.Component.literal("…").withStyle(component.getStyle());
        int ellipsisWidth = font.width(ellipsis);
        boolean withEllipsis = ellipsisWidth <= maxWidth;
        int budget = withEllipsis ? maxWidth - ellipsisWidth : maxWidth;
        var head = font.substrByWidth(component, budget);
        var candidate = withEllipsis
            ? net.minecraft.locale.Language.getInstance().getVisualOrder(net.minecraft.network.chat.FormattedText.composite(head, ellipsis))
            : net.minecraft.locale.Language.getInstance().getVisualOrder(head);
        // Shaping (e.g. Arabic contextual forms) can widen visual output beyond the logical-order estimate; trim until it fits.
        while (font.width(candidate) > maxWidth && budget > 0) {
            budget--;
            var shorter = font.substrByWidth(component, budget);
            candidate = withEllipsis
                ? net.minecraft.locale.Language.getInstance().getVisualOrder(net.minecraft.network.chat.FormattedText.composite(shorter, ellipsis))
                : net.minecraft.locale.Language.getInstance().getVisualOrder(shorter);
        }
        if (font.width(candidate) > maxWidth) {
            return withEllipsis ? ellipsis.getVisualOrderText() : net.minecraft.util.FormattedCharSequence.EMPTY;
        }
        return candidate;
    }

    public static void layer(GuiGraphicsExtractor gui, int x, int y, int width, int height) {
        draw(gui, x, y, width, height, false, 1);
    }

    public static void button(GuiGraphicsExtractor gui, int x, int y, int width, int height) {
        draw(gui, x, y, width, height, true, 1);
    }

    /** Draws a standalone glass capsule with fully rounded ends, capturing content drawn before it. */
    public static void capsule(GuiGraphicsExtractor gui, int x, int y, int width, int height) {
        capsule(gui,x,y,width,height,1);
    }

    public static void capsule(GuiGraphicsExtractor gui, int x, int y, int width, int height, float alpha) {
        gui.nextStratum();
        surface(gui,x,y,width,height,GlassQuad.CAPSULE,alpha,0,0,0,0,0);
    }

    public static void draw(GuiGraphicsExtractor gui, int x, int y, int width, int height, boolean merge, float alpha) {
        surface(gui,x,y,width,height,merge?-1:GlassQuad.LAYER,alpha,0,0,0,0,0);
    }

    static void pill(GuiGraphicsExtractor gui,int x,int y,int w,int h,int argb) {
        surface(gui,x,y,w,h,-7,(argb>>>24)/255f,(argb>>16&255)/255f,(argb>>8&255)/255f,(argb&255)/255f,0,0);
    }

    static void accordionCard(GuiGraphicsExtractor gui,int x,float y,float width,float height,float opacity) {
        int w=Math.round(width), h=Math.round(height);
        var pose=gui.pose();
        pose.pushMatrix();
        pose.translate(x,y).scale(width/w,height/h);
        surface(gui,0,0,w,h,GlassQuad.ACCORDION,opacity,0,0,0,width/2,height/2);
        pose.popMatrix();
    }

    static void accordionPlus(GuiGraphicsExtractor gui,float opacity) {
        surface(gui,6,-7,14,14,-19,opacity,0,0,0,0,0);
    }

    static void pane(GuiGraphicsExtractor gui,int x,int y,int w,int h,float alpha,int radius) {
        surface(gui,x,y,w,h,GlassQuad.PANE,alpha,0,0,0,radius,0);
    }

    static void card(GuiGraphicsExtractor gui,int x,int y,int w,int h,float alpha,int radius) {
        surface(gui,x,y,w,h,GlassQuad.PANE,alpha,0,0,1,radius,0);
    }

    static void panel(GuiGraphicsExtractor gui,int width,int height,float radius,float frost) {
        panel(gui,width,height,radius,frost,1,true);
    }

    static void panel(GuiGraphicsExtractor gui,int width,int height,float radius,float frost,float alpha,boolean nextStratum) {
        if (nextStratum) gui.nextStratum();
        surface(gui,0,0,width,height,GlassQuad.PANEL,alpha,0,1-frost,0,radius,0);
    }

    static void lens(GuiGraphicsExtractor gui,double cx,double cy,double width,double height,double open,double bud,float highlight,
                     float hitX,float hitY,float light,float glow,float spread) {
        gui.nextStratum();
        centeredSurface(gui,cx,cy,width,height,GlassQuad.TAB_LENS,1,(float)open,(float)bud,highlight,
            hitX,hitY,light,glow,spread);
    }

    static void capsule(GuiGraphicsExtractor gui,double cx,double cy,double width,double height,float press,
                        float hitX,float hitY,float light,float glow,float spread,float alpha) {
        gui.nextStratum();
        centeredSurface(gui,cx,cy,width,height,GlassQuad.CAPSULE,alpha,press,0,0,hitX,hitY,light,glow,spread);
    }

    static void tabBarLens(GuiGraphicsExtractor gui,double cx,double cy,double width,double height,double open,
                           float hitX,float hitY,float light,float glow,float spread,float alpha) {
        gui.nextStratum();
        centeredSurface(gui,cx,cy,width,height,GlassQuad.TAB_BAR_LENS,alpha,(float)open,0,0,hitX,hitY,light,glow,spread);
    }

    private static void centeredSurface(GuiGraphicsExtractor gui,double cx,double cy,double width,double height,float mode,
                                        float alpha,float a,float b,float c,float hitX,float hitY,float light,float glow,float spread) {
        if (width<=0 || height<=0 || alpha<=0) return;
        // ScreenRectangle has integer bounds. Preserve the subpixel centre and size in the pose.
        int w = Math.max(1,(int)Math.round(width)), h = Math.max(1,(int)Math.round(height));
        int x = (int)Math.floor(cx-width/2), y = (int)Math.floor(cy-height/2);
        var pose = gui.pose();
        pose.pushMatrix();
        pose.translate((float)(cx-width/2),(float)(cy-height/2));
        pose.scale((float)(width/w),(float)(height/h));
        pose.translate(-x,-y);
        surface(gui,x,y,w,h,mode,alpha,a,b,c,hitX,hitY,light,glow,spread);
        pose.popMatrix();
    }

    /** Draw after the affected widgets, before the notification. Time is measured from the start of the pull. */
    public static void gather(GuiGraphicsExtractor gui,int centerX,int centerY,double elapsedMillis) {
        if (elapsedMillis<0 || elapsedMillis>=1460) return;
        gui.nextStratum();
        surface(gui,centerX-242,centerY-242,484,484,GlassQuad.GATHER,1,0,0,0,(float)elapsedMillis,0);
        gui.nextStratum();
    }

    public static void droplet(GuiGraphicsExtractor gui,int x,int y,int width,int height,double separation) {
        surface(gui,x,y,width,height,GlassQuad.FIELD-(float)Math.clamp(separation,0,1.06),1,0,0,0,0,0);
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

    static void badge(GuiGraphicsExtractor gui,int x,int y,int width,int height,float hitX,float hitY,float light) {
        gui.nextStratum();
        surface(gui,x,y,width,height,GlassQuad.BADGE,1,0,0,0,hitX,hitY,light,0,0);
    }

    static void popup(GuiGraphicsExtractor gui,net.minecraft.client.gui.components.AbstractWidget anchor,
                      double cx,double cy,double hw,double hh,double radius,double recoil,double bridge,double progress) {
        gui.nextStratum();
        var access=(GuiAccess)gui;
        var params=access.liquidglass$poseAndClip(1);
        var rect=anchor.getRectangle();
        var bounds=rect.transformMaxBounds(params.pose());
        float dx=(float)(cx-rect.left()-rect.width()*0.5);
        float dy=(float)(cy-rect.top()-rect.height()*0.5);
        access.liquidglass$state().addGuiElement(new GlassQuad(rect,params.pose(),params.scissor(),bounds,
            -32768,0,GlassQuad.POPUP,0,(float)bridge,0,0,1,(float)hh,
            (float)recoil,(float)(radius/16),dx,dy,0,0,(float)progress,(float)hw,1,style()));
    }

    static void actionIcon(GuiGraphicsExtractor gui,int x,int y,int kind,double phase,double alpha) {
        surface(gui,x-4,y-4,8,8,-13,(float)alpha,kind*0.5f,(float)phase,light()?0:1,0,0);
    }

    static void soften(GuiGraphicsExtractor gui,int x,int y,int w,int h,double sigma) {
        soften(gui,x,y,w,h,sigma,0);
    }

    static void softenLabel(GuiGraphicsExtractor gui,int x,int y,int width,double sigma) {
        if (sigma<0.25) return;
        gui.nextStratum();
        // Keep a feathered margin around the glyphs, separate from panel clipping.
        surface(gui,x-8,y-8,width+16,24,GlassQuad.SOFTEN,1,1,0,0,(float)sigma,0);
        gui.nextStratum();
    }

    static void soften(GuiGraphicsExtractor gui,int x,int y,int w,int h,double sigma,double radius) {
        if (sigma<0.25 && radius<=0) return;
        gui.nextStratum();
        surface(gui,x,y,w,h,GlassQuad.SOFTEN,1,0,0,0,(float)sigma,(float)radius);
        gui.nextStratum();
    }

    static void confirmThumb(GuiGraphicsExtractor gui,int x,int y,int w,int h,double open,double morph,
                             float hitX,float hitY,float shine) {
        gui.nextStratum();
        surface(gui,x,y,w,h,GlassQuad.CONFIRM,1,(float)open,1,(float)morph,hitX,hitY,shine,0,0);
    }

    static void liquidFill(GuiGraphicsExtractor gui,int x,int y,int w,double head,double tail,double lift,double alpha) {
        // The bed rises around the thumb, while the blue fill follows 80% of its height.
        surface(gui,x,y,w,20,-20,light()?0.06f:0.10f,light()?0:1,0,0,(float)head,(float)lift);
        surface(gui,x,y,w,20,-8,(float)alpha,(float)(0.8*lift),0,0,(float)head,(float)tail);
    }

    private static void surface(GuiGraphicsExtractor gui,int x,int y,int width,int height,float mode,
                                float alpha,float a,float b,float c,float shapeX,float shapeY) {
        surface(gui,x,y,width,height,mode,alpha,a,b,c,shapeX,shapeY,0,0,0);
    }

    private static void surface(GuiGraphicsExtractor gui,int x,int y,int width,int height,float mode,
                                float alpha,float a,float b,float c,float shapeX,float shapeY,
                                float light,float glow,float spread) {
        if (width <= 0 || height <= 0 || alpha <= 0) return;
        var access = (GuiAccess) gui;
        var params = access.liquidglass$poseAndClip(alpha);
        var rect = new ScreenRectangle(x, y, width, height);
        var bounds = rect.transformMaxBounds(params.pose());
        if (params.scissor() != null) bounds = bounds.intersection(params.scissor());
        if (bounds == null) return;
        access.liquidglass$state().addGuiElement(new GlassQuad(rect, params.pose(), params.scissor(), bounds,
            gui.mouseX()-x-width/2, gui.mouseY()-y-height/2, mode, mode==GlassQuad.TAB_LENS ? (light() ? (lightBackground()?1:2) : 0) : 0, a,
            0, 0, 1, 1, b, c, shapeX, shapeY, light, glow, spread, 1, Math.min(alpha,1),style()));
    }
}
