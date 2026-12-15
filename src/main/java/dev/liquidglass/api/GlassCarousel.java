package dev.liquidglass.api;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.util.List;
import java.util.function.IntConsumer;

public final class GlassCarousel extends GlassTabs {
    private double start, offset;
    private long began;
    private boolean dragged;

    public GlassCarousel(int x,int y,int width,List<String> slides,IntConsumer changed) {
        super(x,y,width,slides,0,changed);
    }

    @Override public void onClick(MouseButtonEvent e,boolean twice) {
        start = e.x();
        began = System.nanoTime();
        dragged = false;
        held = true;
    }
    @Override protected void onDrag(MouseButtonEvent e,double dx,double dy) {
        dragged = true;
        offset = Math.clamp(e.x()-start,-width,width);
    }
    @Override public void onRelease(MouseButtonEvent e) {
        if (!held) return;
        if (Math.abs(offset)>width*0.25 || Math.abs(offset)>4 && System.nanoTime()-began<220000000)
            select(selected+(offset<0?1:-1));
        else if (Math.abs(offset)<3) select(selected+(start<getX()+width/2?-1:1));
        offset = 0;
        held = false;
    }
    @Override public boolean mouseScrolled(double x,double y,double sx,double sy) {
        dragged=false;
        select(selected+(sy+sx>0?-1:1));
        return true;
    }
    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor gui) {
        int face=Math.min(width,105), stride=face+8;
        if (held) lens.place(selected*stride-offset);
        double pos=lens.follow(selected*stride-offset,dragged?22:5,dragged?0.72:1);
        gui.enableScissor(getX(),getY()-11,getRight(),getBottom()+16);
        for (int i=0;i<items.size();i++) {
            float delta=(float)(i*stride-pos);
            float far=Math.min(1,Math.abs(delta)/stride), alpha=1-0.5f*far;
            gui.pose().pushMatrix();
            gui.pose().translate(getX()+width/2f+delta,getY()+10).scale(1-0.1f*far);
            Glass.card(gui,-face/2,-10,face,height,alpha,10);
            Glass.centered(gui,Minecraft.getInstance().font,items.get(i),0,-4,(Math.round(alpha*255)<<24)|(Glass.ink()&0xffffff));
            gui.pose().popMatrix();
        }
        gui.disableScissor();
    }
}
