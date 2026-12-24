package dev.liquidglass.api;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.IntConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSequence;

/** A floating glass navigation bar with a draggable selection lens and an optional trailing action. */
public class GlassTabBar extends AbstractWidget implements Glass.Fonted {
    public static final int DEFAULT_HEIGHT = 32;
    public static final int DEFAULT_BOTTOM_MARGIN = 10;

    /** Controls how scroll input automatically minimizes and expands the tab bar (mirrors Apple TabBarMinimizeBehavior). */
    public enum MinimizeBehavior { NEVER, ON_SCROLL_DOWN, ON_SCROLL_UP }

    @FunctionalInterface
    public interface Icon {
        /** Draw around the given center using the supplied ARGB color. May be called in both color passes. */
        void draw(GuiGraphicsExtractor gui, int centerX, int centerY, int color, boolean selected);

        static Icon glyph(String glyph) {
            Objects.requireNonNull(glyph);
            return (gui,x,y,color,selected) -> {
                var font = Glass.font();
                Glass.centered(gui,font,glyph,x,y-font.lineHeight/2,color);
            };
        }

        static Icon search() {
            return (gui,x,y,c,selected) -> {
                gui.fill(x-3,y-5,x+1,y-4,c);
                gui.fill(x-4,y-4,x-3,y-3,c);
                gui.fill(x+1,y-4,x+2,y-3,c);
                gui.fill(x-5,y-3,x-4,y+1,c);
                gui.fill(x+2,y-3,x+3,y+1,c);
                gui.fill(x-4,y+1,x-3,y+2,c);
                gui.fill(x-3,y+2,x+1,y+3,c);
                for (int i=0;i<3;i++) gui.fill(x+1+i,y+1+i,x+3+i,y+3+i,c);
            };
        }
    }

    /** A tab may omit either its label or its icon. An empty badge is hidden. */
    public record Tab(Component label, Icon icon, String badge) {
        public Tab {
            if (label==null && icon==null) throw new IllegalArgumentException("A tab needs a label or an icon");
        }

        public static Tab of(Component label, Icon icon) { return new Tab(label,icon,null); }
        public static Tab of(Icon icon, Component label) { return of(label,icon); }
        public static Tab of(Icon icon, String label) { return of(Component.literal(label),icon); }
        public static Tab of(String glyph, Component label) { return of(label,Icon.glyph(glyph)); }
        public static Tab of(String glyph, String label) { return of(Component.literal(label),Icon.glyph(glyph)); }
        public static Tab of(Icon icon) { return of((Component)null,icon); }
        public static Tab label(Component label) { return of(label,(Icon)null); }
        public static Tab label(String label) { return label(Component.literal(label)); }
        public Tab withBadge(String badge) { return new Tab(label,icon,badge); }
        public Tab withBadge(int count) { return withBadge(count>0?Integer.toString(count):null); }
    }

    public record Action(Icon icon, Component narration, Runnable onPress) {
        public Action {
            Objects.requireNonNull(icon);
            Objects.requireNonNull(narration);
            Objects.requireNonNull(onPress);
        }

        public static Action of(Icon icon, Component narration, Runnable onPress) {
            return new Action(icon,narration,onPress);
        }

        public static Action of(String glyph, Component narration, Runnable onPress) {
            return of(Icon.glyph(glyph),narration,onPress);
        }

        public static Action search(Runnable onPress) {
            return of(Icon.search(),Component.literal("Search"),onPress);
        }
    }

    private static final double SETTLE = 2*Math.PI/0.4;
    // The lens travels faster than the bar minimizes. SETTLE stays separate so tuning one leaves the other's timing alone.
    private static final double TRAVEL = 2*Math.PI/0.32;
    private static final double SCROLL_THRESHOLD = 0.75;
    private static final double OFFSET_EPSILON = 1e-6;
    private enum Part { NONE, TABS, COMPACT, ACTION }

    private final IntConsumer onSelect;
    private final GlassLens center = new GlassLens(), lift = new GlassLens(), collapse = new GlassLens();
    private final GlassLens bodyPress = new GlassLens(), actionPress = new GlassLens();
    private final GlassLens bodyPullX = new GlassLens(), bodyPullY = new GlassLens();
    private final GlassLens actionPullX = new GlassLens(), actionPullY = new GlassLens();
    private final GlassLens bodyGrow = new GlassLens(), actionGrow = new GlassLens();
    private final GlassLens light = new GlassLens(), driftY = new GlassLens();
    private List<Tab> tabs;
    private int selected;
    private Action trailingAction;
    private Integer accentColor;
    private Font customFont;
    private MinimizeBehavior minimizeBehavior = MinimizeBehavior.NEVER;
    private double scrollAccum;
    private double lastScrollOffset = Double.NaN;
    private Boolean pendingMinimized;
    private boolean minimized, minimizedTouched, dragging, actionFocused, actionHovered;
    private Part pressed = Part.NONE;
    private int pressedTab;
    private double downX, downY, pointerX, pointerY;
    private float lensHitX, lensHitY;

    public GlassTabBar(int x, int y, int width, List<Tab> tabs, int selected, IntConsumer onSelect) {
        this(x,y,width,DEFAULT_HEIGHT,tabs,selected,onSelect);
    }

    public GlassTabBar(int x, int y, int width, int height, List<Tab> tabs, int selected, IntConsumer onSelect) {
        super(x,y,width,height,Component.empty());
        this.onSelect = Objects.requireNonNull(onSelect);
        setTabs(tabs);
        selectSilently(selected);
        center.place(tabFraction(this.selected));
        collapse.place(0);
        lift.place(0);
        driftY.place(0);
        bodyPress.place(0);
        actionPress.place(0);
    }

    public static GlassTabBar bottom(int screenWidth, int screenHeight, int width, List<Tab> tabs,
                                     int selected, IntConsumer onSelect) {
        return new GlassTabBar((screenWidth-width)/2,screenHeight-DEFAULT_BOTTOM_MARGIN-DEFAULT_HEIGHT,
            width,tabs,selected,onSelect);
    }

    public int selected() { return selected; }

    /** Selects a tab, wrapping at either end, and notifies the listener when the selection changes. */
    public void select(int index) {
        int previous = selected;
        selectSilently(index);
        if (selected!=previous) onSelect.accept(selected);
    }

    public void selectSilently(int index) {
        selected = Math.floorMod(index,tabs.size());
        var label = tabs.get(selected).label();
        setMessage(label!=null?label:Component.literal("Tab "+(selected+1)));
    }

    public List<Tab> tabs() { return tabs; }

    /** Replaces the tabs without notifying the listener, keeping the current index when possible. */
    public void setTabs(List<Tab> tabs) {
        var copy = List.copyOf(tabs);
        if (copy.isEmpty()) throw new IllegalArgumentException("A tab bar needs at least one tab");
        this.tabs = copy;
        pressed = Part.NONE;
        pendingMinimized = null;
        selectSilently(Math.min(selected,copy.size()-1));
    }

    public void setBadge(int index, String badge) {
        var updated = new ArrayList<>(tabs);
        updated.set(index,tabs.get(index).withBadge(badge));
        tabs = List.copyOf(updated);
    }

    public void setBadge(int index, int count) { setBadge(index,count>0?Integer.toString(count):null); }

    public GlassTabBar withTrailingAction(Action action) { setTrailingAction(action); return this; }

    /** Pass null to remove the action. */
    public void setTrailingAction(Action action) {
        trailingAction = action;
        if (action==null) actionFocused = false;
        pressed = Part.NONE;
        pendingMinimized = null;
    }

    public boolean minimized() { return minimized; }
    public GlassTabBar withMinimized(boolean minimized) { setMinimized(minimized); return this; }

    public void setMinimized(boolean minimized) {
        pendingMinimized = null;
        minimizedTouched = true;
        if (this.minimized==minimized) return;
        this.minimized = minimized;
        pressed = Part.NONE;
    }

    private void requestMinimized(boolean target) {
        if (pressed!=Part.NONE) {
            pendingMinimized = target;
            return;
        }
        setMinimized(target);
    }

    public MinimizeBehavior minimizeBehavior() { return minimizeBehavior; }
    public GlassTabBar withMinimizeBehavior(MinimizeBehavior behavior) { setMinimizeBehavior(behavior); return this; }

    public void setMinimizeBehavior(MinimizeBehavior behavior) {
        this.minimizeBehavior = Objects.requireNonNull(behavior);
        scrollAccum = 0;
        lastScrollOffset = Double.NaN;
        pendingMinimized = null;
    }

    /**
     * Updates minimized state from a wheel/trackpad scroll delta (Minecraft Screen#mouseScrolled convention:
     * negative deltaY scrolls down, positive deltaY scrolls up).
     */
    public void onScroll(double deltaY) {
        if (minimizeBehavior==MinimizeBehavior.NEVER || deltaY==0 || pressed!=Part.NONE) return;
        if (scrollAccum!=0 && Math.signum(scrollAccum)!=Math.signum(deltaY)) scrollAccum = 0;
        scrollAccum += deltaY;
        if (Math.abs(scrollAccum)<SCROLL_THRESHOLD) return;
        boolean down = scrollAccum<0;
        scrollAccum = 0;
        setMinimized(minimizeBehavior==MinimizeBehavior.ON_SCROLL_DOWN ? down : !down);
    }

    /**
     * Updates minimized state from a scroll delta and current scroll offset (0 = top).
     * Returning to the top automatically expands when using ON_SCROLL_DOWN.
     */
    public void onScroll(double deltaY, double scrollOffset) {
        if (minimizeBehavior==MinimizeBehavior.ON_SCROLL_DOWN && scrollOffset<=0) {
            scrollAccum = 0;
            requestMinimized(false);
            return;
        }
        if (pressed!=Part.NONE) {
            pendingMinimized = null;
            return;
        }
        onScroll(deltaY);
    }

    /**
     * Updates minimized state from a continuous scroll position (e.g. scrollbar drag or inertia).
     * Increasing scrollOffset represents scrolling down.
     */
    public void onScrollOffset(double scrollOffset, double maxScrollOffset) {
        if (minimizeBehavior==MinimizeBehavior.NEVER) {
            lastScrollOffset = scrollOffset;
            return;
        }
        if (minimizeBehavior==MinimizeBehavior.ON_SCROLL_DOWN && scrollOffset<=0) {
            lastScrollOffset = scrollOffset;
            requestMinimized(false);
            return;
        }
        if (minimizeBehavior==MinimizeBehavior.ON_SCROLL_UP && maxScrollOffset>0 && scrollOffset>=maxScrollOffset) {
            lastScrollOffset = scrollOffset;
            requestMinimized(false);
            return;
        }
        // Moving away from the boundary cancels any stale deferred boundary expand.
        if (pressed!=Part.NONE) {
            pendingMinimized = null;
            lastScrollOffset = scrollOffset;
            return;
        }
        if (Double.isNaN(lastScrollOffset)) {
            lastScrollOffset = scrollOffset;
            return;
        }
        double delta = scrollOffset-lastScrollOffset;
        lastScrollOffset = scrollOffset;
        // Minimize immediately on scroll movement in the configured direction (matching Apple TabBarMinimizeBehavior).
        if (Math.abs(delta)<=OFFSET_EPSILON) return;
        boolean down = delta>0;
        setMinimized(minimizeBehavior==MinimizeBehavior.ON_SCROLL_DOWN ? down : !down);
    }

    public GlassTabBar withAccentColor(int argb) { setAccentColor(argb); return this; }
    /** Pass 0 to restore the default iOS blue accent. */
    public void setAccentColor(int argb) { accentColor = argb==0?null:argb; }

    public Font font() { return customFont!=null ? customFont : Glass.font(); }
    public GlassTabBar withFont(Font font) { setFont(font); return this; }
    /** Sets a custom font for this tab bar. Pass null to follow Glass.font(). */
    public void setFont(Font font) { customFont = font; }
    @Override public Font glassFont() { return customFont; }

    private record Layout(double left, double middleY, double width, double height, double pad,
                          double actionX, double actionSize) {
        double middleX() { return left+width/2; }
        double span() { return width-2*pad; }
        double at(double fraction) { return left+pad+fraction*span(); }
        double fraction(double x) { return (x-left-pad)/span(); }

        Part hit(double x, double y, boolean minimized) {
            if (actionSize>0 && inCapsule(x-actionX,y-middleY,actionSize,actionSize)) return Part.ACTION;
            if (height>0 && inCapsule(x-middleX(),y-middleY,width,height)) return minimized?Part.COMPACT:Part.TABS;
            return Part.NONE;
        }

        private static boolean inCapsule(double x, double y, double w, double h) {
            double r = h/2;
            return Math.hypot(Math.max(0,Math.abs(x)-w/2+r),y)<r;
        }
    }

    private Layout layout(double compact) {
        boolean action = trailingAction!=null;
        // Keep both hit targets inside the widget even when a screen narrows it.
        double gap = action?Math.min(Math.max(4,Math.round(height*8f/62f)),width/3.0):0;
        double diameter = Math.min(height,(width-gap)/(action?2:1));
        double expandedWidth = action?width-diameter-gap:width;
        double compactSize = Math.round(diameter*0.86);
        double barHeight = mix(diameter,compactSize,compact);
        double barWidth = mix(expandedWidth,compactSize,compact);
        double pad = Math.min(Math.max(2,Math.round(height*4f/62f)),barHeight/4);
        // Scale the trailing action capsule together with the minimized tab circle so both match when compact.
        return new Layout(getX(),getY()+height/2.0,barWidth,barHeight,pad,
            getX()+width-barHeight/2,action?barHeight:0);
    }

    /** Returns {centerX, centerY, width, height} of the trailing action capsule for search popup morphing, or null. */
    double[] trailingActionRect() {
        if (trailingAction==null) return null;
        var layout = currentLayout();
        if (layout.actionSize()<=0) return null;
        return new double[]{layout.actionX(),layout.middleY(),layout.actionSize(),layout.actionSize()};
    }

    private static double mix(double from, double to, double amount) { return from+(to-from)*amount; }
    private double tabFraction(int index) { return (index+0.5)/tabs.size(); }
    private int tabAt(Layout layout, double x) { return Math.clamp((int)(layout.fraction(x)*tabs.size()),0,tabs.size()-1); }
    private Layout currentLayout() { return layout(Math.clamp(collapse.position(),0,1)); }

    @Override protected boolean areCoordinatesInRectangle(double x,double y) {
        return width>0 && height>0 && currentLayout().hit(x,y,minimized)!=Part.NONE;
    }

    @Override public void onClick(MouseButtonEvent event, boolean twice) {
        var layout = currentLayout();
        pressed = layout.hit(event.x(),event.y(),minimized);
        pendingMinimized = null;
        actionFocused = pressed==Part.ACTION;
        pointerX = downX = event.x();
        pointerY = downY = event.y();
        dragging = false;
        if (pressed==Part.TABS) pressedTab = tabAt(layout,pointerX);
    }

    @Override protected void onDrag(MouseButtonEvent event, double dx, double dy) {
        pointerX = event.x();
        pointerY = event.y();
        if (pressed==Part.TABS && Math.abs(pointerX-downX)>=2) dragging = true;
    }

    @Override public void onRelease(MouseButtonEvent event) {
        var capture = pressed;
        pressed = Part.NONE;
        Boolean deferred = pendingMinimized;
        pendingMinimized = null;
        minimizedTouched = false;
        if (isActive()) {
            var layout = currentLayout();
            var hit = layout.hit(event.x(),event.y(),minimized);
            switch (capture) {
                case ACTION -> { if (hit==Part.ACTION) trailingAction.onPress().run(); }
                case COMPACT -> { if (hit==Part.COMPACT) setMinimized(false); }
                case TABS -> {
                    if (dragging || hit==Part.TABS) select(tabAt(layout,event.x()));
                }
                case NONE -> {}
            }
        }
        // Only apply a deferred scroll boundary change when the release action itself did not explicitly change minimized state.
        if (!minimizedTouched && deferred!=null) setMinimized(deferred);
    }

    @Override public void setFocused(boolean focused) {
        super.setFocused(focused);
        if (!focused) {
            pressed = Part.NONE;
            pendingMinimized = null;
            actionFocused = false;
        }
    }

    @Override public void setVisible(boolean visible) {
        super.setVisible(visible);
        if (!visible) {
            pressed = Part.NONE;
            pendingMinimized = null;
        }
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (!isActive() || pressed!=Part.NONE) return false;
        if (event.isDown() && trailingAction!=null) {
            actionFocused = true;
        } else if (event.isUp() && actionFocused) {
            actionFocused = false;
        } else if (event.isSelection()) {
            if (event.repeat()) return true;
            if (actionFocused && trailingAction!=null) {
                actionPress.kick(12);
                trailingAction.onPress().run();
            } else if (minimized) {
                setMinimized(false);
            } else {
                onSelect.accept(selected);
            }
        } else {
            int next;
            if (event.isLeft()) next = selected-1;
            else if (event.isRight()) next = selected+1;
            else if (event.key()==InputConstants.KEY_HOME) next = 0;
            else if (event.key()==InputConstants.KEY_END) next = tabs.size()-1;
            else return false;
            actionFocused = false;
            select(next);
        }
        return true;
    }

    @Override protected void updateWidgetNarration(NarrationElementOutput output) {
        if (trailingAction!=null && (actionFocused || !isFocused() && actionHovered)) {
            output.add(NarratedElementType.TITLE,wrapDefaultNarrationMessage(trailingAction.narration()));
            if (isFocused()) output.add(NarratedElementType.USAGE,"Up arrow returns to the tabs. Press Enter to activate.");
            return;
        }
        output.add(NarratedElementType.TITLE,getMessage());
        output.add(NarratedElementType.POSITION,Component.translatable("narrator.position.object_list",selected+1,tabs.size()));
        var badge = tabs.get(selected).badge();
        if (badge!=null && !badge.isEmpty()) output.add(NarratedElementType.HINT,Component.literal(badge));
        if (isFocused()) {
            String usage = minimized?"Press Enter to expand.":"Use the left and right arrows to select a tab.";
            output.add(NarratedElementType.USAGE,trailingAction!=null?usage+" Down arrow moves to the action.":usage);
        }
    }

    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor gui) {
        if (width<=0 || height<=0) return;
        if (Minecraft.getInstance().gui.screen() instanceof GlassPopup popup && popup.hidesAnchor(this)) {
            // Reset transient lens state while hidden behind a morphed popup so closing it never resumes stale drift.
            lift.place(0);
            driftY.place(0);
            light.place(0);
            center.place(tabFraction(selected));
            return;
        }
        double compact = Math.clamp(collapse.follow(minimized?1:0,SETTLE,0.85),0,1);
        var layout = layout(compact);
        boolean tabsHeld = isActive() && pressed==Part.TABS;
        boolean compactHeld = isActive() && pressed==Part.COMPACT;
        boolean bodyHeld = tabsHeld || compactHeld;
        boolean actionHeld = isActive() && pressed==Part.ACTION;
        var hoverPart = isHovered()?layout.hit(gui.mouseX(),gui.mouseY(),minimized):Part.NONE;
        actionHovered = hoverPart==Part.ACTION;
        boolean bodyHovered = hoverPart==Part.TABS || hoverPart==Part.COMPACT;

        // Apply Liquid Glass rubber-band pull & squash matching GlassMotion so dragging/pulling feels alive.
        double bodySize = 2*Math.max(layout.width(),layout.height());
        double pullOffX = !bodyHeld ? 0 : compactHeld ? (pointerX-downX)
            : (pointerX-Math.clamp(pointerX,layout.left(),layout.left()+layout.width()));
        double pullOffY = !bodyHeld ? 0 : (pointerY-downY);
        double bx = rubberPull(bodyPullX,pullOffX,layout.width(),bodySize,compactHeld,bodyHeld);
        double by = rubberPull(bodyPullY,pullOffY,layout.height(),bodySize,true,bodyHeld);
        double bkx = pullScale(bodyPullX,layout.width(),compactHeld);
        double bky = pullScale(bodyPullY,layout.height(),true);
        double bgrow = 1+bodyGrow.follow(bodyHeld?0.03:bodyHovered?0.015:0,16,0.6);
        double bsx = bgrow*bkx/Math.sqrt(bky);
        double bsy = bgrow*bky/Math.sqrt(bkx);
        double movedW = layout.width()*bsx, movedH = layout.height()*bsy;
        var movedLayout = new Layout(layout.middleX()+bx-movedW/2,layout.middleY()+by,
            movedW,movedH,layout.pad(),layout.actionX(),layout.actionSize());

        double target = tabFraction(tabsHeld?pressedTab:selected);
        double end = 0.5/tabs.size();
        boolean tracking = tabsHeld && dragging;
        if (tracking) target = Math.clamp(movedLayout.fraction(pointerX),end,1-end);
        double position = center.follow(target,tracking?32:TRAVEL,tracking?0.90:0.88);
        double speed = center.speed()*movedLayout.span();
        // Use the harmonic oscillator's mechanical energy sqrt(e^2 + (v/omega)^2) as the moving test. Because damping
        // only dissipates this energy (dE/dt <= 0), once contraction starts after a tap or fast drag release it can never
        // re-trigger on overshoot, while normal tap switches still overlap landing with final deceleration (~340 ms total).
        double slotErr = (position-target)*tabs.size();
        double slotVel = center.speed()*tabs.size();
        boolean moving = Math.hypot(slotErr,slotVel/TRAVEL)>0.16;
        boolean floating = !minimized && (tabsHeld || moving);
        // Match iOS 26.5 _UILiquidLensView: lift crisply, then land nearly critically damped. There is no bounce and no
        // white bloom on landing, whether it follows a drag, a tap or the keyboard.
        double open = Math.clamp(lift.follow(floating?1:0,floating?28:30,floating?0.78:0.94),0,1.12);
        double openClamped = Math.min(open,1);
        double flatten = GlassLens.smooth(0.22,0.85,compact);
        double cx = mix(movedLayout.at(Math.clamp(position,end,1-end)),movedLayout.middleX(),flatten);
        // Spring the vertical drift back after release. Dropping it with the pointer would snap the lens in one frame.
        double targetDriftY = tabsHeld ? Math.clamp((pointerY-downY)*0.22,-5,5) : 0;
        double lensDriftY = driftY.follow(targetDriftY,tabsHeld?32:30,0.94)*openClamped;
        double cy = movedLayout.middleY();
        double pillWidth = mix(movedLayout.span()/tabs.size(),movedLayout.span(),flatten);
        double pillHeight = movedLayout.height()-2*movedLayout.pad();
        double stretch = Math.min(Math.abs(speed)*0.00045,0.08)*openClamped;
        double lensWidth = pillWidth*(1+0.26*open+stretch);
        double lensHeight = pillHeight*(1+0.54*open-0.45*stretch);
        if (tabsHeld) {
            lensHitX = (float)Math.clamp(pointerX-cx,-lensWidth/2,lensWidth/2);
            lensHitY = (float)Math.clamp(pointerY-(cy+lensDriftY),-lensHeight/2,lensHeight/2);
        }
        float shine = (float)light.follow(tabsHeld?1:0,22,1);
        float alpha = getAlpha()*(isActive()?1f:0.4f);
        boolean pale = Glass.light();
        // Match the iOS 26 system blue tint (#0088FF light, #2997FF dark) unless overridden.
        int accent = accentColor!=null?accentColor:pale?0xff0088ff:0xff2997ff;
        float press = (float)bodyPress.follow(bodyHeld?1:0,17.6,0.59);
        Glass.capsule(gui,movedLayout.middleX(),cy,movedLayout.width(),movedLayout.height(),press,
            (float)(pointerX-movedLayout.middleX()),(float)(pointerY-cy),0,0,0,alpha);
        var activeFont = font();
        Glass.withFont(activeFont, () -> drawAction(gui,layout,actionHeld,accent,alpha));

        boolean keyboardFocus = isFocused() && !actionFocused && !Minecraft.getInstance().getLastInputType().isMouse();
        // Hide the resting pill while the lens is lifted, then bloom it inside the contracting bounds. It shares the lens
        // centre, including the vertical drift, so the two stay concentric until the lens has landed.
        double restMix = 1.0-GlassLens.smooth(0.12,0.65,openClamped);
        double settleW = mix(pillWidth,lensWidth,openClamped);
        double settleH = mix(pillHeight,lensHeight,openClamped);
        int restingPill = pale ? 0x20000000 : 0x2cffffff;
        double pillStrength = alpha*restMix*(1-flatten)*(keyboardFocus?1.4:1.0);
        if (pillStrength>0.004) {
            pill(gui,cx,cy+lensDriftY,settleW,settleH,opacity(restingPill,pillStrength));
        }
        Glass.withFont(activeFont, () -> drawContents(gui,activeFont,movedLayout,flatten,cx,lensWidth,accent,alpha,pale));
        // In glass.fsh every tabBarLens effect, including its shadow, reaches zero at open == 0. Keeping the pass active
        // while minimized lets scroll-triggered collapse contract and fade smoothly with (1 - flatten) instead of popping off.
        float lensAlpha = openClamped>0.004 && flatten<0.995
            ? (float)(GlassLens.smooth(0.0,0.02,openClamped)*(1-flatten)) : 0f;
        if (lensAlpha*alpha>0.004) {
            Glass.tabBarLens(gui,cx,cy+lensDriftY,lensWidth,lensHeight,openClamped,lensHitX,lensHitY,
                shine*(float)openClamped,0f,0f,lensAlpha*alpha);
        }
        handleCursor(gui);
    }

    private static double rubberPull(GlassLens spring, double offset, double length, double size, boolean small, boolean held) {
        double limit = small ? Math.min(7,2+0.12*length) : Math.min(6,2+0.025*length);
        double target = offset*0.45/(1+Math.abs(offset)*0.45/Math.max(limit,0.5));
        double omega = 2*Math.PI/(held?0.18+0.0005*size:0.48);
        return spring.follow(held?target:0,omega,held?1:0.58);
    }

    private static double pullScale(GlassLens spring, double length, boolean small) {
        return 1+Math.min(small?0.16:0.08,0.45*Math.abs(spring.position())/Math.max(length,1)+0.00006*Math.abs(spring.speed()));
    }

    private void drawAction(GuiGraphicsExtractor gui, Layout layout, boolean held, int accent, float alpha) {
        float press = (float)actionPress.follow(held?1:0,17.6,0.59);
        if (trailingAction==null) return;
        double diameter = layout.actionSize();
        double ax = rubberPull(actionPullX,held?pointerX-downX:0,diameter,2*diameter,true,held);
        double ay = rubberPull(actionPullY,held?pointerY-downY:0,diameter,2*diameter,true,held);
        double akx = pullScale(actionPullX,diameter,true);
        double aky = pullScale(actionPullY,diameter,true);
        double agrow = 1+actionGrow.follow(held?0.06:actionHovered?0.03:0,16,0.6);
        double asx = agrow*akx/Math.sqrt(aky);
        double asy = agrow*aky/Math.sqrt(akx);
        double x = layout.actionX()+ax, y = layout.middleY()+ay;
        Glass.capsule(gui,x,y,diameter*asx,diameter*asy,press,(float)(pointerX-x),(float)(pointerY-y),
            Math.clamp(press,0,1),0,0,alpha);
        boolean highlighted = held || isFocused() && actionFocused;
        int ix = (int)Math.round(x), iy = (int)Math.round(y);
        var pose = gui.pose();
        pose.pushMatrix();
        pose.translate((float)(x-ix),(float)(y-iy));
        trailingAction.icon().draw(gui,ix,iy,opacity(highlighted?accent:Glass.ink(),alpha),highlighted);
        pose.popMatrix();
    }

    private void drawContents(GuiGraphicsExtractor gui, Font font, Layout layout, double compact, double cx, double lensWidth,
                              int accent, float alpha, boolean pale) {
        int left = (int)Math.ceil(layout.left()+layout.pad());
        int right = (int)Math.floor(layout.left()+layout.width()-layout.pad());
        if (left>=right) return;
        int top = (int)Math.floor(layout.middleY()-layout.height()/2);
        int bottom = (int)Math.ceil(layout.middleY()+layout.height()/2);
        int selectLeft = Math.clamp((int)Math.round(cx-lensWidth/2),left,right);
        int selectRight = Math.clamp((int)Math.round(cx+lensWidth/2),left,right);
        // Normal and bold glyphs have different advances. Keep the two colors in
        // disjoint regions so the foreground copy contains just one set of strokes.
        int ink = Glass.ink();
        drawTabPass(gui,font,layout,compact,left,selectLeft,top,bottom,ink,alpha,false);
        drawTabPass(gui,font,layout,compact,selectRight,right,top,bottom,ink,alpha,false);
        drawTabPass(gui,font,layout,compact,selectLeft,selectRight,top,bottom,accent,alpha,true);
        if (compact<1) {
            gui.enableScissor(left,top,right,bottom);
            drawBadges(gui,font,layout,compact,alpha*(1-compact),pale);
            gui.disableScissor();
        }
    }

    private void drawTabPass(GuiGraphicsExtractor gui, Font font, Layout layout, double compact, int left, int right,
                             int top, int bottom, int color, float alpha, boolean accent) {
        if (left>=right) return;
        gui.enableScissor(left,top,right,bottom);
        double slot = layout.span()/tabs.size();
        for (int i=0;i<tabs.size();i++) {
            boolean activeTab = i==selected;
            if (!activeTab && compact>=1) continue;
            Tab tab = tabs.get(i);
            double x = layout.at(tabFraction(i));
            if (activeTab) x = mix(x,layout.middleX(),compact);
            boolean stacked = tab.icon()!=null && tab.label()!=null;
            double lift = Math.min(5,layout.height()*0.16)*(1-compact);
            double cy = layout.middleY();
            if (tab.icon()!=null) {
                double iconY = cy-(stacked?lift:0);
                int ix = (int)Math.round(x), iy = (int)Math.round(iconY);
                // Preserve subpixel centering so icons sit dead-center inside compact circular capsules.
                var pose = gui.pose();
                pose.pushMatrix();
                pose.translate((float)(x-ix),(float)(iconY-iy));
                tab.icon().draw(gui,ix,iy,opacity(color,alpha*(activeTab?1:1-compact)),accent);
                pose.popMatrix();
            }
            if (tab.label()!=null && (!stacked || compact<1)) {
                int ink = opacity(color,alpha*(activeTab && !stacked?1:1-compact));
                double space = activeTab?mix(slot,layout.span(),compact):slot;
                double y = cy+(stacked?Math.min(6.0,layout.height()*0.19):0);
                drawLabel(gui,font,tab.label(),x,y,space-4,0.80,ink,accent);
            }
        }
        gui.disableScissor();
    }

    private void drawBadges(GuiGraphicsExtractor gui, Font font, Layout layout, double compact, double alpha, boolean pale) {
        for (int i=0;i<tabs.size();i++) {
            Tab tab = tabs.get(i);
            String badge = tab.badge();
            if (badge==null || badge.isEmpty()) continue;
            double center = layout.at(tabFraction(i));
            if (i==selected) center = mix(center,layout.middleX(),compact);
            double h = Math.min(9,layout.height()/2);
            double w = Math.min(layout.span()/tabs.size(),Math.max(h,font.width(badge)*0.65+4));
            double x = center+(tab.icon()!=null?6:Math.min(10,layout.span()/tabs.size()/3));
            double y = layout.middleY()-Math.min(10,layout.height()*0.28);
            int px = (int)Math.round(x-w/2), py = (int)Math.round(y-h/2);
            int pw = (int)Math.round(w), ph = (int)Math.round(h);
            Glass.pill(gui,px,py,pw,ph,opacity(pale?0xffff3b30:0xffff453a,alpha));
            // Align badge text to the rounded pill's actual geometric center so single digits sit dead-center.
            drawLabel(gui,font,Component.literal(badge),px+pw/2.0,py+ph/2.0,pw-2,0.65,opacity(0xffffffff,alpha),false);
        }
    }

    private static void drawLabel(GuiGraphicsExtractor gui, Font font, Component label, double x, double y,
                                  double available, double maxScale, int color, boolean bold) {
        if (available<=0 || color>>>24==0) return;
        var text = label.getVisualOrderText();
        FormattedCharSequence run = sink -> text.accept((i,style,cp) -> sink.accept(i,style.withColor((TextColor)null).withBold(false),cp));
        int width = font.width(run);
        if (width==0) return;
        double scale = Math.min(maxScale,available/width);
        // Minecraft glyph advances include 1px trailing gap and 2px line descent below cap height (7px cap in 9px lineHeight).
        float inkCenterX = Math.max(0f,width-1f)/2f;
        float inkCenterY = Math.max(1f,font.lineHeight-2f)/2f;
        var pose = gui.pose();
        pose.pushMatrix();
        pose.translate((float)x,(float)y).scale((float)scale).translate(-inkCenterX,-inkCenterY);
        gui.text(font,run,0,0,color,false);
        pose.popMatrix();
    }

    private static void pill(GuiGraphicsExtractor gui,double x,double y,double w,double h,int color) {
        Glass.pill(gui,(int)Math.round(x-w/2),(int)Math.round(y-h/2),(int)Math.round(w),(int)Math.round(h),color);
    }

    private static int opacity(int argb, double opacity) {
        return (argb&0x00ffffff) | (int)Math.round((argb>>>24)*Math.clamp(opacity,0,1))<<24;
    }
}
