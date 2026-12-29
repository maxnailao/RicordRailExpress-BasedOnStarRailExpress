package org.agmas.noellesroles.role;

import io.wifi.starrailexpress.api.SRERole;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

import java.util.Set;

/** 职业系列标签。新增成员只需在对应系列中追加职业 ID，客户端和服务端使用同一份名单。 */
public enum RoleSeries {
    ZAPI_ALLIANCE(Noellesroles.id("qiyidazhuan"), Noellesroles.id("gangtiedan"), Noellesroles.id("lvguifen"));

    private final Set<ResourceLocation> members;

    RoleSeries(ResourceLocation... ids) {
        members = Set.of(ids);
    }

    public boolean contains(SRERole role) {
        return role != null && members.contains(role.identifier());
    }
}
