package org.agmas.noellesroles.client.hud;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.client.screen.VintageTrainTicketTheme;
import org.agmas.noellesroles.cs2.network.MythicDropAnnounceS2CPayload;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Random;

/**
 * 全服神话饰品出货顶部特效横幅（持续 3 秒，含恭喜语句、抽出内容与彩带粒子特效）。
 * <p>
 * 纯 Fabric {@link HudRenderCallback} 实现，零 Mixin 侵入。
 * </p>
 */
@Environment(EnvType.CLIENT)
public final class MythicDropAnnounceOverlay {

    private static final long DURATION_MS = 3_000L;
    private static final int RIBBON_COUNT = 54;

    private static final int[] RIBBON_COLORS = {
            0xFFFFD84D, // 耀金
            0xFFFF4D5A, // 绯红
            0xFFFF9BD2, // 樱粉
            0xFF5CE1E6, // 冰青
            0xFF69F0AE, // 翠绿
            0xFFFFF3C4, // 象牙金
            0xFFC77DFF  // 紫晶
    };

    private record Ribbon(
            float startNormX,
            float vx,
            float vy,
            float gravity,
            float phase,
            float freq,
            float width,
            float height,
            int color
    ) {}

    private static final class ActiveBanner {
        final String playerName;
        final String rewardId;
        final String rewardDisplayName;
        final String crateDisplayName;
        final long startMs;
        final Ribbon[] ribbons;

        ActiveBanner(MythicDropAnnounceS2CPayload p, long startMs) {
            this.playerName = p.playerName();
            this.rewardId = p.rewardId();
            this.rewardDisplayName = p.rewardDisplayName();
            this.crateDisplayName = p.crateDisplayName();
            this.startMs = startMs;
            this.ribbons = generateRibbons(startMs ^ (playerName.hashCode() * 31L));
        }
    }

    private static final Deque<MythicDropAnnounceS2CPayload> QUEUE = new ArrayDeque<>();
    private static ActiveBanner active;
    private static boolean registered;

    private MythicDropAnnounceOverlay() {}

    public static void register() {
        if (registered) return;
        registered = true;
        HudRenderCallback.EVENT.register((graphics, deltaTracker) -> render(graphics));
    }

    public static void enqueue(MythicDropAnnounceS2CPayload payload) {
        if (payload == null) return;
        synchronized (QUEUE) {
            if (QUEUE.size() >= 12) {
                QUEUE.pollFirst();
            }
            QUEUE.addLast(payload);
        }
    }

    public static void clear() {
        synchronized (QUEUE) {
            QUEUE.clear();
            active = null;
        }
    }

    private static Ribbon[] generateRibbons(long seed) {
        Random rng = new Random(seed);
        Ribbon[] arr = new Ribbon[RIBBON_COUNT];
        for (int i = 0; i < RIBBON_COUNT; i++) {
            float normX = rng.nextFloat(); // 0..1 across banner span
            float vx = (rng.nextFloat() - 0.5f) * 95f;
            float vy = 18f + rng.nextFloat() * 58f;
            float gravity = 32f + rng.nextFloat() * 36f;
            float phase = rng.nextFloat() * Mth.TWO_PI;
            float freq = 3.2f + rng.nextFloat() * 4.5f;
            float w = 3.0f + rng.nextFloat() * 4.5f;
            float h = 2.0f + rng.nextFloat() * 3.0f;
            int color = RIBBON_COLORS[rng.nextInt(RIBBON_COLORS.length)];
            arr[i] = new Ribbon(normX, vx, vy, gravity, phase, freq, w, h, color);
        }
        return arr;
    }

    private static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options.hideGui) return;

        long now = System.currentTimeMillis();
        ActiveBanner current;
        synchronized (QUEUE) {
            if (active != null && (now - active.startMs) >= DURATION_MS) {
                active = null;
            }
            if (active == null && !QUEUE.isEmpty()) {
                active = new ActiveBanner(QUEUE.pollFirst(), now);
                playCelebrationSound(mc);
            }
            current = active;
        }
        if (current == null) return;

        float elapsedSec = (now - current.startMs) / 1000.0f;
        float totalSec = DURATION_MS / 1000.0f;
        float enter = Mth.clamp(elapsedSec / 0.30f, 0f, 1f);
        float exit = elapsedSec > (totalSec - 0.40f)
                ? Mth.clamp((totalSec - elapsedSec) / 0.40f, 0f, 1f)
                : 1.0f;
        float easedEnter = 1f - (1f - enter) * (1f - enter) * (1f - enter);
        float alpha = Mth.clamp(easedEnter * exit, 0f, 1f);
        if (alpha <= 0.02f) return;

        Font font = mc.font;
        int screenW = mc.getWindow().getGuiScaledWidth();

        String header = "✦ 恭喜！全服神话出货 ✦";
        String crateLabel = (current.crateDisplayName != null && !current.crateDisplayName.isEmpty())
                ? current.crateDisplayName : "补给箱";
        String body = "恭喜 " + current.playerName + " 从 " + crateLabel + " 开出了【" + current.rewardDisplayName + "】";
        String sub = "神话奇迹降临 · 全服同贺";

        int textW = Math.max(font.width(header), Math.max(font.width(body), font.width(sub)));
        int bannerW = Math.min(screenW - 24, Math.max(250, textW + 64));
        int bannerH = 48;
        int bx = (screenW - bannerW) / 2;
        int slideOffset = Math.round((1f - easedEnter) * -32f + (1f - exit) * -18f);
        int by = 22 + slideOffset;

        g.pose().pushPose();
        g.pose().translate(0f, 0f, 520f);

        // 1) 彩带特效（先于文字、围绕横幅向两侧与下方飘散）
        renderConfettiRibbons(g, current, bx, by, bannerW, bannerH, elapsedSec, alpha);

        // 2) 外层绯红金光晕与复古红黑底座
        int outerGlow = withAlpha(0xFFE83E3E, alpha * 0.35f);
        g.fill(bx - 4, by - 3, bx + bannerW + 4, by + bannerH + 3, outerGlow);

        int bgTop = withAlpha(0xFF2B0E14, alpha * 0.94f);
        int bgBot = withAlpha(0xFF17080D, alpha * 0.96f);
        g.fillGradient(bx, by, bx + bannerW, by + bannerH, bgTop, bgBot);

        // 3) 流光扫过动画
        float sweep = (elapsedSec * 0.9f) % 1.4f;
        if (sweep <= 1.0f) {
            int sx = bx + Math.round(sweep * (bannerW - 36));
            g.fill(sx, by + 2, sx + 36, by + bannerH - 2, withAlpha(0xFFFFE599, alpha * 0.16f));
        }

        // 4) 鎏金双边框 + 左右红金角饰
        int goldRim = withAlpha(0xFFFFD15C, alpha);
        int crimsonRim = withAlpha(0xFFFF4D5A, alpha * 0.85f);
        drawOutline(g, bx, by, bannerW, bannerH, goldRim);
        drawOutline(g, bx + 2, by + 2, bannerW - 4, bannerH - 4, crimsonRim);
        g.fill(bx + 1, by + 1, bx + 6, by + bannerH - 1, goldRim);
        g.fill(bx + bannerW - 6, by + 1, bx + bannerW - 1, by + bannerH - 1, goldRim);

        // 5) 左侧抽出物品图标框
        int iconBoxX = bx + 12;
        int iconBoxY = by + (bannerH - 26) / 2;
        g.fill(iconBoxX, iconBoxY, iconBoxX + 26, iconBoxY + 26, withAlpha(0xFF3E131B, alpha));
        drawOutline(g, iconBoxX, iconBoxY, 26, 26, goldRim);
        ItemStack iconStack = VintageTrainTicketTheme.resolveSafeSkinStack(current.rewardId);
        if (iconStack != null && !iconStack.isEmpty()) {
            g.renderFakeItem(iconStack, iconBoxX + 5, iconBoxY + 5);
        } else {
            g.drawCenteredString(font, "★", iconBoxX + 13, iconBoxY + 9, goldRim);
        }

        // 6) 居中恭喜文案与抽出内容
        int textCenterX = bx + 24 + (bannerW - 24) / 2;
        g.drawCenteredString(font, header, textCenterX, by + 7, withAlpha(0xFFFFE27A, alpha));
        g.drawCenteredString(font, body, textCenterX, by + 20, withAlpha(0xFFFFFFFF, alpha));
        g.drawCenteredString(font, sub, textCenterX, by + 33, withAlpha(0xFFFF9EA6, alpha));

        g.pose().popPose();
    }

    private static void renderConfettiRibbons(GuiGraphics g, ActiveBanner banner,
                                              int bx, int by, int bannerW, int bannerH,
                                              float t, float baseAlpha) {
        float lifeFade = Mth.clamp(1.0f - (t / (DURATION_MS / 1000.0f)) * 0.72f, 0.0f, 1.0f);
        float a = baseAlpha * lifeFade;
        if (a <= 0.04f) return;

        for (Ribbon r : banner.ribbons) {
            float sway = Mth.sin(t * r.freq() + r.phase()) * 14f;
            float rx = bx - 18 + r.startNormX() * (bannerW + 36) + r.vx() * t * 0.45f + sway;
            float ry = by + 4 + r.vy() * t + 0.5f * r.gravity() * t * t;
            // 模拟彩带翻转宽度变化
            float twist = 0.35f + 0.65f * Math.abs(Mth.cos(t * r.freq() * 1.3f + r.phase()));
            int rw = Math.max(2, Math.round(r.width() * twist));
            int rh = Math.max(2, Math.round(r.height()));
            int x0 = Math.round(rx);
            int y0 = Math.round(ry);
            int col = withAlpha(r.color(), a);
            g.fill(x0, y0, x0 + rw, y0 + rh, col);
        }
    }

    private static void playCelebrationSound(Minecraft mc) {
        if (mc.getSoundManager() == null) return;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(
                SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.15f, 0.65f));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(
                SoundEvents.PLAYER_LEVELUP, 1.35f, 0.45f));
    }

    private static void drawOutline(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }

    private static int withAlpha(int argb, float factor) {
        int baseA = (argb >>> 24) & 0xFF;
        if (baseA == 0) baseA = 0xFF;
        int outA = Mth.clamp(Math.round(baseA * factor), 0, 255);
        return (outA << 24) | (argb & 0x00FFFFFF);
    }
}
