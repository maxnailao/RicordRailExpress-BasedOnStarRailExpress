package io.wifi.starrailexpress.client.gui;

import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaIdentityClient;
import com.mojang.blaze3d.systems.RenderSystem;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.event.AllowNameRender;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.network.original.SpectatorInspectDataS2CPayload;
import io.wifi.starrailexpress.network.original.SpectatorInspectTargetC2SPayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 旁观者准星检视 HUD：
 * 旁观玩家将准星指向存活玩家时，在屏幕中下方以复古暗金卡片展示目标剩余金币与物品栏（快捷栏 + 背包非空物品）。
 * 当存在阴谋家/殉道者/未参与等死亡惩罚或双重人格未死透阻挡时自动失效并清空缓存。
 */
@Environment(EnvType.CLIENT)
public final class SpectatorTargetInspectorHud {
    private static final float INSPECT_RANGE = 8.0F;
    private static final int REFRESH_INTERVAL_TICKS = 4;
    private static final float FADE_IN_SEC = 0.12F;
    private static final float FADE_OUT_SEC = 0.11F;

    private static final int SLOT_SIZE = 18;
    private static final int SLOT_GAP = 2;
    private static final int PAD_X = 8;
    private static final int PAD_Y = 6;
    private static final int HEADER_H = 15;

    private static boolean registered = false;
    private static int tickCounter = 0;

    @Nullable
    private static UUID aimedTargetUuid = null;
    @Nullable
    private static UUID lastRequestedUuid = null;

    // 最近收到的服务端快照
    private static boolean hasData = false;
    @Nullable
    private static UUID dataTargetUuid = null;
    private static int balance = 0;
    private static int selectedSlot = -1;
    private static List<ItemStack> hotbar = List.of();
    private static List<ItemStack> extraItems = List.of();

    // 淡入/淡出动画状态
    private static float visibility = 0.0F;
    private static long lastFrameNanos = 0L;

    private SpectatorTargetInspectorHud() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        ClientPlayNetworking.registerGlobalReceiver(SpectatorInspectDataS2CPayload.TYPE, (payload, context) ->
                context.client().execute(() -> applyPayload(payload)));
        ClientTickEvents.END_CLIENT_TICK.register(SpectatorTargetInspectorHud::onClientTick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clearAll());
    }

    private static void applyPayload(SpectatorInspectDataS2CPayload payload) {
        if (!payload.valid() || payload.targetUuid() == null) {
            clearData();
            return;
        }
        // 忽略已过期目标的迟到包
        if (!payload.targetUuid().equals(aimedTargetUuid)) {
            return;
        }
        hasData = true;
        dataTargetUuid = payload.targetUuid();
        balance = payload.balance();
        selectedSlot = payload.selectedSlot();
        hotbar = payload.hotbar();
        extraItems = payload.extraItems();
    }

    private static void onClientTick(Minecraft client) {
        LocalPlayer self = client.player;
        if (self == null || client.level == null || client.options.hideGui || client.screen != null) {
            setAimedTarget(null);
            return;
        }
        // 若被锁定到他人视角（如流式观战/相机限制），不重复弹检视条
        if (client.getCameraEntity() != null && client.getCameraEntity() != self) {
            setAimedTarget(null);
            return;
        }
        // 必须是旁观者且未被阴谋家/死亡惩罚/双重人格阻挡
        if (SpectatorInspectTargetC2SPayload.isSpectatorInspectBlocked(self)) {
            clearAll();
            return;
        }

        Player target = findAimedSurvivalPlayer(self);
        UUID nextUuid = target == null ? null : target.getUUID();
        boolean changed = !Objects.equals(nextUuid, aimedTargetUuid);
        setAimedTarget(nextUuid);

        if (nextUuid != null) {
            tickCounter++;
            if (changed || tickCounter >= REFRESH_INTERVAL_TICKS) {
                tickCounter = 0;
                sendRequest(nextUuid);
            }
        } else {
            tickCounter = 0;
        }
    }

    private static void setAimedTarget(@Nullable UUID nextUuid) {
        if (!Objects.equals(aimedTargetUuid, nextUuid)) {
            aimedTargetUuid = nextUuid;
            if (nextUuid == null) {
                if (lastRequestedUuid != null) {
                    sendRequest(null);
                }
            } else if (!nextUuid.equals(dataTargetUuid)) {
                // 切换到新目标时先清旧快照，避免错显示上一个人的余额/物品
                clearData();
            }
        }
    }

    private static void sendRequest(@Nullable UUID targetUuid) {
        lastRequestedUuid = targetUuid;
        if (ClientPlayNetworking.canSend(SpectatorInspectTargetC2SPayload.TYPE)) {
            ClientPlayNetworking.send(new SpectatorInspectTargetC2SPayload(targetUuid));
        }
    }

    @Nullable
    private static Player findAimedSurvivalPlayer(LocalPlayer self) {
        if (!(ProjectileUtil.getHitResultOnViewVector(self,
                entity -> entity instanceof Player p && p != self && GameUtils.isPlayerAliveAndSurvival(p),
                INSPECT_RANGE) instanceof EntityHitResult hit)) {
            return null;
        }
        if (!(hit.getEntity() instanceof Player target)) {
            return null;
        }
        if (!AllowNameRender.EVENT.invoker().allowRenderName(target)) {
            return null;
        }
        // 同步尊重渡鸦狩猎隐藏名牌等规则
        if (RoleUtils.isPlayerTheJob(target, ModRoles.RAVEN)
                && ModComponents.RAVEN.get(target).isHunting()) {
            return null;
        }
        return target;
    }

    public static void renderHud(GuiGraphics graphics) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer self = client.player;
        if (self == null || client.level == null || client.options.hideGui || client.screen != null) {
            visibility = 0.0F;
            return;
        }
        // 实时再次兜底检查阴谋家等阻挡，触发瞬间立刻隐藏不留淡出残影
        if (SpectatorInspectTargetC2SPayload.isSpectatorInspectBlocked(self)) {
            clearAll();
            return;
        }

        boolean shouldShow = aimedTargetUuid != null && hasData && aimedTargetUuid.equals(dataTargetUuid);
        advanceVisibility(shouldShow);
        if (visibility <= 0.01F || !hasData || dataTargetUuid == null) {
            return;
        }

        Player target = client.level.getPlayerByUUID(dataTargetUuid);
        if (target == null || !GameUtils.isPlayerAliveAndSurvival(target)) {
            visibility = 0.0F;
            clearData();
            return;
        }

        Font font = client.font;
        int sw = client.getWindow().getGuiScaledWidth();
        int sh = client.getWindow().getGuiScaledHeight();

        int hotbarRowW = SpectatorInspectDataS2CPayload.HOTBAR_SLOTS * SLOT_SIZE
                + (SpectatorInspectDataS2CPayload.HOTBAR_SLOTS - 1) * SLOT_GAP;
        boolean showExtra = hasAnyExtraItem();
        int panelW = hotbarRowW + PAD_X * 2;
        int panelH = PAD_Y + HEADER_H + 5 + SLOT_SIZE + (showExtra ? (7 + SLOT_SIZE) : 0) + PAD_Y;

        float eased = easeOutCubic(visibility);
        int slideY = Math.round((1.0F - eased) * 5.0F);
        int panelX = (sw - panelW) / 2;
        // 放在准星名牌（RoleNameRenderer）下方，且不与底部快捷栏/提示重叠
        int idealY = sh / 2 + 64;
        int maxY = Math.max(24, sh - panelH - 42);
        int panelY = Math.min(idealY, maxY) + slideY;

        float alpha = Mth.clamp(eased, 0.0F, 1.0F);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);

        var form = CharaIdentityClient.inspectorState(target);
        boolean fallen = form != null && form.lv() >= 2;
        // 1. 柔和外阴影 + 深曜石磨砂底板
        graphics.fill(panelX - 2, panelY - 2, panelX + panelW + 2, panelY + panelH + 2, withAlpha(0x45000000, alpha));
        graphics.fill(panelX, panelY, panelX + panelW, panelY + panelH, withAlpha(fallen ? 0xE4090407 : 0xD013161E, alpha));
        // 顶部暗金渐变高光条
        graphics.fillGradient(panelX + 1, panelY + 1, panelX + panelW - 1, panelY + HEADER_H + 5,
                withAlpha(fallen ? 0x38C81228 : 0x30C89B42, alpha), withAlpha(0x0513161E, alpha));

        // 精致外框 + 内细线 + 四角黄铜铆钉点
        int outerBorder = withAlpha(fallen ? 0xE0FF263E : 0xC8B89046, alpha);
        int innerBorder = withAlpha(0x38FFFFFF, alpha);
        graphics.renderOutline(panelX, panelY, panelW, panelH, outerBorder);
        graphics.renderOutline(panelX + 1, panelY + 1, panelW - 2, panelH - 2, innerBorder);
        int rivet = withAlpha(0xFFE6C275, alpha);
        graphics.fill(panelX + 2, panelY + 2, panelX + 4, panelY + 4, rivet);
        graphics.fill(panelX + panelW - 4, panelY + 2, panelX + panelW - 2, panelY + 4, rivet);
        graphics.fill(panelX + 2, panelY + panelH - 4, panelX + 4, panelY + panelH - 2, rivet);
        graphics.fill(panelX + panelW - 4, panelY + panelH - 4, panelX + panelW - 2, panelY + panelH - 2, rivet);

        // 2. 顶部信息栏：左侧职业色圆点 + 玩家名，右侧金币徽章
        int headerY = panelY + PAD_Y;
        SRERole role = SREClient.gameComponent == null ? null : SREClient.gameComponent.getRole(target);
        int dotColor = (form != null ? (fallen ? 0xFF263E : 0xFFDA69) : role != null ? (role.color() & 0xFFFFFF) : 0xD8C090) | (Math.round(255 * alpha) << 24);
        graphics.fill(panelX + PAD_X, headerY + 3, panelX + PAD_X + 4, headerY + 7, dotColor);

        String coinStr = form != null ? "HP " + form.hp() + "/" + form.maxHp() : balance + "\uE781";
        int coinTextW = font.width(coinStr);
        int coinPillW = coinTextW + 10;
        int coinPillX = panelX + panelW - PAD_X - coinPillW;
        int coinPillY = headerY - 1;
        int coinPillH = 12;

        // 金币胶囊底框
        graphics.fill(coinPillX, coinPillY, coinPillX + coinPillW, coinPillY + coinPillH, withAlpha(fallen ? 0x903A0610 : 0x9033240B, alpha));
        graphics.renderOutline(coinPillX, coinPillY, coinPillW, coinPillH, withAlpha(fallen ? 0xB8FF263E : 0xB8E0B453, alpha));
        graphics.drawString(font, Component.literal(coinStr), coinPillX + 5, coinPillY + 2,
                withAlpha(fallen ? 0xFFFF8264 : 0xFFFFDA6B, alpha), true);

        // 玩家名（自动裁剪避免撞上右侧金币胶囊）
        int nameX = panelX + PAD_X + 8;
        int maxNameW = Math.max(24, coinPillX - nameX - 6);
        var shownName = form == null ? target.getName() : CharaIdentityClient.inspectorName(target);
        graphics.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(shownName, maxNameW)),
                nameX + CharaIdentityClient.nameOffset(target), headerY + 1, withAlpha(0xFFF3EAD8, alpha), true);

        // 标题与物品栏之间的细铜分隔线
        int dividerY = panelY + PAD_Y + HEADER_H;
        graphics.fill(panelX + PAD_X, dividerY, panelX + panelW - PAD_X, dividerY + 1, withAlpha(0x55C89B42, alpha));

        // 3. 快捷栏 9 格
        int hotbarY = dividerY + 4;
        int slotsStartX = panelX + PAD_X;
        for (int i = 0; i < SpectatorInspectDataS2CPayload.HOTBAR_SLOTS; i++) {
            int sx = slotsStartX + i * (SLOT_SIZE + SLOT_GAP);
            boolean isSelected = (i == selectedSlot);
            ItemStack stack = i < hotbar.size() ? hotbar.get(i) : ItemStack.EMPTY;
            renderSlot(graphics, font, sx, hotbarY, stack, isSelected, alpha);
        }

        // 4. 背包 / 副手非空物品行（仅在有物品时自动展开）
        if (showExtra) {
            int extraDivY = hotbarY + SLOT_SIZE + 3;
            graphics.fill(panelX + PAD_X, extraDivY, panelX + panelW - PAD_X, extraDivY + 1, withAlpha(0x30FFFFFF, alpha));
            int extraY = extraDivY + 3;
            int count = Math.min(extraItems.size(), SpectatorInspectDataS2CPayload.MAX_EXTRA_SLOTS);
            for (int i = 0; i < count; i++) {
                int sx = slotsStartX + i * (SLOT_SIZE + SLOT_GAP);
                renderSlot(graphics, font, sx, extraY, extraItems.get(i), false, alpha);
            }
        }

        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
    }

    private static void renderSlot(GuiGraphics graphics, Font font, int x, int y,
            ItemStack stack, boolean selected, float alpha) {
        int bg = selected ? withAlpha(0xA03E2E10, alpha) : withAlpha(0x901C202B, alpha);
        int border = selected ? withAlpha(0xFFF0C65B, alpha) : withAlpha(0x666E788C, alpha);
        graphics.fill(x, y, x + SLOT_SIZE, y + SLOT_SIZE, bg);
        graphics.renderOutline(x, y, SLOT_SIZE, SLOT_SIZE, border);
        if (selected) {
            // 选中槽位顶部亮金指示条
            graphics.fill(x + 2, y - 1, x + SLOT_SIZE - 2, y, withAlpha(0xFFFFE28A, alpha));
        }

        if (!stack.isEmpty() && alpha > 0.15F) {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            graphics.renderItem(stack, x + 1, y + 1);
            graphics.renderItemDecorations(font, stack, x + 1, y + 1);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
        }
    }

    private static boolean hasAnyExtraItem() {
        if (extraItems == null || extraItems.isEmpty()) {
            return false;
        }
        for (ItemStack stack : extraItems) {
            if (stack != null && !stack.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static void advanceVisibility(boolean targetVisible) {
        long now = System.nanoTime();
        if (lastFrameNanos == 0L) {
            lastFrameNanos = now;
            return;
        }
        float dt = Math.min((now - lastFrameNanos) / 1_000_000_000.0F, 0.05F);
        lastFrameNanos = now;
        if (targetVisible) {
            visibility = Math.min(1.0F, visibility + dt / FADE_IN_SEC);
        } else {
            visibility = Math.max(0.0F, visibility - dt / FADE_OUT_SEC);
            if (visibility <= 0.001F && aimedTargetUuid == null) {
                clearData();
            }
        }
    }

    private static float easeOutCubic(float t) {
        float inv = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
        return 1.0F - inv * inv * inv;
    }

    private static int withAlpha(int argb, float alpha) {
        int a = Mth.clamp(Math.round(((argb >>> 24) & 0xFF) * Mth.clamp(alpha, 0.0F, 1.0F)), 0, 255);
        return (a << 24) | (argb & 0x00FFFFFF);
    }

    private static String clampText(Font font, String text, int maxWidth) {
        if (text == null || font.width(text) <= maxWidth) {
            return text == null ? "" : text;
        }
        String ellipsis = "…";
        int ew = font.width(ellipsis);
        return font.plainSubstrByWidth(text, Math.max(0, maxWidth - ew)) + ellipsis;
    }

    private static void clearData() {
        hasData = false;
        dataTargetUuid = null;
        balance = 0;
        selectedSlot = -1;
        hotbar = List.of();
        extraItems = List.of();
    }

    public static void clearAll() {
        aimedTargetUuid = null;
        lastRequestedUuid = null;
        tickCounter = 0;
        visibility = 0.0F;
        lastFrameNanos = 0L;
        clearData();
    }
}
