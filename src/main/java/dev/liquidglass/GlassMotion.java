package dev.liquidglass;

import dev.liquidglass.api.Glass;

import dev.liquidglass.mixin.GuiAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.input.MouseButtonEvent;
import org.jetbrains.annotations.ApiStatus;

// Closed-form damped springs from Liquid Glass UI's engine.ts and controls/glass/physics.ts.
/** Internal implementation, not public API. May change without notice; use {@code dev.liquidglass.api} instead. */
@ApiStatus.Internal
public final class GlassMotion {
    private final Spring press = new Spring(), hoverX = new Spring(), hoverY = new Spring(), value = new Spring();
    private final Spring pullX = new Spring(), pullY = new Spring(), grow = new Spring();
    private final Spring light = new Spring(), glow = new Spring(), spread = new Spring();
    private double hold, level;
    private float lightX, lightY;
    private boolean thumbLit, pointerLit, keyHeld;
    private double anchorX, anchorY;
    private long lastFrame;
    private double stretch;
    private long pulseUntil, settleUntil;
    private GlassQuad lastButtonQuad;

    // A popup hides the trigger, so its old press cannot decay while the panel is visible.
    public void popupReturned(boolean greet) {
        for (Spring spring : new Spring[]{press,hoverX,hoverY,grow,pullX,pullY,light,glow,spread})
            spring.x=spring.v=0;
        hold=level=0;
        pointerLit=keyHeld=false;
        lastFrame=System.nanoTime();
        settleUntil=greet ? lastFrame+160_000_000L : 0;
    }

    public void pulse(double seconds) {
        pulseUntil = System.nanoTime()+(long)(seconds*1e9);
        hoverX.v += 24;
        hoverY.v += 20;
    }

    public void toggle(GuiGraphicsExtractor gui, int x, int y, int height, boolean checkbox,
                       boolean down, double target, boolean dragging, float opacity) {
        long now = System.nanoTime();
        if (lastFrame == 0) value.x = target;
        double dt = Math.min((now-lastFrame)*1e-9,1.0/30);
        lastFrame = now;
        boolean crossing = !checkbox && !dragging && Math.abs(value.x-target)>0.08;
        value.step(target,checkbox?18:dragging?40:15,checkbox || dragging?1:0.7,dt);
        press.step(down || crossing?1:0,16,0.6,dt);
        var access = (GuiAccess)gui;
        var params = access.liquidglass$poseAndClip(opacity);
        int width = checkbox?height:Math.round(height*137f/60);
        if (down) {
            double center = width*0.5+(checkbox?0:47*(value.x-0.5)*height/60);
            lightX=(float)Math.clamp(gui.mouseX()-x-center,-height*0.5,height*0.5);
            lightY=Math.clamp(gui.mouseY()-y-height*0.5f,-height*0.5f,height*0.5f);
        }
        light.step(down?1:0,2*Math.PI/(down?0.24:0.42),down?0.8:1,dt);
        var rect = new ScreenRectangle(x,y,width,height);
        var bounds = rect.transformMaxBounds(params.pose());
        if (params.scissor()!=null) bounds = bounds.intersection(params.scissor());
        if (bounds!=null) access.liquidglass$state().addGuiElement(new GlassQuad(rect,params.pose(),params.scissor(),bounds,
            gui.mouseX()-x-width/2,gui.mouseY()-y-height/2,checkbox?-4:-3,0,(float)press.x,
            0,0,1,(float)value.x,0,0,lightX,lightY,(float)light.x,0,0,1,opacity,Glass.style()));
    }

    public void grab(AbstractWidget button, MouseButtonEvent event) {
        anchorX = event.x() - button.getX();
        anchorY = event.y() - button.getY();
        lightX = (float)(anchorX - button.getWidth() * 0.5 - pullX.x / 2);
        lightY = (float)(anchorY - button.getHeight() * 0.5 - pullY.x / 2);
        flash();
    }

    public void keyDown() {
        keyHeld = true;
        lightX = lightY = 0;
        flash();
    }

    public void keyUp() {
        keyHeld = false;
    }

    private void flash() {
        if (glow.x < 0.08) spread.x = spread.v = 0;
        hold = 0.2;
        level = Math.min(glow.x + 1, 3);
    }

    // Match the visible lens in glass.fsh, including its lead while the press settles.
    private double thumbCenter(int width, int height) {
        double length = width * 160.0 / height;
        double pc = Math.clamp(press.x, 0, 1);
        double half = 66 + 56.5 * Math.clamp(press.x, -0.12, 1.15);
        double inset = Math.min(length / 2, half * (1 - 0.44 * pc));
        return Math.clamp(value.x * length - 22 * pc, inset, length - inset) * height / 160;
    }

    public boolean grabThumb(double x, int width, int height) {
        double half = 66 + 56.5 * Math.clamp(press.x, -0.12, 1.15);
        thumbLit = false;
        return Math.abs(x - thumbCenter(width, height)) <= (half + 8) * height / 160;
    }

    // PULL uses CSS pixels. Small controls follow the grab point, large ones
    // resist until the pointer crosses their edge.
    private static double pull(Spring spring, double at, double anchor, int length, int size, boolean held, double dt) {
        boolean small = size <= 72;
        double offset = small ? at - anchor : at - Math.clamp(at, 0.0, length);
        double limit = small ? 4 + 0.15 * size : Math.min(10, 3 + 0.04 * size);
        double target = offset * 0.55 / (1 + Math.abs(offset) * 0.55 / limit);
        spring.step(held ? target : 0, 2 * Math.PI / (held ? 0.18 + 0.0005 * size : 0.5), held ? 1 : 0.58, dt);
        return 1 + Math.min(small ? 0.2 : 0.12, 0.5 * Math.abs(spring.x) / length + 0.00007 * Math.abs(spring.v));
    }

    public void draw(GuiGraphicsExtractor gui, AbstractWidget widget, boolean highlighted, boolean held, double fraction) {
        if (fraction < 0) lastButtonQuad = null;
        long now = System.nanoTime();
        if (lastFrame == 0) value.x = fraction;
        double dt = lastFrame == 0 ? 1.0 / 60 : Math.min((now - lastFrame) * 1e-9, 1.0 / 30);
        lastFrame = now;
        boolean active = widget.isActive();
        boolean mouse = Minecraft.getInstance().getLastInputType().isMouse() && gui.mouseX() >= 0;
        boolean pulse = now<pulseUntil;
        int hover = pulse || now<settleUntil || active && highlighted && mouse ? 1 : 0;
        held &= active;
        hoverX.step(hover, 17, 0.42, dt);
        hoverY.step(hover, 12, 0.34, dt);

        int w = widget.getWidth(), h = widget.getHeight();
        if (w <= 0 || h <= 0) return;
        float sx = 1, sy = 1;
        if (fraction >= 0) {
            // The reference measures pointer light on the last drawn lens.
            if (held && !thumbLit) {
                double offset = gui.mouseX() - widget.getX() - thumbCenter(w, h);
                double dy = gui.mouseY() - widget.getY() - 0.75 * h;
                if (Math.abs(offset) <= (66 + 56.5 * press.x) * h / 160 && Math.abs(dy) <= (34 + 26 * press.x) * h / 160) {
                    lightX = (float)offset;
                    lightY = (float)dy;
                    thumbLit = true;
                }
            }
            value.step(fraction, 30, 1, dt);
            double speed = value.v * w * 160.0 / h;
            stretch += (Math.clamp(speed * 0.00009, -0.04, 0.04) - stretch) * Math.min(1, dt * 18);
        } else {
            int size = 2 * Math.max(w, h);
            double kx = pull(pullX, 2.0 * (gui.mouseX() - widget.getX()), 2 * anchorX, 2 * w, size, held, dt);
            double ky = pull(pullY, 2.0 * (gui.mouseY() - widget.getY()), 2 * anchorY, 2 * h, size, held, dt);
            sx = (float)(kx / Math.sqrt(ky));
            sy = (float)(ky / Math.sqrt(kx));
            grow.step(Math.min(6.0 / w, held || pulse ? 0.08 : hover * 0.04), 16, 0.6, dt);
            boolean lit = held || keyHeld || hold > 0;
            hold = Math.max(0, hold - dt);
            double t = Math.clamp((w / (double)h - 2) / 0.4, 0, 1);
            glow.step(lit ? level : 0, lit ? 24 + 36 * t * t * (3 - 2 * t) : 5.5, 1, dt);
            spread.step(lit || glow.x > 0.004 ? 1 : 0, 5, 1, dt);
        }

        press.step(held || pulse ? 1 : 0, 16, 0.6, dt);
        // The button flash starts immediately. The white spot is acquired during
        // the first draw, after the engine has advanced that frame's light spring.
        boolean shining = keyHeld || held && (fraction < 0 ? pointerLit : thumbLit);
        pointerLit = held;
        light.step(shining ? 1 : 0, 2 * Math.PI / (shining ? 0.24 : 0.42), shining ? 0.8 : 1, dt);
        var access = (GuiAccess)gui;
        var params = access.liquidglass$poseAndClip(widget.getAlpha());
        var rect = new ScreenRectangle(widget.getX(), widget.getY(), w, h);
        var bounds = rect.transformMaxBounds(params.pose());
        if (params.scissor() != null) bounds = bounds.intersection(params.scissor());
        if (bounds == null) return;

        float dx = (float)pullX.x / 2, dy = (float)pullY.x / 2;
        int mx = mouse ? Math.round(gui.mouseX() - widget.getX() - w * 0.5f - dx) : Short.MIN_VALUE;
        // Without a pointer, the second component signals the keyboard focus ring.
        int my = mouse ? Math.round(gui.mouseY() - widget.getY() - h * 0.5f - dy) : (highlighted && active ? 1 : 0);
        float scale = (float)(1 + grow.x);
        // Pull keeps the original grab point. The highlight follows the cursor
        // in the moving glass's local coordinates and stays on its rim outside.
        if (mouse && held && !keyHeld) {
            if (fraction<0) {
                lightX=Math.clamp(mx/scale,-w*sx/2,w*sx/2);
                lightY=Math.clamp(my/scale,-h*sy/2,h*sy/2);
            } else if (thumbLit) {
                double rx=(66+56.5*press.x)*h/160, ry=(34+26*press.x)*h/160;
                lightX=(float)Math.clamp(gui.mouseX()-widget.getX()-thumbCenter(w,h),-rx,rx);
                lightY=(float)Math.clamp(gui.mouseY()-widget.getY()-0.75*h,-ry,ry);
            }
        }
        var quad = new GlassQuad(rect, params.pose(), params.scissor(), bounds,
            mx, my, fraction<0?(float)fraction:(float)value.x, (float)stretch, (float)press.x, dx, dy, sx, sy, (float)hoverX.x, (float)hoverY.x,
            lightX, lightY, (float)light.x, (float)glow.x, (float)spread.x, scale,
            widget.getAlpha() * (active ? 1f : 0.4f),Glass.style());
        access.liquidglass$state().addGuiElement(quad);
        if (fraction == -1) lastButtonQuad = quad;
        if (fraction < 0) {
            // Only the content follows this matrix. The shader keeps the round ends of the glass.
            float cx = widget.getX() + w * 0.5f, cy = widget.getY() + h * 0.5f;
            gui.pose().translate(cx + dx, cy + dy).scale(scale * sx, scale * sy).translate(-cx, -cy);
        }
    }

    /** Builds a matching foreground text-refraction overlay quad for the last drawn standard button. */
    public GlassQuad textLensQuad(float strength) {
        GlassQuad q = lastButtonQuad;
        if (q == null || strength <= 0f) return null;
        return new GlassQuad(
            q.rect(), q.pose(), q.scissorArea(), q.bounds(),
            Short.MIN_VALUE, 0, GlassQuad.TEXT_LENS, 0, q.press(),
            q.pullX(), q.pullY(), q.scaleX(), q.scaleY(),
            q.hoverX(), q.hoverY(), q.scaleX(), strength,
            0, 0, 0, q.grow(), q.opacity(), q.style()
        );
    }

    private static final class Spring {
        double x, v;

        void step(double target, double omega, double damping, double dt) {
            double d = x - target;
            double decay = omega * damping;
            double b = v + decay * d;
            double e = Math.exp(-decay * dt);
            if (damping == 1) {
                x = target + (d + b * dt) * e;
                v = (v - omega * b * dt) * e;
            } else {
                double wd = omega * Math.sqrt(1 - damping * damping);
                double cos = Math.cos(wd * dt), sin = Math.sin(wd * dt);
                double offset = (d * cos + b / wd * sin) * e;
                x = target + offset;
                v = e * (b * cos - wd * d * sin) - decay * offset;
            }
            double tolerance = Math.max(1, Math.abs(target));
            if (Math.abs(x - target) < 0.0005 * tolerance && Math.abs(v) < 0.005 * tolerance) {
                x = target;
                v = 0;
            }
        }
    }
}
