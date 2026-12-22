package io.wifi.starrailexpress.client;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.compat.tacz.TaczXm20Compat;
import io.wifi.starrailexpress.content.item.SniperRifleItem;
import io.wifi.starrailexpress.content.item.api.SREItemProperties.HeldLikeRevolver;
import io.wifi.starrailexpress.game.data.MapStatusBarType;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.hud.MapStatusBarClientState;
import org.agmas.noellesroles.init.ModItems;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** 新手提示 HUD。提示只在客户端显示，避免增加网络包。 */
public final class GameplayTipHud {
    private static final int TIP_DURATION = 80;
    private static final int RANDOM_INTERVAL = 400;
    private static final Component USE = Component.keybind("key.use");
    private static final Component INVENTORY = Component.keybind("key.inventory");
    private static final Component LOBBY = tip("lobby", INVENTORY);
    private static final Component TASK = tip("task", Component.keybind("key.noellesroles.taskinstinct"));
    private static final Component POISON = tip("poison");
    private static final Component COLD = tip("cold");
    private static final Component THIRST = tip("thirst");
    private static final Component PSYCHO = tip("psycho");
    private static final Component KNIFE = tip("knife", USE);
    private static final Component BOMB = tip("bomb", USE);
    private static final Component GUN = tip("gun", USE);
    private static final Component SNIPER = tip("sniper");
    private static final Component TACZ = tip("tacz", Component.keybind("key.tacz.shoot.desc"),
            Component.keybind("key.tacz.aim.desc"));
    private static final List<Component> RANDOM_TIPS = List.of(
            tip("pickup"), tip("team"), tip("notes", Component.keybind("key.noellesroles.guess_role_note")),
            tip("warehouse", INVENTORY), tip("cards"), tip("admin"), tip("grenade"), tip("range"),
            tip("role", Component.keybind("key.noellesroles.role_intro")), tip("claims"),
            tip("backfire"), tip("communication"), tip("group"), tip("lights"));

    private static int ticksUntilRandom = 20;
    private static int visibleTicks;
    private static Component visibleTip;
    private static Component lastConditional;

    private GameplayTipHud() {}

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(GameplayTipHud::tick);
        HudRenderCallback.EVENT.register((graphics, delta) -> render(graphics));
    }

    private static void tick(Minecraft client) {
        if (client.player == null || client.level == null || !SREClientConfig.instance().gameplayTipsEnabled) {
            visibleTicks = 0;
            lastConditional = null;
            return;
        }
        Component conditional = conditionalTip(client);
        if (conditional != lastConditional) {
            if (conditional != null) {
                show(conditional);
            } else if (visibleTip == lastConditional) {
                visibleTicks = 0;
            }
            lastConditional = conditional;
        }
        if (visibleTicks > 0) visibleTicks--;
        if (visibleTicks == 0 && --ticksUntilRandom <= 0) {
            show(RANDOM_TIPS.get(ThreadLocalRandom.current().nextInt(RANDOM_TIPS.size())));
            ticksUntilRandom = RANDOM_INTERVAL;
        }
    }

    private static Component conditionalTip(Minecraft client) {
        if (SREClient.isInLobby()) return LOBBY;
        var player = client.player;
        if (SREPlayerPoisonComponent.KEY.get(player).poisonTicks > 0) return POISON;
        MapStatusBarType statusType = MapStatusBarClientState.type();
        if (MapStatusBarClientState.value() * 100 <= MapStatusBarClientState.maxValue() * 30) {
            if (statusType == MapStatusBarType.WARMTH) return COLD;
            if (statusType == MapStatusBarType.THIRST) return THIRST;
        }
        if (SREPlayerPsychoComponent.KEY.get(player).getPsychoTicks() > 0) return PSYCHO;

        ItemStack stack = player.getMainHandItem();
        if (stack.is(ModItems.BOMB)) return BOMB;
        if (stack.is(TMMItems.KNIFE)) return KNIFE;
        if (TaczXm20Compat.isTaczXm20(stack)) return TACZ;
        if (SniperRifleItem.isSniperRifle(stack)) return SNIPER;
        if (stack.getItem() instanceof HeldLikeRevolver || stack.is(TMMItems.STANDARD_REVOLVER)
                || stack.is(ModItems.SHORT_SHOTGUN)) return GUN;
        if (!NoellesrolesClient.isTaskInstinctEnabled && !SREPlayerTaskComponent.KEY.get(player).tasks.isEmpty()) {
            return TASK;
        }
        return null;
    }

    private static Component tip(String key, Object... args) {
        return Component.translatable("tip.sre.gameplay." + key, args).withStyle(ChatFormatting.YELLOW);
    }

    private static void show(Component text) {
        visibleTip = text;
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
