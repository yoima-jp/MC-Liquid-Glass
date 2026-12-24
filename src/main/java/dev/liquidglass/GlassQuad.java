package dev.liquidglass;

import dev.liquidglass.api.GlassStyle;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.ApiStatus;
import org.joml.Matrix3x2fc;

/** Internal implementation, not public API. May change without notice; use {@code dev.liquidglass.api} instead. */
@ApiStatus.Internal
public record GlassQuad(ScreenRectangle rect, Matrix3x2fc pose, ScreenRectangle scissorArea, ScreenRectangle bounds,
                        int mouseX, int mouseY, float fraction, float stretch, float press,
                        float pullX, float pullY, float scaleX, float scaleY,
                        float hoverX, float hoverY, float lightX, float lightY, float light, float glow,
                        float spread, float grow, float opacity, GlassStyle style) implements GuiElementRenderState {
    public static final GuiPipeline PIPELINE = GuiPipeline.of(() -> {
        var shader = Identifier.fromNamespaceAndPath("liquidglass", "core/glass");
        var format = VertexFormat.builder(0)
            .addAttribute("Position", GpuFormat.RGB32_FLOAT)
            .addAttribute("Color", GpuFormat.RGBA8_UNORM)
            .addAttribute("UV0", GpuFormat.RG32_FLOAT)
            .addAttribute("UV1", GpuFormat.RG16_SINT)
            .addAttribute("UV2", GpuFormat.RG16_SINT)
            .addAttribute("UV3", GpuFormat.RG32_FLOAT)
            .addAttribute("Normal", GpuFormat.RGBA8_SNORM)
            .addAttribute("LineWidth", GpuFormat.R32_FLOAT).build();
        return RenderPipeline.builder().withLocation(shader)
            .withVertexShader(shader).withFragmentShader(shader)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1_SAMPLER2)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA))
            .withPrimitiveTopology(PrimitiveTopology.QUADS).withVertexBinding(0, format).build();
    });

    public static final int TAB_BAR_LENS = -26;
    public static final int CAPSULE = -25;
    public static final int TEXT_LENS = -24;
    public static final int FIELD = -21;
    public static final int ACCORDION = -18;
    public static final int POPUP = -17;
    public static final int BADGE = -15;
    public static final int PANEL = -16;
    public static final int SOFTEN = -14;
    public static final int GATHER = -9;
    public static final int PANE = -6;
    public static final int CONFIRM = -5;
    public static final int LAYER = -2;
    public static final int TAB_LENS = -10;
    public boolean needsDownsample() {
        return fraction==GATHER || fraction==PANE || fraction==ACCORDION || fraction==PANEL ||
            fraction==POPUP || (fraction<=FIELD && fraction>FIELD-2);
    }

    public boolean readsForeground() {
        return needsDownsample() || fraction==LAYER || fraction==CONFIRM || fraction==BADGE ||
            fraction==SOFTEN || fraction==TAB_LENS || fraction==TEXT_LENS || fraction==CAPSULE || fraction==TAB_BAR_LENS;
    }

    /** Floating capsules split the draw batch so consecutive capsules each capture the live foreground without overwriting scene. */
    public boolean isolatesBatch() {
        return fraction==CAPSULE;
    }

    public static boolean strongRefraction;

    @Override public GuiPipeline pipeline() { return PIPELINE; }
    @Override public TextureSetup textureSetup() { return TextureSetup.noTexture(); }

    @Override
    public void buildVertices(VertexConsumer consumer) {
        buildVertices(consumer, -1);
    }

    public void buildVertices(VertexConsumer consumer, int row) {
        vertex(consumer, -1, -1, row);
        vertex(consumer, -1, 1, row);
        vertex(consumer, 1, 1, row);
        vertex(consumer, 1, -1, row);
    }

    private void vertex(VertexConsumer consumer, int sx, int sy, int row) {
        float hx = rect.width() * 0.5f, hy = rect.height() * 0.5f;
        // Padding only affects shading. Keep the original bounds for vanilla GUI layer sorting.
        float x = rect.left() + pullX + hx + sx * (hx * Math.max(1, scaleX) + hy);
        float y = rect.top() + pullY + hy + sy * (2.5f * hy);
        if (fraction==POPUP) {
            // The anchor and the expanding list share one distance field, including the gap.
            x += sx * (Math.max(0, Math.abs(lightX)+grow-hx)+16);
            y += sy * (Math.abs(lightY)+scaleY+16);
        }
        var position = pose.transformPosition(x, y, new org.joml.Vector2f());
        // GUI depth is fixed in glass.vsh. Carry the style in the same unused Z lane
        // as the neighbour row. The bias keeps all bit patterns finite and normal.
        // The sign bit changes no exponent bits and leaves the API multiplier intact.
        int modeCode = (style.mode() == GlassStyle.Mode.CLEAR && style.clearPanels()) ? 3 : style.mode().ordinal();
        int bits = (strongRefraction ? Integer.MIN_VALUE : 0)
            | (row+1) | (modeCode<<11) | (Math.round(style.tint()*100)<<13)
            | (Math.round(style.refraction()*10)<<20) | (Math.round(style.shadow()*10)<<25);
        consumer.addVertex(position.x, position.y, Float.intBitsToFloat(0x20000000+bits))
            .setColor(channel(press), channel(hoverX), channel(hoverY), Math.round(opacity * 255))
            .setUv(sx * hx, sy * hy).setUv1(mouseX, mouseY)
            .setUv2(Math.round(lightX * 16), Math.round(lightY * 16))
            // A negative first component identifies button stretch instead of slider motion.
            .setUv3(fraction == -1 ? -scaleX : fraction, fraction == TAB_LENS ? stretch : fraction < 0 ? scaleY : stretch)
            // Flat GUI quads have no geometric normals. Use those channels for the three light springs.
            .setNormal(light, (Math.round(glow * 42) + 0.5f) / 127, spread)
            .setLineWidth(grow);
    }

    private static int channel(float value) {
        return Math.clamp(Math.round(value * 128) + 48, 0, 255);
    }
}
