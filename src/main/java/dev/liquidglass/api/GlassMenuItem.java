package dev.liquidglass.api;

import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Immutable entry used by {@link GlassPopup}'s rich menu API. */
public final class GlassMenuItem {
    @FunctionalInterface public interface Icon {
        void draw(GuiGraphicsExtractor gui, int cx, int cy, int color);
    }

    private final Component label;
    private final Runnable onSelect;
    private final List<GlassMenuItem> children;
    private final Icon icon;
    private final boolean separator, destructive, checked, enabled, keepOpen;

    private GlassMenuItem(Component label, Runnable onSelect, List<GlassMenuItem> children, Icon icon,
                          boolean separator, boolean destructive, boolean checked, boolean enabled, boolean keepOpen) {
        this.label=label; this.onSelect=onSelect; this.children=List.copyOf(children); this.icon=icon;
        this.separator=separator; this.destructive=destructive; this.checked=checked; this.enabled=enabled; this.keepOpen=keepOpen;
    }
    public static GlassMenuItem action(Component label, Runnable onSelect) { return new GlassMenuItem(label,onSelect,List.of(),null,false,false,false,true,false); }
    public static GlassMenuItem action(String label, Runnable onSelect) { return action(Component.literal(label),onSelect); }
    public static GlassMenuItem submenu(Component label, List<GlassMenuItem> children) { return new GlassMenuItem(label,null,children,null,false,false,false,true,false); }
    public static GlassMenuItem submenu(String label, List<GlassMenuItem> children) { return submenu(Component.literal(label),children); }
    public static GlassMenuItem separator() { return new GlassMenuItem(Component.empty(),null,List.of(),null,true,false,false,false,false); }
    private GlassMenuItem copy(Icon i,boolean d,boolean c,boolean e,boolean k) { return separator?this:new GlassMenuItem(label,onSelect,children,i,false,d,c,e,k); }
    public GlassMenuItem withIcon(Icon value) { return copy(value,destructive,checked,enabled,keepOpen); }
    public GlassMenuItem withGlyph(String glyph) { return withIcon((g,x,y,color)->Glass.centered(g,Glass.font(),glyph,x,y-4,color)); }
    public GlassMenuItem withDestructive(boolean value) { return copy(icon,value,checked,enabled,keepOpen); }
    public GlassMenuItem withChecked(boolean value) { return copy(icon,destructive,value,enabled,keepOpen); }
    public GlassMenuItem withEnabled(boolean value) { return copy(icon,destructive,checked,value,keepOpen); }
    public GlassMenuItem withKeepOpen(boolean value) { return copy(icon,destructive,checked,enabled,value); }
    public boolean isSeparator() { return separator; }
    public boolean isSubmenu() { return !children.isEmpty(); }
    public Component label() { return label; }
    public Icon icon() { return icon; }
    public boolean destructive() { return destructive; }
    public boolean checked() { return checked; }
    public boolean enabled() { return enabled; }
    public boolean keepOpen() { return keepOpen; }
    public Runnable onSelect() { return onSelect; }
    public List<GlassMenuItem> children() { return children; }
}
