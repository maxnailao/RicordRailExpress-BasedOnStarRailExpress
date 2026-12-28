package io.wifi.starrailexpress.mixin.input;

import io.wifi.starrailexpress.anticheat.ClickAntiCheatClient;
import io.wifi.starrailexpress.client.gui.ScopeOverlayRenderer;
import io.wifi.starrailexpress.client.SecurityCameraClientState;
import io.wifi.starrailexpress.content.item.SniperRifleItem;
import io.wifi.starrailexpress.customitem.CustomItemData;
import io.wifi.starrailexpress.customitem.CustomItemLoader;
import io.wifi.starrailexpress.customitem.CustomItemRuntime;
import io.wifi.starrailexpress.network.original.CustomItemFirePayload;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.network.original.SniperShootPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.content.item.DesertEagleItem;
import org.agmas.noellesroles.content.item.Rpg7Item;
import org.agmas.noellesroles.content.item.SilencedPistolItem;
import org.agmas.noellesroles.init.ModItems;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public class MouseHandlerMixin {

    @Shadow
    @Final
    private Minecraft minecraft;

    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
    public void TMM$turnPlayer(double d, CallbackInfo ci) {
        // 在监控模式下，阻止正常的玩家旋转，但传递给SecurityCameraClientState处理
        if (SecurityCameraClientState.isInSecurityMode() || org.agmas.noellesroles.client.ZhensouzheClient.cameraBound()) {
            ci.cancel();
        }
    }

    @Inject(method = "turnPlayer", at = @At("HEAD"))
    private void scope$reduceSensitivity(CallbackInfo ci) {
        if (!SecurityCameraClientState.isInSecurityMode() && ScopeOverlayRenderer.isInScopeView()) {
            OptionInstance<Double> sens = this.minecraft.options.sensitivity();
            sens.set(sens.get() / 3.0);
        }
    }

    @Inject(method = "turnPlayer", at = @At("RETURN"))
    private void scope$restoreSensitivity(CallbackInfo ci) {
        if (!SecurityCameraClientState.isInSecurityMode() && ScopeOverlayRenderer.isInScopeView()) {
            OptionInstance<Double> sens = this.minecraft.options.sensitivity();
            sens.set(sens.get() * 3.0);
        }
    }

    // 捕获鼠标移动并传递给SecurityCameraClientState
    @Inject(method = "onMove", at = @At("HEAD"), cancellable = true)
    public void TMM$onMove(long window, double x, double y, CallbackInfo ci) {
        if (SecurityCameraClientState.isInSecurityMode()) {
            ci.cancel();
        }
    }
    
    // 捕获鼠标点击事件用于狙击枪操作
    @Inject(method = "onPress", at = @At("HEAD"), cancellable = true)
    public void TMM$onPress(long window, int button, int action, int mods, CallbackInfo ci) {
        Minecraft rClient = Minecraft.getInstance();
        if (rClient != null && rClient.screen == null && action == GLFW.GLFW_PRESS
                && io.wifi.starrailexpress.client.ReporterTerminalClient.isActive()
                && (button == GLFW.GLFW_MOUSE_BUTTON_LEFT || button == GLFW.GLFW_MOUSE_BUTTON_RIGHT)) {
            io.wifi.starrailexpress.client.ReporterTerminalClient
                    .switchTarget(button == GLFW.GLFW_MOUSE_BUTTON_LEFT ? 1 : -1);
            ci.cancel();
            return;
        }
        if (action == GLFW.GLFW_PRESS && ClickAntiCheatClient.isLocked()) {
            Minecraft client = Minecraft.getInstance();
            if (client != null && client.screen == null
                    && (button == GLFW.GLFW_MOUSE_BUTTON_LEFT || button == GLFW.GLFW_MOUSE_BUTTON_RIGHT)) {
                ci.cancel();
                return;
            }
        }
        // 只处理左键（button = 0）
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && action == GLFW.GLFW_PRESS) {
            // 获取 Minecraft 客户端实例
            Minecraft client = Minecraft.getInstance();
            
            // 检查是否有客户端实例和玩家
            if (client == null || client.player == null) {
                return;
            }

            // 如果当前有打开的 GUI（如背包商店），不要拦截鼠标事件
            if (client.screen != null) {
                return;
            }

            LocalPlayer player = client.player;
            ItemStack mainHandStack = player.getMainHandItem();
            
            // 处理消音手枪左键换弹
            if (mainHandStack.is(ModItems.SILENCED_PISTOL)) {
                SilencedPistolItem.tryReloadFromClient(player);
                ci.cancel();
                return;
            }

            // 处理 RPG-7 左键装填
            if (mainHandStack.is(ModItems.RPG7)) {
                Rpg7Item.tryReloadFromClient(player);
                ci.cancel();
                return;
            }

            // 处理沙漠之鹰左键开火
            if (mainHandStack.is(ModItems.DESERT_EAGLE)) {
                DesertEagleItem.tryShootFromClient(player);
                ci.cancel();
                return;
            }
            
            // 只处理狙击枪
            if (!SniperRifleItem.isSniperRifle(mainHandStack)) {
                // TaCZ 版 XM-20：保留 Shift + 左键 快捷装卸倍镜（替代 TaCZ 改装键 Z）
                if (io.wifi.starrailexpress.compat.tacz.TaczXm20Compat.isTaczXm20(mainHandStack)) {
                    boolean shiftDown = player.isShiftKeyDown()
                            || client.options.keyShift.isDown()
                            || (mods & GLFW.GLFW_MOD_SHIFT) != 0;
                    if (shiftDown) {
                        boolean inStance = org.agmas.noellesroles.client.SnowHunterCamouflageManager.isInSniperStance(player);
                        boolean cd = player.getCooldowns().isOnCooldown(mainHandStack.getItem());
                        if (!cd || inStance) {
                            if (io.wifi.starrailexpress.compat.tacz.TaczXm20Compat.hasTaczScopeAttached(mainHandStack)) {
                                ClientPlayNetworking.send(new SniperShootPayload(SniperShootPayload.Action.UNINSTALL_SCOPE, player.getId()));
                                if (!cd) {
                                    player.getCooldowns().addCooldown(mainHandStack.getItem(), 20);
                                }
                                ci.cancel();
                                return;
                            } else if (io.wifi.starrailexpress.compat.tacz.TaczXm20Compat.hasScopeItemInInventory(player)) {
                                ClientPlayNetworking.send(new SniperShootPayload(SniperShootPayload.Action.INSTALL_SCOPE, player.getId()));
                                if (!cd) {
                                    player.getCooldowns().addCooldown(mainHandStack.getItem(), 20);
                                }
                                ci.cancel();
                                return;
                            }
                        }
                    }
                    return;
                }
                CustomItemData customGun = CustomItemLoader.getData(mainHandStack);
                if (customGun != null && customGun.kind() == CustomItemData.Kind.GUN
                        && customGun.fireButton() == CustomItemData.FireButton.LEFT) {
                    if (CustomItemRuntime.clientLeftClickFire(player, mainHandStack, customGun)) {
                        ClientPlayNetworking.send(new CustomItemFirePayload());
                    }
                    // 吞掉这次左键，避免同时触发原版攻击
                    ci.cancel();
                }
                return;
            }
            
            // 检查是否按下 Shift（兼容伏地 Pose.SWIMMING 与键盘即时修饰键）
            boolean isShiftKeyDown = player.isShiftKeyDown()
                    || client.options.keyShift.isDown()
                    || (mods & GLFW.GLFW_MOD_SHIFT) != 0;
            boolean inSniperStance = org.agmas.noellesroles.client.SnowHunterCamouflageManager.isInSniperStance(player);
            boolean onCooldown = player.getCooldowns().isOnCooldown(mainHandStack.getItem());

            if (isShiftKeyDown) {
                // 非狙击姿态下冷却期间仍禁止装卸倍镜；狙击姿态下允许装卸倍镜（不覆盖已有射击冷却）
                if (onCooldown && !inSniperStance) {
                    return;
                }
                // Shift + 左键：安装/卸载倍镜
                if (SniperRifleItem.hasScopeAttached(mainHandStack)) {
                    ClientPlayNetworking.send(new SniperShootPayload(SniperShootPayload.Action.UNINSTALL_SCOPE, player.getId()));
                    if (!onCooldown) {
                        player.getCooldowns().addCooldown(mainHandStack.getItem(), 20);
                    }
                    ci.cancel();
                } else {
                    boolean hasScope = false;
                    for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                        if (player.getInventory().getItem(i).is(TMMItems.SCOPE)) {
                            hasScope = true;
                            break;
                        }
                    }
                    if (hasScope) {
                        ClientPlayNetworking.send(new SniperShootPayload(SniperShootPayload.Action.INSTALL_SCOPE, player.getId()));
                        if (!onCooldown) {
                            player.getCooldowns().addCooldown(mainHandStack.getItem(), 20);
                        }
                        ci.cancel();
                    }
                }
            } else {
                // 检查冷却
                if (onCooldown) {
                    return;
                }
                // 左键：射击
                SniperRifleItem.tryShootFromKeybind(player);
                ci.cancel();
            }
        }
    }
}
