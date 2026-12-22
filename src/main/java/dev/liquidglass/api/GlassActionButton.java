package dev.liquidglass.api;

import java.util.concurrent.CompletionStage;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

public final class GlassActionButton extends GlassButton {
    public enum State { READY, WORKING, SUCCESS, FAILED }
    private final Supplier<? extends CompletionStage<?>> task;
    private final GlassLens drop = new GlassLens();
    private State state = State.READY;

    private final Component pending, success, failed;
    private final long resetMillis;
    private long changed;
    private double previousSlot = 1;

    public GlassActionButton(int x,int y,int width,Component label,Supplier<? extends CompletionStage<?>> task) {
        this(x,y,width,label,label,label,label,0,task);
    }

    public GlassActionButton(int x,int y,int width,Component label,Component pending,Component success,
                             Component failed,long resetMillis,Supplier<? extends CompletionStage<?>> task) {
        super(x,y,width,20,label,()->{});
        this.task = task;
        this.pending = pending;
        this.success = success;
        this.failed = failed;
        this.resetMillis = resetMillis;
        drop.place(1);
    }

    public State state() { return state; }
    public void reset() { if (state!=State.WORKING && state!=State.READY) change(State.READY); }

    private boolean apart() { return state==State.READY || state==State.FAILED; }

    private double slot(long now) {
        double t = GlassLens.bezier((now-changed)/300000000.0,0.2,0.8,0.2,1);
        return previousSlot+((apart()?1:0)-previousSlot)*t;
    }

    private void change(State next) {
        long now = System.nanoTime();
        previousSlot = slot(now);
        state = next;
        changed = now;
        if (next==State.SUCCESS) motion.pulse(Math.max(0.54,0.25+0.01*(success.getString().length()-1))+0.6);
    }

    @Override protected void activate() {
        if (!apart()) return;
        change(State.WORKING);
        try {
            task.get().whenCompleteAsync((result,error)->change(error==null?State.SUCCESS:State.FAILED),Minecraft.getInstance());
        } catch (RuntimeException error) {
            change(State.FAILED);
        }
    }

    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor gui) {
        long now = System.nanoTime();
        if (state==State.SUCCESS && resetMillis>0 && (now-changed)/1000000>=resetMillis) reset();
        boolean separate = apart() && !held;
        double t = Math.clamp(drop.follow(separate?1:0,separate?5:13,separate?0.72:0.7),0,1.06);
        gui.pose().pushMatrix();
        motion.draw(gui,this,isHighlighted(),held,-11-t);
        var font = font();
        Component activeLabel = switch(state) {
            case READY -> getMessage();
            case WORKING -> pending;
            case SUCCESS -> success;
            case FAILED -> failed;
        };
        var glyphs = Glass.glyphs(activeLabel,font);
        float totalWidth = 0;
        for (var g : glyphs) totalWidth += g.advance();
        double elapsed = changed==0?10000:(now-changed)*1e-6;
        double slot = slot(now);
        // md: padding 20/36 CSS pixels, plus 29 between the label and the detached cap.
        int cx = getX()+width/2;
        float left = cx-totalWidth*0.5f;
        var pose = gui.pose();
        pose.pushMatrix();
        pose.translate((float)(-4-7.25*slot),0);
        for (int i=0;i<glyphs.size();i++) {
            var g = glyphs.get(i);
            double reveal = GlassLens.bezier((elapsed-10*i)/250,0.23,1,0.32,1);
            int alpha = (int)Math.round(reveal*255);
            if (alpha>3) {
                pose.pushMatrix();
                pose.translate(left,getY()+6);
                gui.text(font,g.sequence(),0,0,(alpha<<24)|(Glass.ink()&0xffffff),false);
                pose.popMatrix();
            }
            left+=g.advance();
        }
        int rounded = Math.round(totalWidth);
        Glass.softenLabel(gui,cx-rounded/2,getY()+6,rounded,
            5*(1-GlassLens.bezier(elapsed/250,0.23,1,0.32,1)));
        pose.popMatrix();
        double reveal = GlassLens.bezier(elapsed/250,0.23,1,0.32,1);
        pose.translate((float)(-1.5*(1-slot)),(float)(2*(1-reveal)));
        double phase = state==State.SUCCESS ? GlassLens.bezier((elapsed-120)/420,0.65,0,0.35,1) : (elapsed%800)/800;
        Glass.actionIcon(gui,getRight()-10,getY()+10,apart()?0:state==State.WORKING?1:2,phase,reveal);
        pose.popMatrix();
        handleCursor(gui);
    }
}
