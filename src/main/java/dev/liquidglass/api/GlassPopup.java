package dev.liquidglass.api;

import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;

/** Popup opened by a widget on any Minecraft screen. */
public class GlassPopup extends Screen implements Glass.Styled, Glass.Fonted {
    private static final int MENU_PAD = 3, MENU_ROW_H = 20, MENU_SEP_H = 7, MENU_HEADER_H = 27, MENU_RADIUS = 12;
    @Override public GlassStyle glassStyle() {
        return parent instanceof Glass.Styled s ? s.glassStyle() : Glass.defaultStyle();
    }

    @Override public Font glassFont() {
        if (anchor instanceof Glass.Fonted af && af.glassFont()!=null) return af.glassFont();
        if (parent instanceof Glass.Fonted pf && pf.glassFont()!=null) return pf.glassFont();
        return Glass.customDefaultFont();
    }

    public enum Kind { SELECT, DROPDOWN, MENU, POPOVER, DIALOG, SEARCH, ACCORDION }
    public enum SubmenuStyle {
        /**
         * Opens submenus beside the parent row as a separate glass card (matches upstream glass-menu.tsx).
         * Hovering a row opens its submenu, see {@link GlassPopup#withHoverSubmenus}.
         */
        SIDE,
        /** Opens submenus as a layered sheet overlapping the parent menu (iOS 26 style). */
        INLINE
    }
    private final Screen parent;
    private final AbstractWidget anchor;
    private final Kind kind;
    private final List<String> items;
    private final List<Component> itemComponents;
    private List<GlassMenuItem> menuItems;
    private boolean legacyMenuWidth;
    private SubmenuStyle submenuStyle = SubmenuStyle.SIDE;
    private final List<MenuLayer> menuStack = new java.util.ArrayList<>();
    private Runnable pendingAction;
    // Target under the left button, activated on release only while the pointer is still on it (like GlassButton).
    // The layer itself is kept, not its depth: a closing submenu can leave the stack while the button is held.
    private MenuLayer pressedLayer;
    private int pressedRow = -1;
    private boolean pressedHeader, pressedParentPop;
    // The press also grabs the glass, on any part of the panel. Displacement is measured from the grab point rather
    // than from the panel edge, so the glass already gives way while the pointer is still inside.
    private boolean pulling;
    private double grabX, grabY, dragX, dragY;
    // SIDE hover. Long enough to pass over a row without opening it, short enough to feel immediate.
    private static final long HOVER_DELAY_NANOS = 90_000_000L;
    // A pointer resting this long inside the safe triangle has chosen the row under it, not the submenu.
    private static final long AIM_TIMEOUT_NANOS = 280_000_000L;
    private boolean hoverSubmenus = true;
    // NaN until the mouse is used, and again after each key, so a pointer left lying on a row cannot undo keyboard
    // navigation, and after a cancelled press or a choice in a submenu, so the menu does not change on its own.
    // NaN fails every bounds check, but stepSideHover still has to skip it: it would clear the highlight.
    private double pointerX = Double.NaN, pointerY = Double.NaN;
    private MenuLayer hoverLayer;
    private int hoverRow;
    private long hoverSince;
    // Safe triangle from the point where the pointer left the parent row to the facing edge of its submenu.
    // One is enough at any depth: the pointer can only be leaving one parent row at a time.
    private boolean aimActive;
    private int aimDepth;
    private double aimX, aimY;
    private long aimLastMoveNanos;
    private static final class MenuLayer {
        final List<GlassMenuItem> entries;
        final GlassMenuItem headerItem;
        final int parentRowIndex;
        // The same kind of spring that carries the root menu, so a submenu swells and settles like the other glass.
        // Its position and speed survive a change of direction, so an interrupted transition never jumps.
        final GlassLens subPace = new GlassLens();
        final GlassLens pullX = new GlassLens(), pullY = new GlassLens();
        double contentOpacity;
        int x, y, w, h, highlight = -1, scrollOffset;
        boolean hasIcons, closingSub, fullClosing, headerHovered, openedLeft;
        MenuLayer(List<GlassMenuItem> entries, GlassMenuItem header, int parentRowIndex) {
            this.entries = List.copyOf(entries);
            this.headerItem = header;
            this.parentRowIndex = parentRowIndex;
            // An unplaced GlassLens jumps straight to its first target, which would skip the opening.
            subPace.place(0);
            pullX.place(0);
            pullY.place(0);
        }

        void step(boolean inline, double dt) {
            double period, zeta;
            if (fullClosing) { period = 0.22; zeta = 0.95; }
            else if (closingSub) { period = inline ? 0.34 : 0.30; zeta = 0.92; }
            else { period = inline ? 0.50 : 0.46; zeta = inline ? 0.78 : 0.76; }
            subPace.follow(closingSub ? 0 : 1, 2 * Math.PI / period, zeta);
            double follows = GlassLens.smooth(0.28, 0.78, shown());
            // Closing clears the text ahead of the glass, as in the root menu. The opening limit is faster than the
            // spring itself: it only matters when a closing submenu reopens after its text has already gone.
            contentOpacity = closingSub ? Math.min(follows, Math.max(0, contentOpacity - dt / 0.10))
                : Math.min(follows, contentOpacity + dt / 0.05);
        }

        /** Progress for alpha, radius and focus. Bounds use the raw position instead, whose overshoot is the bounce. */
        double shown() { return Math.clamp(subPace.position(), 0, 1); }

        boolean gone() {
            double p = shown();
            return closingSub && (p <= 0.01 || p <= 0.015 && Math.abs(subPace.speed()) <= 0.15);
        }
    }
    private final IntConsumer action;
    private int x,y,w,h,first,highlight;
    private long start, closing;
    private int picked = -1;
    private String query = "";
    private List<Integer> matches;
    private GlassInput input;
    private int expanded = -1;
    private final List<AccordionFace> faces = new java.util.ArrayList<>();
    private int closedHeight;
    private double cardTop, cardHeight;
    private final GlassLens searchHeight = new GlassLens();
    private boolean searchUpward;
    private int searchInputY;
    private double[] searchOrigin;
    private float opacity = 1;
    private final GlassLens pace=new GlassLens(), edge=new GlassLens(), size=new GlassLens(),
        across=new GlassLens(), breadth=new GlassLens();
    private long lastStep;
    private double listTime;
    private record StretchFrame(double time,double open,double bridge,double recoil,double reveal) {}
    private final List<StretchFrame> openingFrames=new java.util.ArrayList<>();
    private double rewind;
    private boolean pushed;

    private StretchFrame stretchFrame(boolean opening,double dt) {
        if (opening) {
            double p=pace.follow(1,11,1);
            double b=Math.clamp(edge.follow(p<0.1?1:0,p<0.1?28:snapped?16:5.6,1),0,1.1);
            // The trigger compresses when the panel pushes out and again when the neck breaks.
            if (!pushed && p>0.02) {
                pushed=true;
                breadth.kick(0.5);
            }
            double recoil=Math.round(breadth.follow(0,4/Math.sqrt(6),0.999)*128)/128.0;
            if (p>0.85) listTime+=dt;
            // Keep the actual path, but never accumulate frames while the popup is idle.
            double shown=Math.min(rows(),items.size())*0.06+0.22;
            if (openingFrames.isEmpty() || openingFrames.getLast().open()<0.995 ||
                    openingFrames.getLast().bridge()>0.02 || openingFrames.getLast().reveal()<shown) {
                rewind+=dt;
                openingFrames.add(new StretchFrame(rewind,p,b,recoil,listTime));
            }
            return new StretchFrame(rewind,p,b,recoil,listTime);
        }
        rewind=Math.max(0,rewind-dt*26/11);
        while (openingFrames.size()>1 && openingFrames.get(openingFrames.size()-2).time()>=rewind)
            openingFrames.removeLast();
        if (openingFrames.isEmpty() || rewind==0) return new StretchFrame(0,0,0,0,0);
        var a=openingFrames.size()==1?new StretchFrame(0,0,0,0,0):openingFrames.get(openingFrames.size()-2);
        var b=openingFrames.getLast();
        double t=(rewind-a.time())/Math.max(0.0001,b.time()-a.time());
        return new StretchFrame(rewind,a.open()+(b.open()-a.open())*t,
                a.bridge()+(b.bridge()-a.bridge())*t,a.recoil()+(b.recoil()-a.recoil())*t,a.reveal()+(b.reveal()-a.reveal())*t);
    }
    private boolean landed, joined, snapped;

    private boolean grows() { return kind==Kind.MENU; }
    private boolean morphs() { return kind==Kind.POPOVER || kind==Kind.ACCORDION; }
    private boolean stretches() { return kind==Kind.SELECT || kind==Kind.DROPDOWN; }
    private String completion = "";
    private Component completionComponent = Component.empty();
    private String category = "";

    public GlassPopup(Screen parent, AbstractWidget anchor, Kind kind, List<String> items, IntConsumer action) {
        this(parent,anchor,anchor.getMessage(),kind,items.stream().<Component>map(Component::literal).toList(),action);
    }

    private GlassPopup(Screen parent, AbstractWidget anchor, Component title, Kind kind, List<Component> components, IntConsumer action) {
        super(title);
        this.parent = parent;
        this.anchor = anchor;
        this.kind = kind;
        this.itemComponents = List.copyOf(components);
        this.items = this.itemComponents.stream().map(Component::getString).toList();
        this.action = action;
        if (kind==Kind.ACCORDION) for (Component item:this.itemComponents) faces.add(new AccordionFace(item));
        if (kind==Kind.MENU && !this.itemComponents.isEmpty()) {
            this.menuItems = java.util.stream.IntStream.range(0, this.itemComponents.size())
                .mapToObj(index -> GlassMenuItem.action(this.itemComponents.get(index), () -> action.accept(index))).toList();
            this.legacyMenuWidth = true;
            this.menuStack.add(new MenuLayer(menuItems, null, -1));
        }
    }

    public static GlassPopup ofComponents(Screen parent, AbstractWidget anchor, Kind kind, List<Component> items, IntConsumer action) {
        return new GlassPopup(parent,anchor,anchor.getMessage(),kind,items,action);
    }

    public static GlassButton menuTrigger(int x,int y,int width,Component label,List<GlassMenuItem> items) {
        return menuTrigger(x,y,width,label,items,SubmenuStyle.SIDE);
    }

    public static GlassButton menuTrigger(int x,int y,int width,Component label,List<GlassMenuItem> items,SubmenuStyle submenuStyle) {
        return new GlassButton(x,y,width,24,label,()->{}) {
            @Override protected void activate() { GlassPopup.openMenu(Minecraft.getInstance().gui.screen(),this,items,submenuStyle); }
            @Override protected void extractWidgetRenderState(GuiGraphicsExtractor gui) {
                if (Minecraft.getInstance().gui.screen() instanceof GlassPopup p && p.anchor==this) return;
                super.extractWidgetRenderState(gui);
            }
        };
    }

    public static GlassPopup openMenu(Screen parent,AbstractWidget anchor,List<GlassMenuItem> items) {
        return openMenu(parent,anchor,items,SubmenuStyle.SIDE);
    }

    public static GlassPopup openMenu(Screen parent,AbstractWidget anchor,List<GlassMenuItem> items,SubmenuStyle submenuStyle) {
        GlassPopup popup=new GlassPopup(parent,anchor,anchor.getMessage(),Kind.MENU,List.of(),i->{ });
        popup.submenuStyle = submenuStyle;
        popup.menuItems=List.copyOf(items);
        popup.menuStack.add(new MenuLayer(items,null,-1));
        Minecraft.getInstance().gui.setScreen(popup);
        return popup;
    }

    /** Whether hovering a row opens its submenu (default). SIDE only: INLINE submenus always need a click. */
    public GlassPopup withHoverSubmenus(boolean enabled) {
        hoverSubmenus = enabled;
        return this;
    }

    private int entryHeight(GlassMenuItem item) { return item.isSeparator() ? MENU_SEP_H : MENU_ROW_H; }

    private int menuHeight(MenuLayer layer) {
        boolean showHeader = submenuStyle == SubmenuStyle.INLINE && layer.headerItem != null;
        int n = MENU_PAD * 2 + (showHeader ? MENU_HEADER_H : 0);
        // String-list menus keep the six-row cap they had before sharing this renderer. The rest scrolls.
        if (legacyMenuWidth) n = MENU_PAD * 2 + MENU_ROW_H * Math.min(6, layer.entries.size());
        else n += contentHeight(layer);
        return Math.min(height - 16, n);
    }

    private void layoutMenu(MenuLayer layer, int depth) {
        var font = Glass.font();
        layer.hasIcons = layer.entries.stream().anyMatch(i -> i.icon() != null);
        int max = 88;
        boolean showHeader = submenuStyle == SubmenuStyle.INLINE && layer.headerItem != null;
        if (showHeader) {
            int hw = (layer.headerItem.icon() != null ? 26 : 11) + font.width(layer.headerItem.label()) + 24;
            max = Math.max(max, hw);
        }
        for (var item : layer.entries) {
            if (item.isSeparator()) continue;
            int rw = (layer.hasIcons ? 26 : 11) + font.width(item.label()) + ((item.isSubmenu() || item.checked()) ? 24 : 12);
            max = Math.max(max, rw);
        }
        int cap = Math.min(width - 16, 200);
        layer.w = legacyMenuWidth && depth == 0 ? Math.min(width - 16, 88) : Math.clamp(max, Math.min(88, cap), cap);
        if (depth > 0 && submenuStyle == SubmenuStyle.INLINE) layer.w = Math.min(cap, Math.max(menuStack.get(depth - 1).w, layer.w));
        layer.h = menuHeight(layer);
        if (depth == 0) {
            layer.x = Math.clamp(anchor.getX(), 8, width - layer.w - 8);
            int below = anchor.getBottom() + 4;
            layer.y = below + layer.h <= height - 8 ? below : Math.clamp(anchor.getY() - layer.h - 4, 8, height - layer.h - 8);
        } else {
            MenuLayer parentLayer = menuStack.get(depth - 1);
            if (submenuStyle == SubmenuStyle.SIDE) {
                int rightX = parentLayer.x + parentLayer.w + 6;
                int leftX = parentLayer.x - layer.w - 6;
                if (rightX + layer.w <= width - 8) { layer.x = rightX; layer.openedLeft = false; }
                else if (leftX >= 8) { layer.x = leftX; layer.openedLeft = true; }
                else { layer.x = Math.clamp(rightX, 8, width - layer.w - 8); layer.openedLeft = layer.x < parentLayer.x; }
                layer.y = Math.clamp(rowYOf(parentLayer, layer.parentRowIndex) - MENU_PAD, 8, height - layer.h - 8);
            } else {
                layer.x = Math.clamp(parentLayer.x, 8, width - layer.w - 8);
                layer.y = Math.clamp(parentLayer.y + 24, 8, height - layer.h - 8);
            }
        }
    }

    private int contentHeight(MenuLayer l) { return l.entries.stream().mapToInt(this::entryHeight).sum(); }
    private boolean hasHeader(MenuLayer l) { return submenuStyle == SubmenuStyle.INLINE && l.headerItem != null; }
    private int listTop(MenuLayer l) { return l.y + MENU_PAD + (hasHeader(l) ? MENU_HEADER_H : 0); }
    private int listBottom(MenuLayer l) { return l.y + l.h - MENU_PAD; }

    private void scrollMenu(MenuLayer l, int offset) {
        l.scrollOffset = Math.clamp(offset, Math.min(0, listBottom(l) - listTop(l) - contentHeight(l)), 0);
    }

    /** Deepest layer that still takes input. A retracting submenu is only drawn. */
    private int activeDepth() {
        int d = menuStack.size() - 1;
        while (d > 0 && menuStack.get(d).closingSub) d--;
        return d;
    }

    /** The submenu opened from this layer, unless it is already retracting. */
    private MenuLayer openChild(int depth) {
        return depth + 1 < menuStack.size() && !menuStack.get(depth + 1).closingSub ? menuStack.get(depth + 1) : null;
    }

    private int menuLayerAt(double mx, double my) {
        for (int d = activeDepth(); d >= 0; d--) {
            MenuLayer l = menuStack.get(d);
            if (mx >= l.x && mx < l.x + l.w && my >= l.y && my < l.y + l.h) return d;
        }
        return -1;
    }

    private boolean overHeader(MenuLayer l, double mx, double my) {
        return hasHeader(l) && mx >= l.x + MENU_PAD && mx < l.x + l.w - MENU_PAD
            && my >= l.y + MENU_PAD && my < l.y + MENU_PAD + MENU_ROW_H;
    }

    private static boolean selectable(MenuLayer l, int index) {
        return index >= 0 && index < l.entries.size() && l.entries.get(index).enabled() && !l.entries.get(index).isSeparator();
    }

    private static int firstSelectable(MenuLayer l) {
        for (int i = 0; i < l.entries.size(); i++) if (selectable(l, i)) return i;
        return -1;
    }

    private static int lastSelectable(MenuLayer l) {
        for (int i = l.entries.size() - 1; i >= 0; i--) if (selectable(l, i)) return i;
        return -1;
    }

    private int menuRowAt(MenuLayer l, double mx, double my) {
        int listTop = listTop(l);
        if (mx < l.x + MENU_PAD || mx >= l.x + l.w - MENU_PAD || my < listTop || my >= listBottom(l)) return -1;
        int yy = listTop + l.scrollOffset;
        for (int i = 0; i < l.entries.size(); i++) {
            int rh = entryHeight(l.entries.get(i));
            if (my < yy + rh) return i;
            yy += rh;
        }
        return -1;
    }

    private int rowYOf(MenuLayer l, int index) {
        int y = listTop(l) + l.scrollOffset;
        for (int i = 0; i < index && i < l.entries.size(); i++) y += entryHeight(l.entries.get(i));
        return y;
    }

    private void pushSubmenu(int index, GlassMenuItem item, boolean keyboard) {
        MenuLayer child = new MenuLayer(item.children(), item, index);
        // Enter must work right after a keyboard open. With a mouse nothing is highlighted until it moves.
        if (keyboard) child.highlight = firstSelectable(child);
        // Key-driven changes skip the motion, like the root popup (see init and onClose).
        if (keyboard) {
            child.subPace.place(1);
            child.contentOpacity = 1;
        }
        menuStack.add(child);
        layoutMenu(child, menuStack.size() - 1);
    }

    private void popSubmenu(boolean keyboard) {
        int d = activeDepth();
        if (d > 0) closeSubmenus(d, keyboard);
    }

    private void closeSubmenus(int from, boolean keyboard) {
        if (keyboard) while (menuStack.size() > from) menuStack.removeLast();
        else for (int d = from; d < menuStack.size(); d++) menuStack.get(d).closingSub = true;
    }

    private void activateMenu(int depth, int index, boolean keyboard) {
        MenuLayer layer = menuStack.get(depth);
        if (!selectable(layer, index)) return;
        GlassMenuItem item = layer.entries.get(index);
        MenuLayer open = openChild(depth);
        if (item.isSubmenu() && open != null && open.parentRowIndex == index) {
            // Hover has usually opened the submenu just before a habitual click lands. Toggling would close it again.
            if (!keyboard && submenuStyle == SubmenuStyle.SIDE && hoverSubmenus) return;
            closeSubmenus(depth + 1, keyboard);
            return;
        }
        // Pressing the row of a submenu that is still retracting turns it around where it is.
        if (!keyboard && item.isSubmenu() && depth + 1 < menuStack.size() && menuStack.get(depth + 1).parentRowIndex == index) {
            while (menuStack.size() > depth + 2) menuStack.removeLast();
            MenuLayer child = menuStack.get(depth + 1);
            child.closingSub = false;
            child.highlight = -1;
            child.headerHovered = false;
            return;
        }
        if (depth > 0 && !item.isSubmenu() && !item.keepOpen()) {
            // Only the submenu goes away, so several settings can be changed without reopening the menu.
            closeSubmenus(depth, keyboard);
            // The pointer now rests where the submenu was. A hover left over from before must not open anything there.
            clearSideHover();
            // Keys continue from the row that led here. The mouse gets its highlight back when it moves.
            menuStack.get(depth - 1).highlight = keyboard ? layer.parentRowIndex : -1;
            // Last, because the action may open another screen or close this menu.
            if (item.onSelect() != null) item.onSelect().run();
            return;
        }
        // Also drops a sibling that is still retracting, so the new layer lands directly above its parent.
        while (menuStack.size() > depth + 1) menuStack.removeLast();
        if (item.isSubmenu()) {
            pushSubmenu(index, item, keyboard);
            return;
        }
        if (item.keepOpen()) {
            if (item.onSelect() != null) item.onSelect().run();
            return;
        }
        pendingAction = item.onSelect();
        onClose();
    }

    private void clearSideHover() {
        aimActive = false;
        hoverLayer = null;
        pointerX = pointerY = Double.NaN;
    }

    /** Runs every frame as well: both the hover delay and the triangle timeout have to expire under a still pointer. */
    private void stepSideHover(long now) {
        if (submenuStyle != SubmenuStyle.SIDE || closing != 0 || pressedLayer != null || Double.isNaN(pointerX)
            || minecraft.getLastInputType().isKeyboard()) return;
        updateSideHover(now, false);
    }

    private void updateSideHover(long now, boolean moved) {
        int over = menuLayerAt(pointerX, pointerY);
        int row = over < 0 ? -1 : menuRowAt(menuStack.get(over), pointerX, pointerY);
        boolean aiming = hoverSubmenus && updateAim(over, row, now, moved);
        for (int d = 0; d < menuStack.size(); d++) {
            MenuLayer layer = menuStack.get(d), child = openChild(d);
            if (child != null && (d != over || aiming)) layer.highlight = child.parentRowIndex;
            else if (d == over) layer.highlight = selectable(layer, row) ? row : -1;
            else if (d > over) layer.highlight = -1;
        }
        if (!hoverSubmenus) return;
        MenuLayer layer = aiming || over < 0 ? null : menuStack.get(over);
        boolean changes = false, submenu = false;
        if (layer != null && selectable(layer, row)) {
            MenuLayer child = openChild(over);
            submenu = layer.entries.get(row).isSubmenu();
            changes = submenu ? child == null || child.parentRowIndex != row : child != null;
        }
        // Leaving the panels changes nothing, so the pointer may also take a detour around them into the submenu.
        if (!changes) {
            hoverLayer = null;
            return;
        }
        if (hoverLayer != layer || hoverRow != row) {
            hoverLayer = layer;
            hoverRow = row;
            hoverSince = now;
            return;
        }
        if (now - hoverSince < HOVER_DELAY_NANOS) return;
        hoverLayer = null;
        if (submenu) {
            activateMenu(over, row, false);
            // Arm the triangle now: the next mouse event may already be off the row.
            updateAim(over, row, now, false);
        } else closeSubmenus(over + 1, false);
    }

    /** Returns whether the open submenu is kept because the pointer is on its parent row or heading for it. */
    private boolean updateAim(int over, int row, long now, boolean moved) {
        MenuLayer child = over < 0 ? null : openChild(over);
        if (child != null && row == child.parentRowIndex) {
            aimActive = true;
            aimDepth = over;
            // Slightly behind the pointer, or the triangle would have no width where the pointer leaves the row.
            aimX = pointerX + (child.openedLeft ? 4 : -4);
            aimY = pointerY;
            aimLastMoveNanos = now;
            return true;
        }
        // Reaching the submenu, or falling back to a shallower layer, ends the journey.
        child = aimActive && (over < 0 || over == aimDepth) ? openChild(aimDepth) : null;
        if (moved) aimLastMoveNanos = now;
        // The apex stays where the pointer left the row. Moving it along would narrow the triangle to nothing.
        aimActive = child != null && now - aimLastMoveNanos < AIM_TIMEOUT_NANOS
            && inSafeTriangle(pointerX, pointerY, aimX, aimY, child);
        return aimActive;
    }

    private static boolean inSafeTriangle(double mx, double my, double ax, double ay, MenuLayer child) {
        double edgeX = child.openedLeft ? child.x + child.w : child.x;
        double yTop = child.y - 6, yBot = child.y + child.h + 6;
        double ab = cross(ax, ay, edgeX, yTop, mx, my);
        double bc = cross(edgeX, yTop, edgeX, yBot, mx, my);
        double ca = cross(edgeX, yBot, ax, ay, mx, my);
        // Either winding: the triangle is mirrored when the submenu opens to the left.
        return ab >= 0 && bc >= 0 && ca >= 0 || ab <= 0 && bc <= 0 && ca <= 0;
    }

    private static double cross(double x0, double y0, double x1, double y1, double px, double py) {
        return (x1 - x0) * (py - y0) - (y1 - y0) * (px - x0);
    }

    private void clearMenuPress() {
        pressedLayer = null;
        pressedRow = -1;
        pressedHeader = pressedParentPop = pulling = false;
    }

    private void pressMenu(double mx, double my) {
        clearMenuPress();
        int active = activeDepth(), d = menuLayerAt(mx, my);
        pressedParentPop = submenuStyle == SubmenuStyle.INLINE && d < active;
        MenuLayer l = menuStack.get(d);
        // Separators, disabled rows and the padding have nothing to activate, but the glass can still be pulled there.
        pressedLayer = l;
        grabX = dragX = mx;
        grabY = dragY = my;
        pulling = true;
        if (pressedParentPop) return;
        int row = menuRowAt(l, mx, my);
        if (overHeader(l, mx, my)) pressedHeader = true;
        else if (selectable(l, row)) pressedRow = row;
    }

    private void dragMenu(double mx, double my) {
        if (!pulling) return;
        dragX = mx;
        dragY = my;
        // Hovering is paused while a panel is held. The highlight only tells whether releasing here would activate.
        pressedLayer.highlight = pressedRow >= 0 && menuRowAt(pressedLayer, mx, my) == pressedRow ? pressedRow : -1;
        pressedLayer.headerHovered = pressedHeader && overHeader(pressedLayer, mx, my);
    }

    private void releaseMenu(double mx, double my) {
        MenuLayer pressed = pressedLayer;
        int row = pressedRow;
        boolean header = pressedHeader, parentPop = pressedParentPop;
        // Clear first: the action may run arbitrary code or open another screen.
        clearMenuPress();
        if (pressed == null || closing != 0) return;
        // A cancelled drag often ends on an unrelated row. Hovering resumes with the next movement, not under a
        // pointer that merely let go there, or springing back would also switch the submenu.
        hoverLayer = null;
        pointerX = pointerY = Double.NaN;
        int active = activeDepth(), d = menuLayerAt(mx, my);
        if (d < 0) return;
        if (parentPop) {
            if (d < active && menuStack.get(d) == pressed) popSubmenu(false);
        } else if (menuStack.get(d) == pressed) {
            if (header) {
                if (overHeader(pressed, mx, my)) popSubmenu(false);
            } else if (row >= 0 && menuRowAt(pressed, mx, my) == row) {
                pointerX = mx;
                pointerY = my;
                // A choice in a submenu clears the pointer again.
                activateMenu(d, row, false);
                if (submenuStyle == SubmenuStyle.SIDE && hoverSubmenus && !Double.isNaN(pointerX))
                    updateAim(d, row, System.nanoTime(), false);
            }
        }
    }

    /**
     * One layer as drawn this frame. The glass and the text are separate passes, and both must use the same bounds.
     * scale acts about (pivotX, pivotY) on the whole layer; zoom, ride and blur only bring its contents into focus.
     * stretch and shift are the pull: screen = point * stretch + shift. The bounds already include it, the contents
     * still have to apply it.
     */
    private record LayerFrame(double left, double top, double right, double bottom, double radius,
                              double frost, double panelAlpha, double contentAlpha,
                              double pivotX, double pivotY, double scale, double zoom, double ride, double blur,
                              double stretchX, double stretchY, double shiftX, double shiftY) {
        LayerFrame(double left, double top, double right, double bottom, double radius,
                   double frost, double panelAlpha, double contentAlpha,
                   double pivotX, double pivotY, double scale, double zoom, double ride, double blur) {
            this(left, top, right, bottom, radius, frost, panelAlpha, contentAlpha,
                pivotX, pivotY, scale, zoom, ride, blur, 1, 1, 0, 0);
        }

        /** Moves and stretches the finished frame about its centre. The radius stays, so the corners remain round. */
        LayerFrame pulled(double px, double py, double sx, double sy) {
            double dx = (left + right) / 2 * (1 - sx) + px, dy = (top + bottom) / 2 * (1 - sy) + py;
            return new LayerFrame(left * sx + dx, top * sy + dy, right * sx + dx, bottom * sy + dy, radius,
                frost, panelAlpha, contentAlpha, pivotX, pivotY, scale, zoom, ride, blur, sx, sy, dx, dy);
        }
    }

    /** The same soft limit, stretch and rebound as a pulled button, see GlassMotion.pull. */
    private LayerFrame pull(MenuLayer l, LayerFrame f) {
        boolean held = pulling && pressedLayer == l && closing == 0 && !l.closingSub;
        double px = pullAxis(l.pullX, held ? dragX - grabX : 0, l.w, held);
        double py = pullAxis(l.pullY, held ? dragY - grabY : 0, l.h, held);
        // At rest the text has to sit exactly on the pixel grid.
        if (px == 0 && py == 0 && l.pullX.speed() == 0 && l.pullY.speed() == 0) return f;
        double kx = pullStretch(l.pullX, l.w), ky = pullStretch(l.pullY, l.h);
        // Growing along one axis thins the other, as if the glass kept its volume.
        return f.pulled(px, py, kx / Math.sqrt(ky), ky / Math.sqrt(kx));
    }

    private static double pullAxis(GlassLens spring, double offset, int size, boolean held) {
        double limit = Math.min(10, 3 + 0.04 * size);
        double target = offset * 0.30 / (1 + Math.abs(offset) * 0.30 / limit);
        double at = spring.follow(target, 2 * Math.PI / (held ? 0.20 : 0.46), held ? 0.92 : 0.54);
        // Too small to see, but enough to keep the text resampled off the pixel grid.
        if (!held && Math.abs(at) < 0.02 && Math.abs(spring.speed()) < 0.05) spring.place(0);
        return spring.position();
    }

    private static double pullStretch(GlassLens spring, int size) {
        return 1 + Math.min(0.08, 0.35 * Math.abs(spring.position()) / Math.max(size, 1) + 0.00018 * Math.abs(spring.speed()));
    }

    /** Top of the row a submenu grows out of. */
    private double originY(MenuLayer parentLayer, MenuLayer l) {
        if (l.parentRowIndex >= 0 && l.parentRowIndex < parentLayer.entries.size()) {
            int rowY = rowYOf(parentLayer, l.parentRowIndex);
            // A row scrolled out of view cannot be the visible source of the panel.
            if (rowY + MENU_ROW_H > listTop(parentLayer) && rowY < listBottom(parentLayer)) return rowY;
        }
        return l.y;
    }

    /** Swells the card out of the pressed row, from the edge that faces the parent menu. */
    private LayerFrame sideFrame(MenuLayer parentLayer, MenuLayer l) {
        double p = Math.max(0, l.subPace.position()), shown = l.shown(), originY = originY(parentLayer, l);
        double wide = Math.max(8, l.w * (0.18 + 0.82 * p));
        double left = l.openedLeft ? l.x + l.w - wide : l.x;
        double top = originY + (l.y - originY) * p;
        double bottom = originY + MENU_ROW_H + (l.y + l.h - originY - MENU_ROW_H) * p;
        double tall = Math.max(8, bottom - top);
        return new LayerFrame(left, top, left + wide, top + tall, Math.min(MENU_RADIUS, Math.min(wide, tall) * 0.5),
            1, GlassLens.smooth(0, 0.25, shown), l.contentOpacity,
            l.x + l.w / 2.0, l.y, 1, submenuZoom(0.18, shown), 0, 3.5 * (1 - l.contentOpacity));
    }

    /** Grows the sheet out of the row that opened it. cover is the progress of the sheet lying on top of this one. */
    private LayerFrame inlineFrame(MenuLayer parentLayer, MenuLayer l, double cover) {
        double p = Math.max(0, l.subPace.position()), shown = l.shown(), originY = originY(parentLayer, l);
        double back = 1 - 0.03 * cover, cx = l.x + l.w / 2.0;
        double top = originY + (l.y - originY) * p;
        double bottom = originY + MENU_ROW_H + (l.y + l.h - originY - MENU_ROW_H) * p;
        double tall = Math.max(8, bottom - top) * back, half = l.w * (0.92 + 0.08 * p) * back / 2;
        return new LayerFrame(cx - half, top, cx + half, top + tall, Math.min(MENU_RADIUS, Math.min(half * 2, tall) * 0.5),
            1, GlassLens.smooth(0, 0.28, shown), l.contentOpacity * (1 - 0.55 * cover),
            cx, l.y, back, submenuZoom(0.16, shown), 0, 3.5 * (1 - l.contentOpacity));
    }

    private static double submenuZoom(double amount, double shown) {
        return 1 + amount * Math.pow(1 - Math.clamp((shown - 0.35) / 0.65, 0, 1), 1.5);
    }

    private void renderRichMenu(GuiGraphicsExtractor gui, double dt, double rootAlpha, double rootZoom, double rootRide, double rootBlur,
                                double mx, double my, double hw, double hh, double radius) {
        boolean inline = submenuStyle == SubmenuStyle.INLINE;
        for (int d = 1; d < menuStack.size(); d++) menuStack.get(d).step(inline, dt);
        // The root always stays: during a full close it still has to travel back to the trigger.
        while (menuStack.size() > 1 && menuStack.getLast().gone()) menuStack.removeLast();
        int depthCount = menuStack.size(), active = activeDepth();
        double[] progress = new double[depthCount + 1];
        for (int d = 1; d < depthCount; d++) progress[d] = menuStack.get(d).shown();
        LayerFrame[] frames = new LayerFrame[depthCount];
        gui.nextStratum();
        for (int d = 0; d < depthCount; d++) {
            MenuLayer l = menuStack.get(d);
            double cover = inline ? progress[d + 1] : 0;
            LayerFrame f;
            if (d == 0) {
                // Receding keeps the top edge still, so the parent row peeking out above the sheet does not drift.
                double back = 1 - 0.03 * cover;
                f = new LayerFrame(mx - hw * back, my - hh, mx + hw * back, my - hh + 2 * hh * back, radius,
                    GlassLens.smooth(0, 0.3, pace.position()), 1, rootAlpha * (1 - 0.55 * cover),
                    l.x + l.w / 2.0, l.y, back, rootZoom, rootRide, rootBlur);
            } else f = inline ? inlineFrame(menuStack.get(d - 1), l, cover) : sideFrame(menuStack.get(d - 1), l);
            // Applied to the bounds as well, so clipping a covered layer below follows the pulled sheet.
            f = pull(l, f);
            frames[d] = f;
            if (f.panelAlpha < 0.002) continue;
            double wide = f.right - f.left, tall = f.bottom - f.top;
            int pw = Math.max(1, (int) Math.round(wide)), ph = Math.max(1, (int) Math.round(tall));
            var pose = gui.pose();
            pose.pushMatrix();
            pose.translate((float) f.left, (float) f.top).scale((float) (wide / pw), (float) (tall / ph));
            // Only the root morphs out of clear button glass. A submenu fades as finished, frosted glass: with less
            // frost it would be a bare outline, and its text would seem to float ahead of the panel.
            Glass.panel(gui, pw, ph, (float) f.radius, (float) f.frost, (float) f.panelAlpha, false);
            pose.popMatrix();
        }
        for (int d = 0; d < depthCount; d++) {
            LayerFrame f = frames[d];
            if (f.contentAlpha < 0.015 || f.bottom - f.top < 2) continue;
            MenuLayer l = menuStack.get(d);
            boolean activeLayer = !inline || d == active;
            // Rounded inwards: while the panel moves its edges are fractional, and rounding outwards would let text
            // show up to a pixel beyond the glass.
            int top = (int) Math.ceil(f.top), bottom = (int) Math.floor(f.bottom);
            if (!inline || d + 1 >= depthCount) {
                drawMenuStrip(gui, l, f, top, bottom, f.contentAlpha, activeLayer);
                continue;
            }
            // All text lies above all glass, so a covered layer's text must end where the sheets above it cover it.
            // A deeper sheet clamped against the screen edge may reach further up or down than the direct child.
            double coverTopY = frames[d + 1].top, coverBottomY = frames[d + 1].bottom, coverAlpha = frames[d + 1].panelAlpha;
            for (int above = d + 2; above < depthCount; above++) {
                coverTopY = Math.min(coverTopY, frames[above].top);
                coverBottomY = Math.max(coverBottomY, frames[above].bottom);
                coverAlpha = Math.max(coverAlpha, frames[above].panelAlpha);
            }
            int coverTop = Math.clamp((int) Math.floor(coverTopY), top, bottom);
            drawMenuStrip(gui, l, f, top, coverTop, f.contentAlpha, activeLayer);
            // The sheet starts as a single row in the middle of the list. The rows below it fade as it grows,
            // instead of vanishing on the first frame.
            int coverBottom = Math.clamp((int) Math.ceil(coverBottomY), coverTop, bottom);
            // While the sheet's glass is still translucent, the row under it shows through by the same amount.
            // Cutting it off at once would leave the pressed row blank for a moment.
            drawMenuStrip(gui, l, f, coverTop, coverBottom,
                f.contentAlpha * (1 - coverAlpha), activeLayer);
            drawMenuStrip(gui, l, f, coverBottom, bottom, f.contentAlpha * (1 - progress[d + 1]), activeLayer);
        }
    }

    /** Draws the part of a layer's contents between two screen rows. */
    private void drawMenuStrip(GuiGraphicsExtractor gui, MenuLayer l, LayerFrame f, int top, int bottom,
                               double alpha, boolean activeLayer) {
        if (bottom <= top || alpha < 0.015) return;
        int left = (int) Math.ceil(f.left), right = (int) Math.floor(f.right);
        float cx = l.x + l.w / 2f, cy = l.y + l.h / 2f;
        gui.enableScissor(left, top, right, bottom);
        gui.pose().pushMatrix();
        gui.pose().translate((float) f.shiftX, (float) f.shiftY).scale((float) f.stretchX, (float) f.stretchY)
            .translate((float) f.pivotX, (float) f.pivotY).scale((float) f.scale)
            .translate((float) -f.pivotX, (float) -f.pivotY)
            .translate(cx, cy + (float) f.ride).scale((float) f.zoom).translate(-cx, -cy);
        drawMenuLayerContents(gui, l, alpha, activeLayer);
        gui.pose().popMatrix();
        // The contents can still be zoomed or riding after the blur has reached zero, while the panel is still growing.
        // soften also masks the rounded corners, which the rectangular scissor lets text spill over.
        if (f.blur >= 0.25 || Math.abs(f.zoom - 1) > 0.0005 || Math.abs(f.ride) > 0.5)
            Glass.soften(gui, left, top, right - left, bottom - top, f.blur, f.radius);
        gui.disableScissor();
    }

    private void drawMenuLayerContents(GuiGraphicsExtractor gui, MenuLayer l, double alpha, boolean activeLayer) {
        int yy = l.y + MENU_PAD;
        if (hasHeader(l)) {
            drawMenuText(gui, l, l.headerItem, yy, MENU_ROW_H, alpha, activeLayer && l.headerHovered, true);
            yy += MENU_ROW_H;
            drawMenuSeparator(gui, l, yy + MENU_PAD, alpha);
            yy += MENU_SEP_H;
        }
        int listTop = listTop(l), listBottom = listBottom(l);
        // Keeps half-scrolled rows out of the header and the panel padding. enableScissor applies the current pose
        // and intersects with the enclosing scissor, so these are layer coordinates even while the panel zooms.
        boolean clip = contentHeight(l) > listBottom - listTop;
        if (clip) gui.enableScissor(l.x, listTop, l.x + l.w, Math.max(listTop, listBottom));
        yy += l.scrollOffset;
        for (int i = 0; i < l.entries.size(); i++) {
            GlassMenuItem item = l.entries.get(i);
            int rh = entryHeight(item);
            if (yy + rh > listTop && yy < listBottom) {
                if (item.isSeparator()) {
                    drawMenuSeparator(gui, l, yy + rh / 2, alpha);
                } else {
                    boolean highlighted = activeLayer && i == l.highlight;
                    if (submenuStyle == SubmenuStyle.SIDE && activeLayer && menuStack.size() > 1) {
                        int depth = menuStack.indexOf(l);
                        if (depth >= 0 && depth + 1 < menuStack.size() && !menuStack.get(depth + 1).closingSub
                                && i == menuStack.get(depth + 1).parentRowIndex) {
                            highlighted = true;
                        }
                    }
                    drawMenuText(gui, l, item, yy, rh, alpha, highlighted, false);
                }
            }
            yy += rh;
        }
        if (clip) gui.disableScissor();
        if (activeLayer && (l.headerHovered || l.highlight >= 0)) {
            gui.requestCursor(com.mojang.blaze3d.platform.cursor.CursorTypes.POINTING_HAND);
        }
    }

    private void drawMenuSeparator(GuiGraphicsExtractor g, MenuLayer l, int cy, double alpha) {
        int a = (int) Math.round(alpha * (Glass.lightPanel() ? 30 : 40));
        if (a <= 0) return;
        int color = (a << 24) | (Glass.lightPanel() ? 0x000000 : 0xffffff);
        g.fill(l.x + 10, cy, l.x + l.w - 10, cy + 1, color);
    }

    private void drawMenuText(GuiGraphicsExtractor g, MenuLayer l, GlassMenuItem item, int y, int rh,
                              double alpha, boolean highlighted, boolean isHeader) {
        int cy = y + rh / 2;
        boolean lightP = Glass.lightPanel();
        if (highlighted && (isHeader || item.enabled())) {
            int hlRgb = item.destructive() ? (lightP ? 0xe53935 : 0xff453a) : (lightP ? 0x000000 : 0xffffff);
            int hlAlpha = (int) Math.round(alpha * 24);
            if (hlAlpha > 0) Glass.pill(g, l.x + MENU_PAD, y, l.w - 2 * MENU_PAD, rh, (hlAlpha << 24) | hlRgb);
        }
        int baseRgb = item.destructive() ? (lightP ? 0xe53935 : 0xff453a) : Glass.panelInk();
        double textAlpha = alpha * ((isHeader || item.enabled()) ? 1.0 : 0.42);
        int a = (int) Math.round(Math.clamp(textAlpha, 0, 1) * 255);
        if (a <= 1) return;
        int color = (a << 24) | (baseRgb & 0xffffff);
        var font = Glass.font();
        if (item.icon() != null) {
            item.icon().draw(g, l.x + 13, cy, color);
        }
        boolean indentForIcon = isHeader ? item.icon() != null : l.hasIcons;
        int tx = l.x + (indentForIcon ? 24 : 10);
        g.text(font, Language.getInstance().getVisualOrder(item.label()), tx, y + 6, color, false);
        int chevronAlpha = (int) Math.round(Math.clamp(textAlpha * 0.72, 0, 1) * 255);
        int chevronColor = (chevronAlpha << 24) | (baseRgb & 0xffffff);
        if (isHeader) {
            drawChevron(g, l.x + l.w - 13, cy, chevronColor, true);
        } else if (item.checked()) {
            Glass.centered(g, font, "✓", l.x + l.w - 13, cy - 4, color);
        } else if (item.isSubmenu()) {
            drawChevron(g, l.x + l.w - 13, cy, chevronColor, false);
        }
    }

    private void drawChevron(GuiGraphicsExtractor g, int x, int y, int color, boolean down) {
        if (down) {
            for (int i = 0; i < 4; i++) {
                g.fill(x - 3 + i, y - 1 + i, x - 2 + i, y + i, color);
                if (i < 3) g.fill(x + 3 - i, y - 1 + i, x + 4 - i, y + i, color);
            }
        } else {
            for (int i = 0; i < 4; i++) {
                g.fill(x - 2 + i, y - 3 + i, x - 1 + i, y - 2 + i, color);
                if (i < 3) g.fill(x - 2 + i, y + 3 - i, x - 1 + i, y + 4 - i, color);
            }
        }
    }

    /** Opens a Liquid Glass search popup anchored to any widget (such as a GlassTabBar). */
    public static GlassPopup openSearch(Screen parent, AbstractWidget anchor, Component hint, String category,
                                        List<String> items, IntConsumer action) {
        return openSearchComponents(parent,anchor,hint,category,items.stream().<Component>map(Component::literal).toList(),action);
    }

    /** Opens a Liquid Glass search popup with styled Component items anchored to any widget. */
    public static GlassPopup openSearchComponents(Screen parent, AbstractWidget anchor, Component hint, String category,
                                                  List<Component> items, IntConsumer action) {
        var popup = new GlassPopup(parent,anchor,hint,Kind.SEARCH,items,action);
        popup.category = category!=null?category:"";
        Minecraft.getInstance().gui.setScreen(popup);
        return popup;
    }

    boolean hidesAnchor(AbstractWidget widget) { return kind==Kind.SEARCH && anchor==widget; }

    public static GlassButton trigger(int x,int y,int width,Component label,Kind kind,List<String> items,IntConsumer action) {
        return trigger(x,y,width,label,kind,items,action,"");
    }

    public static GlassButton triggerComponents(int x,int y,int width,Component label,Kind kind,List<Component> items,IntConsumer action) {
        return triggerComponents(x,y,width,label,kind,items,action,"");
    }

    public static GlassButton search(int x,int y,int width,Component label,String category,List<String> items,IntConsumer action) {
        return trigger(x,y,width,label,Kind.SEARCH,items,action,category);
    }

    private static GlassButton trigger(int x,int y,int width,Component label,Kind kind,List<String> items,IntConsumer action,String category) {
        return triggerComponents(x,y,width,label,kind,items.stream().<Component>map(Component::literal).toList(),action,category);
    }

    private static GlassButton triggerComponents(int x,int y,int width,Component label,Kind kind,List<Component> items,IntConsumer action,String category) {
        final FontDescription initialTriggerFont = label.getStyle().getFont();
        return new GlassButton(x,y,width,kind==Kind.MENU || kind==Kind.POPOVER || kind==Kind.ACCORDION?24:20,label,()->{}) {
            @Override protected void extractWidgetRenderState(GuiGraphicsExtractor gui) {
                if (Minecraft.getInstance().gui.screen() instanceof GlassPopup p && p.anchor==this
                        && (p.grows() || p.morphs() || p.stretches())) return;
                if (kind!=Kind.SEARCH) {
                    super.extractWidgetRenderState(gui);
                    return;
                }
                var mc = Minecraft.getInstance();
                if (mc.gui.screen() instanceof GlassPopup popup && popup.anchor==this) return;
                var activeFont = font();
                Glass.droplet(gui,getX(),getY()-2,getWidth(),24,0);
                searchIcon(gui,activeFont,getX()+11,getY()+10);
                gui.text(activeFont,label,getX()+22,getY()+6,Glass.fieldMuted(0xff515867),false);
                handleCursor(gui);
            }
            @Override protected void contents(GuiGraphicsExtractor gui) {
                if (kind!=Kind.SELECT) {
                    super.contents(gui);
                    return;
                }
                var font = font();
                gui.text(font,Language.getInstance().getVisualOrder(font.substrByWidth(getMessage(),getWidth()-30)),getX()+10,getY()+6,Glass.ink());
                gui.centeredText(font,"⌄",getRight()-12,getY()+5,Glass.ink());
            }
            @Override protected void activate() {
                var mc = Minecraft.getInstance();
                var popup=ofComponents(mc.gui.screen(),this,kind,items,index->{
                    if (kind==Kind.SELECT) {
                        var chosen = items.get(index);
                        // Inherit only the initial trigger's explicit font when the chosen option leaves font default,
                        // regardless of color/formatting on the option or previously selected options.
                        if (FontDescription.DEFAULT.equals(chosen.getStyle().getFont())
                                && !FontDescription.DEFAULT.equals(initialTriggerFont)) {
                            chosen = chosen.copy().withStyle(s -> s.withFont(initialTriggerFont));
                        }
                        setMessage(chosen);
                    }
                    action.accept(index);
                });
                popup.category=category;
                mc.gui.setScreen(popup);
            }
        };
    }

    private static void searchIcon(GuiGraphicsExtractor g,Font font,int x,int y) {
        g.text(font,"○",x-4,y-5,Glass.fieldMuted(0xff4b5261),false);
        for (int i=0;i<3;i++) g.fill(x+1+i,y+1+i,x+2+i,y+2+i,Glass.fieldMuted(0xff4b5261));
    }

    boolean lightBackground() { return parent instanceof Glass.LightBackground; }

    private int header() { return morphs()?18:kind==Kind.SEARCH || kind==Kind.DIALOG?24:0; }
    private boolean list() { return kind==Kind.SELECT || kind==Kind.DROPDOWN || kind==Kind.MENU || kind==Kind.SEARCH; }
    private int padding() { return morphs()?8:list()?3:6; }
    private int pitch() { return kind==Kind.POPOVER?26:kind==Kind.ACCORDION?34:list() && input==null?20:22; }
    private int rows() { return Math.max(1,(h-2*padding()-header()+(morphs()?6:0))/pitch()); }

    @Override protected void init() {
        start = lastStep = System.nanoTime();
        if (closing==0 && stretches()) {
            openingFrames.clear();
            joined=snapped=pushed=false;
            rewind=0;
        }
        if (closing==0) {
            // glass-popup.tsx skips motion when the state change came from a key.
            boolean snap=(grows() || stretches() || morphs() || kind==Kind.SEARCH) && minecraft.getLastInputType().isKeyboard();
            for (GlassLens s : List.of(pace,edge,size,across,breadth)) s.place(snap?1:0);
            if (snap && stretches()) {
                edge.place(0);
                breadth.place(0);
                pushed=true;
            }
            if (morphs() || kind==Kind.SEARCH) {
                breadth.place(0);
                if (!snap) breadth.kick(1);
            }
            if (snap) start-=1_000_000_000L;
            if (snap && menuItems!=null && menuStack.getFirst().highlight<0)
                menuStack.getFirst().highlight=firstSelectable(menuStack.getFirst());
            opacity=snap?1:0;
            listTime=snap?99:0;
        }
        w = Math.min(width-16,Math.max(anchor.getWidth(),kind==Kind.DIALOG?200:144));
        h = Math.min(height-20,2*padding()+header()+pitch()*Math.min(6,items.size())-(morphs()?6:0));
        closedHeight=h;
        if (kind==Kind.DROPDOWN || grows()) w=Math.min(width-16,88);
        x = Math.clamp(anchor.getX()+(kind==Kind.DROPDOWN?(anchor.getWidth()-w)/2:0),8,width-w-8);
        int gap=grows()?4:6;
        y = anchor.getBottom()+gap;
        if (y+h>height-8) y = anchor.getY()-h-gap;
        if (morphs()) y=anchor.getY()+(anchor.getHeight()-h)/2;
        if (kind==Kind.DIALOG) {
            w = Math.min(width-16,224);
            h = 68+Math.max(0,items.size()>2?items.size()-1:0)*29;
            x = (width-w)/2;
            y = (height-h)/2;
        }
        y = Math.clamp(y,8,height-h-8);
        if (kind==Kind.SEARCH) {
            x = anchor.getX();
            w = anchor.getWidth();
            searchInputY = Math.clamp(searchAnchorY(),4,height-28);
            // Expand upward when anchored near the bottom (e.g. GlassTabBar) so the input never jumps as matches change.
            searchUpward = searchInputY+30+22*Math.min(6,Math.max(1,items.size()))>height-4;
            searchOrigin = anchor instanceof GlassTabBar bar ? bar.trailingActionRect() : null;
            y = searchInputY;
            h = 24;
            searchHeight.place(24);
            input = addRenderableWidget(new GlassInput(x+14,searchInputY+2,w-14,title,this::filter) {
                @Override public void extractWidgetRenderState(GuiGraphicsExtractor gui) {
                    var activeFont = Glass.font();
                    searchIcon(gui,activeFont,GlassPopup.this.x+11,getY()+4);
                    boolean suggest=!completion.isEmpty() && getCursorPosition()==query.length();
                    int end=getX()+activeFont.width(query);
                    drawText(gui);
                    if (suggest && end<getRight()) {
                        gui.enableScissor(end,getY()-3,getRight(),getY()+12);
                        int compW = activeFont.width(completionComponent);
                        Glass.pill(gui,end,getY()-2,compW,12,Glass.light() ? 0x21000000 : 0x21ffffff);
                        gui.text(activeFont,completionComponent,end,getY(),Glass.ink(),false);
                        if (!category.isEmpty()) gui.text(activeFont," — "+category,end+compW,getY(),Glass.fieldMuted(0xff858585),false);
                        gui.disableScissor();
                    }
                    if (!matches.isEmpty()) gui.text(activeFont,"◆",getRight()+9,getY(),Glass.fieldMuted(0xff303544),false);
                }

                @Override public void onClick(MouseButtonEvent event,boolean twice) {
                    if (event.x()<getRight()+2) super.onClick(event,twice);
                }
            });
            input.setTextColor(Glass.ink());
            input.setTextShadow(false);
            input.setHint(title.copy().withStyle(net.minecraft.network.chat.Style.EMPTY.withColor(Glass.light() ? 0x515867 : 0xdfdfdf)));
            input.setValue(query);
            setInitialFocus(input);
        }
        filter(query);
    }

    private int searchAnchorY() {
        return anchor.getY()+(anchor.getHeight()-24)/2;
    }

    private void filter(String term) {
        query = term;
        first = highlight = 0;
        matches = input!=null && term.isEmpty()?List.of():java.util.stream.IntStream.range(0,items.size())
            .filter(i->items.get(i).toLowerCase(Locale.ROOT).contains(term.toLowerCase(Locale.ROOT))).boxed().toList();
        if (input!=null) {
            int maxAvail = searchUpward ? searchInputY+20 : height-4-searchInputY;
            h = term.isEmpty()?24:Math.min(Math.max(24,maxAvail),30+22*Math.clamp(matches.size(),1,6));
            y = searchUpward ? searchInputY+24-h : searchInputY;
            // Keep the search input pinned to its original Y regardless of candidate count.
            input.setY(searchInputY+8);
        }
        layout();
    }

    private void layout() {
        for (var child : List.copyOf(children())) if (child!=input) removeWidget(child);
        if (input!=null) {
            if (matches.isEmpty()) {
                completion = "";
                completionComponent = Component.empty();
            } else {
                int bestIdx = matches.get(highlight);
                String best = items.get(bestIdx);
                if (best.regionMatches(true,0,query,0,query.length())) {
                    completion = best.substring(query.length());
                    completionComponent = suffixComponent(itemComponents.get(bestIdx), query.length());
                } else {
                    completion = "";
                    completionComponent = Component.empty();
                }
            }
        }
        if (kind==Kind.DIALOG) {
            int bw = items.size()==2?(w-19)/2:w-14;
            for (int i=0;i<items.size();i++) {
                int index = i;
                int left = x+7+(items.size()==2?i*(bw+5):0);
                int top = y+37+(items.size()>2?(items.size()-1-i)*29:0);
                var row = addRenderableWidget(new GlassButton(left,top,bw,24,itemComponents.get(i),()->choose(index)) {
                    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor gui) {
                        var activeFont = font();
                        boolean solid = index==items.size()-1;
                        int alpha = Math.round(opacity*(solid?255:isHighlighted()?38:26));
                        int shrink = held?2:0;
                        Glass.pill(gui,getX()+shrink,getY(),getWidth()-2*shrink,24,(alpha<<24)|(solid?(Glass.dark()?0x0091ff:0x0088ff):Glass.panelInk()));
                        gui.text(activeFont,getMessage(),getX()+(getWidth()-activeFont.width(getMessage()))/2,getY()+8,
                            (Math.round(opacity*255)<<24)|(solid?0xffffff:Glass.panelInk()),false);
                        handleCursor(gui);
                    }
                });
                if (i==0) setFocused(row);
            }
            return;
        }
        if (kind==Kind.ACCORDION) {
            for (int n=first;n<Math.min(matches.size(),first+rows());n++) {
                int index=matches.get(n);
                var face=faces.get(index);
                var row=addRenderableWidget(new GlassButton(x+8,y+26,1,28,face.label,()->choose(index)) {
                    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor gui) {
                        face.draw(gui,this,font());
                        handleCursor(gui);
                    }
                });
                if (n==highlight) setFocused(row);
            }
            positionCards();
            return;
        }
        int top = input!=null && searchUpward ? y+padding() : y+padding()+header();
        int limitY = input!=null && searchUpward ? searchInputY-padding() : y+h-padding();
        int rowHeight=20;
        for (int n=first;n<matches.size() && top+rowHeight<=limitY;n++) {
            int index = matches.get(n);
            int order = n-first;
            String text = items.get(index);
            int rowWidth=w-2*padding();
            var row = addRenderableWidget(new GlassButton(x+padding(),top,rowWidth,rowHeight,itemComponents.get(index),()->choose(index)) {
                @Override protected void extractWidgetRenderState(GuiGraphicsExtractor gui) {
                    double visible = input!=null ? 1 : stretches() ?
                        opacity*GlassLens.smooth(0,0.22,listTime-order*0.06) : opacity;
                    if (visible<0.015) return;
                    int alpha = (int)Math.round(visible*255);
                    int rise = stretches()?(int)Math.round(4*(1-visible)):0;
                    var activeFont = font();
                    if (kind==Kind.POPOVER) {
                        int shade=(int)(visible*(isHovered()?38:26));
                        Glass.pill(gui,getX(),getY(),getWidth(),20,(shade<<24)|Glass.panelInk());
                        Glass.centered(gui,activeFont,getMessage(),getX()+getWidth()/2,getY()+6,(alpha<<24)|Glass.panelInk());
                        handleCursor(gui);
                        return;
                    }
                    // The popup owns the glass. Its options only paint a flat highlight.
                    if (input==null && isHighlighted() || input!=null
                            && !matches.isEmpty() && matches.get(highlight)==index) {
                        Glass.pill(gui,getX(),getY()+rise,getWidth(),20,
                            ((int)(visible*24)<<24)|((input != null ? Glass.light() : Glass.lightPanel()) ? 0 : 0xffffff));
                    }
                    var label = getMessage();
                    boolean selected = kind==Kind.SELECT && anchor.getMessage().getString().equals(label.getString());
                    if (selected && getX()+7+activeFont.width(label)+4<getRight()-12)
                        gui.text(activeFont,"✓",getRight()-12,getY()+6+rise,(alpha<<24)|Glass.panelInk(),false);
                    if (input!=null) {
                        gui.text(activeFont,"◆",getX()+9,getY()+6,input != null ? Glass.ink() : Glass.panelText(),false);
                        int right=getRight()-8-activeFont.width(category);
                        if (right>getX()+30+activeFont.width(label)) gui.text(activeFont,category,right,getY()+6,Glass.fieldMuted(0xff787878),false);
                    }
                    gui.text(activeFont,label,getX()+(input==null?7:25),getY()+6+rise,
                        (alpha<<24)|(input==null?Glass.panelInk():Glass.ink()&0xffffff),false);
                    handleCursor(gui);
                }
            });
            if (n==highlight && input==null) setFocused(row);
            top += pitch();
        }
    }

    // The popover follows the sum of the animated heights. The same bounds
    // drive mouse picking, including while one card replaces another.
    private void positionCards() {
        double extra=0;
        long now=System.nanoTime();
        for (int i=0;i<children().size();i++) {
            var face=faces.get(matches.get(first+i));
            face.step(now);
            extra+=face.height()-28;
        }
        cardHeight=Math.min(height-16,closedHeight+extra);
        cardTop=Math.clamp(anchor.getY()+(anchor.getHeight()-cardHeight)/2,8,height-8-cardHeight);
        h=(int)Math.round(cardHeight);
        y=(int)Math.round(cardTop);
        double top=cardTop+26;
        for (int i=0;i<children().size();i++) {
            var face=faces.get(matches.get(first+i));
            var row=(AbstractWidget)children().get(i);
            Font rowFont = row instanceof GlassButton b ? b.font() : Glass.font();
            face.top=(float)top;
            row.setY(Math.round(face.top));
            row.setWidth(Math.min(w-16,Math.round(face.width(rowFont))));
            row.setHeight(Math.round(face.height()));
            top+=face.height()+6;
        }
    }

    private final class AccordionFace {
        final Component label, detail;
        boolean open;
        long start, last;
        float top;
        double from, amount, elapsed, duration, factor=1;
        double heading=1, content, oldHeading, oldContent;

        AccordionFace(Component item) {
            // Walk in logical order (StyledContentConsumer) rather than visual order so RTL scripts are not double-reversed.
            var first = Component.empty();
            var second = Component.empty();
            boolean[] split = {false};
            item.visitWithoutResult((style, text) -> {
                if (split[0]) {
                    second.append(Component.literal(text).withStyle(style));
                } else {
                    int nl = text.indexOf('\n');
                    if (nl >= 0) {
                        if (nl > 0) first.append(Component.literal(text.substring(0, nl)).withStyle(style));
                        if (nl + 1 < text.length()) second.append(Component.literal(text.substring(nl + 1)).withStyle(style));
                        split[0] = true;
                    } else {
                        first.append(Component.literal(text).withStyle(style));
                    }
                }
                return java.util.Optional.empty();
            }, net.minecraft.network.chat.Style.EMPTY);
            label = first;
            detail = split[0] ? second : first;
        }
        void change(boolean value) {
            // Mirror head() in glass-accordion.tsx. Reversing an unfinished
            // transition shortens the return by the distance already travelled.
            double target=value?1:0;
            boolean reverse=elapsed<duration && Math.abs(target-from)<1e-6;
            factor=reverse?Math.clamp(eased()*factor+1-factor,0,1):1;
            duration=450*factor;
            elapsed=0;
            from=amount;
            oldHeading=heading;
            oldContent=content;
            open=value;
            start=last=System.nanoTime();
        }

        private double eased() {
            return duration<=0?1:GlassLens.bezier(elapsed/duration,0.645,0.045,0.355,1);
        }

        void step(long now) {
            if (start==0) return;
            // WebGL drives the dimensions with a capped dt. CSS opacity and
            // translation continue to follow wall time, even on a slow frame.
            elapsed+=Math.min(1000.0/30,(now-last)*1e-6);
            last=now;
            double age=(now-start)*1e-6;
            amount=from+((open?1:0)-from)*eased();
            double labelTime=GlassLens.easeOut(open?age/150:(age-200)/300);
            double detailTime=GlassLens.easeOut(open?(age-150)/400:age/150);
            heading=oldHeading+((open?0:1)-oldHeading)*labelTime;
            content=oldContent+((open?1:0)-oldContent)*detailTime;
            if (elapsed>=duration && age>=550) start=0;
        }

        float height() { return (float)(28+12*amount); }
        float width(Font activeFont) {
            double closed=43+activeFont.width(label)*0.72;
            return (float)(closed+(28+activeFont.width(detail)-closed)*amount);
        }

        void draw(GuiGraphicsExtractor gui,AbstractWidget row,Font activeFont) {
            int x=row.getX();
            float wide=Math.min(w-16,width(activeFont)), tall=height();
            Glass.accordionCard(gui,x,top,wide,tall,opacity);
            gui.enableScissor(x,(int)Math.floor(top),x+(int)Math.ceil(wide),(int)Math.ceil(top+tall));
            var pose=gui.pose();
            if (heading*opacity>0.015) {
                float alpha=(float)(heading*opacity);
                pose.pushMatrix();
                pose.translate(x,top+14).scale((float)(0.9+0.1*heading));
                Glass.accordionPlus(gui,alpha);
                pose.translate(27,-3.5f).scale(0.8f);
                gui.text(activeFont,label,0,0,(Math.round(alpha*255)<<24)|Glass.panelInk(),false);
                pose.popMatrix();
            }
            if (content*opacity>0.015) {
                pose.pushMatrix();
                pose.translate(x+14,top+16+(float)(8*(1-content)));
                gui.text(activeFont,detail,0,0,((int)(content*opacity*255)<<24)|Glass.panelInk(),false);
                pose.popMatrix();
            }
            gui.disableScissor();
        }
    }

    private void choose(int index) {
        if (closing!=0) return;
        if (kind==Kind.ACCORDION) {
            if (expanded==index) return;
            if (expanded>=0) faces.get(expanded).change(false);
            expanded=index;
            faces.get(index).change(true);
            highlight=index;
            action.accept(index);
        } else {
            picked = index;
            onClose();
        }
    }

    private static Component suffixComponent(Component source, int skipChars) {
        var result = Component.empty();
        int[] remaining = {skipChars};
        source.visitWithoutResult((style, text) -> {
            if (remaining[0] >= text.length()) {
                remaining[0] -= text.length();
            } else {
                String slice = remaining[0] > 0 ? text.substring(remaining[0]) : text;
                remaining[0] = 0;
                if (!slice.isEmpty()) result.append(Component.literal(slice).withStyle(style));
            }
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        return result;
    }

    @Override public void extractBackground(GuiGraphicsExtractor gui) {
        // Keep the parent screen rendered with its own custom font (or none), without setting a synthetic custom override.
        Glass.withScreenFont(parent, () -> extractBackgroundScreen(gui,parent));
        gui.nextStratum();
        if (kind==Kind.DIALOG) gui.fill(0,0,width,height,(int)(dialogOpacity()*77)<<24);
    }

    private float dialogOpacity() {
        float u = Math.clamp((System.nanoTime()-(closing==0?start:closing))/(closing==0?200000000f:150000000f),0,1);
        return closing==0?1-(1-u)*(1-u):closeFrom*(1-u)*(1-u)*(1-u);
    }

    private void dialog(GuiGraphicsExtractor gui) {
        opacity = dialogOpacity();
        double t = (System.nanoTime()-start)*1e-9;
        double response = t>=0.6?1:1-Math.exp(-9.6*t)*(Math.cos(12.8*t)+0.75*Math.sin(12.8*t));
        float scale = closing==0?(float)(0.92+0.08*response):0.97f+0.03f*opacity;
        float cx = x+w/2f, cy = y+h/2f;
        gui.pose().pushMatrix();
        gui.pose().translate(cx,cy).scale(scale,scale).translate(-cx,-cy);
        Glass.pane(gui,x,y,w,h,opacity,19);
        gui.text(Glass.font(),title,x+11,y+13,
            (Math.round(opacity*255)<<24)|Glass.panelInk(),false);
        super.extractRenderState(gui);
        gui.pose().popMatrix();
    }

    private void search(GuiGraphicsExtractor gui) {
        boolean opening = closing==0;
        double openP = opening ? pace.follow(1,22,0.72) : pace.follow(0,26,0.92);
        double bounce = breadth.follow(0,20,0.58);
        landed = !opening && openP<=0.015 && Math.abs(pace.speed())<=0.15;
        int goal = opening ? h : 24;
        boolean grow = goal>searchHeight.position();
        double mass = grow?7:4, k = grow?586:307;
        int visible = Math.max(24,(int)Math.round(searchHeight.follow(goal,Math.sqrt(k/mass),132/(2*Math.sqrt(k*mass)))));
        int barTop = searchUpward ? searchInputY+24-visible : searchInputY;
        double t = Math.clamp(openP,-0.04,1.06);
        double tc = Math.clamp(openP,0,1);
        int drawX, drawY, drawW, drawH;
        if (searchOrigin!=null) {
            // Morph smoothly from the tab bar's circular search button into the full-width search bar.
            double ox = searchOrigin[0], oy = searchOrigin[1], ow = searchOrigin[2], oh = searchOrigin[3];
            double curCX = ox+(x+w/2.0-ox)*t;
            double curCY = oy+(barTop+visible/2.0-oy)*tc;
            double curW = Math.max(20,ow+(w-ow)*t);
            double curH = Math.max(20,oh+(visible-oh)*tc);
            drawX = (int)Math.round(curCX-curW/2);
            drawY = (int)Math.round(curCY-curH/2);
            drawW = (int)Math.round(curW);
            drawH = (int)Math.round(curH);
            Glass.droplet(gui,drawX,drawY,drawW,drawH,0);
        } else {
            // Standard Search trigger: subtle Liquid Glass focus spring bounce on open/close.
            float scale = (float)(0.94+0.06*t+0.025*bounce);
            float cx = x+w/2f, cy = barTop+visible/2f;
            gui.pose().pushMatrix();
            gui.pose().translate(cx,cy).scale(scale,scale).translate(-cx,-cy);
            Glass.droplet(gui,x,barTop,w,visible,0);
            drawX = x; drawY = barTop; drawW = w; drawH = visible;
        }
        if (tc>0.25) {
            gui.enableScissor(drawX,drawY,drawX+drawW,drawY+drawH);
            if (visible>25) {
                int dividerY = searchUpward ? searchInputY-1 : searchInputY+24;
                gui.fill(x+8,dividerY,x+w-8,dividerY+1,Glass.light() ? 0x18000000 : 0x18ffffff);
            }
            if (matches.isEmpty() && !query.isEmpty()) {
                int emptyY = searchUpward ? barTop+8 : searchInputY+32;
                gui.text(Glass.font(),"—",x+w/2-3,emptyY,Glass.fieldMuted(0xff474b54),false);
            }
            super.extractRenderState(gui);
            gui.disableScissor();
        }
        if (searchOrigin==null) gui.pose().popMatrix();
    }

    private record Axis(double mid,double half) {}

    // glass-popup.tsx: the leading edge and the size follow independent springs.
    private static Axis axis(double c0,double h0,double c1,double h1,double e,double s) {
        double dh=h1-h0;
        double weight=Math.clamp(Math.abs(c1-c0)/Math.max(Math.abs(dh),1),0,1);
        double q=e+(s-e)*weight;
        return new Axis(c0+(c1-c0)*e+weight*Math.signum(c1-c0)*dh*(e-q),Math.max(h0+dh*q,0.5));
    }

    private double menuStep(GlassLens spring,double period,double bounce) {
        return closing==0?spring.follow(1,2*Math.PI/period,1-bounce):spring.follow(0,2*Math.PI/0.56,0.9);
    }

    private void panel(GuiGraphicsExtractor gui,double cx,double cy,double hw,double hh,double r,double frost) {
        int pw=Math.max(1,(int)Math.round(hw*2)), ph=Math.max(1,(int)Math.round(hh*2));
        var pose=gui.pose();
        pose.pushMatrix();
        pose.translate((float)(cx-hw),(float)(cy-hh)).scale((float)(hw*2/pw),(float)(hh*2/ph));
        Glass.panel(gui,pw,ph,(float)r,(float)frost);
        pose.popMatrix();
    }

    @Override public void extractRenderState(GuiGraphicsExtractor gui) {
        if (menuItems != null) {
            long now = System.nanoTime();
            double dt = Math.min(1.0 / 30, (now - lastStep) * 1e-9);
            lastStep = now;
            boolean opening = closing == 0;
            for (int d = 0; d < menuStack.size(); d++) layoutMenu(menuStack.get(d), d);
            stepSideHover(now);
            MenuLayer root = menuStack.getFirst();
            double ax = anchor.getX() + anchor.getWidth() / 2.0, ay = anchor.getY() + anchor.getHeight() / 2.0;
            double aw = anchor.getWidth() / 2.0, ah = anchor.getHeight() / 2.0;
            double cx = root.x + root.w / 2.0, cy = root.y + root.h / 2.0;
            double p = menuStep(pace, 0.94, 0.18);
            double away = GlassLens.smooth(0.01, 0.12, p);
            Axis X = axis(ax, aw, cx, root.w / 2.0, menuStep(across, 0.54, 0.28), menuStep(breadth, 0.58, 0.2));
            Axis Y = axis(ay, ah, cy, root.h / 2.0, menuStep(edge, 0.43, 0.47), menuStep(size, 0.33, 0));
            double half = Math.min(X.half, Y.half);
            double radius = Math.min(half, half + (12 - half) * GlassLens.smooth(0.55, 0.85, p));
            double follows = GlassLens.smooth(0.3, 0.7, p);
            opacity = (float) (opening ? follows : Math.min(follows, Math.max(0, opacity - dt / 0.12)));
            double zoom = 1 + 0.22 * Math.pow(1 - Math.clamp((p - 0.45) / 0.55, 0, 1), 1.5);
            double ride = Math.signum(cy - ay) * (zoom - 1) * (root.h - 6) / 2;
            double blur = 4 * (1 - opacity);
            landed = !opening && p <= 0.012 && Math.abs(pace.speed()) <= 0.15;
            renderRichMenu(gui, dt, opacity, zoom, ride, blur, X.mid, Y.mid, X.half, Y.half, radius);
            if (away < 0.99) {
                Glass.centered(gui, Glass.font(), title, (int) ax, (int) ay - 4,
                    ((int) ((1 - away) * 255) << 24) | (Glass.ink() & 0xffffff));
                Glass.soften(gui, (int) (ax - aw), (int) (ay - ah), (int) (2 * aw), (int) (2 * ah), 1.5 * away);
            }
            return;
        }
        if (kind==Kind.ACCORDION) positionCards();
        if (kind==Kind.DIALOG) { dialog(gui); return; }
        if (input!=null) { search(gui); return; }
        long now=System.nanoTime();
        double dt=Math.min(1.0/30,(now-lastStep)*1e-9), elapsed=(now-start)*1e-9;
        lastStep=now;
        boolean opening=closing==0;
        double ax=anchor.getX()+anchor.getWidth()/2.0, ay=anchor.getY()+anchor.getHeight()/2.0;
        double aw=anchor.getWidth()/2.0, ah=anchor.getHeight()/2.0;
        double cx=x+w/2.0, cy=y+h/2.0;
        if (kind==Kind.ACCORDION) cy=cardTop+cardHeight/2;
        double mx=cx,my=cy,hw=w/2.0,hh=kind==Kind.ACCORDION?cardHeight/2:h/2.0;
        double radius=12,zoom=1,ride=0,blur=0,away=1;
        double p, frost, bridge=0, recoil=0;
        if (grows()) {
            p=menuStep(pace,0.94,0.18);
            Axis X=axis(ax,aw,cx,hw,menuStep(across,0.54,0.28),menuStep(breadth,0.58,0.2));
            Axis Y=axis(ay,ah,cy,hh,menuStep(edge,0.43,0.47),menuStep(size,0.33,0));
            mx=X.mid; hw=X.half; my=Y.mid; hh=Y.half;
            double half=Math.min(hw,hh);
            radius=Math.min(half,half+(12-half)*GlassLens.smooth(0.55,0.85,p));
            away=GlassLens.smooth(0.01,0.12,p);
            frost=GlassLens.smooth(0,0.3,p);
            double follows=GlassLens.smooth(0.3,0.7,p);
            opacity=(float)(opening?follows:Math.min(follows,Math.max(0,opacity-dt/0.12)));
            zoom=1+0.22*Math.pow(1-Math.clamp((p-0.45)/0.55,0,1),1.5);
            ride=Math.signum(cy-ay)*(zoom-1)*(h-6)/2;
            blur=4*(1-opacity);
        } else if (morphs()) {
            boolean launch=opening && elapsed>=0.1;
            p=pace.follow(launch?1:0,opening?30:14,1);
            double cross=across.follow(launch?1:0,opening?16:14,opening?0.58:1);
            double calm=size.follow(launch?1:0,opening?12:14,1);
            double fall=edge.follow(opening && elapsed>=0.2?1:0,opening?9:14,1);
            hw=aw+(hw-aw)*cross;
            hh=ah+(hh-ah)*p;
            mx=ax+(cx-ax)*cross;
            // GlassPopover defaults to from="bottom". The throw acts on the
            // trigger, then the panel returns to its centre on a separate spring.
            ay-=40*breadth.follow(0,17.5/Math.sqrt(8),0.6);
            my=ay+(cy-ay)*p+30*Math.max(0,p-fall);
            double half=Math.min(hw,hh);
            radius=half+(13-half)*GlassLens.smooth(0.3,1,calm);
            away=GlassLens.smooth(0,0.02,p);
            frost=GlassLens.smooth(0,0.05,calm);
            double follows=GlassLens.smooth(0,0.75,calm);
            opacity=(float)(opening?follows:Math.min(follows,Math.max(0,opacity-dt/0.12)));
            zoom=Math.clamp(Math.sqrt(4*hw*hh/(w*(kind==Kind.ACCORDION?cardHeight:h))),0.1,1.5);
            ride=my-cy;
            blur=2.75*(1-opacity);
        } else {
            var frame=stretchFrame(opening,dt);
            p=frame.open();
            listTime=frame.reveal();
            int dir=cy>ay?1:-1;
            double rim=ay+dir*ah, nearEnd=cy-dir*hh, farEnd=cy+dir*hh;
            double b=frame.bridge();
            bridge=b;
            double near=rim-dir*3+(nearEnd-dir*5.5*b-rim+dir*3)*GlassLens.smooth(0,0.3,p);
            double far=rim-dir*0.5+(farEnd-rim+dir*0.5)*p;
            my=(near+far)/2;
            hh=Math.max(0.5,Math.abs(far-near)/2);
            recoil=frame.recoil();
            hw=(aw*0.6+(hw-aw*0.6)*p)*(1-0.012*recoil);
            mx=ax+(cx-ax)*p;
            radius=Math.min(Math.min(hw,hh),12*(1+0.8*b));
            // The expanding list has the card material even while attached.
            frost=1;
            opacity=opening?1:(float)Math.max(0,opacity-dt/0.07);
            double small=1-GlassLens.smooth(2,2.4,aw/ah);
            double softness=(25-18*small)*b*GlassLens.smooth(0,45,dir*(far-rim));
            boolean connected=softness>2*Math.max(0,dir*(near-rim)-3.5*b*GlassLens.smooth(0,0.6,p)+recoil);
            if (opening && joined && !connected && !snapped) {
                snapped=true;
                breadth.kick(1);
            }
            joined=connected;
        }
        landed=!opening && (stretches()?rewind<=0:morphs()?Math.max(p,Math.max(across.position(),size.position()))<0.004:
            p<=0.012 && Math.abs(pace.speed())<=0.15);
        if (stretches()) {
            if (landed) Glass.button(gui,anchor.getX(),anchor.getY(),anchor.getWidth(),anchor.getHeight());
            else Glass.popup(gui,anchor,mx,my,hw,hh,radius,recoil,bridge,p);
            if (anchor instanceof GlassButton button) button.contents(gui);
        } else panel(gui,mx,my,hw,hh,radius,frost);
        var activeFont = Glass.font();
        if (away<0.99) {
            Glass.centered(gui,activeFont,title,(int)ax,(int)ay-4,((int)((1-away)*255)<<24)|(Glass.ink()&0xffffff));
            Glass.soften(gui,(int)(ax-aw),(int)(ay-ah),(int)(2*aw),(int)(2*ah),1.5*away);
        }
        if (opacity<0.015 || hh<1) return;
        int left=(int)Math.floor(mx-hw), top=(int)Math.floor(my-hh);
        int right=(int)Math.ceil(mx+hw), bottom=(int)Math.ceil(my+hh);
        gui.enableScissor(left,top,right,bottom);
        gui.pose().pushMatrix();
        gui.pose().translate((float)cx,(float)(cy+ride)).scale((float)zoom).translate((float)-cx,(float)-cy);
        if (morphs()) gui.text(activeFont,title,
            x+10,y+10,(Math.round(opacity*255)<<24)|Glass.panelInk(),false);
        super.extractRenderState(gui);
        gui.pose().popMatrix();
        // The list can still be zoomed after its blur has reached zero.
        if (blur>=0.25 || Math.abs(zoom-1)>0.0005 || Math.abs(ride)>0.5)
            Glass.soften(gui,left,top,right-left,bottom-top,blur,radius);
        gui.disableScissor();
    }

    @Override public void mouseMoved(double mx,double my) {
        // Minecraft reports a drag as mouseMoved followed by mouseDragged. A held panel only listens to the latter.
        if (menuItems != null && pressedLayer != null) return;
        if (menuItems != null && submenuStyle == SubmenuStyle.SIDE) {
            // After a key Minecraft hides the cursor until the mouse has moved 7 units, and only then reports mouse
            // input. Smaller jitter must not take the highlight away from the keyboard.
            if (closing != 0 || minecraft.getLastInputType().isKeyboard()) return;
            boolean moved = mx != pointerX || my != pointerY;
            pointerX = mx;
            pointerY = my;
            updateSideHover(System.nanoTime(), moved);
            return;
        }
        if (menuItems != null) {
            MenuLayer l = menuStack.get(activeDepth());
            l.headerHovered = overHeader(l, mx, my);
            int i = menuRowAt(l, mx, my);
            l.highlight = selectable(l, i) ? i : -1;
            return;
        }
        super.mouseMoved(mx,my);
        if (input!=null) {
            int listTop = searchUpward ? y+padding() : searchInputY+27;
            int listBottom = searchUpward ? searchInputY-padding() : (int)(searchInputY+searchHeight.position()-3);
            if (mx>=x && mx<x+w && my>=listTop && my<listBottom) {
                int n = first+(int)((my-listTop)/pitch());
                if (n>=0 && n<matches.size() && highlight!=n) {
                    highlight = n;
                    layout();
                }
            }
        }
    }

    @Override public boolean mouseClicked(MouseButtonEvent e,boolean twice) {
        if (closing!=0) return true;
        if (menuItems != null) {
            // A menu can open under a resting pointer, so a click may come before any mouseMoved.
            pointerX = e.x();
            pointerY = e.y();
            // Any button outside dismisses, as with the other popups. Inside, only the left button can activate.
            if (menuLayerAt(e.x(), e.y()) < 0) onClose();
            else if (e.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) pressMenu(e.x(), e.y());
            return true;
        }
        if (input!=null) {
            double visible = searchHeight.position();
            double barTop = searchUpward ? searchInputY+24-visible : searchInputY;
            if ((e.y()<barTop || e.y()>=barTop+visible) && e.y()>=y && e.y()<y+h) return true;
        }
        if (e.x()<x || e.x()>=x+w || e.y()<y || e.y()>=y+h) {
            onClose();
            return true;
        }
        return super.mouseClicked(e,twice);
    }

    @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy) {
        if (menuItems == null) return super.mouseDragged(e,dx,dy);
        if (e.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) dragMenu(e.x(), e.y());
        return true;
    }

    @Override public boolean mouseReleased(MouseButtonEvent e) {
        if (menuItems == null) return super.mouseReleased(e);
        if (e.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) releaseMenu(e.x(), e.y());
        return true;
    }

    @Override public boolean mouseScrolled(double mx,double my,double sx,double sy) {
        if (menuItems != null) {
            int d = submenuStyle == SubmenuStyle.SIDE ? menuLayerAt(mx, my) : -1;
            MenuLayer l = menuStack.get(d >= 0 ? d : activeDepth());
            scrollMenu(l, l.scrollOffset + (sy < 0 ? -MENU_ROW_H : MENU_ROW_H));
            return true;
        }
        first = Math.clamp(first+(sy<0?1:-1),0,Math.max(0,matches.size()-rows()));
        layout();
        return true;
    }

    @Override public boolean keyPressed(KeyEvent e) {
        if (closing!=0) return true;
        if (menuItems != null) {
            menuKey(e);
            return true;
        }
        if (kind==Kind.DIALOG) return super.keyPressed(e);
        if (input!=null && !completion.isEmpty() && input.getCursorPosition()==query.length()
                && (e.isRight() || e.key()==com.mojang.blaze3d.platform.InputConstants.KEY_TAB)) {
            input.setValue(query+completion);
            return true;
        }
        if (input!=null && e.key()==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE && !query.isEmpty()) {
            input.setValue("");
            return true;
        }
        if (e.isUp() || e.isDown()) {
            if (matches.isEmpty()) return true;
            highlight = Math.floorMod(highlight+(e.isUp()?-1:1),matches.size());
            first = Math.clamp(first,Math.max(0,highlight-rows()+1),highlight);
            layout();
            return true;
        }
        if (input!=null && e.isSelection() && e.key()!=com.mojang.blaze3d.platform.InputConstants.KEY_SPACE && !matches.isEmpty()) {
            choose(matches.get(highlight));
            return true;
        }
        return super.keyPressed(e);
    }

    private void menuKey(KeyEvent e) {
        clearSideHover();
        int depth = activeDepth();
        MenuLayer l = menuStack.get(depth);
        boolean tab = e.key() == com.mojang.blaze3d.platform.InputConstants.KEY_TAB;
        if (e.key() == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE || e.isLeft()) {
            if (depth > 0) popSubmenu(true);
            else onClose();
        } else if (e.isUp() || e.isDown() || tab) {
            boolean back = e.isUp() || (tab && e.hasShiftDown());
            int next = l.highlight;
            if (next < 0) next = back ? lastSelectable(l) : firstSelectable(l);
            else for (int n = 0; n < l.entries.size(); n++) {
                next = Math.floorMod(next + (back ? -1 : 1), l.entries.size());
                if (selectable(l, next)) break;
            }
            if (!selectable(l, next)) return;
            l.highlight = next;
            if (depth == 0 && legacyMenuWidth && next < children().size()) setFocused(children().get(next));
            int rowTop = rowYOf(l, next), rowBottom = rowTop + entryHeight(l.entries.get(next));
            if (rowTop < listTop(l)) scrollMenu(l, l.scrollOffset + listTop(l) - rowTop);
            else if (rowBottom > listBottom(l)) scrollMenu(l, l.scrollOffset + listBottom(l) - rowBottom);
        } else if (e.isRight() && !e.repeat()) {
            // Right arrow only enters submenus; plain actions require Enter/Space so navigation cannot misfire them.
            if (selectable(l, l.highlight) && l.entries.get(l.highlight).isSubmenu()) {
                activateMenu(depth, l.highlight, true);
            }
        } else if (e.isSelection() && !e.repeat()) {
            // The first row is already highlighted on a keyboard open, so the repeat of the key
            // that opened the menu must not run it.
            activateMenu(depth, l.highlight, true);
        }
    }

    private float closeFrom;
    public int menuDepth() { return menuItems == null || closing != 0 ? 0 : (int) menuStack.stream().filter(l -> !l.closingSub).count(); }
    public boolean closing() { return closing!=0; }
    @Override public void removed() {
        clearMenuPress();
        super.removed();
    }

    @Override public void onClose() {
        if (closing!=0) return;
        clearMenuPress();
        if ((grows() || stretches() || morphs() || kind==Kind.SEARCH) && minecraft.getLastInputType().isKeyboard()) {
            // Report closing()/menuDepth() correctly to callers that still hold this popup.
            closing = System.nanoTime();
            if (anchor instanceof GlassButton button) button.motion.popupReturned(false);
            minecraft.gui.setScreen(parent);
            if (picked>=0) action.accept(picked);
            if(pendingAction!=null){Runnable run=pendingAction;pendingAction=null;run.run();}
            return;
        }
        closeFrom = kind==Kind.DIALOG?dialogOpacity():opacity;
        closing = System.nanoTime();
        // The root shrinks into its trigger while submenus retract into their own rows. They have to be gone before
        // the root lands, or their glass is left hanging in mid-air.
        for (int d = 1; d < menuStack.size(); d++) {
            MenuLayer l = menuStack.get(d);
            l.closingSub = l.fullClosing = true;
        }
    }

    @Override public void tick() {
        if (closing!=0 && (grows() || morphs() || stretches() ? landed :
                kind==Kind.SEARCH ? (landed || System.nanoTime()-closing>=280_000_000L) :
                System.nanoTime()-closing>=(kind==Kind.DIALOG?150000000L:220000000L))) {
            if ((grows() || stretches() || morphs()) && anchor instanceof GlassButton button)
                button.motion.popupReturned(!morphs());
            minecraft.gui.setScreen(parent);
            if (picked>=0) action.accept(picked);
            if(pendingAction!=null){Runnable run=pendingAction;pendingAction=null;run.run();}
        }
    }
}
