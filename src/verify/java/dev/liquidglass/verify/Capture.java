package dev.liquidglass.verify;

import dev.liquidglass.Shots;

import dev.liquidglass.GlassQuad;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiRenderer.class)
abstract class Capture {
    @Unique private final List<String> quads = new ArrayList<>();

    @Inject(method = "render", at = @At("HEAD"))
    private void start(CallbackInfo ci) {
        quads.clear();
        if (Shots.name == null && Shots.request != null) {
            Shots.name = Shots.request;
            Shots.request = null;
        }
    }

    // Keep the backdrop, then omit foreground labels/icons only on the comparison frame.
    @Inject(method = "addElementToMesh", at = @At("HEAD"), cancellable = true)
    private void isolate(GuiElementRenderState state, CallbackInfo ci) {
        // Game ticks may run several times between rendered spring steps.
        if (Shots.watchRebound && Shots.name==null && state instanceof GlassQuad button
                && button.rect().left()==166 && button.rect().top()==91 && button.pullY()>0) {
            Shots.name = "rebound";
            Shots.watchRebound = false;
        }
        if (!Shots.isolated) return;
        if (state instanceof GlassQuad q) {
            if (q.fraction() == GlassQuad.TEXT_LENS) { ci.cancel(); return; }
            var r = q.rect().transformMaxBounds(q.pose());
            if (Shots.name != null && Shots.name.startsWith("key") && q.mouseY() == 1) {
                boolean down = Shots.name.equals("keyLight");
                if (Math.abs(q.light() - (down ? 1 : 0)) > 0.01 || Math.abs(q.glow() - (down ? 1 : 0)) > 0.01
                    || q.press() != 0 || q.hoverX() != 0) throw new AssertionError("Incorrect keyboard light");
            }
            if ("buttonDrag".equals(Shots.name) && r.left()==14 && r.top()==52 &&
                    (q.lightX()<30 || q.light()<0.9)) throw new AssertionError("Button light did not follow drag");
            quads.add("[" + r.left() + "," + r.top() + "," + r.width() + "," + r.height()
                + "," + q.fraction() + "," + q.opacity() + "," + q.press() + "," + q.hoverX()
                + "," + q.pullX() + "," + q.pullY() + "," + q.scaleX() + "," + q.scaleY()
                + "," + q.stretch() + "," + q.mouseX() + "," + q.mouseY() + "]");
        } else if (!quads.isEmpty()) ci.cancel();
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void finish(CallbackInfo ci) {
        var mc = Minecraft.getInstance();
        var target = mc.gameRenderer.mainRenderTarget();
        if (!Shots.isolated) Shots.sample(target);
        dev.liquidglass.IconCaptureScreen.rendered(target);
        if (Shots.name == null) return;
        if (!Shots.isolated) {
            Shots.save(target, "game");
            Shots.isolated = true;
        } else {
            Shots.save(target, "glass");
            try {
                Files.createDirectories(Shots.DIR);
                int scale = mc.gameRenderer.gameRenderState().windowRenderState.guiScale;
                Files.writeString(Shots.DIR.resolve(Shots.name + ".json"),
                    "{\"scale\":" + scale + ",\"quads\":" + quads + "}", StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            Shots.name = null;
            Shots.isolated = false;
        }
    }
}
