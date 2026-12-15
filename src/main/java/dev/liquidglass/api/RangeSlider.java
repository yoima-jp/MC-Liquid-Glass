package dev.liquidglass.api;

import java.util.function.DoubleConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class RangeSlider extends GlassButton {
    protected double value;
    private double offset;
    private final DoubleConsumer changed;
    private final Component label;

    public RangeSlider(int x, int y, int width, Component label, double initial, DoubleConsumer changed) {
        super(x,y,width,20,label,()->{});
        this.label = label;
        this.changed = changed;
        update(initial,false);
    }

    public double value() { return value; }

    protected void update(double next, boolean notify) {
        double old = value;
        value = Math.clamp(next,0,1);
        setMessage(label.copy().append("  " + Math.round(100*value) + "%"));
        if (notify && old != value) changed.accept(value);
    }

    @Override public void onClick(MouseButtonEvent e, boolean twice) {
        held = true;
        double x = e.x()-getX();
        offset = motion.grabThumb(x,width,height) ? value-x/width : 0;
        update(x/width+offset,true);
    }

    @Override protected void onDrag(MouseButtonEvent e,double dx,double dy) {
        if (held) update((e.x()-getX())/width+offset,true);
    }

    @Override public void onRelease(MouseButtonEvent e) { held = false; }

    @Override public boolean keyPressed(KeyEvent e) {
        if (!isActive() || !e.isLeft() && !e.isRight()) return false;
        update(value+(e.isRight()?0.01:-0.01),true);
        return true;
    }

    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor gui) {
        motion.draw(gui,this,isHighlighted(),held,value);
        var font=Minecraft.getInstance().font;
        String number=Long.toString(Math.round(value*100));
        gui.text(font,label,getX()+2,getY()-1,Glass.ink(),false);
        gui.text(font,number,getRight()-2-font.width(number),getY()-1,Glass.ink(),false);
        handleCursor(gui);
    }
}
