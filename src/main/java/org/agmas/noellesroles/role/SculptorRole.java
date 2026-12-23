package org.agmas.noellesroles.role;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.ShopEntry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.agmas.noellesroles.content.entity.SculptorStatueEntity;
import org.agmas.noellesroles.content.entity.SculptorStoneEntity;
import org.agmas.noellesroles.init.ModEntities;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.packet.SculptorCarveOpenS2CPacket;
import org.agmas.noellesroles.role_data.innocence.SculptorRoleData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * 雕刻家（Sculptor）—— 乘客阵营。
 *
 * <p>
 * 职业逻辑集中在本类与 {@link SculptorRoleData}：
 * </p>
 * <ul>
 * <li>自带 3 点耐久的雕刻工具，商店可购买石料（175）和新的雕刻工具（150）；</li>
 * <li>盯着一名存活玩家 10 秒记录他的长相（见 RoleData）；</li>
 * <li>把石料放在地上（两格高），手持雕刻工具右键石料，从已记录长相中选择一个，
 * 石料变成该皮肤玩家外观的雕像假人；</li>
 * <li>全场同时最多两个假人，刀击或枪击一次即摧毁，仅通知雕刻者，不结算击杀奖励；</li>
 * <li>每局开始 / 结束时统一清理残留的石料和雕像。</li>
 * </ul>
 *
 * <p>
 * 雕刻家直觉（看到场上雕像位置）是纯客户端轮廓渲染，见
 * {@code client/renderer/SculptorIntuitionRenderer}。
 * </p>
 */
public final class SculptorRole extends NormalRole {

    /** 石料售价（金币）。 */
    public static final int STONE_PRICE = 175;
    private static final int MAX_STATUES = 2;
    /** 本局假人 UUID 到雕刻者 UUID 的映射。区块暂时卸载时仍占名额，皮肤来源与雕刻者无关。 */
    private static final Map<ServerLevel, Map<UUID, UUID>> STATUE_CREATORS = new WeakHashMap<>();
    /** 雕刻工具售价（金币）。 */
    public static final int TOOL_PRICE = 150;
    /** 雕刻交互距离（格）。 */
    public static final double CARVE_RANGE = 6.0D;

    public SculptorRole(ResourceLocation id, int color) {
        super(id, color, true, false, MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false);
        setCanSeeCoin(true);
    }

    @Override
    public List<ItemStack> getDefaultItems() {
        return List.of(ModItems.SCULPTOR_TOOL.getDefaultInstance());
    }

    @Override
    public List<ShopEntry> getShopEntries() {
        List<ShopEntry> shop = new ArrayList<>();
        shop.add(new ShopEntry(ModItems.SCULPTOR_STONE.getDefaultInstance(), STONE_PRICE,
                ShopEntry.Type.TOOL));
        shop.add(new ShopEntry(ModItems.SCULPTOR_TOOL.getDefaultInstance(), TOOL_PRICE,
                ShopEntry.Type.TOOL));
        return shop;
    }

    // ==================== 夜间 / 局末清理 ====================

    /** 由 {@code ModEventsRegister} 调用一次；不要为每个实体注册事件。 */
    public static void registerEvents() {
        // 开局初始化（角色分配前）清掉上一局残留；局末再清一次。
        org.agmas.harpymodloader.events.GameInitializeEvent.EVENT.register(
                (level, gameWorldComponent, players) -> clearLeftovers(level));
        OnGameEnd.EVENT.register((level, gameWorldComponent) -> clearLeftovers(level));
    }

    /** 清掉场上所有石料与雕像假人（开局 / 局末的残留物）。 */
    public static void clearLeftovers(ServerLevel level) {
        if (level == null) {
            return;
        }
        STATUE_CREATORS.remove(level);
        List<Entity> toRemove = new ArrayList<>();
        level.getAllEntities().forEach(entity -> {
            if (entity instanceof SculptorStoneEntity || entity instanceof SculptorStatueEntity) {
                toRemove.add(entity);
            }
        });
        for (Entity entity : toRemove) {
            if (!entity.isRemoved()) {
                entity.discard();
            }
        }
    }

    public static UUID statueCreator(ServerLevel level, UUID statueId) {
        Map<UUID, UUID> creators = STATUE_CREATORS.get(level);
        return creators == null ? null : creators.get(statueId);
    }

    public static void forgetStatue(ServerLevel level, UUID statueId) {
        Map<UUID, UUID> creators = STATUE_CREATORS.get(level);
        if (creators != null) {
            creators.remove(statueId);
        }
    }

    private static boolean statueLimitReached(ServerPlayer player) {
        Map<UUID, UUID> creators = STATUE_CREATORS.get(player.serverLevel());
        if (creators == null || creators.size() < MAX_STATUES) {
            return false;
        }
        player.displayClientMessage(Component.translatable("message.noellesroles.sculptor.statue_limit", MAX_STATUES)
                .withStyle(ChatFormatting.RED), true);
        return true;
    }

    // ==================== 身份判断 ====================

    public static boolean isSculptor(Player player) {
        if (player == null) {
            return false;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.level());
        return game != null && game.isRunning() && game.isRole(player, ModRoles.SCULPTOR);
    }

    // ==================== 打开雕刻界面 ====================

    /** 服务端：向玩家下发打开雕刻选人界面的包。 */
    public static void openCarveScreen(ServerPlayer player, SculptorStoneEntity stone) {
        if (stone == null || stone.isRemoved()) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.sculptor.stone_gone")
                            .withStyle(ChatFormatting.GRAY),
                    true);
            return;
        }
        if (!isSculptor(player) || !GameUtils.isPlayerAliveAndSurvival(player)) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.sculptor.not_sculptor")
                            .withStyle(ChatFormatting.RED),
                    true);
            return;
        }
        if (stone.distanceTo(player) > CARVE_RANGE + 1.0D || statueLimitReached(player)) {
            return;
        }
        ServerPlayNetworking.send(player, new SculptorCarveOpenS2CPacket(stone.getId()));
    }

    /** 工具右键空气时的入口：用准星找最近的一块石料。 */
    public static void tryOpenCarveScreen(ServerPlayer player) {
        if (!isSculptor(player) || !GameUtils.isPlayerAliveAndSurvival(player)) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.sculptor.not_sculptor")
                            .withStyle(ChatFormatting.RED),
                    true);
            return;
        }
        HitResult hit = ProjectileUtil.getHitResultOnViewVector(player,
                entity -> entity instanceof SculptorStoneEntity, CARVE_RANGE);
        if (hit instanceof EntityHitResult entityHit
                && entityHit.getEntity() instanceof SculptorStoneEntity stone) {
            openCarveScreen(player, stone);
            return;
        }
        player.displayClientMessage(
                Component.translatable("message.noellesroles.sculptor.no_stone")
                        .withStyle(ChatFormatting.GRAY),
                true);
    }

    // ==================== 雕刻结算 ====================

    /**
     * 客户端在选人界面点击某个已记录长相后调用（C2S 包的服务端入口）。
     *
     * <p>服务端会重新校验身份、距离、视线、石料实体、工具与记录下标，防止伪造包。</p>
     */
    public static void tryCarve(ServerPlayer player, int stoneEntityId, int appearanceIndex) {
        if (!isSculptor(player) || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return;
        }
        Entity entity = player.serverLevel().getEntity(stoneEntityId);
        if (!(entity instanceof SculptorStoneEntity stone) || stone.isRemoved()
                || stone.distanceTo(player) > CARVE_RANGE + 1.0D
                || !player.hasLineOfSight(stone)) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.sculptor.stone_gone")
                            .withStyle(ChatFormatting.GRAY),
                    true);
            return;
        }

        SculptorRoleData data = RoleData.getNullable(SculptorRoleData.class, player);
        if (data == null) {
            return;
        }
        List<SculptorRoleData.Appearance> appearances = data.recordedAppearances();
        if (appearanceIndex < 0 || appearanceIndex >= appearances.size()) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.sculptor.no_recorded")
                            .withStyle(ChatFormatting.GRAY),
                    true);
            return;
        }

        InteractionHand toolHand = findToolHand(player);
        if (toolHand == null) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.sculptor.tool_needed")
                            .withStyle(ChatFormatting.RED),
                    true);
            return;
        }
        ItemStack tool = player.getItemInHand(toolHand);
        if (tool.isDamageableItem() && tool.getDamageValue() >= tool.getMaxDamage()) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.sculptor.tool_broken")
                            .withStyle(ChatFormatting.RED),
                    true);
            return;
        }

        // 选人期间其他雕刻家也可能完成雕刻，提交时必须在服务端再次检查。
        if (statueLimitReached(player)) {
            return;
        }
        SculptorRoleData.Appearance appearance = appearances.get(appearanceIndex);
        double x = stone.getX();
        double y = stone.getY();
        double z = stone.getZ();
        float yaw = player.getYRot() + 180.0F;

        SculptorStatueEntity statue = ModEntities.SCULPTOR_STATUE.create(player.serverLevel());
        if (statue == null) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.sculptor.carve_failed")
                            .withStyle(ChatFormatting.RED),
                    true);
            return;
        }
        // 先创建好雕像再移除石料，避免实体创建失败时石料白白消失
        statue.moveTo(x, y, z, yaw, 0.0F);
        statue.setYBodyRot(yaw);
        statue.setYHeadRot(yaw);
        // 只写渲染用的主人快照：渲染器按 UUID 找该玩家皮肤，不建立真正的傀儡主从关系
        statue.setOwnerSnapshot(appearance.uuid(), appearance.name());
        if (!player.serverLevel().addFreshEntity(statue)) {
            player.displayClientMessage(Component.translatable("message.noellesroles.sculptor.carve_failed")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        STATUE_CREATORS.computeIfAbsent(player.serverLevel(), level -> new HashMap<>())
                .put(statue.getUUID(), player.getUUID());
        stone.discard();

        // 每次雕刻消耗 1 点工具耐久；耐久归零时工具会直接损坏
        tool.hurtAndBreak(1, player,
                toolHand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
        if (player.getItemInHand(toolHand).isEmpty()) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.sculptor.tool_broken")
                            .withStyle(ChatFormatting.RED),
                    true);
        }

        player.playSound(SoundEvents.UI_STONECUTTER_TAKE_RESULT, 1.0F, 0.7F);
        player.displayClientMessage(
                Component.translatable("message.noellesroles.sculptor.carved",
                        Component.literal(appearance.name())).withStyle(ChatFormatting.GREEN),
                false);
    }

    private static InteractionHand findToolHand(Player player) {
        if (player.getMainHandItem().is(ModItems.SCULPTOR_TOOL)) {
            return InteractionHand.MAIN_HAND;
        }
        if (player.getOffhandItem().is(ModItems.SCULPTOR_TOOL)) {
            return InteractionHand.OFF_HAND;
        }
        return null;
    }
}
