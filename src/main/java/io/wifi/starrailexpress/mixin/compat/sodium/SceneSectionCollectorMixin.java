package io.wifi.starrailexpress.mixin.compat.sodium;

import io.wifi.starrailexpress.compat.SceneSectionCollectorAccess;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.VisibleChunkCollector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

/** Tracks visits for the current Sodium terrain or Iris shadow collection. */
@Mixin(value = VisibleChunkCollector.class, remap = false)
public class SceneSectionCollectorMixin implements SceneSectionCollectorAccess {
    @Unique private final Set<RenderSection> sre$visitedSections = new ReferenceOpenHashSet<>();

    @Inject(method = "visit(Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSection;)V", at = @At("HEAD"))
    private void sre$recordSectionVisit(RenderSection section, CallbackInfo ci) {
        sre$visitedSections.add(section);
    }

    @Override
    public boolean sre$hasVisited(RenderSection section) {
        return sre$visitedSections.contains(section);
    }
}
