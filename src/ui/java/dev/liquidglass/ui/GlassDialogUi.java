package dev.liquidglass.ui;

import dev.liquidglass.api.Glass;
import dev.liquidglass.ui.GlassButtonHook.DialogRole;
import dev.liquidglass.ui.mixin.ScreenAccess;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractStringWidget;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.FittingMultiLineTextWidget;
import net.minecraft.client.gui.components.FocusableTextWidget;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.ImageWidget;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.FormattedCharSequence;

/**
 * Turns a vanilla confirmation screen into the same modal as GlassPopup.Kind.DIALOG (glass-dialog.tsx upstream).
 * The vanilla widgets stay in charge: they are only moved and repainted, so ConfirmScreen#setDelay, Tab, Enter, Esc,
 * the narrator and buttons added by other mods keep working. Each screen owns one instance through its mixin.
 */
public final class GlassDialogUi {
    // Buttons sit 7 from the edge and their capsules have a radius of 12, so 19 makes both curves concentric.
    private static final int RADIUS = 19, EDGE = 7, PAD = 14, BUTTON_H = 24, GAP = 5;
    private static final int WIDTH = 260, MAX_WIDTH = 300, LABEL_PAD = 8, MIN_TEXT_H = 36;

    private static final ThreadLocal<Boolean> DRAWING_BACKGROUND = ThreadLocal.withInitial(() -> false);

    private Screen background;
    private boolean backgroundDecided, backgroundInWorld;
    private long openedAt;

    private boolean active;
    private int x, y, w, h;
    private Font laidOutWith;
    private Component[] messages;
    private List<FormattedCharSequence> title = List.of();
    private final GlassDialogText text = new GlassDialogText();
    private final List<AbstractWidget> shown = new ArrayList<>();
    private final Set<AbstractWidget> hidden = Collections.newSetFromMap(new IdentityHashMap<>());

    public Screen background() {
        return background;
    }

    /**
     * Only the first call counts. A dialog that comes back from a screen it opened itself (the details of the
     * experimental features, a GlassPopup) must not adopt that screen: it would show the wrong parent, and a child
     * that draws the dialog behind itself would recurse. For the same reason removed() does not clear the reference.
     * It goes away together with the dialog.
     */
    void setBackground(Screen screen) {
        if (backgroundDecided) return;
        backgroundDecided = true;
        background = screen;
        backgroundInWorld = Minecraft.getInstance().level != null;
    }

    /** Restarts the opening motion. Called whenever the screen becomes the current one. */
    public void opened() {
        openedAt = System.nanoTime();
    }

    /**
     * World and server lists release their icon textures in removed(), which would leave missing-texture squares behind
     * the dialog. added()/removed() on these two only reopen and release icons and may be repeated. That is not true
     * in general (containers and signs send packets in removed()), so other screens must stay out of this.
     */
    public static void keepIcons(Screen background, boolean keep) {
        if (!(background instanceof SelectWorldScreen) && !(background instanceof JoinMultiplayerScreen)) return;
        if (keep) background.added();
        else background.removed();
    }

    /** Draws the parent screen. Returns false when the caller should draw vanilla's own background instead. */
    public boolean extractBackground(Screen self, GuiGraphicsExtractor gui) {
        // Entering or leaving a world invalidates the parent: its widgets may rely on a player that is gone.
        if (background != null && backgroundInWorld != (Minecraft.getInstance().level != null)) background = null;
        return active && extractBackground(self, background, gui);
    }

    public static boolean extractBackground(Screen self, Screen background, GuiGraphicsExtractor gui) {
        if (background == null || background == self || DRAWING_BACKGROUND.get()) return false;
        DRAWING_BACKGROUND.set(true);
        try {
            // Only the current screen receives resize events.
            if (background.width != self.width || background.height != self.height) background.resize(self.width, self.height);
            Runnable draw = () -> ScreenAccess.liquidglass$extractBackgroundScreen(gui, background);
            // Font and style overrides are looked up on the current screen, so the parent's own have to be passed on.
            Font font = background instanceof Glass.Fonted fonted ? fonted.glassFont() : null;
            Runnable scoped = font == null ? draw : () -> Glass.withFont(font, draw);
            if (background instanceof Glass.Styled styled) Glass.withStyle(styled.glassStyle(), scoped);
            else scoped.run();
        } finally {
            DRAWING_BACKGROUND.set(false);
        }
        return true;
    }

    public boolean active() {
        return active;
    }

    /**
     * Arranges the widgets the screen has created. Call after vanilla's own layout, on every init and resize.
     * Messages are for screens that paint their text themselves; otherwise it is taken from the text widgets.
     */
    public void layout(Screen screen, Component... messages) {
        active = GlassUiConfig.buttonsEnabled();
        if (!active) return;
        this.messages = messages;
        Font font = laidOutWith = GlassUi.font();

        List<Component> body = new ArrayList<>(List.of(messages));
        List<AbstractWidget> images = new ArrayList<>(), others = new ArrayList<>();
        List<Checkbox> checks = new ArrayList<>();
        List<Button> buttons = new ArrayList<>();
        Set<AbstractWidget> hiddenBefore = Collections.newSetFromMap(new IdentityHashMap<>());
        hiddenBefore.addAll(hidden);
        hidden.clear();
        shown.clear();
        boolean titleSeen = false;
        for (var child : screen.children()) {
            if (!(child instanceof AbstractWidget widget) || widget == text) continue;
            if (!widget.isVisible() && !hiddenBefore.contains(widget)) continue;
            if (widget instanceof FocusableTextWidget) {
                // Carries links and its own narration, so the widget itself has to stay.
                others.add(widget);
            } else if (widget instanceof AbstractStringWidget || widget instanceof FittingMultiLineTextWidget) {
                // The title is drawn from the screen: PopupScreen's own label for it is a bold copy.
                boolean isTitle = !titleSeen && widget.getMessage().getString().equals(screen.getTitle().getString());
                if (isTitle) titleSeen = true;
                else body.add(widget.getMessage());
                widget.setVisible(false);
                hidden.add(widget);
            } else if (widget instanceof Checkbox check) {
                checks.add(check);
            } else if (widget instanceof Button button && !(button instanceof ImageButton) && button.getWidth() > Button.DEFAULT_HEIGHT) {
                buttons.add(button);
            } else if (widget instanceof ImageWidget) {
                images.add(widget);
            } else {
                others.add(widget);
            }
        }
        shown.addAll(images);
        shown.addAll(others);
        shown.addAll(checks);
        shown.addAll(buttons);
        shown.add(text);
        if (!screen.children().contains(text)) ((ScreenAccess) screen).liquidglass$addRenderableWidget(text);

        List<Button> ordered = assignRoles(buttons);
        int count = ordered.size();
        int widest = 0;
        for (Button button : ordered) widest = Math.max(widest, font.width(button.getMessage()) + 2 * LABEL_PAD);

        int limit = Math.min(screen.width - 24, MAX_WIDTH);
        int natural = WIDTH;
        // MAX_VALUE asks a checkbox for its unwrapped width.
        for (Checkbox check : checks) natural = Math.max(natural, check.adjustWidth(Integer.MAX_VALUE, font) + 2 * PAD);
        int pair = 2 * widest + GAP + 2 * EDGE;
        boolean sideBySide = count == 2 && pair <= limit;
        natural = Math.max(natural, sideBySide ? pair : widest + 2 * EDGE);
        w = Math.min(limit, natural);
        int inner = w - 2 * PAD;

        title = GlassDialogText.wrapLines(font, screen.getTitle(), inner);
        int head = PAD + title.size() * GlassDialogText.LINE;
        int fixed = 0;
        for (AbstractWidget image : images) fixed += image.getHeight() + 6;
        for (AbstractWidget other : others) {
            if (other instanceof FocusableTextWidget link) {
                link.setCentered(false);
                // Its padding surrounds the text, so widen it to line the text up with the title.
                int outer = inner + 2 * link.getPadding();
                link.setWidth(outer);
                link.setMaxWidth(outer);
                link.updateHeight();
            } else if (other.getWidth() > inner) {
                other.setWidth(inner);
            }
            fixed += other.getHeight() + 6;
        }
        for (Checkbox check : checks) {
            if (check.adjustWidth(Integer.MAX_VALUE, font) > inner) {
                // Vanilla wraps the label at the full width although it starts to the right of the box.
                check.adjustWidth(inner - Checkbox.getBoxSize(font) - 4, font);
                check.setWidth(inner);
            }
            fixed += check.getHeight() + 7;
        }

        int textH = text.wrap(font, join(body), inner);
        int max = screen.height - 20;
        int columns = sideBySide ? 2 : 1;
        int rest = head + fixed + 10 + EDGE + (textH > 0 ? 4 : 0);
        // Several stacked buttons on a short window: pair them up rather than push the last one off the screen.
        if (count > 3 && rest + Math.min(textH, MIN_TEXT_H) + stackHeight(count, 1) > max) columns = 2;
        int buttonsH = stackHeight(count, columns);
        textH = Math.min(textH, Math.max(MIN_TEXT_H, max - rest - buttonsH));

        h = rest + textH + buttonsH;
        x = (screen.width - w) / 2;
        y = Math.max(4, (screen.height - h) / 2);

        int at = y + head;
        for (AbstractWidget image : images) {
            image.setPosition(x + (w - image.getWidth()) / 2, at + 6);
            at += image.getHeight() + 6;
        }
        if (textH > 0) at += 4;
        text.place(x + PAD, at, inner, textH);
        at += textH;
        for (AbstractWidget other : others) {
            other.setPosition(x + PAD - (other instanceof FocusableTextWidget link ? link.getPadding() : 0), at + 6);
            at += other.getHeight() + 6;
        }
        for (Checkbox check : checks) {
            check.setPosition(x + PAD, at + 7);
            at += check.getHeight() + 7;
        }
        at += 10;
        int cell = (w - 2 * EDGE - GAP) / 2;
        for (int i = 0; i < count; i++) {
            boolean whole = columns == 1 || i == count - 1 && count % 2 == 1;
            // The main action trails in a row and leads in a stack. The right cell is anchored to the right edge,
            // so an odd width leaves its spare unit in the gap and not at the rim.
            boolean right = !whole && i % 2 == 0;
            ordered.get(i).setRectangle(whole ? w - 2 * EDGE : cell, BUTTON_H,
                right ? x + w - EDGE - cell : x + EDGE, at + i / columns * (BUTTON_H + GAP));
        }
    }

    private static int stackHeight(int count, int columns) {
        int rows = (count + columns - 1) / columns;
        return rows == 0 ? 0 : rows * (BUTTON_H + GAP) - GAP;
    }

    private static Component join(List<Component> parts) {
        var result = Component.empty();
        boolean first = true;
        for (Component part : parts) {
            if (part.getString().isBlank()) continue;
            if (!first) result.append("\n\n");
            result.append(part);
            first = false;
        }
        return result;
    }

    /** In the order of a stack: main action on top, Cancel at the bottom. */
    private enum Kind { PRIMARY, DESTRUCTIVE, AUXILIARY, CANCEL }

    // Matched against single segments of a translation key. "back" must be the whole segment: backupJoinConfirmButton.
    private static final Pattern KEY_CANCEL = Pattern.compile("^(no|back|return|dismiss)$|cancel");
    private static final Pattern KEY_AUXILIARY = Pattern.compile("copy|details");
    private static final Pattern KEY_DESTRUCTIVE = Pattern.compile("delete|discard|skip|erase|remove|reset");
    private static final Pattern TEXT_CANCEL = Pattern.compile("\\b(cancel|no|dismiss|go back)\\b|^back$|キャンセル|いいえ|戻る");
    private static final Pattern TEXT_AUXILIARY = Pattern.compile("\\b(copy|details)\\b|コピー|詳細");
    private static final Pattern TEXT_DESTRUCTIVE = Pattern.compile("\\b(delete|discard|skip|erase|remove|reset)\\b|削除|破棄|消去|リセット|スキップ");

    /** Marks each button and returns them with the main action first and Cancel last. */
    private static List<Button> assignRoles(List<Button> buttons) {
        var kinds = new IdentityHashMap<Button, Kind>();
        boolean primary = false;
        for (Button button : buttons) {
            Kind kind = classify(button.getMessage());
            if (kind == null) {
                // One main action per dialog. Vanilla adds the affirmative button first, so a second
                // unknown one is its alternative (Disconnect, Respawn, Turn off).
                kind = primary ? Kind.CANCEL : Kind.PRIMARY;
                primary = true;
            }
            kinds.put(button, kind);
            ((GlassButtonHook) button).liquidglass$setDialogRole(switch (kind) {
                case PRIMARY -> DialogRole.SOLID;
                case DESTRUCTIVE -> DialogRole.DESTRUCTIVE;
                case AUXILIARY, CANCEL -> DialogRole.QUIET;
            });
        }
        List<Button> ordered = new ArrayList<>(buttons);
        ordered.sort(Comparator.comparing(kinds::get));
        return ordered;
    }

    private static Kind classify(Component label) {
        String key = translationKey(label);
        // The translated text is deliberately not consulted when there is a key,
        // or the same button would change its role with the language.
        if (key == null) {
            return match(label.getString().toLowerCase(Locale.ROOT).trim(), TEXT_CANCEL, TEXT_AUXILIARY, TEXT_DESTRUCTIVE);
        }
        if (key.equals("gui.abuseReport.draft.restart")) return Kind.DESTRUCTIVE;
        String[] segments = key.toLowerCase(Locale.ROOT).split("\\.");
        if (segments.length == 0) return null;
        String last = segments[segments.length - 1];
        // "gui.abuseReport.discard.return" keeps the report: earlier segments only name the topic. Generic endings
        // such as "mco.configure.world.delete.button" are the exception.
        if (segments.length > 1 && last.matches("button|confirm|yes|text")) last = segments[segments.length - 2];
        return match(last, KEY_CANCEL, KEY_AUXILIARY, KEY_DESTRUCTIVE);
    }

    private static Kind match(String text, Pattern cancel, Pattern auxiliary, Pattern destructive) {
        if (cancel.matcher(text).find()) return Kind.CANCEL;
        if (destructive.matcher(text).find()) return Kind.DESTRUCTIVE;
        return auxiliary.matcher(text).find() ? Kind.AUXILIARY : null;
    }

    private static String translationKey(Component label) {
        if (label.getContents() instanceof TranslatableContents contents) return contents.getKey();
        for (Component sibling : label.getSiblings()) {
            String key = translationKey(sibling);
            if (key != null) return key;
        }
        return null;
    }

    /** Draws the dim, the pane and every widget. Returns false when vanilla should draw the screen instead. */
    public boolean render(Screen screen, GuiGraphicsExtractor gui) {
        if (!active) return false;
        if (laidOutWith != GlassUi.font()) layout(screen, messages);
        // The numbers of GlassPopup#dialog, so both kinds of dialog open alike.
        double t = (System.nanoTime() - openedAt) * 1e-9;
        float u = (float) Math.clamp(t / 0.2, 0, 1);
        float opacity = 1 - (1 - u) * (1 - u);
        double response = t >= 0.6 ? 1 : 1 - Math.exp(-9.6 * t) * (Math.cos(12.8 * t) + 0.75 * Math.sin(12.8 * t));
        float scale = (float) (0.92 + 0.08 * response);
        float cx = x + w / 2f, cy = y + h / 2f;

        // Everything is drawn here instead of in extractBackground because subclasses such as
        // DeathScreen.TitleConfirmScreen replace the background and would lose the pane.
        gui.nextStratum();
        gui.fill(0, 0, screen.width, screen.height, (int) (opacity * 77) << 24);
        gui.pose().pushMatrix();
        gui.pose().translate(cx, cy).scale(scale, scale).translate(-cx, -cy);
        GlassUi.pane(gui, x, y, w, h, opacity, RADIUS);
        int ink = Math.round(opacity * 255) << 24 | GlassUi.panelInk();
        for (int i = 0; i < title.size(); i++) {
            gui.text(laidOutWith, GlassUi.readable(title.get(i)), x + PAD, y + PAD + i * GlassDialogText.LINE, ink, false);
        }
        // Widget alpha reaches capsules, checkbox and labels alike, so the whole dialog fades as one.
        for (AbstractWidget widget : shown) widget.setAlpha(opacity);
        GlassUi.withDialogText(GlassUi.panelInk(), true, () -> GlassUi.withVanillaGlassFont(() -> {
            for (Renderable widget : ((ScreenAccess) screen).liquidglass$renderables()) widget.extractRenderState(gui);
        }));
        gui.pose().popMatrix();
        return true;
    }

    /** Pane bounds as {x, y, width, height}. */
    public int[] bounds() {
        return new int[]{x, y, w, h};
    }
}
