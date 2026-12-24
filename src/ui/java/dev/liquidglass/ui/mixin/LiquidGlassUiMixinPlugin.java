package dev.liquidglass.ui.mixin;

import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import java.util.List;
import java.util.Set;

/**
 * Gates liquidglass-ui-compat.mixins.json on the target mods being installed. It cannot tell whether an installed
 * version still has the internals we hook, so that config is also required: false with defaultRequire: 0 to avoid
 * mixin-apply crashes on startup (even when modCompat is disabled in config). Runtime linkage changes inside an
 * already-applied hook can still be bypassed by turning modCompat off. Keep compat mixins out of
 * liquidglass-ui.mixins.json, whose vanilla targets must fail loudly.
 */
public final class LiquidGlassUiMixinPlugin implements IMixinConfigPlugin {
    @Override public void onLoad(String mixinPackage) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.contains(".compat.sodium.")) return FabricLoader.getInstance().isModLoaded("sodium");
        if (mixinClassName.contains(".compat.rso.")) return FabricLoader.getInstance().isModLoaded("reeses-sodium-options");
        if (mixinClassName.contains(".compat.iris.")) return FabricLoader.getInstance().isModLoaded("iris");
        if (mixinClassName.contains(".compat.yacl.")) return FabricLoader.getInstance().isModLoaded("yet_another_config_lib_v3");
        return true;
    }
    @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo info) {}
    @Override public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo info) {}
}
