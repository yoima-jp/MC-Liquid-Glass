package dev.liquidglass.api;

import dev.liquidglass.mixin.EditBoxAccess;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.components.EditBox;
import java.util.function.Consumer;

public class GlassInput extends EditBox implements Glass.Fonted {
    private final GlassLens drop = new GlassLens();
    private boolean customTextColor;
    private Font customFont;

    public GlassInput(int x,int y,int width,Component hint,Consumer<String> change) {
        this(x,y,width,hint,null,change);
    }

    public GlassInput(int x,int y,int width,Component hint,Font font,Consumer<String> change) {
        super(font!=null?font:Glass.font(),x+8,y+6,width-30,10,hint);
        this.customFont = font;
        setHint(hint);
        setBordered(false);
        customTextColor=false;
        setResponder(change);
    }

    public Font font() { return customFont!=null ? customFont : Glass.font(); }
    public GlassInput withFont(Font font) { setFont(font); return this; }
    @Override public Font glassFont() { return customFont; }

    /** Sets a custom font for this input. Pass null to follow Glass.font(). */
    public void setFont(Font font) {
        customFont = font;
        syncFont();
    }

    /** Keeps EditBox's internal font and horizontal scroll offset synchronized before input, editing, or rendering. */
    private Font syncFont() {
        var active = font();
        var access = (EditBoxAccess) this;
        if (access.liquidglass$font()!=active) {
            access.liquidglass$setFont(active);
            // Reset displayPos to 0 and iterate scrollTo until convergence (EditBoxScrollMixin prevents surrogate splits).
            access.liquidglass$setDisplayPos(0);
            int cursor = getCursorPosition();
            int prev = 0;
            int limit = getValue().length();
            for (int step = 0; step <= limit; step++) {
                access.liquidglass$scrollTo(cursor);
                int cur = access.liquidglass$displayPos();
                if (cur == prev) break;
                if (cur < prev) {
                    access.liquidglass$setDisplayPos(prev);
                    break;
                }
                prev = cur;
            }
            access.liquidglass$updateTextPosition();
        }
        return active;
    }

    @Override public void setTextColor(int color) {
        customTextColor=true;
        super.setTextColor(color);
    }

    @Override protected boolean areCoordinatesInRectangle(double x,double y) {
        return x>=getX()-8 && x<getRight()+22 && y>=getY()-6 && y<getY()+14;
    }

    @Override public void onClick(MouseButtonEvent e,boolean twice) {
        syncFont();
        if (e.x()>=getRight()+2 && !getValue().isEmpty()) setValue("");
        else super.onClick(e,twice);
    }

    @Override protected void onDrag(MouseButtonEvent e,double dx,double dy) {
        syncFont();
        super.onDrag(e,dx,dy);
    }

    @Override public boolean keyPressed(KeyEvent e) {
        syncFont();
        return super.keyPressed(e);
    }

    @Override public boolean charTyped(CharacterEvent e) {
        syncFont();
        return super.charTyped(e);
    }

    @Override public void insertText(String text) {
        syncFont();
        super.insertText(text);
    }

    @Override public void setValue(String value) {
        syncFont();
        super.setValue(value);
    }

    @Override public void extractWidgetRenderState(GuiGraphicsExtractor gui) {
        var activeFont = syncFont();
        boolean apart = !getValue().isEmpty();
        double gap = drop.follow(apart?1:0,apart?5:13,apart?0.72:0.7);
        Glass.droplet(gui,getX()-8,getY()-6,width+30,20,gap);
        if (gap>0.2) {
            int color=((int)(255*GlassLens.smooth(0.2,0.8,gap))<<24)|(Glass.ink()&0xffffff);
            Glass.centered(gui,activeFont,"×",getRight()+12,getY(),color);
        }
        drawText(gui);
    }

    protected void drawText(GuiGraphicsExtractor gui) {
        syncFont();
        if (!customTextColor) super.setTextColor(Glass.ink());
        super.extractWidgetRenderState(gui);
    }
}
