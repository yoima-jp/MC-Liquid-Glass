package dev.liquidglass.ui.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.liquidglass.GlassMotion;
import dev.liquidglass.api.Glass;
import dev.liquidglass.ui.GlassUi;
import dev.liquidglass.ui.MouseState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Checkbox.class)
abstract class CheckboxMixin extends AbstractButton {
    @Shadow @Final @Mutable private MultiLineTextWidget textWidget;
    @Shadow public abstract int adjustWidth(int maxWidth, Font font);
    @Shadow private int getAdjustedHeight(Font font) { return 0; }
    @Shadow private static int getDefaultWidth(Component message, Font font) { return 0; }
    @Unique private final GlassMotion liquidglass$motion = new GlassMotion();
    @Unique private Font liquidglass$originalFont;
    @Unique private Font liquidglass$widthFont;
    @Unique private Font liquidglass$appliedFont;
    @Unique private int liquidglass$maxWidth;
    @Unique private boolean liquidglass$unconstrained;
    @Unique private boolean liquidglass$syncing;

    protected CheckboxMixin(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void liquidglass$captureFont(int x, int y, int maxWidth, Component message, Font font,
                                         boolean selected, Checkbox.OnValueChange onValueChange, CallbackInfo ci) {
        liquidglass$originalFont = font;
        liquidglass$widthFont = font;
        liquidglass$appliedFont = font;
        liquidglass$maxWidth = maxWidth;
        liquidglass$unconstrained = !GlassUi.checkboxExplicitMaxWidth();
        // Sync immediately at construction so layouts like WarningScreen center using the active font's width.
        liquidglass$syncFont();
    }

    @WrapMethod(method = "overflowsRowLimit")
    private boolean liquidglass$wrapOverflowsRowLimit(Font font, Operation<Boolean> original) {
        // Check row overflow with the active rendered font so Checkbox.Builder#build() attaches tooltips accurately.
        return original.call(liquidglass$appliedFont != null ? liquidglass$appliedFont : font);
    }

    @WrapMethod(method = "adjustWidth")
    private int liquidglass$wrapAdjustWidth(int maxWidth, Font font, Operation<Integer> original) {
        if (liquidglass$syncing || liquidglass$originalFont == null) {
            return original.call(maxWidth, font);
        }
        // Track external resize calls (e.g. TelemetryInfoScreen) and respect caller-supplied font when no custom font is active.
        liquidglass$maxWidth = maxWidth;
        liquidglass$widthFont = font;
        liquidglass$unconstrained = false;
        boolean custom = Glass.hasCustomFont();
        Font target = custom ? GlassUi.font() : liquidglass$originalFont;
        if (target != null && target != liquidglass$appliedFont) {
            liquidglass$appliedFont = target;
            textWidget = new MultiLineTextWidget(getMessage(), target);
            textWidget.setMaxRows(2);
        }
        Font measureFont = custom ? GlassUi.font() : font;
        liquidglass$syncing = true;
        try {
            int result = original.call(maxWidth, measureFont);
            setHeight(getAdjustedHeight(measureFont));
            return result;
        } finally {
            liquidglass$syncing = false;
        }
    }

    @Unique
    private Font liquidglass$syncFont() {
        boolean custom = Glass.hasCustomFont();
        Font target = custom ? GlassUi.font() : liquidglass$originalFont;
        if (target == null) return Minecraft.getInstance().font;
        if (target == liquidglass$appliedFont) return target;
        liquidglass$appliedFont = target;
        textWidget = new MultiLineTextWidget(getMessage(), target);
        textWidget.setMaxRows(2);
        // Reuse Checkbox's own width/height formulas against the latest maxWidth so wrapping and hit bounds stay aligned.
        Font measureFont = custom ? target : (liquidglass$widthFont != null ? liquidglass$widthFont : target);
        int cap = liquidglass$unconstrained ? getDefaultWidth(getMessage(), measureFont) : liquidglass$maxWidth;
        liquidglass$syncing = true;
        try {
            setWidth(adjustWidth(cap, measureFont));
            setHeight(getAdjustedHeight(measureFont));
        } finally {
            liquidglass$syncing = false;
        }
        return target;
    }

    @WrapMethod(method = "extractContents")
    private void liquidglass$wrapContents(GuiGraphicsExtractor gui, Operation<Void> original) {
        Font target = liquidglass$syncFont();
        // Keep RenderingTextCollector aligned with target (whether Glass custom font or caller-supplied Font).
        GlassUi.withVanillaGlassFont(target, () -> original.call(gui));
    }

    @Redirect(method = "extractContents", at = @At(value = "FIELD",
        target = "Lnet/minecraft/client/Minecraft;font:Lnet/minecraft/client/gui/Font;"))
    private Font liquidglass$boxFont(Minecraft mc) {
        return liquidglass$appliedFont != null ? liquidglass$appliedFont : mc.font;
    }

    @Redirect(method = "extractContents", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIIII)V"))
    private void liquidglass$box(GuiGraphicsExtractor gui, GuiPipeline pipeline, Identifier sprite,
                                  int x, int y, int width, int height, int color) {
        if (!dev.liquidglass.ui.GlassUiConfig.buttonsEnabled()) { gui.blitSprite(pipeline, sprite, x, y, width, height, color); return; }
        var box = (Checkbox)(Object)this;
        float opacity = box.getAlpha()*(box.isActive()?1:0.4f);
        // This glass refracts the scene behind the pane, not the pane itself. Over a dark scene it would be a black
        // spot on a light dialog and look ticked, whatever its tint. A plain box is used there instead.
        if (GlassUi.dialogText() != null && GlassUi.lightPanel()) GlassUi.plainCheckbox(gui, x, y, height, box.selected(), opacity);
        else liquidglass$motion.toggle(gui,x,y,height,true,MouseState.isLeftDown() && box.isHovered() && box.isFocused(),
            box.selected()?1:0,false,opacity);
        if (box.isHighlighted()) gui.fill(x+4,y+height-2,x+width-4,y+height-1,0xff76d0ff);
    }
}
