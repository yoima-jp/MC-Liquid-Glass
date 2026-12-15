package dev.liquidglass.ui.mixin;

import dev.liquidglass.ui.GlassButtonHook;
import dev.liquidglass.ui.GlassUi;
import dev.liquidglass.ui.RecipeBookAnimHook;
import dev.liquidglass.ui.SearchBoxHook;
import dev.liquidglass.ui.SearchDropdownOverlay;
import java.lang.ref.WeakReference;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractContainerWidget;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.gui.screens.recipebook.OverlayRecipeComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.RecipeBookMenu;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Turns the Recipe Book into a Liquid Glass Menu-like surface:
 * - Expands fluidly from the recipe book button using GlassPopup.Kind.MENU's 5-spring physics
 * - Renders a frosted Liquid Glass panel, side tabs, and blur-fade content
 * - Retracts back into the recipe book button on close (via toggle button or Esc/setVisible(false))
 *   without letting tick() cut off the animation, then greets the button with a 160ms settle swell
 */
@Mixin(RecipeBookComponent.class)
abstract class RecipeBookComponentMixin<T extends RecipeBookMenu> extends AbstractContainerWidget implements RecipeBookAnimHook {
    @Shadow protected Minecraft minecraft;
    @Shadow protected CycleButton<Boolean> filterButton;
    @Shadow private EditBox searchBox;
    @Shadow @Final private List<AbstractWidget> children;
    @Shadow @Final private OverlayRecipeComponent overlay;
    @Shadow private TabNavigationBar tabBar;

    @Shadow public abstract void setVisible(boolean visible);
    @Shadow protected abstract void sendUpdateSettings();
    @Shadow public abstract boolean closeOverlay();

    @Unique private final GlassUi.Spring liquidglass$pace = new GlassUi.Spring();
    @Unique private final GlassUi.Spring liquidglass$edge = new GlassUi.Spring();
    @Unique private final GlassUi.Spring liquidglass$size = new GlassUi.Spring();
    @Unique private final GlassUi.Spring liquidglass$across = new GlassUi.Spring();
    @Unique private final GlassUi.Spring liquidglass$breadth = new GlassUi.Spring();

    @Unique private WeakReference<AbstractWidget> liquidglass$anchor;
    @Unique private boolean liquidglass$closing;
    @Unique private boolean liquidglass$suppressVisibilityHook;
    @Unique private boolean liquidglass$draggingFilter;
    @Unique private float liquidglass$opacity = 1f;
    @Unique private long liquidglass$lastStep;
    @Unique private int liquidglass$clipLeft, liquidglass$clipTop, liquidglass$clipRight, liquidglass$clipBottom;

    protected RecipeBookComponentMixin(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Override
    public void liquidglass$bindAnchor(AbstractWidget button) {
        liquidglass$anchor = button == null ? null : new WeakReference<>(button);
    }

    @Override
    public void liquidglass$syncInitialState() {
        liquidglass$closing = false;
        liquidglass$lastStep = System.nanoTime();
        double val = isVisible() ? 1 : 0;
        liquidglass$resetSprings(val);
        liquidglass$opacity = isVisible() ? 1f : 0f;
    }

    @Override
    public boolean liquidglass$isEffectivelyOpen() {
        return isVisible() && !liquidglass$closing;
    }

    @Override
    public boolean liquidglass$isClosing() {
        return liquidglass$closing;
    }

    @Override
    public boolean liquidglass$isAnimating() {
        return liquidglass$closing || (isVisible() && liquidglass$opacity < 0.98f);
    }

    @Override
    public void liquidglass$finishClosingImmediately() {
        if (!liquidglass$closing) return;
        liquidglass$closing = false;
        liquidglass$opacity = 0f;
        liquidglass$resetSprings(0);
        liquidglass$suppressVisibilityHook = true;
        try {
            setVisible(false);
            sendUpdateSettings();
        } finally {
            liquidglass$suppressVisibilityHook = false;
        }
    }

    @Unique
    private void liquidglass$resetSprings(double value) {
        liquidglass$pace.place(value);
        liquidglass$edge.place(value);
        liquidglass$size.place(value);
        liquidglass$across.place(value);
        liquidglass$breadth.place(value);
    }

    @Unique
    private double liquidglass$menuStep(GlassUi.Spring spring, double period, double bounce) {
        return !liquidglass$closing
            ? spring.follow(1, 2 * Math.PI / period, 1 - bounce)
            : spring.follow(0, 2 * Math.PI / 0.44, 0.9);
    }

    @Unique
    private void liquidglass$beginClosing() {
        // Defer book.setOpen(false) until retraction completes so vanilla tick() does not snap us
        // invisible mid-animation. Screen removal flushes via liquidglass$finishClosingImmediately().
        liquidglass$closing = true;
        liquidglass$lastStep = System.nanoTime();
        closeOverlay();
        if (searchBox != null) {
            searchBox.setFocused(false);
            SearchDropdownOverlay.clearIf(searchBox);
        }
    }

    @Inject(method = "initVisuals", at = @At("RETURN"))
    private void liquidglass$tagRecipeSearch(CallbackInfo ci) {
        if (searchBox instanceof SearchBoxHook hook) {
            hook.liquidglass$markAsRecipeSearch();
        }
    }

    @Inject(method = "toggleVisibility", at = @At("HEAD"), cancellable = true)
    private void liquidglass$animateToggle(CallbackInfo ci) {
        if (liquidglass$suppressVisibilityHook) return;
        if (!isVisible()) {
            liquidglass$closing = false;
            liquidglass$lastStep = System.nanoTime();
            liquidglass$resetSprings(0);
            liquidglass$opacity = 0f;
            liquidglass$suppressVisibilityHook = true;
            try {
                setVisible(true);
            } finally {
                liquidglass$suppressVisibilityHook = false;
            }
            ci.cancel();
            return;
        }
        if (liquidglass$closing) {
            // Re-clicked mid-retraction: smoothly reverse back into opening.
            liquidglass$closing = false;
            liquidglass$lastStep = System.nanoTime();
            ci.cancel();
            return;
        }
        liquidglass$beginClosing();
        ci.cancel();
    }

    // Intercept direct setVisible(false) calls (e.g. Esc key) so they also retract fluidly.
    @Inject(method = "setVisible", at = @At("HEAD"), cancellable = true)
    private void liquidglass$interceptHide(boolean visible, CallbackInfo ci) {
        if (liquidglass$suppressVisibilityHook) return;
        if (!visible && isVisible()) {
            if (!liquidglass$closing) liquidglass$beginClosing();
            ci.cancel();
        } else if (visible && liquidglass$closing) {
            liquidglass$closing = false;
            ci.cancel();
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void liquidglass$ignoreClicksWhileAnimating(MouseButtonEvent event, boolean doubleClick,
                                                        CallbackInfoReturnable<Boolean> cir) {
        if (liquidglass$closing || liquidglass$opacity < 0.85f) {
            cir.setReturnValue(false);
            return;
        }
        // Let vanilla OverlayRecipeComponent handle both clicks inside it and outside-click dismissal.
        if (overlay.isVisible()) {
            return;
        }
        // Category side tabs sit outside the left edge of the main recipe panel; allow clicks on them.
        boolean onSideTabs = tabBar != null && tabBar.isMouseOver(event.x(), event.y());
        if (!onSideTabs && (event.x() < liquidglass$clipLeft || event.x() >= liquidglass$clipRight
            || event.y() < liquidglass$clipTop || event.y() >= liquidglass$clipBottom)) {
            cir.setReturnValue(false);
            return;
        }
        // Track press on the craftable filter switch so drag & release events forward to it.
        if (event.isLeftMouse() && filterButton != null && filterButton.isVisible()
            && filterButton.isMouseOver(event.x(), event.y())) {
            liquidglass$draggingFilter = true;
        }
    }

    @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
    private void liquidglass$forwardFilterDrag(MouseButtonEvent event, double dx, double dy,
                                               CallbackInfoReturnable<Boolean> cir) {
        if (liquidglass$draggingFilter && filterButton != null && filterButton.isVisible()) {
            filterButton.mouseDragged(event, dx, dy);
            cir.setReturnValue(true);
        }
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (liquidglass$draggingFilter) {
            liquidglass$draggingFilter = false;
            if (filterButton != null && filterButton.isVisible()) {
                filterButton.mouseReleased(event);
                return true;
            }
        }
        return super.mouseReleased(event);
    }

    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"), cancellable = true)
    private void liquidglass$renderMenuPanel(GuiGraphicsExtractor gui, CallbackInfo ci) {
        if (liquidglass$draggingFilter && !dev.liquidglass.ui.MouseState.isLeftDown()) {
            liquidglass$draggingFilter = false;
        }
        long now = System.nanoTime();
        double dt = liquidglass$lastStep == 0 ? 1.0 / 60.0 : Math.min(1.0 / 30.0, (now - liquidglass$lastStep) * 1e-9);
        liquidglass$lastStep = now;

        int panelX = getX();
        int panelY = getY();
        int panelW = RecipeBookComponent.IMAGE_WIDTH;
        int panelH = RecipeBookComponent.IMAGE_HEIGHT;

        AbstractWidget anchor = liquidglass$anchor == null ? null : liquidglass$anchor.get();
        double ax = anchor != null ? anchor.getX() + anchor.getWidth() * 0.5 : panelX + panelW * 0.5;
        double ay = anchor != null ? anchor.getY() + anchor.getHeight() * 0.5 : panelY + panelH * 0.5;
        double aw = anchor != null ? anchor.getWidth() * 0.5 : 10;
        double ah = anchor != null ? anchor.getHeight() * 0.5 : 9;

        double cx = panelX + panelW * 0.5;
        double cy = panelY + panelH * 0.5;
        double hw = panelW * 0.5;
        double hh = panelH * 0.5;

        double p = liquidglass$menuStep(liquidglass$pace, 0.72, 0.16);
        GlassUi.Axis xAxis = GlassUi.axis(ax, aw, cx, hw,
            liquidglass$menuStep(liquidglass$across, 0.44, 0.24),
            liquidglass$menuStep(liquidglass$breadth, 0.48, 0.18));
        GlassUi.Axis yAxis = GlassUi.axis(ay, ah, cy, hh,
            liquidglass$menuStep(liquidglass$edge, 0.36, 0.38),
            liquidglass$menuStep(liquidglass$size, 0.28, 0.0));

        double mx = xAxis.mid();
        double mhw = xAxis.half();
        double my = yAxis.mid();
        double mhh = yAxis.half();
        double minHalf = Math.min(mhw, mhh);
        double radius = Math.min(minHalf, minHalf + (12 - minHalf) * GlassUi.smooth(0.50, 0.85, p));
        double frost = GlassUi.smooth(0, 0.30, p);
        double follows = GlassUi.smooth(0.25, 0.68, p);
        liquidglass$opacity = (float) (!liquidglass$closing
            ? follows
            : Math.min(follows, Math.max(0, liquidglass$opacity - dt / 0.10)));

        double zoom = 1 + 0.16 * Math.pow(1 - Math.clamp((p - 0.45) / 0.55, 0, 1), 1.5);
        double ride = Math.signum(cy - ay) * (zoom - 1) * (panelH - 12) * 0.25;
        double blur = 3.5 * (1 - liquidglass$opacity);

        // Complete closing once the panel retracts back into the button.
        if (liquidglass$closing && p <= 0.025 && Math.abs(liquidglass$pace.speed()) <= 0.25) {
            liquidglass$finishClosingImmediately();
            if (anchor instanceof GlassButtonHook hook) {
                boolean greet = minecraft != null && minecraft.getLastInputType().isMouse();
                hook.liquidglass$motion().popupReturned(greet);
            }
            ci.cancel();
            return;
        }

        // Slide category side tabs into final position before clicks become active (opacity >= 0.85).
        if (tabBar != null && liquidglass$opacity > 0.04f) {
            float tabSlide = (float) ((1.0 - GlassUi.smooth(0.22, 0.66, p)) * 22.0);
            gui.pose().pushMatrix();
            gui.pose().translate(tabSlide, 0);
            tabBar.extractRenderState(gui);
            gui.pose().popMatrix();
        }

        GlassUi.panel(gui, mx, my, mhw, mhh, radius, frost);

        if (liquidglass$opacity < 0.02f || mhh < 2) {
            ci.cancel();
            return;
        }

        int left = (int) Math.floor(mx - mhw);
        int top = (int) Math.floor(my - mhh);
        int right = (int) Math.ceil(mx + mhw);
        int bottom = (int) Math.ceil(my + mhh);
        liquidglass$clipLeft = left;
        liquidglass$clipTop = top;
        liquidglass$clipRight = right;
        liquidglass$clipBottom = bottom;

        gui.enableScissor(left, top, right, bottom);
        gui.pose().pushMatrix();
        gui.pose().translate((float) cx, (float) (cy + ride)).scale((float) zoom).translate((float) -cx, (float) -cy);

        Runnable drawChildren = () -> {
            for (AbstractWidget child : children) {
                if (child == tabBar) continue;
                child.extractRenderState(gui);
            }
        };
        if (overlay.isVisible() || liquidglass$closing) {
            gui.extractWithoutMouse(drawChildren);
        } else {
            drawChildren.run();
        }

        gui.pose().popMatrix();

        if (blur >= 0.25 || Math.abs(zoom - 1) > 0.0005 || Math.abs(ride) > 0.5) {
            GlassUi.soften(gui, left, top, right - left, bottom - top, blur, radius);
        }
        gui.disableScissor();

        if (!liquidglass$closing && overlay.isVisible()) {
            gui.nextStratum();
            overlay.extractRenderState(gui);
        }

        ci.cancel();
    }
}
