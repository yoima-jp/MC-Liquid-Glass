package dev.liquidglass.ui;

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.AbstractTextAreaWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.StringDecomposer;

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
        lines = message.getString().isBlank() ? List.of() : wrapLines(font, message, textWidth);
        return lines.isEmpty() ? 0 : contentHeight();
    }

    /**
     * Replaces Font#split, which knows no break opportunity other than the ASCII space. In Japanese or Chinese text
     * with a spaced Latin name it rewinds to that one space ("「New / World」は…") and leaves most of the line empty.
     * BreakIterator also allows breaks between CJK characters and keeps closing punctuation off the line start.
     */
    static List<FormattedCharSequence> wrapLines(Font font, FormattedText text, int maxWidth) {
        List<Glyph> glyphs = new ArrayList<>();
        boolean[] afterCr = {false};
        // The decomposer resolves component styles and legacy § codes and never splits a surrogate pair.
        StringDecomposer.iterateFormatted(text, Style.EMPTY, (position, style, codePoint) -> {
            if (codePoint == '\n' && afterCr[0]) {
                afterCr[0] = false;
                return true;
            }
            afterCr[0] = codePoint == '\r';
            int normalized = codePoint == '\r' ? '\n' : codePoint;
            // Unrounded, because Font#width rounds up and the error would add up over a line.
            float width = normalized == '\n' ? 0 : font.getSplitter().stringWidth(FormattedCharSequence.codepoint(normalized, style));
            glyphs.add(new Glyph(normalized, style, width));
            return true;
        });
        List<FormattedCharSequence> lines = new ArrayList<>();
        if (glyphs.isEmpty()) return lines;
        int start = 0;
        for (int i = 0; i <= glyphs.size(); i++) {
            if (i < glyphs.size() && glyphs.get(i).codePoint != '\n') continue;
            wrapParagraph(glyphs.subList(start, i), maxWidth, lines);
            start = i + 1;
        }
        return lines;
    }

    private record Glyph(int codePoint, Style style, float width) {
        // Excludes no-break spaces, which have to stay visible and must not end a line.
        boolean space() { return Character.isWhitespace(codePoint); }

        boolean combining() {
            int type = Character.getType(codePoint);
            return type == Character.NON_SPACING_MARK
                || type == Character.COMBINING_SPACING_MARK
                || type == Character.ENCLOSING_MARK;
        }
    }

    private static void wrapParagraph(List<Glyph> glyphs, int maxWidth, List<FormattedCharSequence> lines) {
        BitSet breaks = breakOpportunities(glyphs);
        int size = glyphs.size(), start = 0;
        do {
            int end = size, lastBreak = start;
            float width = 0;
            for (int i = start; i < size; i++) {
                Glyph glyph = glyphs.get(i);
                if (breaks.get(i)) lastBreak = i;
                width += glyph.width;
                // Spaces may hang over the edge: they are dropped if the line ends there.
                if (width > maxWidth && !glyph.space()) {
                    // A word wider than the line is cut where it stops fitting without detaching combining marks
                    // from their base glyph; always take at least one base cluster so narrow windows still finish.
                    if (lastBreak > start) {
                        end = lastBreak;
                    } else {
                        end = i;
                        while (end > start && glyphs.get(end).combining()) end--;
                        if (end == start) {
                            end = start + 1;
                            while (end < size && glyphs.get(end).combining()) end++;
                        }
                    }
                    break;
                }
            }
            int trimmed = end;
            while (trimmed > start && glyphs.get(trimmed - 1).space()) trimmed--;
            // An indentation whose first word does not fit behind it is dropped instead of becoming a blank line.
            if (trimmed > start || end == size) lines.add(line(glyphs.subList(start, trimmed)));
            start = end;
            while (start < size && glyphs.get(start).space()) start++;
        } while (start < size);
    }

    /** Indices of the glyphs that may start a line. BreakIterator counts UTF-16 units, the glyphs are code points. */
    private static BitSet breakOpportunities(List<Glyph> glyphs) {
        var plain = new StringBuilder();
        for (Glyph glyph : glyphs) plain.appendCodePoint(glyph.codePoint);
        // ROOT, so the same text does not wrap differently depending on the system language.
        BreakIterator iterator = BreakIterator.getLineInstance(Locale.ROOT);
        iterator.setText(plain.toString());
        BitSet breaks = new BitSet(glyphs.size());
        for (int i = 0, offset = 0; i < glyphs.size(); offset += Character.charCount(glyphs.get(i++).codePoint)) {
            if (iterator.isBoundary(offset)) breaks.set(i);
        }
        return breaks;
    }

    private static FormattedCharSequence line(List<Glyph> glyphs) {
        if (glyphs.isEmpty()) return FormattedCharSequence.EMPTY;
        List<FormattedText> runs = new ArrayList<>();
        var run = new StringBuilder();
        for (int i = 0; i < glyphs.size(); i++) {
            Glyph glyph = glyphs.get(i);
            run.appendCodePoint(glyph.codePoint);
            if (i + 1 < glyphs.size() && glyphs.get(i + 1).style.equals(glyph.style)) continue;
            runs.add(FormattedText.of(run.toString(), glyph.style));
            run.setLength(0);
        }
        // Reorders right-to-left text, as Font#split does. Only valid per finished line, not before wrapping.
        return Language.getInstance().getVisualOrder(FormattedText.composite(runs));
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
