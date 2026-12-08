package org.agmas.noellesroles.game.roles.killer.jialekiller;

import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.entity.IllusionDecoyEntity;
import org.agmas.noellesroles.content.entity.MudTrapEntity;
import org.agmas.noellesroles.game.roles.killer.huanmozhe.HuanmozheVexEntity;
import org.agmas.noellesroles.game.roles.neutral.thief.ThiefPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModEntities;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * 22 个效仿能力的实际效果。
 *
 * <p>这里集中处理「削弱/加强」的数值，角色数据只负责状态与冷却。</p>
 */
public final class JiaLeAbilityActions {

    public enum Result {
        /** 成功，由调用方设置技能冷却。 */
        SUCCESS,
        /** 成功，但冷却/状态已在内部处理（锚点放点、相位、滑铲、假死）。 */
        SUCCESS_NO_COOLDOWN,
        /** 失败，不进入冷却。 */
        FAIL
    }

    private JiaLeAbilityActions() {
    }

    public static Result activate(JiaLeKillerRoleData data, ServerPlayer player, JiaLeAbility ability) {
        if (!GameUtils.isPlayerAliveAndSurvival(player)) {
            return Result.FAIL;
        }
        return switch (ability) {
            case SILENT_STEALTH -> silentStealth(data, player);
            case DECOY -> decoy(data, player);
            case GHOUL_EAT -> ghoulEat(data, player);
            case TRAP -> trap(data, player);
            case ANCHOR -> anchor(data, player);
            case VEX -> vex(data, player);
            case SOUND_WAVE -> soundWave(player);
            case PHASE -> phase(data, player);
            case STEAL -> steal(player);
            case SLIDE -> slide(data, player);
            case CLOCKMAKER -> clockmaker(player);
            default -> Result.FAIL;
        };
    }

    // ==================== 道具型 ====================

    /** 这些能力选中时直接发道具，按 G 不需要做任何事。 */
    public static boolean isItemAbility(JiaLeAbility ability) {
        return ability.kind() == JiaLeAbility.Kind.ITEM;
    }

    // ==================== 静默潜行[加强] ====================

    private static Result silentStealth(JiaLeKillerRoleData data, ServerPlayer player) {
        int duration = 25 * 20;
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, duration, 0, false, false, true));
        player.addEffect(new MobEffectInstance(ModEffects.JINGMOQIANXING, duration, 0, false, false, true));
        player.addEffect(new MobEffectInstance(ModEffects.JINGBU, duration, 0, false, false, true));
        data.markStealthEnd(25);
        if (player.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.SMOKE, player.getX(), player.getY() + 0.9D, player.getZ(), 12, 0.3D,
                    0.5D, 0.3D, 0.01D);
            level.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_HURT, SoundSource.PLAYERS, 0.4F, 1.6F);
        }
        player.displayClientMessage(
                Component.translatable("message.noellesroles.jiale_killer.stealth")
                        .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC),
                true);
        return Result.SUCCESS;
    }

    // ==================== 幻术师·假人 ====================

    private static Result decoy(JiaLeKillerRoleData data, ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return Result.FAIL;
        }
        UUID old = data.decoyId();
        if (old != null) {
            var entity = level.getEntity(old);
            if (entity != null) {
                entity.discard();
            }
        }
        IllusionDecoyEntity decoy = new IllusionDecoyEntity(ModEntities.ILLUSION_DECOY, level);
        decoy.setPos(player.getX(), player.getY(), player.getZ());
        decoy.setYRot(player.getYRot());
        decoy.setup(player, player.getUUID(), IllusionDecoyEntity.MODE_STATIONARY, 15 * 20, 0.0F, true);
        level.addFreshEntity(decoy);
        data.setDecoy(decoy.getUUID());
        player.displayClientMessage(
                Component.translatable("message.noellesroles.jiale_killer.decoy")
                        .withStyle(ChatFormatting.DARK_GRAY),
                true);
        return Result.SUCCESS;
    }

    // ==================== 食尸鬼·食尸 ====================

    /**
     * 按技能键直接搜刮附近尸体（与右键尸体容器同一套数据/冷却）。
     */
    private static Result ghoulEat(JiaLeKillerRoleData data, ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return Result.FAIL;
        }
        PlayerBodyEntity body = null;
        double best = 10.0D * 10.0D;
        for (PlayerBodyEntity candidate : level.getEntitiesOfClass(PlayerBodyEntity.class,
                player.getBoundingBox().inflate(10.0D))) {
            if (!data.canLootCorpse(candidate) || candidate.isCorrupted()) {
                continue;
            }
            double distance = candidate.distanceToSqr(player);
            if (distance <= best) {
                best = distance;
                body = candidate;
            }
        }
        if (body == null) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.jiale_killer.ghoul_no_body")
                            .withStyle(ChatFormatting.RED),
                    true);
            return Result.FAIL;
        }

        var inventory = body.getComponent().getCorpseInventory();
        boolean hasItems = false;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (!inventory.getItem(i).isEmpty()) {
                hasItems = true;
                break;
            }
        }
        if (!hasItems) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.jiale_killer.ghoul_no_items")
                            .withStyle(ChatFormatting.YELLOW),
                    true);
            return Result.FAIL;
        }

        // 与食尸鬼完全一致：模拟右键尸体，打开 PlayerBodyChestMenu 让玩家自己挑物品。
        // 拿取上限 2 件、关箱后变骨架/拿 40% 金币/进入冷却，全部由
        // JiaLeKillerRole 里照抄的 canGetBodyContent / onClosedPlayerBodyChest 处理。
        InteractionResult result = body.interactAt(player, player.position(), InteractionHand.MAIN_HAND);
        if (result.consumesAction()) {
            return Result.SUCCESS;
        }
        player.displayClientMessage(
                Component.translatable("message.noellesroles.jiale_killer.ghoul_no_body")
                        .withStyle(ChatFormatting.RED),
                true);
        return Result.FAIL;
    }

    // ==================== 设陷者·陷阱[削弱] ====================

    private static Result trap(JiaLeKillerRoleData data, ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return Result.FAIL;
        }
        if (data.trapAlive(level)) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.jiale_killer.trap_limit")
                            .withStyle(ChatFormatting.RED),
                    true);
            return Result.FAIL;
        }
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1.0F).scale(6.0D));
        BlockHitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE,
                player));
        if (hit.getType() != HitResult.Type.BLOCK) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.trapper.no_ground")
                            .withStyle(ChatFormatting.RED),
                    true);
            return Result.FAIL;
        }
        BlockPos pos = hit.getBlockPos().above();
        MudTrapEntity mud = new MudTrapEntity(ModEntities.MUD_TRAP, level);
        mud.setPos(pos.getX() + 0.5D, pos.getY() + 0.05D, pos.getZ() + 0.5D);
        mud.setOwner(player);
        level.addFreshEntity(mud);
        data.setTrap(mud.getUUID());
        level.playSound(null, mud.blockPosition(), SoundEvents.MUD_PLACE, SoundSource.PLAYERS, 0.8F, 0.8F);
        player.displayClientMessage(
                Component.translatable("message.noellesroles.jiale_killer.trap_placed")
                        .withStyle(ChatFormatting.GREEN),
                true);
        return Result.SUCCESS;
    }

    // ==================== 回溯者·锚点传送[削弱] ====================

    private static Result anchor(JiaLeKillerRoleData data, ServerPlayer player) {
        if (!data.anchorPlaced) {
            return Result.FAIL;
        }
        double distance = Math.sqrt(player.distanceToSqr(data.anchorX, data.anchorY, data.anchorZ));
        if (distance > 25.0D) {
            data.anchorPlaced = false;
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.jiale_killer.anchor_too_far")
                            .withStyle(ChatFormatting.RED),
                    true);
            return Result.FAIL;
        }
        if (!(player.level() instanceof ServerLevel level)) {
            return Result.FAIL;
        }
        level.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1.0D, player.getZ(), 16, 0.5D, 0.5D,
                0.5D, 0.1D);
        player.teleportTo(data.anchorX, data.anchorY, data.anchorZ);
        level.sendParticles(ParticleTypes.PORTAL, data.anchorX, data.anchorY + 1.0D, data.anchorZ, 16, 0.5D, 0.5D,
                0.5D, 0.1D);
        level.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
        data.anchorPlaced = false;
        player.displayClientMessage(
                Component.translatable("message.noellesroles.jiale_killer.anchor_teleported")
                        .withStyle(ChatFormatting.AQUA),
                true);
        return Result.SUCCESS;
    }

    // ==================== 幻魔者·恼鬼[加强] ====================

    private static Result vex(JiaLeKillerRoleData data, ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return Result.FAIL;
        }
        ServerPlayer target = lookedAtPlayer(player, 20.0D);
        if (target == null || !SREGameWorldComponent.KEY.get(level).isInnocent(target)) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.jiale_killer.vex_target")
                            .withStyle(ChatFormatting.RED),
                    true);
            return Result.FAIL;
        }
        data.discardVexes(player);
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            double angle = (2 * Math.PI / 3) * i;
            HuanmozheVexEntity vex = new HuanmozheVexEntity(ModEntities.HUANMOZHE_VEX, level);
            vex.setPos(target.getX() + Math.cos(angle) * 2.0D, target.getY() + 1.0D,
                    target.getZ() + Math.sin(angle) * 2.0D);
            vex.setOwnerUuid(player.getUUID());
            level.addFreshEntity(vex);
            ids.add(vex.getUUID());
        }
        data.setVexState(ids, 15 * 20, target.getUUID());
        level.playSound(null, target.blockPosition(), SoundEvents.VEX_AMBIENT, SoundSource.HOSTILE, 1.0F, 1.0F);
        player.displayClientMessage(
                Component.translatable("message.noellesroles.jiale_killer.vex_summoned", target.getName())
                        .withStyle(ChatFormatting.DARK_PURPLE),
                true);
        return Result.SUCCESS;
    }

    // ==================== 大嗓门·声波 ====================

    private static Result soundWave(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return Result.FAIL;
        }
        double range = 15.0D;
        Component heard = Component.translatable("message.noellesroles.jiale_killer.sound_heard")
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD);
        for (ServerPlayer target : level.players()) {
            if (target == player || !GameUtils.isPlayerAliveAndSurvival(target)) {
                continue;
            }
            if (target.distanceToSqr(player) > range * range) {
                continue;
            }
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 120, 0, false, false, false));
            target.displayClientMessage(heard, true);
        }
        Vec3 lookFlat = new Vec3(player.getLookAngle().x, 0, player.getLookAngle().z);
        if (lookFlat.lengthSqr() > 1.0e-4D) {
            lookFlat = lookFlat.normalize();
            double shockRange = 8.0D;
            int stunTicks = GameConstants.getInTicks(0, 2);
            for (ServerPlayer target : level.players()) {
                if (target == player || !GameUtils.isPlayerAliveAndSurvival(target)) {
                    continue;
                }
                Vec3 to = new Vec3(target.getX() - player.getX(), 0, target.getZ() - player.getZ());
                double dist = to.length();
                if (dist > shockRange || dist < 1.0e-4D) {
                    continue;
                }
                if (lookFlat.dot(to.scale(1.0D / dist)) < 0.3D) {
                    continue;
                }
                target.push(to.x / dist * 1.4D, 0.42D, to.z / dist * 1.4D);
                target.hurtMarked = true;
                target.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, stunTicks, 0, false, true, true));
                target.addEffect(new MobEffectInstance(MobEffects.CONFUSION, stunTicks + 40, 0, false, false, true));
            }
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.WARDEN_SONIC_BOOM,
                SoundSource.PLAYERS, 1.5F, 1.0F);
        player.addEffect(new MobEffectInstance(MobEffects.LUCK, 120, 0, false, false, false));
        player.displayClientMessage(
                Component.translatable("message.noellesroles.jiale_killer.sound_used")
                        .withStyle(ChatFormatting.AQUA),
                true);
        return Result.SUCCESS;
    }

    // ==================== 恶灵·相位转移 ====================

    private static Result phase(JiaLeKillerRoleData data, ServerPlayer player) {
        if (data.startPhase(player)) {
            return Result.SUCCESS_NO_COOLDOWN;
        }
        player.displayClientMessage(
                Component.translatable("message.noellesroles.jiale_killer.phase_busy")
                        .withStyle(ChatFormatting.RED),
                true);
        return Result.FAIL;
    }

    // ==================== 小偷·偷取物品 ====================

    private static Result steal(ServerPlayer player) {
        ServerPlayer target = lookedAtPlayer(player, 4.5D);
        if (target == null) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.thief.no_target")
                            .withStyle(ChatFormatting.RED),
                    true);
            return Result.FAIL;
        }
        if (GameUtils.isPlayerEliminated(target)) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.thief.target_eliminated")
                            .withStyle(ChatFormatting.RED),
                    true);
            return Result.FAIL;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        List<Integer> candidates = new ArrayList<>();
        List<Integer> keys = new ArrayList<>();
        for (int i = 0; i < target.getInventory().items.size(); i++) {
            ItemStack stack = target.getInventory().items.get(i);
            if (stack.isEmpty() || !ThiefPlayerComponent.canStealItem(stack, target, gameWorld)) {
                continue;
            }
            if (stack.is(TMMItems.KEY)) {
                keys.add(i);
            } else {
                candidates.add(i);
            }
        }
        List<Integer> pool = candidates.isEmpty() ? keys : candidates;
        if (pool.isEmpty()) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.thief.no_stealable_items", target.getName())
                            .withStyle(ChatFormatting.YELLOW),
                    true);
            return Result.FAIL;
        }
        Collections.shuffle(pool);
        int slot = pool.getFirst();
        ItemStack stack = target.getInventory().items.get(slot);
        if (stack.isEmpty()) {
            return Result.FAIL;
        }
        Component itemName = stack.getDisplayName();
        ItemStack copy = stack.copy();
        if (!RoleUtils.insertStackInFreeSlot(player, copy)) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.thief.inventory_full")
                            .withStyle(ChatFormatting.RED),
                    true);
            return Result.FAIL;
        }
        target.getInventory().items.set(slot, ItemStack.EMPTY);
        player.displayClientMessage(
                Component.translatable("message.noellesroles.thief.stole_item", target.getName(), itemName)
                        .withStyle(ChatFormatting.AQUA),
                true);
        target.displayClientMessage(
                Component.translatable("message.noellesroles.thief.item_stolen", itemName)
                        .withStyle(ChatFormatting.RED),
                true);
        return Result.SUCCESS;
    }

    // ==================== 机动者·滑铲 ====================

    private static Result slide(JiaLeKillerRoleData data, ServerPlayer player) {
        return data.startSlide(player) ? Result.SUCCESS_NO_COOLDOWN : Result.FAIL;
    }

    // ==================== 钟表匠·增加时间 ====================

    private static Result clockmaker(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return Result.FAIL;
        }
        SREGameTimeComponent gameTime = SREGameTimeComponent.KEY.get(level);
        if (gameTime.getTime() >= gameTime.getResetTime()) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.jiale_killer.time_max")
                            .withStyle(ChatFormatting.RED),
                    true);
            return Result.FAIL;
        }
        gameTime.addTime(45 * 20);
        level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS,
                1.0F, 1.5F);
        player.displayClientMessage(
                Component.translatable("message.noellesroles.jiale_killer.time_added")
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                true);
        return Result.SUCCESS;
    }

    // ==================== 工具 ====================

    /** 取视线内最近的玩家（带视线检测）。 */
    @Nullable
    public static ServerPlayer lookedAtPlayer(ServerPlayer player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1.0F);
        ServerPlayer best = null;
        double bestDot = 0.55D;
        for (Player candidate : player.level().players()) {
            if (!(candidate instanceof ServerPlayer target) || target == player) {
                continue;
            }
            if (!GameUtils.isPlayerAliveAndSurvival(target)) {
                continue;
            }
            Vec3 to = target.getEyePosition().subtract(eye);
            double distance = to.length();
            if (distance > range) {
                continue;
            }
            double dot = to.normalize().dot(look);
            if (dot < bestDot) {
                continue;
            }
            if (!player.hasLineOfSight(target)) {
                continue;
            }
            bestDot = dot;
            best = target;
        }
        return best;
    }
}
