package io.wifi.starrailexpress.event;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.content.item.BatItem;
import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.network.PacketTracker;
import io.wifi.starrailexpress.network.packet.CustomParticleS2CPayload;
import io.wifi.starrailexpress.util.ItemSkinManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

public final class KnifeSkinKillEvents {
    public static final ResourceLocation AMETHYST = SRE.id("amethyst_scythe_kill");
    public static final ResourceLocation BLOODLETTER = SRE.id("bloodletter_kill");

    private KnifeSkinKillEvents() {}

    public static void register() {
        // 早期命中事件发生在护盾、免死判定之前。这里等实际死亡后再向击杀者单发一次。
        OnPlayerDeathWithKiller.EVENT.register((victim, killer, reason) -> {
            if (!(killer instanceof ServerPlayer player) || !(victim instanceof ServerPlayer) || victim == player) return;
            var weapon = player.getMainHandItem();
            ResourceLocation effect;
            if (GameConstants.DeathReasons.BAT.equals(reason) && weapon.getItem() instanceof BatItem
                    && BatItem.AMETHYST_SCYTHE.equals(ItemSkinManager.getEquippedSkin(player, weapon))) {
                effect = AMETHYST;
            } else if (GameConstants.DeathReasons.KNIFE.equals(reason) && weapon.getItem() instanceof KnifeItem
                    && KnifeItem.BLOODLETTER.equals(ItemSkinManager.getEquippedSkin(player, weapon))) {
                effect = BLOODLETTER;
            } else {
                return;
            }

            var entry = CustomParticleS2CPayload.Entry.at(effect, victim.getX(), victim.getY(), victim.getZ(), 0);
            PacketTracker.sendToClient(player, new CustomParticleS2CPayload(List.of(entry)));
        });
    }
}
