package io.wifi.starrailexpress.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.resources.SkinManager;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;

import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

@Mixin(SkinManager.TextureCache.class)
public abstract class SkinManagerTextureCacheMixin {
    @WrapMethod(method = "getOrLoad")
    private CompletableFuture<ResourceLocation> sre$getOrLoadOnRenderThread(MinecraftProfileTexture texture,
            Operation<CompletableFuture<ResourceLocation>> original) {
        if (RenderSystem.isOnRenderThread()) {
            return original.call(texture);
        }

        // Skin mods can call from workers. Both cache lookup and texture registration belong on the render thread.
        return CompletableFuture.supplyAsync(() -> original.call(texture),
                task -> RenderSystem.recordRenderCall(task::run)).thenCompose(Function.identity());
    }
}
