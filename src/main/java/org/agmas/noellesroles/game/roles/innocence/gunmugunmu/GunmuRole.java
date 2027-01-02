package org.agmas.noellesroles.game.roles.innocence.gunmugunmu;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.init.ModEffects;

public final class GunmuRole extends NormalRole {
    public GunmuRole(ResourceLocation id) {
        super(id, 0xC68046, true, false, MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false);
    }

    @Override
    public InteractionResult onPickUpItem(Player player, ItemStack item) {
        if (!GunmuRoleData.restricted(player)) return InteractionResult.PASS;
        boolean gun = item.is(TMMItemTags.GUNS) || (FabricLoader.getInstance().isModLoaded("tacz")
                && com.tacz.guns.api.item.IGun.getIGunOrNull(item) != null);
        return gun ? InteractionResult.FAIL : InteractionResult.PASS;
    }

    private static InteractionResult interaction(Player player) {
        return GunmuRoleData.restricted(player) ? InteractionResult.FAIL : InteractionResult.PASS;
    }

    public static void registerEvents() {
        OnPlayerDeath.EVENT.register((victim, reason) -> {
            var data = RoleData.getNullable(GunmuRoleData.class, victim);
            if (data != null) data.clear();
        });
        // 禁用物品效果拦截客户端按键，服务端也要拒绝交互。
        UseBlockCallback.EVENT.register((p, w, h, hit) -> interaction(p));
        UseEntityCallback.EVENT.register((p, w, h, e, hit) -> interaction(p));
        AttackEntityCallback.EVENT.register((p, w, h, e, hit) -> interaction(p));
        AttackBlockCallback.EVENT.register((p, w, h, pos, dir) -> interaction(p));
        UseItemCallback.EVENT.register((p, w, h) -> GunmuRoleData.restricted(p)
                ? InteractionResultHolder.fail(p.getItemInHand(h)) : InteractionResultHolder.pass(p.getItemInHand(h)));
        EntityTrackingEvents.START_TRACKING.register((entity, viewer) -> {
            if (entity instanceof Player p && GunmuRoleData.form(p) != GunmuRoleData.NORMAL) {
                var form = p.getEffect(ModEffects.GUNMU_FORM);
                if (form != null) viewer.connection.send(new ClientboundUpdateMobEffectPacket(p.getId(), form, false));
            }
        });
    }
}
