package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.cs2.CS2SkinInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 复古列车 · CSGO 风格横向滚轮开箱动效界面。
 * <p>
 * 居中老式火车票检票台 + 上下流动黄铜轨道 + 节奏呼吸菱形信号灯 + 亚像素平滑缓动滚轮 +
 * 过卡机械拨针回弹音效 + 停止后品质光波粒子爆发与邮戳盖章揭晓动画。
 * </p>
 */
public class CS2CaseOpeningScreen extends Screen {

    private final List<CardData> cards = new ArrayList<>();
    private final int endCardIdx;
    private final int resultQuality;
    private final String resultSkinId;
    private final boolean isDuplicate;

    // 高帧率时间驱动滚动状态（告别 20tps 顿挫感）
    private long animStartMs = 0L;
    private static final float ROLL_DURATION_SEC = 4.6f;
    private float startScroll = 0f;
    private float targetScroll = 0f;
    private float currentScroll = 0f;
    private float lastScroll = 0f;
    private int lastPassedCardIdx = -1;

    // 拨针回弹与菱形灯脉冲
    private float needleSwing = 0f;
    private float lampFlash = 0f;

    // 揭晓阶段状态
    private boolean phaseDone = false;
    private long doneAtMs = 0L;
    private boolean stampSoundPlayed = false;
    private final List<SparkParticle> particles = new ArrayList<>();

    // 居中车票台布局
    private int panelX, panelY, panelW, panelH;
    private int viewportX, viewportY, viewportW, viewportH;
    private final int cardW = 62;
    private final int cardH = 68;
    private final int cardGap = 8;
    private int pointerX;

    private VintageTrainTicketTheme.TicketButton skipBtn;
    private VintageTrainTicketTheme.TicketButton returnBtn;

    public CS2CaseOpeningScreen(List<Integer> cardQualities, List<String> cardSkinIds,
                                int endCardIdx, int resultQuality, String resultSkinId,
                                boolean isDuplicate) {
        super(Component.literal("列车补给箱开启"));
        this.endCardIdx = endCardIdx;
        this.resultQuality = resultQuality;
        this.resultSkinId = resultSkinId;
        this.isDuplicate = isDuplicate;

        for (int i = 0; i < cardQualities.size(); i++) {
            cards.add(new CardData(cardQualities.get(i), cardSkinIds.get(i)));
        }
        // 确保指针落点卡片与服务端权威结果完全一致
        if (endCardIdx >= 0 && endCardIdx < cards.size()) {
            cards.set(endCardIdx, new CardData(resultQuality, resultSkinId));
        }
    }

    @Override
    protected void init() {
        super.init();

        panelW = Math.min(width - 24, 520);
        panelH = Math.min(height - 24, 290);
        if (panelW < 300) panelW = Math.max(240, width - 8);
        if (panelH < 200) panelH = Math.max(176, height - 8);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;

        viewportW = panelW - 36;
        viewportH = cardH + 26;
        viewportX = panelX + 18;
        viewportY = panelY + (panelH - viewportH) / 2 - 4;
        pointerX = viewportX + viewportW / 2;

        // 仅在首次 init 时初始化动画时钟与安全随机偏移（窗口缩放不重置进度）
        if (animStartMs == 0L) {
            animStartMs = System.currentTimeMillis();
            startScroll = 0f;
            Random rnd = new Random(System.nanoTime());
            // 在目标卡片内加入 ±22% 安全偏置，还原 CSGO“差一点过线”的刺激感且绝不越界
            float safeJitter = (rnd.nextFloat() * 2f - 1f) * (cardW * 0.22f);
            targetScroll = endCardIdx * (cardW + cardGap) + cardW / 2f + safeJitter;
            currentScroll = startScroll;
            lastScroll = startScroll;
        }

        skipBtn = new VintageTrainTicketTheme.TicketButton(
                panelX + panelW - 92, panelY + panelH - 30, 74, 18,
                Component.literal("跳过动画"),
                b -> skipToResult(),
                VintageTrainTicketTheme.ButtonStyle.BRASS);
        addRenderableWidget(skipBtn);

        returnBtn = new VintageTrainTicketTheme.TicketButton(
                panelX + panelW / 2 - 64, panelY + panelH - 30, 128, 19,
                Component.literal("收起凭证 · 返回仓库"),
                b -> closeToWarehouse(),
                VintageTrainTicketTheme.ButtonStyle.PRIMARY);
        returnBtn.visible = phaseDone;
        addRenderableWidget(returnBtn);
    }

    private void skipToResult() {
        if (phaseDone) return;
        currentScroll = targetScroll;
        finishRoll();
    }

    private void finishRoll() {
        if (phaseDone) return;
        phaseDone = true;
        doneAtMs = System.currentTimeMillis();
        CS2WarehouseScreen.isBoxOpening = false;
        if (skipBtn != null) skipBtn.visible = false;
        if (returnBtn != null) returnBtn.visible = true;

        // 触发开箱出货粒子与音效
        spawnRevealParticles();
        if (resultQuality >= 4) {
            Minecraft.getInstance().getSoundManager().play(
                    SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f));
        } else {
            Minecraft.getInstance().getSoundManager().play(
                    SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.15f, 1.0f));
        }
    }

    private void spawnRevealParticles() {
        particles.clear();
        Random rnd = new Random();
        int count = resultQuality >= 4 ? 46 : (resultQuality >= 2 ? 28 : 18);
        int qColor = VintageTrainTicketTheme.qualityColor(resultQuality);
        for (int i = 0; i < count; i++) {
            double angle = rnd.nextDouble() * Math.PI * 2.0;
            float speed = 45f + rnd.nextFloat() * (resultQuality >= 4 ? 145f : 95f);
            int color = (i % 3 == 0) ? VintageTrainTicketTheme.BRASS_BRIGHT
                    : ((i % 3 == 1) ? qColor : VintageTrainTicketTheme.INK_CREAM);
            particles.add(new SparkParticle(
                    (float) Math.cos(angle) * speed,
                    (float) Math.sin(angle) * speed - 24f,
                    color,
                    (i % 4 == 0) ? 3 : 2,
                    0.85f + rnd.nextFloat() * 0.75f
            ));
        }
    }

    private void closeToWarehouse() {
        CS2WarehouseScreen.isBoxOpening = false;
        if (minecraft != null) {
            minecraft.setScreen(new CS2WarehouseScreen());
        }
    }

    /** CSGO 风格非对称缓动曲线：迅猛起步 → 长时间平滑阻尼减速，尾部极其丝滑 */
    private static float csgoReelEase(float t) {
        t = Mth.clamp(t, 0f, 1f);
        if (t < 0.08f) {
            // 极短的加速起步段
            float u = t / 0.08f;
            return 0.045f * (u * u);
        }
        float u = (t - 0.08f) / 0.92f;
        // 1 - (1 - u)^4.2 带来极其真实的滚轮阻尼停转感
        float eased = 1.0f - (float) Math.pow(1.0 - u, 4.2);
        return 0.045f + 0.955f * eased;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        long nowMs = System.currentTimeMillis();
        float timeSec = VintageTrainTicketTheme.timeSeconds();

        // 推进滚轮动画
        if (!phaseDone) {
            float elapsed = (nowMs - animStartMs) / 1000.0f;
            float t = elapsed / ROLL_DURATION_SEC;
            lastScroll = currentScroll;
            currentScroll = Mth.lerp(csgoReelEase(t), startScroll, targetScroll);

            // 过卡检测：每经过一张卡片拨动黄铜指针 + 播放清脆机械咔哒音
            int stride = cardW + cardGap;
            int passedIdx = (int) Math.floor((currentScroll + cardGap * 0.5f) / stride);
            if (passedIdx > lastPassedCardIdx && passedIdx < cards.size()) {
                lastPassedCardIdx = passedIdx;
                needleSwing = 1.0f;
                lampFlash = 1.0f;
                float pitch = 1.25f - Mth.clamp(t * 0.45f, 0f, 0.45f);
                Minecraft.getInstance().getSoundManager().play(
                        SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), pitch, 0.55f));
            }

            if (t >= 1.0f) {
                currentScroll = targetScroll;
                finishRoll();
            }
        }

        // 指针与灯光阻尼回弹
        needleSwing *= 0.80f;
        lampFlash *= 0.84f;

        // 1. 暮色车厢背景
        VintageTrainTicketTheme.drawBackdrop(g, width, height, timeSec);

        // 高品质出货瞬间轻微震动
        int shakeX = 0;
        int shakeY = 0;
        if (phaseDone && resultQuality >= 4) {
            float since = (nowMs - doneAtMs) / 1000.0f;
            if (since < 0.35f) {
                float mag = (1.0f - since / 0.35f) * 3.5f;
                shakeX = Math.round(Mth.sin(since * 85f) * mag);
                shakeY = Math.round(Mth.cos(since * 72f) * mag);
            }
        }

        g.pose().pushPose();
        g.pose().translate(shakeX, shakeY, 0);

        // 2. 居中老式火车票检票台主体
        VintageTrainTicketTheme.drawTicketPanel(g, font, panelX, panelY, panelW, panelH, timeSec, false);

        // 顶部标题与信号灯
        renderHeader(g, timeSec);

        // 3. 滚轮轨道视窗（始终保留作底景，出货后略微压暗衬托纪念车票）
        renderReelViewport(g, timeSec);

        // 4. 揭晓仪式层（光波、粒子、弹出纪念车票、邮戳盖章）
        if (phaseDone) {
            renderRevealCeremony(g, nowMs, timeSec);
        }

        g.pose().popPose();

        // 按钮
        super.render(g, mouseX, mouseY, delta);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
    }

    private void renderHeader(GuiGraphics g, float timeSec) {
        int cx = panelX + panelW / 2;
        int ty = panelY + 16;
        String title = phaseDone ? "✦ 补给箱签收凭证 ✦" : "列车补给箱 · 正在验票拆封";
        g.drawCenteredString(font, title, cx, ty, VintageTrainTicketTheme.INK_DARK);

        // 顶部一排随速度交替点亮的复古菱形信号灯
        int lampCount = 7;
        int span = Math.min(panelW - 100, 260);
        int startX = cx - span / 2;
        int ly = panelY + 32;
        float speedNorm = Mth.clamp(Math.abs(currentScroll - lastScroll) / 24.0f, 0f, 1f);

        for (int i = 0; i < lampCount; i++) {
            int lx = startX + (span * i) / (lampCount - 1);
            boolean centerLamp = (i == lampCount / 2);
            float pulse;
            int col;
            if (phaseDone) {
                pulse = 0.7f + 0.3f * Mth.sin(timeSec * 5f + i);
                col = centerLamp ? VintageTrainTicketTheme.qualityColor(resultQuality) : VintageTrainTicketTheme.LAMP_AMBER;
            } else {
                float wave = Mth.sin(timeSec * (4f + speedNorm * 14f) - i * 0.9f);
                pulse = centerLamp ? (0.6f + lampFlash * 0.8f) : (0.35f + Math.max(0f, wave) * 0.65f);
                col = centerLamp ? VintageTrainTicketTheme.LAMP_RED : VintageTrainTicketTheme.LAMP_AMBER;
            }
            VintageTrainTicketTheme.drawDiamondLamp(g, lx, ly, centerLamp ? 4 : 3, col, pulse);
        }

        VintageTrainTicketTheme.drawPerforatedDividerHorizontal(g, panelX + 18, panelY + 42, panelW - 36);
    }

    private void renderReelViewport(GuiGraphics g, float timeSec) {
        // 深色复古胡桃木/暗铜检票槽
        g.fill(viewportX - 2, viewportY - 2, viewportX + viewportW + 2, viewportY + viewportH + 2,
                VintageTrainTicketTheme.BRASS_DARK);
        g.fillGradient(viewportX, viewportY, viewportX + viewportW, viewportY + viewportH, 0xFF2B2017, 0xFF1A130D);

        // 上下两条随滚轮同步移动枕木的动态黄铜轨道
        renderScrollingTrack(g, viewportX, viewportY + 2, viewportW, currentScroll);
        renderScrollingTrack(g, viewportX, viewportY + viewportH - 6, viewportW, currentScroll);

        // 裁剪到检票视窗内渲染卡片条
        g.enableScissor(viewportX, viewportY, viewportX + viewportW, viewportY + viewportH);

        int stripY = viewportY + (viewportH - cardH) / 2;
        int stride = cardW + cardGap;

        for (int i = 0; i < cards.size(); i++) {
            float cardCenterX = pointerX + (i * stride + cardW / 2f) - currentScroll;
            int cardX = Math.round(cardCenterX - cardW / 2f);
            if (cardX + cardW < viewportX - 16 || cardX > viewportX + viewportW + 16) continue;

            CardData card = cards.get(i);
            boolean isCenter = Math.abs(cardCenterX - pointerX) < cardW * 0.5f;
            boolean isWinner = (i == endCardIdx && phaseDone);
            int qColor = VintageTrainTicketTheme.qualityColor(card.quality);

            // 高品质卡片外发光
            if (card.quality >= 3 || isWinner) {
                int glowA = isWinner ? 110 : (35 + card.quality * 14);
                g.fill(cardX - 2, stripY - 2, cardX + cardW + 2, stripY + cardH + 2,
                        VintageTrainTicketTheme.withAlpha(qColor, glowA));
            }

            // 复古车票风格卡片底
            int bg = isWinner ? VintageTrainTicketTheme.PAPER_CARD_SELECTED
                    : (isCenter ? VintageTrainTicketTheme.PAPER_CARD_HOVER : VintageTrainTicketTheme.PAPER_CARD);
            g.fill(cardX, stripY, cardX + cardW, stripY + cardH, bg);

            // 左右小齿孔点
            g.fill(cardX, stripY + cardH / 2 - 2, cardX + 2, stripY + cardH / 2 + 2, 0xFF221811);
            g.fill(cardX + cardW - 2, stripY + cardH / 2 - 2, cardX + cardW, stripY + cardH / 2 + 2, 0xFF221811);

            // 品质顶/底金属色带 + 细框
            g.fill(cardX, stripY, cardX + cardW, stripY + 3, qColor);
            g.fill(cardX, stripY + cardH - 4, cardX + cardW, stripY + cardH, qColor);
            VintageTrainTicketTheme.drawOutline(g, cardX, stripY, cardW, cardH,
                    isCenter ? VintageTrainTicketTheme.BRASS_BRIGHT : VintageTrainTicketTheme.BRASS_MAIN);

            // 皮肤物品图标
            renderSkinIcon(g, card.skinId, cardX + (cardW - 36) / 2, stripY + 7, 36);

            // 底部精简名称
            String name = VintageTrainTicketTheme.clampText(font, CS2SkinInfo.getName(card.skinId), cardW - 6);
            g.drawString(font, name, cardX + (cardW - font.width(name)) / 2,
                    stripY + cardH - 14, VintageTrainTicketTheme.INK_DARK, false);
        }

        // 左右温暖暗角遮罩，聚焦中央指针（抬高 Z 轴，确保压在 3D 物品图标之上）
        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 220.0f);
        int vigW = Math.min(64, viewportW / 4);
        for (int s = 0; s < vigW; s += 2) {
            float ratio = 1.0f - (s / (float) vigW);
            int a = (int) (ratio * ratio * 190);
            int col = VintageTrainTicketTheme.withAlpha(0x0016100B, a);
            g.fill(viewportX + s, viewportY, viewportX + s + 2, viewportY + viewportH, col);
            g.fill(viewportX + viewportW - s - 2, viewportY, viewportX + viewportW - s, viewportY + viewportH, col);
        }
        g.pose().popPose();

        g.disableScissor();

        // 中央黄铜检票指针（过卡时产生机械摆动，抬高 Z 轴确保始终位于滚动卡片与 3D 物品前方）
        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 230.0f);
        renderBrassPointer(g);
        g.pose().popPose();

        // 视窗外黄铜描边
        VintageTrainTicketTheme.drawOutline(g, viewportX, viewportY, viewportW, viewportH,
                VintageTrainTicketTheme.BRASS_LIGHT);
    }

    private void renderScrollingTrack(GuiGraphics g, int x, int y, int w, float scroll) {
        g.fill(x, y, x + w, y + 1, VintageTrainTicketTheme.BRASS_MAIN);
        g.fill(x, y + 1, x + w, y + 2, VintageTrainTicketTheme.BRASS_BRIGHT);
        g.fill(x, y + 3, x + w, y + 4, VintageTrainTicketTheme.BRASS_DARK);
        int offset = ((int) scroll) % 14;
        if (offset < 0) offset += 14;
        for (int sx = x - offset; sx < x + w; sx += 14) {
            if (sx >= x && sx + 2 <= x + w) {
                g.fill(sx, y - 1, sx + 2, y + 5, 0xAA6B5031);
            }
        }
    }

    private void renderBrassPointer(GuiGraphics g) {
        int sway = Math.round(needleSwing * 3.0f);
        int top = viewportY - 6;
        int bottom = viewportY + viewportH + 6;

        // 细长朱红黄铜指针线
        g.fill(pointerX - 1, top + 6, pointerX + 2, bottom - 6, 0xCC9C3E32);
        g.fill(pointerX, top + 6, pointerX + 1, bottom - 6, VintageTrainTicketTheme.BRASS_BRIGHT);

        // 顶部菱形拨针（受过卡冲击微微右摆）
        int tx = pointerX + sway;
        VintageTrainTicketTheme.drawDiamondLamp(g, tx, top + 3, 5,
                VintageTrainTicketTheme.LAMP_RED, 0.7f + lampFlash * 0.8f);
        // 底部菱形锚点
        VintageTrainTicketTheme.drawDiamondLamp(g, pointerX, bottom - 3, 4,
                VintageTrainTicketTheme.LAMP_AMBER, 0.7f + lampFlash * 0.6f);
    }

    private void renderRevealCeremony(GuiGraphics g, long nowMs, float timeSec) {
        // 先冲刷底景滚轮缓冲，再将整个揭晓仪式层抬高到 Z=+320，
        // 彻底避免底景滚轮中的 3D 物品模型（默认渲染在 Z=150）穿透前景签收凭证弹窗与文字
        g.flush();
        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 320.0f);

        float elapsed = (nowMs - doneAtMs) / 1000.0f;
        float overlayAlpha = Mth.clamp(elapsed / 0.35f, 0f, 1f);
        int qColor = VintageTrainTicketTheme.qualityColor(resultQuality);
        int cx = panelX + panelW / 2;
        int cy = panelY + panelH / 2 - 12;

        // 压暗检票槽并叠加微暖品质晕光
        g.fill(panelX + 5, panelY + 43, panelX + panelW - 5, panelY + panelH - 36,
                VintageTrainTicketTheme.withAlpha(0x001E1610, (int) (overlayAlpha * 208)));

        // 1. 品质扩散光环波纹
        if (elapsed < 0.9f) {
            float waveT = elapsed / 0.9f;
            int rad = (int) (18 + VintageTrainTicketTheme.easeOutCubic(waveT) * 110);
            int wa = (int) ((1.0f - waveT) * (resultQuality >= 4 ? 170 : 120));
            drawRectHalo(g, cx, cy, rad, VintageTrainTicketTheme.withAlpha(qColor, wa));
            if (resultQuality >= 4 && elapsed > 0.12f) {
                float w2 = Mth.clamp((elapsed - 0.12f) / 0.8f, 0f, 1f);
                int rad2 = (int) (14 + VintageTrainTicketTheme.easeOutCubic(w2) * 130);
                int wa2 = (int) ((1.0f - w2) * 150);
                drawRectHalo(g, cx, cy, rad2, VintageTrainTicketTheme.withAlpha(VintageTrainTicketTheme.BRASS_BRIGHT, wa2));
            }
        }

        // 2. 放射粒子爆发
        for (SparkParticle p : particles) {
            if (elapsed > p.life) continue;
            float pt = elapsed / p.life;
            float px = cx + p.vx * elapsed;
            float py = cy + p.vy * elapsed + 48f * elapsed * elapsed;
            int a = (int) ((1.0f - pt) * 235);
            g.fill((int) px, (int) py, (int) px + p.size, (int) py + p.size,
                    VintageTrainTicketTheme.withAlpha(p.color, a));
        }

        // 3. 弹出纪念车票卡片（弹性缩放）
        float cardT = Mth.clamp(elapsed / 0.45f, 0f, 1f);
        float scale = 0.45f + 0.55f * VintageTrainTicketTheme.easeOutBack(cardT);
        int cw = Math.round(190 * scale);
        int ch = Math.round(132 * scale);
        int x = cx - cw / 2;
        int y = cy - ch / 2;

        // 品质外光晕
        int glowPulse = (int) (60 + 28 * Mth.sin(timeSec * 4.2f));
        g.fill(x - 4, y - 4, x + cw + 4, y + ch + 4, VintageTrainTicketTheme.withAlpha(qColor, glowPulse));

        // 纪念车票纸面
        g.fill(x, y, x + cw, y + ch, VintageTrainTicketTheme.PAPER_BASE);
        g.fill(x, y, x + cw, y + 4, qColor);
        g.fill(x, y + ch - 4, x + cw, y + ch, qColor);
        VintageTrainTicketTheme.drawOutline(g, x, y, cw, ch, VintageTrainTicketTheme.BRASS_MAIN);
        VintageTrainTicketTheme.drawOutline(g, x + 3, y + 6, cw - 6, ch - 12, VintageTrainTicketTheme.BRASS_LIGHT);

        if (cardT > 0.55f) {
            // 大号物品展示（轻微呼吸上下浮）
            int floatY = Math.round(Mth.sin(timeSec * 3.0f) * 2.0f);
            int iconSize = 48;
            renderSkinIcon(g, resultSkinId, cx - iconSize / 2, y + 14 + floatY, iconSize);

            // 皮肤名称 + 品质徽章 + 简介
            String skinName = CS2SkinInfo.getName(resultSkinId);
            g.drawCenteredString(font, VintageTrainTicketTheme.clampText(font, skinName, cw - 16),
                    cx, y + 70, VintageTrainTicketTheme.INK_DARK);

            String qLabel = "【" + VintageTrainTicketTheme.qualityName(resultQuality) + "】"
                    + (isDuplicate ? " · 重复收藏" : " · 全新入库");
            g.drawCenteredString(font, qLabel, cx, y + 85, qColor);

            String desc = CS2SkinInfo.getDescription(resultSkinId);
            if (desc != null && !desc.isEmpty()) {
                g.drawCenteredString(font, VintageTrainTicketTheme.clampText(font, desc, cw - 20),
                        cx, y + 101, VintageTrainTicketTheme.INK_MUTED);
            }
        }

        // 4. 邮戳砸落盖章动画（0.42s 后盖下）
        if (elapsed > 0.42f) {
            if (!stampSoundPlayed) {
                stampSoundPlayed = true;
                Minecraft.getInstance().getSoundManager().play(
                        SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 0.85f, 0.9f));
            }
            float st = Mth.clamp((elapsed - 0.42f) / 0.22f, 0f, 1f);
            float stampScale = 1.95f - 0.95f * VintageTrainTicketTheme.easeOutCubic(st);
            int stampAlpha = (int) (st * 205);
            String stampMain = isDuplicate ? "重复入库" : (resultQuality >= 4 ? "珍品签收" : "已签收");
            int stampCol = isDuplicate ? VintageTrainTicketTheme.STAMP_BROWN
                    : (resultQuality >= 4 ? VintageTrainTicketTheme.STAMP_CRIMSON : VintageTrainTicketTheme.STAMP_GREEN);
            VintageTrainTicketTheme.drawPostmark(g, font, x + cw - 30, y + 32, 20,
                    stampMain, "EXPRESS", VintageTrainTicketTheme.withAlpha(stampCol, stampAlpha), stampScale);
        }

        g.pose().popPose();
    }

    private static void drawRectHalo(GuiGraphics g, int cx, int cy, int r, int color) {
        g.fill(cx - r, cy - r, cx + r, cy - r + 2, color);
        g.fill(cx - r, cy + r - 2, cx + r, cy + r, color);
        g.fill(cx - r, cy - r, cx - r + 2, cy + r, color);
        g.fill(cx + r - 2, cy - r, cx + r, cy + r, color);
    }

    private void renderSkinIcon(GuiGraphics g, String skinId, int x, int y, int size) {
        if (VintageTrainTicketTheme.drawStickerReward(g, skinId, x, y, size)) return;
        ItemStack stack = VintageTrainTicketTheme.resolveSafeSkinStack(skinId);
        if (stack != null && !stack.isEmpty()) {
            float scale = size / 16f;
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(scale, scale, 1f);
            g.renderFakeItem(stack, 0, 0);
            g.pose().popPose();
        } else if (LootScreenUtils.hasPreviewTexture(skinId)) {
            var skinTex = LootScreenUtils.getItemResourceLocation(skinId);
            g.blit(skinTex, x, y, size, size, 0, 0, 16, 16, 16, 16);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button == 0) {
            if (!phaseDone) {
                skipToResult();
                return true;
            }
            if ((System.currentTimeMillis() - doneAtMs) > 650L) {
                closeToWarehouse();
                return true;
            }
        }
        return false;
    }

    @Override
    public void onClose() {
        closeToWarehouse();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        CS2WarehouseScreen.isBoxOpening = false;
        super.removed();
    }

    private static class CardData {
        final int quality;
        final String skinId;

        CardData(int quality, String skinId) {
            this.quality = quality;
            this.skinId = skinId;
        }
    }

    private static class SparkParticle {
        final float vx, vy;
        final int color;
        final int size;
        final float life;

        SparkParticle(float vx, float vy, int color, int size, float life) {
            this.vx = vx;
            this.vy = vy;
            this.color = color;
            this.size = size;
            this.life = life;
        }
    }
}
