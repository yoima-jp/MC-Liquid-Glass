package dev.liquidglass;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import dev.liquidglass.api.Glass;
import dev.liquidglass.api.GlassStyle;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.InputType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Draws the three mod icons with the real glass shader and writes them into the source tree. */
public final class IconCaptureScreen extends Screen {
    private static final int STAGE = 128, PIXELS = 256;
    // Several frames let the backdrop textures and the control springs settle after a switch.
    private static final int SETTLE_FRAMES = 20;
    private static final GlassStyle STYLE = GlassStyle.CLEAR.withTint(0.14f).withRefraction(1.35f).withShadow(1.1f);

    private enum Icon {
        API("src/main/resources/assets/liquidglass/icon.png"),
        UI("src/ui/resources/assets/liquidglass_ui/icon.png"),
        TEST("src/gallery/resources/assets/liquidglass_test/icon.png");

        final String path;
        Icon(String path) { this.path = path; }
    }

    private static final AtomicInteger saved = new AtomicInteger();
    private static volatile Throwable failure;

    private final GlassMotion switchMotion = new GlassMotion();
    private final GlassMotion checkMotion = new GlassMotion();
    private int index, rendered;

    private IconCaptureScreen() { super(Component.literal("Icons")); }

    @Override public boolean shouldCloseOnEsc() { return false; }

    /** Runs every client tick. Stops the game only after all asynchronous writes have finished. */
    public static void tick(Minecraft mc) {
        if (failure != null) throw new IllegalStateException("Icon capture failed", failure);
        if (saved.get() == Icon.values().length) {
            mc.stop();
            return;
        }
        if (!(mc.gui.screen() instanceof IconCaptureScreen)) mc.gui.setScreen(new IconCaptureScreen());
        // The rim light follows the pointer. Pin it to the top left so every run gives the same highlights.
        mc.setLastInputType(InputType.MOUSE);
        mc.mouseHandler.setIgnoreFirstMove();
        mc.mouseHandler.onMove(mc.getWindow().handle(), 0, 0, 0, 0);
    }

    /** Runs after the GUI has been drawn, while the target still holds exactly this frame. */
    public static void rendered(RenderTarget target) {
        if (Minecraft.getInstance().gui.screen() instanceof IconCaptureScreen screen) screen.capture(target);
    }

    private void capture(RenderTarget target) {
        if (index == Icon.values().length || ++rendered < SETTLE_FRAMES) return;
        int scale = Minecraft.getInstance().getWindow().getGuiScale();
        if (STAGE * scale != PIXELS) throw new IllegalStateException("Icons need GUI scale 2, got " + scale);
        int x = left() * scale, y = top() * scale;
        // The run directory is run/verify, so the source tree is passed in explicitly.
        Path output = Path.of(System.getProperty("liquidglass.projectDir")).resolve(Icon.values()[index].path);
        Screenshot.takeScreenshot(target, image -> {
            try (image; var crop = new NativeImage(PIXELS, PIXELS, false)) {
                image.copyRect(crop, x, y, 0, 0, PIXELS, PIXELS, false, false);
                Files.createDirectories(output.getParent());
                crop.writeToFile(output);
                System.out.println("Saved icon " + output);
                saved.incrementAndGet();
            } catch (Throwable error) {
                failure = error;
            }
        });
        index++;
        rendered = 0;
    }

    private int left() { return (width - STAGE) / 2; }
    private int top() { return (height - STAGE) / 2; }

    @Override public void extractBackground(GuiGraphicsExtractor gui) {
        var icon = Icon.values()[Math.min(index, Icon.values().length - 1)];
        var panorama = minecraft.gameRenderer.panorama();
        panorama.holdSpin();
        // Re-check these angles and re-run -PcaptureIcons whenever a Minecraft update changes the title panorama.
        setSpin(panorama, switch (icon) {
            case API -> 35f;
            case UI -> 15f;
            case TEST -> 345f;
        });
        extractPanorama(gui);
        extractBlurredBackground(gui);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor gui) {
        int ox = left(), oy = top();
        var icon = Icon.values()[Math.min(index, Icon.values().length - 1)];
        gui.nextStratum();

        gui.enableScissor(ox, oy, ox + STAGE, oy + STAGE);
        // Glass compares the untransformed pointer with its local position. Drawing from a
        // translated origin keeps the pinned pointer to the top left of every shape.
        gui.pose().pushMatrix();
        gui.pose().translate(ox, oy);
        Glass.withStyle(STYLE, () -> {
            switch (icon) {
                case API -> api(gui);
                case UI -> ui(gui);
                case TEST -> test(gui);
            }
        });
        gui.pose().popMatrix();
        gui.disableScissor();
    }

    private static void setSpin(net.minecraft.client.renderer.Panorama panorama, float degrees) {
        try {
            var field = net.minecraft.client.renderer.Panorama.class.getDeclaredField("spin");
            field.setAccessible(true);
            field.setFloat(panorama, degrees);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Panorama spin field changed", e);
        }
    }

    // 2x2 showcase of core API components: tile, ON switch, ON checkbox, and stacked buttons.
    private void api(GuiGraphicsExtractor gui) {
        Glass.layer(gui, 14, 14, 46, 46);
        // height 20 yields width round(20 * 137 / 60) = 46, aligning cleanly with the right column.
        switchMotion.toggle(gui, 68, 27, 20, false, false, 1, false, 1);
        checkMotion.toggle(gui, 17, 71, 40, true, false, 1, false, 1);
        Glass.button(gui, 68, 68, 46, 21);
        Glass.button(gui, 68, 93, 46, 21);
    }

    private void ui(GuiGraphicsExtractor gui) {
        Glass.button(gui, 14, 26, 100, 34);
        switchMotion.toggle(gui, 14, 73, 28, false, false, 1, false, 1);
        Glass.capsule(gui, 84, 72, 30, 30);
    }

    // One of each family from the F8 gallery: a tile, a round button, a checkbox and a list.
    private void test(GuiGraphicsExtractor gui) {
        Glass.layer(gui, 14, 14, 46, 46);
        Glass.capsule(gui, 68, 14, 46, 46);
        // The glass of a checkbox reaches past its box, so a smaller box matches the other tiles.
        checkMotion.toggle(gui, 17, 71, 40, true, false, 1, false, 1);
        // Four units apart, so the rows stay separate.
        Glass.button(gui, 68, 68, 46, 21);
        Glass.button(gui, 68, 93, 46, 21);
    }
}
