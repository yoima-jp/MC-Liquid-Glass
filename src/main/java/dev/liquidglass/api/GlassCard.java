package dev.liquidglass.api;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

public class GlassCard extends GlassButton {
    @FunctionalInterface public interface Content { void draw(GuiGraphicsExtractor gui,int left,int top,int width,int height); }
    private final Content content;

    public GlassCard(int x,int y,int width,int height,Component label,Content content,Runnable action) {
        super(x,y,width,height,label,action);
        this.content = content;
    }

    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor gui) {
        background(gui);
        Glass.withFont(font(), () -> content.draw(gui,getX(),getY(),width,height));
        handleCursor(gui);
    }
    protected void background(GuiGraphicsExtractor gui) { Glass.card(gui,getX(),getY(),width,height,1,Math.min(height/2,13)); }
}
