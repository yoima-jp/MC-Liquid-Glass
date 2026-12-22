package dev.liquidglass.api;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class GlassCounter implements Glass.Fonted {
    // Match digits from the right so a carry does not replace a moving column.
    private final Drum[] drums = new Drum[10];
    private static final double STEP = Math.toRadians(50);
    private Font customFont;

    public Font font() { return customFont!=null ? customFont : Glass.font(); }
    public GlassCounter withFont(Font font) { setFont(font); return this; }
    /** Sets a custom font for this counter. Pass null to follow Glass.font(). */
    public void setFont(Font font) { customFont = font; }
    @Override public Font glassFont() { return customFont; }

    private static final class Drum {
        int target;
        double position, from, travel, start, land, initialScale, initialAlpha;
        boolean carried, moving;

        Drum(int digit) { position=target=digit; }

        void change(int digit,double now,int index) {
            carried=moving;
            from=position;
            travel=((digit-from)%10+10)%10;
            if (carried && travel>9.5) travel-=10;
            start=now+(carried?0:index*90);
            target=digit;
            moving=true;
            land=-1;
        }

        void draw(GuiGraphicsExtractor gui,Font font,double now,int x,int y) {
            double elapsed=now-start;
            if (moving && elapsed>=0) {
                double t=travel==0?1:Math.min(1,elapsed/(Math.abs(travel)*130));
                position=from+travel*(carried?t:GlassLens.bezier(t,0.35,-0.02,0.43,1));
                if (land<0 && Math.abs(from+travel-position)<0.6) land=now;
                if (land>=0 && now-land>=840) {
                    moving=false;
                    position=target;
                }
            }
            double since=land<0?-1:now-land;
            double enter=moving?(carried?1:Math.clamp(elapsed/120,0,1)):0;
            double spread=since>100?Math.max(0,1-(since-100)/200):enter;
            for (int i=(int)Math.floor(position)-1;i<=Math.floor(position)+2;i++) {
                double d=i-position, dist=Math.abs(d);
                if (dist>=1.8) continue;
                double angle=STEP*Math.min(1,dist);
                double face=(Math.cos(angle)-Math.cos(STEP))/(1-Math.cos(STEP));
                double scale=0.7+(0.3-0.1*enter)*face;
                double shift=-Math.signum(d)*4.16*Math.sin(angle)/Math.sin(STEP);
                double alpha=dist<=1?1-0.83*dist:0.17*(1.8-dist)/0.8;
                alpha*=1-(1-spread)*Math.clamp((dist-0.3)/0.5,0,1);
                if (moving && since>=0 && Math.floorMod(i,10)==target) {
                    if (since==0) { initialScale=scale; initialAlpha=alpha; }
                    shift*=1-GlassLens.smooth(0,314.6,since);
                    if (since<100) {
                        double a=GlassLens.smooth(0,100,since);
                        shift-=a;
                        scale=initialScale+(0.94-initialScale)*a;
                        alpha=initialAlpha+(1-initialAlpha)*a;
                    } else {
                        double t=(since-100)/740;
                        double wave=Math.exp(-3*t)*Math.cos(3*Math.PI*t)*(1-t);
                        shift-=wave;
                        scale=1-(t<1.0/6?0.06:0.11)*wave;
                        alpha=1;
                    }
                }
                if (alpha<0.015) continue;
                gui.pose().pushMatrix();
                gui.pose().translate(x,y+(float)shift).scale((float)scale);
                Glass.centered(gui,font,Integer.toString(Math.floorMod(i,10)),0,-4,
                    (Math.round((float)alpha*255)<<24)|(Glass.ink()&0xffffff));
                gui.pose().popMatrix();
            }
        }
    }

    public void draw(GuiGraphicsExtractor gui,int x,int y,int value) {
        var font=font();
        String digits=Long.toString(Math.abs((long)value));
        // Measure the widest digit so variable-width fonts do not overlap during drum transitions.
        int step=1;
        for (int d=0;d<=9;d++) step=Math.max(step,font.width(Integer.toString(d)));
        int signWidth=value<0?font.width("-"):0;
        int left=x-(digits.length()*step+signWidth)/2;
        if (value<0) { gui.text(font,"-",left,y,Glass.ink(),false); left+=signWidth; }
        double now=System.nanoTime()*1e-6;
        for(int i=0;i<digits.length();i++) {
            int slot=digits.length()-1-i, digit=digits.charAt(i)-'0';
            if (drums[slot]==null) drums[slot]=new Drum(drums[0]==null?digit:0);
            Drum drum=drums[slot];
            if (drum.target!=digit) drum.change(digit,now,i);
            drum.draw(gui,font,now,left+i*step+step/2,y+4);
        }
        for(int i=digits.length();i<drums.length;i++) drums[i]=null;
    }
}
