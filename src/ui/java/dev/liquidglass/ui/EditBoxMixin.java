package dev.liquidglass.ui;

import dev.liquidglass.api.Glass;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(EditBox.class)
abstract class EditBoxMixin {
    @Redirect(method = "extractWidgetRenderState", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void liquidglass$field(GuiGraphicsExtractor gui, GuiPipeline pipeline, Identifier sprite,
                                    int x, int y, int width, int height) {
        Glass.layer(gui,x,y,width,height);
        if (((EditBox)(Object)this).isFocused()) gui.fill(x+6,y+height-2,x+width-6,y+height-1,0xff76d0ff);
    }
}
