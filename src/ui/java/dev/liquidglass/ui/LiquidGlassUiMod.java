package dev.liquidglass.ui;

import net.fabricmc.api.ClientModInitializer;

public final class LiquidGlassUiMod implements ClientModInitializer {
    @Override public void onInitializeClient() { GlassUiConfig.load(); }
}
