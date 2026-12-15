package dev.liquidglass.api;

import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

public final class GlassButtonGroup extends GlassTabs {
    public GlassButtonGroup(int x,int y,int width,List<String> items,IntConsumer action) {
        super(x,y,width,items,0,action);
    }
    @Override public boolean keyPressed(KeyEvent e) {
        if (!isActive()) return false;
        if (e.isLeft() || e.isRight()) {
            selected = Math.floorMod(selected+(e.isLeft()?-1:1),items.size());
            setMessage(Component.literal(items.get(selected)));
            return true;
        }
        return super.keyPressed(e);
    }
    @Override protected void activate() { select(selected); }
    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor gui) { drawGroup(gui); }
    @Override public void onRelease(net.minecraft.client.input.MouseButtonEvent e) {
        if (held && isActive() && areCoordinatesInRectangle(e.x(),e.y()))
            select((int)((e.x()-getX())*items.size()/width));
        held = false;
    }
    @Override protected void contents(GuiGraphicsExtractor gui) {
        int w = width/items.size();
        for (int i=0;i<items.size();i++) {
            int x = getX()+i*w;
            if (isFocused() && i==selected) gui.fill(x+6,getBottom()-3,x+w-6,getBottom()-2,-1);
            if (i>0) gui.fill(x,getY()+4,x+1,getY()+height-4,Glass.light()?0x30000000:0x60ffffff);
            Glass.centered(gui,Minecraft.getInstance().font,items.get(i),x+w/2,getY()+6,Glass.ink());
        }
    }
}
