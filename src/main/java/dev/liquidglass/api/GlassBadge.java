package dev.liquidglass.api;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

public final class GlassBadge extends GlassButton {
    private final GlassLens light = new GlassLens();
    private float hitX, hitY;
    private long last;
    private double speed=1, offset;

    public GlassBadge(int x,int y,int width,Component text) {
        super(x,y,width,20,text,()->{});
    }
    @Override public void onClick(net.minecraft.client.input.MouseButtonEvent event,boolean twice) {
        super.onClick(event,twice);
        hitX=(float)(event.x()-getX()-width*0.5);
        hitY=(float)(event.y()-getY()-height*0.5);
    }

    @Override protected void onDrag(net.minecraft.client.input.MouseButtonEvent event,double dx,double dy) {
        hitX=(float)Math.clamp(event.x()-getX()-width*0.5,-width*0.5,width*0.5);
        hitY=(float)Math.clamp(event.y()-getY()-height*0.5,-height*0.5,height*0.5);
    }

    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor gui) {
        long now=System.nanoTime();
        double dt=last==0?0:Math.min((now-last)*1e-9,1.0/30);
        last=now;
        speed+=((isHovered()?3.5:1)-speed)*Math.min(1,dt*1.6);
        offset=(offset+dt*0.4*speed)%1;
        // Paint the moving ink into the lens source before the foreground copy.
        Glass.pill(gui,getX(),getY(),width,height,0xd13291ff);
        var font=Minecraft.getInstance().font;
        float scale=0.69f;
        float pitch=font.width(getMessage())*scale+6;
        gui.enableScissor(getX()+3,getY(),getRight()-3,getBottom());
        for (float x=getX()-(float)offset*pitch;x<getRight();x+=pitch) {
            gui.pose().pushMatrix();
            gui.pose().translate(x,getY()+10);
            gui.fill(-1,-1,1,1,-1);
            gui.pose().translate(3,0).scale(scale);
            gui.text(font,getMessage(),0,-4,-1,false);
            gui.pose().popMatrix();
        }
        gui.disableScissor();
        double shine=light.follow(held?1:0,2*Math.PI/(held?0.24:0.42),held?0.8:1);
        Glass.badge(gui,getX(),getY(),width,height,hitX,hitY,(float)Math.clamp(shine,0,1));
    }
}
