package dev.liquidglass.api;

import dev.liquidglass.GlassMotion;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** A standalone glass button, independent of the vanilla UI mod. */
public class GlassButton extends AbstractWidget implements Glass.Fonted {
    // Package-private so the internal GlassMotion type does not leak to subclasses in other mods.
    final GlassMotion motion = new GlassMotion();
    private final GlassSwap swap = new GlassSwap();
    protected boolean held;
    private final Runnable action;
    private Font customFont;

    public GlassButton(int x, int y, int width, int height, Component label, Runnable action) {
        super(x,y,width,height,label);
        this.action = action;
    }

    /** Returns this widget's explicit font, or falls back to Glass.font(). */
    public Font font() { return customFont!=null ? customFont : Glass.font(); }

    /** Sets a custom font for this widget. Pass null to follow Glass.font(). */
    public void setFont(Font font) { customFont = font; }

    public GlassButton withFont(Font font) { setFont(font); return this; }

    @Override public Font glassFont() { return customFont; }

    @Override public void onClick(MouseButtonEvent event, boolean twice) {
        held = true;
        motion.grab(this,event);
    }

    @Override public void onRelease(MouseButtonEvent event) {
        boolean activate = held && isActive() && areCoordinatesInRectangle(event.x(),event.y());
        held = false;
        if (activate) activate();
    }

    protected void activate() { action.run(); }

    @Override public boolean keyPressed(KeyEvent event) {
        if (!isActive() || !event.isSelection() || event.repeat()) return false;
        motion.keyDown();
        activate();
        return true;
    }

    @Override public boolean keyReleased(KeyEvent event) {
        if (event.isSelection()) motion.keyUp();
        return event.isSelection();
    }

    @Override public void setFocused(boolean focused) {
        super.setFocused(focused);
        if (!focused) {
            held = false;
            motion.keyUp();
        }
    }

    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor gui) {
        gui.pose().pushMatrix();
        motion.draw(gui,this,isHighlighted(),held,-1);
        Glass.withFont(font(), () -> contents(gui));
        gui.pose().popMatrix();
        handleCursor(gui);
    }

    protected void contents(GuiGraphicsExtractor gui) {
        swap.draw(gui,getMessage(),getX()+width/2,getY()+(height-8)/2);
    }

    @Override protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
