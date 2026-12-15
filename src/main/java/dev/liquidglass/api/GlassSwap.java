package dev.liquidglass.api;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Stagger the letters of a changing label. The first label appears immediately. */
public final class GlassSwap {
    private String previous;
    private long changed;

    public void draw(GuiGraphicsExtractor gui,Component label,int center,int y) {
        var font = Minecraft.getInstance().font;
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
        int x = center-font.width(text)/2;
        for (int i=0;i<text.length();) {
            int cp = text.codePointAt(i);
            String letter = Character.toString(cp);
            double t = Math.clamp((elapsed-10*i)/400,0,1);
            int alpha = (int)(255*GlassLens.easeOut(t));
            if (alpha>3) gui.text(font,letter,x,y,(alpha<<24)|(Glass.ink()&0xffffff),false);
            x += font.width(letter);
            i += Character.charCount(cp);
        }
        Glass.softenLabel(gui,center-font.width(text)/2,y,font.width(text),5*(1-GlassLens.easeOut(elapsed/400)));
    }
}
