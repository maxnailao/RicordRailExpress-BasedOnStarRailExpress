package io.wifi.starrailexpress.compat.tacz;

import cn.sh1rocu.tacz.api.LogicalSide;
import cn.sh1rocu.tacz.api.event.InputEvent;
import com.mojang.blaze3d.platform.InputConstants;
import com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator;
import com.tacz.guns.api.event.common.GunReloadEvent;
import com.tacz.guns.api.event.common.GunShootEvent;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.client.gameplay.LocalPlayerDataHolder;
import com.tacz.guns.client.input.AimKey;
import com.tacz.guns.client.input.ShootKey;
import com.tacz.guns.config.client.KeyConfig;
import io.wifi.starrailexpress.SRE;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.ResourcePackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.compat.BlindnessCompat;
import org.lwjgl.glfw.GLFW;

/**
 * TaCZ 客户端输入桥接：
 * <p>
 * 原版 Minecraft 的 {@code KeyMapping.MAP} 每个按键只保留一个映射，导致 TaCZ 的
 * {@link AimKey#AIM_KEY}（默认鼠标右键）与原版 {@code keyUse} 冲突后 {@code isDown()}
 * 恒为 {@code false}，造成无倍镜机瞄与装倍镜开镜都无法触发。
 * 本类在输入事件与客户端 Tick 中直接同步物理 GLFW 按键状态到 TaCZ 键位，彻底消除冲突。
 */
@Environment(EnvType.CLIENT)
final class TaczXm20ClientBridge {

    private static volatile boolean initialized = false;

    private TaczXm20ClientBridge() {
    }

    static void init() {
        if (initialized) {
            return;
        }
        initialized = true;

        // TaCZ 为主画面开启 DEPTH32F_STENCIL8，轮廓遮罩必须使用相同格式才能复制深度。
        if (BlindnessCompat.isLoaded()) {
            ResourceManagerHelper.registerBuiltinResourcePack(SRE.id("tacz_blindness"),
                    FabricLoader.getInstance().getModContainer(SRE.MOD_ID).orElseThrow(),
                    ResourcePackActivationType.ALWAYS_ENABLED);
        }

        // 在 MouseHandler.onPress 的 Pre 阶段先行写入物理按下状态，
        // 保证紧接着 Post 阶段的 GunInputHandler -> AimKey.onAimPress() 读到正确的 isDown()
        InputEvent.MouseButton.Pre.EVENT.register(event -> {
            Minecraft mc = Minecraft.getInstance();
            if (!isHoldingGunInGame(mc)) {
                return;
            }
            boolean down = event.getAction() != GLFW.GLFW_RELEASE;
            syncIfMouseMatches(AimKey.AIM_KEY, event.getButton(), down);
            syncIfMouseMatches(ShootKey.SHOOT_KEY, event.getButton(), down);
        });

        // 松开右键时若为按住开镜模式，立即响应退出瞄准（不等下一 tick）
        InputEvent.MouseButton.Post.EVENT.register(event -> {
            if (event.getAction() != GLFW.GLFW_RELEASE || !KeyConfig.HOLD_TO_AIM.get()) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (!isHoldingGunInGame(mc)) {
                return;
            }
            InputConstants.Key aimBound = KeyBindingHelper.getBoundKeyOf(AimKey.AIM_KEY);
            if (aimBound.getType() == InputConstants.Type.MOUSE && aimBound.getValue() == event.getButton()) {
                AimKey.AIM_KEY.setDown(false);
                AimKey.onAimHoldingPreInput(mc);
            }
        });

        // 兼容玩家将瞄准/射击改绑为键盘按键的情况
        InputEvent.Key.EVENT.register(event -> {
            Minecraft mc = Minecraft.getInstance();
            if (!isHoldingGunInGame(mc)) {
                return;
            }
            boolean down = event.getAction() != GLFW.GLFW_RELEASE;
            InputConstants.Key pressed = InputConstants.getKey(event.getKey(), event.getScanCode());
            if (pressed.equals(KeyBindingHelper.getBoundKeyOf(AimKey.AIM_KEY))) {
                AimKey.AIM_KEY.setDown(down);
                if (KeyConfig.HOLD_TO_AIM.get()) {
                    AimKey.onAimHoldingPreInput(mc);
                }
            }
            if (pressed.equals(KeyBindingHelper.getBoundKeyOf(ShootKey.SHOOT_KEY))) {
                ShootKey.SHOOT_KEY.setDown(down);
            }
        });

        // 每 tick 兜底同步物理按键状态，防止切枪、开关界面或按键冲突导致状态卡死
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (!isHoldingGunInGame(mc)) {
                if (AimKey.AIM_KEY.isDown()) {
                    AimKey.AIM_KEY.setDown(false);
                }
                if (ShootKey.SHOOT_KEY.isDown()) {
                    ShootKey.SHOOT_KEY.setDown(false);
                }
                return;
            }
            boolean aimPhysDown = isPhysicalKeyDown(mc, AimKey.AIM_KEY);
            AimKey.AIM_KEY.setDown(aimPhysDown);
            if (KeyConfig.HOLD_TO_AIM.get()) {
                AimKey.onAimHoldingPreInput(mc);
            }
            ShootKey.SHOOT_KEY.setDown(isPhysicalKeyDown(mc, ShootKey.SHOOT_KEY));
        });

        // 客户端侧换弹被拦截（例如射击冷却期间）时，立刻清除 TaCZ 预加的状态锁，避免 250ms 内卡死瞄准/拉栓
        GunReloadEvent.CALLBACK.register(event -> {
            if (event.isCanceled()
                    && event.getLogicalSide() == LogicalSide.CLIENT
                    && event.getEntity() instanceof Player player) {
                clearClientReloadLock(player);
            }
        });

        // XM-20 客户端开火瞬间（严格早于 ClientMessagePlayerShoot 发包）：
        // 若正处于第一人称倍镜瞄准态，将实时晃动的倍镜分划瞄准角上报服务端，使弹着点与晃动准心严格对齐
        GunShootEvent.CALLBACK.register(event -> {
            if (event.isCanceled() || event.getLogicalSide() != LogicalSide.CLIENT) {
                return;
            }
            if (!TaczXm20Bridge.isTaczXm20(event.getGunItemStack())) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || event.getShooter() != mc.player || !mc.options.getCameraType().isFirstPerson()) {
                return;
            }
            if (!TaczXm20Bridge.isAimingTaczXm20(mc.player)) {
                return;
            }
            TaczScopeAimTracker.SwayedWorldAim swayed = TaczScopeAimTracker.getFreshWorldAim();
            if (swayed != null) {
                ClientPlayNetworking.send(new TaczSwayAimC2SPacket(swayed.pitchDeg(), swayed.yawDeg()));
            }
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> TaczScopeAimTracker.clear());
    }

    /**
     * 当客户端侧 {@code GunReloadEvent} 被拦截（例如射击冷却中禁止换弹）时，
     * 立即释放 TaCZ {@code LocalPlayerReload} 预先加上的状态锁，防止短暂卡死瞄准/拉栓/射击。
     */
    static void clearClientReloadLock(Player player) {
        if (player instanceof LocalPlayer localPlayer) {
            IClientPlayerGunOperator operator = IClientPlayerGunOperator.fromLocalPlayer(localPlayer);
            LocalPlayerDataHolder data = operator.getDataHolder();
            if (data != null) {
                data.clientStateLock = false;
                data.lockedCondition = null;
                data.clientReloadStarting = false;
            }
        }
    }

    private static boolean isHoldingGunInGame(Minecraft mc) {
        if (mc == null || mc.screen != null || mc.getOverlay() != null) {
            return false;
        }
        LocalPlayer player = mc.player;
        if (player == null || player.isSpectator()) {
            return false;
        }
        return IGun.mainHandHoldGun(player);
    }

    private static void syncIfMouseMatches(KeyMapping mapping, int button, boolean down) {
        InputConstants.Key bound = KeyBindingHelper.getBoundKeyOf(mapping);
        if (bound.getType() == InputConstants.Type.MOUSE && bound.getValue() == button) {
            mapping.setDown(down);
        }
    }

    private static boolean isPhysicalKeyDown(Minecraft mc, KeyMapping mapping) {
        if (mc == null || mc.getWindow() == null) {
            return false;
        }
        InputConstants.Key bound = KeyBindingHelper.getBoundKeyOf(mapping);
        if (bound == null || bound.equals(InputConstants.UNKNOWN)) {
            return false;
        }
        long window = mc.getWindow().getWindow();
        if (bound.getType() == InputConstants.Type.MOUSE) {
            return GLFW.glfwGetMouseButton(window, bound.getValue()) == GLFW.GLFW_PRESS;
        }
        if (bound.getType() == InputConstants.Type.KEYSYM) {
            return GLFW.glfwGetKey(window, bound.getValue()) == GLFW.GLFW_PRESS;
        }
        return false;
    }
}
