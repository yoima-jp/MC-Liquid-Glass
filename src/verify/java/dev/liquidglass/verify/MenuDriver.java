package dev.liquidglass.verify;

import com.mojang.blaze3d.platform.InputConstants;
import dev.liquidglass.Shots;
import net.minecraft.client.InputType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MenuDriver {
    @Unique private int frames;
    @Unique private long biomeStarted;
    @Unique private MouseButtonEvent drag;
    @Unique private long hoveredAt, crossedAt;
    @Unique private AbstractWidget subtitles;
    @Unique private net.minecraft.client.gui.components.Checkbox probeCheck;
    @Unique private int probeCheckW, probeCheckH;
    @Unique private net.minecraft.client.gui.screens.Screen dialogParent;
    @Unique private Boolean dialogAnswer;
    @Unique private final KeyEvent space = new KeyEvent(InputConstants.KEY_SPACE, InputConstants.KEYCODE_SPACE, 0, false);

    @Unique private MouseButtonEvent move(Minecraft mc, int x, int y) {
        var window = mc.getWindow();
        int scale = window.getGuiScale();
        mc.mouseHandler.setIgnoreFirstMove();
        mc.mouseHandler.onMove(window.handle(), x * scale, y * scale, 0, 0);
        return new MouseButtonEvent(x, y, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
    }

    @Unique private void click(Minecraft mc, dev.liquidglass.api.GlassPopup popup, int x, int y) {
        var click = move(mc, x, y);
        popup.mouseClicked(click, false);
        popup.mouseReleased(click);
    }

    // move() goes through setIgnoreFirstMove, which updates the position but never reaches Screen.mouseMoved.
    @Unique private MouseButtonEvent hover(Minecraft mc, dev.liquidglass.api.GlassPopup popup, int x, int y) {
        var event = move(mc, x, y);
        popup.mouseMoved(x, y);
        hoveredAt = System.nanoTime();
        return event;
    }

    // Reads {x, y, w, h, parentRowIndex}. menuDepth() alone cannot tell which sibling submenu is open, and the
    // triangle is only a few units wide on each row, so its points have to follow the real layout.
    @Unique private int[] layer(dev.liquidglass.api.GlassPopup popup, int depth) {
        try {
            var stack = dev.liquidglass.api.GlassPopup.class.getDeclaredField("menuStack");
            stack.setAccessible(true);
            Object layer = ((java.util.List<?>) stack.get(popup)).get(depth);
            String[] names = {"x", "y", "w", "h", "parentRowIndex"};
            int[] values = new int[names.length];
            for (int i = 0; i < names.length; i++) {
                var field = layer.getClass().getDeclaredField(names[i]);
                field.setAccessible(true);
                values[i] = field.getInt(layer);
            }
            return values;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("GlassPopup menu layout changed", e);
        }
    }

    /** Centre of one of the 20-unit rows above any separator. */
    @Unique private int rowY(int[] layer, int row) { return layer[1] + 3 + row * 20 + 10; }

    /** Expects the submenu of the given root row, or only the root for -1. */
    @Unique private void expectSide(dev.liquidglass.api.GlassPopup popup, int row, String when) {
        int depth = popup.menuDepth(), open = depth < 2 ? -1 : layer(popup, 1)[4];
        if (depth != (row < 0 ? 1 : 2) || open != row)
            throw new AssertionError("SIDE submenu " + when + ": depth=" + depth + " row=" + open + ", expected row " + row);
    }

    /**
     * Repeats the current step until hovering has had its effect. Hover delays run on wall time and need a rendered
     * frame, while a slow screenshot makes the game catch up several ticks at once, so a tick count cannot stand in.
     */
    @Unique private boolean awaitSide(dev.liquidglass.api.GlassPopup popup, int row, String when) {
        int open = popup.menuDepth() < 2 ? -1 : layer(popup, 1)[4];
        if (open != row && System.nanoTime() - hoveredAt < 1_000_000_000L) {
            frames--;
            return false;
        }
        expectSide(popup, row, when);
        return true;
    }

    /** How far the glass of a layer is currently pulled out of place, in GUI units. */
    @Unique private double pulled(dev.liquidglass.api.GlassPopup popup, int depth) {
        try {
            var stack = dev.liquidglass.api.GlassPopup.class.getDeclaredField("menuStack");
            stack.setAccessible(true);
            Object layer = ((java.util.List<?>) stack.get(popup)).get(depth);
            double[] at = new double[2];
            for (int i = 0; i < 2; i++) {
                var field = layer.getClass().getDeclaredField(i == 0 ? "pullX" : "pullY");
                field.setAccessible(true);
                var position = dev.liquidglass.api.GlassLens.class.getDeclaredMethod("position");
                position.setAccessible(true);
                at[i] = (double) position.invoke(field.get(layer));
            }
            return Math.hypot(at[0], at[1]);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("GlassPopup menu layout changed", e);
        }
    }

    /** Like a real drag: Minecraft reports mouseMoved first and then mouseDragged. */
    @Unique private void dragTo(Minecraft mc, dev.liquidglass.api.GlassPopup popup, int x, int y) {
        double fromX = drag.x(), fromY = drag.y();
        drag = hover(mc, popup, x, y);
        popup.mouseDragged(drag, x - fromX, y - fromY);
    }

    /** Pulls the held panel around the grab point: out diagonally, across to the other side, and back out again. */
    @Unique private void wiggle(Minecraft mc, dev.liquidglass.api.GlassPopup popup, int grabX, int grabY, int step) {
        int[][] path = {{14, 10}, {38, 28}, {64, 44}, {20, 40}, {-40, 24}, {-70, 0}, {-20, -20}, {50, -30}, {90, 20}, {110, 60}};
        dragTo(mc, popup, grabX + path[step][0], grabY + path[step][1]);
    }

    /** Repeats the current step until the pull has built up or died away. Springs run on rendered frames, not ticks. */
    @Unique private boolean awaitPull(dev.liquidglass.api.GlassPopup popup, int depth, boolean out, String when) {
        double at = pulled(popup, depth);
        if (out ? at > 4 : at == 0) return true;
        if (System.nanoTime() - hoveredAt >= 2_000_000_000L)
            throw new AssertionError("Panel " + when + ": pulled by " + at);
        frames--;
        return false;
    }

    @Unique private boolean recipeBookScroll() {
        try {
            return (boolean) Class.forName("dev.liquidglass.ui.GlassUiConfig").getMethod("recipeBookScrollEnabled").invoke(null);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("GlassUiConfig changed", e);
        }
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void drive(CallbackInfo ci) {
        var mc = (Minecraft)(Object)this;
        if (!mc.isGameLoadFinished() || mc.gui.overlay() != null) return;
        if (Boolean.getBoolean("liquidglass.icons")) {
            dev.liquidglass.IconCaptureScreen.tick(mc);
            return;
        }
        if (Boolean.getBoolean("liquidglass.recipeBook")) {
            dev.liquidglass.RecipeBookCheck.tick(mc);
            return;
        }
        if (frames == 0 && !(mc.gui.screen() instanceof TitleScreen)) mc.gui.setScreen(new TitleScreen());
        if (Boolean.getBoolean("liquidglass.gallery")) {
            gallery(mc);
            return;
        }
        if (frames >= 660 && mc.gui.screen() instanceof dev.liquidglass.api.GlassPopup popup && popup.closing()) return;
        boolean mouse = frames >= 101 && frames < 145 || frames >= 178 && frames < 226 || frames >= 278 && frames < 480 || frames >= 606;
        mc.setLastInputType(mouse ? InputType.MOUSE : frames >= 226 ? InputType.KEYBOARD_TAB : InputType.NONE);
        ++frames;
        if (frames >= 433 && frames <= 438 || frames >= 445 && frames <= 459) Shots.frameTime += 16_666_667;
        switch (frames) {
            case 35, 54 -> mc.keyboardHandler.keyPress(mc.getWindow().handle(),1,
                new KeyEvent(InputConstants.KEY_F9,0,0,false));
            case 44 -> Shots.request = "titleStrong";
            case 60 -> Shots.request = "title";
            case 68 -> {
                mc.options.fov().set(70);
                mc.gui.setScreen(new OptionsScreen(mc.gui.screen(), mc.options));
            }
            case 92 -> Shots.request = "options";
            case 102 -> {
                var screen = mc.gui.screen();
                var slider = (AbstractSliderButton)screen.children().stream().filter(AbstractSliderButton.class::isInstance).findFirst().orElseThrow();
                drag = move(mc, slider.getX() + 80, slider.getY() + 15);
                if (!screen.mouseClicked(drag, false) || mc.options.fov().get() != 70)
                    throw new AssertionError("Grabbing the thumb changed FOV");
            }
            case 107 -> Shots.request = "swell";
            case 113 -> {
                drag = move(mc, (int)drag.x() + 33, (int)drag.y());
                if (!mc.gui.screen().mouseDragged(drag, 33, 0)) throw new AssertionError("Drag failed");
                Shots.request = "moving";
            }
            case 136 -> Shots.request = "held";
            case 145 -> {
                mc.gui.screen().mouseReleased(drag);
                mc.options.fov().set(70);
                mc.gui.setScreen(new SoundOptionsScreen(mc.gui.screen(), mc.options));
            }
            case 169 -> Shots.request = "sound";
            case 179 -> {
                mc.gui.setScreen(new OptionsScreen(mc.gui.screen(), mc.options));
                var window = mc.getWindow();
                mc.mouseHandler.setIgnoreFirstMove();
                mc.mouseHandler.onMove(window.handle(), window.getWidth() / 2 - 160, 202, 0, 0);
            }
            case 218 -> Shots.request = "hover";
            case 227 -> {
                var screen = mc.gui.screen();
                screen.setFocused(screen.children().stream().filter(AbstractSliderButton.class::isInstance).findFirst().orElseThrow());
            }
            case 231 -> {
                var right = new KeyEvent(InputConstants.KEY_RIGHT, InputConstants.KEYCODE_RIGHT, 0, false);
                for (int i = 0; i < 5; i++) {
                    if (!mc.gui.screen().keyPressed(right)) throw new AssertionError("Right key ignored");
                }
            }
            case 264 -> {
                if (mc.options.fov().get() <= 70) throw new AssertionError("FOV did not increase");
                Shots.request = "focus";
            }
            case 279 -> {
                mc.options.fov().set(70);
                drag = move(mc, 240, 101);
            }
            case 305 -> {
                if (!mc.gui.screen().mouseClicked(drag, false) || !(mc.gui.screen() instanceof OptionsScreen))
                    throw new AssertionError("Button fired before release");
            }
            case 326 -> Shots.request = "pressed";
            case 332 -> {
                drag = move(mc, 240, 65);
                if (!mc.gui.screen().mouseDragged(drag, 0, -36)) throw new AssertionError("Button drag failed");
            }
            case 360 -> Shots.request = "pull";
            case 368 -> {
                mc.gui.screen().mouseReleased(drag);
                Shots.watchRebound = true;
            }
            case 410 -> {
                if (Shots.watchRebound) throw new AssertionError("Missing release bounce");
                Shots.request = "released";
            }
            case 415 -> {
                if (!(mc.gui.screen() instanceof OptionsScreen)) throw new AssertionError("Release outside fired");
                drag = move(mc, 190, 101);
            }
            case 431 -> Shots.frameTime = System.nanoTime();
            case 433 -> {
                if (!mc.gui.screen().mouseClicked(drag, false)) throw new AssertionError("Off-center press failed");
            }
            case 439 -> Shots.request = "onset";
            case 445 -> {
                drag = move(mc, 190, 65);
                mc.gui.screen().mouseReleased(drag);
            }
            case 460 -> Shots.request = "fade";
            case 467 -> {
                Shots.frameTime = 0;
                drag = move(mc, 400, 101);
                mc.gui.screen().mouseClicked(drag, false);
            }
            case 471 -> {
                mc.gui.screen().mouseReleased(drag);
                if (!(mc.gui.screen() instanceof SoundOptionsScreen)) throw new AssertionError("Release inside failed");
            }
            case 490 -> {
                var list = (OptionsList)mc.gui.screen().children().stream().filter(OptionsList.class::isInstance).findFirst().orElseThrow();
                subtitles = list.findOption(mc.options.showSubtitles());
                subtitles.setFocused(true);
                if (!subtitles.keyPressed(space)) throw new AssertionError("Space ignored");
            }
            case 530 -> Shots.request = "keyLight";
            case 537 -> subtitles.keyReleased(space);
            case 580 -> Shots.request = "keyUp";
            case 588 -> {
                subtitles.keyPressed(space);
                subtitles.keyReleased(space);
                // Verify UI-bundled custom font behavior: EditBox caller font preservation/restoration and Checkbox live wrap/restore.
                var uniform = dev.liquidglass.api.Glass.resourceFont(net.minecraft.resources.Identifier.withDefaultNamespace("uniform"));
                var callerBox = new net.minecraft.client.gui.components.EditBox(uniform, 0, 0, 120, 20, net.minecraft.network.chat.Component.literal("box"));
                callerBox.setValue("hello");
                if (((dev.liquidglass.mixin.EditBoxAccess)callerBox).liquidglass$font()!=uniform)
                    throw new AssertionError("EditBoxMixin overwrote caller-supplied font when no Glass default font was set");
                try {
                    dev.liquidglass.api.Glass.setDefaultFont(uniform);
                    var defaultBox = new net.minecraft.client.gui.components.EditBox(mc.font, 0, 0, 60, 20, net.minecraft.network.chat.Component.literal("box"));
                    defaultBox.setValue("MMMMMMMMMMMMMMMMMMMM");
                    defaultBox.moveCursorToEnd(false);
                    if (((dev.liquidglass.mixin.EditBoxAccess)defaultBox).liquidglass$font()!=uniform)
                        throw new AssertionError("EditBoxMixin did not apply Glass default font");
                    defaultBox.setBordered(false);
                    if (((dev.liquidglass.mixin.EditBoxAccess)defaultBox).liquidglass$font()!=mc.font)
                        throw new AssertionError("EditBoxMixin did not restore original font after setBordered(false)");
                } finally {
                    dev.liquidglass.api.Glass.setDefaultFont(null);
                }
                // Verify adjustWidth respects caller-supplied Font when no Glass custom font is active.
                var callerCheck = net.minecraft.client.gui.components.Checkbox.builder(
                    net.minecraft.network.chat.Component.literal("MMMMMMMMMM"), mc.font).build();
                int defaultCheckW = callerCheck.getWidth();
                int uniformAdjustedW = callerCheck.adjustWidth(200, uniform);
                if (uniformAdjustedW == defaultCheckW)
                    throw new AssertionError("Checkbox.adjustWidth ignored caller-supplied font when custom font was unset");
                // Verify Checkbox constructed while a custom font is active measures immediately for centered layouts (e.g. WarningScreen),
                // while an explicit .maxWidth(...) matching the original font's natural width is never exceeded under a wider custom font.
                try {
                    dev.liquidglass.api.Glass.setDefaultFont(uniform);
                    var preCenteredCheck = net.minecraft.client.gui.components.Checkbox.builder(
                        net.minecraft.network.chat.Component.literal("MMMMMMMMMM"), mc.font).build();
                    if (preCenteredCheck.getWidth() != uniformAdjustedW)
                        throw new AssertionError("Checkbox did not measure with active custom font at construction ("+preCenteredCheck.getWidth()+" vs "+uniformAdjustedW+")");
                    dev.liquidglass.api.Glass.setDefaultFont(mc.font);
                    var cappedCheck = net.minecraft.client.gui.components.Checkbox.builder(
                        net.minecraft.network.chat.Component.literal("MMMMMMMMMM"), uniform).maxWidth(uniformAdjustedW).build();
                    if (cappedCheck.getWidth() > uniformAdjustedW)
                        throw new AssertionError("Explicit maxWidth equal to original natural width was exceeded ("+cappedCheck.getWidth()+" > "+uniformAdjustedW+")");
                } finally {
                    dev.liquidglass.api.Glass.setDefaultFont(null);
                }

                // Verify EditBoxMixin never double-wraps GlassInput (even when hint contains "検索…") as a nested search box.
                var searchGlassInput = new dev.liquidglass.api.GlassInput(0, 0, 140, net.minecraft.network.chat.Component.literal("検索…"), s -> {});
                if (searchGlassInput.getInnerWidth() != searchGlassInput.getWidth())
                    throw new AssertionError("EditBoxMixin altered GlassInput innerWidth ("+searchGlassInput.getInnerWidth()+" vs "+searchGlassInput.getWidth()+")");

                probeCheck = net.minecraft.client.gui.components.Checkbox.builder(
                    net.minecraft.network.chat.Component.literal("MMMMMMMMMM"), mc.font).maxWidth(200).build();
                // Simulate TelemetryInfoScreen resizing an existing Checkbox before custom font apply/restore.
                probeCheck.adjustWidth(58, mc.font);
                probeCheckW = probeCheck.getWidth();
                probeCheckH = probeCheck.getHeight();
                var checkScreen = new net.minecraft.client.gui.screens.Screen(net.minecraft.network.chat.Component.empty()) {
                    @Override protected void init() { addRenderableWidget(probeCheck); }
                };
                mc.gui.setScreen(checkScreen);
                dev.liquidglass.api.Glass.setDefaultFont(uniform);
            }
            case 592 -> {
                if (probeCheck.getWidth()==probeCheckW && probeCheck.getHeight()==probeCheckH)
                    throw new AssertionError("Checkbox did not re-measure under custom font");
                dev.liquidglass.api.Glass.setDefaultFont(null);
            }
            case 596 -> {
                if (probeCheck.getWidth()!=probeCheckW || probeCheck.getHeight()!=probeCheckH)
                    throw new AssertionError("Checkbox did not restore original size ("+probeCheck.getWidth()+"x"+probeCheck.getHeight()+" vs "+probeCheckW+"x"+probeCheckH+")");
                mc.gui.setScreen(new OptionsScreen(mc.gui.screen(), mc.options));
                var uniform = dev.liquidglass.api.Glass.resourceFont(net.minecraft.resources.Identifier.withDefaultNamespace("uniform"));
                dev.liquidglass.api.Glass.setDefaultFont(uniform);
            }
            case 602 -> Shots.request = "optionsUniform";
            case 606 -> {
                dev.liquidglass.api.Glass.setDefaultFont(null);
                try {
                    Class<?> cls = Class.forName("dev.liquidglass.ui.GlassConfigScreen");
                    var screenCls = net.minecraft.client.gui.screens.Screen.class;
                    var config = screenCls.cast(cls.getConstructor(screenCls).newInstance(mc.gui.screen()));
                    mc.gui.setScreen(config);
                } catch (Exception e) {
                    throw new AssertionError("Failed to open GlassConfigScreen", e);
                }
            }
            case 614 -> Shots.request = "configAppearance";
            case 620 -> {
                // Click the second tab ("UI / Mod") via mouse to verify live GlassTabs lens animation.
                var screen = mc.gui.screen();
                var tabs = screen.children().getFirst();
                if (!(tabs instanceof dev.liquidglass.api.GlassTabs gt)) {
                    throw new AssertionError("Expected GlassTabs first child, got " + tabs);
                }
                var click = move(mc, gt.getX() + gt.getWidth() * 3 / 4, gt.getY() + gt.getHeight() / 2);
                boolean clicked = screen.mouseClicked(click, false);
                boolean released = screen.mouseReleased(click);
                if (!clicked || !released || gt.selected() != 1) {
                    throw new AssertionError("Tab click failed: clicked=" + clicked + " released=" + released
                        + " selected=" + gt.selected() + " tabBounds=" + gt.getX() + "," + gt.getY() + "," + gt.getWidth() + "," + gt.getHeight());
                }
            }
            case 624 -> Shots.request = "configTabAnim";
            case 638 -> Shots.request = "configModules";
            case 642 -> {
                // Turns recipe book scrolling off and leaves it off: the discard at 756 has to restore it.
                var toggle = (AbstractWidget) mc.gui.screen().children().stream().filter(AbstractWidget.class::isInstance)
                    .map(AbstractWidget.class::cast)
                    .filter(w -> w.getMessage().equals(Component.translatable("liquidglass_ui.recipe_book_scroll")))
                    .findFirst().orElseThrow(() -> new AssertionError("The recipe book scroll setting is missing"));
                if (!recipeBookScroll()) throw new AssertionError("Recipe book scrolling is not on by default");
                var click = move(mc, toggle.getX() + toggle.getWidth() - 14, toggle.getY() + toggle.getHeight() / 2);
                mc.gui.screen().mouseClicked(click, false);
                mc.gui.screen().mouseReleased(click);
                if (recipeBookScroll()) throw new AssertionError("The recipe book scroll setting did not turn off");
            }
            case 644 -> {
                // Switch back to Appearance tab and open the Theme MENU popup.
                var screen = mc.gui.screen();
                var tabs = screen.children().getFirst();
                if (tabs instanceof dev.liquidglass.api.GlassTabs gt) {
                    gt.select(0);
                }
            }
            case 652 -> {
                var screen = mc.gui.screen();
                // Index 3 is the Theme menu trigger button (after sectionTabs, reset, done).
                var themeBtn = (net.minecraft.client.gui.components.AbstractWidget) screen.children().get(3);
                var click = move(mc, themeBtn.getX() + themeBtn.getWidth() / 2, themeBtn.getY() + themeBtn.getHeight() / 2);
                screen.mouseClicked(click, false);
                screen.mouseReleased(click);
            }
            case 662 -> Shots.request = "configThemeMenu";
            // A single-layer menu gives way too, and letting go far outside of it neither picks a row nor closes it.
            case 663 -> {
                var popup = (dev.liquidglass.api.GlassPopup) mc.gui.screen();
                int[] root = layer(popup, 0);
                drag = move(mc, root[0] + 40, rowY(root, 0));
                popup.mouseClicked(drag, false);
                dragTo(mc, popup, root[0] + 160, rowY(root, 0) + 60);
            }
            case 666 -> {
                var popup = (dev.liquidglass.api.GlassPopup) mc.gui.screen();
                if (!awaitPull(popup, 0, true, "of the theme menu did not follow the drag")) return;
                popup.mouseReleased(drag);
                if (popup.closing()) throw new AssertionError("Releasing a pulled menu outside closed it");
            }
            case 667 -> awaitPull((dev.liquidglass.api.GlassPopup) mc.gui.screen(), 0, false, "of the theme menu did not return");
            case 668 -> {
                // Pick "Light" (index 1) in the open Theme MENU popup.
                if (mc.gui.screen() instanceof dev.liquidglass.api.GlassPopup popup) {
                    var lightRow = (net.minecraft.client.gui.components.AbstractWidget) popup.children().get(1);
                    var click = move(mc, lightRow.getX() + lightRow.getWidth() / 2, lightRow.getY() + lightRow.getHeight() / 2);
                    popup.mouseClicked(click, false);
                    popup.mouseReleased(click);
                }
            }
            case 680 -> {
                // Open Font MENU popup (index 4) and switch to Apple Sans font (index 1).
                var screen = mc.gui.screen();
                var fontBtn = (net.minecraft.client.gui.components.AbstractWidget) screen.children().get(4);
                var click = move(mc, fontBtn.getX() + fontBtn.getWidth() / 2, fontBtn.getY() + fontBtn.getHeight() / 2);
                screen.mouseClicked(click, false);
                screen.mouseReleased(click);
            }
            case 692 -> {
                if (mc.gui.screen() instanceof dev.liquidglass.api.GlassPopup popup) {
                    var appleRow = (net.minecraft.client.gui.components.AbstractWidget) popup.children().get(1);
                    var click = move(mc, appleRow.getX() + appleRow.getWidth() / 2, appleRow.getY() + appleRow.getHeight() / 2);
                    popup.mouseClicked(click, false);
                    popup.mouseReleased(click);
                }
            }
            case 706 -> Shots.request = "configLightApple";
            case 714 -> {
                // Switch to UI & Mods while the light tab lens is animating.
                var screen = mc.gui.screen();
                var tabs = (AbstractWidget) screen.children().getFirst();
                var click = move(mc, tabs.getX() + tabs.getWidth() * 3 / 4, tabs.getY() + tabs.getHeight() / 2);
                screen.mouseClicked(click, false);
                screen.mouseReleased(click);
            }
            case 720 -> Shots.request = "configLightTabAnim";
            case 730 -> Shots.request = "configLightModules";
            case 738 -> {
                // Attempt to close with unsaved changes -> must open GlassPopup.Kind.DIALOG!
                mc.gui.screen().onClose();
            }
            case 748 -> {
                if (!(mc.gui.screen() instanceof dev.liquidglass.api.GlassPopup)) {
                    throw new AssertionError("Unsaved changes dialog did not open on Esc/onClose");
                }
                Shots.request = "configUnsavedDialog";
            }
            case 756 -> {
                // Click "Discard" (index 0) -> restores Clear/default and returns to parent!
                if (mc.gui.screen() instanceof dev.liquidglass.api.GlassPopup popup) {
                    var discardBtn = (net.minecraft.client.gui.components.AbstractWidget) popup.children().getFirst();
                    var click = move(mc, discardBtn.getX() + discardBtn.getWidth() / 2, discardBtn.getY() + discardBtn.getHeight() / 2);
                    popup.mouseClicked(click, false);
                    popup.mouseReleased(click);
                }
            }
            case 770 -> {
                if (dev.liquidglass.api.Glass.defaultStyle().mode() != dev.liquidglass.api.GlassStyle.Mode.CLEAR) {
                    throw new AssertionError("Discard did not restore CLEAR mode, got " + dev.liquidglass.api.Glass.defaultStyle().mode());
                }
                if (!recipeBookScroll()) throw new AssertionError("Discard did not restore recipe book scrolling");
                // Reopen config screen and test Reset confirmation dialog.
                try {
                    Class<?> cls = Class.forName("dev.liquidglass.ui.GlassConfigScreen");
                    var screenCls = net.minecraft.client.gui.screens.Screen.class;
                    var config = screenCls.cast(cls.getConstructor(screenCls).newInstance(mc.gui.screen()));
                    mc.gui.setScreen(config);
                } catch (Exception e) {
                    throw new AssertionError("Failed to reopen GlassConfigScreen", e);
                }
            }
            case 778 -> {
                // Index 1 is Reset button (after sectionTabs).
                var screen = mc.gui.screen();
                var resetBtn = (net.minecraft.client.gui.components.AbstractWidget) screen.children().get(1);
                var click = move(mc, resetBtn.getX() + resetBtn.getWidth() / 2, resetBtn.getY() + resetBtn.getHeight() / 2);
                screen.mouseClicked(click, false);
                screen.mouseReleased(click);
            }
            case 788 -> {
                if (!(mc.gui.screen() instanceof dev.liquidglass.api.GlassPopup)) {
                    throw new AssertionError("Reset confirmation dialog did not open");
                }
                Shots.request = "configResetDialog";
            }
            case 796 -> {
                mc.gui.screen().onClose();
            }
            case 808 -> {
                mc.gui.screen().onClose();
            }
            case 810 -> {
                // Open the F8 gallery screen and scroll down so the real Menu (Side) / Menu (Inline) cells are visible.
                dev.liquidglass.api.Glass.setDefaultFont(dev.liquidglass.api.Glass.resourceFont(
                    net.minecraft.resources.Identifier.fromNamespaceAndPath("liquidglass_ui","apple_sans")));
                mc.keyboardHandler.keyPress(mc.getWindow().handle(), 1, new KeyEvent(InputConstants.KEY_F8, 0, 0, false));
            }
            case 814 -> {
                var screen = mc.gui.screen();
                if (screen.children().size() < 30) throw new AssertionError("Gallery did not open with menu cells");
                for (int i = 0; i < 6; i++) screen.mouseScrolled(320, 180, 0, -1);
            }
            case 818 -> {
                var screen = mc.gui.screen();
                var sideBtn = (AbstractWidget) screen.children().get(28);
                Shots.record("galleryMenuSide", 0, 190, 640, 420);
                var click = move(mc, sideBtn.getX() + sideBtn.getWidth() / 2, sideBtn.getY() + sideBtn.getHeight() / 2);
                screen.mouseClicked(click, false);
                screen.mouseReleased(click);
            }
            case 819 -> {
                if (!(mc.gui.screen() instanceof dev.liquidglass.api.GlassPopup popup) || popup.menuDepth()!=1)
                    throw new AssertionError("SIDE root depth");
            }
            case 832 -> {
                // Neither a right click nor a left press dragged off its row may activate anything.
                // Both use plain action rows: a submenu row would open by hover alone.
                var popup=(dev.liquidglass.api.GlassPopup)mc.gui.screen();
                int[] root=layer(popup,0);
                int x=root[0]+46, worldY=rowY(root,0), backupY=rowY(root,3);
                hover(mc, popup, x, worldY);
                var right=new MouseButtonEvent(x, worldY, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_RIGHT, 0));
                popup.mouseClicked(right, false);
                popup.mouseReleased(right);
                if(popup.closing()) throw new AssertionError("Right click activated a menu row");
                popup.mouseClicked(move(mc, x, worldY), false);
                if(popup.closing()) throw new AssertionError("Menu row activated before release");
                popup.mouseReleased(hover(mc, popup, x, backupY));
                if(popup.closing()) throw new AssertionError("Dragging off a menu row did not cancel it");
                expectSide(popup, -1, "after cancelled presses");
            }
            case 834 -> {
                var popup=(dev.liquidglass.api.GlassPopup)mc.gui.screen();
                int[] root=layer(popup,0);
                hover(mc, popup, root[0]+46, rowY(root,1));
                expectSide(popup, -1, "before the hover delay");
            }
            case 838 -> {
                var popup=(dev.liquidglass.api.GlassPopup)mc.gui.screen();
                if (!awaitSide(popup, 1, "after hovering game mode")) return;
                // The habitual click right after a hover open must not toggle the submenu off.
                int[] root=layer(popup,0);
                click(mc, popup, root[0]+46, rowY(root,1));
                expectSide(popup, 1, "after clicking the open parent row");
            }
            case 845 -> {
                var popup=(dev.liquidglass.api.GlassPopup)mc.gui.screen();
                int[] root=layer(popup,0);
                hover(mc, popup, root[0]+root[2]-20, rowY(root,1));
            }
            // Cross the difficulty row inside the triangle for longer than the hover delay, otherwise
            // the submenu would survive without any protection.
            case 846, 848 -> {
                var popup=(dev.liquidglass.api.GlassPopup)mc.gui.screen();
                int[] root=layer(popup,0);
                boolean entering=frames==846;
                if (entering) crossedAt=System.nanoTime();
                hover(mc, popup, root[0]+root[2]-(entering?8:5), rowY(root,2)-(entering?4:1));
            }
            case 849 -> {
                var popup=(dev.liquidglass.api.GlassPopup)mc.gui.screen();
                expectSide(popup, 1, "while crossing the safe triangle");
                if (System.nanoTime()-crossedAt<130_000_000L) {
                    frames--;
                    return;
                }
                int[] child=layer(popup,1);
                hover(mc, popup, child[0]+20, rowY(child,0));
            }
            case 856 -> {
                expectSide((dev.liquidglass.api.GlassPopup)mc.gui.screen(), 1, "after reaching the submenu");
                Shots.request="nestedMenuSide";
            }
            case 860 -> {
                var popup=(dev.liquidglass.api.GlassPopup)mc.gui.screen();
                int[] root=layer(popup,0);
                hover(mc, popup, root[0]+12, rowY(root,2));
                expectSide(popup, 1, "before the sibling hover delay");
            }
            case 864 -> awaitSide((dev.liquidglass.api.GlassPopup)mc.gui.screen(), 2, "after hovering difficulty");
            case 872 -> {
                var popup=(dev.liquidglass.api.GlassPopup)mc.gui.screen();
                int[] root=layer(popup,0);
                hover(mc, popup, root[0]+root[2]-20, rowY(root,2));
            }
            case 873 -> {
                // Stop on "backup" inside the triangle: protected at first, then taken as the intended row.
                var popup=(dev.liquidglass.api.GlassPopup)mc.gui.screen();
                int[] root=layer(popup,0);
                hover(mc, popup, root[0]+root[2]-8, rowY(root,3)-4);
            }
            case 876 -> expectSide((dev.liquidglass.api.GlassPopup)mc.gui.screen(), 2, "before the triangle timeout");
            case 884 -> {
                var popup=(dev.liquidglass.api.GlassPopup)mc.gui.screen();
                if (!awaitSide(popup, -1, "after resting on an action row")) return;
                int[] root=layer(popup,0);
                hover(mc, popup, root[0]+46, rowY(root,2));
            }
            case 889 -> awaitSide((dev.liquidglass.api.GlassPopup)mc.gui.screen(), 2, "after hovering difficulty again");
            case 896 -> {
                var popup=(dev.liquidglass.api.GlassPopup)mc.gui.screen();
                int[] child=layer(popup,1);
                drag=hover(mc, popup, child[0]+30, rowY(child,1));
                popup.mouseClicked(drag, false);
            }
            // Passes over the parent menu for longer than the hover delay, which must not switch anything.
            case 897, 898, 899, 900, 901, 902, 903, 904, 905, 906 -> {
                var popup=(dev.liquidglass.api.GlassPopup)mc.gui.screen();
                int[] child=layer(popup,1);
                wiggle(mc, popup, child[0]+30, rowY(child,1), frames-897);
                expectSide(popup, 2, "while pulling the submenu");
            }
            case 909 -> {
                var popup=(dev.liquidglass.api.GlassPopup)mc.gui.screen();
                if (!awaitPull(popup, 1, true, "SIDE submenu did not follow the drag")) return;
                popup.mouseReleased(drag);
                hoveredAt=System.nanoTime();
                if (popup.closing()) throw new AssertionError("Releasing a pulled submenu closed the menu");
                expectSide(popup, 2, "after releasing a pulled submenu");
            }
            case 920 -> {
                var popup=(dev.liquidglass.api.GlassPopup)mc.gui.screen();
                if (!awaitPull(popup, 1, false, "SIDE submenu did not return")) return;
                expectSide(popup, 2, "after the pulled submenu settled");
                int[] child=layer(popup,1);
                click(mc, popup, child[0]+20, rowY(child,3));
                if (popup.closing()) throw new AssertionError("Choosing difficulty/ハード closed the whole menu");
                expectSide(popup, -1, "after choosing difficulty/ハード");
            }
            case 932 -> {
                var popup=(dev.liquidglass.api.GlassPopup)mc.gui.screen();
                if (popup.closing()) throw new AssertionError("Root menu closed after choosing difficulty/ハード");
                expectSide(popup, -1, "after the chosen submenu retracted");
                popup.mouseClicked(move(mc, 600, 100), false);
                if (!popup.closing()) throw new AssertionError("Clicking outside did not close the menu");
            }
            case 940 -> {
                var screen = mc.gui.screen();
                var inlineBtn = (AbstractWidget) screen.children().get(29);
                Shots.record("galleryMenuInline", 220, 190, 560, 420);
                var click = move(mc, inlineBtn.getX() + inlineBtn.getWidth() / 2, inlineBtn.getY() + inlineBtn.getHeight() / 2);
                screen.mouseClicked(click, false);
                screen.mouseReleased(click);
            }
            case 941 -> {
                var popup=(dev.liquidglass.api.GlassPopup)mc.gui.screen();
                if(popup.menuDepth()!=1) throw new AssertionError("INLINE root depth");
            }
            case 954 -> Shots.request="nestedMenuRoot";
            case 956, 994 -> {
                var popup=(dev.liquidglass.api.GlassPopup)mc.gui.screen();
                click(mc, popup, 210, 164);
            }
            case 970 -> {
                var popup=(dev.liquidglass.api.GlassPopup)mc.gui.screen();
                if(popup.menuDepth()!=2) throw new AssertionError("INLINE submenu depth");
                Shots.request="nestedMenuInline";
            }
            case 972 -> {
                // The header is a target of its own, so this also covers dragging off it.
                var popup=(dev.liquidglass.api.GlassPopup)mc.gui.screen();
                int[] child=layer(popup,1);
                drag=hover(mc, popup, child[0]+40, child[1]+13);
                popup.mouseClicked(drag, false);
            }
            case 973, 974, 975, 976, 977, 978, 979, 980, 981, 982 -> {
                var popup=(dev.liquidglass.api.GlassPopup)mc.gui.screen();
                int[] child=layer(popup,1);
                wiggle(mc, popup, child[0]+40, child[1]+13, frames-973);
            }
            case 983 -> {
                var popup=(dev.liquidglass.api.GlassPopup)mc.gui.screen();
                if (!awaitPull(popup, 1, true, "INLINE sheet did not follow the drag")) return;
                popup.mouseReleased(drag);
                hoveredAt=System.nanoTime();
                if (popup.closing() || popup.menuDepth()!=2) throw new AssertionError("Releasing a pulled sheet closed it");
            }
            case 984 -> {
                var popup=(dev.liquidglass.api.GlassPopup)mc.gui.screen();
                if (!awaitPull(popup, 1, false, "INLINE sheet did not return")) return;
                // Rows start below the 27-unit header.
                int[] child=layer(popup,1);
                click(mc, popup, child[0]+40, rowY(child,0)+27);
                if (popup.closing() || popup.menuDepth()!=1)
                    throw new AssertionError("Choosing game mode/サバイバル did not return to the root: depth="+popup.menuDepth());
            }
            case 1006 -> {
                var popup=(dev.liquidglass.api.GlassPopup)mc.gui.screen();
                if(popup.menuDepth()!=2) throw new AssertionError("INLINE submenu did not open again");
                int[] child=layer(popup,1);
                click(mc, popup, child[0]+40, child[1]+13);
            }
            case 1014 -> {
                if(!(mc.gui.screen() instanceof dev.liquidglass.api.GlassPopup p) || p.menuDepth()!=1)
                    throw new AssertionError("Submenu header did not return to root");
                // Click outside to record the smooth closing animation, then verify immediate keyboard close too.
                p.mouseClicked(move(mc, 500, 100), false);
            }
            case 1022 -> {
                var screen = mc.gui.screen();
                var inlineBtn = (AbstractWidget) screen.children().get(29);
                mc.setLastInputType(InputType.KEYBOARD_TAB);
                inlineBtn.keyPressed(space);
                inlineBtn.keyReleased(space);
                if (!(mc.gui.screen() instanceof dev.liquidglass.api.GlassPopup p) || p.menuDepth()!=1)
                    throw new AssertionError("Keyboard open failed on gallery inline menu");
                // Choosing in a submenu by key returns to the row that opened it, ready for the next key.
                p.keyPressed(new KeyEvent(InputConstants.KEY_DOWN, InputConstants.KEYCODE_DOWN, 0, false));
                for (int i = 0; i < 2; i++) {
                    p.keyPressed(space);
                    if (p.menuDepth()!=2) throw new AssertionError("Keyboard submenu open failed");
                    p.keyPressed(space);
                    if (p.closing() || p.menuDepth()!=1) throw new AssertionError("Keyboard choice did not return to the root");
                }
                p.onClose();
                if(mc.gui.screen()==p || p.menuDepth()!=0) throw new AssertionError("Keyboard close left the menu open");
                dev.liquidglass.api.Glass.setDefaultFont(null);
            }
            default -> { if (frames>=1032) dialogs(mc, frames-1032); }
        }
    }

    @Unique private void gallery(Minecraft mc) {
        mc.setLastInputType(InputType.MOUSE);
        if (mc.gui.screen() instanceof dev.liquidglass.api.GlassPopup popup && popup.closing()) return;
        int tick = ++frames;
        if (tick==55) Shots.request = "plain";
        if (tick==64) mc.keyboardHandler.keyPress(mc.getWindow().handle(), 1,
            new KeyEvent(InputConstants.KEY_F8,0,0,false));
        if (tick==92) {
            if (mc.gui.screen().children().size()<28) throw new AssertionError("Gallery did not open");
            Shots.request = "gallery";
        }
        if (tick>=93 && tick<117) {
            int t=tick-93;
            if (t==0 || t==21) mc.gui.screen().keyPressed(new KeyEvent(InputConstants.KEY_F6,0,1,false));
            if (t==5) Shots.request="mapNormal";
            if (t==10 || t==20) {
                mc.keyboardHandler.keyPress(mc.getWindow().handle(),1,new KeyEvent(InputConstants.KEY_F9,0,0,false));
                if (dev.liquidglass.GlassQuad.strongRefraction != (t==10)) throw new AssertionError("F9 refraction");
            }
            if (t==15) Shots.request="mapStrong";
            return;
        }
        if (tick>=117 && tick<175) {
            int t=tick-117;
            if (t==0 || t==1) mc.gui.screen().keyPressed(new KeyEvent(InputConstants.KEY_F7,0,0,false));
            if (t==3 || t==27) {
                boolean box=t==3;
                drag=move(mc,box?458:86,box?108:338);
                Shots.record(box?"darkCheck":"darkSwap",box?880:12,box?178:636,box?80:320,80);
                if (!mc.gui.screen().mouseClicked(drag,false)) throw new AssertionError("Dark control");
                mc.gui.screen().mouseReleased(drag);
            }
            if (t==20) {
                if (!dev.liquidglass.api.Glass.dark() ||
                    !((dev.liquidglass.api.GlassToggle)mc.gui.screen().children().get(6)).checked())
                    throw new AssertionError("Dark checkbox");
                Shots.request="darkChecked";
            }
            if (t==24 || t==51) mc.keyboardHandler.keyPress(mc.getWindow().handle(),1,
                new KeyEvent(InputConstants.KEY_F9,0,0,false));
            if (t==49) Shots.request="darkSwapped";
            if (t==52 || t==54) mc.keyboardHandler.keyPress(mc.getWindow().handle(),1,
                new KeyEvent(InputConstants.KEY_F8,0,0,false));
            return;
        }
        if (tick>=175) tick-=82;
        if (tick==96 || tick==181) {
            drag=move(mc,240,62);
            boolean fail=tick==181;
            if (fail) drag=new MouseButtonEvent(240,62,new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT,1));
            Shots.record(fail?"actionFail":"action",320,82,328,84);
            if (!mc.gui.screen().mouseClicked(drag,false)) throw new AssertionError("Action");
        }
        if (tick==99 || tick==184) mc.gui.screen().mouseReleased(drag);
        if (tick==107 || tick==128 || tick==174 || tick==215) {
            var state=((dev.liquidglass.api.GlassActionButton)mc.gui.screen().children().get(1)).state();
            String expected=tick==107?"WORKING":tick==128?"SUCCESS":tick==174?"READY":"FAILED";
            if (!state.name().equals(expected)) throw new AssertionError(expected+" got "+state);
            if (tick==128) Shots.request="action";
            if (tick==215) Shots.request="actionFail";
        }
        if (tick==225) {
            drag=move(mc,86,200);
            Shots.record("menuOpen",0,336,350,310);
            mc.gui.screen().mouseClicked(drag,false);
            mc.gui.screen().mouseReleased(drag);
        }
        if (tick==247) {
            if (!(mc.gui.screen() instanceof dev.liquidglass.api.GlassPopup)) throw new AssertionError("Menu");
            Shots.request="menuOpen";
        }
        if (tick==253) {
            Shots.record("menuClose",0,336,350,310);
            mc.gui.screen().mouseClicked(move(mc,300,30),false);
        }
        if (tick==260) Shots.request="menuClose";
        if (tick==262) {
            mc.setLastInputType(InputType.KEYBOARD_TAB);
            var parent=mc.gui.screen();
            var button=(AbstractWidget)parent.children().get(12);
            button.keyPressed(space);
            button.keyReleased(space);
            if (!(mc.gui.screen() instanceof dev.liquidglass.api.GlassPopup)) throw new AssertionError("Key open");
            mc.gui.screen().onClose();
            if (mc.gui.screen()!=parent) throw new AssertionError("Key close should be immediate");
        }
        if (tick==264) {
            drag=move(mc,240,62);
            mc.gui.screen().mouseClicked(drag,false);
            mc.gui.screen().mouseReleased(drag);
        }
        if (tick==294 && ((dev.liquidglass.api.GlassActionButton)mc.gui.screen().children().get(1)).state()
                !=dev.liquidglass.api.GlassActionButton.State.SUCCESS) throw new AssertionError("Retry failed");
        if (tick>=300 && tick<420) {
            int scene=(tick-300)/24, elapsed=(tick-300)%24;
            int index=switch(scene){case 0->19;case 1->24;case 2->25;case 3->18;default->13;};
            String name=switch(scene){case 0->"counter";case 1->"swap";case 2->"reveal";case 3->"badge";default->"dropdown";};
            if (elapsed==0) {
                if (index==25) for (int s=0;s<2;s++) mc.gui.screen().mouseScrolled(320,180,0,-1);
                var widget=(AbstractWidget)mc.gui.screen().children().get(index);
                int mx=widget.getX()+widget.getWidth()/2, my=widget.getY()+10;
                drag=move(mc,mx,my);
                Shots.record(name,mx*2-161,my*2-40,322,index==13?237:80);
                if (!mc.gui.screen().mouseClicked(drag,false)) throw new AssertionError(name);
                if (index!=18) mc.gui.screen().mouseReleased(drag);
            }
            if (index==18 && elapsed==12) mc.gui.screen().mouseReleased(drag);
            if (elapsed==19) Shots.request=name;
            if (elapsed==22 && index==13) mc.gui.screen().onClose();
            if (elapsed==22 && index==25) for (int s=0;s<2;s++) mc.gui.screen().mouseScrolled(320,180,0,1);
        }
        if (tick<426) return;
        tick-=330;
        if (tick==96) {
            drag=move(mc,398,292);
            mc.gui.screen().mouseClicked(drag,false);
            Shots.record("gather",800,0,480,300);
            mc.gui.screen().mouseReleased(drag);
        }
        if (tick==108) Shots.request="gather";
        if (tick==137) {
            drag=move(mc,600,62);
            mc.gui.screen().mouseClicked(drag,false);
        }
        if (tick==147) mc.gui.screen().mouseReleased(move(mc,600,80));
        if (tick==161 && ((dev.liquidglass.api.GlassTabs)mc.gui.screen().children().get(3)).selected()!=0)
            throw new AssertionError("Cancelled tab changed selection");
        if (tick<210) return;
        tick-=108;
        if (tick==102) move(mc,550,292);
        if (tick==123) Shots.request = "merged";
        if (tick==135) {
            drag = move(mc,396,154);
            mc.gui.screen().mouseClicked(drag,false);
            mc.gui.screen().mouseReleased(drag);
        }
        if (tick==157) move(mc,370,200);
        if (tick==173) Shots.request = "select";
        if (tick==180) mc.gui.screen().onClose();
        if (tick==181) {
            Shots.record("selectedHold",946,90,324,68);
            drag=move(mc,506,62);
            mc.gui.screen().mouseClicked(drag,false);
        }
        if (tick==195) Shots.request="selectedHold";
        if (tick==198) mc.gui.screen().mouseReleased(drag);
        if (tick<220) return;
        tick-=39;
        if (tick==181) Shots.record("tabHold",946,90,324,68);
        if (tick==193) Shots.request="tabHold";
        // Several ticks can run before the renderer captures the held lens.
        if (tick==195 && ("tabHold".equals(Shots.request) || "tabHold".equals(Shots.name))) {
            frames--;
            return;
        }
        if (tick==195) Shots.record("tabDrag",946,90,324,68);
        if (tick>=215 && tick<231) {
            if (tick==215) {
                Shots.record("tabRelease",946,90,324,68);
                mc.gui.screen().mouseReleased(drag);
            }
            if (tick==230) Shots.request="tabRelease";
            return;
        }
        if (tick>=231) tick-=16;
        if (tick==233) Shots.record("confirmDrag",946,182,324,68);
        if (tick==269) Shots.record("search",324,274,320,126);
        if (tick==315) Shots.record("dialog",396,274,488,172);
        if (tick==181 || tick==222 || tick==268 || tick==315) {
            int index = tick==181?3:tick==222?7:tick==268?9:15;
            var widget = (AbstractWidget)mc.gui.screen().children().get(index);
            drag = move(mc,widget.getX()+(index==7?10:index==3?118:22),widget.getY()+10);
            if (!mc.gui.screen().mouseClicked(drag,false)) throw new AssertionError("Gesture "+index);
            if (index>=9) mc.gui.screen().mouseReleased(drag);
        }
        if (tick==195 || tick==233) {
            drag = move(mc,tick==195?575:565,tick==195?62:108);
            if (!mc.gui.screen().mouseDragged(drag,73,0)) throw new AssertionError("Drag");
        }
        if (tick==211) Shots.request="tabDrag";
        if (tick==254) mc.gui.screen().mouseReleased(drag);
        if (tick==219 && ((dev.liquidglass.api.GlassTabs)mc.gui.screen().children().get(3)).selected()!=1)
            throw new AssertionError("Held tabs failed");
        if (tick==250) Shots.request="confirmDrag";
        if (tick==262 && ((dev.liquidglass.api.SlideToConfirm)mc.gui.screen().children().get(7)).value()!=0)
            throw new AssertionError("Slow partial slide confirmed");
        if (tick==269) {
            var input=(dev.liquidglass.api.GlassInput)mc.gui.screen().children().getFirst();
            if (!input.isFocused() || input.getY()!=150) throw new AssertionError("Search position or focus");
            input.setValue("dia");
        }
        if (tick==307) Shots.request="search";
        if (tick==312 || tick==359) mc.gui.screen().onClose();
        if (tick==353) Shots.request="dialog";
        if (tick==361) {
            drag = move(mc,492,108);
            mc.gui.screen().mouseClicked(drag,false);
            drag = move(mc,609,108);
            mc.gui.screen().mouseDragged(drag,117,0);
        }
        if (tick==372) {
            Shots.record("confirmDone",946,182,324,68);
            mc.gui.screen().mouseReleased(drag);
        }
        if (tick==391) Shots.request="confirmDone";
        if (tick<410) return;
        tick-=225;
        if (tick>=185 && tick<185+28*12) {
            int index = (tick-185)/12, t = (tick-185)%12;
            if (t==0) {
                if (index==25) for (int s=0;s<2;s++) mc.gui.screen().mouseScrolled(320,180,0,-1);
                var widget = (AbstractWidget)mc.gui.screen().children().get(index);
                drag = move(mc,widget.getX()+widget.getWidth()/2,widget.getY()+widget.getHeight()/2);
                if (index==2 || index==4) drag=move(mc,widget.getRight()-12,widget.getY()+12);
                if (index==7) drag=move(mc,widget.getX()+7,widget.getY()+15);
                if (!mc.gui.screen().mouseClicked(drag,false)) throw new AssertionError("Click failed: "+index);
                if (index==7) {
                    drag=move(mc,widget.getRight()-2,widget.getY()+15);
                    mc.gui.screen().mouseDragged(drag,widget.getWidth()-9,0);
                    if (!widget.getMessage().getString().equals("✓")) throw new AssertionError("End must commit before release");
                }
            }
            if (t==2) mc.gui.screen().mouseReleased(drag);
            if (t==5) {
                var screen = mc.gui.screen();
                if (index==9 || index==10 || index>=12 && index<=15 || index==17 || index==27) {
                    if (!(screen instanceof dev.liquidglass.api.GlassPopup)) throw new AssertionError("Missing popup "+index);
                    if (index==9) {
                        ((dev.liquidglass.api.GlassInput)screen.children().getFirst()).setValue("dia");
                        if (screen.children().size()!=2) throw new AssertionError("Search failed");
                        screen.keyPressed(new KeyEvent(InputConstants.KEY_TAB,0,0,false));
                        if (!((dev.liquidglass.api.GlassInput)screen.children().getFirst()).getValue().equals("diamond"))
                            throw new AssertionError("Search completion failed");
                        screen.keyPressed(new KeyEvent(InputConstants.KEY_RETURN,0,0,false));
                        if (!((dev.liquidglass.api.GlassPopup)screen).closing()) throw new AssertionError("Search selection failed");
                    }
                } else {
                    var widget = (AbstractWidget)screen.children().get(index);
                    if (index==4 && ((dev.liquidglass.api.RangeSlider)widget).value()<0.8) throw new AssertionError("Range");
                    if ((index==5 || index==6) && ((dev.liquidglass.api.GlassToggle)widget).checked()!=(index==6)) throw new AssertionError("Toggle");
                    if (index==7 && !widget.getMessage().getString().equals("✓")) throw new AssertionError("Confirm");
                }
            }
            if (t==9 && (index==10 || index==17)) {
                var row = (AbstractWidget)mc.gui.screen().children().getFirst();
                drag = move(mc,row.getX()+10,row.getY()+10);
                mc.gui.screen().mouseClicked(drag,false);
                mc.gui.screen().mouseReleased(drag);
            }
            if (t==10 && index==10 && !((AbstractWidget)mc.gui.screen().children().get(index)).getMessage().getString().equals("Cyan"))
                throw new AssertionError("Select");
            if (t==10 && mc.gui.screen() instanceof dev.liquidglass.api.GlassPopup) mc.gui.screen().onClose();
            if (t==11 && index==27) for (int s=0;s<2;s++) mc.gui.screen().mouseScrolled(320,180,0,1);
        }
        if (tick>=521 && tick<601) {
            int scene=(tick-521)/20, frame=(tick-521)%20;
            String name=switch(scene){case 0->"switchOn";case 1->"checkOff";case 2->"popover";default->"accordion";};
            int index=switch(scene){case 0->5;case 1->6;case 2->14;default->17;};
            if (frame==0) {
                var widget=(AbstractWidget)mc.gui.screen().children().get(index);
                int mx=scene<2?widget.getRight()-12:widget.getX()+widget.getWidth()/2;
                drag=move(mc,mx,widget.getY()+widget.getHeight()/2);
                int cx=widget.getX()*2+widget.getWidth(), cy=widget.getY()*2+widget.getHeight();
                Shots.record(name,cx-160,cy-(scene<2?40:180),320,scene<2?80:340);
                if (!mc.gui.screen().mouseClicked(drag,false)) throw new AssertionError(name);
                if (scene>=2) mc.gui.screen().mouseReleased(drag);
            }
            if (frame==3 && scene<2) mc.gui.screen().mouseReleased(drag);
            if (frame==15) Shots.request=name;
            if (frame==18 && scene==2) mc.gui.screen().onClose();
            return;
        }
        if (tick>=601 && tick<661) {
            int scene=(tick-601)/20, frame=(tick-601)%20;
            String name=switch(scene){case 0->"forest";case 1->"ocean";default->"snow";};
            var rows=mc.gui.screen().children();
            if (frame==0) {
                var row=(AbstractWidget)rows.get(scene);
                drag=move(mc,row.getX()+18,row.getY()+14);
                Shots.record(name,324,312,320,340);
                if (!mc.gui.screen().mouseClicked(drag,false)) throw new AssertionError(name);
                mc.gui.screen().mouseReleased(drag);
            }
            if (frame==15) {
                for (int i=0;i<3;i++) {
                    var row=(AbstractWidget)rows.get(i);
                    if (row.getHeight()!=(i==scene?40:28)) throw new AssertionError(name+" height "+i);
                }
                Shots.request=name;
            }
            return;
        }
        if (tick>=661 && tick<681) {
            int frame=tick-661;
            var rows=mc.gui.screen().children();
            var forest=(AbstractWidget)rows.getFirst();
            if (frame==0 || frame==4) {
                var row=frame==0?forest:(AbstractWidget)rows.get(1);
                if (frame==0) {
                    Shots.record("biomeSwitch",324,312,320,340);
                    biomeStarted=System.nanoTime();
                } else {
                    long interval=(System.nanoTime()-biomeStarted)/1_000_000L;
                    if (interval<200) {
                        frames--;
                        return;
                    }
                    try {
                        java.nio.file.Files.writeString(Shots.DIR.resolve("biomeSwitch-ms.txt"),Long.toString(interval));
                    } catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
                }
                if (frame==4 && (forest.getHeight()<=28 || forest.getHeight()>=40))
                    throw new AssertionError("Forest should be moving when Ocean opens");
                drag=move(mc,row.getX()+18,row.getY()+14);
                if (!mc.gui.screen().mouseClicked(drag,false)) throw new AssertionError("Biome switch");
                mc.gui.screen().mouseReleased(drag);
            }
            if (frame==11 && forest.getHeight()!=28) throw new AssertionError("Slow reversal");
            if (frame==16) {
                if (((AbstractWidget)rows.get(1)).getHeight()!=40) throw new AssertionError("Ocean did not open");
                Shots.request="biomeSwitch";
            }
            if (frame==18) mc.gui.screen().onClose();
            return;
        }
        if (tick>=681 && tick<691) {
            if (tick==681 || tick==683) mc.keyboardHandler.keyPress(mc.getWindow().handle(),1,
                new KeyEvent(InputConstants.KEY_F8,0,0,false));
            return;
        }
        if (tick>=691 && tick<787) {
            int i=(tick-691)/24,t=(tick-691)%24;
            String name=new String[]{"buttonDrag","rangeDrag","carouselDrag","dateDrag"}[i];
            int x=new int[]{40,86,116,554}[i],y=new int[]{62,113,246,154}[i];
            double dx=new int[]{92,51,-67,0}[i]/10.0,dy=i==3?-3.1:0;
            if (t==0) {
                drag=move(mc,x,y);
                Shots.record(name,i==3?948:12,new int[]{84,176,452,268}[i],320,80);
                if (!mc.gui.screen().mouseClicked(drag,false)) throw new AssertionError(name);
            } else if (t<=10) {
                drag=move(mc,(int)Math.round(x+t*dx),(int)Math.round(y+t*dy));
                mc.gui.screen().mouseDragged(drag,dx,dy);
            }
            if (t==13) Shots.request=name;
            if (t==17) mc.gui.screen().mouseReleased(drag);
            return;
        }
        if (tick>=787 && tick<835) {
            int t=(tick-787)%24;
            boolean clear=tick>=811;
            String name=clear?"inputClear":"inputType";
            if (t==0) {
                drag=move(mc,86,154);
                mc.gui.screen().mouseClicked(drag,false);
                mc.gui.screen().mouseReleased(drag);
                Shots.record(name,12,268,320,80);
                ((dev.liquidglass.api.GlassInput)mc.gui.screen().children().get(8)).setValue(clear?"":"abc");
            }
            if (t==15) Shots.request=name;
            return;
        }
        if (tick>=835 && tick<943) {
            int i=(tick-835)/36,t=(tick-835)%36;
            String name=new String[]{"dropdownClose","selectClose","popoverClose"}[i];
            if (t==0 || t==20) {
                if (t==20) {
                    if (!(mc.gui.screen() instanceof dev.liquidglass.api.GlassPopup)) throw new AssertionError(name);
                    Shots.record(name,new int[]{323,635,636}[i],new int[]{360,268,220}[i],i==2?320:322,i==2?340:237);
                }
                drag=t==20?move(mc,300,30):move(mc,i==0?242:398,i==1?154:200);
                mc.gui.screen().mouseClicked(drag,false);
                mc.gui.screen().mouseReleased(drag);
            }
            if (t==33) {
                if (mc.gui.screen() instanceof dev.liquidglass.api.GlassPopup) throw new AssertionError(name);
                Shots.request=name;
            }
            return;
        }
        if (tick>=943 && tick<1053) {
            int t=tick-943;
            if (t==0 || t==2) mc.keyboardHandler.keyPress(mc.getWindow().handle(),1,
                new KeyEvent(InputConstants.KEY_F8,0,0,false));
            if (t==5) {
                move(mc,300,30);
                if (!mc.gui.screen().keyPressed(new KeyEvent(InputConstants.KEY_F6,0,0,false)))
                    throw new AssertionError("Refraction grid");
            }
            if (t==12) Shots.request="grid";
            if (t==16 || t==36 || t==58 || t==82) {
                drag=switch(t){
                    case 16 -> move(mc,506,62);
                    case 36 -> move(mc,86,113);
                    case 58 -> move(mc,554,200);
                    default -> move(mc,242,246);
                };
                if (!mc.gui.screen().mouseClicked(drag,false)) throw new AssertionError("Grid gesture "+t);
                if (t>=58) mc.gui.screen().mouseReleased(drag);
            }
            if (t==30) Shots.request="gridTabs";
            if (t==50) Shots.request="gridRange";
            if (t==33 || t==53) mc.gui.screen().mouseReleased(drag);
            if (t==75) Shots.request="gridDialog";
            if (t==102) Shots.request="gridAccordion";
            if (t==78 || t==105) mc.gui.screen().onClose();
            return;
        }
        if (tick>=1053 && tick<1133) {
            int t=tick-1053;
            if (t==0 || t==14 || t==62) {
                if (!mc.gui.screen().keyPressed(new KeyEvent(InputConstants.KEY_F7,0,0,false)))
                    throw new AssertionError("Theme switch");
            }
            if (t==10) Shots.request="themeLight";
            if (t==24) Shots.request="themeDark";
            if (t==28 || t==56) mc.gui.screen().keyPressed(new KeyEvent(InputConstants.KEY_F6,0,0,false));
            if (t==31) {
                drag=move(mc,554,200);
                mc.gui.screen().mouseClicked(drag,false);
                mc.gui.screen().mouseReleased(drag);
            }
            if (t==48) {
                if (!dev.liquidglass.api.Glass.dark()) throw new AssertionError("Popup lost dark style");
                Shots.request="themeDialog";
            }
            if (t==52) mc.gui.screen().onClose();
            if (t==72) Shots.request="themeClear";
            return;
        }
        if (tick>=1133 && tick<1255) {
            int t=tick-1133;
            var screen=mc.gui.screen();
            if (t==56 || t==62 || t==68) {
                if (t==56) {
                    var bar = screen.children().stream().filter(dev.liquidglass.api.GlassTabBar.class::isInstance)
                        .map(dev.liquidglass.api.GlassTabBar.class::cast).findFirst().orElseThrow();
                    drag=move(mc,bar.getRight()-16,bar.getY()+16);
                    screen.mouseClicked(drag,false);
                    screen.mouseReleased(drag);
                    if (!(mc.gui.screen() instanceof dev.liquidglass.api.GlassPopup))
                        throw new AssertionError("Tab bar search action did not open GlassPopup search");
                    var searchInput = (dev.liquidglass.api.GlassInput)mc.gui.screen().children().getFirst();
                    int inputYBefore = searchInput.getY();
                    searchInput.setValue("toas");
                    if (searchInput.getY()!=inputYBefore)
                        throw new AssertionError("Search input moved when suggestions appeared ("+inputYBefore+" -> "+searchInput.getY()+")");
                }
                if (t==62) Shots.request="tabBarSearch";
                if (t==68) {
                    mc.gui.screen().keyPressed(new KeyEvent(InputConstants.KEY_TAB,0,0,false));
                    if (!((dev.liquidglass.api.GlassInput)mc.gui.screen().children().getFirst()).getValue().equalsIgnoreCase("Toast"))
                        throw new AssertionError("Tab bar search completion failed");
                    mc.gui.screen().onClose();
                }
                return;
            }
            if (screen instanceof dev.liquidglass.api.GlassPopup) return;
            var bar = screen.children().stream().filter(dev.liquidglass.api.GlassTabBar.class::isInstance)
                        .map(dev.liquidglass.api.GlassTabBar.class::cast).findFirst().orElseThrow();
            if (t==0) {
                // Bottom-pinned tab bar must be visible at initial scroll=0 and anchored to the screen bottom.
                if (!bar.isVisible() || bar.getY()!=screen.height-dev.liquidglass.api.GlassTabBar.DEFAULT_BOTTOM_MARGIN-dev.liquidglass.api.GlassTabBar.DEFAULT_HEIGHT)
                    throw new AssertionError("Tab bar is not pinned to the bottom of GalleryScreen");
                // Horizontal scroll (sy == 0) must not move vertical content or minimize the tab bar.
                if (screen.mouseScrolled(320,180,-1,0)) throw new AssertionError("Horizontal scroll should not be consumed");
                for (int i=0;i<3;i++) screen.mouseScrolled(320,180,0,-1);
                if (!bar.isVisible()) throw new AssertionError("Pinned tab bar disappeared on scroll down");
                if (!bar.minimized()) throw new AssertionError("Tab bar did not auto-minimize on scroll down");
                for (int i=0;i<3;i++) screen.mouseScrolled(320,180,0,1);
                if (!bar.isVisible()) throw new AssertionError("Pinned tab bar disappeared on scroll up");
                if (bar.minimized()) throw new AssertionError("Tab bar did not auto-expand on scroll up");

                // Exercise custom font metrics, pre-render EditBox click positioning, and live rendering with uniform font.
                var baseFont = mc.font;
                var uniform = dev.liquidglass.api.Glass.resourceFont(net.minecraft.resources.Identifier.withDefaultNamespace("uniform"));
                if (uniform.width("MMMMMMMMMM")==baseFont.width("MMMMMMMMMM"))
                    throw new AssertionError("Uniform font width matched default unexpectedly");
                var probeInput = new dev.liquidglass.api.GlassInput(0,0,160,net.minecraft.network.chat.Component.literal("hint"),s->{});
                probeInput.setValue("MMMMMMMMMMMMMMMMMMMM");
                probeInput.onClick(new MouseButtonEvent(probeInput.getX()+45,probeInput.getY()+4,new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT,0)),false);
                int defaultCursor = probeInput.getCursorPosition();
                try {
                    dev.liquidglass.api.Glass.setDefaultFont(uniform);
                    // Click BEFORE any render frame with the new font to verify pre-input font sync & cursor hit-testing.
                    probeInput.onClick(new MouseButtonEvent(probeInput.getX()+45,probeInput.getY()+4,new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT,0)),false);
                    int uniformCursor = probeInput.getCursorPosition();
                    if (uniformCursor==defaultCursor)
                        throw new AssertionError("Pre-render GlassInput click did not use updated font ("+defaultCursor+")");
                    if (((dev.liquidglass.mixin.EditBoxAccess)probeInput).liquidglass$font()!=uniform)
                        throw new AssertionError("GlassInput EditBox font did not sync");
                    var btn = (dev.liquidglass.api.GlassButton)screen.children().get(0);
                    btn.withFont(baseFont);
                    if (btn.font()!=baseFont) throw new AssertionError("GlassButton.withFont override failed");
                    btn.setFont(null);
                    // Verify popup inherits anchor Fonted override while unstyled popups report no custom font.
                    var anchor = new dev.liquidglass.api.GlassButton(0,0,80,20,net.minecraft.network.chat.Component.literal("A"),()->{}).withFont(baseFont);
                    var popup = new dev.liquidglass.api.GlassPopup(screen,anchor,dev.liquidglass.api.GlassPopup.Kind.MENU,java.util.List.of("X","Y"),i->{});
                    if (popup.glassFont()!=baseFont) throw new AssertionError("GlassPopup did not inherit anchor font");
                } finally {
                    dev.liquidglass.api.Glass.setDefaultFont(null);
                }
                var plainAnchor = new dev.liquidglass.api.GlassButton(0,0,80,20,net.minecraft.network.chat.Component.literal("P"),()->{});
                var plainPopup = new dev.liquidglass.api.GlassPopup(screen,plainAnchor,dev.liquidglass.api.GlassPopup.Kind.MENU,java.util.List.of("X","Y"),i->{});
                if (plainPopup.glassFont()!=null) throw new AssertionError("Unstyled GlassPopup reported non-null glassFont");

                // Verify proportional font switch converges displayPos so the cursor stays inside the visible substring.
                var propInput = new dev.liquidglass.api.GlassInput(0,0,50,net.minecraft.network.chat.Component.literal("hint"),uniform,s->{});
                propInput.setValue("iiiiiiWWWWWW");
                propInput.moveCursorToEnd(false);
                propInput.setFont(baseFont);
                int propDisplayPos = ((dev.liquidglass.mixin.EditBoxAccess)propInput).liquidglass$displayPos();
                String propVisible = baseFont.plainSubstrByWidth(propInput.getValue().substring(propDisplayPos), propInput.getInnerWidth());
                if (propDisplayPos + propVisible.length() < propInput.getCursorPosition())
                    throw new AssertionError("Proportional font switch left cursor outside visible range: displayPos="+propDisplayPos+" visible="+propVisible);

                // Verify supplementary-plane surrogate pairs are never split across displayPos on font switch or setValue.
                var emojiInput = new dev.liquidglass.api.GlassInput(0,0,38,net.minecraft.network.chat.Component.literal("hint"),uniform,s->{});
                emojiInput.setValue("\uD83D\uDE00i");
                emojiInput.moveCursorToEnd(false);
                emojiInput.setFont(baseFont);
                int emojiPos = ((dev.liquidglass.mixin.EditBoxAccess)emojiInput).liquidglass$displayPos();
                String emojiVal = emojiInput.getValue();
                if (emojiPos > 0 && emojiPos < emojiVal.length() && Character.isLowSurrogate(emojiVal.charAt(emojiPos)))
                    throw new AssertionError("Font switch split surrogate pair at displayPos="+emojiPos);
                emojiInput.setValue("\uD83D\uDE00i");
                int emojiSetPos = ((dev.liquidglass.mixin.EditBoxAccess)emojiInput).liquidglass$displayPos();
                if (emojiSetPos > 0 && emojiSetPos < emojiVal.length() && Character.isLowSurrogate(emojiVal.charAt(emojiSetPos)))
                    throw new AssertionError("setValue split surrogate pair at displayPos="+emojiSetPos);

                // Exercise small delta accumulation, ON_SCROLL_UP, and boundary arrival while holding trailing action.
                int[] actionCount = {0};
                var probeBar = new dev.liquidglass.api.GlassTabBar(0,0,220,
                    java.util.List.of(dev.liquidglass.api.GlassTabBar.Tab.label("A"),dev.liquidglass.api.GlassTabBar.Tab.label("B")),0,i->{})
                    .withTrailingAction(dev.liquidglass.api.GlassTabBar.Action.search(()->actionCount[0]++))
                    .withMinimizeBehavior(dev.liquidglass.api.GlassTabBar.MinimizeBehavior.ON_SCROLL_DOWN);
                probeBar.onScroll(-0.25);
                probeBar.onScroll(-0.25);
                if (probeBar.minimized()) throw new AssertionError("Sub-threshold scroll minimized too early");
                probeBar.onScroll(-0.25);
                if (!probeBar.minimized()) throw new AssertionError("Accumulated scroll delta did not minimize");
                // Hold trailing action while scrolling back to top: release must still fire action, then apply deferred expand.
                var pressAct = new MouseButtonEvent(probeBar.getRight()-16,probeBar.getY()+16,new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT,0));
                probeBar.onClick(pressAct,false);
                probeBar.onScrollOffset(0,100);
                if (!probeBar.minimized()) throw new AssertionError("Boundary scroll cancelled active press");
                probeBar.onRelease(pressAct);
                if (actionCount[0]!=1) throw new AssertionError("Trailing action was lost on boundary scroll");
                if (probeBar.minimized()) throw new AssertionError("Deferred top-return expand did not apply on release");
                // ON_SCROLL_UP: scroll up minimizes, scroll down or reaching bottom expands.
                probeBar.setMinimizeBehavior(dev.liquidglass.api.GlassTabBar.MinimizeBehavior.ON_SCROLL_UP);
                probeBar.onScroll(1.0);
                if (!probeBar.minimized()) throw new AssertionError("ON_SCROLL_UP did not minimize on scroll up");
                probeBar.onScrollOffset(100,100);
                if (probeBar.minimized()) throw new AssertionError("ON_SCROLL_UP did not expand at bottom");

                // Verify Glass.ellipsize never exceeds maxWidth even when "…" itself is wider than maxWidth.
                var tiny = dev.liquidglass.api.Glass.ellipsize(uniform, net.minecraft.network.chat.Component.literal("ABCDEFG"), 1);
                if (uniform.width(tiny)>1) throw new AssertionError("Glass.ellipsize exceeded maxWidth: "+uniform.width(tiny));

                // Verify narrower font switch resets displayPos back to 0 when the full text now fits.
                var narrowBox = new dev.liquidglass.api.GlassInput(0,0,74,net.minecraft.network.chat.Component.literal("hint"),s->{});
                narrowBox.setValue("MMMMMMMMMM");
                narrowBox.moveCursorToEnd(false);
                if (((dev.liquidglass.mixin.EditBoxAccess)narrowBox).liquidglass$displayPos()<=0)
                    throw new AssertionError("Expected initial overflow scroll in narrowBox");
                narrowBox.setFont(uniform);
                if (((dev.liquidglass.mixin.EditBoxAccess)narrowBox).liquidglass$displayPos()!=0)
                    throw new AssertionError("Narrower font did not reset displayPos to 0");

                // Verify leaving scroll boundary while holding clears stale deferred expand (30 -> 0 -> 30).
                int[] staleActions = {0};
                var staleBar = new dev.liquidglass.api.GlassTabBar(0,0,220,
                    java.util.List.of(dev.liquidglass.api.GlassTabBar.Tab.label("A"),dev.liquidglass.api.GlassTabBar.Tab.label("B")),0,i->{})
                    .withTrailingAction(dev.liquidglass.api.GlassTabBar.Action.search(()->staleActions[0]++))
                    .withMinimizeBehavior(dev.liquidglass.api.GlassTabBar.MinimizeBehavior.ON_SCROLL_DOWN);
                staleBar.onScrollOffset(0,100);
                staleBar.onScrollOffset(5,100);
                if (!staleBar.minimized()) throw new AssertionError("Small scroll down (0 -> 5 of 100) did not minimize immediately");
                staleBar.onScrollOffset(30,100);
                var pressStale = new MouseButtonEvent(staleBar.getRight()-16,staleBar.getY()+16,new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT,0));
                staleBar.onClick(pressStale,false);
                staleBar.onScrollOffset(0,100);
                staleBar.onScrollOffset(30,100);
                staleBar.onRelease(pressStale);
                if (!staleBar.minimized()) throw new AssertionError("Stale deferred expand fired after leaving boundary");

                // Verify losing focus while holding clears both pressed and pendingMinimized immediately (no intervening scroll/click).
                int actionsBeforeBlur = staleActions[0];
                staleBar.onClick(pressStale,false);
                staleBar.onScrollOffset(0,100);
                staleBar.setFocused(false);
                staleBar.onRelease(pressStale);
                if (staleActions[0] != actionsBeforeBlur) throw new AssertionError("Focus loss did not cancel active press");
                if (!staleBar.minimized()) throw new AssertionError("Focus loss carried stale pendingMinimized into release");

                // Verify short scrollable containers still minimize when scrolled.
                var shortBar = new dev.liquidglass.api.GlassTabBar(0,0,220,
                    java.util.List.of(dev.liquidglass.api.GlassTabBar.Tab.label("A"),dev.liquidglass.api.GlassTabBar.Tab.label("B")),0,i->{})
                    .withMinimizeBehavior(dev.liquidglass.api.GlassTabBar.MinimizeBehavior.ON_SCROLL_DOWN);
                shortBar.onScrollOffset(0,10);
                shortBar.onScrollOffset(10,10);
                if (!shortBar.minimized()) throw new AssertionError("Short scroll range (0 -> 10) did not minimize tab bar");

                // Verify deferred scroll expand does NOT clobber an action that explicitly minimizes the bar on release.
                var toggleBar = new dev.liquidglass.api.GlassTabBar(0,0,220,
                    java.util.List.of(dev.liquidglass.api.GlassTabBar.Tab.label("A"),dev.liquidglass.api.GlassTabBar.Tab.label("B")),0,i->{})
                    .withMinimizeBehavior(dev.liquidglass.api.GlassTabBar.MinimizeBehavior.ON_SCROLL_DOWN);
                toggleBar.setTrailingAction(dev.liquidglass.api.GlassTabBar.Action.search(()->toggleBar.setMinimized(!toggleBar.minimized())));
                var pressToggle = new MouseButtonEvent(toggleBar.getRight()-16,toggleBar.getY()+16,new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT,0));
                toggleBar.onClick(pressToggle,false);
                toggleBar.onScrollOffset(0,100);
                toggleBar.onRelease(pressToggle);
                if (!toggleBar.minimized()) throw new AssertionError("Deferred scroll expand clobbered action's setMinimized(true)");

                // Enable uniform font briefly so a real rendered frame uses Glass.resourceFont end-to-end.
                dev.liquidglass.api.Glass.setDefaultFont(uniform);
                move(mc,320,40);
            }
            if (t==6) Shots.request="tabBarUniform";
            if (t==10) dev.liquidglass.api.Glass.setDefaultFont(null);
            if (t==16) Shots.request="tabBarClear";
            if (t==22) {
                drag=move(mc,bar.getX()+30,bar.getY()+16);
                if (!screen.mouseClicked(drag,false)) throw new AssertionError("Tab bar press failed");
                if (screen.getFocused()!=bar || !screen.isDragging())
                    throw new AssertionError("Tab bar focus/drag state invalid: focused="+screen.getFocused()+" dragging="+screen.isDragging());
            }
            if (t==26) {
                drag=move(mc,bar.getX()+140,bar.getY()+16);
                if (!screen.mouseDragged(drag,110,0))
                    throw new AssertionError("Tab bar mouseDragged returned false: focused="+screen.getFocused()+" dragging="+screen.isDragging());
            }
            if (t==32) Shots.request="tabBarDrag";
            if (t==36) {
                boolean rel = screen.mouseReleased(drag);
                if (bar.selected()!=2)
                    throw new AssertionError("Tab bar drag expected 2 got "+bar.selected()+" rel="+rel+" focused="+screen.getFocused()+" dragging="+screen.isDragging()+" dragX="+drag.x()+" barX="+bar.getX());
            }
            if (t==42) {
                screen.keyPressed(new KeyEvent(InputConstants.KEY_F7,0,0,false));
                screen.keyPressed(new KeyEvent(InputConstants.KEY_F7,0,0,false));
                move(mc,320,40);
            }
            if (t==50) Shots.request="tabBarDark";
            if (t==76) {
                screen.mouseScrolled(320,180,0,-1);
                if (!bar.minimized()) throw new AssertionError("Tab bar did not minimize on scroll down");
                move(mc,320,40);
            }
            if (t==90) Shots.request="tabBarCompact";
            if (t==96) {
                drag=move(mc,bar.getX()+14,bar.getY()+16);
                screen.mouseClicked(drag,false);
                screen.mouseReleased(drag);
                if (bar.minimized()) throw new AssertionError("Tab bar did not expand on compact tap");
                screen.mouseScrolled(320,180,0,1);
            }
            if (t==102) {
                bar.onScrollOffset(0,100);
                bar.onScrollOffset(30,100);
                if (!bar.minimized()) throw new AssertionError("onScrollOffset did not minimize");
                bar.onScrollOffset(0,100);
                if (bar.minimized()) throw new AssertionError("onScrollOffset did not expand at top");
                screen.setFocused(bar);
                bar.keyPressed(new KeyEvent(InputConstants.KEY_RIGHT,InputConstants.KEYCODE_RIGHT,0,false));
                if (bar.selected()!=3) throw new AssertionError("Tab bar keyboard next failed");
                bar.keyPressed(new KeyEvent(InputConstants.KEY_LEFT,InputConstants.KEYCODE_LEFT,0,false));
                if (bar.selected()!=2) throw new AssertionError("Tab bar keyboard prev failed");
                screen.keyPressed(new KeyEvent(InputConstants.KEY_F7,0,0,false));
            }
            return;
        }
        tick -= 784;
        if (tick==480) mc.gui.setScreen(new dev.liquidglass.FusionScreen());
        if (tick>=480 && tick<520) move(mc,550,292);
        if (tick>520 && tick<=562) move(mc,265,180);
        if (tick==512) Shots.request = "fusion";
        if (tick==520) {
            drag = move(mc,265,180);
            mc.gui.screen().mouseClicked(drag,false);
        }
        if (tick==560) Shots.request = "fusionPress";
        if (tick==570) {
            mc.gui.screen().mouseReleased(drag);
            ((dev.liquidglass.FusionScreen)mc.gui.screen()).samples=true;
        }
        if (tick==575) Shots.request="styleSamples";
        if (tick==582) mc.stop();
    }

    /**
     * Real vanilla confirmation screens, shown as glass dialogs by the UI module. This source set is compiled without
     * that module, so its classes are reached by name.
     */
    @Unique private void dialogs(Minecraft mc, int t) {
        if (t==0) {
            if (!uiPresent()) { mc.stop(); return; }
            // These need an account or a report to open. Loading them at least proves that their mixins apply.
            for (String name : new String[]{"reporting.DiscardReportWarningScreen", "friends.FriendsListConfirmScreen"}) {
                try {
                    if (!Class.forName("dev.liquidglass.ui.DialogScreenHook").isAssignableFrom(Class.forName("net.minecraft.client.gui.screens."+name)))
                        throw new AssertionError(name+" is not a glass dialog");
                } catch (ClassNotFoundException e) {
                    throw new AssertionError(e);
                }
            }
            mc.gui.setScreen(new TitleScreen());
            dialogParent = new OptionsScreen(mc.gui.screen(), mc.options);
            mc.gui.setScreen(dialogParent);
        }
        if (t==6) {
            move(mc,4,4);
            mc.gui.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(yes -> {
                dialogAnswer = yes;
                mc.gui.setScreen(dialogParent);
            }, Component.translatable("selectWorld.deleteQuestion"),
                Component.translatable("selectWorld.deleteWarning", "New World"),
                Component.translatable("selectWorld.deleteButton"), CommonComponents.GUI_CANCEL));
        }
        if (t==22) {
            expectDialog(mc,2,0);
            var body = dialogLines(mc);
            // Font#split broke at the space inside the name, the only one in the Japanese sentence.
            if (body.stream().anyMatch(line -> line.endsWith("「New")) || body.stream().noneMatch(line -> line.contains("「New World」")))
                throw new AssertionError("World name is broken across lines: "+body);
            expectWrapping(mc);
            Shots.request="confirmDeleteDialog";
        }
        if (t==32) {
            clickDialog(mc,CommonComponents.GUI_CANCEL);
            if (!Boolean.FALSE.equals(dialogAnswer)) throw new AssertionError("Cancel answered "+dialogAnswer);
            if (mc.gui.screen()!=dialogParent) throw new AssertionError("Cancel did not return to the parent screen");
        }
        if (t==36) {
            move(mc,4,4);
            dialogAnswer=null;
            mc.gui.setScreen(new net.minecraft.client.gui.screens.BackupConfirmScreen(() -> {
                dialogAnswer = false;
                mc.gui.setScreen(dialogParent);
            }, (backup, eraseCache) -> { throw new AssertionError("Backup dialog proceeded"); },
                Component.translatable("selectWorld.backupQuestion.snapshot"),
                Component.translatable("selectWorld.backupWarning.snapshot", "26.3", "26.4"), true));
        }
        if (t==52) {
            expectDialog(mc,3,1);
            dialogLines(mc);
            Shots.request="backupConfirmDialog";
        }
        if (t==62) {
            var check = dialogWidgets(mc,net.minecraft.client.gui.components.Checkbox.class).getFirst();
            clickAt(mc,check.getX()+6,check.getY()+check.getHeight()/2);
            if (!check.selected()) throw new AssertionError("Checkbox in the backup dialog did not toggle");
            mc.gui.screen().keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE,0,0,false));
            if (!Boolean.FALSE.equals(dialogAnswer) || mc.gui.screen()!=dialogParent)
                throw new AssertionError("Esc did not cancel the backup dialog");
        }
        // The remaining kinds, each opened from the previous one: they must all keep the same parent.
        if (t==66) mc.gui.setScreen(new net.minecraft.client.gui.screens.multiplayer.SafetyScreen(dialogParent));
        if (t==82) {
            expectDialog(mc,2,1);
            dialogLines(mc);
            Shots.request="safetyDialog";
        }
        if (t==86) {
            var check = dialogWidgets(mc,net.minecraft.client.gui.components.Checkbox.class).getFirst();
            clickAt(mc,check.getX()+6,check.getY()+check.getHeight()/2);
            move(mc,4,4);
        }
        if (t==90) Shots.request="safetyCheckedDialog";
        if (t==98) mc.gui.setScreen(new net.minecraft.client.gui.screens.worldselection.ConfirmExperimentalFeaturesScreen(
            java.util.List.of(), yes -> {}));
        if (t==114) {
            expectDialog(mc,3,0);
            Shots.request="experimentalDialog";
        }
        if (t==124) mc.gui.setScreen(new net.minecraft.client.gui.screens.AlertScreen(() -> mc.gui.setScreen(dialogParent),
            Component.translatable("selectWorld.incompatible.title").withColor(-65536),
            Component.translatable("selectWorld.incompatible.description", "26.5")));
        if (t==140) {
            expectDialog(mc,1,0);
            Shots.request="alertDialog";
        }
        if (t==150) mc.gui.setScreen(new net.minecraft.client.gui.components.PopupScreen.Builder(dialogParent,
                Component.translatable("selectWorld.deleteQuestion"))
            .addMessage(Component.translatable("selectWorld.deleteWarning", "New World"))
            .addButton(CommonComponents.GUI_CONTINUE, popup -> popup.onClose())
            .addButton(CommonComponents.GUI_CANCEL, popup -> popup.onClose()).build());
        if (t==166) {
            expectDialog(mc,2,0);
            Shots.request="popupDialog";
        }
        if (t==176) {
            clickDialog(mc,CommonComponents.GUI_CANCEL);
            if (mc.gui.screen()!=dialogParent) throw new AssertionError("PopupScreen did not return to its background");
            mc.stop();
        }
    }

    @Unique private static boolean uiPresent() {
        try {
            Class.forName("dev.liquidglass.ui.DialogScreenHook");
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    @Unique private <T extends AbstractWidget> java.util.List<T> dialogWidgets(Minecraft mc, Class<T> type) {
        return mc.gui.screen().children().stream().filter(type::isInstance).map(type::cast).filter(AbstractWidget::isVisible).toList();
    }

    @Unique private void clickAt(Minecraft mc, int x, int y) {
        var click = move(mc,x,y);
        var screen = mc.gui.screen();
        screen.mouseClicked(click,false);
        screen.mouseReleased(click);
    }

    @Unique private void clickDialog(Minecraft mc, Component label) {
        for (var button : dialogWidgets(mc,net.minecraft.client.gui.components.Button.class)) {
            if (!button.getMessage().equals(label)) continue;
            clickAt(mc,button.getX()+button.getWidth()/2,button.getY()+button.getHeight()/2);
            return;
        }
        throw new AssertionError("No dialog button "+label.getString());
    }

    /** Returns the wrapped message of the dialog after checking that no text was lost and no break space is left. */
    @Unique private java.util.List<String> dialogLines(Minecraft mc) {
        try {
            var type = Class.forName("dev.liquidglass.ui.GlassDialogText");
            var widget = (AbstractWidget)mc.gui.screen().children().stream().filter(type::isInstance).findFirst().orElseThrow();
            var field = type.getDeclaredField("lines");
            field.setAccessible(true);
            var result = new java.util.ArrayList<String>();
            for (Object line : (java.util.List<?>)field.get(widget)) result.add(plain((net.minecraft.util.FormattedCharSequence)line));
            String all = net.minecraft.util.StringDecomposer.getPlainText(widget.getMessage());
            if (!String.join("",result).replaceAll("\\s","").equals(all.replaceAll("\\s","")))
                throw new AssertionError("Dialog text changed while wrapping: "+result);
            for (String line : result) if (!line.equals(line.strip())) throw new AssertionError("Stray space in line: "+result);
            return result;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Dialog text changed", e);
        }
    }

    @Unique private static String plain(net.minecraft.util.FormattedCharSequence line) {
        var text = new StringBuilder();
        line.accept((position, style, codePoint) -> { text.appendCodePoint(codePoint); return true; });
        return text.toString();
    }

    /** Cases that vanilla's own dialogs do not cover. */
    @Unique private void expectWrapping(Minecraft mc) {
        try {
            var wrap = Class.forName("dev.liquidglass.ui.GlassDialogText").getDeclaredMethod("wrapLines",
                net.minecraft.client.gui.Font.class, net.minecraft.network.chat.FormattedText.class, int.class);
            wrap.setAccessible(true);
            java.util.function.BiFunction<Component,Integer,java.util.List<net.minecraft.util.FormattedCharSequence>> split = (text, width) -> {
                try {
                    @SuppressWarnings("unchecked") var lines = (java.util.List<net.minecraft.util.FormattedCharSequence>)wrap.invoke(null,mc.font,text,width);
                    return lines;
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            };
            // Plain English has to wrap exactly as in vanilla.
            var english = Component.literal("Your world will be lost forever! Please make a backup before you continue, "
                + "because it cannot be opened in an older version again.\n\nAre you sure?");
            for (int width : new int[]{90,150,232}) {
                var lines = split.apply(english,width).stream().map(MenuDriver::plain).toList();
                var vanilla = mc.font.split(english,width).stream().map(MenuDriver::plain).toList();
                if (!lines.equals(vanilla)) throw new AssertionError("English wraps as "+lines+" instead of "+vanilla);
            }
            var breaks = split.apply(Component.literal("a\r\n\r\n  b\n"),100).stream().map(MenuDriver::plain).toList();
            if (!breaks.equals(java.util.List.of("a","","  b",""))) throw new AssertionError("Hard line breaks: "+breaks);

            // Styles survive component boundaries, § codes and forced breaks; surrogate pairs stay whole.
            var styled = Component.literal("§cred§r ").append(Component.literal("😀日本😀wwwwwwwwwwwwwwwwwwwwwwww").withStyle(net.minecraft.ChatFormatting.BOLD));
            for (int width : new int[]{-1,0,40}) {
                var text = new StringBuilder();
                for (var line : split.apply(styled,width)) {
                    if (width>0 && mc.font.width(line)>width) throw new AssertionError("Line is wider than "+width+": "+plain(line));
                    line.accept((position, style, codePoint) -> {
                        // The space after §r is neither red nor bold, and is dropped only where a line ends.
                        if (codePoint==' ') return true;
                        boolean red = style.getColor()!=null && style.getColor().equals(net.minecraft.network.chat.TextColor.fromLegacyFormat(net.minecraft.ChatFormatting.RED));
                        boolean first = text.length()<3;
                        if (red!=first || style.isBold()==first) throw new AssertionError("Wrong style at "+text);
                        text.appendCodePoint(codePoint);
                        return true;
                    });
                }
                if (!text.toString().equals("red😀日本😀wwwwwwwwwwwwwwwwwwwwwwww")) throw new AssertionError("Forced breaks changed the text: "+text);
            }
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Dialog text changed", e);
        }
    }

    /** Checks parent, widget counts, and that every widget lies inside the pane without touching another one. */
    @Unique private void expectDialog(Minecraft mc, int buttons, int checkboxes) {
        var screen = mc.gui.screen();
        String name = screen.getClass().getSimpleName();
        int[] pane;
        try {
            var hook = Class.forName("dev.liquidglass.ui.DialogScreenHook");
            if (hook.getMethod("liquidglass$backgroundScreen").invoke(screen)!=dialogParent)
                throw new AssertionError(name+" lost its parent screen");
            var dialog = hook.getMethod("liquidglass$dialog").invoke(screen);
            pane = (int[])dialog.getClass().getMethod("bounds").invoke(dialog);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Dialog hook changed", e);
        }
        if (pane[2]>300 || pane[1]<0 || pane[1]+pane[3]>screen.height) throw new AssertionError(name+" pane does not fit the screen");
        if (dialogWidgets(mc,net.minecraft.client.gui.components.Button.class).size()!=buttons
            || dialogWidgets(mc,net.minecraft.client.gui.components.Checkbox.class).size()!=checkboxes)
            throw new AssertionError(name+" has an unexpected number of controls");
        var widgets = dialogWidgets(mc,AbstractWidget.class);
        for (int i=0;i<widgets.size();i++) {
            var a = widgets.get(i);
            if (a.getX()<pane[0] || a.getY()<pane[1] || a.getRight()>pane[0]+pane[2] || a.getBottom()>pane[1]+pane[3])
                throw new AssertionError(name+": "+a.getMessage().getString()+" leaves the pane");
            for (var b : widgets.subList(i+1,widgets.size()))
                if (a.getX()<b.getRight() && b.getX()<a.getRight() && a.getY()<b.getBottom() && b.getY()<a.getBottom())
                    throw new AssertionError(name+": "+a.getMessage().getString()+" overlaps "+b.getMessage().getString());
        }
    }
}
