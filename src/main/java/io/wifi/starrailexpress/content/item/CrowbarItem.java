package io.wifi.starrailexpress.content.item;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.block.SmallDoorBlock;
import io.wifi.starrailexpress.content.block_entity.SmallDoorBlockEntity;
import io.wifi.starrailexpress.content.item.api.SREItemProperties.DoorCustomOpenItem;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.util.AdventureUsable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;

public class CrowbarItem extends Item implements AdventureUsable, DoorCustomOpenItem {
    public CrowbarItem(Properties settings) {
        super(settings);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level world = context.getLevel();
        BlockPos lowerPos = context.getClickedPos();
        BlockEntity entity = world.getBlockEntity(lowerPos);
        if (!(entity instanceof SmallDoorBlockEntity)) {
            lowerPos = lowerPos.below();
            entity = world.getBlockEntity(lowerPos);
            if (!(entity instanceof SmallDoorBlockEntity)) {
                // 不是门，跳过
                return InteractionResult.PASS;
            }
        }
        BlockState state = world.getBlockState(lowerPos);
        Player player = context.getPlayer();
        var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (entity instanceof SmallDoorBlockEntity door && !door.isBlasted() && player != null) {
            world.playSound(null, context.getClickedPos(), TMMSounds.ITEM_CROWBAR_PRY, SoundSource.BLOCKS, 2.5f, 1f);
            player.swing(InteractionHand.MAIN_HAND, true);

            if (!player.isCreative()) {
                if (SRE.REPLAY_MANAGER != null) {
                    SRE.REPLAY_MANAGER.recordItemUse(player.getUUID(), BuiltInRegistries.ITEM.getKey(this));
                }
                if (ModRoles.isLooseEndVariant(gameWorldComponent.getRole(player))) {
                    player.getCooldowns().addCooldown(this,
                            GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.CROWBAR, 45 * 20) / 4);
                } else if (gameWorldComponent.isRole(player, RedHouseRoles.FURANDORU)) {
                    player.getCooldowns().addCooldown(this,
                            GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.CROWBAR, 45 * 20) / 6);
                } else if (isInCorruptCopBlackout(player)
                        || gameWorldComponent.isRole(player, ModRoles.BLOOD_JUDGE)
                        || org.agmas.noellesroles.game.roles.neutral.chara.CharaRole.isGenocideActive(player)) {
                    // 黑警处决时刻：追人阶段要能连续撬门，冷却固定 5 秒
                    player.getCooldowns().addCooldown(this,
                            org.agmas.noellesroles.game.roles.neutral.corruptcop.CorruptCopTime.BLACKOUT_CROWBAR_COOLDOWN_TICKS);
                } else {
                    player.getCooldowns().addCooldown(this,
                            GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.CROWBAR, 45 * 20));
                }
            }
            if (state.getBlock() instanceof SmallDoorBlock sb) {
                if (!sb.isOpen(state))
                    sb.open(state, world, door, context.getClickedPos());
            }
            door.blast();
            // 记录撬门事件（低频关键事件）
            if (!world.isClientSide && SRE.REPLAY_MANAGER != null) {
                SRE.REPLAY_MANAGER.recordDoorPry(player.getUUID(), context.getClickedPos());
            }
            return InteractionResult.sidedSuccess(world.isClientSide);
        }
        return InteractionResult.PASS;
    }

    /**
     * 该玩家是否正处于「黑警处决时刻」。
     *
     * <p>用玩家自己的 {@code CorruptCopPlayerComponent}（同步字段 {@code blackoutActive}）判定，
     * 而不是全局标志 —— 全局标志在处决时刻全场为 true，但只有黑警本人才该享受短冷却。
     * 客户端也有这个同步值，所以冷却预测与服务端一致。
     */
    private static boolean isInCorruptCopBlackout(Player player) {
        if (player == null) {
            return false;
        }
        var corruptCop = org.agmas.noellesroles.game.roles.neutral.corruptcop.CorruptCopPlayerComponent.KEY
                .maybeGet(player).orElse(null);
        return corruptCop != null && corruptCop.isBlackoutActive();
    }
}
