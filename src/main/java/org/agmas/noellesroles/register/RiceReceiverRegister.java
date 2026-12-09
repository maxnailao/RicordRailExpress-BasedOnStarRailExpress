package org.agmas.noellesroles.register;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.replay.GameReplayUtils;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.content.block_entity.DoorBlockEntity;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ItemSkinManager;
import io.wifi.starrailexpress.util.SREItemUtils;
import io.wifi.starrailexpress.util.SRENetworkMessageUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.client.screen.DetectiveInspectScreenHandler;
import org.agmas.noellesroles.client.screen.PostmanScreenHandler;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.content.entity.LockEntityManager;
import org.agmas.noellesroles.game.roles.innocence.athlete.AthletePlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.ayayaya.AyayayaPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.boxer.BoxerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.detective.AgentPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.locksmith_inspiration.LocksmithInspirationComponent;
import org.agmas.noellesroles.game.roles.innocence.psychologist.PsychologistPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.singer.SingerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.super_star.SuperStarPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.telegrapher.TelegrapherPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.veteran.VeteranKnifeHandler;
import org.agmas.noellesroles.game.roles.killer.conspirator.ConspiratorPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.stalker.StalkerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.admirer.AdmirerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.puppeteer.PuppeteerPlayerComponent;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.packet.GreatDetectiveRevealC2SPacket;
import org.agmas.noellesroles.packet.VeteranRollS2CPacket;
import org.agmas.noellesroles.packet.Loot.*;
import org.agmas.noellesroles.role.BounsRoles;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.innocence.GreatDetectiveRoleData;
import org.agmas.noellesroles.utils.Pair;
import org.agmas.noellesroles.utils.lottery.LotteryManager;

import java.util.ArrayList;
import java.util.List;

import static org.agmas.noellesroles.RicesRoleRhapsody.*;

/**
 * Rice's Role Rhapsody 服务端网络包接收器注册，
 * 从 {@link org.agmas.noellesroles.RicesRoleRhapsody} 的 registerPackets() 中按类别剥离归一化而来。
 *
 * <p>数据包 Type 常量（CONSPIRATOR_PACKET 等）通过对
 * {@link org.agmas.noellesroles.RicesRoleRhapsody} 的静态导入解析。
 */
public class RiceReceiverRegister {

    private static final int VETERAN_DASH_COOLDOWN_TICKS = 30 * 20;
    private static final double VETERAN_DASH_SPEED = 1.25D;

    public static void registerReceivers() {
        // 撬锁
        ServerPlayNetworking.registerGlobalReceiver(LOCK_GAME_PACKET, (payload, context) -> {
            ServerPlayer player = context.player();
            ItemStack lockPick = player.getItemInHand(InteractionHand.MAIN_HAND);
            boolean isLockPick = false;
            for (var item : LockEntityManager.getInstance().getCanBeUsedToUnLock()) {
                if (lockPick.is(item)) {
                    isLockPick = true;
                    break;
                }
            }
            if (payload.result()) {
                context.player().displayClientMessage(
                        Component.translatable("message.lock.unlock").withStyle(ChatFormatting.GREEN), true);
                // context.player().playSound(SoundEvents.ANVIL_PLACE, 1f, 2f);
                context.server().execute(() -> {
                    context.player().playNotifySound(SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.5f, 2f);
                });
                LockEntityManager.getInstance().removeLockEntity(payload.pos(), payload.entityId());
                // 把锁附近的门解锁（如果还有锁则不会成功解锁）
                Level world = context.player().level();
                BlockEntity blockEntity = world.getBlockEntity(payload.pos().below());
                if (blockEntity instanceof DoorBlockEntity door) {
                    LockEntityManager.lockNearByDoors(door, world, false);
                }

            } else if (isLockPick) {
                context.server().execute(() -> {
                    context.player().playNotifySound(SoundEvents.ANVIL_DESTROY, SoundSource.BLOCKS, 0.5f, 1f);
                });
                context.player().displayClientMessage(
                        Component.translatable("message.lock.failed").withStyle(ChatFormatting.RED), true);
                if (!lockPick.is(ModItems.MASTER_KEY)) {
                    lockPick.shrink(1);
                }
            }
        });

        // 配钥
        ServerPlayNetworking.registerGlobalReceiver(KEY_FORGE_GAME_PACKET, (payload, context) -> {
            ServerPlayer player = context.player();
            int difficulty = payload.difficulty();
            if (difficulty < 1 || difficulty > 6) {
                return;
            }

            int inspirationCost;
            switch (difficulty) {
                case 1:
                    inspirationCost = 2;
                    break;
                case 2:
                    inspirationCost = 3;
                    break;
                case 3:
                    inspirationCost = 4;
                    break;
                case 4:
                    inspirationCost = 7;
                    break;
                case 5:
                    inspirationCost = 8;
                    break;
                case 6:
                    inspirationCost = 9;
                    break;
                default:
                    inspirationCost = 0;
                    break;
            }

            ItemStack mainHand = player.getItemInHand(InteractionHand.MAIN_HAND);
            ItemStack offHand = player.getItemInHand(InteractionHand.OFF_HAND);
            InteractionHand consumeHand = null;
            if (mainHand.is(ModItems.NOELL_KEY_BLANK)) {
                consumeHand = InteractionHand.MAIN_HAND;
            } else if (offHand.is(ModItems.NOELL_KEY_BLANK)) {
                consumeHand = InteractionHand.OFF_HAND;
            }
            if (consumeHand == null) {
                return;
            }

            LocksmithInspirationComponent inspirationComponent = ModComponents.LOCKSMITH_INSPIRATION.get(player);
            if (!player.isCreative() && !inspirationComponent.consumeInspiration(inspirationCost)) {
                player.displayClientMessage(
                        Component.translatable("message.noellesroles.locksmith.inspiration_insufficient",
                                inspirationCost, inspirationComponent.getInspirationPoints())
                                .withStyle(ChatFormatting.RED),
                        true);
                return;
            }

            ItemStack keyBlank = player.getItemInHand(consumeHand);
            if (!player.isCreative()) {
                keyBlank.shrink(1);
            }

            if (!payload.success()) {
                player.displayClientMessage(
                        Component.translatable("message.noellesroles.key_forge.failed").withStyle(ChatFormatting.RED),
                        true);
                return;
            }

            ItemStack reward = switch (difficulty) {
                case 1 -> ModItems.MASTER_KEY_P.getDefaultInstance();
                case 2 -> TMMItems.IRON_DOOR_KEY.getDefaultInstance();
                case 3 -> TMMItems.CROWBAR.getDefaultInstance();
                case 4 -> ModItems.MASTER_KEY.getDefaultInstance();
                case 5 -> TMMItems.LOCKPICK.getDefaultInstance();
                case 6 -> ModItems.NOELL_ARTISAN_KEY.getDefaultInstance();
                default -> ItemStack.EMPTY;
            };
            if (reward.isEmpty()) {
                return;
            }

            if (!player.addItem(reward)) {
                player.drop(reward, false);
            }
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.key_forge.success").withStyle(ChatFormatting.GREEN),
                    true);
        });

        // 处理阴谋家猜测包
        ServerPlayNetworking.registerGlobalReceiver(CONSPIRATOR_PACKET, (payload, context) -> {
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(context.player().level());

            // 验证玩家是阴谋家；JiaLe 杀手选中「阴谋书页」后也可以使用
            boolean isJiaLe = gameWorld.isRole(context.player(), ModRoles.JIALE_KILLER);
            if (!gameWorld.isRole(context.player(), ModRoles.CONSPIRATOR) && !isJiaLe)
                return;

            // 验证玩家存活
            if (!GameUtils.isPlayerAliveAndSurvival(context.player()))
                return;

            // 验证目标玩家
            if (payload.targetPlayer() == null)
                return;
            Player target = context.player().level().getPlayerByUUID(payload.targetPlayer());
            if (target == null)
                return;

            // 验证角色 ID
            if (payload.roleId() == null || payload.roleId().isEmpty())
                return;
            ResourceLocation roleId = ResourceLocation.tryParse(payload.roleId());
            if (roleId == null)
                return;

            // 验证玩家持有书页物品
            ItemStack mainHand = context.player().getItemInHand(InteractionHand.MAIN_HAND);
            ItemStack offHand = context.player().getItemInHand(InteractionHand.OFF_HAND);
            boolean hasPage = mainHand.is(ModItems.CONSPIRACY_PAGE) || offHand.is(ModItems.CONSPIRACY_PAGE);

            if (!hasPage)
                return;

            // 执行猜测
            if (isJiaLe) {
                var data = org.agmas.noellesroles.game.roles.killer.jialekiller.JiaLeKillerRoleData
                        .of(context.player());
                if (data == null || !data.hasAbility(
                        org.agmas.noellesroles.game.roles.killer.jialekiller.JiaLeAbility.CONSPIRACY_PAGE)) {
                    return;
                }
                data.makeConspiracyGuess(context.player(), payload.targetPlayer(), roleId);
            } else {
                ConspiratorPlayerComponent component = ModComponents.CONSPIRATOR.get(context.player());
                boolean correct = component.makeGuess(payload.targetPlayer(), roleId);
                if (correct) {
                    // 防止警告罢了
                }
            }
            // 消耗书页物品
            if (mainHand.is(ModItems.CONSPIRACY_PAGE)) {
                mainHand.shrink(1);
            } else if (offHand.is(ModItems.CONSPIRACY_PAGE)) {
                offHand.shrink(1);
            }
        });

        // 处理电报员消息包
        ServerPlayNetworking.registerGlobalReceiver(TELEGRAPHER_PACKET, (payload, context) -> {
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(context.player().level());

            // 验证玩家存活
            if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(context.player()))
                return;

            // 验证消息不为空
            if (payload.message() == null || payload.message().trim().isEmpty())
                return;

            // 模仿者使用电报员能力
            if (gameWorld.isRole(context.player(), ModRoles.IMITATOR)) {
                org.agmas.noellesroles.game.roles.killer.imitator.ImitatorPlayerComponent imitComp =
                        org.agmas.noellesroles.component.ModComponents.IMITATOR.get(context.player());
                imitComp.useMessageAbility(context.player(), payload.message());
                return;
            }

            // 验证玩家是电报员
            if (!gameWorld.isRole(context.player(), BounsRoles.TELEGRAPHER))
                return;

            // 获取电报员组件并发送消息
            TelegrapherPlayerComponent telegrapherComp = ModComponents.TELEGRAPHER.get(context.player());
            telegrapherComp.sendAnonymousMessage(payload.message());
        });

        // 处理射命丸文传递包
        ServerPlayNetworking.registerGlobalReceiver(POSTMAN_PACKET, (payload, context) -> {
            // 验证玩家存活
            if (!GameUtils.isPlayerAliveAndSurvival(context.player()))
                return;

            // 获取玩家的射命丸文组件
            AyayayaPlayerComponent postmanComp = ModComponents.AYAYAYA.get(context.player());

            // 根据不同操作处理（部分操作需要验证是否射命丸文角色）
            switch (payload.action()) {
                case OPEN_DELIVERY -> {
                    // 只有射命丸文才能发起传递
                    // if (!gameWorld.isRole(context.player(), ModRoles.POSTMAN)) return;

                    // 验证目标玩家存在且存活
                    Player target = context.player().level().getPlayerByUUID(payload.targetPlayer());
                    if (target == null || !GameUtils.isPlayerAliveAndSurvival(target))
                        return;

                    // 开始传递
                    postmanComp.startDelivery(payload.targetPlayer(), target.getName().getString());

                    // 通知目标玩家
                    AyayayaPlayerComponent targetComp = ModComponents.AYAYAYA.get(target);
                    targetComp.receiveDelivery(context.player().getUUID(), context.player().getName().getString());

                    // 打开射命丸文界面 - 使用 ExtendedScreenHandlerFactory 传递 UUID
                    if (context.player() instanceof ServerPlayer serverPlayer) {
                        serverPlayer.openMenu(
                                new net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory<java.util.UUID>() {
                                    @Override
                                    public Component getDisplayName() {
                                        return Component.translatable("screen.noellesroles.postman.title");
                                    }

                                    @Override
                                    public net.minecraft.world.inventory.AbstractContainerMenu createMenu(int syncId,
                                            net.minecraft.world.entity.player.Inventory playerInventory,
                                            Player player) {
                                        return new PostmanScreenHandler(syncId, playerInventory,
                                                payload.targetPlayer());
                                    }

                                    @Override
                                    public java.util.UUID getScreenOpeningData(ServerPlayer player) {
                                        return payload.targetPlayer();
                                    }
                                });
                    }

                    // 同时为目标玩家打开界面
                    if (target instanceof ServerPlayer serverTarget) {
                        final java.util.UUID postmanUuid = context.player().getUUID();
                        serverTarget.openMenu(
                                new net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory<java.util.UUID>() {
                                    @Override
                                    public Component getDisplayName() {
                                        return Component.translatable("screen.noellesroles.postman.title");
                                    }

                                    @Override
                                    public net.minecraft.world.inventory.AbstractContainerMenu createMenu(int syncId,
                                            net.minecraft.world.entity.player.Inventory playerInventory,
                                            Player player) {
                                        return new PostmanScreenHandler(syncId, playerInventory, postmanUuid);
                                    }

                                    @Override
                                    public java.util.UUID getScreenOpeningData(ServerPlayer player) {
                                        return postmanUuid;
                                    }
                                });
                    }
                }
                case SET_ITEM -> {
                    // 验证玩家有有效的传递会话
                    if (!postmanComp.isDeliveryActive())
                        return;

                    // 放入物品
                    postmanComp.setItem(payload.item(), !postmanComp.isReceiver);
                }
                case CONFIRM -> {
                    // 验证玩家有有效的传递会话
                    if (!postmanComp.isDeliveryActive())
                        return;

                    // 获取对方组件
                    if (postmanComp.deliveryTarget == null)
                        return;
                    Player target = context.player().level().getPlayerByUUID(postmanComp.deliveryTarget);
                    if (target == null)
                        return;
                    AyayayaPlayerComponent targetComp = ModComponents.AYAYAYA.get(target);

                    // 确认交换 - 同步更新双方组件
                    boolean isPostman = !postmanComp.isReceiver;

                    // 更新自己的组件
                    if (isPostman) {
                        postmanComp.senderConfirmed = true;
                        targetComp.senderConfirmed = true; // 同步到对方
                    } else {
                        postmanComp.targetConfirmed = true;
                        targetComp.targetConfirmed = true; // 同步到对方
                    }
                    postmanComp.sync();
                    targetComp.sync();

                    // 检查是否双方都确认（使用自己组件中的状态）
                    if (postmanComp.senderConfirmed && postmanComp.targetConfirmed) {
                        // 执行交换
                        ItemStack postmanItem = postmanComp.putItem.copy();
                        ItemStack targetItem = postmanComp.targetItem.copy();

                        // 确定谁是射命丸文谁是接收方
                        Player postmanPlayer = isPostman ? context.player() : target;
                        Player receiverPlayer = isPostman ? target : context.player();

                        // 射命丸文收到接收方的物品，接收方收到射命丸文的物品
                        if (!targetItem.isEmpty()) {
                            postmanPlayer.addItem(targetItem);
                        }
                        if (!postmanItem.isEmpty()) {
                            receiverPlayer.addItem(postmanItem);
                        }

                        // 消耗射命丸文的传递盒
                        consumeDeliveryBox(postmanPlayer);

                        // 重置双方状态（这会触发 isDeliveryActive() 返回 false）
                        postmanComp.init();
                        targetComp.init();
                        // 回放记录：传递盒双方交换物品
                        SRE.REPLAY_MANAGER.recordCustomEvent(
                            Component.translatable("replay.event.shameimaru.exchange_box",
                                GameReplayUtils.getReplayPlayerDisplayText(postmanPlayer, true),
                                GameReplayUtils.getReplayPlayerDisplayText(receiverPlayer, true)));

                        // 关闭双方界面
                        if (context.player() instanceof ServerPlayer serverPlayer) {
                            serverPlayer.closeContainer();
                        }
                        if (target instanceof ServerPlayer serverTarget) {
                            serverTarget.closeContainer();
                        }
                    }
                }
                case CANCEL -> {
                    // 验证玩家有有效的传递会话
                    if (!postmanComp.isDeliveryActive())
                        return;

                    // 取消传递 - 射命丸文和接收方都可以取消
                    if (postmanComp.deliveryTarget != null) {
                        Player target = context.player().level().getPlayerByUUID(postmanComp.deliveryTarget);
                        if (target != null) {
                            AyayayaPlayerComponent targetComp = ModComponents.AYAYAYA.get(target);
                            targetComp.init();
                        }
                    }
                    postmanComp.init();
                }
            }
        });

        // 处理探员审查包
        ServerPlayNetworking.registerGlobalReceiver(DETECTIVE_PACKET, (payload, context) -> {
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(context.player().level());

            // 验证玩家是探员
            if (!gameWorld.isRole(context.player(), ModRoles.AGENT))
                return;

            // 验证玩家存活
            if (!GameUtils.isPlayerAliveAndSurvival(context.player()))
                return;

            // 获取探员组件
            AgentPlayerComponent component = ModComponents.AGENT.get(context.player());

            // 检查技能冷却
            if (!component.canUseAbility()) {
                context.player()
                        .displayClientMessage(Component.translatable("message.noellesroles.detective.on_cooldown",
                                String.format("%.1f", component.getCooldownSeconds())), true);
                return;
            }

            // 获取玩家商店组件，检查金币
            SREPlayerShopComponent shopComponent = SREPlayerShopComponent.KEY.get(context.player());
            if (shopComponent.balance < AgentPlayerComponent.INSPECT_COST) {
                context.player().displayClientMessage(
                        Component.translatable("message.noellesroles.detective.insufficient_funds"), true);
                return;
            }

            // 验证目标玩家
            Player target = context.player().level().getPlayerByUUID(payload.targetUuid());
            if (target == null || !GameUtils.isPlayerAliveAndSurvival(target)) {
                context.player().displayClientMessage(
                        Component.translatable("message.noellesroles.detective.invalid_target"), true);
                return;
            }

            // 不能审查自己
            if (target.getUUID().equals(context.player().getUUID())) {
                context.player().displayClientMessage(
                        Component.translatable("message.noellesroles.detective.cannot_inspect_self"), true);
                return;
            }

            // 扣除金币
            shopComponent.addToBalance(-AgentPlayerComponent.INSPECT_COST);

            // 设置冷却
            component.setCooldown(AgentPlayerComponent.INSPECT_COOLDOWN);

            // 开始审查
            component.startInspecting((ServerPlayer) target);
            // 回放记录：探员审查玩家物品栏
            SRE.REPLAY_MANAGER.recordCustomEvent(
                Component.translatable("replay.event.agent.inspect_inventory",
                    GameReplayUtils.getReplayPlayerDisplayText(context.player(), true),
                    GameReplayUtils.getReplayPlayerDisplayText(target, true)));

            // 打开只读的侦探审查界面
            if (context.player() instanceof ServerPlayer serverPlayer) {
                serverPlayer.openMenu(
                        new net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory<java.util.UUID>() {
                            @Override
                            public Component getDisplayName() {
                                return Component.translatable("container.noellesroles.detective.inspect",
                                        target.getName());
                            }

                            @Override
                            public net.minecraft.world.inventory.AbstractContainerMenu createMenu(int syncId,
                                    net.minecraft.world.entity.player.Inventory playerInventory, Player player) {
                                return new DetectiveInspectScreenHandler(syncId, playerInventory,
                                        (ServerPlayer) target);
                            }

                            @Override
                            public java.util.UUID getScreenOpeningData(ServerPlayer player) {
                                return target.getUUID();
                            }
                        });
            }
        });

        // 处理大侦探「目标情况」包：方位快照或生死，每名凶手只能查明一项
        ServerPlayNetworking.registerGlobalReceiver(GreatDetectiveRevealC2SPacket.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());

            // 验证玩家是大侦探且存活
            if (!gameWorld.isRole(player, ModRoles.GREAT_DETECTIVE))
                return;
            if (!GameUtils.isPlayerAliveAndSurvival(player))
                return;
            if (payload.killer() == null)
                return;

            GreatDetectiveRoleData comp = RoleData.getNullable(GreatDetectiveRoleData.class, player);
            if (comp == null)
                return;

            // 至少 3 条线索才能查明目标情况
            if (comp.clueCount(payload.killer()) < 3)
                return;
            // 方位与生死互斥：已查明过任意一项就冻结，不再刷新
            if (comp.hasTargetReveal(payload.killer()))
                return;

            Player killer = player.level().getPlayerByUUID(payload.killer());
            boolean killerAlive = killer != null && killer.level() == player.level()
                    && GameUtils.isPlayerAliveAndSurvival(killer);

            if (payload.mode() == GreatDetectiveRevealC2SPacket.MODE_VITAL) {
                comp.setRevealedVital(payload.killer(), killerAlive);
                SRENetworkMessageUtils.sendBroadcast(player,
                        Component.translatable(killerAlive
                                        ? "message.noellesroles.great_detective.target_vital_alive"
                                        : "message.noellesroles.great_detective.target_vital_dead")
                                .withStyle(killerAlive ? ChatFormatting.GREEN : ChatFormatting.GRAY));
            } else {
                int distance = -1;
                if (killerAlive) {
                    distance = (int) Math.round(player.distanceTo(killer));
                }
                comp.setRevealedDistance(payload.killer(), distance);
                if (distance < 0) {
                    SRENetworkMessageUtils.sendBroadcast(player,
                            Component.translatable("message.noellesroles.great_detective.target_distance_unknown")
                                    .withStyle(ChatFormatting.GRAY));
                } else {
                    SRENetworkMessageUtils.sendBroadcast(player,
                            Component.translatable("message.noellesroles.great_detective.target_distance", distance)
                                    .withStyle(ChatFormatting.AQUA));
                }
            }
        });

        // 处理斗士技能包（扮演者伪装为斗士时可转发使用）
        ServerPlayNetworking.registerGlobalReceiver(BOXER_ABILITY_PACKET, (payload, context) -> {
            org.agmas.noellesroles.game.roles.killer.banyanzhe.BanyanzhePlayerComponent
                    .runAsDisguisedRole(context.player(), () -> {
                        if (RoleSkill.blockForSpectator(context.player()))
                            return;
                        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(context.player().level());

                        // 验证玩家是斗士（伪装中的扮演者由伪装上下文放行）
                        if (!gameWorld.isRole(context.player(), ModRoles.FIGHTER))
                            return;

                        // 验证玩家存活
                        if (!GameUtils.isPlayerAliveAndSurvival(context.player()))
                            return;

                        // 获取斗士组件
                        BoxerPlayerComponent boxerComponent = ModComponents.FIGHTER.get(context.player());

                        // 在服务端使用技能
                        boxerComponent.useAbility();
                        ConfigWorldComponent.onPlayerUsedSkill(context.player());
                    });
        });

        // 处理跟踪者窥视包
        ServerPlayNetworking.registerGlobalReceiver(STALKER_GAZE_PACKET, (payload, context) -> {
            if (RoleSkill.blockForSpectator(context.player()))
                return;
            // 获取跟踪者组件
            StalkerPlayerComponent stalkerComp = ModComponents.STALKER.get(context.player());

            // 验证是跟踪者
            if (!stalkerComp.isActiveStalker())
                return;

            // 验证玩家存活
            if (!GameUtils.isPlayerAliveAndSurvival(context.player()))
                return;

            // 只有一阶段和二阶段能使用窥视
            if (stalkerComp.phase > 2)
                return;

            if (payload.gazing()) {
                stalkerComp.startGazing();
                ConfigWorldComponent.onPlayerUsedSkill(context.player());
            } else {
                stalkerComp.stopGazing();
            }
        });

        // 处理跟踪者突进包
        ServerPlayNetworking.registerGlobalReceiver(STALKER_DASH_PACKET, (payload, context) -> {
            if (RoleSkill.blockForSpectator(context.player()))
                return;
            // 获取跟踪者组件
            StalkerPlayerComponent stalkerComp = ModComponents.STALKER.get(context.player());

            // 验证是跟踪者
            if (!stalkerComp.isActiveStalker())
                return;

            // 验证玩家存活
            if (!GameUtils.isPlayerAliveAndSurvival(context.player()))
                return;

            // 只有三阶段能使用突进
            if (stalkerComp.phase != 3 || !stalkerComp.dashModeActive)
                return;

            if (payload.charging()) {
                stalkerComp.startCharging();
                ConfigWorldComponent.onPlayerUsedSkill(context.player());
            } else {
                stalkerComp.releaseCharge();
            }
        });

        // 处理运动员技能包（扮演者伪装为运动员时可转发使用）
        ServerPlayNetworking.registerGlobalReceiver(ATHLETE_ABILITY_PACKET, (payload, context) -> {
            org.agmas.noellesroles.game.roles.killer.banyanzhe.BanyanzhePlayerComponent
                    .runAsDisguisedRole(context.player(), () -> {
                        if (RoleSkill.blockForSpectator(context.player()))
                            return;
                        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(context.player().level());

                        // 验证玩家是运动员（伪装中的扮演者由伪装上下文放行）
                        if (!gameWorld.isRole(context.player(), ModRoles.ATHLETE))
                            return;

                        // 验证玩家存活
                        if (!GameUtils.isPlayerAliveAndSurvival(context.player()))
                            return;

                        // 获取运动员组件
                        AthletePlayerComponent athleteComponent = ModComponents.ATHLETE.get(context.player());

                        // 在服务端使用技能
                        athleteComponent.useAbility();
                        ConfigWorldComponent.onPlayerUsedSkill(context.player());
                    });
        });

        // 处理慕恋者窥视包
        ServerPlayNetworking.registerGlobalReceiver(ADMIRER_GAZE_PACKET, (payload, context) -> {
            if (RoleSkill.blockForSpectator(context.player()))
                return;
            // 获取慕恋者组件
            AdmirerPlayerComponent admirerComp = ModComponents.ADMIRER.get(context.player());

            // 验证是慕恋者
            if (!admirerComp.isActiveAdmirer())
                return;
            // 验证玩家存活
            if (!GameUtils.isPlayerAliveAndSurvival(context.player()))
                return;

            if (payload.gazing()) {
                admirerComp.startGazing();
                ConfigWorldComponent.onPlayerUsedSkill(context.player());
            } else {
                admirerComp.stopGazing();
            }
        });

        // 处理设陷者技能包
        ServerPlayNetworking.registerGlobalReceiver(TRAPPER_PACKET, (payload, context) -> {
            if (RoleSkill.blockForSpectator(context.player()))
                return;
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(context.player().level());

            // 验证玩家是设陷者
            if (!gameWorld.isRole(context.player(), ModRoles.TRAPPER))
                return;

            // 验证玩家存活
            if (!GameUtils.isPlayerAliveAndSurvival(context.player()))
                return;

            var trapperComp = io.wifi.starrailexpress.api.data.RoleData.getNullable(
                    org.agmas.noellesroles.role_data.killer.TrapperRoleData.class, context.player());
            if (trapperComp != null) {
                trapperComp.tryPlaceTrap();
            }
            ConfigWorldComponent.onPlayerUsedSkill(context.player());
        });

        // 处理设陷者切换陷阱类型包
        ServerPlayNetworking.registerGlobalReceiver(TRAPPER_SWITCH_PACKET, (payload, context) -> {
            if (RoleSkill.blockForSpectator(context.player()))
                return;
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(context.player().level());

            // 验证玩家是设陷者
            if (!gameWorld.isRole(context.player(), ModRoles.TRAPPER))
                return;

            // 验证玩家存活
            if (!GameUtils.isPlayerAliveAndSurvival(context.player()))
                return;

            var trapperComp = io.wifi.starrailexpress.api.data.RoleData.getNullable(
                    org.agmas.noellesroles.role_data.killer.TrapperRoleData.class, context.player());
            if (trapperComp != null) {
                trapperComp.switchTrapType();
            }
            ConfigWorldComponent.onPlayerUsedSkill(context.player());
        });

        // 处理明星技能包
        ServerPlayNetworking.registerGlobalReceiver(STAR_ABILITY_PACKET, (payload, context) -> {
            if (RoleSkill.blockForSpectator(context.player()))
                return;
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(context.player().level());

            // 验证玩家是明星
            if (!gameWorld.isRole(context.player(), ModRoles.SUPERSTAR))
                return;

            // 验证玩家存活
            if (!GameUtils.isPlayerAliveAndSurvival(context.player()))
                return;

            // 获取明星组件并使用技能
            SuperStarPlayerComponent starComp = ModComponents.STAR.get(context.player());
            starComp.useAbility();
            ConfigWorldComponent.onPlayerUsedSkill(context.player());
        });

        // 处理歌手技能包
        ServerPlayNetworking.registerGlobalReceiver(SINGER_ABILITY_PACKET, (payload, context) -> {
            if (RoleSkill.blockForSpectator(context.player()))
                return;
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(context.player().level());

            // 验证玩家是歌手
            if (!gameWorld.isRole(context.player(), ModRoles.SINGER))
                return;

            // 验证玩家存活
            if (!GameUtils.isPlayerAliveAndSurvival(context.player()))
                return;

            // 获取歌手组件并使用技能
            SingerPlayerComponent singerComp = ModComponents.SINGER.get(context.player());
            singerComp.useAbility();
            ConfigWorldComponent.onPlayerUsedSkill(context.player());
        });

        // 处理退伍军人持刀冲刺包（扮演者伪装为退伍军人时可转发使用）
        ServerPlayNetworking.registerGlobalReceiver(VETERAN_DASH_PACKET, (payload, context) -> {
            org.agmas.noellesroles.game.roles.killer.banyanzhe.BanyanzhePlayerComponent
                    .runAsDisguisedRole(context.player(), () -> handleVeteranDash(context.player()));
        });

        // 处理心理学家治疗包
        ServerPlayNetworking.registerGlobalReceiver(PSYCHOLOGIST_PACKET, (payload, context) -> {
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(context.player().level());

            // 验证玩家是心理学家
            if (!gameWorld.isRole(context.player(), ModRoles.PSYCHOLOGIST))
                return;

            // 验证玩家存活
            if (!GameUtils.isPlayerAliveAndSurvival(context.player()))
                return;

            // 验证目标玩家
            Player target = context.player().level().getPlayerByUUID(payload.targetUuid());
            if (target == null) {
                context.player().displayClientMessage(
                        Component.translatable("message.noellesroles.psychologist.invalid_target"), true);
                return;
            }

            // 获取心理学家组件并开始治疗
            PsychologistPlayerComponent psychComp = ModComponents.PSYCHOLOGIST.get(context.player());
            psychComp.startHealing(target);
            ConfigWorldComponent.onPlayerUsedSkill(context.player());
        });

        // 处理梦魇恐惧技能包
        ServerPlayNetworking.registerGlobalReceiver(MENGYAN_PACKET, (payload, context) -> {
            ServerPlayer player = context.player();
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());

            // 验证玩家是梦魇
            if (!gameWorld.isRole(player, ModRoles.MENGYAN)) return;

            // 验证玩家存活
            if (!GameUtils.isPlayerAliveAndSurvival(player)) return;

            // 检查技能冷却
            ResourceLocation mengyanSkillId = ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "mengyan_fear");
            SREAbilityPlayerComponent ability = SREAbilityPlayerComponent.KEY.get(player);
            if (!ability.canUseSkill(mengyanSkillId)) {
                var state = ability.getSkillState(mengyanSkillId);
                player.displayClientMessage(
                        Component.translatable("message.sre.skill.cooldown",
                                String.format("%.1f", state.cooldown / 20.0F))
                                .withStyle(ChatFormatting.RED), true);
                return;
            }

            // 验证目标玩家
            Player target = player.level().getPlayerByUUID(payload.targetUuid());
            if (target == null || target == player) {
                player.displayClientMessage(
                        Component.translatable("message.noellesroles.mengyan.target_invalid"), true);
                return;
            }

            // 验证目标必须是平民阵营
            SRERole targetRole = gameWorld.getRole(target);
            if (targetRole == null || !targetRole.isInnocent()) {
                player.displayClientMessage(
                        Component.translatable("message.noellesroles.mengyan.target_not_innocent")
                                .withStyle(ChatFormatting.RED), true);
                return;
            }

            // 获取梦魇组件并施放恐惧
            org.agmas.noellesroles.game.roles.killer.mengyan.MengyanPlayerComponent mengyanComp =
                    ModComponents.MENGYAN.get(player);
            if (mengyanComp.useSkill(payload.targetUuid())) {
                // 技能成功，设置75秒冷却并触发事件
                ability.getSkillState(mengyanSkillId).cooldown = 1500; // 75s = 1500tick
                ability.sync();
                ConfigWorldComponent.onPlayerUsedSkill(player);
            }
        });

        // 处理傀儡师技能包
        ServerPlayNetworking.registerGlobalReceiver(PUPPETEER_PACKET, (payload, context) -> {
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(context.player().level());

            // 获取傀儡师组件
            PuppeteerPlayerComponent puppeteerComp = ModComponents.PUPPETEER.get(context.player());

            // 验证玩家是傀儡师（通过角色检查或组件检查，与客户端保持一致）
            boolean isPuppeteer = gameWorld.isRole(context.player(), ModRoles.PUPPETEER);
            boolean isActivePuppeteer = puppeteerComp.isActivePuppeteer();

            if (!isPuppeteer && !isActivePuppeteer) {
                return;
            }

            // 验证玩家存活
            if (!GameUtils.isPlayerAliveAndSurvival(context.player()))
                return;

            switch (payload.action()) {
                case USE_PUPPET -> {
                    // 使用假人技能 - 详细验证在 usePuppetAbility() 中处理
                    if (puppeteerComp.phase == 2) {
                        puppeteerComp.usePuppetAbility();
                        ConfigWorldComponent.onPlayerUsedSkill(context.player());
                    }
                }
                case RETURN_TO_BODY -> {
                    // 主动返回本体
                    if (puppeteerComp.isControllingPuppet) {
                        puppeteerComp.returnToBody(false);
                    }
                }
            }
        });

        // 处理卡池信息请求包：返回缺失的卡池
        ServerPlayNetworking.registerGlobalReceiver(LOOT_POOLS_INFO_REQUEST_PACKET, (payload, context) -> {
            List<LotteryManager.LotteryPool> missingPools = new ArrayList<>();
            for (int poolID : payload.poolIds()) {
                LotteryManager.LotteryPool lotteryPool = LotteryManager.getInstance().getLotteryPool(poolID);
                if (lotteryPool != null)
                    missingPools.add(lotteryPool);
            }
            ServerPlayNetworking.send(context.player(), new LootPoolsInfoS2CPacket(missingPools));
        });

        ServerPlayNetworking.registerGlobalReceiver(LOOT_POOLS_INFO_CHECK_CLIENT_PACKET, (payload, context) -> {
            ServerPlayNetworking.send(context.player(), new LootPoolsInfoCheckS2CPacket(
                    LotteryManager.getInstance().getPoolIDs()));
        });

        // 处理抽奖请求包
        ServerPlayNetworking.registerGlobalReceiver(LOOT_REQUIRE_PACKET, (payload, context) -> {
            ServerPlayer player = context.player();
            if (player == null)
                return;
            LotteryManager.LotteryPool pool = LotteryManager.getInstance().getLotteryPool(payload.poolID());
            if (pool == null) {
                player.sendSystemMessage(Component.translatable("message.noellesroles.loot.limit", payload.poolID()));
                return;
            }
            // 抽数不足：通知客户端在抽奖页弹出提示
            if (!LotteryManager.getInstance().canRoll(player)) {
                ServerPlayNetworking.send(player, new LootFailNoticeS2CPacket(payload.poolID(), 0));
                return;
            }
            boolean[] newSkin = new boolean[1];
            Pair<Integer, Integer> rollID = pool.rollOnce(player, newSkin);
            if (rollID.first != -1) {
                ServerPlayNetworking.send(player,
                        new LootResultS2CPacket(payload.poolID(), rollID.first, rollID.second, newSkin[0]));
                // 抽一次减一次抽奖机会
                LotteryManager.getInstance().addOrDegreeLotteryChance(player, -1);
                // 抽奖后立即同步硬币/抽数/保底，回到抽奖主页时实时刷新
                ServerPlayNetworking.send(player, new LootDataRefreshS2CPacket(
                        ItemSkinManager.getCoinNum(player), ItemSkinManager.getLootChance(player),
                        org.agmas.noellesroles.utils.lottery.LotteryRecordStorage.getInstance()
                                .getPlayerLotteryRecord(player.getUUID()).getPityCount()));
            }
        });

        // 处理十连抽请求包
        ServerPlayNetworking.registerGlobalReceiver(LOOT_MULTI_REQUIRE_PACKET, (payload, context) -> {
            ServerPlayer player = context.player();
            if (player == null)
                return;
            int count = payload.count();
            if (count < 1 || count > 10)
                return;
            LotteryManager.LotteryPool pool = LotteryManager.getInstance().getLotteryPool(payload.poolID());
            if (pool == null) {
                player.sendSystemMessage(Component.translatable("message.noellesroles.loot.limit", payload.poolID()));
                return;
            }
            // 十连要求抽数充足：不足则整单拒绝并通知客户端弹出提示
            if (ItemSkinManager.getLootChance(player) < count) {
                ServerPlayNetworking.send(player, new LootFailNoticeS2CPacket(payload.poolID(), 0));
                return;
            }
            java.util.List<int[]> results = new java.util.ArrayList<>();
            for (int i = 0; i < count; ++i) {
                if (!LotteryManager.getInstance().canRoll(player))
                    break;
                boolean[] newSkin = new boolean[1];
                Pair<Integer, Integer> rollID = pool.rollOnce(player, newSkin);
                if (rollID.first != -1) {
                    results.add(new int[]{rollID.first, rollID.second, newSkin[0] ? 1 : 0});
                    LotteryManager.getInstance().addOrDegreeLotteryChance(player, -1);
                }
            }
            if (!results.isEmpty()) {
                ServerPlayNetworking.send(player, new LootMultiResultS2CPacket(payload.poolID(), results));
                // 十连后同步剩余抽数、累计折币收益与保底进度
                ServerPlayNetworking.send(player, new LootDataRefreshS2CPacket(
                        ItemSkinManager.getCoinNum(player), ItemSkinManager.getLootChance(player),
                        org.agmas.noellesroles.utils.lottery.LotteryRecordStorage.getInstance()
                                .getPlayerLotteryRecord(player.getUUID()).getPityCount()));
            } else {
                ServerPlayNetworking.send(player, new LootFailNoticeS2CPacket(payload.poolID(), 0));
            }
        });

        // 处理购买抽数请求包：500 硬币/抽，服务端校验扣款
        ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.Loot.LootBuyChanceC2SPacket.ID,
                (payload, context) -> {
                    ServerPlayer player = context.player();
                    if (player == null)
                        return;
                    int count = payload.count();
                    if (count < 1 || count > 10)
                        return;
                    int cost = LotteryManager.LOTTERY_CHANCE_COIN_COST * count;
                    int coin = ItemSkinManager.getCoinNum(player);
                    if (coin < cost) {
                        player.sendSystemMessage(Component.literal("硬币不足：购买 " + count + " 抽需要 " + cost
                                + " 硬币，当前仅有 " + coin + " 硬币"));
                        return;
                    }
                    ItemSkinManager.addCoinNum(player, -cost);
                    LotteryManager.getInstance().addOrDegreeLotteryChance(player, count);
                    ServerPlayNetworking.send(player, new LootDataRefreshS2CPacket(
                            ItemSkinManager.getCoinNum(player), ItemSkinManager.getLootChance(player),
                            org.agmas.noellesroles.utils.lottery.LotteryRecordStorage.getInstance()
                                    .getPlayerLotteryRecord(player.getUUID()).getPityCount()));
                });

        // 处理抽奖结果快速出售请求包：仅允许出售抽奖后窗口期内新解锁的皮肤，价格以服务端重算为准
        ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.Loot.LootSellC2SPacket.ID,
                (payload, context) -> {
                    ServerPlayer player = context.player();
                    if (player == null)
                        return;
                    int total = LotteryManager.getInstance()
                            .sellLootResults(player, payload.poolID(), payload.results());
                    if (total > 0)
                        player.sendSystemMessage(Component.literal("快速出售成功，获得 " + total + " 硬币！"));
                    else
                        player.sendSystemMessage(Component.literal("本次抽奖没有可出售的皮肤"));
                    ServerPlayNetworking.send(player, new LootDataRefreshS2CPacket(
                            ItemSkinManager.getCoinNum(player), ItemSkinManager.getLootChance(player),
                            org.agmas.noellesroles.utils.lottery.LotteryRecordStorage.getInstance()
                                    .getPlayerLotteryRecord(player.getUUID()).getPityCount()));
                });

        // 处理更新抽卡数据请求包
        ServerPlayNetworking.registerGlobalReceiver(LOOT_DATA_REFRESH_CLIENT_PACKET, (payload, context) -> {
            ServerPlayer p = context.player();
            ServerPlayNetworking.send(p, new LootDataRefreshS2CPacket(
                    ItemSkinManager.getCoinNum(p), ItemSkinManager.getLootChance(p),
                    org.agmas.noellesroles.utils.lottery.LotteryRecordStorage.getInstance()
                            .getPlayerLotteryRecord(p.getUUID()).getPityCount())
            );
        });
    }

    private static void handleVeteranDash(ServerPlayer player) {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRole(player, ModRoles.VETERAN)) {
            return;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) {
            return;
        }
        if (!VeteranKnifeHandler.isVeteranKnife(player.getMainHandItem())
                && !VeteranKnifeHandler.isVeteranKnife(player.getOffhandItem())) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.veteran_dash.no_knife")
                            .withStyle(ChatFormatting.RED),
                    true);
            return;
        }

        SREAbilityPlayerComponent ability = SREAbilityPlayerComponent.KEY.get(player);
        if (ability.cooldown > 0) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.veteran_dash.cooldown",
                            String.format("%.1f", ability.cooldown / 20.0F))
                            .withStyle(ChatFormatting.RED),
                    true);
            return;
        }

        Vec3 direction = getVeteranDashDirection(player);
        if (direction.lengthSqr() < 1.0E-4D) {
            return;
        }

        Vec3 current = player.getDeltaMovement();
        Vec3 dashMotion = new Vec3(
                direction.x * VETERAN_DASH_SPEED,
                Math.max(current.y, 0.08D),
                direction.z * VETERAN_DASH_SPEED);
        player.setDeltaMovement(dashMotion);
        player.hurtMarked = true;
        player.connection.send(new ClientboundSetEntityMotionPacket(player.getId(), dashMotion));
        player.level().playSound(null, player.blockPosition(), SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.7F, 1.4F);

        // 广播翻滚动画给周围跟踪该实体的玩家（包括自己）
        var rollPacket = new VeteranRollS2CPacket(player.getId(), (float) direction.x, (float) direction.z);
        for (ServerPlayer tracking : net.fabricmc.fabric.api.networking.v1.PlayerLookup.tracking(player)) {
            ServerPlayNetworking.send(tracking, rollPacket);
        }
        ServerPlayNetworking.send(player, rollPacket);

        ability.setCooldown(VETERAN_DASH_COOLDOWN_TICKS);
        ConfigWorldComponent.onPlayerUsedSkill(player);
    }

    private static Vec3 getVeteranDashDirection(ServerPlayer player) {
        Vec3 movement = player.getDeltaMovement();
        Vec3 horizontal = new Vec3(movement.x, 0.0D, movement.z);
        if (horizontal.lengthSqr() < 0.0025D) {
            Vec3 look = player.getLookAngle();
            horizontal = new Vec3(look.x, 0.0D, look.z);
        }
        if (horizontal.lengthSqr() < 1.0E-4D) {
            return Vec3.ZERO;
        }
        return horizontal.normalize();
    }

    /**
     * 消耗射命丸文的传递盒
     * 在传递成功完成后调用
     *
     * @param postmanPlayer 射命丸文玩家
     */
    private static void consumeDeliveryBox(Player postmanPlayer) {
        // 先检查主手
        SREItemUtils.clearItem(postmanPlayer, ModItems.DELIVERY_BOX, 1);
    }
}
