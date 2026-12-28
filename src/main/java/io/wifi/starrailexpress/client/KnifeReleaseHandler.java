package io.wifi.starrailexpress.client;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.compat.CrosshairaddonsCompat;
import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.network.original.KnifeStabPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;

public final class KnifeReleaseHandler {
    private KnifeReleaseHandler() {}

    public static void release(Player player, ItemStack stack, boolean charged) {
        var skin = stack.get(SREDataComponentTypes.SKIN);
        var role = SREGameWorldComponent.KEY.get(player.level()).getRole(player);
        var collision = charged && (role == null || role.onUseKnife(player)) ? KnifeItem.getKnifeTarget(player) : null;
        boolean hit = collision instanceof EntityHitResult;
        XingguangPoseManager.onKnifeReleased(hit);
        if (KnifeItem.CLAW.equals(skin)) ClawFlipManager.notifyChargeReleased(hit);
        if (KnifeItem.LIZHUANG.equals(skin)) LizhuangDaoManager.notifyChargeReleased(hit);
        if (collision instanceof EntityHitResult result) {
            if (SRE.REPLAY_MANAGER != null) SRE.REPLAY_MANAGER.recordItemUse(player.getUUID(), BuiltInRegistries.ITEM.getKey(stack.getItem()));
            ClientPlayNetworking.send(new KnifeStabPayload(result.getEntity().getId()));
            CrosshairaddonsCompat.onAttack(result.getEntity());
        }
    }
}
