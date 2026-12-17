package io.wifi.starrailexpress.client;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.game.data.MapStatusBarType;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.hud.MapStatusBarClientState;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** 新手提示 HUD。提示只在客户端显示，避免增加网络包。 */
public final class GameplayTipHud {
    private static final int TIP_DURATION = 80;
    private static final int RANDOM_INTERVAL = 400;
    private static final List<String> RANDOM_TIPS = List.of(
            "你是平民，可以捡起地上掉落的枪",
            "你是杀手，红框的是你的队友，杀光所有绿框的平民",
            "按 I 可以打开记录本，记录别人的身份",
            "长按 E 打开你的皮肤仓库，大厅菜单可以抽奖",
            "想玩指定职业，可以在大厅菜单左侧使用职业卡",
            "服主是 JiaLe，有事找他，不在就找管理",
            "手雷的爆炸范围比较特殊，熟悉后再使用",
            "刀的攻击范围大约是 2 格，注意距离",
            "按 U 可以查看当前职业介绍",
            "别人说的职业和你重复时，通常是在撒谎",
            "带枪的好人误杀平民也会导致自己死亡",
            "有效沟通有利于你的阵营胜利，中立阵营除外",
            "平民单走容易被抓单",
            "黑灯时平民视野很低，有发光道具或技能要及时使用");

    private static int ticksUntilRandom = 20;
    private static int visibleTicks;
    private static Component visibleTip;
    private static String lastConditional;

    private GameplayTipHud() {}

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(GameplayTipHud::tick);
        HudRenderCallback.EVENT.register((graphics, delta) -> render(graphics));
    }

    private static void tick(Minecraft client) {
        if (client.player == null || client.level == null || !SREClientConfig.instance().gameplayTipsEnabled) {
            visibleTicks = 0;
            return;
        }
        String conditional = conditionalTip(client);
        if (conditional != null && !conditional.equals(lastConditional)) {
            show(conditional);
            lastConditional = conditional;
        } else if (conditional == null) {
            lastConditional = null;
        }
        if (visibleTicks > 0) visibleTicks--;
        if (visibleTicks == 0 && --ticksUntilRandom <= 0) {
            show(RANDOM_TIPS.get(ThreadLocalRandom.current().nextInt(RANDOM_TIPS.size())));
            ticksUntilRandom = RANDOM_INTERVAL;
        }
    }

    private static String conditionalTip(Minecraft client) {
        if (SREClient.isInLobby()) return "大厅：按 E 打开菜单";
        if (NoellesrolesClient.isTaskInstinctEnabled) return "当前有任务：按任务透视键打开任务透视";
        if (SREPlayerPoisonComponent.KEY.maybeGet(client.player).map(c -> c.poisonTicks > 0).orElse(false))
            return "你中毒了！去人群找医生解毒";
        MapStatusBarType statusType = MapStatusBarClientState.type();
        if (statusType == MapStatusBarType.WARMTH
                && MapStatusBarClientState.value() * 100 <= MapStatusBarClientState.maxValue() * 30)
            return "你现在体温很低，快去头顶有方块的地方回复";
        if (statusType == MapStatusBarType.THIRST
                && MapStatusBarClientState.value() * 100 <= MapStatusBarClientState.maxValue() * 30)
            return "你现在水分很低，快去喝些饮品";
        if (SREPlayerPsychoComponent.KEY.maybeGet(client.player).map(c -> c.getPsychoTicks() > 0).orElse(false))
            return "你开启了疯魔模式：球棒需要蓄力满才能杀人，不要连点！";
        ItemStack stack = client.player.getMainHandItem();
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        String path = id.getPath();
        if (path.contains("knife")) return "持刀：右键蓄力，蓄满落刀杀人";
        if (path.contains("bomb")) return "你被传炸弹了！手持炸弹右键其他玩家传走";
        if (path.contains("gun") || path.contains("pistol") || path.contains("shotgun"))
            return "持枪：你现在手持手枪，右键开枪";
        return null;
    }

    private static void show(String text) {
        visibleTip = Component.literal(text).withStyle(ChatFormatting.YELLOW);
        visibleTicks = TIP_DURATION;
        ticksUntilRandom = RANDOM_INTERVAL;
    }

    private static void render(GuiGraphics graphics) {
        Minecraft client = Minecraft.getInstance();
        if (visibleTicks <= 0 || visibleTip == null || client.options.hideGui || client.screen != null
                || !SREClientConfig.instance().gameplayTipsEnabled) return;
        int x = (graphics.guiWidth() - client.font.width(visibleTip)) / 2;
        graphics.drawString(client.font, visibleTip, x, 18, 0xFFFFE8A0, true);
    }
}
