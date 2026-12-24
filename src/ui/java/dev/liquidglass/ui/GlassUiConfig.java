package dev.liquidglass.ui;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.liquidglass.GlassQuad;
import dev.liquidglass.api.Glass;
import dev.liquidglass.api.GlassStyle;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class GlassUiConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("liquidglass-ui/config");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static GlassUiConfig instance = new GlassUiConfig();
    public GlassStyle.Mode mode = GlassStyle.Mode.CLEAR;
    public float tint = 0.15f, refraction = 1.0f, shadow = 1.0f;
    public boolean strongRefraction;
    public String fontId = "";
    public boolean replaceButtons = true, replaceInputs = true, replaceTooltips = true, replaceToasts = true, modCompat = true;
    /** Scrolls the recipe book behind its category bar instead of splitting it into pages. */
    public boolean recipeBookScroll = true;
    private static String cachedId;
    private static Font cachedFont;
    private GlassUiConfig() {}
    public static GlassUiConfig get() { return instance; }
    private static Path path() { return FabricLoader.getInstance().getConfigDir().resolve("liquid-glass-ui.json"); }
    public static void load() {
        try {
            Path p = path();
            if (Files.exists(p)) try (Reader r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
                GlassUiConfig loaded = GSON.fromJson(r, GlassUiConfig.class); if (loaded != null) instance = loaded;
            }
        } catch (Exception e) { LOGGER.warn("Could not load Liquid Glass UI settings", e); instance = new GlassUiConfig(); }
        instance.sanitize(); instance.apply();
    }
    private void sanitize() {
        if (mode == null) { LOGGER.warn("Invalid Liquid Glass mode; using CLEAR"); mode = GlassStyle.Mode.CLEAR; }
        tint = clamp("tint", tint, 0, .60f, .15f); refraction = clamp("refraction", refraction, 0, 2, 1); shadow = clamp("shadow", shadow, 0, 2, 1);
        if (fontId == null) fontId = "";
    }
    private static float clamp(String name, float v, float min, float max, float fallback) {
        if (!Float.isFinite(v)) { LOGGER.warn("Invalid {} value; using default", name); return fallback; }
        float c = Math.clamp(v, min, max); if (c != v) LOGGER.warn("Clamped {} setting to supported range", name); return c;
    }
    public static void save() {
        instance.sanitize();
        try { Files.createDirectories(path().getParent()); try (Writer w = Files.newBufferedWriter(path(), StandardCharsets.UTF_8)) { GSON.toJson(instance, w); } }
        catch (Exception e) { LOGGER.warn("Could not save Liquid Glass UI settings", e); }
    }
    public void apply() {
        sanitize(); Glass.setDefaultStyle(new GlassStyle(mode, tint, refraction, shadow)); GlassQuad.strongRefraction = strongRefraction;
        String id = fontId.trim();
        if (!id.equals(cachedId)) { cachedId = id; cachedFont = null; if (!id.isEmpty()) try { cachedFont = Glass.resourceFont(Identifier.parse(id)); } catch (RuntimeException e) { LOGGER.warn("Invalid Liquid Glass font id: {}", id); } }
        Glass.setDefaultFont(cachedFont);
    }
    public void resetDefaults() { mode=GlassStyle.Mode.CLEAR; tint=.15f; refraction=1; shadow=1; strongRefraction=false; fontId=""; replaceButtons=true; replaceInputs=true; replaceTooltips=true; replaceToasts=true; modCompat=true; recipeBookScroll=true; apply(); }
    public void setModeWithRecommendedTint(GlassStyle.Mode next) { mode=next; tint=next==GlassStyle.Mode.CLEAR?.15f:.60f; }
    public static boolean buttonsEnabled() { return get().replaceButtons; }
    public static boolean recipeBookScrollEnabled() { return get().recipeBookScroll; }
    public static boolean inputsEnabled() { return get().replaceInputs; }
    public static boolean tooltipsEnabled() { return get().replaceTooltips; }
    public static boolean toastsEnabled() { return get().replaceToasts; }
    public static boolean modCompatEnabled() { return get().modCompat; }
}
