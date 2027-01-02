package org.agmas.noellesroles.game.roles.neutral.wanghun;

import org.agmas.noellesroles.game.roles.neutral.chara.CharaCrossRole;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaRole;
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
import java.util.List;
import java.util.UUID;

/** 献祭前处理分身、宿主逃生与亡命徒的非致死破盾，避免触发错误的死亡后复活。 */
public final class WanghunInteractions {
    public record Impale(UUID target, SRERole role, Vec3 anchor, long end, WanghunRestrictions restrictions) {}
    private WanghunInteractions() {}
    public static boolean looseEnd(ServerPlayer target) {
        var role=SREGameWorldComponent.KEY.get(target.level()).getRole(target);
        return ModRoles.isLooseEndVariant(role) || role==io.wifi.starrailexpress.game.roles.SpecialGameModeRoles.SUPER_LOOSE_END;
    }
    public static boolean projection(ServerPlayer target) {
        return SREGameWorldComponent.KEY.get(target.level()).isRole(target,ModRoles.RAVEN)
                && ModComponents.RAVEN.get(target).isHunting();
    }
    /** 返回 true 表示本次攻击已被职业交互消费，不能继续献祭或暂存。 */
    public static boolean intercept(WanghunRoleData source, ServerPlayer target, ResourceLocation reason) {
        // 强制死亡会再次经过 GameMode 的前置拦截，只在技能主动提交时结算一次血条。
        return intercept(source, target, null, reason);
    }

    static boolean intercept(WanghunRoleData source, ServerPlayer target, WanghunRules.Cause cause, ResourceLocation reason) {
        if (source.finishing || source.phase==WanghunRules.Phase.FINISHED) return false;
        if (cause == WanghunRules.Cause.CHAIN && CharaCrossRole.interceptWanghunChain(source, target)) return true;
        if (cause == WanghunRules.Cause.THRUST && CharaCrossRole.isChara(target)) {
            if (CharaCrossRole.isLv19Chara(target)) {
                CharaCrossRole.handleWanghunThrustLv19(source.owner(), target, source);
                return true;
            }
            if (CharaRole.fallen(target)) {
                impale(source, target);
                return true;
            }
            return CharaCrossRole.refuseWanghunThrust(target, source.owner());
        }
        if (projection(target)) {
            ModComponents.RAVEN.get(target).returnFromHunt();source.clearMarkIf(target.getUUID());return true;
        }
        boolean skill=WanghunRole.SACRIFICE.equals(reason) || source.pendingCause!=null;
        if (skill && looseEnd(target)) {
            impale(source, target);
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

    static void impale(WanghunRoleData source, ServerPlayer target) {
        if (source.impales.stream().anyMatch(p -> p.target.equals(target.getUUID()))) return;
        var restrictions = new WanghunRestrictions();
        restrictions.apply(target, false);
        target.stopUsingItem();
        source.impales.add(new Impale(target.getUUID(), SREGameWorldComponent.KEY.get(target.level()).getRole(target),
                target.position(), source.now() + 40, restrictions));
        WanghunPackets.effect(source.owner(), "impale", target.getUUID(), target.position());
    }

    static void tick(WanghunRoleData source) {
        var owner=(ServerPlayer)source.getPlayer();long now=owner.level().getGameTime();
        for (var entry:List.copyOf(source.impales)) {
            var target=owner.server.getPlayerList().getPlayer(entry.target);
            boolean valid=target!=null && WanghunRole.rawAlive(target) && target.level()==owner.level()
                    && SREGameWorldComponent.KEY.get(target.level()).getRole(target)==entry.role;
            if (!valid || now>=entry.end) {
                source.impales.remove(entry);if(target!=null)entry.restrictions.restore(target,false);
                if (valid) {
                    if (entry.role == ModRoles.CHARA) {
                        if (CharaCrossRole.resolveWanghunImpale(source, target)
                                && source.stashDirect(target, WanghunRules.Cause.THRUST, entry.anchor)) continue;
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
