package org.agmas.noellesroles.client;

import io.wifi.starrailexpress.api.data.RoleData;
import org.agmas.noellesroles.role_data.neutral.MonokumaRoleData;
import com.google.common.collect.Maps;
import com.mojang.blaze3d.platform.InputConstants;
import dev.doctor4t.ratatouille.util.TextUtils;
import io.wifi.ConfigCompact.ui.RoleManageConfigUI;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.render.block_entity.SmallDoorBlockEntityRenderer;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.StaminaRenderer;
import io.wifi.starrailexpress.client.StatusInit;
import io.wifi.starrailexpress.client.data.ClientRoleRosterCache;
import io.wifi.starrailexpress.client.gui.RoleNameRenderer;
import io.wifi.starrailexpress.client.gui.screen.NewspaperScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.client.util.ClientSkinCache;
import io.wifi.starrailexpress.client.util.TMMItemTooltips;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.content.vote.client.ClientVoteCache;
import io.wifi.starrailexpress.event.AllowNameRender;
import io.wifi.starrailexpress.event.OnRoundStartWelcomeTimmer;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.BreakArmorPayload;
import io.wifi.starrailexpress.network.packet.EnableTaskHighlightPacket;
import io.wifi.starrailexpress.network.packet.ShowCustomNewspaperPacket;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.client.blood.BloodMain;
import org.agmas.noellesroles.client.blood.particle.BloodParticle;
import org.agmas.noellesroles.client.commands.SREClientCommand;
import org.agmas.noellesroles.client.event.MutableComponentResult;
import org.agmas.noellesroles.client.event.OnMessageBelowMoneyRenderer;
import org.agmas.noellesroles.client.hud.CommonClientHudRenderer;
import org.agmas.noellesroles.client.renderer.GhostPhantomEntityRenderer;
import org.agmas.noellesroles.client.renderer.SREPlushBlockEntityRenderer;
import org.agmas.noellesroles.client.renderer.VendingMachinesBlockEntityRenderer;
import org.agmas.noellesroles.client.screen.*;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.content.block_entity.LotteryMachineBlockEntity;
import org.agmas.noellesroles.content.block_entity.SupplyCrateBlockEntity;
import org.agmas.noellesroles.content.block_entity.VendingMachinesBlockEntity;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.content.entity.CoffinEntityModel;
import org.agmas.noellesroles.content.entity.CoffinEntityRenderer;
import org.agmas.noellesroles.content.entity.CustomFishingHookEntity;
import org.agmas.noellesroles.content.entity.DurabilityBoatRenderer;
import org.agmas.noellesroles.content.entity.LockEntity;
import org.agmas.noellesroles.content.entity.WheelchairEntityModel;
import org.agmas.noellesroles.content.entity.WheelchairEntityRenderer;
import org.agmas.noellesroles.content.entity.WheelchairFieldItemRenderer;
import org.agmas.noellesroles.content.item.*;
import org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent;
import org.agmas.noellesroles.init.*;
import org.agmas.noellesroles.packet.*;
import org.agmas.noellesroles.packet.Loot.*;
import org.agmas.noellesroles.game.roles.neutral.cipher.CipherPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.lottery.LotteryManager;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;
import org.slf4j.LoggerFactory;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;

import java.awt.*;
import java.util.*;
import java.util.List;

import static org.agmas.noellesroles.client.RicesRoleRhapsodyClient.*;
import static org.agmas.noellesroles.content.effects.TimeStopEffect.clientPositions;
import static org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent.isPlayerBodyEntity;
import static org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent.playerBodyEntities;

public class NoellesrolesClient implements ClientModInitializer {
    /** 鹈鹕肚内炸弹剩余秒数（-1=无）与同步时间戳，供 HUD 屏幕中央渲染 */
    public static volatile int PELICAN_BOMB_COUNTDOWN = -1;
    public static volatile long PELICAN_BOMB_COUNTDOWN_AT = 0L;
    public static boolean hasInitStatusBar = false;
    public static int insanityTime = 0;

    // ──── 雪怪暴风雪 HUD 数据（由 SnowguaiBlizzardInfoS2CPacket 同步） ────
    /** 距下一次普通暴风雪的 tick */
    public static int snowguaiNextBlizzardTicks = 0;
    /** 当前暴风雪类型：0=无, 1=普通/强制, 2=最终 */
    public static byte snowguaiActiveType = 0;
    /** 当前暴风雪剩余 tick */
    public static int snowguaiActiveRemainingTicks = 0;
    public static KeyMapping roleIntroClientBind = KeyBindingHelper
            .registerKeyBinding(new KeyMapping("key." + Noellesroles.MOD_ID + ".role_intro",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_U, "category.starrailexpress.keybinds"));
    public static KeyMapping mapIntroClientBind = KeyBindingHelper
            .registerKeyBinding(new KeyMapping("key." + Noellesroles.MOD_ID + ".map_intro",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_MINUS, "category.starrailexpress.keybinds"));
    public static KeyMapping roleGuessNoteClientBind = KeyBindingHelper
            .registerKeyBinding(new KeyMapping("key." + Noellesroles.MOD_ID + ".guess_role_note",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_I, "category.starrailexpress.keybinds"));
    public static KeyMapping abilityBind = KeyBindingHelper
            .registerKeyBinding(new KeyMapping("key." + Noellesroles.MOD_ID + ".ability",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, "category.starrailexpress.keybinds"));
    public static KeyMapping nextAbilityBind = KeyBindingHelper
            .registerKeyBinding(new KeyMapping("key." + Noellesroles.MOD_ID + ".next_ability",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, "category.starrailexpress.keybinds"));
    public static KeyMapping taskInstinctBind = KeyBindingHelper
            .registerKeyBinding(new KeyMapping("key.noellesroles.taskinstinct",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, "category.starrailexpress.keybinds"));
    public static KeyMapping showHelpDisplay = KeyBindingHelper
            .registerKeyBinding(new KeyMapping("key.noellesroles.show_help_display",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, "category.starrailexpress.keybinds"));
    public static KeyMapping foolPrayerBind = KeyBindingHelper
            .registerKeyBinding(new KeyMapping("key.noellesroles.fool_prayer",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, "category.starrailexpress.keybinds"));
    public static boolean isTaskInstinctEnabled = false;
    // 记录被触发启用透视的任务路标位置
    public static Set<BlockPos> enabledTaskMarkerPositions = new HashSet<>();
    public static boolean isShowHelpDisplay = true;
    private static boolean foolMeetingPauseHandled = false;
    /** 操纵师附身期间，本地相机是否已绑定到被操控目标 */
    public static boolean manipulatorCameraBound = false;
    /** 密客驾驶无人机期间，本地相机是否已绑定到无人机 */
    public static boolean cipherCameraBound = false;
    /** 缓存上一 tick 已定位到的无人机，避免每 tick 遍历 entitiesForRendering() 造成首帧卡顿 */
    private static org.agmas.noellesroles.game.roles.neutral.cipher.CipherDroneEntity cachedCipherDrone = null;
    public static Map<UUID, UUID> SHUFFLED_PLAYER_ENTRIES_CACHE = Maps.newHashMap();
    public static Map<UUID, UUID> JEB_SHUFFLED_PLAYER_ENTRIES_CACHE = Maps.newHashMap();
    public static int jebShuffleTime = 0;
    public static final int JEB_SHUFFLE_INTERVAL_TICKS = 20 * 5;
    public static ArrayList<BroadcastMessageInfo> currentBroadcastMessage = new ArrayList<>();
    public static BloodMain bloodMain = new BloodMain();
    public static Map<UUID, AbstractClientPlayer> lastTimeStopRenderPlayer = new HashMap<>();
    public static long lastClientTickTime = 0;
    public static final long CLIENT_TICK_INTERVAL_MS = 50; // 1000ms / 20 ticks per second = 50ms per tick

    private static void refreshJebShuffledCache(LocalPlayer localPlayer) {
        if (localPlayer == null || localPlayer.level() == null) {
            JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.clear();
            return;
        }

        var worldModifiers = WorldModifierComponent.KEY.get(localPlayer.level());
        if (worldModifiers == null) {
            JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.clear();
            return;
        }

        List<UUID> candidates = new ArrayList<>(ClientSkinCache.PLAYER_ENTRIES_CACHE.keySet());
        if (candidates.isEmpty()) {
            JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.clear();
            return;
        }

        Set<UUID> activeJebPlayers = new HashSet<>();
        for (var player : localPlayer.level().players()) {
            if (!worldModifiers.isModifier(player, SEModifiers.JEB_)) {
                continue;
            }
            UUID playerId = player.getUUID();
            activeJebPlayers.add(playerId);
            UUID target = candidates.get(localPlayer.getRandom().nextInt(candidates.size()));
            JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.put(playerId, target);
        }

        JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.keySet().removeIf(id -> !activeJebPlayers.contains(id));
    }

    /**
     * 1: 食物
     * 2: 水
     * 3: 洗澡
     * 4: 床
     * 5: 跑步机
     * 6: 讲台
     * 7: 门
     * 8: 马桶
     * 9: 椅子（包括马桶）
     * 10: 音符盒
     */
    public static HashMap<BlockPos, Integer> taskBlocks = new HashMap<>();
    public static int scanTaskPointsCountDown = -1;
    public static String myRoomNumber = null;

    // ==================== 客户端状态 ====================
    // 当前选中的目标玩家（用于需要选择目标的技能）
    public static Player targetPlayer;
    public static PlayerBodyEntity targetBody;

    @Override
    public void onInitializeClient() {
        org.agmas.noellesroles.game.apocalypse.client.ApocalypseClient.register();
        org.agmas.noellesroles.client.transition.RoleTransitionClient.register();
        org.agmas.noellesroles.client.hud.CorruptCopSpawnHud.register();
        CorruptCopParticles.register();
        org.agmas.noellesroles.client.hud.SnowHunterRadarHud.register();
        org.agmas.noellesroles.client.SnowHunterCamouflageManager.register();
        org.agmas.noellesroles.client.hud.WarehouseHoldKeyHud.register();
        org.agmas.noellesroles.client.transition.LooseEndCinematicClient.register();
        org.agmas.noellesroles.client.roulette.RouletteClient.register();
        RouletteDevilClient.register();
        IdentityScannerClient.register();
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
                org.agmas.noellesroles.content.effects.GravityFlipManager.clearClient());
        org.agmas.noellesroles.client.map.AreaMapManager.register();
        org.agmas.noellesroles.client.map.AreaMapHud.register();
        TimeRewindClientEffect.initialize();
        SackGhostClient.register();
        SackGhostRealmFx.register();
        DeathReactionClientHandle.register();
        FakeSteveClient.register();
        ClientFakeSteveHuntState.register();
        org.agmas.noellesroles.client.RoadRollerClient.register();
        // 机动者：滑铲输入上报 + 跪滑姿态状态
        org.agmas.noellesroles.client.JidongzheClient.register();
        org.agmas.noellesroles.client.JiaLeKillerClient.register();
        NoellesrolesClientAmbientSounds.register();
        MomentMusicClient.register();
        FinalDuelSettingsClient.register();
        org.agmas.noellesroles.client.hud.FinalDuelHud.register();
        // Dream（Dream）：颤抖视角漂移 + 虚拟血量条（准星指向受伤玩家时显示）
        org.agmas.noellesroles.game.roles.killer.dream.client.DreamClientHandler.register();
        // 破镜重圆：药水驱动的客户端坍缩/还原与坠落方块动画
        MirrorReunionSceneManager.register();
        // 视觉干扰花屏覆盖渲染
        org.agmas.noellesroles.client.hud.VisualInterferenceOverlay.register();
        // 阿蒙终幕「阿蒙时刻」：全屏稍偏灰滤镜。
        org.agmas.noellesroles.client.event.CommonHudRenderCallback.EVENT.register((g, dt) -> {
            if (ClientAmonState.isFinaleVisible()) {
                g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0x33707078);
            }
        });
        // 神父「天堂制造」：全屏时钟 HUD 与滤镜强度推进
        org.agmas.noellesroles.client.event.CommonHudRenderCallback.EVENT
                .register(PriestHeavenClient::renderHud);
        // 注册游戏结束事件，清除建筑师客户端墙
        {
            NewspaperItem.runner = (stack, hand) -> {
                Minecraft minecraft = Minecraft.getInstance();
                if (!hand.equals(InteractionHand.MAIN_HAND))
                    return false;
                minecraft.setScreen(new NewspaperScreen(stack, hand));
                return true;
            };
        }
        // 信使信封 GUI 回调
        {
            CourierMailItem.openSendScreen = (player, hand) -> {
                Minecraft minecraft = Minecraft.getInstance();
                // 只有信使可以打开送信页面
                if (SREClient.gameComponent != null && minecraft.level != null
                        && !SREClient.gameComponent.isRole(player, ModRoles.COURIER)) {
                    return;
                }
                minecraft.setScreen(new CourierScreen(hand));
            };
            CourierMailItem.openReceiveScreen = (player, hand) -> {
                Minecraft minecraft = Minecraft.getInstance();
                minecraft.setScreen(new CourierMailReceiveScreen(hand));
            };
        }
        io.wifi.starrailexpress.event.client.OnGameFinishedClient.EVENT.register(() -> {
            ClientWallManager.clearAll();
            // 厨师：清除所有「客户端」食物盘 / 饮料盘
            ClientChefTrayManager.clearAll();
            // 神父「天堂制造」：结算时播放尾奏并复位客户端序列状态
            if (PriestHeavenClient.consumePendingEnding()) {
                PriestHeavenClient.playEnding();
            }
            PriestHeavenClient.reset();
            // 关闭推理师罗盘界面
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.screen instanceof ReasonerCompassScreen) {
                minecraft.screen.onClose();
            }
        });
        // 注册HUD渲染
        LimitedInventoryScreen.NotAllowItemTakePredicates.add(stack -> stack.is(ModItems.BOMB));

        BlockEntityRenderers.register(
                ModBlocks.VENDING_MACHINES_BLOCK_ENTITY,
                VendingMachinesBlockEntityRenderer::new);
        // 关押门：复用核心 SmallDoorBlockEntityRenderer + 钢门贴图，使其外观/开关动画同铁门
        BlockEntityRenderers.register(
                ModBlocks.DETENTION_DOOR_ENTITY,
                ctx -> new SmallDoorBlockEntityRenderer(SRE.watheId("textures/entity/anthracite_steel_door.png"),
                        ctx));

        BlockEntityRenderers.register(org.agmas.noellesroles.init.ModSceneBlocks.BREAKING_BRIDGE_ENTITY,
                org.agmas.noellesroles.client.renderer.BreakingBridgeBlockEntityRenderer::new);

        BlockEntityRenderers.register(SREFumoBlocks.PLUSH_BLOCK_ENTITY, SREPlushBlockEntityRenderer::new);

        // 厨师「客户端」食物盘 / 饮料盘：盘内物品的渲染（BE 由 ClientChefTrayManager 在客户端挂上）
        BlockEntityRenderers.register(ModBlocks.CHEF_TRAY_BLOCK_ENTITY,
                org.agmas.noellesroles.client.render.ChefPlateRenderer::new);

        BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.VENDING_MACHINES_BLOCK, RenderType.translucent());
        BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.LOTTERY_MACHINE_BLOCK, RenderType.translucent());
        // 场景方块：有毒区域 / 迷雾区域 半透明
        BlockRenderLayerMap.INSTANCE.putBlock(
                org.agmas.noellesroles.init.ModSceneBlocks.POISON_ZONE, RenderType.translucent());
        BlockRenderLayerMap.INSTANCE.putBlock(
                org.agmas.noellesroles.init.ModSceneBlocks.FOG_ZONE, RenderType.translucent());
        BlockRenderLayerMap.INSTANCE.putBlock(
                org.agmas.noellesroles.init.ModSceneBlocks.ANTI_GRAVITY_BLOCK, RenderType.translucent());
        LoopingMirrorClientRenderer.register();
        // 灌木（树叶贴图）使用 cutout 渲染层
        BlockRenderLayerMap.INSTANCE.putBlock(
                org.agmas.noellesroles.init.ModSceneBlocks.BUSH, RenderType.cutoutMipped());
        // 水阀（镶板贴图，透明背景）使用 cutout 渲染层
        BlockRenderLayerMap.INSTANCE.putBlock(
                org.agmas.noellesroles.init.ModSceneBlocks.WATER_VALVE, RenderType.cutout());

        // 注册C4背部渲染
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register(
                (entityType, entityRenderer, registrationHelper, context) -> {
                    if (entityRenderer instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer pr) {
                        registrationHelper.register(new C4BackFeatureRenderer(pr));
                        registrationHelper.register(new HandCuffsFeatureRenderer(pr));
                        // 欧拉一拳：持有时手臂呈金色包裹（第三人称）
                        registrationHelper.register(new OraGoldArmFeatureRenderer(pr));
                    }
                });

        MercenaryContractItem.openGuiRunner = () -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null)
                return;
            client.execute(() -> {
                client.setScreen(new MercenaryContractScreen());
            });
        };
        ProblemSetItem.openScreenCallback = () -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null)
                return;
            client.execute(() -> {
                client.setScreen(new MathSolverScreen());
            });
        };
        PanItem.openScreenCallback = () -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null)
                return;
            client.setScreen(new ChefStartGameScreen());
        };
        // 场景方块客户端屏幕回调（避免服务端加载 Screen 类导致崩溃）
        org.agmas.noellesroles.content.block.scene.ReactorBlock.openReactorScreenCallback = (pos) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null)
                return;
            mc.setScreen(new io.wifi.starrailexpress.client.gui.screen.SimpleQuestMinigameScreen(pos,
                    () -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
                            new org.agmas.noellesroles.packet.ReactorMinigameCompleteC2SPacket(pos)),
                    io.wifi.starrailexpress.client.gui.screen.SimpleQuestMinigameScreen.Mode.REACTOR_TEMPERATURE));
        };
        org.agmas.noellesroles.content.block.scene.WaterValveBlock.openWaterValveScreenCallback = (pos) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null)
                return;
            mc.setScreen(new io.wifi.starrailexpress.client.gui.screen.SimpleQuestMinigameScreen(pos,
                    () -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
                            new org.agmas.noellesroles.packet.WaterValveMinigameCompleteC2SPacket(pos)),
                    io.wifi.starrailexpress.client.gui.screen.SimpleQuestMinigameScreen.Mode.WATER_VALVE));
        };
        org.agmas.noellesroles.content.block.scene.DebrisPileBlock.openDebrisPileScreenCallback = (pos) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null)
                return;
            mc.setScreen(new io.wifi.starrailexpress.client.gui.screen.PhysicalQuestMinigameScreen(pos,
                    () -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
                            new org.agmas.noellesroles.packet.DebrisPileMinigameCompleteC2SPacket(pos)),
                    io.wifi.starrailexpress.client.gui.screen.PhysicalQuestMinigameScreen.Kind.EXTINGUISH));
        };
        org.agmas.noellesroles.content.block.scene.MovingPlatformBlock.openMovingPlatformConfigCallback = (pos) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null)
                return;
            if (mc.level.getBlockEntity(
                    pos) instanceof org.agmas.noellesroles.content.block_entity.scene.MovingPlatformBlockEntity mbe) {
                mc.setScreen(new org.agmas.noellesroles.client.screen.MovingPlatformConfigScreen(
                        pos, mbe.getDistance(), mbe.getSpeed(), mbe.getCollisionSize()));
            }
        };
        org.agmas.noellesroles.content.block.scene.HurricaneDeviceBlock.openHurricaneDeviceConfigCallback = (pos) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null)
                return;
            if (mc.level.getBlockEntity(
                    pos) instanceof org.agmas.noellesroles.content.block_entity.scene.HurricaneDeviceBlockEntity hbe) {
                mc.setScreen(new org.agmas.noellesroles.client.screen.HurricaneDeviceConfigScreen(pos, hbe.getRadius(),
                        hbe.getHeight(), hbe.isPersistent(), hbe.getSpawnIntervalSeconds(), hbe.getDurationSeconds()));
            }
        };
        org.agmas.noellesroles.content.block.scene.TrashCanBlock.openTrashCanConfigCallback = (pos) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null)
                return;
            if (mc.level.getBlockEntity(
                    pos) instanceof org.agmas.noellesroles.content.block_entity.scene.TrashCanBlockEntity trashCan) {
                mc.setScreen(new org.agmas.noellesroles.client.screen.TrashCanConfigScreen(pos,
                        trashCan.isWhitelistEnabled(),
                        trashCan.getWhitelist(), trashCan.isBlacklistEnabled(), trashCan.getBlacklist()));
            }
        };
        // 注册钓鱼佬钓竿抛竿模型谓词
        net.minecraft.client.renderer.item.ItemProperties.register(
                ModItems.FISHER_ROD,
                net.minecraft.resources.ResourceLocation.withDefaultNamespace("cast"),
                (stack, level, entity, seed) -> {
                    if (entity == null) return 0.0F;
                    boolean isCasting = entity instanceof net.minecraft.world.entity.player.Player p
                            && p.fishing instanceof CustomFishingHookEntity;
                    return isCasting ? 1.0F : 0.0F;
                });

        EntityRendererRegistry.register(ModEntities.LARGE_OIL_CAN,
                context -> new net.minecraft.client.renderer.entity.ThrownItemRenderer<>(context, 1.5F, false));
        EntityRendererRegistry.register(ModEntities.WHEELCHAIR, WheelchairEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.RPG7_ROCKET,
                org.agmas.noellesroles.content.entity.Rpg7RocketRenderer::new);
        EntityRendererRegistry.register(ModEntities.WHEELCHAIR, WheelchairEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.CIPHER_DRONE,
                org.agmas.noellesroles.game.roles.neutral.cipher.CipherDroneEntityRenderer::new);

        // 棺材实体渲染器（无碰撞装饰实体）
        EntityRendererRegistry.register(ModEntities.COFFIN, CoffinEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.DURABILITY_BOAT, (ctx) -> new DurabilityBoatRenderer(ctx, false));
        EntityRendererRegistry.register(ModEntities.WHEELCHAIR_FIELD_ITEM, WheelchairFieldItemRenderer::new);
        EntityRendererRegistry.register(ModEntities.ROLLING_STONE,
                org.agmas.noellesroles.client.render.RollingStoneRenderer::new);
        EntityRendererRegistry.register(ModEntities.ROLLING_LOG,
                org.agmas.noellesroles.client.render.RollingLogRenderer::new);
        EntityRendererRegistry.register(ModEntities.PIGEON,
                org.agmas.noellesroles.client.render.PigeonRenderer::new);
        EntityRendererRegistry.register(ModEntities.MOVING_PLATFORM,
                org.agmas.noellesroles.client.render.MovingPlatformRenderer::new);
        EntityRendererRegistry.register(ModEntities.HURRICANE,
                org.agmas.noellesroles.client.render.EmptyEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MUMMY,
                net.minecraft.client.renderer.entity.HuskRenderer::new);
        EntityRendererRegistry.register(ModEntities.UNDEAD,
                org.agmas.noellesroles.client.renderer.UndeadEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MORPHLING_KNIFE_DUMMY,
                org.agmas.noellesroles.client.renderer.MorphlingKnifeDummyRenderer::new);
        // 注册幻术师假人实体渲染器
        EntityRendererRegistry.register(ModEntities.ILLUSION_DECOY,
                org.agmas.noellesroles.client.renderer.IllusionDecoyRenderer::new);
        // 雕刻家：两格高的未雕刻石料 + 玩家皮肤的雕像假人（雕像复用傀儡本体渲染器）
        EntityRendererRegistry.register(ModEntities.SCULPTOR_STONE,
                org.agmas.noellesroles.client.renderer.SculptorStoneRenderer::new);
        EntityRendererRegistry.register(ModEntities.SCULPTOR_STATUE,
                context -> new org.agmas.noellesroles.client.renderer.PuppeteerBodyEntityRenderer<>(context, false));
        EntityRendererRegistry.register(ModEntities.DOOMED_SINNER_BODY,
                context -> new io.wifi.starrailexpress.client.render.entity.PlayerBodyEntityRenderer<>(context, false));
        EntityRendererRegistry.register(ModEntities.SALTED_FISH_BODY,
                context -> new io.wifi.starrailexpress.client.render.entity.PlayerBodyEntityRenderer<>(context, false));
        // 注册鬼魅幻影实体渲染器
        EntityRendererRegistry.register(ModEntities.GHOST_PHANTOM, GhostPhantomEntityRenderer::new);
        // 注册鬼影残影实体渲染器（固定残影贴图假人）
        EntityRendererRegistry.register(ModEntities.GHOSTYING_AFTERIMAGE,
                org.agmas.noellesroles.client.renderer.GhostyingAfterimageEntityRenderer::new);
        // 注册对话 NPC 实体渲染器
        EntityRendererRegistry.register(ModEntities.DIALOG_NPC,
                org.agmas.noellesroles.client.renderer.DialogNpcEntityRenderer::new);
        // 注册时空旅者传送门实体渲染器
        EntityRendererRegistry.register(ModEntities.RUIKE_PORTAL,
                org.agmas.noellesroles.client.render.RuikePortalRenderer::new);
        // 密客无人机驾驶中：按渲染帧同步相机旋转，修复冲锋时旋转不跟手（20Hz tick 复制太钝）
        // Fabric API 1.21.1 没有 RenderTickEvent，用 WorldRenderEvents.START（每个世界渲染帧触发一次）
        WorldRenderEvents.START.register(context -> {
            float tickDelta = context.tickCounter().getGameTimeDeltaPartialTick(false);
            net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getInstance();
            if (client.player == null || client.level == null || client.isPaused()) return;
            org.agmas.noellesroles.game.roles.neutral.cipher.CipherPlayerComponent cipher =
                    org.agmas.noellesroles.game.roles.neutral.cipher.CipherPlayerComponent.KEY.get(client.player);
            if (!cipher.droneActive || cipher.droneId == null) return;
            org.agmas.noellesroles.game.roles.neutral.cipher.CipherDroneEntity drone = cachedCipherDrone;
            if (drone == null || drone.isRemoved()) return;
            // 玩家的逐帧插值视角 → 无人机；插值对保持"上一帧 → 当前帧"连续，相机每帧即时跟手
            float frameYaw = net.minecraft.util.Mth.lerp(tickDelta, client.player.yRotO, client.player.getYRot());
            float framePitch = net.minecraft.util.Mth.lerp(tickDelta, client.player.xRotO, client.player.getXRot());
            drone.yRotO = drone.getYRot();
            drone.xRotO = drone.getXRot();
            drone.setYRot(frameYaw);
            drone.setXRot(framePitch);
        });
        // 密客无人机：本体不动，相机绑定到无人机 + 远程驱动
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.level == null) return;
            CipherPlayerComponent cipher = CipherPlayerComponent.KEY.get(client.player);
            if (cipher.droneActive && cipher.droneId != null) {
                // 缓存命中：直接跳过 entitiesForRendering 遍历（ClientLevel 无 getEntity(UUID)）
                Entity drone = null;
                if (cachedCipherDrone != null && !cachedCipherDrone.isRemoved()
                        && cipher.droneId.equals(cachedCipherDrone.getUUID())) {
                    drone = cachedCipherDrone;
                } else {
                    for (Entity e : client.level.entitiesForRendering()) {
                        if (cipher.droneId.equals(e.getUUID())) {
                            drone = e;
                            if (e instanceof org.agmas.noellesroles.game.roles.neutral.cipher.CipherDroneEntity cde) {
                                cachedCipherDrone = cde;
                            }
                            break;
                        }
                    }
                    if (drone == null) cachedCipherDrone = null;
                }

                // 先算本地按键位（只依赖输入，与是否渲染到无人机无关）
                long win = client.getWindow().getWindow();
                int bits = 0;
                if (com.mojang.blaze3d.platform.InputConstants.isKeyDown(win, org.lwjgl.glfw.GLFW.GLFW_KEY_W))
                    bits |= CipherDroneControlC2SPacket.BIT_FORWARD;
                if (com.mojang.blaze3d.platform.InputConstants.isKeyDown(win, org.lwjgl.glfw.GLFW.GLFW_KEY_S))
                    bits |= CipherDroneControlC2SPacket.BIT_BACK;
                if (com.mojang.blaze3d.platform.InputConstants.isKeyDown(win, org.lwjgl.glfw.GLFW.GLFW_KEY_A))
                    bits |= CipherDroneControlC2SPacket.BIT_LEFT;
                if (com.mojang.blaze3d.platform.InputConstants.isKeyDown(win, org.lwjgl.glfw.GLFW.GLFW_KEY_D))
                    bits |= CipherDroneControlC2SPacket.BIT_RIGHT;
                if (com.mojang.blaze3d.platform.InputConstants.isKeyDown(win, org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE))
                    bits |= CipherDroneControlC2SPacket.BIT_ASCEND;
                if (com.mojang.blaze3d.platform.InputConstants.isKeyDown(win, org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT))
                    bits |= CipherDroneControlC2SPacket.BIT_DESCEND;
                if (client.options.keyUse.isDown())
                    bits |= CipherDroneControlC2SPacket.BIT_USE;
                float lookYaw = client.player.getYRot();
                float lookPitch = client.player.getXRot();

                // 相机绑定 + 本地即时朝向 + 开启本地运动预测
                if (drone != null) {
                    if (client.getCameraEntity() != drone) {
                        client.setCameraEntity(drone);
                        cipherCameraBound = true;
                    }
                    // 不覆盖 xRotO/yRotO，保留原版跨帧插值避免俯仰跳变
                    drone.setYRot(lookYaw);
                    drone.setXRot(lookPitch);
                    // 喂本 tick 输入给本地预测（服务端仍通过下面的包保持权威）
                    if (drone instanceof org.agmas.noellesroles.game.roles.neutral.cipher.CipherDroneEntity cde) {
                        cde.applyControlInput(bits, lookYaw, lookPitch);
                        cde.setLocalPredict(true);
                        cde.setBombLoaded(cipher.bombLoaded);
                    }
                }

                // 控制包发送与"能否渲染到无人机"解耦——只要驾驶中就每 tick 发送
                ClientPlayNetworking.send(new CipherDroneControlC2SPacket(bits, lookYaw, lookPitch));
                org.agmas.noellesroles.game.roles.neutral.cipher.CipherClientState.tickFinishSpelling(client);
                // 驾驶时锁定物品栏：仅最后三格(7/8/9)可切换
                org.agmas.noellesroles.game.roles.neutral.cipher.CipherClientState.lockHotbarToLocal3(client);

            } else {
                // 退出驾驶：恢复原物品栏选择
                org.agmas.noellesroles.game.roles.neutral.cipher.CipherClientState.unlockHotbar(client);
                // 未驾驶：把相机从无人机还原本体
                if (cipherCameraBound) {
                    if (client.getCameraEntity() != client.player) {
                        client.setCameraEntity(client.player);
                    }
                    cipherCameraBound = false;
                }
                cachedCipherDrone = null;
            }
        });
        // 注册幻魔者恼鬼实体渲染器（使用原版恼鬼模型和贴图）
        EntityRendererRegistry.register(ModEntities.HUANMOZHE_VEX,
                net.minecraft.client.renderer.entity.VexRenderer::new);

        EntityModelLayerRegistry.registerModelLayer(WheelchairEntityModel.LAYER_LOCATION,
                WheelchairEntityModel::createBodyLayer);
        EntityModelLayerRegistry.registerModelLayer(CoffinEntityModel.LAYER_LOCATION,
                CoffinEntityModel::createBodyLayer);
        EntityModelLayerRegistry.registerModelLayer(
                org.agmas.noellesroles.game.roles.neutral.cipher.CipherDroneModel.LAYER_LOCATION,
                org.agmas.noellesroles.game.roles.neutral.cipher.CipherDroneModel::createBodyLayer);
        AllowNameRender.EVENT.register((target) -> {
            SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
                    .get(target.level());
            if (gameWorldComponent.isRole(target,
                    ModRoles.INSANE_KILLER)) {
                var insaneComponent = InsaneKillerPlayerComponent.KEY.get(target);
                if (insaneComponent != null) {
                    if (insaneComponent.isActive || insaneComponent.inNearDeath()) {
                        return false;
                    }
                }

            }
            return true;
        });
        ClientEmbalmerState.register();
        org.agmas.noellesroles.client.ClientEmbalmerPaletteState.register();
        ModRoles.EMBALMER.setInventoryScreenExtensionFactory(
                org.agmas.noellesroles.client.rolescreen.EmbalmerRoleScreenExtension::new);
        ModRoles.WIZARD.setInventoryScreenExtensionFactory(
                org.agmas.noellesroles.client.rolescreen.WizardRoleScreenExtension::new);
        ModRoles.MAGE.setInventoryScreenExtensionFactory(
                org.agmas.noellesroles.client.rolescreen.MageRoleScreenExtension::new);
        ModRoles.AMON.setInventoryScreenExtensionFactory(
                org.agmas.noellesroles.client.rolescreen.AmonRoleScreenExtension::new);
        org.agmas.noellesroles.client.HamoonClientFx.register();
        org.agmas.noellesroles.client.RefugeeDesperadoClientFx.register();
        ClientSkincrawlerState.register();
        SaltedFishClientHandle.register();
        KalabiqiumiaoClientHandle.register();
        TwoDimensionalCameraClientHandle.register();
        PointerClientHandle.register();
        HakoniwaVisionClientHandle.register();
        org.agmas.noellesroles.client.ClientAmonState.register();
        // 坠木角色皮肤替换
        io.wifi.starrailexpress.event.OnGettingPlayerSkin.EVENT.register((player) -> {
            if (SREClient.gameComponent == null || !SREClient.gameComponent.isRunning())
                return null;
            if (SREClient.gameComponent.isRole(player, org.agmas.noellesroles.role.ModRoles.ZHUIMU)) {
                return io.wifi.starrailexpress.event.OnGettingPlayerSkin.PlayerSkinResult.playerSkin(
                        org.agmas.noellesroles.Noellesroles.id("textures/entity/zhuimu_dream.png"),
                        net.minecraft.client.resources.PlayerSkin.Model.WIDE);
            }
            return null;
        });
        // 嘉豪角色皮肤替换（技能激活期间变为嘉豪史蒂夫）
        io.wifi.starrailexpress.event.OnGettingPlayerSkin.EVENT.register((player) -> {
            if (SREClient.gameComponent == null || !SREClient.gameComponent.isRunning())
                return null;
            if (SREClient.gameComponent.isRole(player, org.agmas.noellesroles.role.ModRoles.JIAHAO)) {
                var comp = org.agmas.noellesroles.component.ModComponents.JIAHAO.get(player);
                if (comp != null && comp.isSkinActive()) {
                    return io.wifi.starrailexpress.event.OnGettingPlayerSkin.PlayerSkinResult.playerSkin(
                            org.agmas.noellesroles.Noellesroles.id("textures/entity/jiahao_steve.png"),
                            net.minecraft.client.resources.PlayerSkin.Model.WIDE);
                }
            }
            return null;
        });
        // 木乃伊角色皮肤替换：强制为木乃伊皮肤（同坠木模式，统一宽体模型）
        io.wifi.starrailexpress.event.OnGettingPlayerSkin.EVENT.register((player) -> {
            if (SREClient.gameComponent == null || !SREClient.gameComponent.isRunning())
                return null;
            if (SREClient.gameComponent.isRole(player, org.agmas.noellesroles.role.ModRoles.MUNAIYI_DESERT)) {
                return io.wifi.starrailexpress.event.OnGettingPlayerSkin.PlayerSkinResult.playerSkin(
                        org.agmas.noellesroles.Noellesroles.id("textures/entity/munaiyi.png"),
                        net.minecraft.client.resources.PlayerSkin.Model.WIDE);
            }
            return null;
        });
        CommonClientHudRenderer.registerRenderersEvent();
        org.agmas.noellesroles.client.hud.VirtualHealthHud.register();
        WorldRenderEvents.AFTER_TRANSLUCENT.register((renderContext) -> {
            TaskBlockOverlayRenderer.render(renderContext);
            TwoDimensionalTaskArrowRenderer.render(renderContext);
            org.agmas.noellesroles.gunfx.GunTracerRenderer.render(renderContext);
        });
        // 任务点透视穿透失明遮罩：向失明症模组注册遮罩绘制扩展（失明症未安装时自动跳过）
        org.agmas.noellesroles.client.blindness.TaskPointMaskBridge.init();
        // 杀手透视：红色轮廓显示地雷
        WorldRenderEvents.AFTER_TRANSLUCENT.register(LandmineOutlineRenderer::render);
        // 雕刻家直觉：穿墙轮廓标出场上石料与雕像假人的位置
        WorldRenderEvents.AFTER_TRANSLUCENT.register(
                org.agmas.noellesroles.client.renderer.SculptorIntuitionRenderer::render);
        // 关灯期间：狼人↔好人红色连线（仅杀手阵营可见）
        WorldRenderEvents.AFTER_TRANSLUCENT.register(WerewolfBlackoutLineRenderer::render);
        // 点穴大师：在目标身上绘制穴位红框（仅大师客户端）
        WorldRenderEvents.AFTER_TRANSLUCENT.register(DianxueMasterAcupointRenderer::render);
        // 荡索者：勾住方块时在本人与锚点之间画黑色绳索
        WorldRenderEvents.AFTER_TRANSLUCENT.register(ReconBotRopeRenderer::render);
        DianxueMasterClientState.registerAttackHook();
        InstinctRenderer.registerInstinctEvents();
        // 密客：无人机驾驶时透视渲染本体（穿墙可见自己的身体模型）
        WorldRenderEvents.AFTER_TRANSLUCENT.register(
                org.agmas.noellesroles.game.roles.neutral.cipher.CipherSelfXrayRenderer::render);
        // 密客：无人机驾驶时对全员按阵营染色透视（悍匪橙 / 杀手同伙红 / 其余粉）
        org.agmas.noellesroles.game.roles.neutral.cipher.CipherSelfXrayRenderer.registerFactionHighlight();

        // 反重力方块状态同步（S2C）：维护客户端反重力集合，供本地物理预测 / 模型倒立 / 相机翻转读取
        ClientPlayNetworking.registerGlobalReceiver(GravityFlipS2CPacket.ID,
                (payload, context) -> context.client().execute(() ->
                        org.agmas.noellesroles.content.effects.GravityFlipManager
                                .setClientFlipped(payload.playerId(), payload.flipped())));
        ClientPlayNetworking.registerGlobalReceiver(OpenWeightliftingMinigameS2CPacket.ID, (payload, context) -> {
            context.client().execute(() -> context.client()
                    .setScreen(new org.agmas.noellesroles.client.screen.WeightliftingMinigameScreen(
                            payload.benchPos(), payload.hasExerciseTask())));
        });
        ClientPlayNetworking.registerGlobalReceiver(WeightliftingPoseS2CPacket.ID, (payload, context) -> {
            context.client().execute(() -> {
                org.agmas.noellesroles.game.minigame.weightlifting.WeightliftingMinigameSessions
                        .setClientLying(payload.playerId(), payload.lying());
                if (context.client().level != null) {
                    var target = context.client().level.getPlayerByUUID(payload.playerId());
                    if (target != null) {
                        target.setPose(payload.lying()
                                ? net.minecraft.world.entity.Pose.SLEEPING
                                : net.minecraft.world.entity.Pose.STANDING);
                        target.refreshDimensions();
                    }
                }
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(ReasonerOpenScreenS2CPacket.ID, (payload, context) -> {
            context.client().execute(() -> context.client().setScreen(new ReasonerCompassScreen(payload)));
        });

        // 雕刻家：服务端下发打开雕刻选人界面
        ClientPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.packet.SculptorCarveOpenS2CPacket.ID, (payload, context) -> {
                    context.client().execute(() -> {
                        if (context.client().player != null) {
                            context.client().setScreen(
                                    new org.agmas.noellesroles.client.screen.SculptorCarveScreen(
                                            payload.stoneEntityId()));
                        }
                    });
                });

        // 重刑犯「做出你的抉择」：服务端通知开启抉择 GUI
        ClientPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.packet.ConvictChoiceOpenS2CPacket.ID, (payload, context) -> {
                    context.client().execute(() -> context.client()
                            .setScreen(new org.agmas.noellesroles.client.screen.ConvictChoiceScreen(payload)));
                });

        // 神父：天堂序列状态同步（HUD / 滤镜 / 镜头）
        ClientPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.packet.PriestHeavenStateS2CPacket.ID, (payload, context) -> {
                    context.client().execute(() -> PriestHeavenClient.apply(payload));
                });

        // 神父：服务端通知开启「天堂制造」咏诵界面
        ClientPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.packet.PriestChantOpenS2CPacket.ID, (payload, context) -> {
                    context.client().execute(() -> context.client()
                            .setScreen(new org.agmas.noellesroles.client.screen.PriestChantScreen()));
                });

        // 玩偶制作器：服务端通知开启「输入玩家 ID 产出玩偶」界面
        ClientPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.packet.PlushMakerOpenS2CPacket.ID, (payload, context) -> {
                    context.client().execute(() -> context.client()
                            .setScreen(new org.agmas.noellesroles.client.screen.PlushMakerScreen()));
                });

        // 点穴大师：收到穴位同步后更新世界内身体穴位状态（不再打开全屏界面）
        ClientPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.packet.DianxueMasterSyncS2CPacket.ID, (payload, context) -> {
                    context.client().execute(() -> DianxueMasterClientState.handleSync(payload));
                });

        // 木乃伊技能1：服务端通知打开背包，在背包中点头像选择诅咒目标（同操纵师选人交互）
        ClientPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.packet.MunaiyiOpenInventoryS2CPacket.ID, (payload, context) -> {
                    context.client().execute(() -> {
                        var client = context.client();
                        if (client.player != null) {
                            client.setScreen(
                                    new io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen(
                                            client.player));
                        }
                    });
                });

        // 失明症：导盲杖探测揭示（照搬原模组的防御性校验：序列号/数量/距离/唯一中心块）
        ClientPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.packet.ContactRevealS2CPacket.ID, (payload, context) -> {
                    context.client().execute(() -> {
                        var client = context.client();
                        if (client.player == null || payload.sequence() < 0 || payload.entries().isEmpty()
                                || payload.entries().size() > org.agmas.noellesroles.packet.ContactRevealS2CPacket.MAX_ENTRIES
                                || net.minecraft.world.phys.Vec3.atCenterOf(payload.center())
                                        .distanceToSqr(client.player.position()) > 36.0) {
                            org.agmas.noellesroles.Noellesroles.LOGGER.warn("[失明症] 揭示包被拒: 基础校验失败 seq={} entries={}",
                                    payload.sequence(), payload.entries().size());
                            return;
                        }
                        int centers = 0;
                        for (var entry : payload.entries()) {
                            if (!entry.isValid()
                                    || net.minecraft.world.phys.Vec3.atCenterOf(entry.resolve(payload.center()))
                                            .distanceToSqr(client.player.position()) > 49.0) {
                                org.agmas.noellesroles.Noellesroles.LOGGER.warn("[失明症] 揭示包被拒: 条目校验失败");
                                return;
                            }
                            if (entry.center()) {
                                centers++;
                            }
                        }
                        if (centers == 1) {
                            org.agmas.noellesroles.client.blindness.ContactRevealManager.accept(payload.center(),
                                    payload.entries());
                            org.agmas.noellesroles.Noellesroles.LOGGER.info("[失明症] 揭示已接收: seq={} entries={}",
                                    payload.sequence(), payload.entries().size());
                        } else {
                            org.agmas.noellesroles.Noellesroles.LOGGER.warn("[失明症] 揭示包被拒: 中心块数量={}", centers);
                        }
                    });
                });

        // 失明症：生物声纹标记 + 弱轮廓揭示
        ClientPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.packet.SoundEchoS2CPacket.ID, (payload, context) -> {
                    context.client().execute(() -> {
                        var client = context.client();
                        if (client.player == null || client.level == null
                                || payload.entries().size() > org.agmas.noellesroles.packet.SoundEchoS2CPacket.MAX_ENTRIES
                                || !Float.isFinite(payload.strength()) || payload.strength() < 0F
                                || payload.strength() > 1F) {
                            return;
                        }
                        org.agmas.noellesroles.client.blindness.SoundEchoHudRenderer.accept(payload.soundPos(),
                                payload.category(), payload.strength(), payload.occluded());
                        var source = switch (payload.category()) {
                            case DANGER -> org.agmas.noellesroles.client.blindness.RevealSource.ENTITY_DANGER;
                            case AMBIENT -> org.agmas.noellesroles.client.blindness.RevealSource.ENTITY_AMBIENT;
                            case FOOTSTEP -> org.agmas.noellesroles.client.blindness.RevealSource.ENTITY_FOOTSTEP;
                        };
                        org.agmas.noellesroles.client.blindness.ContactRevealManager.acceptSound(payload.blockCenter(),
                                source, payload.strength(), payload.entries());
                    });
                });

        // 对话 NPC：收到 S2C 包后打开对话界面
        ClientPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.packet.OpenDialogNpcScreenS2CPacket.ID, (payload, context) -> {
                    context.client().execute(() -> context.client()
                            .setScreen(new org.agmas.noellesroles.client.screen.DialogNpcScreen(payload)));
                });

        ClientPlayNetworking.registerGlobalReceiver(DoomedSinnerFateRevealS2CPacket.ID, (payload, context) -> {
            context.client().execute(() -> context.client()
                    .setScreen(new DoomedSinnerFateScreen(payload)));
        });

        ClientPlayNetworking.registerGlobalReceiver(ShowCustomNewspaperPacket.ID, (payload, context) -> {
            context.client().setScreen(new NewspaperScreen(payload.pages(),
                    (payload.title().orElse(Component.literal(""))), (payload.author().orElse(Component.literal("")))));
        });
        ClientPlayNetworking.registerGlobalReceiver(CreateClientSmokeAreaPacket.ID, (payload, context) -> {
            ClientSmokeAreaManager.createSmokeArea(context.client().level, payload.position(), payload.radius(),
                    payload.durationTicks());
        });
        // 枪械射击轨迹：服务端广播弹道终点，客户端渲染渐隐轨迹线
        ClientPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.gunfx.GunTracerS2CPacket.ID, (payload, context) -> context.client()
                        .execute(() -> org.agmas.noellesroles.gunfx.GunTracerRenderer.onPacket(payload)));

        // 建筑师墙数据S2C包
        ClientPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.BuilderWallS2CPacket.ID,
                (payload, context) -> {
                    ClientWallManager.createWall(payload.wallId(), payload.brickPositions(), payload.cobwebPositions(),
                            payload.durationTicks());
                });
        ClientPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.BuilderRemoveWallS2CPacket.ID,
                (payload, context) -> {
                    ClientWallManager.removeWall(payload.wallId());
                });

        // 退伍军人冲刺翻滚动画S2C包
        ClientPlayNetworking.registerGlobalReceiver(VeteranRollS2CPacket.ID, (payload, context) -> {
            var level = context.client().level;
            if (level != null) {
                VeteranRollTracker.startRoll(payload.entityId(),
                        new Vec3(payload.dirX(), 0.0D, payload.dirZ()), level.getGameTime());
            }
        });

        // 厨师「客户端」食物盘 / 饮料盘：服务端广播的增删改（PLACE / UPDATE / REMOVE）
        ClientPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.ChefTrayS2CPacket.ID,
                (payload, context) -> context.client().execute(() -> ClientChefTrayManager.handle(payload)));

        // 每 tick 清理过期的翻滚动画状态
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level != null) {
                VeteranRollTracker.cleanup(client.level.getGameTime());
            }
            // 厨师盘子：恢复被破坏 / 被服务端区块更新覆盖的盘子
            ClientChefTrayManager.tick();
        });

        ClientPlayNetworking.registerGlobalReceiver(CreateCreeperBombAreaPacket.ID, (payload, context) -> {
            final var p = context.player();
            final var level = context.client().level;
            Vec3 pos = payload.position();
            double dist = p.distanceToSqr(pos);
            if (dist > 4096)
                return; // 64格距离限制

            for (int i = 0; i < 300; i++) {
                // 随机偏移位置
                double offsetX = (level.random.nextDouble() - 0.5) * 2;
                double offsetY = level.random.nextDouble() * 2;
                double offsetZ = (level.random.nextDouble() - 0.5) * 2;
                double x = pos.x + offsetX;
                double y = pos.y + offsetY;
                double z = pos.z + offsetZ;

                // 随机速度
                double speed = 0.3;
                double vx = (level.random.nextDouble() - 0.5) * speed;
                double vy = level.random.nextDouble() * speed;
                double vz = (level.random.nextDouble() - 0.5) * speed;

                float startHue = level.random.nextFloat(); // 0-1
                float endHue = (startHue + 0.3f) % 1.0f;
                java.awt.Color startRgb = new java.awt.Color(java.awt.Color.HSBtoRGB(startHue, 1.0f, 1.0f));
                java.awt.Color endRgb = new java.awt.Color(java.awt.Color.HSBtoRGB(endHue, 1.0f, 1.0f));

                Vector3f startColor = new Vector3f(
                        (startRgb.getRed() * 1f) / 255.0f,
                        (startRgb.getGreen() * 1f) / 255.0f,
                        (startRgb.getBlue() * 1f) / 255.0f);
                Vector3f endColor = new Vector3f(
                        (endRgb.getRed() * 1f) / 255.0f,
                        (endRgb.getGreen() * 1f) / 255.0f,
                        (endRgb.getBlue() * 1f) / 255.0f);
                // 创建并添加粒子
                level.addParticle(
                        new DustColorTransitionOptions(startColor, endColor, 1.0f),
                        true, x, y, z, vx, vy, vz);
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.game.roles.innocence.fool.FoolOpenTarotVoteS2CPacket.ID,
                (payload, context) -> {
                    final var client = context.client();
                    client.execute(() -> {
                        if (client.player == null) {
                            return;
                        }
                        client.setScreen(new org.agmas.noellesroles.client.screen.FoolTarotVoteScreen(
                                payload.candidates(), payload.durationSeconds()));
                    });
                });
        ClientTickEvents.END_WORLD_TICK.register((level) -> {
            if (level == null)
                return;

            if (SREClient.gameComponent == null)
                return;
            ClientSmokeAreaManager.tick();
            ClientWallManager.tick();
        });
        ClientPlayNetworking.registerGlobalReceiver(ProblemScreenOpenC2SPacket.ID, (payload, context) -> {
            var client = context.client();
            client.execute(() -> {
                // 强制关闭当前打开的页面（如监控页面），再打开做题页面
                if (client.screen != null && !(client.screen instanceof MathSolverScreen)) {
                    client.screen.onClose();
                }
                client.setScreen(new MathSolverScreen(payload.forced(), payload.maxTrial()));
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(ScanAllTaskPointsPayload.ID, (payload, context) -> {
            Noellesroles.LOGGER.info("Recieved Tasks Points!");
            NoellesrolesClient.taskBlocks.clear();
            var tempArr = payload.taskBlocks();
            TaskBlockOverlayRenderer.RoomDoorPositions.clear();
            for (var set : tempArr.entrySet()) {
                if (set.getValue() == 7) {
                    TaskBlockOverlayRenderer.RoomDoorPositions.add(set.getKey());
                } else {
                    NoellesrolesClient.taskBlocks.put(set.getKey(), set.getValue());
                }
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(EnableTaskHighlightPacket.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                if (payload.enable()) {
                    // 启用任务透视功能
                    if (!NoellesrolesClient.isTaskInstinctEnabled) {
                        NoellesrolesClient.isTaskInstinctEnabled = true;
                        if (client.player != null) {
                            client.player.displayClientMessage(
                                    net.minecraft.network.chat.Component
                                            .translatable("message.tip.taskpoint_instinct_enable")
                                            .withStyle(net.minecraft.ChatFormatting.GREEN),
                                    true);
                        }
                    }
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(BroadcastMessageS2CPacket.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                if (client.player != null) {
                    // if (!isPlayerInAdventureMode(client.player))
                    // return;
                    ShowBroadcastMessage(payload.content());
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(VendingBuyMessageCallBackS2CPacket.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                if (client.player != null) {
                    if (client.screen instanceof VendingMachinesGui vendingMachinesGui) {
                        vendingMachinesGui.addPurchaseMessage(payload.componentKey());
                    }
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(OpenIntroPayload.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                if (client.player != null) {
                    boolean isIntroItem = client.player.getMainHandItem().getItem() == ModItems.LETTER_ITEM
                            || client.player.getMainHandItem()
                                    .has(io.wifi.starrailexpress.index.SREDataComponentTypes.SPONSOR_INTRO);
                    if (isIntroItem && SREClient.gameComponent != null) {
                        SRERole role = SREClient.gameComponent.getRole(client.player);
                        if (role != null) {
                            client.setScreen(new RoleIntroduceScreen(client.player, role));
                        } else {
                            client.setScreen(new RoleIntroduceScreen(client.player));
                        }
                    } else {
                        client.setScreen(new RoleIntroduceScreen(client.player));
                    }
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(io.wifi.starrailexpress.network.MapIntroSyncPayload.ID,
                (payload, context) -> context.client().execute(() -> {
                    var view = io.wifi.starrailexpress.client.gui.screen.mapui.MapIntroClientCache.accept(payload);
                    if (context
                            .client().screen instanceof io.wifi.starrailexpress.client.gui.screen.MapIntroduceScreen screen) {
                        screen.updateFromPacket(view);
                    } else if (context
                            .client().screen instanceof io.wifi.starrailexpress.client.gui.screen.maprotation.MapRotationScreen rotationScreen) {
                        // 地图轮换界面复用同一份地图介绍数据（Fabric 每个包 ID 只允许一个全局接收器）
                        rotationScreen.updateFromPacket(view);
                    } else if (context
                            .client().screen instanceof io.wifi.starrailexpress.client.gui.screen.MapVoteScreen voteScreen) {
                        // 地图投票界面同样复用这份数据：候选 id 先到、DTO 后到，靠这里补出选项
                        voteScreen.updateIntroFromPacket(view);
                    } else if (context.client().screen instanceof io.wifi.starrailexpress.client.gui.screen.MapSelectorScreen selectorScreen) {
                        selectorScreen.updateIntroFromPacket(view);
                    }
                }));
        ClientPlayNetworking.registerGlobalReceiver(io.wifi.starrailexpress.network.MapRotationSyncPayload.ID,
                (payload, context) -> context.client().execute(() -> {
                    if (context
                            .client().screen instanceof io.wifi.starrailexpress.client.gui.screen.maprotation.MapRotationScreen rotationScreen) {
                        rotationScreen.applyRotationSync(payload);
                    }
                }));

        ClientPlayNetworking.registerGlobalReceiver(BreakArmorPayload.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                if (client.player != null && client.level != null) {
                    // 屏幕效果
                    StaminaRenderer.triggerScreenEdgeEffect(Color.ORANGE.getRGB());

                    // 播放护盾破碎声音
                    client.player.displayClientMessage(
                            Component.translatable("message.bartender.armor_broke").withStyle(ChatFormatting.RED),
                            true);
                    client.level.playLocalSound(
                            payload.x(),
                            payload.y(),
                            payload.z(),
                            TMMSounds.ITEM_PSYCHO_ARMOUR,
                            SoundSource.MASTER,
                            1.0F,
                            1.0F,
                            false);
                    // // 处理准星效果
                    // CrosshairAddons.getStateManager().handleBreakPacket(payload.x(), payload.y(),
                    // payload.z());
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(PlayerResetS2CPacket.ID, (payload, context) -> {
            final var client = context.client();
            MirrorReunionSceneManager.INSTANCE.clearHideState();
            client.player.getActiveEffects().clear();
            client.execute(() -> {
                MirrorReunionSceneManager.INSTANCE.abortForTransfer();
                if (client.player != null) {
                    // client.player.sendSystemMessage(Component.translatable("screen.noellesroles.guess_role.reset")
                    // .withColor(Color.ORANGE.getRGB()));
                    GuessRoleScreen.clearData();
                    client.player.containerMenu.setCarried(ItemStack.EMPTY);
                    // 清除窃皮者皮肤映射，确保游戏结束时皮肤能正确还原
                    ClientSkincrawlerState.clearAll();
                    // 清除阿蒙伪装与终幕表现状态
                    org.agmas.noellesroles.client.ClientAmonState.clearAll();
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(BloodConfigS2CPacket.ID, (payload, context) -> {
            bloodMain.enabled = payload.enabled();
            LoggerFactory.getLogger(this.getClass())
                    .info("Blood Particle status: " + (bloodMain.enabled ? "Enabled" : "Disabled"));
        });
        ClientPlayNetworking.registerGlobalReceiver(ClearBloodParticlesS2CPacket.ID, (payload, context) -> {
            context.client().execute(
                    () -> BloodParticle.clearParticlesInRange(payload.x(), payload.y(), payload.z(), payload.range()));
        });
        ClientPlayNetworking.registerGlobalReceiver(NameTagSyncPayload.ID, (payload, context) -> {
            io.wifi.starrailexpress.client.util.ClientSkinCache.displayTags.clear();
            io.wifi.starrailexpress.client.util.ClientSkinCache.displayTags.putAll(payload.nametags());
        });
        ClientPlayNetworking.registerGlobalReceiver(MapStatusBarSyncS2CPacket.ID, (payload, context) -> {
            context.client().execute(() -> org.agmas.noellesroles.client.hud.MapStatusBarClientState
                    .set(payload.barType(), payload.value(), payload.maxValue()));
        });
        ClientPlayNetworking.registerGlobalReceiver(StormStateS2CPacket.ID, (payload, context) ->
                context.client().execute(() -> StormClient.accept(payload)));
        ClientPlayNetworking.registerGlobalReceiver(SnowguaiBlizzardInfoS2CPacket.ID, (payload, context) -> {
            context.client().execute(() -> {
                snowguaiNextBlizzardTicks = payload.nextBlizzardInTicks();
                snowguaiActiveType = payload.activeType();
                snowguaiActiveRemainingTicks = payload.activeRemainingTicks();
                SRE.LOGGER.info("[SnowguaiHUD] Received: type={}, remaining={}tick, nextIn={}tick",
                        snowguaiActiveType, snowguaiActiveRemainingTicks, snowguaiNextBlizzardTicks);
            });
        });
        // 旁观者小游戏掌机面板：收到后打开游戏选择界面
        ClientPlayNetworking.registerGlobalReceiver(OpenGameConsoleS2CPacket.ID, (payload, context) -> {
            context.client().execute(() ->
                    context.client().setScreen(new io.wifi.starrailexpress.client.gui.screen.GameConsoleScreen()));
        });
        ClientPlayNetworking.registerGlobalReceiver(OpenLockGuiS2CPacket.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                if (client.player != null) {
                    if (!isPlayerInAdventureMode(client.player))
                        return;
                    BlockPos pos = payload.pos();
                    int x = pos.getX();
                    int lockLength = payload.lockLength();
                    int y = pos.getY();
                    int z = pos.getZ();
                    UUID entityId = payload.lockId();
                    AABB areas = new AABB(
                            x - 5, y - 5, z - 5,
                            x + 5, y + 5, z + 5);
                    var entities = Minecraft.getInstance().level.getEntities(client.player, areas, (entity) -> {
                        if (entity instanceof LockEntity) {
                            return true;
                        }
                        return false;
                    });
                    Entity lockEntity = null;
                    for (var entity : entities) {
                        if (entity.getUUID().equals(entityId)) {
                            lockEntity = entity;
                        }
                    }
                    if (lockEntity != null && lockEntity instanceof LockEntity lock) {
                        lock.setLength(lockLength);
                        Minecraft.getInstance()
                                .setScreen(new LockGameScreen(pos, lock));
                    }

                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(OpenKeyForgeGuiS2CPacket.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                if (client.player != null) {
                    if (!isPlayerInAdventureMode(client.player))
                        return;
                    client.setScreen(new KeyForgeGameScreen(payload.inspirationPoints()));
                }
            });
        });
        // 注册抽奖网络包处理：接收服务器抽奖结果后播放抽奖动画
        ClientPlayNetworking.registerGlobalReceiver(LootResultS2CPacket.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                if (client.player != null) {
                    if (client.screen instanceof LootInfoScreen screen) {
                        screen.setLotteryChance(screen.getLotteryChance() - 1);
                    }
                    client.setScreen(
                            new LootScreen(payload.poolID(), payload.quality(), payload.ansID(),
                                    payload.newSkin(), client.screen));
                }
            });
        });
        // 注册五连抽网络包处理：接收服务器五连抽结果后播放五连抽动画
        ClientPlayNetworking.registerGlobalReceiver(LootMultiResultS2CPacket.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                if (client.player != null) {
                    if (client.screen instanceof LootInfoScreen screen) {
                        screen.setLotteryChance(screen.getLotteryChance() - payload.results().size());
                    }
                    client.setScreen(
                            new LootMultiScreen(payload.poolID(), payload.results(), Minecraft.getInstance().screen));
                }
            });
        });
        // 鹈鹕肚内炸弹倒计时：服务端每秒刷新，客户端按时间戳自衰减显示（丢包也能自行消失）
        ClientPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.packet.PelicanBombCountdownS2CPacket.ID,
                (payload, context) -> {
                    PELICAN_BOMB_COUNTDOWN = payload.secondsLeft();
                    PELICAN_BOMB_COUNTDOWN_AT = System.currentTimeMillis();
                });
        // 注册抽奖失败通知包处理：抽数不足时在抽奖页弹出提示
        ClientPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.Loot.LootFailNoticeS2CPacket.ID,
                (payload, context) -> {
                    final var client = context.client();
                    client.execute(() -> {
                        String msg = payload.reasonCode() == 0 ? "未达成抽数条件" : "抽奖失败";
                        if (client.screen instanceof LootInfoScreen screen)
                            screen.showLootPopup(msg);
                        else if (client.player != null)
                            client.player.displayClientMessage(Component.literal(msg), true);
                    });
                });
        // 检查卡池信息是否缺失，如果不缺失则打开卡池界面，否则请求
        ClientPlayNetworking.registerGlobalReceiver(LootPoolsInfoCheckS2CPacket.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                List<Integer> requestPoolIDs = new ArrayList<>();
                for (Integer poolID : payload.poolIDs()) {
                    if (LotteryManager.getInstance().getLotteryPool(poolID) == null)
                        requestPoolIDs.add(poolID);
                }
                if (requestPoolIDs.isEmpty() && client.player != null)
                    LootScreenUtils.openLootInfoScreen(client);
                else {
                    // 缺失卡池信息，向服务器请求缺失的卡池信息
                    ClientPlayNetworking.send(new LootPoolsInfoRequestC2SPacket(requestPoolIDs));
                }
            });
        });
        // 注册抽奖界面网络包处理：接收并保存服务器卡池信息并显示界面
        ClientPlayNetworking.registerGlobalReceiver(LootPoolsInfoS2CPacket.ID, (payload, context) -> {
            for (LotteryManager.LotteryPool lotteryPool : payload.pools()) {
                if (LotteryManager.getInstance().getLotteryPool(lotteryPool.getPoolID()) == null)
                    LotteryManager.getInstance().addLotteryPool(lotteryPool);
                else
                    LotteryManager.getInstance().setLotteryPoolByID(lotteryPool.getPoolID(), lotteryPool);
            }
            // 将卡池按 id大小排序
            LotteryManager.getInstance().sortPools();
            final var client = context.client();
            client.execute(() -> {
                if (client.player != null)
                    LootScreenUtils.openLootInfoScreen(client);
            });
        });

        // 处理服务器抽奖数据更新包
        ClientPlayNetworking.registerGlobalReceiver(LootDataRefreshS2CPacket.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                LootClientDataCache.update(payload.coinNumber(), payload.lootChance(), payload.pityCount());
                Minecraft minecraft = Minecraft.getInstance();
                if (minecraft.screen instanceof LootInfoScreen screen) {
                    screen.setCoinNumber(payload.coinNumber());
                    screen.setLotteryChance(payload.lootChance());
                    screen.setPityCount(payload.pityCount());
                }
            });
        });

        OnRoundStartWelcomeTimmer.EVENT.register((player, timer) -> {
            if (timer == 1) {
                if (SREClientConfig.HANDLER.instance().welcome_voice) {
                    player.level().playLocalSound(player, NRSounds.HARPY_WELCOME, SoundSource.AMBIENT, 1f, 1f);
                }
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(OpenVendingMachinesScreenS2CPacket.ID, (payload, context) -> {
            context.client().execute(() -> {
                BlockEntity blockEntity = context.client().level.getBlockEntity(payload.blockPos());
                if (blockEntity instanceof VendingMachinesBlockEntity vendingMachinesBlockEntity) {
                    context.client().setScreen(new VendingMachinesGui(vendingMachinesBlockEntity.getShops())
                            .setBlockPos(payload.blockPos()));
                }
            });

        });

        ClientPlayNetworking.registerGlobalReceiver(OpenSupplyCrateScreenS2CPacket.ID, (payload, context) -> {
            context.client().execute(() -> {
                BlockEntity blockEntity = context.client().level.getBlockEntity(payload.blockPos());
                if (blockEntity instanceof SupplyCrateBlockEntity crate) {
                    context.client().setScreen(new SupplyCrateGui(payload.blockPos(), crate));
                }
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(OpenLotteryMachineScreenS2CPacket.ID, (payload, context) -> {
            context.client().execute(() -> {
                BlockEntity blockEntity = context.client().level.getBlockEntity(payload.blockPos());
                if (blockEntity instanceof LotteryMachineBlockEntity lotteryMachineBlockEntity) {
                    context.client().setScreen(new LotteryMachineGui(payload.blockPos(),
                            lotteryMachineBlockEntity.getShops(),
                            lotteryMachineBlockEntity.getDrawCost(),
                            lotteryMachineBlockEntity.getDrawCurrency()));
                }
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(LotteryMachineResultS2CPacket.ID, (payload, context) -> {
            context.client().execute(() -> {
                if (context.client().screen instanceof LotteryMachineGui lotteryMachineGui) {
                    lotteryMachineGui.handleResult(payload);
                }
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(ToggleInsaneSkillC2SPacket.ID, (payload, context) -> {
            if (payload.toggle()) {
                Minecraft.getInstance().options.setCameraType(CameraType.THIRD_PERSON_BACK);
            } else {
                var abstractClientPlayer = Minecraft.getInstance().player;
                var clientLevel = Minecraft.getInstance().level;
                Minecraft.getInstance().options.setCameraType(CameraType.FIRST_PERSON);
                if (isPlayerBodyEntity.getOrDefault(abstractClientPlayer.getUUID(), false)) {
                    // if (abstractClientPlayer == Minecraft.getInstance().player) {
                    // Minecraft.getInstance().options.setCameraType(CameraType.FIRST_PERSON);
                    // }
                    isPlayerBodyEntity.put(abstractClientPlayer.getUUID(), false);
                    if (playerBodyEntities.containsKey(abstractClientPlayer.getUUID())) {
                        clientLevel.removeEntity(playerBodyEntities.get(abstractClientPlayer.getUUID()).getId(),
                                Entity.RemovalReason.DISCARDED);
                        playerBodyEntities.remove(abstractClientPlayer.getUUID());

                    }
                }
            }

        });
        ClientPlayNetworking.registerGlobalReceiver(CanMoveInTimeStopS2CPacket.ID, (payload, context) -> {
            clientPositions.clear();
            LocalPlayer player = context.player();
            Level level = player.level();
            TimeStopEffect.freezeStatedTime = SREGameTimeComponent.KEY.get(level).time;
            TimeStopEffect.freezeMaxTime = payload.times();
            lastTimeStopRenderPlayer.clear();
            ClientLevel clientLevel = Minecraft.getInstance().level;
            if (clientLevel != null) {
                clientLevel.players().forEach(p -> {
                    RemotePlayer value = new RemotePlayer(clientLevel, p.getGameProfile());
                    value.setPos(p.position());
                    value.setYRot(p.getYRot());
                    value.setXRot(p.getXRot());
                    value.setYBodyRot(p.yBodyRot);
                    value.setYHeadRot(p.getYHeadRot());

                    value.setItemInHand(InteractionHand.MAIN_HAND, p.getItemInHand(InteractionHand.MAIN_HAND));
                    value.setPose(p.getPose());

                    lastTimeStopRenderPlayer.put(p.getUUID(), value);
                    clientPositions.put(p.getUUID(), p.position());
                });
            }
            player.stopUsingItem();
            TimeStopEffect.effectStatedTime = payload.times();

            TimeStopEffect.clientCanMovePlayers.clear();
            TimeStopEffect.clientCanMovePlayers.addAll(payload.uuids());
        });

        // 注册打开物品展示 ui网络包处理
        ClientPlayNetworking.registerGlobalReceiver(DisplayItemS2CPacket.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                if (client.player != null && !payload.itemStack().isEmpty()) {
                    client.setScreen(new DisplayItemScreen(payload.itemStack()));
                }
            });
        });

        // 注册赌徒 1% 奇迹特效包：服务端发包，客户端本地渲染音效和粒子
        ClientPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.packet.GamblerMiracleS2CPacket.ID, (payload, context) -> {
                    final var client = context.client();
                    client.execute(() -> {
                        net.minecraft.client.multiplayer.ClientLevel level = client.level;
                        net.minecraft.client.player.LocalPlayer player = client.player;
                        if (level == null || player == null)
                            return;

                        net.minecraft.world.phys.Vec3 pos = payload.victimPos();
                        net.minecraft.util.RandomSource rng = level.getRandom();

                        // 1. 音效（客户端本地播放，不再由服务端逐个发包）
                        level.playLocalSound(pos.x(), pos.y(), pos.z(),
                                net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(),
                                SoundSource.PLAYERS, 2.0F, 1.4F, false);
                        level.playLocalSound(pos.x(), pos.y(), pos.z(),
                                net.minecraft.sounds.SoundEvents.ENDER_DRAGON_DEATH,
                                SoundSource.PLAYERS, 1.5F, 0.8F, false);
                        level.playLocalSound(pos.x(), pos.y(), pos.z(),
                                net.minecraft.sounds.SoundEvents.WITHER_DEATH,
                                SoundSource.PLAYERS, 1.5F, 0.9F, false);
                        level.playLocalSound(pos.x(), pos.y(), pos.z(),
                                net.minecraft.sounds.SoundEvents.WITHER_SPAWN,
                                SoundSource.PLAYERS, 1.5F, 0.7F, false);
                        level.playLocalSound(pos.x(), pos.y(), pos.z(),
                                org.agmas.noellesroles.init.NRSounds.GAMBER_DEATH,
                                SoundSource.PLAYERS, 1.0F, 0.5F, false);

                        // 2. 大规模粒子爆发 - 多种粒子混合
                        for (int i = 0; i < 100; i++) {
                            double ox = (rng.nextDouble() - 0.5) * 20;
                            double oy = rng.nextDouble() * 15;
                            double oz = (rng.nextDouble() - 0.5) * 20;
                            level.addParticle(net.minecraft.core.particles.ParticleTypes.FLAME,
                                    pos.x() + ox, pos.y() + oy, pos.z() + oz, 0.1, 0.1, 0.05);
                            level.addParticle(net.minecraft.core.particles.ParticleTypes.SOUL_FIRE_FLAME,
                                    pos.x() + ox, pos.y() + oy, pos.z() + oz, 0.1, 0.1, 0.05);
                            level.addParticle(net.minecraft.core.particles.ParticleTypes.END_ROD,
                                    pos.x() + ox, pos.y() + oy, pos.z() + oz, 0.05, 0.05, 0.03);
                            if (i % 3 == 0) {
                                level.addParticle(net.minecraft.core.particles.ParticleTypes.DRAGON_BREATH,
                                        pos.x() + ox, pos.y() + oy, pos.z() + oz, 0.05, 0.05, 0.02);
                            }
                            if (i % 2 == 0) {
                                level.addParticle(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE,
                                        pos.x() + ox, pos.y() + oy, pos.z() + oz, 0.1, 0.1, 0.08);
                            }
                            if (i % 4 == 0) {
                                level.addParticle(net.minecraft.core.particles.ParticleTypes.LAVA,
                                        pos.x() + ox, pos.y() + oy, pos.z() + oz, 0.05, 0.05, 0.03);
                            }
                            if (i % 5 == 0) {
                                level.addParticle(net.minecraft.core.particles.ParticleTypes.SOUL,
                                        pos.x() + ox, pos.y() + oy, pos.z() + oz, 0.05, 0.05, 0.02);
                            }
                            if (i % 6 == 0) {
                                level.addParticle(net.minecraft.core.particles.ParticleTypes.PORTAL,
                                        pos.x() + ox, pos.y() + oy, pos.z() + oz, 0.05, 0.05, 0.01);
                            }
                        }

                        // 3. 冲击波环状扩散效果（多层）
                        for (int ring = 0; ring < 5; ring++) {
                            double radius = 3.0 + ring * 3;
                            int count = 40 + ring * 15;
                            for (int i = 0; i < count; i++) {
                                double angle = (2 * Math.PI * i) / count;
                                double px = pos.x() + Math.cos(angle) * radius;
                                double pz = pos.z() + Math.sin(angle) * radius;
                                level.addParticle(net.minecraft.core.particles.ParticleTypes.CLOUD,
                                        px, pos.y() + 0.5, pz, 0, 0.05, 0);
                                level.addParticle(net.minecraft.core.particles.ParticleTypes.SWEEP_ATTACK,
                                        px, pos.y() + 0.3, pz, 0, 0, 0);
                                level.addParticle(net.minecraft.core.particles.ParticleTypes.EXPLOSION_EMITTER,
                                        px, pos.y() + 0.1, pz, 0, 0, 0);
                            }
                        }

                        // 4. 彩色光尘螺旋上升效果
                        for (int i = 0; i < 100; i++) {
                            double angle = (i / 100.0) * Math.PI * 8;
                            double height = (i / 100.0) * 15;
                            double r = 0.5 + (i / 100.0) * 5;
                            double px = pos.x() + Math.cos(angle) * r;
                            double pz = pos.z() + Math.sin(angle) * r;
                            level.addParticle(net.minecraft.core.particles.ParticleTypes.GLOW_SQUID_INK,
                                    px, pos.y() + height, pz, 0.05, 0.05, 0.01);
                            level.addParticle(net.minecraft.core.particles.ParticleTypes.ENCHANT,
                                    px, pos.y() + height, pz, 0.05, 0.05, 0.01);
                            level.addParticle(net.minecraft.core.particles.ParticleTypes.ENCHANTED_HIT,
                                    px, pos.y() + height, pz, 0.03, 0.03, 0.005);
                        }

                        // 5. 地面震动效果（方块粒子）
                        for (int dx = -3; dx <= 3; dx++) {
                            for (int dz = -3; dz <= 3; dz++) {
                                if (Math.abs(dx) + Math.abs(dz) <= 4) {
                                    net.minecraft.core.BlockPos bp = net.minecraft.core.BlockPos.containing(
                                            pos.x() + dx, pos.y() - 1, pos.z() + dz);
                                    net.minecraft.world.level.block.state.BlockState bs = level.getBlockState(bp);
                                    level.addParticle(
                                            new net.minecraft.core.particles.BlockParticleOption(
                                                    net.minecraft.core.particles.ParticleTypes.BLOCK, bs),
                                            pos.x() + dx + 0.5, pos.y() - 0.5, pos.z() + dz + 0.5,
                                            0.1, 0.05, 0.1);
                                }
                            }
                        }

                        // 6. 向上喷射流
                        for (int i = 0; i < 50; i++) {
                            double angle = (i / 50.0) * Math.PI * 2;
                            double r = 1.0 + (i / 50.0) * 2;
                            double px = pos.x() + Math.cos(angle) * r;
                            double pz = pos.z() + Math.sin(angle) * r;
                            for (int h = 0; h < 10; h++) {
                                level.addParticle(net.minecraft.core.particles.ParticleTypes.CAMPFIRE_COSY_SMOKE,
                                        px, pos.y() + h * 0.8, pz, 0.05, 0.05, 0.01);
                            }
                        }
                    });
                });

        // 船长·舱门调度：收到可选房间门列表后打开选门界面（关闭界面即回传取消）
        ClientPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.packet.ConductorDoorListS2CPacket.ID, (payload, context) -> {
                    var client = context.client();
                    client.execute(() -> client
                            .setScreen(new org.agmas.noellesroles.client.screen.ConductorDoorSelectScreen(payload.doors())));
                });

        AgentListenStepHandler.registerEvents();
        InvisbleHandItem.register();
        // 幻灵附身期间：屏蔽聊天栏，不接收其他玩家发送的聊天消息（发送已由 CHAT_BAN 拦截）
        ClientReceiveMessageEvents.ALLOW_CHAT.register(
                (message, signedMessage, sender, params, receptionTime) -> !HuanlingClient.isPossessing());
        ClientPlayConnectionEvents.JOIN.register((a, b, c) -> {
            // 加入游戏清空信息
            currentBroadcastMessage.clear();
            ClientVoteCache.clear();
        });

        // DISCONNECT 可能在 Netty IO 线程触发，切回主线程清理渲染/界面共用状态
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            // 加入游戏清空信息
            currentBroadcastMessage.clear();
            ClientVoteCache.clear();
            RoleManageConfigUI.RoleEnableStatus.clear();
            RoleManageConfigUI.ModifierEnableStatus.clear();
            ClientRoleRosterCache.clear();
            io.wifi.starrailexpress.client.data.ClientRoleRateUpCache.clear();
            // 厨师：断线时清掉客户端残留的盘子
            ClientChefTrayManager.clearAll();
            LotteryManager.clearPoolsIfInitialized();
        }));
        //
        ClientTickEvents.END_WORLD_TICK.register((client) -> {
            ClientVoteCache.clientTick();

            if (SREClient.gameComponent == null)
                return;
            if (!hasInitStatusBar) {
                hasInitStatusBar = true;
                StatusInit.statusBars.put("AmonFinale", new StatusInit.StatusBar("AmonFinale",
                        Component.translatable("hud.noellesroles.amon.finale_bar").getString(),
                        () -> org.agmas.noellesroles.client.ClientAmonState.finaleProgress()));
                StatusInit.statusBars.put("Time_Stop", new StatusInit.StatusBar("Time_Stop",
                        Component.translatable("mob_effect.noellesroles.time_stop").getString(), () -> {
                            LocalPlayer player = Minecraft.getInstance().player;
                            if (player != null) {
                                if (player.getEffect(ModEffects.TIME_STOP) != null) {
                                    return 1f
                                            - (player.getEffect(ModEffects.TIME_STOP).getDuration()
                                                    / (float) TimeStopEffect.freezeMaxTime);

                                }
                            }
                            return 1f;
                        }));
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || SREClient.gameComponent == null)
                return;
            if (client.level != null) {
                client.level.players().forEach(
                        player -> {
                            if (client.player.hasEffect((ModEffects.TIME_STOP))) {
                                if (clientPositions.containsKey(player.getUUID())
                                        && !TimeStopEffect.clientCanMovePlayers.contains(player.getUUID())) {
                                    player.setPos(clientPositions.get(player.getUUID()));
                                }
                            }
                        });
            }
            // 移植自 StarRailExpress：检测「上一次有 → 这一次没有」时清除时停缓存。
            // 这些缓存是 static 字段，在单人游戏里与客户端同处一个 JVM，跨「退出存档 / 重进」不会自动清空。
            // 若不清，重进世界后 GameTimeFreezeMixin（把客户端时间钉在 freezeStatedTime）与
            // TimeStopShader（按 freezeMaxTime 算进度）仍按时停状态工作 —— 表现为画面一直挂着时停、
            // 操作被封锁，必须重启整个客户端才能恢复。
            boolean currentHasTimeStop = client.player.hasEffect(ModEffects.TIME_STOP);
            if (hasTimeStop.get() && !currentHasTimeStop) {
                clearTimeStopCache();
            }
            hasTimeStop.set(currentHasTimeStop);
        });
        // 操纵师附身：相机绑定到目标 + 远程驱动目标移动
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.level == null)
                return;
            org.agmas.noellesroles.game.roles.killer.manipulator.ManipulatorPlayerComponent manipulatorComp =
                    org.agmas.noellesroles.game.roles.killer.manipulator.ManipulatorPlayerComponent.KEY.get(client.player);
            if (manipulatorComp.isControlling && manipulatorComp.target != null) {
                net.minecraft.world.entity.player.Player target = client.level.getPlayerByUUID(manipulatorComp.target);
                if (target != null) {
                    if (client.getCameraEntity() != target) {
                        client.setCameraEntity(target);
                        manipulatorCameraBound = true;
                    }
                    // 读取移动键（已经过 ModEffects 按键拦截）→ 发送驱动包
                    int bits = 0;
                    if (client.options.keyUp.isDown())
                        bits |= org.agmas.noellesroles.packet.ManipulatorControlInputC2SPacket.BIT_FORWARD;
                    if (client.options.keyDown.isDown())
                        bits |= org.agmas.noellesroles.packet.ManipulatorControlInputC2SPacket.BIT_BACK;
                    if (client.options.keyLeft.isDown())
                        bits |= org.agmas.noellesroles.packet.ManipulatorControlInputC2SPacket.BIT_LEFT;
                    if (client.options.keyRight.isDown())
                        bits |= org.agmas.noellesroles.packet.ManipulatorControlInputC2SPacket.BIT_RIGHT;
                    if (client.options.keyJump.isDown())
                        bits |= org.agmas.noellesroles.packet.ManipulatorControlInputC2SPacket.BIT_JUMP;
                    if (client.options.keySprint.isDown())
                        bits |= org.agmas.noellesroles.packet.ManipulatorControlInputC2SPacket.BIT_SPRINT;
                    if (client.options.keyUse.isDown())
                        bits |= org.agmas.noellesroles.packet.ManipulatorControlInputC2SPacket.BIT_USE;
                    ClientPlayNetworking.send(new org.agmas.noellesroles.packet.ManipulatorControlInputC2SPacket(
                            bits, client.player.getYRot(), client.player.getXRot(), false));
                }
            } else if (manipulatorCameraBound) {
                // 操控结束：解除相机绑定
                if (client.getCameraEntity() != client.player) {
                    client.setCameraEntity(client.player);
                }
                manipulatorCameraBound = false;
            }
        });

        // 荡索者·钩爪：拉取期间每 tick 上报移动/跳跃/潜行输入
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.level == null)
                return;
            org.agmas.noellesroles.role_data.killer.ReconBotRoleData data =
                    org.agmas.noellesroles.role_data.killer.ReconBotRoleData.of(client.player);
            if (data == null || !data.isGrapplingClient())
                return;
            int bits = 0;
            if (client.options.keyUp.isDown())
                bits |= org.agmas.noellesroles.packet.ReconBotGrappleInputC2SPacket.BIT_FORWARD;
            if (client.options.keyDown.isDown())
                bits |= org.agmas.noellesroles.packet.ReconBotGrappleInputC2SPacket.BIT_BACK;
            if (client.options.keyLeft.isDown())
                bits |= org.agmas.noellesroles.packet.ReconBotGrappleInputC2SPacket.BIT_LEFT;
            if (client.options.keyRight.isDown())
                bits |= org.agmas.noellesroles.packet.ReconBotGrappleInputC2SPacket.BIT_RIGHT;
            if (client.options.keyJump.isDown())
                bits |= org.agmas.noellesroles.packet.ReconBotGrappleInputC2SPacket.BIT_JUMP;
            if (client.options.keyShift.isDown())
                bits |= org.agmas.noellesroles.packet.ReconBotGrappleInputC2SPacket.BIT_SNEAK;
            ClientPlayNetworking.send(new org.agmas.noellesroles.packet.ReconBotGrappleInputC2SPacket(bits));
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (taskInstinctBind.consumeClick()) {
                isTaskInstinctEnabled = !isTaskInstinctEnabled;
                if (isTaskInstinctEnabled) {
                    client.player.displayClientMessage(Component.translatable("message.tip.taskpoint_instinct_enable")
                            .withStyle(ChatFormatting.GREEN), true);
                } else {
                    client.player.displayClientMessage(Component.translatable("message.tip.taskpoint_instinct_disable")
                            .withStyle(ChatFormatting.RED), true);
                }
            }
            if (showHelpDisplay.consumeClick()) {
                isShowHelpDisplay = !isShowHelpDisplay;
                if (isShowHelpDisplay) {
                    client.player.displayClientMessage(Component.translatable("message.tip.show_help_display_enable")
                            .withStyle(ChatFormatting.GREEN), true);
                } else {
                    client.player.displayClientMessage(Component.translatable("message.tip.show_help_display_disable")
                            .withStyle(ChatFormatting.RED), true);
                }
            }
            if (client == null || client.player == null)
                return;

            // jeb_ modifier: refresh only jeb_ players' skin targets every 5 seconds.
            jebShuffleTime++;
            if (jebShuffleTime >= JEB_SHUFFLE_INTERVAL_TICKS || JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.isEmpty()) {
                jebShuffleTime = 0;
                refreshJebShuffledCache(client.player);
            }

            if (roleGuessNoteClientBind.consumeClick()) {
                client.execute(() -> {
                    client.setScreen(new GuessRoleScreen());
                });
            }
            if (roleIntroClientBind.consumeClick()) {
                client.execute(() -> {
                    client.setScreen(new RoleIntroduceScreen(client.player));
                });
            }
            if (mapIntroClientBind.consumeClick()) {
                client.execute(() -> {
                    io.wifi.starrailexpress.client.gui.screen.MapIntroduceScreen screen = new io.wifi.starrailexpress.client.gui.screen.MapIntroduceScreen(
                            (Screen) null);
                    client.setScreen(screen);
                    ClientPlayNetworking.send(new io.wifi.starrailexpress.network.MapIntroRequestPayload());
                });
            }
            boolean abilityPressed = abilityBind.consumeClick();
            if (nextAbilityBind.consumeClick()) {
                ClientAbilityHandler.selectNextSkill(client);
            }

            ClientAbilityHandler.tickContinuousInput(client);
            if (client.player.isCreative()) {
                if (foolPrayerBind.consumeClick()) {
                    ClientPlayNetworking
                            .send(new org.agmas.noellesroles.game.roles.innocence.fool.FoolPrayerC2SPacket());
                }
                if (abilityPressed) {
                    // Deleted:ClientAbilityHandler.handler(client);
                    if (SREClient.gameComponent.isRole(client.player, ModRoles.ATTENDANT)) {
                        ClientPlayNetworking.send(new AbilityC2SPacket());
                    }
                }
                return;
            }

            boolean inTarotAssembly = client.player.hasEffect(ModEffects.TAROT_ASSEMBLY);
            // if (client.screen instanceof
            // org.agmas.noellesroles.client.screen.FoolTarotVoteScreen
            // && (!foolComponent.inMeeting || !foolComponent.voteInProgress)) {
            // client.setScreen(null);
            // }

            if (foolPrayerBind.consumeClick()) {
                ClientPlayNetworking.send(new org.agmas.noellesroles.game.roles.innocence.fool.FoolPrayerC2SPacket());
            }

            if (abilityPressed) {
                ClientAbilityHandler.handler(client);
            }

            if (inTarotAssembly) {
                if (client.options.keyUse.consumeClick()) {
                    ClientPlayNetworking
                            .send(new org.agmas.noellesroles.game.roles.innocence.fool.FoolLeaveMeetingC2SPacket());
                }

                boolean pauseOpen = client.screen instanceof net.minecraft.client.gui.screens.PauseScreen;
                if (pauseOpen && !foolMeetingPauseHandled) {
                    if (SREClient.gameComponent.isRole(client.player, ModRoles.THE_FOOL)) {
                        foolMeetingPauseHandled = true;
                    } else {
                        ClientPlayNetworking
                                .send(new org.agmas.noellesroles.game.roles.innocence.fool.FoolLeaveMeetingC2SPacket());
                        client.setScreen(null);
                    }
                }
                if (!pauseOpen) {
                    foolMeetingPauseHandled = false;
                }
            } else {
                foolMeetingPauseHandled = false;
            }

            if (!isPlayerInAdventureMode(client.player))
                return;
            insanityTime++;
            if (insanityTime >= 20 * 6) {
                insanityTime = 0;
                List<UUID> keys = new ArrayList<UUID>(ClientSkinCache.PLAYER_ENTRIES_CACHE.keySet());
                List<UUID> originalkeys = new ArrayList<UUID>(ClientSkinCache.PLAYER_ENTRIES_CACHE.keySet());
                Collections.shuffle(keys);
                int i = 0;
                for (UUID o : originalkeys) {
                    SHUFFLED_PLAYER_ENTRIES_CACHE.put(o, keys.get(i));
                    i++;
                }
            }

            handleStalkerContinuousInput(client);

        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.level == null || SREClient.gameComponent == null) {
                MonokumaSceneManager.INSTANCE.forceRestore();
                return;
            }

            boolean monokumaActive = client.player.hasEffect(ModEffects.MONOKUMA_FRENZY);
            if (monokumaActive && !MonokumaSceneManager.INSTANCE.isActive()) {
                MonokumaSceneManager.INSTANCE.activate();
            } else if (!monokumaActive && MonokumaSceneManager.INSTANCE.isActive()) {
                MonokumaSceneManager.INSTANCE.deactivate();
            }

            MonokumaSceneManager.INSTANCE.tick();
        });

        ItemTooltipCallback.EVENT.register(((itemStack, tooltipContext, tooltipType, list) -> {
            if (itemStack.is(ModItems.CORRUPT_BADGE) && Minecraft.getInstance().player != null)
                org.agmas.noellesroles.content.item.CorruptBadgeItem.appendPrice(Minecraft.getInstance().player, list);
            tooltipHelper(TMMItems.DEFENSE_VIAL, itemStack, list);
            tooltipHelper(ModItems.DELUSION_VIAL, itemStack, list);
            tooltipHelper(ModItems.ONCE_REVOLVER, itemStack, list);
            tooltipHelper(FunnyItems.PROBLEM_SET, itemStack, list);
            tooltipHelper(FunnyItems.SHISIYE, itemStack, list);
            tooltipHelper(FunnyItems.BOWEN_BADGE, itemStack, list);
            tooltipHelper(ModItems.SIGNATURE_PAPER, itemStack, list);
            tooltipHelper(ModItems.REINFORCEMENT, itemStack, list);
            tooltipHelper(ModItems.SCREWDRIVER, itemStack, list);
            tooltipHelper(ModItems.LIFE_AND_DEATH_SHAPE, itemStack, list);
            tooltipHelper(ModItems.SIGNED_PAPER, itemStack, list);
            tooltipHelper(ModItems.MERCENARY_CONTRACT, itemStack, list);
            tooltipHelper(ModItems.THROWING_KNIFE, itemStack, list);
            tooltipHelper(ModItems.THROWING_AXE, itemStack, list);
        }));
        // registerKeyBindings();

        // 2. 注册客户端事件
        registerClientEvents();

        // 3. 注册物品提示（如果有自定义物品）
        // registerItemTooltips();

        // 4. 设置物品回调
        setupItemCallbacks();

        // 注册炸弹可见性属性
        net.minecraft.client.renderer.item.ItemProperties.register(ModItems.BOMB, Noellesroles.id("visible"),
                (stack, world, entity, seed) -> {
                    // 如果持有者是炸弹客，始终可见
                    if (entity instanceof Player player) {
                        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
                        if (gameWorldComponent.isRole(player, ModRoles.BOMBER)) {
                            return 1.0F;
                        }
                    }

                    @SuppressWarnings("unused")
                    net.minecraft.world.item.component.CustomData customData = stack.getOrDefault(
                            net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                            net.minecraft.world.item.component.CustomData.EMPTY);
                    // 非炸弹客始终不可见
                    return 0.0F;
                });
        org.agmas.noellesroles.game.roles.neutral.panda.PandaClientHandle.register();
        net.minecraft.client.renderer.item.ItemProperties.register(ModItems.YINYANG_SWORD, Noellesroles.id("charging"),
                (stack, world, entity, seed) -> {
                    if (!(entity instanceof Player player)) {
                        return 0.0F;
                    }
                    var component = RoleData.getNullable(MonokumaRoleData.class, player);
                    if (component == null) {
                        return 0.0F;
                    }
                    return component.aoeChargeTimer > 0 ? 1.0F : 0.0F;
                });
        net.minecraft.client.renderer.item.ItemProperties.register(ModItems.YINYANG_SWORD, Noellesroles.id("charge"),
                (stack, world, entity, seed) -> {
                    if (!(entity instanceof Player player)) {
                        return 0.0F;
                    }
                    var component = RoleData.getNullable(MonokumaRoleData.class, player);
                    if (component == null || component.aoeChargeTimer <= 0) {
                        return 0.0F;
                    }
                    return 1.0F - ((float) component.aoeChargeTimer
                            / org.agmas.noellesroles.game.roles.neutral.monokuma.YinYangSwordItem.CHARGE_TIME);
                });
        net.minecraft.client.renderer.item.ItemProperties.register(ModItems.YINYANG_SWORD, Noellesroles.id("dash"),
                (stack, world, entity, seed) -> {
                    if (!(entity instanceof Player player)) {
                        return 0.0F;
                    }
                    var component = RoleData.getNullable(MonokumaRoleData.class, player);
                    if (component == null || component.dashAnimTimer <= 0) {
                        return 0.0F;
                    }
                    return 1.0F;
                });
        // XM-20 狙击枪动态模型属性：雪原猎手狙击姿态展开脚架 + 雷达技能期间枪载雷达贴图旋转
        net.minecraft.client.renderer.item.ItemProperties.register(
                io.wifi.starrailexpress.index.TMMItems.XM_20,
                io.wifi.starrailexpress.SRE.id("bipod_open"),
                (stack, world, entity, seed) -> (entity instanceof Player player
                        && SnowHunterCamouflageManager.isInSniperStance(player)) ? 1.0F : 0.0F);
        net.minecraft.client.renderer.item.ItemProperties.register(
                io.wifi.starrailexpress.index.TMMItems.XM_20,
                io.wifi.starrailexpress.SRE.id("radar_active"),
                (stack, world, entity, seed) -> (entity instanceof Player player
                        && SnowHunterCamouflageManager.isRadarActive(player)) ? 1.0F : 0.0F);
        // 当前游戏模式
        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (SREClient.gameComponent != null && minecraft != null && minecraft.player != null) {
                if (SREClient.gameComponent.isRunning() && SREClient.gameComponent.gameMode != null) {

                    return new MutableComponentResult(
                            Component
                                    .translatable("message.tip.game_mode", SREClient.gameComponent.gameMode.getName())
                                    .withStyle(ChatFormatting.WHITE));
                }
            }
            return null;
        });
        // 当前死亡惩罚
        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (SREClient.gameComponent != null && minecraft != null && minecraft.player != null) {
                if (SREClient.gameComponent.isRunning()) {
                    if (minecraft.player.isSpectator()) {
                        DeathPenaltyComponent dpcca = DeathPenaltyComponent.KEY.get(minecraft.player);
                        if (dpcca.hasPenalty()) {
                            if (dpcca.penaltyExpiry > 0) {
                                return new MutableComponentResult(
                                        Component
                                                .translatable("message.tip.death_penalty_with_timeout",
                                                        (dpcca.penaltyExpiry - minecraft.level.getGameTime()) / 20)
                                                .withStyle(ChatFormatting.YELLOW));
                            } else {
                                return new MutableComponentResult(
                                        Component
                                                .translatable("message.tip.death_penalty_inf")
                                                .withStyle(ChatFormatting.YELLOW));
                            }

                        }
                    }

                }
            }
            return null;
        });
        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (SREClient.gameComponent != null && minecraft != null && minecraft.player != null) {
                if (SREClient.gameComponent.isRunning()) {
                    if (GameUtils.isPlayerAliveAndSurvival(minecraft.player)) {
                        if (!SREClient.gameComponent.isSkillAvailable) {
                            //
                            return new MutableComponentResult(
                                    Component
                                            .translatable("message.tip.skill_disabled")
                                            .withStyle(ChatFormatting.RED));
                        }
                    }

                }
            }
            return null;
        });
        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (SREClient.gameComponent != null && !taskBlocks.isEmpty()) {
                if (SREClient.gameComponent.isRunning()) {
                    boolean canDisplay = false;
                    if (SREClient.isPlayerAliveAndInSurvival()) {
                        var playerMood = SREPlayerMoodComponent.KEY.get(Minecraft.getInstance().player);
                        if (playerMood != null) {
                            canDisplay = !playerMood.getTasks().isEmpty();
                        }
                    } else {
                        canDisplay = true;
                    }
                    if (canDisplay) {
                        return new MutableComponentResult(
                                Component
                                        .translatable("message.tip.for_taskpoint",
                                                Component.keybind("key.noellesroles.taskinstinct"))
                                        .withStyle(ChatFormatting.WHITE));
                    }
                    // is_taskpoint_able
                }
            }
            return null;
        });
        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (SREClient.gameComponent != null) {
                if (SREClient.gameComponent.isRunning()) {
                    var role = SREClient.gameComponent.getRole(minecraft.player);
                    if (role != null) {
                        if (role.canUseKiller()) {
                            return new MutableComponentResult(
                                    Component
                                            .translatable("message.tip.for_killer",
                                                    Component.keybind("key." + SRE.MOD_ID + ".instinct"))
                                            .withStyle(ChatFormatting.WHITE));
                        } else if (GameUtils.isPlayerEliminated(minecraft.player)) {
                            return new MutableComponentResult(
                                    Component
                                            .translatable("message.tip.for_killer",
                                                    Component.keybind("key." + SRE.MOD_ID + ".instinct"))
                                            .withStyle(ChatFormatting.WHITE));
                        }
                    }
                }
            }
            return null;
        });
        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (SREClient.gameComponent != null) {
                if (SREClient.gameComponent.isRunning()) {

                    return new MutableComponentResult(
                            Component
                                    .translatable("message.tip.voice_setting",
                                            Component.keybind("key.voice_chat"))
                                    .withStyle(ChatFormatting.WHITE));
                }
            }

            return null;
        });
        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (SREClient.gameComponent != null) {
                if (SREClient.gameComponent.isRunning()) {
                    if (minecraft.player != null && minecraft.player.hasEffect(ModEffects.SKILL_BANED)) {

                        return new MutableComponentResult(
                                Component
                                        .translatable("message.tip.cant_use_skill")
                                        .withStyle(ChatFormatting.RED));
                    }
                }
            }

            return null;
        });

        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (SREClient.gameComponent != null && !taskBlocks.isEmpty()) {
                if (SREClient.gameComponent.isRunning()) {
                    boolean canDisplay = false;
                    canDisplay = NoellesrolesClient.isTaskInstinctEnabled;
                    if (canDisplay) {
                        return new MutableComponentResult(
                                Component
                                        .translatable("message.tip.is_taskpoint_able")
                                        .withStyle(ChatFormatting.AQUA));
                    }
                    //
                }
            }
            return null;
        });
        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (SREClient.gameComponent != null) {
                if (SREClient.gameComponent.isRunning()) {
                    if (!SREClient.isPlayerAliveAndInSurvival()) {
                        return new MutableComponentResult(
                                Component
                                        .translatable("message.tip.for_death_vt",
                                                Component.literal("/vt_mode").withStyle(ChatFormatting.GREEN))
                                        .withStyle(ChatFormatting.WHITE));
                    }
                    // is_taskpoint_able
                }
            }
            return null;
        });

        // ──── 雪怪被动：实时显示暴风雪倒计时 ────
        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (minecraft.player == null) return null;
            if (SREClient.gameComponent == null || !SREClient.gameComponent.isRunning()) return null;
            if (!SREClient.isPlayerAliveAndInSurvival()) return null;
            // 仅雪怪角色显示
            if (!SREClient.gameComponent.isRole(minecraft.player, ModRoles.SNOWGUAI_WOW)) return null;

            MutableComponent text;
            if (snowguaiActiveType == SnowguaiBlizzardInfoS2CPacket.TYPE_FINAL) {
                // 最终暴风雪
                text = Component.translatable("hud.noellesroles.snowguai.blizzard_final")
                        .withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.BOLD);
            } else if (snowguaiActiveType == SnowguaiBlizzardInfoS2CPacket.TYPE_NORMAL) {
                // 普通/强制暴风雪进行中
                int seconds = (snowguaiActiveRemainingTicks + 19) / 20;
                text = Component.translatable("hud.noellesroles.snowguai.blizzard_active", seconds)
                        .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD);
            } else {
                // 无暴风雪，显示下次来临倒计时
                int seconds = (snowguaiNextBlizzardTicks + 19) / 20;
                text = Component.translatable("hud.noellesroles.snowguai.blizzard_countdown", seconds)
                        .withStyle(ChatFormatting.WHITE);
            }
            return new MutableComponentResult(text);
        });

        // ──── 旁观者提示：输入 /spectorlittlegames 打开小游戏面板 ────
        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (minecraft.player == null) return null;
            if (!minecraft.player.isSpectator()) return null;
            return new MutableComponentResult(
                    Component.translatable("message.tip.spector_little_games",
                                    Component.literal("/spectorlittlegames").withStyle(ChatFormatting.GREEN))
                            .withStyle(ChatFormatting.WHITE));
        });

        // 5. 注册实体渲染器
        registerEntityRenderers();

        // 6. 注册Screen
        registerScreens();

        // 7. 注册血粒子
        bloodMain.init();

        // 注册客户端命令
        registerCommands();
    }

    private void registerCommands() {
        SREClientCommand.register();
    }

    public static void ShowBroadcastMessage(Component message) {
        var client = Minecraft.getInstance();
        if (client == null)
            return;
        long timer = client.level.getGameTime();
        currentBroadcastMessage
                .add(new BroadcastMessageInfo(message, timer + GameConstants.getInTicks(0,
                        SREClientConfig.HANDLER.instance().broadcasterMessageDuration)));
    }

    public void tooltipHelper(Item item, ItemStack itemStack, List<Component> list) {
        if (itemStack.is(item)) {
            list.addAll(
                    TextUtils.getTooltipForItem(item, Style.EMPTY.withColor(TMMItemTooltips.REGULAR_TOOLTIP_COLOR)));
        }
    }

    public static boolean isPlayerInAdventureMode(AbstractClientPlayer targetPlayer) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            PlayerInfo entry = client.player.connection.getPlayerInfo(targetPlayer.getUUID());
            return entry != null && entry.getGameMode() == GameType.ADVENTURE;
        }
        return false;
    }

    /** 上一次客户端 tick 时本地玩家是否处于「时间停止」状态（用于检测状态切换）。 */
    private static final java.util.concurrent.atomic.AtomicBoolean hasTimeStop = new java.util.concurrent.atomic.AtomicBoolean(
            false);

    /**
     * 清除客户端的「时间停止」静态缓存（移植自 StarRailExpress）。
     *
     * <p>这些字段都是 static：{@code clientPositions} / {@code canMovePlayers} /
     * {@code freezeStatedTime} / {@code freezeMaxTime}。在单人游戏里客户端与服务端同处一个 JVM，
     * 跨「退出存档 / 重进世界」不会自动清空；只要残留，时停的客户端 mixin 与画面就会继续生效，
     * 导致重进世界也玩不了，必须重启客户端。回合开始 / 结束时都应调用一次。</p>
     */
    public static void clearTimeStopCache() {
        Minecraft.getInstance().execute(() -> {
            clientPositions.clear();
            TimeStopEffect.clientCanMovePlayers.clear();
            TimeStopEffect.freezeStatedTime = 0;
            TimeStopEffect.freezeMaxTime = 0;
            lastTimeStopRenderPlayer.clear();
            hasTimeStop.set(false);
        });
    }
}
