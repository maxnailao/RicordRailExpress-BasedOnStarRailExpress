package io.wifi.starrailexpress.mixin;

import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.service.MixinService;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.io.IOException;
import java.util.List;
import java.util.Set;

public class SREMixinPlugin implements IMixinConfigPlugin {
    @Override
    public void onLoad(String s) {

    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (!FabricLoader.getInstance().isModLoaded("sodium-extra")) {
            if (mixinClassName.contains("io.wifi.starrailexpress.mixin.compat.sodium_extra"))
                return false;
        }
        if (!FabricLoader.getInstance().isModLoaded("sodium")
                && (mixinClassName.contains("net.exmo.mixin.client.side")
                        || mixinClassName.contains("io.wifi.starrailexpress.mixin.compat.sodium."))) {
            return false;
        }
        if (!FabricLoader.getInstance().isModLoaded("iris")
                && mixinClassName.contains("io.wifi.starrailexpress.mixin.compat.iris.")) {
            return false;
        }
        
        if (!FabricLoader.getInstance().isModLoaded("carpet")
                && mixinClassName.contains("io.wifi.starrailexpress.mixin.compat.carpet")) {
            return false;
        }
        if (mixinClassName.contains(".compat.modernui.")) {
            return FabricLoader.getInstance().isModLoaded("modernui") && hasClass(targetClassName);
        }
        if (mixinClassName.contains(".compat.lightspeed.")) {
            return FabricLoader.getInstance().isModLoaded("lightspeed") && hasClass(targetClassName);
        }
        if (mixinClassName.contains(".compat.handheldmoon.")) {
            return FabricLoader.getInstance().isModLoaded("handheldmoon")
                    && FabricLoader.getInstance().isModLoaded("tacz")
                    && hasClass(targetClassName);
        }
        if (mixinClassName.contains(".compat.tacz.")) {
            return FabricLoader.getInstance().isModLoaded("tacz");
        }
        if (mixinClassName.endsWith(".CarpetPistonPlaceholderMixin")) {
            return FabricLoader.getInstance().isModLoaded("carpet")
                    && FabricLoader.getInstance().isModLoaded("supplementaries")
                    && hasClass("net.mehvahdjukaar.supplementaries.mixins.PistonBaseBlockMixin");
        }
        return true;
    }

    private static boolean hasClass(String className) {
        try {
            MixinService.getService().getBytecodeProvider().getClassNode(className);
            return true;
        } catch (ClassNotFoundException | IOException ignored) {
            return false;
        }
    }

    @Override
    public void acceptTargets(Set<String> set, Set<String> set1) {

    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode classNode, String mixinClassName, IMixinInfo iMixinInfo) {

    }

    @Override
    public void postApply(String s, ClassNode classNode, String s1, IMixinInfo iMixinInfo) {

    }
}
