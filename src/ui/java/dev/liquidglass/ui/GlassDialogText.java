package dev.liquidglass.ui;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.AbstractTextAreaWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Message of a dialog. Vanilla's FittingMultiLineTextWidget is not reused because its inner label ignores the alpha
 * of the outer widget, so the text would not fade in together with the pane.
 */
final class GlassDialogText extends AbstractTextAreaWidget {
    // extractWidgetRenderState clips one unit off every side. The padding keeps that off the first glyph column.
    private static final int INSET = 2;
    static final int LINE = 10;
    private List<FormattedCharSequence> lines = List.of();

    GlassDialogText() {
        super(0, 0, 0, 0, Component.empty(), AbstractScrollArea.defaultSettings(LINE), false, false);
    }

    /** Wraps the message to the given text width and returns the height needed to show all of it. */
    int wrap(Font font, Component message, int textWidth) {
        setMessage(message);
        lines = message.getString().isBlank() ? List.of() : font.split(message, textWidth);
        return lines.isEmpty() ? 0 : contentHeight();
    }

    void place(int textX, int y, int textWidth, int height) {
        setRectangle(textWidth + 2 * INSET, height, textX - INSET, y);
        setVisible(height > 0);
        // Only text that scrolls takes focus or clicks. Otherwise Tab would stop on something that does nothing.
        active = height > 0 && scrollable();
        refreshScrollAmount();
    }

    @Override public void extractWidgetRenderState(GuiGraphicsExtractor gui) {
        super.extractWidgetRenderState(gui);
        // The vanilla frame is off so short messages sit directly on the pane; draw a focus outline only when
        // keyboard navigation lands on scrollable text so Tab focus remains visible.
        if (active && isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard()) {
            int color = Math.round(alpha * 255) << 24 | (GlassUi.dark() ? 0x0091ff : 0x0088ff);
            int x0 = getX(), y0 = getY(), x1 = getRight(), y1 = getBottom();
            gui.fill(x0, y0, x1, y0 + 1, color);
            gui.fill(x0, y1 - 1, x1, y1, color);
            gui.fill(x0, y0 + 1, x0 + 1, y1 - 1, color);
            gui.fill(x1 - 1, y0 + 1, x1, y1 - 1, color);
        }
    }

    @Override protected int innerPadding() { return INSET; }
    @Override protected int getInnerHeight() { return lines.size() * LINE; }

    @Override protected void extractContents(GuiGraphicsExtractor gui) {
        var out = gui.textRendererForWidget(this, isHovered()
            ? GuiGraphicsExtractor.HoveredTextEffects.TOOLTIP_ONLY : GuiGraphicsExtractor.HoveredTextEffects.NONE);
        GlassUi.withDialogText(GlassUi.lightPanel() ? 0x424752 : 0xd6dae2, true, () -> {
            for (int i = 0; i < lines.size(); i++) {
                int y = getInnerTop() + i * LINE;
                if (withinContentAreaTopBottom(y, y + LINE)) out.accept(getInnerLeft(), y, lines.get(i));
            }
        });
    }

    @Override protected void updateWidgetNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, getMessage());
    }
}
