package dev.liquidglass.ui.mixin;

import dev.liquidglass.api.GlassTabBar;
import dev.liquidglass.ui.GlassUi;
import dev.liquidglass.ui.GlassUiConfig;
import dev.liquidglass.ui.RecipeBookPageHook;
import dev.liquidglass.ui.RecipeScrollGrid;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractContainerWidget;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeBookPage;
import net.minecraft.client.gui.screens.recipebook.RecipeButton;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.client.gui.screens.recipebook.SlotSelectTime;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Makes room for the bottom bar of the Recipe Book: either pages with their controls in the header, which the search box
 * has left, or one grid that scrolls behind the bar. See {@link RecipeBookPageHook.Layout}.
 */
@Mixin(RecipeBookPage.class)
abstract class RecipeBookPageMixin extends AbstractContainerWidget implements RecipeBookPageHook {
    @Shadow @Final private List<RecipeButton> buttons;
    @Shadow @Final private List<AbstractWidget> children;
    @Shadow private Minecraft minecraft;
    @Shadow private List<RecipeCollection> recipeCollections;
    @Shadow private int totalPages;
    @Shadow private int currentPage;
    @Shadow private boolean isFiltering;
    @Shadow private AbstractWidget recipeGridWidget;
    @Shadow private ImageButton backButton;
    @Shadow private ImageButton forwardButton;

    @Unique private Layout liquidglass$layout = Layout.VANILLA;
    @Unique private Supplier<RecipeButton> liquidglass$buttonFactory;
    @Unique private RecipeScrollGrid liquidglass$scrollGrid;
    @Unique private boolean liquidglass$resetScroll;

    protected RecipeBookPageMixin(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Override
    public Layout liquidglass$layout() {
        return liquidglass$layout;
    }

    @Override
    public boolean liquidglass$showsPageControls() {
        return liquidglass$layout == Layout.PAGED && totalPages > 1;
    }

    @Override
    public void liquidglass$bindTabs(GlassTabBar tabs) {
        if (liquidglass$scrollGrid != null) liquidglass$scrollGrid.bindTabs(tabs);
    }

    @Override
    public void liquidglass$requestScrollReset() {
        liquidglass$resetScroll = true;
    }

    @Override
    public void liquidglass$freezeScroll() {
        if (liquidglass$scrollGrid != null) liquidglass$scrollGrid.freezeScroll();
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void liquidglass$keepButtonFactory(RecipeBookComponent<?> parent, SlotSelectTime slotSelectTime,
                                               RecipeBookComponent.RecipePlacer recipePlacer,
                                               Predicate<RecipeButton> tryOpenOverlay, CallbackInfo ci) {
        liquidglass$buttonFactory = () -> new RecipeButton(slotSelectTime, recipePlacer, tryOpenOverlay);
    }

    @Inject(method = "init", at = @At("HEAD"))
    private void liquidglass$chooseLayout(Minecraft minecraft, CallbackInfo ci) {
        liquidglass$layout = !GlassUiConfig.buttonsEnabled() ? Layout.VANILLA
            : GlassUiConfig.recipeBookScrollEnabled() ? Layout.SCROLL : Layout.PAGED;
        // The grid is taller than vanilla's page (126), and clicks outside the page never reach it.
        setHeight(liquidglass$layout == Layout.SCROLL ? RecipeScrollGrid.VIEW_HEIGHT : 126);
    }

    @ModifyConstant(method = "init", constant = @Constant(intValue = 31))
    private int liquidglass$pageY(int y) {
        return switch (liquidglass$layout) {
            case VANILLA -> y;
            case PAGED -> 26;
            case SCROLL -> 25;
        };
    }

    // The arrows and the text between them stay clear of the filter switch, which starts at 99.
    @ModifyConstant(method = "init", constant = @Constant(intValue = 106))
    private int liquidglass$arrowY(int y) {
        return liquidglass$layout == Layout.VANILLA ? y : -19;
    }

    @ModifyConstant(method = "init", constant = @Constant(intValue = 27))
    private int liquidglass$backX(int x) {
        return liquidglass$layout == Layout.VANILLA ? x : 11;
    }

    @ModifyConstant(method = "init", constant = @Constant(intValue = 82))
    private int liquidglass$forwardX(int x) {
        return liquidglass$layout == Layout.VANILLA ? x : 70;
    }

    // Containers only pass a click on to children under the pointer, and the header lies above this widget.
    @Override
    protected boolean areCoordinatesInRectangle(double x, double y) {
        return super.areCoordinatesInRectangle(x, y) || liquidglass$layout == Layout.PAGED
            && (backButton.isMouseOver(x, y) || forwardButton.isMouseOver(x, y));
    }

    @Inject(method = "init", at = @At("RETURN"))
    private void liquidglass$applyLayout(Minecraft minecraft, CallbackInfo ci) {
        if (liquidglass$layout != Layout.SCROLL) {
            liquidglass$scrollGrid = null;
            return;
        }
        // Reused when the window is resized or the book is reopened, which keeps the scroll position.
        if (liquidglass$scrollGrid == null) {
            liquidglass$scrollGrid = new RecipeScrollGrid(liquidglass$buttonFactory, (button, collection) -> button.update(
                collection, isFiltering, (RecipeBookPage) (Object) this, SlotDisplayContext.fromLevel(this.minecraft.level)));
        }
        liquidglass$scrollGrid.setPosition(getX(), getY());
        // Drops the page arrows as well.
        children.clear();
        children.add(liquidglass$scrollGrid);
        // Vanilla's setRecipeGridActive and focusRecipeButton work on this field.
        recipeGridWidget = liquidglass$scrollGrid;
    }

    @Inject(method = "updateCollections", at = @At("HEAD"), cancellable = true)
    private void liquidglass$updateScrollGrid(List<RecipeCollection> collections, boolean resetPage, boolean filtering,
                                              CallbackInfo ci) {
        if (liquidglass$layout != Layout.SCROLL) return;
        boolean reset = resetPage || filtering != isFiltering || liquidglass$resetScroll;
        liquidglass$resetScroll = false;
        recipeCollections = collections;
        isFiltering = filtering;
        totalPages = 1;
        currentPage = 0;
        liquidglass$scrollGrid.setRecipes(collections, reset);
        ci.cancel();
    }

    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"), cancellable = true)
    private void liquidglass$render(GuiGraphicsExtractor gui, CallbackInfo ci) {
        if (liquidglass$layout == Layout.VANILLA) return;
        if (liquidglass$showsPageControls()) {
            // Vanilla's white text cannot be read on the light frosted panel.
            GlassUi.centered(gui, GlassUi.font(), Component.translatable("gui.recipebook.page", currentPage + 1, totalPages),
                (backButton.getX() + forwardButton.getRight()) / 2, getY() - 15, GlassUi.panelText());
        }
        for (AbstractWidget child : children) child.extractRenderState(gui);
        ci.cancel();
    }

    // AbstractScrollArea ignores the wheel unless it scrolls itself and never asks its children.
    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        return liquidglass$layout == Layout.SCROLL
            ? liquidglass$scrollGrid.mouseScrolled(x, y, scrollX, scrollY)
            : super.mouseScrolled(x, y, scrollX, scrollY);
    }
}
