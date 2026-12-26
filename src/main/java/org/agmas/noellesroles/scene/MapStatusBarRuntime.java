package org.agmas.noellesroles.scene;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.item.CocktailItem;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.data.MapStatusBarType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.content.block.scene.StoveBlock;
import org.agmas.noellesroles.game.roles.neutral.kidnapper.KidnappedCCA;
import org.agmas.noellesroles.game.roles.neutral.roulette_devil.RouletteDevilRole;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.init.ModSceneBlocks;
import org.agmas.noellesroles.packet.MapStatusBarSyncS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import pro.fazeclan.river.stupid_express.constants.SEItems;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

public final class MapStatusBarRuntime {
    public static final int MAX_VALUE = 20;
    private static final TagKey<Item> NOELLES_DRINKS = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath("noellesroles", "food_drink"));
    private static final Map<UUID, EnumMap<MapStatusBarType, State>> STATES = new HashMap<>();

    private MapStatusBarRuntime() {
    }

    public static void tick(ServerLevel level) {
        MapStatusBarType type = currentStatusBar(level);
        if (!isGameRunning(level) || type == MapStatusBarType.NONE) {
            clear(level);
            return;
        }

        boolean paused = type != MapStatusBarType.HUNGER && BlizzardManager.paused(level);
        for (ServerPlayer player : level.players()) {
            if (!shouldTrack(player)) {
                remove(player);
                continue;
            }
            State state = state(player, type);
            if (!paused) {
                tickPlayer(level, player, state);
            }
            if (level.getGameTime() % 20 == 0) {
                state.sync(player);
            }
        }

        Iterator<UUID> iterator = STATES.keySet().iterator();
        while (iterator.hasNext()) {
            UUID id = iterator.next();
            if (level.getServer().getPlayerList().getPlayer(id) == null) {
                iterator.remove();
            }
        }
    }

    public static void clear(ServerLevel level) {
        if (STATES.isEmpty()) {
            return;
        }
        for (ServerPlayer player : level.players()) {
            if (STATES.remove(player.getUUID()) != null) {
                ServerPlayNetworking.send(player,
                        new MapStatusBarSyncS2CPacket(MapStatusBarType.NONE, MAX_VALUE, MAX_VALUE));
            }
        }
    }

    public static void addWarmth(ServerPlayer player, int delta) {
        add(player, MapStatusBarType.WARMTH, delta);
    }

    /**
     * 强制修改玩家体温值（绕过 shouldTrack 检查）。
     * 用于最终暴风雪等需要对未追踪玩家也生效的场景。
     */
    public static void forceAddWarmth(ServerPlayer player, int delta) {
        ServerLevel level = (ServerLevel) player.level();
        if (!isGameRunning(level)) return;
        if (delta < 0 && isColdImmune(player)) return;
        change(player, MapStatusBarType.WARMTH, delta);
    }

    public static void forceAddThirst(ServerPlayer player, int delta) {
        if (!isGameRunning(player.serverLevel()) || !shouldTrack(player)) return;
        if (delta < 0 && KidnappedCCA.KEY.get(player).isKidnapped) return;
        change(player, MapStatusBarType.THIRST, delta);
    }

    private static State state(ServerPlayer player, MapStatusBarType type) {
        return STATES.computeIfAbsent(player.getUUID(), id -> new EnumMap<>(MapStatusBarType.class))
                .computeIfAbsent(type, State::new);
    }

    static void switchBar(ServerLevel level, MapStatusBarType type) {
        for (ServerPlayer player : level.players()) {
            if (type == MapStatusBarType.NONE || !shouldTrack(player)) {
                remove(player);
            } else {
                State state = state(player, type);
                state.lastSyncedValue = -1;
                state.sync(player);
            }
        }
    }

    public static void addThirst(ServerPlayer player, int delta) {
        add(player, MapStatusBarType.THIRST, delta);
    }

    /**
     * 按当前口渴值的百分比扣除（向下取整），并保底剩余 minRemaining 点，不会致死。
     * 若当前地图未启用水吧状态栏或玩家未被追踪则静默跳过。
     *
     * @param percent      扣除比例（0.4 = 当前值的 40%）
     * @param minRemaining 扣除后保底剩余值（5% 即 1/20）
     */
    public static void drainThirstPercent(ServerPlayer player, float percent, int minRemaining) {
        ServerLevel level = (ServerLevel) player.level();
        if (!isGameRunning(level) || currentStatusBar(level) != MapStatusBarType.THIRST || !shouldTrack(player)) {
            return;
        }
        var bars = STATES.get(player.getUUID());
        State state = bars == null ? null : bars.get(MapStatusBarType.THIRST);
        if (state == null || state.type != MapStatusBarType.THIRST) {
            return;
        }
        int drain = (int) Math.floor(state.value * percent);
        if (drain <= 0) {
            return;
        }
        state.set(Math.max(Math.max(0, minRemaining), state.value - drain));
        state.sync(player);
    }

    public static void addHunger(ServerPlayer player, int delta) {
        add(player, MapStatusBarType.HUNGER, delta);
    }

    public static void onFinishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        if (level.isClientSide || !(user instanceof ServerPlayer player)) {
            return;
        }
        float benefit = org.agmas.noellesroles.game.apocalypse.TrumpetOmenManager.benefit(player);
        if (isDrink(stack)) {
            int amount = stack.is(ModItems.A_BOTTLE_OF_WATER) ? 4 : 2;
            add(player, MapStatusBarType.THIRST, Math.round(amount * benefit));
        }
        FoodProperties food = stack.get(DataComponents.FOOD);
        if (food != null) {
            add(player, MapStatusBarType.HUNGER, Math.round(Math.max(1, food.nutrition()) * benefit));
        }
    }

    private static void add(ServerPlayer player, MapStatusBarType type, int delta) {
        ServerLevel level = (ServerLevel) player.level();
        if (!isGameRunning(level) || currentStatusBar(level) != type || !shouldTrack(player)) {
            return;
        }
        change(player, type, delta);
    }

    private static void change(ServerPlayer player, MapStatusBarType type, int delta) {
        State state = state(player, type);
        state.change(delta);
        if (state.value <= 0) {
            killByStatus(player, type);
            STATES.remove(player.getUUID());
            return;
        }
        if (currentStatusBar(player.serverLevel()) == type) state.sync(player);
    }

    private static boolean isColdImmune(ServerPlayer player) {
        var game = SREGameWorldComponent.KEY.get(player.level());
        if (!game.isRunning()) return false;
        if (game.isRole(player, ModRoles.SNOW_HUNTER)) return true;
        if (game.isRole(player, ModRoles.SNOWGUAI_WOW)) return true;
        if (game.isRole(player, ModRoles.GLITCH_ROBOT)) return true;
        if (RouletteDevilRole.isDevil(player)) return true;
        return false;
    }

    private static void tickPlayer(ServerLevel level, ServerPlayer player, State state) {
        switch (state.type) {
            case WARMTH -> tickWarmth(level, player, state);
            case THIRST -> tickThirst(player, state);
            case HUNGER -> tickHunger(player, state);
            default -> {
            }
        }
        if (state.value <= 0) {
            killByStatus(player, state.type);
            STATES.remove(player.getUUID());
        }
    }

    private static void tickWarmth(ServerLevel level, ServerPlayer player, State state) {
        // 最终暴风雪期间火炉回暖失效
        if (!BlizzardManager.isFinalBlizzardActive() && nearLitStove(level, player.blockPosition())) {
            state.clearTimers();
            if (++state.stoveTicks >= 20) {
                state.stoveTicks = 0;
                state.change(1);
            }
            return;
        } else {
            state.stoveTicks = 0;
        }

        int leatherPieces = leatherArmorPieces(player);
        boolean protectedFromCold = leatherPieces >= 3;
        int coldInterval = 6 * 20 * Math.max(1, leatherPieces + 1);
        boolean canSeeSky = level.canSeeSky(player.blockPosition());
        boolean inPowderSnow = level.getBlockState(player.blockPosition()).is(Blocks.POWDER_SNOW);

        if (canSeeSky && !protectedFromCold) {
            if (++state.skyTicks >= coldInterval) {
                state.skyTicks = 0;
                state.change(-1);
            }
            state.indoorTicks = 0;
        } else if (!canSeeSky) {
            state.skyTicks = 0;
            if (++state.indoorTicks >= 100) {
                state.indoorTicks = 0;
                state.change(1);
            }
        }

        if (inPowderSnow && leatherPieces == 0) {
            if (++state.powderSnowTicks >= 2 * 20) {
                state.powderSnowTicks = 0;
                state.change(-1);
            }
        } else {
            state.powderSnowTicks = 0;
        }

        if (isColdGround(level.getBlockState(player.blockPosition().below())) && !protectedFromCold) {
            if (++state.blockTicks >= coldInterval) {
                state.blockTicks = 0;
                state.change(-1);
            }
        } else {
            state.blockTicks = 0;
        }
    }

    private static void tickThirst(ServerPlayer player, State state) {
        // 被绑匪绑住的人质无法喝水，被绑期间冻结口渴值，不再按时间/暴晒/奔跑扣减，避免被绑着渴死。
        if (BlizzardManager.isSandstormActive() || KidnappedCCA.KEY.get(player).isKidnapped) {
            return;
        }
        if (player.level().canSeeSky(player.blockPosition())) {
            if (++state.skyTicks >= 15 * 20) {
                state.skyTicks = 0;
                state.change(-1);
            }
        } else {
            state.skyTicks = 0;
        }
        if (++state.passiveTicks >= 90 * 20) {
            state.passiveTicks = 0;
            state.change(-2);
        }
        if (isSpendingSprint(player)) {
            if (++state.sprintTicks >= 20 * 20) {
                state.sprintTicks = 0;
                state.change(-1);
            }
        } else {
            state.sprintTicks = 0;
        }
        if (player.isInWater() || player.isUnderWater()) {
            if (++state.waterTicks >= 20 * 20) {
                state.waterTicks = 0;
                state.change(1);
            }
        } else {
            state.waterTicks = 0;
        }
    }

    private static void tickHunger(ServerPlayer player, State state) {
        if (++state.passiveTicks >= 90 * 20) {
            state.passiveTicks = 0;
            state.change(-2);
        }
        if (isSpendingSprint(player)) {
            if (++state.sprintTicks >= 20 * 20) {
                state.sprintTicks = 0;
                state.change(-2);
            }
        } else {
            state.sprintTicks = 0;
        }
    }

    private static boolean shouldTrack(ServerPlayer player) {
        if (ModComponents.SNOW_HUNTER.maybeGet(player).isPresent()) {
            var game = io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(player.level());
            if (game.isRole(player, ModRoles.SNOW_HUNTER)) {
                return false;
            }
        }
        // 雪怪没有体温机制（同雪原猎手）
        if (ModComponents.SNOWGUAI_WOW.maybeGet(player).isPresent()) {
            var game = io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(player.level());
            if (game.isRole(player, ModRoles.SNOWGUAI_WOW)) {
                return false;
            }
        }
        // 故障机器人不受冻死影响
        if (ModComponents.GLITCH_ROBOT.maybeGet(player).isPresent()) {
            var game = io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(player.level());
            if (game.isRole(player, ModRoles.GLITCH_ROBOT)) {
                return false;
            }
        }
        // 木乃伊被动无敌，不受口渴/饥饿/体温致死影响（这些路径走 forceKillPlayer 绕过免死事件）
        if (ModComponents.MUNAIYI_DESERT.maybeGet(player).isPresent()) {
            var game = io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(player.level());
            if (game.isRole(player, ModRoles.MUNAIYI_DESERT)) {
                return false;
            }
        }
        // 轮盘恶魔仅可通过正式赌局败局死亡，不受口渴/体温/饥饿状态栏扣减与致死影响
        if (RouletteDevilRole.isDevil(player)) {
            return false;
        }
        return GameUtils.isPlayerAliveAndSurvival(player)
                && player.gameMode.getGameModeForPlayer() == GameType.ADVENTURE;
    }

    static void forget(ServerPlayer player) {
        STATES.remove(player.getUUID());
    }

    private static void remove(ServerPlayer player) {
        if (STATES.remove(player.getUUID()) != null) {
            ServerPlayNetworking.send(player,
                    new MapStatusBarSyncS2CPacket(MapStatusBarType.NONE, MAX_VALUE, MAX_VALUE));
        }
    }

    private static MapStatusBarType currentStatusBar(ServerLevel level) {
        MapStatusBarType type = AreasWorldComponent.KEY.get(level).areasSettings.mapStatusBar;
        return type == null ? MapStatusBarType.NONE : type;
    }

    private static boolean isGameRunning(ServerLevel level) {
        return SREGameWorldComponent.KEY.get(level).isRunning();
    }

    private static boolean isColdGround(BlockState state) {
        return state.is(Blocks.ICE) || state.is(Blocks.PACKED_ICE) || state.is(Blocks.BLUE_ICE)
                || state.is(Blocks.SNOW) || state.is(Blocks.SNOW_BLOCK);
    }

    private static int leatherArmorPieces(ServerPlayer player) {
        int count = 0;
        if (player.getItemBySlot(EquipmentSlot.HEAD).is(Items.LEATHER_HELMET))
            count++;
        if (player.getItemBySlot(EquipmentSlot.CHEST).is(Items.LEATHER_CHESTPLATE))
            count++;
        if (player.getItemBySlot(EquipmentSlot.LEGS).is(Items.LEATHER_LEGGINGS))
            count++;
        if (player.getItemBySlot(EquipmentSlot.FEET).is(Items.LEATHER_BOOTS))
            count++;
        return count;
    }

    private static boolean nearLitStove(ServerLevel level, BlockPos center) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = -3; x <= 3; x++) {
            for (int y = -2; y <= 2; y++) {
                for (int z = -3; z <= 3; z++) {
                    pos.set(center.getX() + x, center.getY() + y, center.getZ() + z);
                    BlockState state = level.getBlockState(pos);
                    if (state.is(ModSceneBlocks.STOVE) && state.hasProperty(StoveBlock.LIT)
                            && state.getValue(StoveBlock.LIT)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean isSpendingSprint(ServerPlayer player) {
        Vec3 movement = player.getDeltaMovement();
        return player.isSprinting() && movement.x * movement.x + movement.z * movement.z > 0.01D;
    }

    private static boolean isDrink(ItemStack stack) {
        return stack.getItem() instanceof CocktailItem
                || stack.getItem() instanceof PotionItem
                || stack.getItem() instanceof HoneyBottleItem
                || stack.is(NOELLES_DRINKS)
                || stack.is(SEItems.DRINKS);
    }

    private static void killByStatus(ServerPlayer player, MapStatusBarType type) {
        if (RouletteDevilRole.isDevil(player) && !RouletteDevilRole.deathAllowed(player)) {
            return;
        }
        switch (type) {
            case WARMTH -> GameUtils.forceKillPlayer(player, true, null, GameConstants.DeathReasons.FROZEN);
            case THIRST -> GameUtils.forceKillPlayer(player, true, null, GameConstants.DeathReasons.THIRST);
            case HUNGER -> GameUtils.forceKillPlayer(player, true, null, GameConstants.DeathReasons.STARVED);
            default -> {
            }
        }
    }

    private static final class State {
        private final MapStatusBarType type;
        private int value = MAX_VALUE;
        private int lastSyncedValue = -1;
        private MapStatusBarType lastSyncedType = null;
        private int skyTicks;
        private int blockTicks;
        private int indoorTicks;
        private int powderSnowTicks;
        private int passiveTicks;
        private int sprintTicks;
        private int waterTicks;
        private int stoveTicks;

        private State(MapStatusBarType type) {
            this.type = type;
        }

        private void clearTimers() {
            skyTicks = 0;
            blockTicks = 0;
            indoorTicks = 0;
            powderSnowTicks = 0;
            passiveTicks = 0;
            sprintTicks = 0;
            waterTicks = 0;
            stoveTicks = 0;
        }

        private void change(int delta) {
            set(value + delta);
        }

        private void set(int value) {
            this.value = Math.max(0, Math.min(MAX_VALUE, value));
        }

        private void sync(ServerPlayer player) {
            if (lastSyncedType == type && lastSyncedValue == value) {
                return;
            }
            lastSyncedType = type;
            lastSyncedValue = value;
            ServerPlayNetworking.send(player, new MapStatusBarSyncS2CPacket(type, value, MAX_VALUE));
        }
    }
}
