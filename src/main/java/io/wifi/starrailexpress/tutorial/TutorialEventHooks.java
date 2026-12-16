package io.wifi.starrailexpress.tutorial;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnRoleSkillUse;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.role.ModRoles;

/**
 * 新手教程的全局事件接入点。
 *
 * <p>所有事件只在这里注册一次，由事件转发到当前世界里的
 * {@link TutorialGameMode} 实例，避免给每个模式实例单独注册事件。</p>
 */
public final class TutorialEventHooks {

    private static boolean initialized;

    private TutorialEventHooks() {
    }

    /** 在模组初始化时调用一次。 */
    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        OnRoleSkillUse.AFTER.register((player, role) -> {
            if (player instanceof ServerPlayer serverPlayer) {
                // 转发到主线程，避免调用方线程不确定导致教程状态被并发修改
                serverPlayer.server.execute(() -> onSkillUsed(serverPlayer, role));
            }
            return true;
        });
    }

    private static TutorialGameMode currentTutorial(ServerPlayer player) {
        if (player == null || player.isRemoved()) {
            return null;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.level());
        if (game == null || game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) {
            return null;
        }
        return game.getGameMode() instanceof TutorialGameMode tutorial ? tutorial : null;
    }

    /** 玩家关闭新手按键设置界面。 */
    public static void onKeybindsDone(ServerPlayer player) {
        TutorialGameMode tutorial = currentTutorial(player);
        if (tutorial != null) {
            tutorial.notifyCondition(player, TutorialGameMode.Step.KEYBINDS);
        }
    }

    public static void onKnifePurchased(ServerPlayer player) {
        TutorialGameMode tutorial = currentTutorial(player);
        if (tutorial != null) {
            tutorial.notifyCondition(player, TutorialGameMode.Step.KILLER_SETUP);
        }
    }

    public static void onInstinctEnabled(ServerPlayer player) {
        TutorialGameMode tutorial = currentTutorial(player);
        if (tutorial != null) {
            tutorial.notifyCondition(player, TutorialGameMode.Step.INSTINCT);
        }
    }

    /** 玩家关闭职业介绍界面。 */
    public static void onRoleIntroClosed(ServerPlayer player) {
        TutorialGameMode tutorial = currentTutorial(player);
        if (tutorial != null) {
            tutorial.notifyCondition(player, TutorialGameMode.Step.ROLE_INTRO);
        }
    }

    /** 玩家放出了技能（只接受大嗓门的技能）。 */
    public static void onSkillUsed(ServerPlayer player, io.wifi.starrailexpress.api.SRERole role) {
        if (role == null || !ModRoles.NOISEMAKER_ID.equals(role.identifier())) {
            return;
        }
        TutorialGameMode tutorial = currentTutorial(player);
        if (tutorial != null) {
            tutorial.notifyCondition(player, TutorialGameMode.Step.SKILL_READY);
        }
    }

    /**
     * 玩家发出了语音。调用方必须保证本方法在服务端线程执行。
     * 语音插件在语音线程收到麦克风包后，用 {@code player.server.execute} 转到主线程调用。
     */
    public static void onVoiceActivity(ServerPlayer player) {
        TutorialGameMode tutorial = currentTutorial(player);
        if (tutorial != null) {
            tutorial.notifyCondition(player, TutorialGameMode.Step.VOICE);
        }
    }
}
