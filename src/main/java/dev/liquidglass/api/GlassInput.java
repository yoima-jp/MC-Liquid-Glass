package dev.liquidglass.api;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.components.EditBox;
import java.util.function.Consumer;

public class GlassInput extends EditBox {
    private final GlassLens drop = new GlassLens();
    private boolean customTextColor;

    public GlassInput(int x,int y,int width,Component hint,Consumer<String> change) {
        super(Minecraft.getInstance().font,x+8,y+6,width-30,10,hint);
        setHint(hint);
        setBordered(false);
        customTextColor=false;
        setResponder(change);
    }

    @Override public void setTextColor(int color) {
        customTextColor=true;
        super.setTextColor(color);
    }

    @Override protected boolean areCoordinatesInRectangle(double x,double y) {
        return x>=getX()-8 && x<getRight()+22 && y>=getY()-6 && y<getY()+14;
    }

    @Override public void onClick(MouseButtonEvent e,boolean twice) {
        if (e.x()>=getRight()+2 && !getValue().isEmpty()) setValue("");
        else super.onClick(e,twice);
    }

    @Override public void extractWidgetRenderState(GuiGraphicsExtractor gui) {
        boolean apart = !getValue().isEmpty();
        double gap = drop.follow(apart?1:0,apart?5:13,apart?0.72:0.7);
        Glass.droplet(gui,getX()-8,getY()-6,width+30,20,gap);
        if (gap>0.2) {
            int color=((int)(255*GlassLens.smooth(0.2,0.8,gap))<<24)|(Glass.ink()&0xffffff);
            Glass.centered(gui,Minecraft.getInstance().font,"×",getRight()+12,getY(),color);
        }
        drawText(gui);
    }

    protected void drawText(GuiGraphicsExtractor gui) {
        if (!customTextColor) super.setTextColor(Glass.ink());
        super.extractWidgetRenderState(gui);
    }
}
