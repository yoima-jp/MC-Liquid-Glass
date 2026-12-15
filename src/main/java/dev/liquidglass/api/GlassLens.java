package dev.liquidglass.api;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Damped spring from engine.ts. Speeds are in GUI units per second. */
public final class GlassLens {
    private double x, velocity;
    private long last;

    void place(double value) {
        x = value;
        velocity = 0;
        last = System.nanoTime();
    }

    // Invert the time axis of CSS ease-out, cubic-bezier(0,0,.58,1).
    static double easeOut(double progress) {
        return bezier(progress,0,0,0.58,1);
    }

    static double smooth(double a,double b,double x) {
        double t = Math.clamp((x-a)/(b-a),0,1);
        return t*t*(3-2*t);
    }

    static double bezier(double time,double x1,double y1,double x2,double y2) {
        if (time<=0 || time>=1) return Math.clamp(time,0,1);
        double lo=0, hi=1;
        for (int i=0;i<12;i++) {
            double t=(lo+hi)/2, u=1-t;
            if (3*t*u*(x1*u+x2*t)+t*t*t<time) lo=t; else hi=t;
        }
        double u=1-lo;
        return 3*lo*u*(y1*u+y2*lo)+lo*lo*lo;
    }

    double speed() { return velocity; }
    void kick(double delta) { velocity+=delta; }
    double position() { return x; }

    public double follow(double target) {
        return follow(target,Math.sqrt(485),14/Math.sqrt(485));
    }

    double follow(double target,double omega,double zeta) {
        long now = System.nanoTime();
        if (last==0) x = target;
        double t = Math.min((now-last)*1e-9,1.0/30);
        last = now;
        double d = x-target;
        if (zeta>0.9995) {
            double b = velocity+omega*d, e = Math.exp(-omega*t);
            x = target+(d+b*t)*e;
            velocity = (velocity-omega*b*t)*e;
        } else {
            double wd = omega*Math.sqrt(1-zeta*zeta), k = omega*zeta;
            double b = (velocity+k*d)/wd;
            double c = Math.cos(wd*t), s = Math.sin(wd*t), decay = Math.exp(-k*t);
            x = target+decay*(d*c+b*s);
            velocity = decay*wd*(b*c-d*s)-k*(x-target);
        }
        double scale = Math.max(1,Math.abs(target));
        if (Math.abs(x-target)<0.0005*scale && Math.abs(velocity)<0.005*scale) {
            x = target;
            velocity = 0;
        }
        return x;
    }

    public void draw(GuiGraphicsExtractor gui,int left,int top,double target,int width,int height) {
        Glass.layer(gui,left+(int)Math.round(follow(target)),top,width,height);
    }
}
