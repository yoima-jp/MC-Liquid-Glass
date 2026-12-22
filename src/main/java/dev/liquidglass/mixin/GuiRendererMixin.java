package dev.liquidglass.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import dev.liquidglass.GlassBackdrop;
import dev.liquidglass.GlassQuad;
import java.util.BitSet;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiRenderer.class)
abstract class GuiRendererMixin {
    @Shadow @Final private List<?> draws;
    @Shadow private StagedVertexBuffer.Draw previousDraw;
    @Unique private GlassBackdrop liquidglass$background;
    @Unique private final BitSet liquidglass$starts = new BitSet();
    @Unique private final BitSet liquidglass$foreground = new BitSet();
    @Unique private final BitSet liquidglass$panels = new BitSet();
    @Unique private final BitSet liquidglass$downsample = new BitSet();
    @Unique private int liquidglass$range;

    @Inject(method = "addElementsToMeshes", at = @At("HEAD"))
    private void liquidglass$range(CallbackInfo ci) {
        liquidglass$range++;
    }

    @WrapOperation(method = "addElementToMesh", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/state/gui/GuiElementRenderState;buildVertices(Lcom/mojang/blaze3d/vertex/VertexConsumer;)V"))
    private void liquidglass$vertices(GuiElementRenderState state, VertexConsumer consumer, Operation<Void> original) {
        if (state instanceof GlassQuad q) q.buildVertices(consumer, liquidglass$background.cohesion.add(q, liquidglass$range));
        else original.call(state, consumer);
    }

    @Inject(method = "prepare", at = @At("RETURN"))
    private void liquidglass$upload(CallbackInfo ci) {
        if (liquidglass$background != null) liquidglass$background.cohesion.upload();
    }

    @Inject(method = "prepare", at = @At("HEAD"))
    private void liquidglass$begin(CallbackInfo ci) {
        liquidglass$starts.clear();
        liquidglass$foreground.clear();
        liquidglass$downsample.clear();
        liquidglass$panels.clear();
    }

    @WrapOperation(method = "addElementToMesh", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/state/gui/GuiElementRenderState;textureSetup()Lnet/minecraft/client/gui/render/TextureSetup;"))
    private TextureSetup liquidglass$texture(GuiElementRenderState state, Operation<TextureSetup> original) {
        if (!(state instanceof GlassQuad q)) return original.call(state);
        var renderer = Minecraft.getInstance().gameRenderer;
        var main = renderer.mainRenderTarget();
        int scale = renderer.gameRenderState().windowRenderState.guiScale;
        if (liquidglass$background == null || !liquidglass$background.matches(main, scale)) {
            if (liquidglass$background != null) liquidglass$background.close();
            liquidglass$background = new GlassBackdrop(main, scale);
        }
        return q.readsForeground()?liquidglass$background.foreground(q.needsDownsample()):liquidglass$background.textures;
    }

    @Inject(method = "addElementToMesh", at = @At("HEAD"))
    private void liquidglass$splitBeforeIsolated(GuiElementRenderState state, CallbackInfo ci) {
        // Force a fresh Draw batch so back-to-back CAPSULE quads never merge and skip foreground capture.
        if (state instanceof GlassQuad q && q.isolatesBatch()) previousDraw = null;
    }

    @Inject(method = "addElementToMesh", at = @At("RETURN"))
    private void liquidglass$record(GuiElementRenderState state, CallbackInfo ci) {
        if (state instanceof GlassQuad q) {
            int index = draws.size()-1;
            liquidglass$starts.set(index);
            if (q.readsForeground()) liquidglass$foreground.set(index);
            if (q.fraction()==GlassQuad.PANEL || q.fraction()==GlassQuad.POPUP) liquidglass$panels.set(index);
            if (q.needsDownsample()) liquidglass$downsample.set(index);
            if (q.isolatesBatch()) previousDraw = null;
        }
    }

    // Keep one backdrop per vanilla blur range. A travelling lens, a panel or a page wave
    // needs another pass boundary, after the text it refracts has actually been drawn.
    @WrapMethod(method = "executeDrawRange")
    private void liquidglass$split(Supplier<String> label, RenderTarget target, GpuBufferSlice transforms,
                                   int start, int end, Operation<Void> draw) {
        int first = liquidglass$starts.nextSetBit(start);
        if (first >= start && first < end) {
            if (first > start) draw.call(label, target, transforms, start, first);
            liquidglass$background.capture(target);
            start = first;
        }
        for (int i=liquidglass$foreground.nextSetBit(start); i>=0 && i<end; i=liquidglass$foreground.nextSetBit(i+1)) {
            if (i>start) draw.call(label,target,transforms,start,i);
            boolean panel=liquidglass$panels.get(i);
            if (panel) liquidglass$background.capture(target);
            liquidglass$background.captureForeground(target,liquidglass$downsample.get(i));
            start=i;
            if (panel) {
                // Clip the zooming list against the finished glass, preserving its shadow.
                draw.call(label,target,transforms,i,i+1);
                liquidglass$background.savePanel(target);
                start=i+1;
            }
        }
        if (start<end) draw.call(label, target, transforms, start, end);
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void liquidglass$close(CallbackInfo ci) {
        if (liquidglass$background != null) liquidglass$background.close();
    }
}
