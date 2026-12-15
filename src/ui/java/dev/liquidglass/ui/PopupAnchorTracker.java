package dev.liquidglass.ui;

import dev.liquidglass.GlassMotion;
import dev.liquidglass.api.GlassPopup;
import java.lang.ref.WeakReference;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;

/**
 * Tracks a vanilla widget acting as the anchor of a GlassPopup so ButtonMixin can hide the
 * underlying button while the popup stretches out and trigger the 160ms settle greeting on close.
 */
public final class PopupAnchorTracker {
    private static WeakReference<GlassPopup> activePopup;
    private static WeakReference<AbstractWidget> activeAnchor;
    private static Runnable onReturn;

    private PopupAnchorTracker() {}

    public static void open(GlassPopup popup, AbstractWidget anchor, GlassMotion motion) {
        activePopup = new WeakReference<>(popup);
        activeAnchor = new WeakReference<>(anchor);
        onReturn = motion == null ? null : () -> {
            boolean greet = net.minecraft.client.Minecraft.getInstance().getLastInputType().isMouse();
            motion.popupReturned(greet);
        };
    }

    public static boolean isAnchor(Screen screen, AbstractWidget widget) {
        if (activePopup == null || activeAnchor == null) return false;
        GlassPopup popup = activePopup.get();
        if (popup == null || popup != screen) {
            if (popup != screen && onReturn != null) {
                Runnable r = onReturn;
                clear();
                r.run();
            }
            return false;
        }
        return activeAnchor.get() == widget;
    }

    public static void clear() {
        activePopup = null;
        activeAnchor = null;
        onReturn = null;
    }
}
