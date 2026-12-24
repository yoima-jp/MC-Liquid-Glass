package dev.liquidglass.ui.mixin;

import dev.liquidglass.ui.*;

import com.mojang.blaze3d.platform.InputConstants;
import dev.liquidglass.api.Glass;
import dev.liquidglass.api.GlassInput;
import dev.liquidglass.mixin.EditBoxAccess;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.TextCursorUtils;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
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
 * Transforms bordered EditBoxes into Liquid Glass inputs with spring-separated clear droplets,
 * and upgrades search EditBoxes across all screens with a magnifier icon, inline Tab/Right
 * autocomplete, Esc-to-clear, and a live Liquid Glass suggestion dropdown.
 */
@Mixin(EditBox.class)
abstract class EditBoxMixin extends AbstractWidget implements SearchBoxHook {
    @Shadow @Final private Font font;
    @Shadow private String value;
    @Shadow private boolean bordered;
    @Shadow private boolean isEditable;
    @Shadow private Component hint;
    @Shadow private int textX;
    @Shadow private int textY;
    @Shadow private int cursorPos;
    @Shadow public abstract void setValue(String value);
    @Shadow public abstract String getValue();
    @Shadow public abstract void moveCursorToEnd(boolean select);

    @Unique private final GlassUi.Spring liquidglass$drop = new GlassUi.Spring();
    @Unique private Font liquidglass$originalFont;
    @Unique private boolean liquidglass$recipeSearch;
    @Unique private int liquidglass$searchHighlight;
    @Unique private String liquidglass$lastQuery = "";
    @Unique private SearchSuggestionProvider.Result liquidglass$cached = SearchSuggestionProvider.Result.EMPTY;
    @Unique private boolean liquidglass$suppressDropdown;

    protected EditBoxMixin(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Override
    public void liquidglass$markAsRecipeSearch() {
        liquidglass$recipeSearch = true;
    }

    @Override
    public void liquidglass$setHighlight(int index) {
        liquidglass$searchHighlight = index;
    }

    @Override
    public void liquidglass$acceptSuggestion(String picked) {
        liquidglass$lastQuery = picked;
        liquidglass$cached = SearchSuggestionProvider.Result.EMPTY;
        liquidglass$suppressDropdown = true;
        setValue(picked);
        moveCursorToEnd(false);
        SearchDropdownOverlay.clearIf((EditBox) (Object) this);
    }

    @Unique
    private boolean liquidglass$isGlassInput() {
        return (Object) this instanceof GlassInput;
    }

    @Override
    public boolean liquidglass$clearSearchOnEscape() {
        if (!GlassUiConfig.inputsEnabled()) return false;
        if (liquidglass$isGlassInput() || !isActive() || !isEditable || !liquidglass$isSearch() || value == null || value.isEmpty()) {
            return false;
        }
        setValue("");
        liquidglass$cached = SearchSuggestionProvider.Result.EMPTY;
        liquidglass$lastQuery = "";
        SearchDropdownOverlay.clearIf((EditBox) (Object) this);
        return true;
    }

    @Unique
    private boolean liquidglass$isSearch() {
        // GlassInput already renders its own Liquid Glass search UI (e.g. inside GlassPopup.Kind.SEARCH).
        if (liquidglass$isGlassInput()) return false;
        // Leave Creative inventory's search box untouched as vanilla.
        if (Minecraft.getInstance().gui.screen() instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen) {
            return false;
        }
        if (liquidglass$recipeSearch) return true;
        if (hint != null) {
            if (hint.getStyle().equals(EditBox.SEARCH_HINT_STYLE)) return true;
            if (hint.getContents() instanceof TranslatableContents tc
                && tc.getKey().toLowerCase(Locale.ROOT).contains("search")) return true;
            String hs = hint.getString().toLowerCase(Locale.ROOT);
            if (hs.contains("search") || hs.contains("検索")) return true;
        }
        Component msg = getMessage();
        if (msg != null) {
            if (msg.getContents() instanceof TranslatableContents tc
                && tc.getKey().toLowerCase(Locale.ROOT).contains("search")) return true;
            String ms = msg.getString().toLowerCase(Locale.ROOT);
            if (ms.contains("search") || ms.contains("検索")) return true;
        }
        return false;
    }

    @Unique
    private boolean liquidglass$hasDropletClear() {
        if (liquidglass$isGlassInput()) return false;
        return (bordered || liquidglass$isSearch()) && isEditable && width >= 56;
    }

    @Unique
    private boolean liquidglass$hasInlineMagnifier() {
        if (liquidglass$isGlassInput()) return false;
        return liquidglass$isSearch() && width >= 52;
    }

    @Unique
    private void liquidglass$syncFont() {
        if (!GlassUiConfig.inputsEnabled()) return;
        if (liquidglass$isGlassInput()) return;
        var access = (EditBoxAccess) this;
        if (liquidglass$originalFont == null) liquidglass$originalFont = access.liquidglass$font();
        boolean glassBox = bordered || liquidglass$isSearch();
        Font target = (glassBox && Glass.hasCustomFont()) ? GlassUi.font() : liquidglass$originalFont;
        if (access.liquidglass$font() != target) {
            access.liquidglass$setFont(target);
            // Reset displayPos to 0 and iterate scrollTo until convergence (EditBoxScrollMixin prevents surrogate splits).
            access.liquidglass$setDisplayPos(0);
            int prev = 0;
            int limit = value != null ? value.length() : 0;
            for (int step = 0; step <= limit; step++) {
                access.liquidglass$scrollTo(cursorPos);
                int cur = access.liquidglass$displayPos();
                if (cur == prev) break;
                if (cur < prev) {
                    access.liquidglass$setDisplayPos(prev);
                    break;
                }
                prev = cur;
            }
            access.liquidglass$updateTextPosition();
        }
    }

    @Unique
    private void liquidglass$refreshSuggestions() {
        String q = value == null ? "" : value;
        if (!q.equals(liquidglass$lastQuery)) {
            liquidglass$lastQuery = q;
            liquidglass$searchHighlight = 0;
            liquidglass$suppressDropdown = false;
            var screen = Minecraft.getInstance().gui.screen();
            liquidglass$cached = SearchSuggestionProvider.query(screen, q, 6);
        }
    }

    @Inject(method = "updateTextPosition", at = @At("RETURN"))
    private void liquidglass$offsetTextForMagnifier(CallbackInfo ci) {
        if (!GlassUiConfig.inputsEnabled()) return;
        if (liquidglass$isGlassInput()) return;
        if (liquidglass$hasInlineMagnifier()) {
            textX += 14;
        } else if (bordered) {
            textX += 3;
        }
    }

    @Inject(method = "getInnerWidth", at = @At("RETURN"), cancellable = true)
    private void liquidglass$adjustInnerWidth(CallbackInfoReturnable<Integer> cir) {
        if (!GlassUiConfig.inputsEnabled()) return;
        if (liquidglass$isGlassInput()) return;
        int inner = cir.getReturnValue();
        if (liquidglass$hasInlineMagnifier()) inner -= 14;
        else if (bordered) inner -= 3;
        if (liquidglass$hasDropletClear() && value != null && !value.isEmpty()) {
            inner -= Math.min(22, height + 2);
        }
        cir.setReturnValue(Math.max(8, inner));
    }

    @Inject(method = "onClick", at = @At("HEAD"), cancellable = true)
    private void liquidglass$clickClearDroplet(MouseButtonEvent event, boolean doubleClick, CallbackInfo ci) {
        if (!GlassUiConfig.inputsEnabled()) return;
        if (liquidglass$isGlassInput()) return;
        liquidglass$syncFont();
        if (liquidglass$hasDropletClear() && value != null && !value.isEmpty() && event.isLeftMouse()) {
            int clearZone = Math.min(22, height + 2);
            if (event.x() >= getRight() - clearZone) {
                setValue("");
                liquidglass$suppressDropdown = false;
                SearchDropdownOverlay.clearIf((EditBox) (Object) this);
                ci.cancel();
            }
        }
    }

    @Inject(method = "onDrag", at = @At("HEAD"))
    private void liquidglass$syncFontOnDrag(MouseButtonEvent event, double dx, double dy, CallbackInfo ci) {
        liquidglass$syncFont();
    }

    @Inject(method = "charTyped", at = @At("HEAD"))
    private void liquidglass$syncFontOnChar(CharacterEvent event, CallbackInfoReturnable<Boolean> cir) {
        liquidglass$syncFont();
    }

    @Inject(method = "insertText", at = @At("HEAD"))
    private void liquidglass$syncFontOnInsert(String text, CallbackInfo ci) {
        liquidglass$syncFont();
    }

    @Inject(method = "setValue", at = @At("HEAD"))
    private void liquidglass$syncFontOnSetValue(String value, CallbackInfo ci) {
        liquidglass$syncFont();
    }

    @Inject(method = "setBordered", at = @At("RETURN"))
    private void liquidglass$syncFontOnBordered(boolean bordered, CallbackInfo ci) {
        liquidglass$syncFont();
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void liquidglass$searchKeys(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (!GlassUiConfig.inputsEnabled()) return;
        liquidglass$syncFont();
        if (!isActive() || !isFocused() || !liquidglass$isSearch()) return;
        liquidglass$refreshSuggestions();

        if (event.key() == InputConstants.KEY_ESCAPE && value != null && !value.isEmpty()) {
            setValue("");
            SearchDropdownOverlay.clearIf((EditBox) (Object) this);
            cir.setReturnValue(true);
            return;
        }

        String completionText = liquidglass$cached.completion().getString();
        if (!completionText.isEmpty() && cursorPos == value.length()
            && (event.key() == InputConstants.KEY_TAB || event.isRight())) {
            liquidglass$acceptSuggestion(value + completionText);
            cir.setReturnValue(true);
            return;
        }

        if (!liquidglass$suppressDropdown && !liquidglass$cached.matches().isEmpty()) {
            int count = Math.min(liquidglass$cached.matches().size(), 5);
            if (event.isDown() || event.isUp()) {
                liquidglass$searchHighlight = Math.floorMod(liquidglass$searchHighlight + (event.isUp() ? -1 : 1), count);
                cir.setReturnValue(true);
                return;
            }
            if ((event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER)
                && liquidglass$searchHighlight >= 0 && liquidglass$searchHighlight < count) {
                String picked = liquidglass$cached.matches().get(liquidglass$searchHighlight).getString();
                if (!picked.equalsIgnoreCase(value)) {
                    liquidglass$acceptSuggestion(picked);
                    cir.setReturnValue(true);
                }
            }
        }
    }

    @Redirect(method = "extractWidgetRenderState", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void liquidglass$field(GuiGraphicsExtractor gui, GuiPipeline pipeline, Identifier sprite,
                                    int x, int y, int width, int height) {
        if (!GlassUiConfig.inputsEnabled()) { gui.blitSprite(pipeline, sprite, x, y, width, height); return; }
        boolean apart = liquidglass$hasDropletClear() && value != null && !value.isEmpty();
        double gap = liquidglass$drop.follow(apart ? 1 : 0, apart ? 5 : 13, apart ? 0.72 : 0.7);
        Glass.droplet(gui, x, y, width, height, gap);

        if (liquidglass$hasInlineMagnifier()) {
            int iconColor = isFocused() ? GlassUi.ink() : GlassUi.fieldMuted(0xff515867);
            GlassUi.searchIcon(gui, font, x + 11, y + height / 2, iconColor);
        }

        if (gap > 0.2) {
            int alpha = (int) (255 * GlassUi.smooth(0.2, 0.8, gap));
            int color = (alpha << 24) | (GlassUi.ink() & 0xffffff);
            int cx = x + width - Math.min(20, height) / 2;
            GlassUi.centered(gui, font, "×", cx, y + (height - 8) / 2, color);
        }
    }

    @Redirect(method = "extractWidgetRenderState", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/components/TextCursorUtils;extractAppendCursor(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIIZ)V"))
    private void liquidglass$verticalCaret(GuiGraphicsExtractor gui, Font font, int x, int y, int color, boolean shadow) {
        if (!GlassUiConfig.inputsEnabled() || liquidglass$isGlassInput()
            || (!bordered && !liquidglass$isSearch())
            || Minecraft.getInstance().gui.screen() instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen) {
            TextCursorUtils.extractAppendCursor(gui, font, x, y, color, shadow);
            return;
        }
        // Replace vanilla's "_" append glyph with a blinking vertical caret matching native desktop/iOS inputs.
        TextCursorUtils.extractInsertCursor(gui, x, y, color, font.lineHeight + 1);
    }

    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"))
    private void liquidglass$borderlessSearchBackdrop(GuiGraphicsExtractor gui, CallbackInfo ci) {
        if (!GlassUiConfig.inputsEnabled()) return;
        if (liquidglass$isGlassInput()) return;
        liquidglass$syncFont();
        if (!isVisible() || bordered || !liquidglass$isSearch()) return;
        int bx = getX() - 3;
        int by = getY() - 3;
        int bw = getWidth() + 6;
        int bh = Math.max(14, getHeight() + 4);
        boolean apart = liquidglass$hasDropletClear() && value != null && !value.isEmpty();
        double gap = liquidglass$drop.follow(apart ? 1 : 0, apart ? 5 : 13, apart ? 0.72 : 0.7);
        Glass.droplet(gui, bx, by, bw, bh, gap);
        if (liquidglass$hasInlineMagnifier()) {
            int iconColor = isFocused() ? GlassUi.ink() : GlassUi.fieldMuted(0xff515867);
            GlassUi.searchIcon(gui, font, bx + 9, by + bh / 2, iconColor);
        }
        if (gap > 0.2) {
            int alpha = (int) (255 * GlassUi.smooth(0.2, 0.8, gap));
            int color = (alpha << 24) | (GlassUi.ink() & 0xffffff);
            GlassUi.centered(gui, font, "×", bx + bw - Math.min(18, bh) / 2, by + (bh - 8) / 2, color);
        }
    }

    @Inject(method = "extractWidgetRenderState", at = @At("RETURN"))
    private void liquidglass$afterRender(GuiGraphicsExtractor gui, CallbackInfo ci) {
        if (!GlassUiConfig.inputsEnabled()) return;
        if (liquidglass$isGlassInput() || !isVisible()) return;
        if (!liquidglass$isSearch()) return;

        if (!isFocused()) {
            SearchDropdownOverlay.clearIf((EditBox) (Object) this);
            return;
        }
        liquidglass$refreshSuggestions();

        // Inline Tab/Right completion pill just like GlassPopup.Kind.SEARCH, preserving Component styles/fonts.
        Component completion = liquidglass$cached.completion();
        if (!completion.getString().isEmpty() && value != null && !value.isEmpty() && cursorPos == value.length()) {
            int endX = textX + font.width(value);
            int maxRight = getRight() - (liquidglass$hasDropletClear() ? Math.min(24, height + 4) : 6);
            if (endX + 4 < maxRight) {
                gui.enableScissor(endX, textY - 2, maxRight, textY + 11);
                int cw = font.width(completion);
                GlassUi.pill(gui, endX, textY - 1, cw + 2, 11, GlassUi.light() ? 0x24000000 : 0x28ffffff);
                gui.text(font, completion, endX + 1, textY, GlassUi.fieldMuted(0xff666d7a), false);
                gui.disableScissor();
            }
        }

        // Show dropdown only while actively typing and when there's a useful suggestion different from exact match.
        boolean exactSingle = liquidglass$cached.matches().size() == 1
            && value != null && liquidglass$cached.matches().getFirst().getString().equalsIgnoreCase(value.trim());
        if (!liquidglass$suppressDropdown && !liquidglass$cached.matches().isEmpty() && !exactSingle) {
            SearchDropdownOverlay.update((EditBox) (Object) this,
                liquidglass$cached.matches(), liquidglass$cached.category(), liquidglass$searchHighlight);
        } else {
            SearchDropdownOverlay.clearIf((EditBox) (Object) this);
        }
    }
}
