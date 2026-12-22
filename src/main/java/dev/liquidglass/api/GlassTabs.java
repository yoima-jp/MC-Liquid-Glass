package dev.liquidglass.api;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.util.List;
import java.util.function.IntConsumer;

public class GlassTabs extends GlassButton {
    protected final List<String> items;
    protected final GlassLens lens = new GlassLens();
    protected int selected;
    private final IntConsumer change;
    private final GlassLens press = new GlassLens(), bud = new GlassLens();
    private final GlassLens light = new GlassLens(), glow = new GlassLens(), spread = new GlassLens();
    private double start, pointer, pointerY, flashLevel;
    private long flashUntil;
    private float hitX, hitY;
    private boolean lit, traveling, fromSelection;
    private long down, appeared, leaveAt;
    private boolean snap;
    private boolean moved, apart;

    public GlassTabs(int x,int y,int width,List<String> items,int selected,IntConsumer change) {
        super(x,y,width,20,Component.literal(items.get(selected)),()->{});
        this.items = List.copyOf(items);
        this.selected = selected;
        this.change = change;
    }

    public int selected() { return selected; }

    public void select(int index) {
        selected = Math.floorMod(index,items.size());
        setMessage(Component.literal(items.get(selected)));
        change.accept(selected);
    }

    private int nearest(double x) {
        return Math.clamp((int)(x*items.size()/width),0,items.size()-1);
    }

    @Override public void onClick(MouseButtonEvent e,boolean twice) {
        super.onClick(e,twice);
        down = System.nanoTime();
        start = pointer = e.x()-getX();
        pointerY = e.y()-getY()-10;
        lit = false;
        fromSelection = nearest(start)==selected;
        if (apart) resetLens();
        moved = false;
    }

    @Override protected void onDrag(MouseButtonEvent e,double dx,double dy) {
        pointer = e.x()-getX();
        pointerY = e.y()-getY()-10;
        if (Math.abs(pointer-start)>=2) moved = true;
    }

    @Override public void onRelease(MouseButtonEvent e) {
        int next = nearest(e.x()-getX());
        if (held && isActive() && (moved || areCoordinatesInRectangle(e.x(),e.y()))) {
            apart = false;
            if (next!=selected) select(next);
        } else if (apart) {
            leaveAt = System.nanoTime()+80_000_000L;
        }
        held = false;
    }

    private void resetLens() {
        apart = false;
        snap = true;
        press.place(0);
        bud.place(1);
    }

    @Override public boolean keyPressed(KeyEvent e) {
        if (!isActive()) return false;
        if (e.isLeft() || e.isRight()) { resetLens(); select(selected+(e.isLeft()?-1:1)); return true; }
        return super.keyPressed(e);
    }

    @Override protected void activate() { resetLens(); select(selected+1); }

    protected void drawGroup(GuiGraphicsExtractor gui) { super.extractWidgetRenderState(gui); }

    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor gui) {
        double w = (width-2.0)/items.size();
        double target = 1+(selected+0.5)*w;
        long now = System.nanoTime();
        if (snap) { lens.place(target); snap = false; }
        boolean other = held && nearest(start)!=selected;
        boolean open = held && (!other || moved || now-down>=100_000_000L);
        double goal = open && (other || moved) ? Math.clamp(pointer,1+w/2,width-1-w/2) : target;
        if (open && other && !apart) {
            lens.place(goal);
            bud.place(0);
            press.place(1);
            appeared = now;
            apart = true;
        }
        boolean leaving = apart && !held && now>=leaveAt;
        if (apart && !held) goal = lens.position();
        double center = lens.follow(goal,open?40:14,open?0.999:0.75);
        boolean moving = !open && !apart && Math.abs(center-target)>0.06*(w-2);
        if (traveling && !moving && !held && !apart) {
            if (glow.position()<0.08) spread.place(0);
            flashLevel = Math.min(3,glow.position()+1);
            flashUntil = now+50_000_000L;
        }
        traveling = moving;
        boolean landing = now<flashUntil;
        double brightness = glow.follow(landing?flashLevel:0,landing?90:11,1);
        double reach = spread.follow(landing || brightness>0.004?1:0,10,1);
        double p = press.follow(open || apart || moving ? 1:0,22,0.65);
        double s = Math.clamp(bud.follow(leaving?0:1,16,0.6),0,1.15);
        if (leaving && s<0.02) {
            resetLens();
            center = target;
            p = 0;
            s = 1;
        }
        // Grow noticeably taller and wider than the 20-unit bar track while moving/pressed, matching iOS 26 Liquid Glass.
        double lw = (w-2)*(1+0.24*p)*s, lh = 16*(1+0.56*p)*s;
        if (!held) lit = false;
        if (held && open) {
            hitX = (float)Math.clamp(pointer-center,-lw/2,lw/2);
            hitY = (float)Math.clamp(pointerY,-lh/2,lh/2);
            lit = true;
        }
        double shine = light.follow(lit?1:0,2*Math.PI/(lit?0.24:0.42),lit?0.8:1);
        boolean dark = Glass.dark();
        boolean clearMode = Glass.style().mode() == GlassStyle.Mode.CLEAR;
        boolean lightBg = Glass.light();
        int selectionArgb = dark ? 0xff404040 : clearMode ? (lightBg ? 0x24000000 : 0x38ffffff) : 0xffffffff;
        Glass.pill(gui,getX(),getY(),width,height,dark ? 0x14ffffff : (clearMode && !lightBg ? 0x1affffff : 0x0d000000));
        if (apart) {
            double elapsed = (now-appeared)*1e-6;
            if (leaving) elapsed = Math.min(140,(leaveAt-appeared)*1e-6)-(now-leaveAt)*1e-6;
            int baseAlpha = selectionArgb >>> 24;
            int opacity = (int) Math.round(baseAlpha * (1 - GlassLens.easeOut(elapsed / 140)));
            Glass.pill(gui,getX()+(int)(target-w/2)+1,getY()+2,(int)w-2,16,(opacity << 24) | (selectionArgb & 0xffffff));
        }
        boolean flat = p==0 && s==1 && Math.abs(center-target)<0.1;
        if (flat) Glass.pill(gui,getX()+(int)Math.round(center-lw/2),getY()+2,(int)Math.round(lw),16,selectionArgb);
        var font = font();
        for (int i=0;i<items.size();i++) {
            float x = getX()+1+(float)((i+0.5)*w);
            var item = Component.literal(items.get(i)).withStyle(net.minecraft.ChatFormatting.BOLD);
            boolean highlighted = i == selected && !apart || isHovered() && nearest(gui.mouseX()-getX()) == i;
            int color = dark ? (highlighted ? -1 : 0xffa3a3a3) : clearMode ?
                (lightBg ? (highlighted ? 0xff171717 : 0xff5a5a5a) : (highlighted ? -1 : 0xffcccccc)) :
                flat && i==selected ? 0xff171717 : Glass.light() ?
                (i!=selected && isHovered() && nearest(gui.mouseX()-getX())==i ? 0xff171717 : 0xff737373) :
                (i==selected && apart ? 0xff737373 : -1);
            var pose = gui.pose();
            pose.pushMatrix();
            pose.translate(x,getY()+10);
            pose.scale(14f/16);
            gui.text(font,item,-font.width(item)/2,-4,color,false);
            pose.popMatrix();
        }
        if (!flat && s>=0.02) Glass.lens(gui,getX()+center,getY()+10,lw,lh,p,s,
            fromSelection?(float)Math.max(0,1-Math.abs(center-target)/w):0,
            hitX,hitY,(float)Math.clamp(shine,0,1),(float)brightness,(float)reach);
        handleCursor(gui);
    }
}
