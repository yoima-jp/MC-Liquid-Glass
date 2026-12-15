package dev.liquidglass.ui;

import dev.liquidglass.GlassMotion;
import org.spongepowered.asm.mixin.Unique;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Checkbox.class)
abstract class CheckboxMixin {
    @Unique private final GlassMotion liquidglass$motion = new GlassMotion();
    @Redirect(method = "extractContents", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIIII)V"))
    private void liquidglass$box(GuiGraphicsExtractor gui, GuiPipeline pipeline, Identifier sprite,
                                  int x, int y, int width, int height, int color) {
        var box = (Checkbox)(Object)this;
        var screen = net.minecraft.client.Minecraft.getInstance().gui.screen();
        liquidglass$motion.toggle(gui,x,y,height,true,screen!=null && screen.isDragging() && box.isFocused(),
            box.selected()?1:0,false,box.getAlpha()*(box.isActive()?1:0.4f));
        if (box.isHighlighted()) gui.fill(x+4,y+height-2,x+width-4,y+height-1,0xff76d0ff);
    }
}
