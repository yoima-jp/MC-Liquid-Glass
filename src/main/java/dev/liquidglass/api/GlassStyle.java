package dev.liquidglass.api;

import java.util.Objects;

/**
 * Immutable glass settings. Tint covers the backdrop of buttons and clear layers.
 * Fields and frosted cards use their own material tints. Refraction and shadow
 * are multipliers of the material defaults. Zero disables the respective effect.
 */
public record GlassStyle(Mode mode, float tint, float refraction, float shadow, boolean clearPanels) {
    public enum Mode { CLEAR, LIGHT, DARK }

    public static final GlassStyle CLEAR = new GlassStyle(Mode.CLEAR,0.15f,1,1);
    public static final GlassStyle LIGHT = new GlassStyle(Mode.LIGHT,0.60f,1,1);
    public static final GlassStyle DARK = new GlassStyle(Mode.DARK,0.60f,1,1);
    public static final GlassStyle CLEAR_PANELS = CLEAR.withClearPanels(true);

    public GlassStyle(Mode mode, float tint, float refraction, float shadow) { this(mode, tint, refraction, shadow, false); }

    public GlassStyle {
        Objects.requireNonNull(mode);
        check("tint",tint,1);
        check("refraction",refraction,3);
        check("shadow",shadow,3);
    }

    private static void check(String name,float value,float max) {
        if (!(value>=0 && value<=max)) throw new IllegalArgumentException(name+" must be in [0, "+max+"]");
    }

    public GlassStyle withTint(float value) { return new GlassStyle(mode,value,refraction,shadow,clearPanels); }
    public GlassStyle withRefraction(float value) { return new GlassStyle(mode,tint,value,shadow,clearPanels); }
    public GlassStyle withShadow(float value) { return new GlassStyle(mode,tint,refraction,value,clearPanels); }
    public GlassStyle withClearPanels(boolean value) { return new GlassStyle(mode,tint,refraction,shadow,value); }
}
