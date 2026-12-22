package dev.liquidglass.api;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Stagger the letters of a changing label. The first label appears immediately. */
public final class GlassSwap {
    private String previous;
    private long changed;

    public void draw(GuiGraphicsExtractor gui,Component label,int center,int y) {
        draw(gui,Glass.font(),label,center,y);
    }

    public void draw(GuiGraphicsExtractor gui,Font font,Component label,int center,int y) {
        String text = label.getString();
        long now = System.nanoTime();
        if (!text.equals(previous)) {
            changed = previous==null ? 0 : now;
            previous = text;
        }
        double elapsed = (now-changed)*1e-6;
        if (changed==0 || elapsed>400+text.length()*10) {
            Glass.centered(gui,font,label,center,y,Glass.ink());
            return;
        }
        var glyphs = Glass.glyphs(label,font);
        float totalWidth = 0;
        for (var g : glyphs) totalWidth += g.advance();
        float x = center-totalWidth*0.5f;
        var pose = gui.pose();
        for (int i=0;i<glyphs.size();i++) {
            var g = glyphs.get(i);
            double t = Math.clamp((elapsed-10*i)/400,0,1);
            int alpha = (int)(255*GlassLens.easeOut(t));
            if (alpha>3) {
                pose.pushMatrix();
                pose.translate(x,y);
                gui.text(font,g.sequence(),0,0,(alpha<<24)|(Glass.ink()&0xffffff),false);
                pose.popMatrix();
            }
            x += g.advance();
        }
        int rounded = Math.round(totalWidth);
        Glass.softenLabel(gui,center-rounded/2,y,rounded,5*(1-GlassLens.easeOut(elapsed/400)));
    }
}
