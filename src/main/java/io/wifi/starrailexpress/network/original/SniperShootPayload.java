package io.wifi.starrailexpress.network.original;

import org.agmas.noellesroles.content.entity.UndeadEntity;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.item.SniperRifleItem;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.PacketTracker;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.roles.killer.ma_chen_xu.SackGhostActions;
import org.agmas.noellesroles.content.block.scene.TrainTargetBlock;
import org.agmas.noellesroles.game.roles.neutral.cuckoo.CuckooEggHandler;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;


public record SniperShootPayload(Action action, int targetOrShooterId, @Nullable BlockPos hitBlockPos) implements CustomPacketPayload {
    public static final Type<SniperShootPayload> TYPE = new Type<>(SRE.id("sniper_shoot"));
    public static final StreamCodec<FriendlyByteBuf, SniperShootPayload> STREAM_CODEC = StreamCodec.ofMember(
            SniperShootPayload::write,
            SniperShootPayload::new
    );

    public SniperShootPayload(Action action, int targetOrShooterId) {
        this(action, targetOrShooterId, null);
    }

    private SniperShootPayload(FriendlyByteBuf buf) {
        this(
            buf.readEnum(Action.class),
            buf.readInt(),
            buf.readBoolean() ? buf.readBlockPos() : null
        );
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeEnum(action);
        buf.writeInt(targetOrShooterId);
        buf.writeBoolean(hitBlockPos != null);
        if (hitBlockPos != null) {
            buf.writeBlockPos(hitBlockPos);
        }
    }

    public enum Action {
        SHOOT,
        RELOAD,
        INSTALL_SCOPE,
        UNINSTALL_SCOPE
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static class Receiver implements ServerPlayNetworking.PlayPayloadHandler<SniperShootPayload> {
        @Override
        public void receive(@NotNull SniperShootPayload payload, ServerPlayNetworking.@NotNull Context context) {
            ServerPlayer player = context.player();
            if (SackGhostActions.itemsBlocked(player)) return;
            if (io.wifi.starrailexpress.anticheat.ClickAntiCheat.isLocked(player)) {
                return;
            }
            if (!GameUtils.isPlayerAliveAndSurvival(player))
                return;
            ItemStack mainHandStack = player.getMainHandItem();

            if (!mainHandStack.is(TMMItems.SNIPER_RIFLE))
                return;
            switch (payload.action()) {
                case SHOOT -> {
                    if (!SackGhostActions.allowAttack(player)) return;
                    if (player.getCooldowns().isOnCooldown(mainHandStack.getItem()))
                        return;
                    if (SniperRifleItem.getAmmoCount(mainHandStack) <= 0)
                        return;

                    if (!player.isCreative()){
                        player.getCooldowns().addCooldown(mainHandStack.getItem(),
                                GameConstants.ITEM_COOLDOWNS.getOrDefault(mainHandStack.getItem(), 0));
                    }
                    // 雪原猎手射击冷却
                    if (!player.isCreative()) {
                        var game = SREGameWorldComponent.KEY.get(player.level());
                        if (game.isRole(player, ModRoles.SNOW_HUNTER)) {
                            player.getCooldowns().addCooldown(mainHandStack.getItem(),  20 * 30);// 30s冷却
                        }
                        // 清算者射击冷却：未击杀1秒，击杀后3秒（先设置1秒，击杀后再覆盖）
                        if (game.isRole(player, ModRoles.LIQUIDATOR_LOOSE_END)) {
                            player.getCooldowns().addCooldown(mainHandStack.getItem(), 20); // 1s冷却
                        }
                    }

                    SniperRifleItem.consumeAmmo(mainHandStack);

                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                            TMMSounds.ITEM_SNIPER_RIFLE_SHOOT, SoundSource.MASTER, 10f,
                            1f + player.getRandom().nextFloat() * .1f - .05f);

                    for (ServerPlayer tracking : PlayerLookup.tracking(player))
                        PacketTracker.sendToClient(tracking, new ShootMuzzleS2CPayload(player.getId()));

                    // 处理方块命中（列车标靶）
                    if (payload.hitBlockPos() != null && player.serverLevel() != null
                            && player.serverLevel().getBlockState(payload.hitBlockPos()).getBlock() instanceof TrainTargetBlock) {
                        TrainTargetBlock.onHit(player.serverLevel(), payload.hitBlockPos());
                    }

                    // 布谷鸟的蛋：狙击可打爆（弹药/冷却/音效已在前面统一处理）
                    if (player.serverLevel().getEntity(payload.targetOrShooterId()) instanceof Entity eggTarget
                            && CuckooEggHandler.isEggInteraction(eggTarget)
                            && eggTarget.distanceTo(player) < 200.0) {
                        CuckooEggHandler.tryBreakEggByAttacker(eggTarget, player);
                    }

                    if (player.serverLevel().getEntity(payload.targetOrShooterId()) instanceof UndeadEntity undead
                            && undead.distanceToSqr(player) < 200 * 200) {
                        undead.shotByGun(player);
                    }

                    // 处理实体命中
                    if (player.serverLevel().getEntity(
                            payload.targetOrShooterId()) instanceof io.wifi.starrailexpress.traindummy.TrainDummyEntity dummy
                            && dummy.canReceiveHits() && dummy.distanceTo(player) < 200.0) {
                        if (player.distanceTo(dummy) >= 50.0) {
                            dummy.clearShields();
                        }
                        io.wifi.starrailexpress.traindummy.TrainDummyCombat.applyLethal(dummy, player,
                                GameConstants.DeathReasons.SNIPER_RIFLE);
                    }
                    // 密客的无人机：狙击可一击击落（弹药/冷却/枪声/枪口火焰已在前面统一处理）
                    if (player.serverLevel().getEntity(payload.targetOrShooterId())
                            instanceof org.agmas.noellesroles.game.roles.neutral.cipher.CipherDroneEntity drone
                            && drone.distanceTo(player) < 200.0
                            && drone.shotByGun(player)) {
                        return;
                    }
                    // 检查是否是幻术师假人
                    if (player.serverLevel().getEntity(payload.targetOrShooterId()) instanceof org.agmas.noellesroles.content.entity.IllusionDecoyEntity illusionDecoy
                            && illusionDecoy.distanceTo(player) < 200.0) {
                        illusionDecoy.playerHurt(player);
                    } else if (player.serverLevel().getEntity(payload.targetOrShooterId()) instanceof Player target
                            && target.distanceTo(player) < 200.0) {
                        var game = SREGameWorldComponent.KEY.get(player.level());

                        final var role = game.getRole(player);
                        if (role != null) {
                            if (!role.onGunHit(player, target)) {
                                return;
                            }
                        }

                        double distance = player.distanceTo(target);
                        boolean longRangeKill = distance >= 50.0;

                        if (longRangeKill) {
                            var bartenderComponent = io.wifi.starrailexpress.cca.SREArmorPlayerComponent.KEY.get(target);
                            if (bartenderComponent != null && bartenderComponent.getArmor() > 0) {
                                bartenderComponent.armor = 0;
                                bartenderComponent.sync();
                                io.wifi.starrailexpress.event.OnShieldBroken.EVENT.invoker().onShieldBroken(target, player);
                            }
                        }
                        // 击杀逻辑 - 狙击枪对雪原猎手和亡命徒变体不掉落
                        if (game.isInnocent(target) && !player.isCreative()) {
                            // 雪原猎手使用狙击枪射击时，不触发掉落
                            if (game.isRole(player, ModRoles.SNOW_HUNTER)) {
                                // 这里什么都不做，直接继续执行击杀
                            } else if (ModRoles.isLooseEndVariant(game.getRole(player))) {
                                // 亡命徒阵营变体不触发掉落
                            } else if (game.isInnocent(player) && player.getRandom().nextFloat() <= game.getBackfireChance()) {
                                // 反向击发
                                GameUtils.killPlayer(player, true, player, GameConstants.DeathReasons.SNIPER_RIFLE_BACKFIRE);
                                return;
                            } else {
                                // 普通玩家才掉落左轮手枪
                                player.getInventory().clearOrCountMatchingItems((s) -> s.is(TMMItems.SNIPER_RIFLE), 1, player.getInventory());
                                player.drop(TMMItems.REVOLVER.getDefaultInstance(), false, false);
                            }
                        }

                        GameUtils.killPlayer(target, true, player, GameConstants.DeathReasons.SNIPER_RIFLE);

                        // 清算者击杀后覆盖冷却为3秒
                        if (!player.isCreative()) {
                            var game2 = SREGameWorldComponent.KEY.get(player.level());
                            if (game2.isRole(player, ModRoles.LIQUIDATOR_LOOSE_END)) {
                                player.getCooldowns().addCooldown(mainHandStack.getItem(), 60); // 3s冷却
                            }
                        }
                    }
                }
                case RELOAD -> {
                    if (player.getCooldowns().isOnCooldown(mainHandStack.getItem()))
                        return;
                    if (SniperRifleItem.getAmmoCount(mainHandStack) >= SniperRifleItem.MAX_AMMO)
                        return;

                    // 检查是否有马格南子弹
                    boolean hasBullet = false;
                    for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                        ItemStack invStack = player.getInventory().getItem(i);
                        if (invStack.is(TMMItems.MAGNUM_BULLET)) {
                            hasBullet = true;
                            invStack.shrink(1); // 消耗一颗子弹
                            break;
                        }
                    }
                    if (!hasBullet)
                        return;

                    // 装填子弹
                    int currentAmmo = SniperRifleItem.getAmmoCount(mainHandStack);
                    SniperRifleItem.setAmmoCount(mainHandStack, currentAmmo + 1);

                    // 播放装填声音
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                            TMMSounds.ITEM_SNIPER_RIFLE_RELOAD, SoundSource.PLAYERS, 0.5f, 1f);

                    // 设置冷却时间（6秒）
                    if (!player.isCreative())
                        player.getCooldowns().addCooldown(mainHandStack.getItem(), 120);
                }
                case INSTALL_SCOPE -> {
                    if (player.getCooldowns().isOnCooldown(mainHandStack.getItem()))
                        return;
                    if (SniperRifleItem.hasScopeAttached(mainHandStack))
                        return;

                    // 检查是否有倍镜
                    boolean hasScope = false;
                    for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                        ItemStack invStack = player.getInventory().getItem(i);
                        if (invStack.is(TMMItems.SCOPE)) {
                            hasScope = true;
                            invStack.shrink(1); // 消耗一个倍镜
                            break;
                        }
                    }
                    if (!hasScope)
                        return;

                    // 安装倍镜
                    SniperRifleItem.setScopeAttached(mainHandStack, true);

                    // 发送倍镜状态更新给客户端
                    PacketTracker.sendToClient(player, new SniperScopeStateS2CPayload(true));

                    // 播放安装声音
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                            TMMSounds.ITEM_SCOPE_ATTACH, SoundSource.PLAYERS, 0.5f, 1f);

                    // 设置冷却时间（1秒）
                    if (!player.isCreative())
                        player.getCooldowns().addCooldown(mainHandStack.getItem(), 20);
                }
                case UNINSTALL_SCOPE -> {
                    if (player.getCooldowns().isOnCooldown(mainHandStack.getItem()))
                        return;
                    if (!SniperRifleItem.hasScopeAttached(mainHandStack))
                        return;

                    // 卸载倍镜
                    SniperRifleItem.setScopeAttached(mainHandStack, false);

                    // 发送倍镜状态更新给客户端（这会通知客户端退出开镜状态）
                    PacketTracker.sendToClient(player, new SniperScopeStateS2CPayload(false));

                    // 给予倍镜物品
                    player.getInventory().add(TMMItems.SCOPE.getDefaultInstance());

                    // 播放卸载声音
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                            TMMSounds.ITEM_SCOPE_DETACH, SoundSource.PLAYERS, 0.5f, 1f);

                    // 设置冷却时间（1秒）
                    if (!player.isCreative())
                        player.getCooldowns().addCooldown(mainHandStack.getItem(), 20);
                }
            }
        }
    }
}
