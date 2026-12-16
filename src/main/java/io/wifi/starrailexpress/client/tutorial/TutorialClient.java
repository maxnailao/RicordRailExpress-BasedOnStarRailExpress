package io.wifi.starrailexpress.client.tutorial;

import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.tutorial.TutorialHintS2CPayload;
import io.wifi.starrailexpress.tutorial.TutorialInstinctEnabledC2SPayload;
import io.wifi.starrailexpress.tutorial.TutorialOpenKeybindsS2CPayload;
import io.wifi.starrailexpress.tutorial.TutorialRoleIntroClosedC2SPayload;
import io.wifi.starrailexpress.tutorial.TutorialSubtitleS2CPayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * 新手教程的客户端显示与网络接收。
 *
 * <p>字幕与常驻提示都画在原版 actionbar（{@code guiHeight - 68}）的位置，
 * 字体放大到 1.18 倍；超出屏幕宽度时会自动等比缩小。</p>
 */
public final class TutorialClient {

    private static final float BASE_FONT_SCALE = 1.18F;
    private static final int LINE_COLOR = 0xFFFFF4DC;
    private static final int HINT_COLOR = 0xFFFFE08A;
    private static final int BACKDROP_COLOR = 0x66000000;

    private static boolean registered;
    private static Component currentLine = Component.empty();
    private static int lineTicksLeft;
    private static Component currentHint = Component.empty();
    /** 刚关闭按键设置界面的时间，用于忽略与关闭操作赛跑的重复打开包。 */
    private static long keybindsClosedAt;

    private TutorialClient() {
    }

    /** 在客户端入口调用一次。 */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        ClientPlayNetworking.registerGlobalReceiver(TutorialSubtitleS2CPayload.ID, (payload, context) ->
                context.client().execute(() -> receiveLine(payload.text(), payload.durationTicks())));
        ClientPlayNetworking.registerGlobalReceiver(TutorialHintS2CPayload.ID, (payload, context) ->
                context.client().execute(() -> currentHint = payload.text() == null ? Component.empty() : payload.text()));
        ClientPlayNetworking.registerGlobalReceiver(TutorialOpenKeybindsS2CPayload.ID, (payload, context) ->
                context.client().execute(TutorialClient::openKeybindScreen));

        ClientTickEvents.END_CLIENT_TICK.register(TutorialClient::tick);
        HudRenderCallback.EVENT.register((graphics, deltaTracker) -> render(graphics));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
    }

    private static void receiveLine(Component text, int durationTicks) {
        currentLine = text == null ? Component.empty() : text;
        lineTicksLeft = Math.max(1, durationTicks);
    }

    private static void openKeybindScreen() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) {
            return;
        }
        if (client.screen instanceof TutorialKeybindsScreen) {
            return;
        }
        // 服务端会在等待期间重复发送打开包；刚关闭界面时忽略 1.5 秒内到达的旧包
        if (System.currentTimeMillis() - keybindsClosedAt < 1500L) {
            return;
        }
        client.setScreen(new TutorialKeybindsScreen());
    }

    /** 按键设置界面关闭时调用，处理服务端重复打开包与关闭操作的竞态。 */
    public static void onKeybindsScreenClosed() {
        keybindsClosedAt = System.currentTimeMillis();
    }

    /** 玩家关闭了职业介绍界面。只在教程模式下通知服务端。 */
    public static void onRoleIntroClosed() {
        if (isTutorialRunning()) {
            ClientPlayNetworking.send(new TutorialRoleIntroClosedC2SPayload());
        }
    }

    public static void onInstinctEnabled() {
        if (isTutorialRunning()) {
            ClientPlayNetworking.send(new TutorialInstinctEnabledC2SPayload());
        }
    }

    private static boolean isTutorialRunning() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null || client.getConnection() == null) {
            return false;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(client.level);
        return game != null && game.isRunning()
                && game.getGameMode() != null
                && SREGameModes.TUTORIAL_MODE_ID.equals(game.getGameMode().identifier);
    }

    /** 当前是否正在显示教程字幕（用于暂时隐藏原版 actionbar，避免文字重叠）。 */
    public static boolean isLineActive() {
        return lineTicksLeft > 0 && currentLine != null && !currentLine.getString().isEmpty();
    }

    private static void tick(Minecraft client) {
        if (client.level == null || client.player == null) {
            clear();
            return;
        }
        // 常驻提示由服务端显式发送空文本清除；字幕则由自身计时结束。
        // 不在这里根据游戏模式强行清空，避免加入世界时组件同步比首个字幕包晚导致误清。
        if (lineTicksLeft > 0) {
            lineTicksLeft--;
        }
    }

    private static void render(GuiGraphics graphics) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null || client.options.hideGui) {
            return;
        }

        boolean showLine = lineTicksLeft > 0 && currentLine != null && !currentLine.getString().isEmpty();
        Component text = showLine ? currentLine : currentHint;
        if (text == null || text.getString().isEmpty()) {
            return;
        }

        Font font = client.font;
        int screenWidth = graphics.guiWidth();
        int screenHeight = graphics.guiHeight();

        float scale = BASE_FONT_SCALE;
        int textWidth = font.width(text);
        int maxWidth = Math.max(1, screenWidth - 40);
        if (textWidth > 0 && textWidth * scale > maxWidth) {
            scale = Math.max(0.6F, maxWidth / (float) textWidth);
        }
        int color = showLine ? LINE_COLOR : HINT_COLOR;

        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(screenWidth / 2.0F, screenHeight - 68.0F, 0.0F);
        pose.scale(scale, scale, 1.0F);

        int width = font.width(text);
        int left = -width / 2 - 2;
        graphics.fill(left, -2, left + width + 4, 9, BACKDROP_COLOR);
        graphics.drawCenteredString(font, text, 0, 0, color);

        pose.popPose();
    }

    public static void clear() {
        currentLine = Component.empty();
        lineTicksLeft = 0;
        currentHint = Component.empty();
        keybindsClosedAt = 0L;
    }
}
