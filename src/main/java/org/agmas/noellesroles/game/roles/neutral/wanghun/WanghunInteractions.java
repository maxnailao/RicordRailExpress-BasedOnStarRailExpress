package org.agmas.noellesroles.game.roles.neutral.wanghun;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.neutral.AmonRoleData;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaRole;
import java.util.List;
import java.util.UUID;

/** 献祭前处理分身、宿主逃生、亡命徒破盾与 Chara 虚拟生命。 */
public final class WanghunInteractions {
    public record Impale(UUID target, SRERole role, Vec3 anchor, long end, WanghunRestrictions restrictions) {}
    private WanghunInteractions() {}
    public static boolean looseEnd(ServerPlayer target) {
        var role=SREGameWorldComponent.KEY.get(target.level()).getRole(target);
        return ModRoles.isLooseEndVariant(role) || role==io.wifi.starrailexpress.game.roles.SpecialGameModeRoles.SUPER_LOOSE_END;
    }
    /** 亡命徒与已经拥有虚拟生命的 Chara 使用同一套两秒虫洞控制。 */
    public static boolean impaleTarget(ServerPlayer target) {
        return looseEnd(target) || CharaRole.fallen(target);
    }
    public static boolean projection(ServerPlayer target) {
        return SREGameWorldComponent.KEY.get(target.level()).isRole(target,ModRoles.RAVEN)
                && ModComponents.RAVEN.get(target).isHunting();
    }
    /** 返回 true 表示本次攻击已被职业交互消费，不能继续献祭或暂存。 */
    public static boolean intercept(WanghunRoleData source, ServerPlayer target, ResourceLocation reason) {
        if (source.finishing || source.phase==WanghunRules.Phase.FINISHED) return false;
        if (projection(target)) {
            ModComponents.RAVEN.get(target).returnFromHunt();source.clearMarkIf(target.getUUID());return true;
        }
        boolean skill=WanghunRole.SACRIFICE.equals(reason) || source.pendingCause!=null;
        if (skill && impaleTarget(target)) {
            if (source.impales.stream().noneMatch(p->p.target.equals(target.getUUID()))) {
                var restrictions=new WanghunRestrictions();restrictions.apply(target,false);target.stopUsingItem();
                source.impales.add(new Impale(target.getUUID(),SREGameWorldComponent.KEY.get(target.level()).getRole(target),
                        target.position(),target.level().getGameTime()+40,restrictions));
                WanghunPackets.effect((ServerPlayer)source.getPlayer(),"impale",target.getUUID(),target.position());
            }
            return true;
        }
        if (WanghunRole.SACRIFICE.equals(reason) && SREGameWorldComponent.KEY.get(target.level()).isRole(target,ModRoles.AMON)) {
            var data=RoleData.getNullable(AmonRoleData.class,target);
            if (data!=null && (data.finalePhase ? data.tryFinaleEscape() : data.tryDeathTransfer())) {
                source.clearMarkIf(target.getUUID());return true;
            }
        }
        return false;
    }
    static void tick(WanghunRoleData source) {
        var owner=(ServerPlayer)source.getPlayer();long now=owner.level().getGameTime();
        for (var entry:List.copyOf(source.impales)) {
            var target=owner.server.getPlayerList().getPlayer(entry.target);
            boolean valid=target!=null && WanghunRole.rawAlive(target) && target.level()==owner.level()
                    && SREGameWorldComponent.KEY.get(target.level()).getRole(target)==entry.role
                    && impaleTarget(target);
            if (!valid || now>=entry.end) {
                source.impales.remove(entry);if(target!=null)entry.restrictions.restore(target,false);
                if (valid) {
                    if (CharaRole.fallen(target)) {
                        if (CharaRole.takeWanghunImpaleDamage(target,owner)) {
                            source.resolvingImpaleVictim=target.getUUID();
                            try {
                                io.wifi.starrailexpress.game.GameUtils.forceKillPlayer(target,true,owner,WanghunRole.SACRIFICE);
                            } finally { source.resolvingImpaleVictim=null; }
                        }
                    } else SREArmorPlayerComponent.KEY.get(target).removeArmor(1);
                    WanghunPackets.effect(owner,"impale_hit",target.getUUID(),entry.anchor);
                } else WanghunPackets.effect(owner,"impale_cancel",entry.target,entry.anchor);
                continue;
            }
            target.setDeltaMovement(Vec3.ZERO);
            if(target.position().distanceToSqr(entry.anchor)>.0001)
                target.connection.teleport(entry.anchor.x,entry.anchor.y,entry.anchor.z,target.getYRot(),target.getXRot());
        }
    }
    static void clear(WanghunRoleData source) {
        var owner=(ServerPlayer)source.getPlayer();
        for(var entry:source.impales) {
            var target=owner.server.getPlayerList().getPlayer(entry.target);if(target!=null)entry.restrictions.restore(target,false);
            WanghunPackets.effect(owner,"impale_cancel",entry.target,entry.anchor);
        }
        source.impales.clear();
    }
    /** 个体回溯只恢复控制归属，不能把已经结束的尖刺重新挂成无限控制。 */
    static void captureControl(ServerPlayer target, net.minecraft.nbt.CompoundTag tag) {
        for(var owner:target.server.getPlayerList().getPlayers()) {
            var data=WanghunRole.data(owner);if(data==null)continue;
            for(var entry:data.impales)if(entry.target.equals(target.getUUID())) {
                var saved=entry.restrictions.snapshot();saved.putUUID("owner",owner.getUUID());
                tag.put("noellesroles:wanghun_impale",saved);return;
            }
        }
    }
    static void reconcileControl(ServerPlayer target, net.minecraft.nbt.CompoundTag tag) {
        for(var owner:target.server.getPlayerList().getPlayers()) {
            var data=WanghunRole.data(owner);if(data==null)continue;
            for(var entry:data.impales)if(entry.target.equals(target.getUUID())) {
                if(!data.restoring)entry.restrictions.reassert(target,false);return;
            }
        }
        var saved=tag.getCompound("noellesroles:wanghun_impale");if(!saved.hasUUID("owner"))return;
        var data=WanghunRole.data(target.server.getPlayerList().getPlayer(saved.getUUID("owner")));
        if(data!=null&&data.restoring)return;
        var restrictions=new WanghunRestrictions();restrictions.readSnapshot(saved,0);restrictions.restore(target,false);
    }
}
