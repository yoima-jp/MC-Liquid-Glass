package dev.liquidglass.ui;

/**
 * Tracks physical left mouse button state from MouseHandler.onButton so widgets do not get
 * stuck in a "held/dragging" visual state when a screen (e.g. InventoryScreen.mouseReleased)
 * consumes the release event without clearing Screen.isDragging().
 *
 * leftReleases counts physical releases. A widget that remembers the count at press time can
 * tell "a real release already happened" without requiring that the press itself was physical:
 * events injected straight into Screen.mouseClicked (verify driver, other mods) never touch
 * MouseHandler, so a plain isLeftDown() check would cancel such presses on the first frame.
 */
public final class MouseState {
    private static boolean leftDown;
    private static int leftReleases;

    private MouseState() {}

    public static void setLeftDown(boolean down) {
        if (leftDown && !down) leftReleases++;
        leftDown = down;
    }

    public static boolean isLeftDown() {
        return leftDown;
    }

    public static int leftReleases() {
        return leftReleases;
    }
}
