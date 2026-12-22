package dev.liquidglass.api;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.util.ArrayDeque;

public final class SlideToConfirm extends RangeSlider {
    private final Runnable confirm;
    private final Component prompt, successLabel;
    private final GlassLens lens = new GlassLens(), press = new GlassLens(), tail = new GlassLens();
    private final GlassLens membrane = new GlassLens(), collapse = new GlassLens();
    private final GlassLens morph = new GlassLens(), dissolve = new GlassLens();
    private final GlassLens popX = new GlassLens(), popY = new GlassLens();
    private record Sample(double x,long time) {}
    private final ArrayDeque<Sample> trail = new ArrayDeque<>();
    private boolean done, reopening, arrived, greeted;
    private long keyStart;
    private final long shimmerStart=System.nanoTime();
    private double grab;
    private final GlassLens light = new GlassLens();
    private float hitX, hitY;

    public SlideToConfirm(int x,int y,int width,Component prompt,Runnable confirm) {
        this(x,y,width,prompt,Component.empty(),confirm);
    }

    public SlideToConfirm(int x,int y,int width,Component prompt,Component successLabel,Runnable confirm) {
        super(x,y,width,prompt,0,v->{});
        this.successLabel = successLabel;
        this.prompt = prompt;
        this.confirm = confirm;
        reset();
    }

    public void reset() {
        reopening = done;
        done = held = arrived = greeted = false;
        keyStart = 0;
        value = 0;
        setMessage(prompt);
    }

    private int travel() { return Math.max(1,width-20); }

    @Override public void onClick(MouseButtonEvent e,boolean twice) {
        double at = e.x()-getX()-lens.position();
        if (done || reopening || at < -3 || at > 23) return;
        held = true;
        keyStart = 0;
        grab = at;
        trail.clear();
        sample(e);
    }

    private void sample(MouseButtonEvent e) {
        long now = System.nanoTime();
        double offset = e.x()-getX()-grab;
        value = Math.clamp(offset/travel(),0,1);
        trail.addLast(new Sample(offset,now));
        while (trail.size()>2 && now-trail.getFirst().time()>80000000L) trail.removeFirst();
    }

    @Override protected void onDrag(MouseButtonEvent e,double dx,double dy) {
        if (!held) return;
        sample(e);
        if (value>=1) finish();
    }

    @Override public void onRelease(MouseButtonEvent e) {
        if (!held) return;
        sample(e);
        held = false;
        var a = trail.getFirst();
        var b = trail.getLast();
        double ms = (b.time()-a.time())*1e-6;
        double speed = ms>0 && ms<=160 ? (b.x()-a.x())*2/ms : 0;
        if (value>=0.9 || value>=0.5 && speed>=0.6) finish();
        else reset();
    }

    private void finish() {
        done = true;
        held = false;
        keyStart = 0;
        value = 1;
        setMessage(Component.literal("✓"));
        confirm.run();
    }

    @Override public boolean keyPressed(KeyEvent e) {
        if (done || reopening || !isActive() || held) return false;
        if (e.isSelection()) {
            if (!e.repeat()) keyStart = System.nanoTime()-(long)(value*900000000);
        } else if (e.isUp() || e.isRight()) value+=0.1;
        else if (e.isDown() || e.isLeft()) value-=0.1;
        else if (e.key()==InputConstants.KEY_HOME) value=0;
        else if (e.key()==InputConstants.KEY_END) value=1;
        else if (e.key()==InputConstants.KEY_PAGEUP) value+=0.25;
        else if (e.key()==InputConstants.KEY_PAGEDOWN) value-=0.25;
        else return false;
        if (value>=0.999) finish();
        else if (value<=0 && keyStart==0) reset();
        return true;
    }

    @Override public boolean keyReleased(KeyEvent e) {
        if (keyStart==0 || !e.isSelection()) return false;
        reset();
        return true;
    }

    @Override public void setFocused(boolean focused) {
        super.setFocused(focused);
        if (!focused && !done && !reopening) reset();
    }

    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor gui) {
        if (keyStart!=0) {
            value = (System.nanoTime()-keyStart)/900000000.0;
            if (value>=1) finish();
        }
        int x = getX(), y = getY();
        boolean following = held || keyStart!=0;
        double goal = reopening?travel():value*travel();
        double pos = lens.follow(goal,following?40:reopening?22:14,following?0.999:0.75);
        boolean near = Math.abs(pos-goal)<0.96;
        double p = press.follow(following || !near && !reopening?1:0,16,0.6);
        if (done && near) arrived = true;
        double draw = collapse.follow(arrived?1:0,13.4,1);
        if (done && draw>0.99 && !greeted) {
            greeted = true;
            popX.kick(29);
            popY.kick(18.7);
        }
        double blue = dissolve.follow(greeted || reopening && draw>0.5?1:0,40,1);
        if (reopening && draw<=0.09) reopening = false;
        int off = (int)Math.round(draw*travel());
        double lag = tail.follow(pos,17,0.8);
        double stretch = Math.min(1,Math.abs(lens.speed())/352);
        double lift = Math.max(0,membrane.follow(following?1:0,24,0.32))*0.86*(1+0.8*stretch);
        double squash = Math.clamp(-1.15*pos/16,0,0.2);
        int w = (int)Math.round(16*(1+0.12*p)*(1+0.2*stretch)*(1-squash)*(1+0.12*popX.follow(0,17,0.42)));
        int h = (int)Math.round(16*(1+0.12*p)*(1-0.12*stretch)*(1+0.6*squash)*(1+0.12*popY.follow(0,12,0.34)));
        int cx = x+10+(int)Math.round(pos);
        Glass.liquidFill(gui,x+off,y,width-off,pos-off,lag-off,lift,Math.max(p,Math.max(draw,Math.max(pos,lag)/3)));
        var font = font();
        if (draw<0.33) {
            double open=Math.clamp(p,0,1);
            int alpha=(int)(255*(1-GlassLens.smooth(0,1.0/3,draw))*(1-0.7*open));
            float scale=0.92f;
            var glyphs = Glass.glyphs(prompt,font);
            float length = 0;
            for (var g : glyphs) length += g.advance();
            float left=x+(width-length*scale)/2+10+(float)(6*open);
            if (alpha>3) {
                gui.enableScissor(Math.clamp(cx,x,getRight()),y,getRight(),y+20);
                gui.pose().pushMatrix();
                gui.pose().translate(left,y+7).scale(scale);
                // A triangular mask crosses the prompt from -25% to 125% every two seconds.
                double phase=((System.nanoTime()-shimmerStart)%2_000_000_000L)/2e9;
                double band=length*(1.5*phase-0.25);
                float at=0;
                int count = Math.max(1,glyphs.size());
                for (var g : glyphs) {
                    float advance=g.advance();
                    double dim=Math.min(1,Math.abs(at+advance*0.5-band)*scale/count);
                    int shade=(int)Math.round(Glass.light()?23*dim:255-92*dim);
                    gui.pose().pushMatrix();
                    gui.pose().translate(at,0);
                    gui.text(font,g.sequence(),0,0,(alpha<<24)|shade*0x010101,false);
                    gui.pose().popMatrix();
                    at+=advance;
                }
                gui.pose().popMatrix();
                gui.disableScissor();
                gui.enableScissor(x+off,y,Math.max(cx,x+off),y+20);
                gui.pose().pushMatrix();
                gui.pose().translate(left,y+7).scale(scale);
                gui.text(font,prompt,0,0,(alpha<<24)|0xffffff,false);
                gui.pose().popMatrix();
                gui.disableScissor();
            }
        }
        if (draw>0.5 && !successLabel.getString().isEmpty()) {
            int alpha=(int)(255*GlassLens.smooth(0.5,1,draw));
            if (alpha>3) gui.text(font,successLabel,x+off-6-font.width(successLabel),y+6,
                (alpha<<24)|(Glass.ink()&0xffffff),false);
        }
        if (held) {
            hitX=Math.clamp(gui.mouseX()-cx,-w/2f,w/2f);
            hitY=Math.clamp(gui.mouseY()-y-10,-h/2f,h/2f);
        }
        double shine=light.follow(held?1:0,2*Math.PI/(held?0.24:0.42),held?0.8:1);
        Glass.confirmThumb(gui,cx-w/2,y+10-h/2,w,h,Math.max(p,blue),morph.follow(greeted?1:0,20,1),
            hitX,hitY,(float)shine);
        handleCursor(gui);
    }
}
