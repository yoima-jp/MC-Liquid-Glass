package dev.liquidglass;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.ApiStatus;

/** Internal implementation, not public API. May change without notice; use {@code dev.liquidglass.api} instead. */
@ApiStatus.Internal
public final class GlassBackdrop implements AutoCloseable {
    private static final Identifier FILTER = Identifier.fromNamespaceAndPath("liquidglass", "core/downsample");
    private static final RenderPipeline DOWNSAMPLE = RenderPipeline.builder().withLocation(FILTER)
        .withVertexShader("core/screentriangle").withFragmentShader(FILTER)
        .withBindGroupLayout(BindGroupLayouts.IN_SAMPLER)
        .withColorTargetState(ColorTargetState.DEFAULT).withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build();

    private final TextureTarget scene, intermediate, reflection;
    private TextureTarget live;
    private TextureSetup lensTextures, reducedTextures;
    public final TextureSetup textures;
    public final Cohesion cohesion = new Cohesion();

    public GlassBackdrop(RenderTarget main, int guiScale) {
        var format = main.getColorTexture().getFormat();
        scene = new TextureTarget("Liquid Glass", main.width, main.height, format, null);
        intermediate = new TextureTarget("Glass reduction", Math.max(1, main.width / 4), Math.max(1, main.height / 4), format, null);
        // The upstream rim samples a mip covering 24 CSS pixels. One GUI unit equals two CSS pixels.
        int patch = 12 * guiScale;
        reflection = new TextureTarget("Glass reflection", Math.max(1, main.width / patch), Math.max(1, main.height / patch), format, null);
        var linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        textures = new TextureSetup(scene.getColorTextureView(), reflection.getColorTextureView(), cohesion.view,
            linear, linear, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
    }

    public boolean matches(RenderTarget main, int guiScale) {
        return scene.width == main.width && scene.height == main.height
            && reflection.width == Math.max(1, main.width / (12 * guiScale));
    }

    public void capture(RenderTarget main) {
        scene.copyColorFrom(main);
        downsample(scene, intermediate);
        downsample(intermediate, reflection);
    }

    // A separate attachment keeps the pre-widget scene intact for the rest of the GUI pass.
    public TextureSetup foreground(boolean reduced) {
        if (live==null) {
            live = new TextureTarget("Glass foreground", scene.width, scene.height, scene.getColorTexture().getFormat(), null);
            var linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            lensTextures = new TextureSetup(live.getColorTextureView(),reflection.getColorTextureView(),
                scene.getColorTextureView(),linear,linear,linear);
            reducedTextures = new TextureSetup(live.getColorTextureView(),intermediate.getColorTextureView(),
                scene.getColorTextureView(),linear,linear,linear);
        }
        return reduced ? reducedTextures : lensTextures;
    }

    public void savePanel(RenderTarget target) {
        scene.copyColorFrom(target);
    }

    public void captureForeground(RenderTarget target,boolean reduced) {
        live.copyColorFrom(target);
        if (reduced) downsample(live,intermediate);
    }

    private static void downsample(RenderTarget from, RenderTarget to) {
        try (var pass = RenderSystem.getDevice().createCommandEncoder()
                .createRenderPass(() -> "Liquid Glass reflection", RenderPassLayouts.COLOR_ONLY, to.getColorTextureView())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(DOWNSAMPLE, pass.activeSubpass()));
            pass.setUniform("InSampler", from.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            pass.draw(3, 1, 0, 0);
        }
    }

    @Override public void close() {
        if (live!=null) live.destroyBuffers();
        cohesion.close();
        scene.destroyBuffers();
        intermediate.destroyBuffers();
        reflection.destroyBuffers();
    }
}
