package dev.liquidglass.mixin;

import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(GuiGraphicsExtractor.class)
public interface GuiAccess {
    @Accessor("guiRenderState")
    GuiRenderState liquidglass$state();

    @Invoker("createDefaultTextParameters")
    ActiveTextCollector.Parameters liquidglass$poseAndClip(float opacity);
}
