package org.agmas.noellesroles.game.roles.neutral.yandere;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.ModifierAssigned;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.Nullable;

import java.awt.Color;
import java.util.HashSet;
import java.util.List;

/**
 * 修饰符「扭曲的爱」。
 *
 * <p>
 * 仅爱慕者（{@link ModRoles#ADMIRER}）可获得，每局 <b>30%</b> 概率刷新（`3000/10000`），
 * 最多 1 个。当爱慕者完成二阶段转化时，不再变成操纵师，而是转职成病娇
 * （见 {@code AdmirerPlayerComponent#transform()}）。
 * </p>
 *
 * <p>
 * 「只给爱慕者」用的是修饰符系统现成的职业白名单 {@link SREModifier#canOnlyBeAppliedTo}；
 * 另挂 {@link ModifierAssigned} 做双保险：万一分到别人身上，立即摘掉。
 * </p>
 */
public final class TwistedLoveModifier {

    /** 扭曲的爱：30% 刷新，仅爱慕者，最多 1 个。 */
    public static final SREModifier TWISTED_LOVE = HMLModifiers.registerModifier(new SREModifier(
            Noellesroles.id("twisted_love"),
            new Color(178, 24, 82).getRGB(), // 暗玫红
            null,
            new HashSet<>(List.of(ModRoles.ADMIRER)), // 只给爱慕者
            false, // killerOnly：爱慕者没有杀手能力
            false)) // civilianOnly：爱慕者不是好人阵营
            .setDefaultMax(1)
            .setDefaultEnableChance(3000) // 30% / 局
            .setDefaultEnableNeededPlayerCount(10);

    private TwistedLoveModifier() {
    }

    /** 由 {@code NRModifiers.init()} 调用一次。 */
    public static void init() {
        // 职业介绍页的关联展示（不影响分配）
        TWISTED_LOVE.addBothRelatedRole(ModRoles.ADMIRER);

        // 双保险：白名单在 role == null 时会被跳过，这里再兜一层，非爱慕者一律摘掉。
        ModifierAssigned.EVENT.register((player, modifier) -> {
            if (!TWISTED_LOVE.equals(modifier)) {
                return;
            }
            if (!(player instanceof ServerPlayer serverPlayer)) {
                return;
            }
            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(serverPlayer.level());
            if (game == null || !game.isRole(serverPlayer, ModRoles.ADMIRER)) {
                WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(serverPlayer.level());
                modifiers.removeModifier(serverPlayer.getUUID(), TWISTED_LOVE);
                modifiers.sync();
                Noellesroles.LOGGER.warn("[TwistedLove] {} 不是爱慕者，已移除该修饰符",
                        serverPlayer.getName().getString());
            }
        });
    }

    /** 该玩家是否持有「扭曲的爱」。 */
    public static boolean has(@Nullable Player player) {
        if (player == null || player.level() == null) {
            return false;
        }
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(player.level());
        return modifiers != null && modifiers.isModifier(player.getUUID(), TWISTED_LOVE);
    }

    /** 兼容按 UUID 查询。 */
    public static boolean has(@Nullable WorldModifierComponent modifiers, @Nullable java.util.UUID uuid) {
        return modifiers != null && uuid != null && modifiers.isModifier(uuid, TWISTED_LOVE);
    }

    /** 供外部判断某个职业是否允许携带（爱慕者专属）。 */
    public static boolean isAdmirerOnly(@Nullable SRERole role) {
        return role != null && ModRoles.ADMIRER.equals(role);
    }
}
