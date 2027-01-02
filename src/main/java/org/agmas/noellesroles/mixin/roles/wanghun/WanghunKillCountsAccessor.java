package org.agmas.noellesroles.mixin.roles.wanghun;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import java.util.HashMap;
import java.util.UUID;

/** 回溯只修正亡魂本人的本局击杀数，不清空其他玩家记录。 */
@Mixin(SREGameWorldComponent.class)
public interface WanghunKillCountsAccessor {
    @Accessor(value="perPlayerKills",remap=false) HashMap<UUID,Integer> wanghun$killCounts();
}
