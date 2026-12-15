package dev.liquidglass.api;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** A button whose face transitions between an icon and a word in 320 ms. */
public final class GlassReveal extends GlassButton {
    private final String icon;
    private boolean shown;
    private long last;
    private double progress;

    public GlassReveal(int x,int y,int width,String icon,Component word,Runnable action) {
        super(x,y,width,20,word,action);
        this.icon = icon;
    }
    public void show(boolean value) { shown = value; }
    @Override protected void activate() { shown = !shown; super.activate(); }

    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor gui) {
        long now = System.nanoTime();
        if (last!=0) progress = Math.clamp(progress+(shown?1:-1)*(now-last)/320000000.0,0,1);
        last = now;
        double t = GlassLens.bezier(progress,0.4,0,0.6,1);
        var font = Minecraft.getInstance().font;
        int cx = getX()+width/2;
        float scale=0.86f;
        int w = Math.min(width,20+Math.round((float)(font.width(icon)*(1-t)+font.width(getMessage())*scale*t)));
        Glass.button(gui,cx-w/2,getY(),w,height);
        int a = (int)(255*t);
        int left=cx-w/2+10;
        gui.enableScissor(left,getY(),left+w-20,getBottom());
        if (a<252) gui.text(font,icon,left,getY()+6,((255-a)<<24)|(Glass.ink()&0xffffff),false);
        if (a>3) {
            gui.pose().pushMatrix();
            gui.pose().translate(left,getY()+6.5f).scale(scale);
            gui.text(font,getMessage(),0,0,(a<<24)|(Glass.ink()&0xffffff),false);
            gui.pose().popMatrix();
        }
        gui.disableScissor();
        handleCursor(gui);
    }
}
