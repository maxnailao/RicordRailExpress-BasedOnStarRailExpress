package io.wifi.starrailexpress.client;

import io.wifi.starrailexpress.cca.MapVotingComponent;
import io.wifi.starrailexpress.client.fourthroom.FourthRoomCameraDirector;
import io.wifi.starrailexpress.client.fourthroom.FourthRoomClientState;
import io.wifi.starrailexpress.client.gui.ScopeOverlayRenderer;
import io.wifi.starrailexpress.client.gui.screen.CommandMacroScreen;
import io.wifi.starrailexpress.client.gui.screen.MapVoteScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.FourthRoomBattleScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.FourthRoomPeekDeckScreen;
import io.wifi.starrailexpress.content.item.SniperRifleItem;
import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.util.ItemSkinManager;
import io.wifi.starrailexpress.content.vote.client.ClientVoteCache;
import io.wifi.starrailexpress.content.vote.client.GameModeVoteScreen;
import io.wifi.starrailexpress.content.vote.client.VoteScreen;
import net.exmo.sre.meeting.client.MeetingClientHandler;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.content.item.SniperRifleItem;
import org.agmas.noellesroles.content.item.DesertEagleItem;
import org.agmas.noellesroles.init.ModItems;
import pro.fazeclan.river.stupid_express.constants.SEItems;
import io.wifi.starrailexpress.network.RequestOpenClueArchivePayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

public class InputHandler {
    private static boolean wasRightDown = false;

    public static KeyMapping openVotingScreenKeybind = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.starrailexpress.open_voting_screen",
            GLFW.GLFW_KEY_M,
            "category.starrailexpress.keybinds"));
    public static KeyMapping openFourthRoomScreenKeybind = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.starrailexpress.open_fourth_room_screen",
            GLFW.GLFW_KEY_UNKNOWN,
            "category.starrailexpress.keybinds"));
    public static KeyMapping openFourthRoomPeekScreenKeybind = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.starrailexpress.open_fourth_room_peek_screen",
            GLFW.GLFW_KEY_UNKNOWN,
            "category.starrailexpress.keybinds"));
    public static KeyMapping openCommandMacroScreenKeybind = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.starrailexpress.open_command_macro_screen",
            GLFW.GLFW_KEY_UNKNOWN,
            "category.starrailexpress.keybinds"));
    public static KeyMapping openClueArchiveKeybind = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.starrailexpress.open_clue_archive",
            GLFW.GLFW_KEY_UNKNOWN,
            "category.starrailexpress.keybinds"));
    public static KeyMapping sniperReloadKeybind = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.starrailexpress.sniper_reload",
            GLFW.GLFW_KEY_R,
            "category.starrailexpress.keybinds"));
    // 检视键（Inspect）：默认 H，仅传承品质刀响应
    public static KeyMapping inspectKeybind = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.starrailexpress.inspect",
            GLFW.GLFW_KEY_H,
            "category.starrailexpress.keybinds"));

    public static void initialize() {

        ClientTickEvents.END_CLIENT_TICK.register(InputHandler::onClientTick);
    }

    public static KeyMapping getOpenVotingScreenKeybind() {
        return openVotingScreenKeybind;
    }

    public static KeyMapping getOpenClueArchiveKeybind() {
        return openClueArchiveKeybind;
    }

    /**
     * 主手是否拿着本模组中「用换弹键（默认 R）换弹」的枪械。
     * <p>
     * 用于 {@code ReloadKeyPriorityMixin}：原版 {@code KeyMapping.MAP} 每个物理按键只保留
     * 一个映射，当换弹键与其它模组/原版按键冲突时，持有这些枪械期间强制把按键派发给
     * {@link #sniperReloadKeybind}，保证换弹永远优先。狙击枪、沙漠之鹰、喷火枪分别由
     * {@link #onClientTick} 与 {@code ArsonistClient} 消费这个键位；其它枪械（消音手枪 / RPG-7）
     * 仍按左键换弹，不参与此优先级。
     */
    public static boolean shouldPrioritizeReloadKey(Player player) {
        if (player == null) {
            return false;
        }
        ItemStack stack = player.getMainHandItem();
        return SniperRifleItem.isSniperRifle(stack)
                || stack.is(ModItems.DESERT_EAGLE)
                || stack.is(SEItems.FLAMETHROWER);
    }

    /** 按投票类型选界面：模式投票用专用界面，其余用通用投票界面。 */
    private static Screen createVoteScreen() {
        return ClientVoteCache.isGameModeVote() ? new GameModeVoteScreen() : new VoteScreen();
    }

    private static boolean isVoteScreenOpen(Screen screen) {
        return screen instanceof VoteScreen || screen instanceof GameModeVoteScreen;
    }

    private static boolean canOpenFourthRoomTableUi(Minecraft client) {
        var lookedTable = FourthRoomCameraDirector.getLookedTable(client);
        return lookedTable != null && lookedTable.linkedRoomId() == FourthRoomClientState.snapshot().viewer().roomId();
    }

    public static void onClientTick(Minecraft client) {
        if (client == null)
            return;
        if (client.level == null)
            return;

        // 检查玩家是否持有狙击枪，如果不持有则关闭瞄准镜
        if (ScopeOverlayRenderer.isInScopeView() && client.player != null) {
            ItemStack mainHandItem = client.player.getMainHandItem();
            if (!SniperRifleItem.isSniperRifle(mainHandItem)) {
                ScopeOverlayRenderer.setInScopeView(false);
            }
        }

        // 狙击枪操作
        if (client.player != null && SniperRifleItem.isSniperRifle(client.player.getMainHandItem())) {
            ItemStack mainHandItem = client.player.getMainHandItem();
            // 右键开镜/关镜（兜底检测，防止 use() 未触发）
            if (SniperRifleItem.hasScopeAttached(mainHandItem)) {
                boolean rightDown = org.lwjgl.glfw.GLFW.glfwGetMouseButton(
                        client.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
                if (rightDown && !wasRightDown) {
                    ScopeOverlayRenderer.setInScopeView(!ScopeOverlayRenderer.isInScopeView());
                }
                wasRightDown = rightDown;
            }
            if (sniperReloadKeybind.consumeClick()) {
                SniperRifleItem.tryReloadFromKeybind(client.player);
            }
        } else {
            wasRightDown = false;
        }

        // 沙漠之鹰 R键换弹
        if (client.player != null && client.player.getMainHandItem().is(ModItems.DESERT_EAGLE)) {
            if (sniperReloadKeybind.consumeClick()) {
                DesertEagleItem.tryReloadFromClient(client.player);
            }
        }

        // 检视中的切手校验：换槽位/换物品即打断（advance 只在渲染星光刀时运行，必须在 tick 侧兜底）
        XingguangPoseManager.validateInspectAgainstHand(client.player);

        if (inspectKeybind.consumeClick()) {
            if (client.player != null && client.screen == null) {
                ItemStack mainHand = client.player.getMainHandItem();
                if (canInspectKnife(client.player, mainHand)) {
                    if (io.wifi.starrailexpress.client.model.BloodletterModel.SKIN.equals(
                            ItemSkinManager.getEquippedSkin(client.player, mainHand))) {
                        BloodletterRenderer.toggleInspect();
                    } else if (LizhuangDaoManager.isLizhuangDao(mainHand)) {
                        // 礼装·碧玺检视：再按一次 H 退出
                        if (LizhuangDaoManager.isInspecting()) {
                            LizhuangDaoManager.notifyInspectEnded();
                        } else {
                            LizhuangDaoManager.notifyInspectStarted();
                        }
                    } else if (XingguangPoseManager.isXinghongClaw(mainHand)) {
                        // 爪子检视：再按一次 H 退出；动画接入前窗口标志已可打断切刀/被空挥与蓄力打断
                        if (ClawFlipManager.isInspecting()) {
                            ClawFlipManager.notifyInspectEnded();
                        } else {
                            ClawFlipManager.notifyInspectStarted();
                        }
                    } else {
                        XingguangPoseManager.startInspect();
                    }
                } else if (XueyujihaiGunManager.isXueyuGun(client.player, mainHand)) {
                    // 血狱棘骸检视：三连射 → 凑近棘龙 → 枪身剧抖 1.5s → 棘龙飞出绕 3 圈回巢
                    if (XueyujihaiInspectAnimation.isActive()) {
                        XueyujihaiInspectAnimation.stop();
                    } else {
                        XueyujihaiInspectAnimation.start();
                    }
                }
            }
        }

        if (openVotingScreenKeybind.consumeClick()) {
            // 会议投票阶段：打开玩家投票界面
            if (MeetingClientHandler.phase == 3 && ClientVoteCache.isActive()) {
                client.setScreen(createVoteScreen());
                return;
            }
            // 检查是否处于投票阶段
            final MapVotingComponent mapVotingComponent = MapVotingComponent.KEY.get(client.level);
            if (mapVotingComponent.isVotingActive()) {
                // 打开投票界面
                client.setScreen(MapVoteScreen.create());
            } else if (ClientVoteCache.canReOpen() && !isVoteScreenOpen(client.screen)) {
                client.setScreen(createVoteScreen());
            }
        }

        if (openClueArchiveKeybind.consumeClick()) {

            if (client.screen != null) {
                return;
            }
            if (client.getConnection() != null) {
                ClientPlayNetworking.send(RequestOpenClueArchivePayload.INSTANCE);
            }
        }

        if (openFourthRoomScreenKeybind.consumeClick()) {
            if (client.screen instanceof FourthRoomPeekDeckScreen peekScreen) {
                peekScreen.onClose();
                return;
            }
            if (client.screen instanceof FourthRoomBattleScreen) {
                client.setScreen(null);
                return;
            }
            if (FourthRoomClientState.snapshot().active()) {
                if (canOpenFourthRoomTableUi(client)) {
                    client.setScreen(new FourthRoomBattleScreen());
                } else if (client.player != null) {
                    client.player.displayClientMessage(Component.literal("请先看向自己房间的牌桌"), true);
                }
            }
        }


        if (openCommandMacroScreenKeybind.consumeClick()) {
            if (!(client.screen instanceof CommandMacroScreen)) {
                client.setScreen(new CommandMacroScreen());
            }
        }

        if (openFourthRoomPeekScreenKeybind.consumeClick()) {
            if (client.screen instanceof FourthRoomPeekDeckScreen peekScreen) {
                peekScreen.onClose();
                return;
            }
            if (!FourthRoomClientState.snapshot().active()) {
                return;
            }
            if (FourthRoomClientState.snapshot().viewer().peekCards().isEmpty()) {
                if (client.player != null) {
                    client.player.displayClientMessage(Component.literal("当前没有可查看的窥视牌堆"), true);
                }
                return;
            }
            if (canOpenFourthRoomTableUi(client) || client.screen instanceof FourthRoomBattleScreen) {
                client.setScreen(new FourthRoomPeekDeckScreen(client.screen));
            } else if (client.player != null) {
                client.player.displayClientMessage(Component.literal("请先看向自己房间的牌桌"), true);
            }
        }
    }

    /** 紫水晶镰刀只使用普通持刀动作，不进入传承刀的检视流程。 */
    private static boolean canInspectKnife(Player player, ItemStack stack) {
        if (player == null || !(stack.getItem() instanceof KnifeItem)) {
            return false;
        }
        String skinId = ItemSkinManager.getEquippedSkin(player, stack);
        if (skinId == null || KnifeItem.AMETHYST_SCYTHE.equals(skinId)) {
            return false;
        }
        int color = ItemSkinManager.getColorFromName(ItemSkinManager.SkinTypes.KNIFE, skinId);
        int qualityIndex = ItemSkinManager.qualityFromColor(color);
        ItemSkinManager.QualityColor[] values = ItemSkinManager.QualityColor.values();
        if (qualityIndex < 0 || qualityIndex >= values.length) {
            return false;
        }
        return values[qualityIndex] == ItemSkinManager.QualityColor.LEGACY;
    }
}
