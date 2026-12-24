package dev.liquidglass.ui.mixin;

import dev.liquidglass.ui.GlassUi;
import dev.liquidglass.ui.RecipeBookAnimHook;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.recipebook.OverlayRecipeComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.RecipeBookMenu;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Slides the crafting/inventory container smoothly with a damped spring in sync with the
 * RecipeBook's Liquid Glass Menu open/close animation, and keeps the toggle button anchor bound.
 */
@Mixin(AbstractRecipeBookScreen.class)
abstract class AbstractRecipeBookScreenMixin<T extends RecipeBookMenu> extends AbstractContainerScreen<T> {
    @Shadow @Final private RecipeBookComponent<?> recipeBookComponent;
    @Shadow protected abstract ScreenPosition getRecipeBookButtonPosition();

    @Unique private final GlassUi.Spring liquidglass$slideX = new GlassUi.Spring();
    @Unique private boolean liquidglass$slideInitialized;
    @Unique private AbstractWidget liquidglass$toggleButton;
    @Unique private int liquidglass$targetLeftPos;

    protected AbstractRecipeBookScreenMixin(T menu, Inventory inv, Component title) {
        super(menu, inv, title);
    }

    @Unique
    private int liquidglass$computeTargetLeftPos() {
        boolean open = recipeBookComponent instanceof RecipeBookAnimHook hook
            ? hook.liquidglass$isEffectivelyOpen()
            : recipeBookComponent.isVisible();
        if (open && !recipeBookComponent.isWidthTooNarrow()) {
            return 177 + (width - imageWidth - 200) / 2;
        }
        return (width - imageWidth) / 2;
    }

    @Inject(method = "init", at = @At("RETURN"))
    private void liquidglass$onInit(CallbackInfo ci) {
        liquidglass$toggleButton = null;
        for (var child : children()) {
            if (child instanceof Button btn && btn.getClass().getName().endsWith("$RecipeBookToggleButton")) {
                liquidglass$toggleButton = btn;
                break;
            }
        }
        if (recipeBookComponent instanceof RecipeBookAnimHook hook) {
            hook.liquidglass$bindAnchor(liquidglass$toggleButton);
            hook.liquidglass$syncInitialState();
        }
        liquidglass$targetLeftPos = liquidglass$computeTargetLeftPos();
        leftPos = liquidglass$targetLeftPos;
        liquidglass$slideX.place(leftPos);
        liquidglass$slideInitialized = true;
        super.updateScreenPositions();
        if (liquidglass$toggleButton != null) {
            ScreenPosition pos = getRecipeBookButtonPosition();
            liquidglass$toggleButton.setPosition(pos.x(), pos.y());
        }
    }

    @Inject(method = "updateScreenPositions", at = @At("HEAD"), cancellable = true)
    private void liquidglass$captureSlideTarget(CallbackInfo ci) {
        liquidglass$targetLeftPos = liquidglass$computeTargetLeftPos();
        if (!liquidglass$slideInitialized) {
            leftPos = liquidglass$targetLeftPos;
            liquidglass$slideX.place(leftPos);
            liquidglass$slideInitialized = true;
            super.updateScreenPositions();
            ci.cancel();
            return;
        }
        super.updateScreenPositions();
        ci.cancel();
    }

    // On narrow screens, show the container underneath while the recipe book animates open/closed
    // so the panel visibly emerges from and retracts back into the toggle button.
    @Redirect(method = "extractRenderState", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/screens/recipebook/RecipeBookComponent;isWidthTooNarrow()Z"))
    private boolean liquidglass$keepContainerVisibleDuringNarrowMotion(RecipeBookComponent<?> book) {
        if (!book.isWidthTooNarrow()) return false;
        if (book instanceof RecipeBookAnimHook hook && hook.liquidglass$isAnimating()) {
            return false;
        }
        return true;
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void liquidglass$stepContainerSlide(GuiGraphicsExtractor gui, CallbackInfo ci) {
        if (!liquidglass$slideInitialized) return;
        liquidglass$targetLeftPos = liquidglass$computeTargetLeftPos();
        double cur = liquidglass$slideX.follow(liquidglass$targetLeftPos, 2 * Math.PI / 0.42, 0.88);
        int nextLeft = (int) Math.round(cur);
        if (nextLeft != leftPos) {
            leftPos = nextLeft;
            super.updateScreenPositions();
        }
        if (liquidglass$toggleButton != null) {
            ScreenPosition pos = getRecipeBookButtonPosition();
            liquidglass$toggleButton.setPosition(pos.x(), pos.y());
        }
    }

    // Before vanilla, which hides the whole book on narrow windows. The variants overlay closes first.
    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void liquidglass$escLeavesSearch(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (event.isEscape() && recipeBookComponent instanceof RecipeBookAnimHook hook && hook.liquidglass$isEffectivelyOpen()
            && !liquidglass$variantsOpen() && hook.liquidglass$exitSearch()) {
            cir.setReturnValue(true);
        }
    }

    @Unique
    private boolean liquidglass$variantsOpen() {
        return recipeBookComponent.children().stream()
            .anyMatch(child -> child instanceof OverlayRecipeComponent overlay && overlay.isVisible());
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (recipeBookComponent.isVisible() && recipeBookComponent.mouseReleased(event)) {
            return true;
        }
        return super.mouseReleased(event);
    }

    // Screen offers the wheel only to the first child under the pointer. On narrow windows that can be a slot
    // covered by the recipe book.
    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        return recipeBookComponent.isVisible() && recipeBookComponent.mouseScrolled(x, y, scrollX, scrollY)
            || super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override
    public void removed() {
        if (recipeBookComponent instanceof RecipeBookAnimHook hook && hook.liquidglass$isClosing()) {
            hook.liquidglass$finishClosingImmediately();
        }
        super.removed();
    }
}
