package dev.liquidglass.api;

import dev.liquidglass.GlassQuad;
import dev.liquidglass.mixin.GuiAccess;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;

/** Stateless backgrounds. Use button() for surfaces that should merge with neighbouring buttons. */
public final class Glass {
    private Glass() {}

    /** Opt in to dark labels on a light backdrop without changing the vanilla UI. */
    public interface LightBackground {}

    /** A screen may override the global style, including for its popup children. */
    public interface Styled {
        GlassStyle glassStyle();
    }

    private static volatile GlassStyle defaults = GlassStyle.CLEAR;
    private static final ThreadLocal<GlassStyle> local = new ThreadLocal<>();
    private static final java.util.List<GlassQuad> pendingTextLenses = new java.util.ArrayList<>();

    public static GlassStyle defaultStyle() { return defaults; }

    public static void setDefaultStyle(GlassStyle style) {
        defaults = java.util.Objects.requireNonNull(style);
    }

    public static GlassStyle style() {
        GlassStyle custom = local.get();
        if (custom!=null) return custom;
        var screen = net.minecraft.client.Minecraft.getInstance().gui.screen();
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

    public static boolean dark() { return style().mode()==GlassStyle.Mode.DARK; }

    static boolean light() {
        var mode=style().mode();
        if (mode!=GlassStyle.Mode.CLEAR) return mode==GlassStyle.Mode.LIGHT;
        var screen = net.minecraft.client.Minecraft.getInstance().gui.screen();
        return screen instanceof LightBackground || screen instanceof GlassPopup p && p.lightBackground();
    }

    public static int ink() { return light()?0xff171717:-1; }
    static int panelInk() { return dark()?0xffffff:0x171717; }
    static int panelText() { return 0xff000000|panelInk(); }
    static int muted(int lightColor) { return dark()?0xffdfdfdf:lightColor; }

    static void centered(GuiGraphicsExtractor gui,net.minecraft.client.gui.Font font,
                         net.minecraft.network.chat.Component label,int cx,int y,int color) {
        gui.text(font,label,cx-font.width(label)/2,y,color,false);
    }
    static void centered(GuiGraphicsExtractor gui,net.minecraft.client.gui.Font font,String label,int cx,int y,int color) {
        gui.text(font,label,cx-font.width(label)/2,y,color,false);
    }

    public static void layer(GuiGraphicsExtractor gui, int x, int y, int width, int height) {
        draw(gui, x, y, width, height, false, 1);
    }

    public static void button(GuiGraphicsExtractor gui, int x, int y, int width, int height) {
        draw(gui, x, y, width, height, true, 1);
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
        gui.nextStratum();
        surface(gui,0,0,width,height,GlassQuad.PANEL,1,0,1-frost,0,radius,0);
    }

    static void lens(GuiGraphicsExtractor gui,double cx,double cy,double width,double height,double open,double bud,float highlight,
                     float hitX,float hitY,float light,float glow,float spread) {
        gui.nextStratum();
        // ScreenRectangle has integer bounds. Preserve the subpixel centre and size in the pose.
        int w = Math.max(1,(int)Math.round(width)), h = Math.max(1,(int)Math.round(height));
        int x = (int)Math.floor(cx-width/2), y = (int)Math.floor(cy-height/2);
        var pose = gui.pose();
        pose.pushMatrix();
        pose.translate((float)(cx-width/2),(float)(cy-height/2));
        pose.scale((float)(width/w),(float)(height/h));
        pose.translate(-x,-y);
        surface(gui,x,y,w,h,GlassQuad.TAB_LENS,1,(float)open,(float)bud,highlight,hitX,hitY,light,glow,spread);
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
            gui.mouseX()-x-width/2, gui.mouseY()-y-height/2, mode, mode==GlassQuad.TAB_LENS && light()?1:0, a,
            0, 0, 1, 1, b, c, shapeX, shapeY, light, glow, spread, 1, Math.min(alpha,1),style()));
    }
}
