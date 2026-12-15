package dev.liquidglass.api;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.util.function.Consumer;

public final class GlassToggle extends GlassButton {
    public enum Style { SWITCH, CHECKBOX }
    private final Style style;
    private final Consumer<Boolean> change;
    private boolean checked;
    private double start, drag;
    private double trailX;
    private long trailTime;

    public GlassToggle(int x,int y,int width,Component label,Style style,boolean checked,Consumer<Boolean> change) {
        super(x,y,width,20,label,()->{});
        this.checked = checked;
        this.style = style;
        this.change = change;
    }
    public boolean checked() { return checked; }
    @Override protected void activate() {
        checked = !checked;
        change.accept(checked);
    }
    @Override public void onClick(MouseButtonEvent e,boolean twice) {
        super.onClick(e,twice);
        start = e.x();
        trailX = start;
        trailTime = System.nanoTime();
        drag = 0;
    }
    @Override protected void onDrag(MouseButtonEvent e,double x,double y) {
        long now = System.nanoTime();
        if (now-trailTime>80000000) {
            trailTime = now;
            trailX = start+drag;
        }
        drag = e.x()-start;
    }
    @Override public void onRelease(MouseButtonEvent e) {
        if (held && style==Style.SWITCH && Math.abs(drag)>=1.5) {
            double ms = (System.nanoTime()-trailTime)*1e-6;
            double speed = ms>0 && ms<=160 ? (e.x()-trailX)*2/ms : 0;
            boolean next = Math.abs(speed)>=0.11 ? speed>0 : (checked?1:0)+drag/(47*16.0/60)>0.5;
            if (checked != next) activate();
            held = false;
        } else super.onRelease(e);
        drag = 0;
    }
    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor gui) {
        var font = Minecraft.getInstance().font;
        gui.text(font,getMessage(),getX()+3,getY()+6,Glass.light()?Glass.ink():isHighlighted()?0xffb8e2ff:-1,false);
        boolean box = style==Style.CHECKBOX;
        boolean moving = !box && held && Math.abs(drag)>=1.5;
        double pos = (checked?1:0)+(moving?drag/(47*16.0/60):0);
        motion.toggle(gui,getRight()-(box?17:38),getY()+(box?5:3),box?11:14,box,held,
            Math.clamp(pos,0,1),moving,getAlpha()*(isActive()?1:0.4f));
        handleCursor(gui);
    }
}
