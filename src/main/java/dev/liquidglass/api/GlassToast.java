package dev.liquidglass.api;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

public final class GlassToast implements Glass.Fonted {
    private Component message;
    private long start;
    private Font customFont;

    public Font font() { return customFont!=null ? customFont : Glass.font(); }
    public GlassToast withFont(Font font) { setFont(font); return this; }
    /** Sets a custom font for this toast. Pass null to follow Glass.font(). */
    public void setFont(Font font) { customFont = font; }
    @Override public Font glassFont() { return customFont; }
    public void show(Component message) {
        this.message = message;
        start = System.nanoTime();
    }
    public void dismiss() { message = null; }
    public void drawTopRight(GuiGraphicsExtractor gui,int right,int top) {
        render(gui,right-90,top+24);
    }
    public void draw(GuiGraphicsExtractor gui,int cx,int bottom) {
        render(gui,cx,bottom);
    }

    private void render(GuiGraphicsExtractor gui,int cx,int bottom) {
        if (message==null) return;
        double ms = (System.nanoTime()-start)*1e-6;
        Glass.gather(gui,cx,bottom-12,ms-48);
        double t = (ms-228)*0.001;
        if (t<0) return;
        if (t>=5.15) { dismiss(); return; }
        double exit = GlassLens.easeOut((t-5)/0.15);
        double scale = 1-0.2*Math.exp(-9.6*t)*(Math.cos(12.8*t)+0.75*Math.sin(12.8*t))+0.03*exit;
        float alpha = (float)(GlassLens.easeOut(t/0.2)*(1-exit));
        if (alpha<0.01) return;
        gui.nextStratum();
        var pose = gui.pose();
        pose.pushMatrix();
        pose.translate(cx,bottom);
        pose.scale((float)scale);
        Glass.pane(gui,-90,-24,180,24,alpha,12);
        pose.translate(-82,-12);
        pose.scale(0.875f);
        gui.text(font(),message,0,-4,((int)(255*alpha)<<24)|Glass.panelInk(),false);
        pose.popMatrix();
    }
}
