package dev.liquidglass.api;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.function.Consumer;

public final class GlassDateReel extends GlassButton {
    private LocalDateTime value;
    private final Consumer<LocalDateTime> change;
    private int column;
    private double drag, startTurn;
    private boolean moved;
    private final GlassLens[] drums = {new GlassLens(),new GlassLens(),new GlassLens(),new GlassLens(),new GlassLens()};
    private final int[] turns = new int[5];
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy MM dd HH mm");

    public GlassDateReel(int x,int y,int width,LocalDateTime value,Consumer<LocalDateTime> change) {
        super(x,y,width,20,Component.literal(value.format(FORMAT)),()->{});
        this.value = value;
        this.change = change;
    }
    public LocalDateTime value() { return value; }

    private void step(int n) {
        turns[column] += n;
        value = switch(column) {
            case 0 -> value.plusYears(n);
            case 1 -> value.withMonth(1+Math.floorMod(value.getMonthValue()-1+n,12));
            case 2 -> value.withDayOfMonth(1+Math.floorMod(value.getDayOfMonth()-1+n,value.toLocalDate().lengthOfMonth()));
            case 3 -> value.plusHours(n);
            default -> value.plusMinutes(n);
        };
        setMessage(Component.literal(value.format(FORMAT)));
        change.accept(value);
    }
    private void point(double x) { column = Math.clamp((int)((x-getX())*5/width),0,4); }
    @Override public boolean mouseScrolled(double x,double y,double sx,double sy) {
        point(x);
        step(sy>0?1:-1);
        return true;
    }
    @Override public void onClick(MouseButtonEvent e,boolean twice) {
        point(e.x());
        drag = e.y();
        startTurn = drums[column].position();
        moved = false;
        held = true;
    }
    @Override protected void onDrag(MouseButtonEvent e,double dx,double dy) {
        if (!held) return;
        moved |= Math.abs(drag-e.y())>=2;
        double position = startTurn+(drag-e.y())/21;
        int steps = (int)Math.round(position)-turns[column];
        if (steps!=0) step(steps);
        drums[column].place(position);
    }
    @Override public void onRelease(MouseButtonEvent e) {
        if (held && !moved) {
            int rows=(int)Math.round((e.y()-getY()-10)/12);
            if (rows!=0) step(rows);
        }
        held=false;
    }
    @Override protected void activate() { step(1); }
    @Override public boolean keyPressed(KeyEvent e) {
        if (e.isLeft() || e.isRight()) { column = Math.floorMod(column+(e.isRight()?1:-1),5); return true; }
        if (e.isUp() || e.isDown()) { step(e.isUp()?1:-1); return true; }
        return super.keyPressed(e);
    }
    private String entry(int i,int delta) {
        int n = switch(i) {
            case 0 -> value.getYear()+delta;
            case 1 -> 1+Math.floorMod(value.getMonthValue()-1+delta,12);
            case 2 -> 1+Math.floorMod(value.getDayOfMonth()-1+delta,value.toLocalDate().lengthOfMonth());
            case 3 -> Math.floorMod(value.getHour()+delta,24);
            default -> Math.floorMod(value.getMinute()+delta,60);
        };
        if (i==1 && Minecraft.getInstance().getLanguageManager().getSelected().startsWith("ja")) return n+"月";
        return n<10?"0"+n:Integer.toString(n);
    }

    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor gui) {
        int w = width/5, mid = getY()+10;
        gui.nextStratum();
        Glass.pill(gui,getX(),mid-5,width,10,Glass.light()?0x0f000000:0x35ffffff);
        if (isHighlighted()) gui.fill(getX()+column*w,mid+5,getX()+(column+1)*w,mid+6,-1);
        gui.enableScissor(getX(),mid-14,getRight(),mid+14);
        for (int i=0;i<5;i++) {
            double pos = (held && i==column ? drums[i].position() : drums[i].follow(turns[i]))-turns[i];
            int base = (int)Math.round(pos);
            for (int j=base-1;j<=base+1;j++) {
                double d = j-pos;
                float scale = (float)Math.max(0.5,1-Math.abs(d)*0.35);
                gui.pose().pushMatrix();
                gui.pose().translate(getX()+i*w+w/2f,mid+(float)d*12).scale(0.7f*scale,0.7f*scale);
                int alpha = (int)(255*Math.max(0.2,1-Math.abs(d)*0.5));
                Glass.centered(gui,Minecraft.getInstance().font,entry(i,j),0,-4,(alpha<<24)|(Glass.ink()&0xffffff));
                gui.pose().popMatrix();
            }
        }
        gui.disableScissor();
        handleCursor(gui);
    }
}
