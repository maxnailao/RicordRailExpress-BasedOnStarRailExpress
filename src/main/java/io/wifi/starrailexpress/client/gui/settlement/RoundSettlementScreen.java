package io.wifi.starrailexpress.client.gui.settlement;

import com.mojang.blaze3d.vertex.BufferBuilder;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.RoundTextRenderer;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapIntroClientCache;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics;
import io.wifi.starrailexpress.client.ui.CinemaSculptAssets;
import io.wifi.starrailexpress.client.ui.RoleFlagRenderer;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.content.vote.client.VoteModePresentation;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.MapDisplayInfo;
import io.wifi.starrailexpress.network.original.RoundSettlementSnapshotPayload;
import io.wifi.starrailexpress.network.original.RoundSettlementSnapshotPayload.HighlightAward;
import io.wifi.starrailexpress.network.original.RoundSettlementSnapshotPayload.PlayerEntry;
import io.wifi.starrailexpress.network.original.RoundSettlementSnapshotPayload.TimelineEntry;
import net.exmo.sre.loading.CinemaUiBridge;
import net.exmo.sre.loading.CinemaUiBridge.FrameClock;
import net.exmo.sre.loading.CinemaUiBridge.Spring;
import net.exmo.sre.loading.CinemaUiBridge.SpriteId;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * <b>对局三幕纯 2D 谢幕剧场与全员花名册（午夜特快 · 曜石黄铜高工艺）</b>。
 *
 * <ul>
 * <li><b>第一幕（0~1.85s）</b>：宽银幕垂落、阵营主题微粒、Skija 3× 燕尾丝绒挂旗承载 4× 胜方旗帜、
 * 高清剧场胜负大字扫光、个人胜利/败北熔融滴蜡火漆印章与钢琴终曲；</li>
 * <li><b>第二幕（1.85~3.50s，有 MVP 时上演）</b>：斜向 OpenGL 体积聚光灯束 + Skija 3× 八角雕花肖像画框 +
 * 3× MVP 侧挂燕尾丝绒职业旗帜 + 鎏金高光统计；</li>
 * <li><b>第三幕（14s 自动收起，交互或按住 Tab 自动暂停，ESC 随时退场）</b>：
 * 顶栏 MVP 迷你票据与 3 枚 Skija 高光铜勋章 + 主舞台双页签「全员谢幕（阵营分组头像票卡 + 2× 角色旗帜 + 阵亡旧照红墨划痕）」
 * 与「航行电报（垂直黄铜电报轨 + 双方 1× 角色旗帜对峙时间线）」。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class RoundSettlementScreen extends Screen {

    private static final float ACT1_DURATION = 1.85F;
    private static final float ACT2_DURATION = 1.65F;
    private static final float AUTO_CLOSE_SECONDS = 14.0F;

    private enum Act {
        ACT1_BANNER,
        ACT2_MVP,
        ACT3_MANIFEST
    }

    private enum Tab {
        CAST,
        TELEGRAPH
    }

    private RoundSettlementSnapshotPayload snapshot;
    private final FrameClock clock = new FrameClock();
    private final Spring pennantSpring = new Spring(0.0F, 210.0F, 18.0F);
    private final Spring sealSpring = new Spring(0.0F, 320.0F, 17.0F);
    private final Spring mvpSpring = new Spring(0.0F, 220.0F, 18.0F);

    private Act act = Act.ACT1_BANNER;
    private Tab activeTab = Tab.CAST;
    private float actElapsed;
    private float totalTime;
    private float autoCloseRemaining = AUTO_CLOSE_SECONDS;
    private long lastAutoCloseNanos;
    private boolean autoClosePaused;
    private boolean tabKeyHeld;
    private boolean soundPlayed;

    private float scrollY;
    private float scrollTargetY;
    private float maxScrollY;

    // 预计算的展示文本、主题色与分组
    private GameUtils.WinStatus winStatus = GameUtils.WinStatus.NONE;
    private String headlineText = "";
    private String subtitleText = "";
    private int factionAccent = SRETheme.GOLD;
    private int factionGlow = SRETheme.GILT;
    private ResourceLocation winFlagSprite;
    private boolean localPlayerWon;
    @Nullable
    private PlayerEntry mvpEntry;
    private final List<FactionGroup> factionGroups = new ArrayList<>();

    // 第三幕交互热区（每帧更新）
    private int tabCastX, tabCastY, tabCastW, tabCastH;
    private int tabTeleX, tabTeleY, tabTeleW, tabTeleH;
    private int closeBtnX, closeBtnY, closeBtnW, closeBtnH;
    private int listViewTop, listViewBottom;

    public RoundSettlementScreen(RoundSettlementSnapshotPayload snapshot) {
        super(Component.translatable("gui.sre.settlement.title"));
        this.snapshot = snapshot;
        rebuildDerivedData();
    }

    /** 服务端快照稍晚到达时热更新本屏数据，无需闪烁重建界面。 */
    public void applySnapshot(RoundSettlementSnapshotPayload fresh) {
        if (fresh == null) {
            return;
        }
        this.snapshot = fresh;
        rebuildDerivedData();
    }

    @Override
    protected void init() {
        super.init();
        rebuildDerivedData();
        if (!CinemaUiBridge.motionEnabled()) {
            // 低动效直达总览，同时保持 14 秒自动关闭倒计时正常运转（切勿永久暂停！）
            enterAct3(false);
        } else if (act == Act.ACT1_BANNER && actElapsed == 0.0F) {
            pennantSpring.snap(0.0F);
            sealSpring.snap(0.0F);
        }
        playEndPianoOnce();
    }

    private void playEndPianoOnce() {
        if (soundPlayed || minecraft == null) {
            return;
        }
        soundPlayed = true;
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(
                localPlayerWon ? TMMSounds.UI_PIANO_WIN : TMMSounds.UI_PIANO_LOSE, 1.0F, 0.85F));
    }

    @Override
    public void removed() {
        RoundSettlementClient.onScreenClosed();
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // 全屏自绘 2D 影院背景，禁止原版模糊遮罩
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float dt = clock.tick();
        totalTime += dt;
        actElapsed += dt;

        advanceActs(dt);
        renderTheaterBackdrop(g, dt);

        super.render(g, mouseX, mouseY, partialTick);

        switch (act) {
            case ACT1_BANNER -> renderAct1Banner(g, dt);
            case ACT2_MVP -> renderAct2Mvp(g, dt);
            case ACT3_MANIFEST -> renderAct3Manifest(g, mouseX, mouseY, dt);
        }
    }

    private void advanceActs(float dt) {
        if (act == Act.ACT1_BANNER && actElapsed >= ACT1_DURATION) {
            if (mvpEntry != null) {
                act = Act.ACT2_MVP;
                actElapsed = 0.0F;
                mvpSpring.snap(0.0F);
                playClick(1.12F);
            } else {
                enterAct3(false);
            }
        } else if (act == Act.ACT2_MVP && actElapsed >= ACT2_DURATION) {
            enterAct3(false);
        } else if (act == Act.ACT3_MANIFEST) {
            long nowNanos = System.nanoTime();
            float realDt = lastAutoCloseNanos == 0L ? dt : Mth.clamp((nowNanos - lastAutoCloseNanos) / 1_000_000_000.0F, 0.0F, 0.5F);
            lastAutoCloseNanos = nowNanos;
            boolean tabHeld = isTabPauseHeld();
            if (!autoClosePaused && !tabHeld) {
                autoCloseRemaining -= realDt;
                if (autoCloseRemaining <= 0.0F && minecraft != null) {
                    minecraft.setScreen(null);
                }
            }
        }
    }

    private boolean isTabPauseHeld() {
        if (tabKeyHeld) {
            return true;
        }
        if (minecraft == null || minecraft.getWindow() == null) {
            return false;
        }
        long window = minecraft.getWindow().getWindow();
        if (GLFW.glfwGetKey(window, GLFW.GLFW_KEY_TAB) == GLFW.GLFW_PRESS) {
            return true;
        }
        return minecraft.options != null && minecraft.options.keyPlayerList.isDown();
    }

    private void enterAct3(boolean pauseAutoClose) {
        act = Act.ACT3_MANIFEST;
        actElapsed = 0.0F;
        autoCloseRemaining = AUTO_CLOSE_SECONDS;
        lastAutoCloseNanos = System.nanoTime();
        if (pauseAutoClose) {
            autoClosePaused = true;
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 共享 2D 剧场底幕与阵营主题氛围粒子
    // ══════════════════════════════════════════════════════════════════

    private void renderTheaterBackdrop(GuiGraphics g, float dt) {
        int topCol = SRETheme.blendColors(0xFF0A0910, factionAccent, 0.14F);
        int botCol = 0xFF06060B;
        g.fillGradient(0, 0, width, height, topCol, botCol);

        float pulse = CinemaUiBridge.motionEnabled() ? (0.88F + 0.12F * Mth.sin(totalTime * 1.4F)) : 1.0F;
        CinemaUiBridge.fillRadialGlow(g, width * 0.5F, height * 0.34F, width * 0.48F, height * 0.44F,
                SRETheme.withAlpha(factionGlow, 0.22F * pulse), SRETheme.withAlpha(factionGlow, 0.0F), true);

        // 缓慢旋转的远景铁路星盘水印
        float spin = CinemaUiBridge.motionEnabled() ? totalTime * 5.0F : 0.0F;
        int dial = Mth.clamp(Math.min(width, height) - 40, 160, 320);
        CinemaUiBridge.drawSpinningSprite(g, SpriteId.OUTER_DIAL, width / 2, height / 2,
                dial, spin, SRETheme.withAlpha(factionAccent, 0.10F));

        // 阵营氛围微粒（乘客暖金星屑 / 杀手绯红烬火 / 中立琥珀星光）
        BufferBuilder buf = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        boolean rise = (winStatus == GameUtils.WinStatus.KILLERS || winStatus == GameUtils.WinStatus.LOOSE_END);
        for (int i = 0; i < 32; i++) {
            float seed = i * 0.6180339F;
            float phase = (totalTime * (0.09F + (i % 6) * 0.025F) + seed * 11.7F) % 1.0F;
            float px = ((seed * 19.3F) % 1.0F) * width + Mth.sin(totalTime * 1.1F + i) * 14.0F;
            float py = rise ? (height - phase * (height + 30) + 15) : (phase * (height + 30) - 15);
            float pr = 1.1F + (i % 3) * 0.7F;
            int col = (i % 3 == 0) ? SRETheme.GILT : factionGlow;
            CinemaUiBridge.putDiamond(buf, m, px, py, pr, SRETheme.withAlpha(col, 0.20F + (i % 4) * 0.08F));
        }
        CinemaUiBridge.finishBatch(buf, true);

        CinemaUiBridge.drawCinemaVignette(g, width, height, 0.80F);
    }

    // ══════════════════════════════════════════════════════════════════
    // 第一幕：胜方 4× 燕尾丝绒挂旗垂降 + 中心展开大字 + 个人火漆印
    // ══════════════════════════════════════════════════════════════════

    private void renderAct1Banner(GuiGraphics g, float dt) {
        float letterbox = SRETheme.easeOutCubic(Math.min(1.0F, actElapsed / 0.42F));
        CinemaUiBridge.drawLetterbox(g, letterbox * 0.90F);

        float drop = CinemaUiBridge.motionEnabled() ? pennantSpring.step(1.0F, dt) : 1.0F;
        float cx = width * 0.5F;
        int flagScale = height < 280 ? 3 : 4;
        float pennantCy = height * 0.34F - (1.0F - drop) * 90.0F;

        // 背后双旋转星环与强光晕
        CinemaUiBridge.fillRadialGlow(g, cx, pennantCy, 130.0F, 120.0F,
                SRETheme.withAlpha(factionGlow, 0.34F * Mth.clamp(drop, 0.0F, 1.0F)),
                SRETheme.withAlpha(factionGlow, 0.0F), true);
        CinemaUiBridge.drawSpinningSprite(g, SpriteId.OUTER_DIAL, Math.round(cx), Math.round(pennantCy),
                172, totalTime * 12.0F, SRETheme.withAlpha(factionAccent, 0.36F * Mth.clamp(drop, 0.0F, 1.0F)));
        CinemaUiBridge.drawSpinningSprite(g, SpriteId.INNER_DIAL, Math.round(cx), Math.round(pennantCy),
                128, -totalTime * 18.0F, SRETheme.withAlpha(SRETheme.GILT, 0.28F * Mth.clamp(drop, 0.0F, 1.0F)));

        // Skija 3× 燕尾丝绒黄铜挂旗 + 4× 胜方专属像素旗帜！
        RoleFlagRenderer.drawVelvetPennantFlag(g, winFlagSprite, cx, pennantCy, flagScale,
                factionAccent, Mth.clamp(drop, 0.0F, 1.0F), false, 0.0F);

        // 中心向两侧拉开的剧场大字标题
        float textIn = SRETheme.easeOutCubic(Mth.clamp((actElapsed - 0.24F) / 0.48F, 0.0F, 1.0F));
        int titleY = Math.round(pennantCy + (flagScale * 17) * 0.92F + 26.0F);
        int headlineSize = width >= 540 ? 28 : 22;
        if (textIn > 0.02F) {
            int revealHalf = Math.max(12, Math.round((width * 0.44F) * textIn));
            g.enableScissor(Math.round(cx) - revealHalf, titleY - 12, Math.round(cx) + revealHalf, titleY + headlineSize + 24);
            CinemaUiBridge.drawHeadline(g, headlineText, Math.round(cx), titleY, headlineSize, width - 64,
                    SRETheme.withAlpha(SRETheme.IVORY, textIn), false);
            float glintT = Mth.clamp((actElapsed - 0.55F) / 0.85F, 0.0F, 1.0F);
            if (glintT > 0.01F && glintT < 0.99F) {
                CinemaUiBridge.drawHeadlineGlint(g, headlineText, Math.round(cx), titleY, headlineSize,
                        width - 64, glintT, 0.85F);
            }
            g.disableScissor();

            CinemaUiBridge.drawDivider(g, Math.round(cx), titleY + headlineSize + 10,
                    Math.round(Math.min(320, width * 0.46F) * textIn), textIn * 0.90F);
            if (!subtitleText.isBlank()) {
                g.drawCenteredString(font, MapUiGraphics.clip(font, subtitleText, width - 80),
                        Math.round(cx), titleY + headlineSize + 18, SRETheme.withAlpha(SRETheme.BODY, textIn));
            }
        }

        // 个人胜负滴蜡火漆印章（0.78s 落下）
        if (actElapsed >= 0.78F) {
            float sealVal = CinemaUiBridge.motionEnabled() ? sealSpring.step(1.0F, dt) : 1.0F;
            float sx = Math.min(width - 62.0F, cx + Math.min(200.0F, width * 0.28F));
            float sy = titleY + 12.0F;
            String sealLabel = Component.translatable(localPlayerWon
                    ? "gui.sre.settlement.seal.victory"
                    : "gui.sre.settlement.seal.defeat").getString();
            UiSurface.SealStyle style = localPlayerWon ? UiSurface.SealStyle.GOLD : UiSurface.SealStyle.SILVER;
            float scale = (1.0F + Math.max(0.0F, 1.0F - sealVal) * 0.48F) * Mth.clamp(sealVal, 0.0F, 1.08F);
            UiSurface.drawWaxSeal(g, font, sx, sy, 62.0F, sealLabel, style, scale, Mth.clamp(sealVal, 0.0F, 1.0F));
        }

        // 底部轻提示：点击或空格快进
        g.drawCenteredString(font, Component.translatable("gui.sre.settlement.skip_hint"),
                Math.round(cx), height - 22, SRETheme.withAlpha(SRETheme.MUTED, 0.78F));
    }

    // ══════════════════════════════════════════════════════════════════
    // 第二幕：斜向体积聚光灯 + Skija 3× MVP 八角画框 + 3× 侧挂丝绒职业旗
    // ══════════════════════════════════════════════════════════════════

    private void renderAct2Mvp(GuiGraphics g, float dt) {
        if (mvpEntry == null) {
            enterAct3(false);
            return;
        }
        CinemaUiBridge.drawLetterbox(g, 0.80F);

        float enter = CinemaUiBridge.motionEnabled() ? mvpSpring.step(1.0F, dt) : 1.0F;
        float alpha = Mth.clamp(enter, 0.0F, 1.0F);
        float cx = width * 0.5F;
        float cy = height * 0.46F;

        // 斜向 OpenGL 体积聚光灯束（从左上高空倾泻到中央肖像）
        BufferBuilder beam = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        int beamTop = SRETheme.withAlpha(0xFFFFE7A6, 0.22F * alpha);
        int beamBot = 0x00FFE7A6;
        CinemaUiBridge.putQuad(beam, m,
                cx - 190.0F, 0.0F, beamTop,
                cx - 60.0F, 0.0F, beamTop,
                cx + 150.0F, height, beamBot,
                cx - 120.0F, height, beamBot);
        CinemaUiBridge.finishBatch(beam, true);

        CinemaUiBridge.fillRadialGlow(g, cx, cy, 155.0F, 125.0F,
                SRETheme.withAlpha(SRETheme.GILT, 0.30F * alpha), 0x00F3CF83, true);

        // 顶部 ROUND MVP 眉标
        int eyebrowY = Math.round(cy - 86.0F);
        CinemaUiBridge.drawHeadline(g, Component.translatable("gui.sre.settlement.mvp_eyebrow").getString(),
                Math.round(cx), eyebrowY, 13, width - 80, SRETheme.withAlpha(SRETheme.GILT, alpha), true);

        // 左侧八角雕花肖像画框 + 玩家头像，右侧 3× 倾角燕尾丝绒职业挂旗
        float frameSize = 104.0F;
        float portraitCx = cx - 42.0F;
        float portraitCy = cy - 4.0F + (1.0F - enter) * 28.0F;
        int avatarSize = 62;

        UiSurface.drawPlayerAvatar(g, mvpEntry.uuid(),
                Math.round(portraitCx - avatarSize * 0.5F),
                Math.round(portraitCy - avatarSize * 0.5F + 4.0F),
                avatarSize, alpha, false);
        CinemaSculptAssets.draw(g, CinemaSculptAssets.Art.MVP_PORTRAIT_FRAME,
                Math.round(portraitCx - frameSize * 0.5F), Math.round(portraitCy - frameSize * 0.5F),
                Math.round(frameSize), Math.round(frameSize), SRETheme.withAlpha(0xFFFFFFFF, alpha));

        SRERole mvpRole = findRole(mvpEntry.roleId());
        int mvpRoleColor = roleColor(mvpRole);
        RoleFlagRenderer.drawVelvetPennantFlag(g, RoleFlagRenderer.resolveRoleSpriteById(mvpEntry.roleId()),
                cx + 56.0F, portraitCy + 4.0F, 3, mvpRoleColor, alpha, false, 6.0F);

        // MVP 玩家名大字 + 职业 + 战绩
        int nameY = Math.round(portraitCy + 64.0F);
        CinemaUiBridge.drawHeadline(g, mvpEntry.name(), Math.round(cx), nameY, 22, width - 80,
                SRETheme.withAlpha(SRETheme.IVORY, alpha), false);
        float glint = Mth.clamp((actElapsed - 0.30F) / 0.80F, 0.0F, 1.0F);
        if (glint > 0.01F && glint < 0.99F) {
            CinemaUiBridge.drawHeadlineGlint(g, mvpEntry.name(), Math.round(cx), nameY, 22, width - 80, glint, 0.80F);
        }

        String roleTitle = roleDisplayName(mvpEntry.roleId());
        String statSummary = buildPlayerMicroStats(mvpEntry);
        String line = roleTitle + (statSummary.isBlank() ? "" : ("  ·  " + statSummary));
        g.drawCenteredString(font, MapUiGraphics.clip(font, line, width - 80),
                Math.round(cx), nameY + 28, SRETheme.withAlpha(SRETheme.GILT, alpha));

        g.drawCenteredString(font, Component.translatable("gui.sre.settlement.skip_hint"),
                Math.round(cx), height - 22, SRETheme.withAlpha(SRETheme.MUTED, 0.78F));
    }

    // ══════════════════════════════════════════════════════════════════
    // 第三幕：可交互全员谢幕花名册 & 航行电报（14s 自动收起，操作暂停）
    // ══════════════════════════════════════════════════════════════════

    private void renderAct3Manifest(GuiGraphics g, int mouseX, int mouseY, float dt) {
        float intro = SRETheme.easeOutCubic(Math.min(1.0F, actElapsed / 0.35F));
        int marginX = Math.max(14, Math.min(36, width / 22));
        int panelW = width - marginX * 2;
        int topY = 14;

        // 1. 顶部无框英雄谢幕横幅
        int headerH = 56;
        renderManifestHeader(g, marginX, topY, panelW, headerH, mouseX, mouseY, intro);

        // 2. 高光荣誉条（MVP 迷你票据 + 最多 3 枚 Skija 高光铜勋章）
        int bodyTop = topY + headerH + 8;
        if (activeTab == Tab.CAST && (mvpEntry != null || !snapshot.awards().isEmpty()) && height >= 260) {
            int stripH = 44;
            renderHighlightStrip(g, marginX, bodyTop, panelW, stripH, intro);
            bodyTop += stripH + 8;
        }

        // 3. 主舞台内容（全员谢幕肖像卡 OR 航行电报）
        int footerH = 22;
        int bodyH = Math.max(80, height - bodyTop - footerH - 8);
        listViewTop = bodyTop;
        listViewBottom = bodyTop + bodyH;

        scrollTargetY = Mth.clamp(scrollTargetY, 0.0F, maxScrollY);
        scrollY = SRETheme.approach(scrollY, scrollTargetY, dt, 15.0F);

        if (activeTab == Tab.CAST) {
            renderCastGrid(g, marginX, bodyTop, panelW, bodyH, mouseX, mouseY, intro);
        } else {
            renderTelegraphTimeline(g, marginX, bodyTop, panelW, bodyH, intro);
        }

        // 4. 底部自动关闭黄铜倒计时轨
        renderAutoCloseFooter(g, marginX, height - footerH, panelW);
    }

    private void renderManifestHeader(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY, float alpha) {
        // 柔和顶部暗曜石幕带 + 底部鎏金细轨
        g.fillGradient(x, y, x + w, y + h, SRETheme.withAlpha(0xFF14111A, 0.78F * alpha),
                SRETheme.withAlpha(0xFF0B0A11, 0.60F * alpha));
        g.fillGradient(x, y + h - 1, x + w, y + h,
                SRETheme.withAlpha(factionAccent, 0.75F * alpha),
                SRETheme.withAlpha(SRETheme.GOLD, 0.25F * alpha));

        // 左侧 2× 胜方丝绒挂旗
        RoleFlagRenderer.drawVelvetPennantFlag(g, winFlagSprite, x + 28.0F, y + h * 0.5F, 2,
                factionAccent, alpha, false, 0.0F);

        // 右侧控件区：页签 + 关闭按钮 + 个人火漆印
        closeBtnW = 68;
        closeBtnH = 22;
        closeBtnX = x + w - closeBtnW - 8;
        closeBtnY = y + (h - closeBtnH) / 2;

        String castLabel = Component.translatable("gui.sre.settlement.tab.cast").getString();
        String teleLabel = Component.translatable("gui.sre.settlement.tab.telegraph").getString();
        tabTeleW = Math.max(66, font.width(teleLabel) + 18);
        tabCastW = Math.max(66, font.width(castLabel) + 18);
        tabCastH = tabTeleH = 22;
        tabTeleX = closeBtnX - tabTeleW - 8;
        tabTeleY = closeBtnY;
        tabCastX = tabTeleX - tabCastW - 6;
        tabCastY = closeBtnY;

        drawMiniButton(g, tabCastX, tabCastY, tabCastW, tabCastH, castLabel,
                activeTab == Tab.CAST, isInside(mouseX, mouseY, tabCastX, tabCastY, tabCastW, tabCastH), factionAccent, alpha);
        drawMiniButton(g, tabTeleX, tabTeleY, tabTeleW, tabTeleH, teleLabel,
                activeTab == Tab.TELEGRAPH, isInside(mouseX, mouseY, tabTeleX, tabTeleY, tabTeleW, tabTeleH), factionAccent, alpha);
        drawMiniButton(g, closeBtnX, closeBtnY, closeBtnW, closeBtnH,
                Component.translatable("gui.sre.settlement.close").getString(),
                false, isInside(mouseX, mouseY, closeBtnX, closeBtnY, closeBtnW, closeBtnH), SRETheme.GOLD, alpha);

        // 个人小火漆印放在页签左侧（宽屏时显示）
        int textLeft = x + 60;
        int textRight = tabCastX - 12;
        if (textRight - textLeft > 220) {
            float sealCx = tabCastX - 28.0F;
            float sealCy = y + h * 0.5F;
            UiSurface.drawWaxSeal(g, font, sealCx, sealCy, 42.0F,
                    Component.translatable(localPlayerWon ? "gui.sre.settlement.seal.victory" : "gui.sre.settlement.seal.defeat").getString(),
                    localPlayerWon ? UiSurface.SealStyle.GOLD : UiSurface.SealStyle.SILVER, 1.0F, alpha);
            textRight -= 54;
        }

        int availTitleW = Math.max(80, textRight - textLeft);
        CinemaUiBridge.drawLeftText(g, headlineText, textLeft, y + 8, 18, availTitleW,
                SRETheme.withAlpha(SRETheme.IVORY, alpha), true);
        String meta = buildRoundMetaLine();
        String secondLine = !subtitleText.isBlank() && !meta.isBlank()
                ? (subtitleText + "   ·   " + meta)
                : (!subtitleText.isBlank() ? subtitleText : meta);
        g.drawString(font, MapUiGraphics.clip(font, secondLine, availTitleW),
                textLeft, y + 34, SRETheme.withAlpha(SRETheme.MUTED, alpha), false);
    }

    private void renderHighlightStrip(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        UiSurface.obsidianPanel(g, x, y, w, h, SRETheme.GOLD, alpha * 0.88F);
        int cursorX = x + 10;

        // MVP 迷你票据
        if (mvpEntry != null) {
            int avatarS = 26;
            UiSurface.drawPlayerAvatar(g, mvpEntry.uuid(), cursorX, y + (h - avatarS) / 2, avatarS, alpha, false);
            CinemaSculptAssets.draw(g, CinemaSculptAssets.Art.MVP_PORTRAIT_FRAME,
                    cursorX - 6, y + (h - avatarS) / 2 - 7, avatarS + 12, avatarS + 12, SRETheme.withAlpha(0xFFFFFFFF, alpha));
            cursorX += avatarS + 10;

            RoleFlagRenderer.drawFramedFlag(g, RoleFlagRenderer.resolveRoleSpriteById(mvpEntry.roleId()),
                    cursorX, y + (h - 21) / 2, 1, roleColor(findRole(mvpEntry.roleId())), alpha, false);
            cursorX += 24;

            g.drawString(font, "MVP", cursorX, y + 8, SRETheme.withAlpha(SRETheme.GILT, alpha), false);
            String mvpLine = MapUiGraphics.clip(font, mvpEntry.name() + " · " + roleDisplayName(mvpEntry.roleId()), 170);
            g.drawString(font, mvpLine, cursorX, y + 21, SRETheme.withAlpha(SRETheme.IVORY, alpha), false);
            cursorX += Math.max(96, font.width(mvpLine) + 18);
        }

        // 高光铜勋章（最多 3 枚）
        List<HighlightAward> awards = snapshot.awards();
        CinemaSculptAssets.Art[] medalArts = {
                CinemaSculptAssets.Art.MEDAL_HUNTER,
                CinemaSculptAssets.Art.MEDAL_PASSENGER,
                CinemaSculptAssets.Art.MEDAL_SURVIVOR
        };
        int shown = 0;
        for (int i = 0; i < awards.size() && shown < 3; i++) {
            HighlightAward award = awards.get(i);
            int remainingW = (x + w - 10) - cursorX;
            if (remainingW < 118) {
                break;
            }
            if (cursorX > x + 20) {
                g.fill(cursorX - 6, y + 9, cursorX - 5, y + h - 9, SRETheme.withAlpha(SRETheme.BORDER, 0.55F * alpha));
            }
            CinemaSculptAssets.Art art = pickMedalArt(award.titleKey(), medalArts[i % medalArts.length]);
            CinemaSculptAssets.draw(g, art, cursorX, y + (h - 28) / 2, 28, 28, SRETheme.withAlpha(0xFFFFFFFF, alpha));
            int tx = cursorX + 33;
            int maxSlotText = Math.min(132, remainingW - 38);
            String awardTitle = Component.translatableWithFallback(award.titleKey(), award.titleKey()).getString();
            g.drawString(font, MapUiGraphics.clip(font, awardTitle, maxSlotText),
                    tx, y + 8, SRETheme.withAlpha(SRETheme.GOLD_DIM, alpha), false);
            String holder = award.playerName() + (award.valueText().isBlank() ? "" : (" (" + award.valueText() + ")"));
            g.drawString(font, MapUiGraphics.clip(font, holder, maxSlotText),
                    tx, y + 21, SRETheme.withAlpha(SRETheme.IVORY, alpha), false);
            cursorX += Math.max(112, Math.min(168, 38 + Math.max(font.width(awardTitle), font.width(holder)) + 16));
            shown++;
        }
    }

    private void renderCastGrid(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY, float alpha) {
        if (factionGroups.isEmpty()) {
            g.drawCenteredString(font, Component.translatable("gui.sre.settlement.no_players"),
                    x + w / 2, y + h / 2 - 4, SRETheme.withAlpha(SRETheme.MUTED, alpha));
            maxScrollY = 0.0F;
            return;
        }

        int scrollReserve = 12;
        int availW = w - scrollReserve;
        int cols = Mth.clamp(availW / 182, 1, 4);
        int gapX = 10;
        int gapY = 8;
        int cardW = Math.max(120, (availW - (cols - 1) * gapX) / cols);
        int cardH = 54;
        int flagScale = cardW >= 164 ? 2 : 1;

        UUID localId = minecraft != null && minecraft.player != null ? minecraft.player.getUUID() : null;

        g.enableScissor(x, y, x + w, y + h);
        int cursorY = y + 4 - Math.round(scrollY);
        int totalContentH = 8;

        for (FactionGroup group : factionGroups) {
            // 阵营分组细金标头
            if (cursorY + 20 >= y - 24 && cursorY <= y + h + 24) {
                g.fill(x, cursorY + 13, x + availW, cursorY + 14, SRETheme.withAlpha(group.accentColor, 0.35F * alpha));
                CinemaUiBridge.drawDiamond(g, x + 4, cursorY + 7, 3, SRETheme.withAlpha(group.accentColor, alpha));
                g.drawString(font, group.label, x + 13, cursorY + 3, SRETheme.withAlpha(group.accentColor, alpha), false);
                String aliveStat = Component.translatable("gui.sre.settlement.alive_ratio",
                        group.aliveCount, group.entries.size()).getString();
                g.drawString(font, aliveStat, x + availW - font.width(aliveStat), cursorY + 3,
                        SRETheme.withAlpha(SRETheme.MUTED, alpha), false);
            }
            cursorY += 20;
            totalContentH += 20;

            int rowsInGroup = (group.entries.size() + cols - 1) / cols;
            for (int idx = 0; idx < group.entries.size(); idx++) {
                int col = idx % cols;
                int row = idx / cols;
                int cx = x + col * (cardW + gapX);
                int cy = cursorY + row * (cardH + gapY);
                if (cy + cardH >= y - 8 && cy <= y + h + 8) {
                    boolean hovered = isInside(mouseX, mouseY, cx, cy, cardW, cardH)
                            && mouseY >= y && mouseY < y + h;
                    renderPlayerTicketCard(g, group.entries.get(idx), cx, cy, cardW, cardH,
                            flagScale, group.accentColor, localId, hovered, alpha);
                }
            }
            int blockH = rowsInGroup * (cardH + gapY) + 6;
            cursorY += blockH;
            totalContentH += blockH;
        }
        g.disableScissor();

        maxScrollY = Math.max(0.0F, totalContentH - h);
        if (maxScrollY > 1.0F) {
            int thumbH = Math.max(22, Math.round(h * (h / (float) totalContentH)));
            int thumbY = y + Math.round((h - thumbH) * (scrollY / maxScrollY));
            UiSurface.scrollbar(g, x + w - UiSurface.SCROLL_WIDTH, y, h, thumbY, thumbH, false);
        }
    }

    private void renderPlayerTicketCard(GuiGraphics g, PlayerEntry entry, int x, int y, int w, int h,
                                        int flagScale, int groupAccent, @Nullable UUID localId,
                                        boolean hovered, float alpha) {
        boolean isSelf = localId != null && localId.equals(entry.uuid());
        boolean isMvp = snapshot.mvpUuid().isPresent() && snapshot.mvpUuid().get().equals(entry.uuid());
        SRERole role = findRole(entry.roleId());
        int rColor = role != null && role.getColor() != 0 ? (0xFF000000 | role.getColor()) : groupAccent;

        int cardAccent = isMvp ? SRETheme.GILT : (entry.winner() ? groupAccent : SRETheme.BORDER);
        UiSurface.controlCard(g, x, y, w, h, hovered ? 0.85F : 0.0F, isSelf || isMvp, true,
                cardAccent, (entry.dead() ? 0.78F : 0.94F) * alpha);

        // 左侧玩家肖像（阵亡态自动呈现冷调旧照 + 斜绯红划痕）
        int avatarS = 34;
        int avatarX = x + 8;
        int avatarY = y + (h - avatarS) / 2;
        UiSurface.drawPlayerAvatar(g, entry.uuid(), avatarX, avatarY, avatarS, alpha, entry.dead());
        g.renderOutline(avatarX - 1, avatarY - 1, avatarS + 2, avatarS + 2,
                SRETheme.withAlpha(entry.winner() ? SRETheme.GILT : SRETheme.BORDER, 0.80F * alpha));

        // 紧邻头像的角色专属像素旗帜（2× 或 1× 清晰呈现 80+ 专属旗帜！）
        int fw = RoleFlagRenderer.BASE_WIDTH * flagScale + Math.max(2, flagScale + 1) * 2;
        int fh = RoleFlagRenderer.BASE_HEIGHT * flagScale + Math.max(2, flagScale + 1) * 2;
        int flagX = avatarX + avatarS + 7;
        int flagY = y + (h - fh) / 2;
        RoleFlagRenderer.drawFramedFlag(g, RoleFlagRenderer.resolveRoleSpriteById(entry.roleId()),
                flagX, flagY, flagScale, rColor, alpha, entry.dead());

        // 右侧文本排版：玩家名 + 胜冠/MVP + 职业名 + 击杀/任务/生还微标
        int tx = flagX + fw + 8;
        int maxTextW = Math.max(36, x + w - tx - 8);
        String prefix = isMvp ? "★ " : (entry.winner() ? "♛ " : "");
        int nameCol = entry.dead() ? 0xFFAAB0BC : (isSelf ? SRETheme.GILT : SRETheme.IVORY);
        g.drawString(font, MapUiGraphics.clip(font, prefix + entry.name(), maxTextW),
                tx, y + 8, SRETheme.withAlpha(nameCol, alpha), false);

        String roleName = roleDisplayName(entry.roleId());
        g.drawString(font, MapUiGraphics.clip(font, roleName, maxTextW),
                tx, y + 22, SRETheme.withAlpha(entry.dead() ? SRETheme.MUTED : rColor, alpha), false);

        String stats = buildPlayerMicroStats(entry);
        g.drawString(font, MapUiGraphics.clip(font, stats, maxTextW),
                tx, y + 36, SRETheme.withAlpha(SRETheme.MUTED, alpha * 0.92F), false);
    }

    private void renderTelegraphTimeline(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        List<TimelineEntry> entries = snapshot.timeline();
        if (entries.isEmpty()) {
            g.drawCenteredString(font, Component.translatable("gui.sre.settlement.no_timeline"),
                    x + w / 2, y + h / 2 - 4, SRETheme.withAlpha(SRETheme.MUTED, alpha));
            maxScrollY = 0.0F;
            return;
        }

        int rowH = 32;
        int totalH = entries.size() * rowH + 12;
        maxScrollY = Math.max(0.0F, totalH - h);

        g.enableScissor(x, y, x + w, y + h);
        int railX = x + 54;
        g.fill(railX, y + 4, railX + 1, y + h - 4, SRETheme.withAlpha(SRETheme.GOLD, 0.42F * alpha));

        int startY = y + 6 - Math.round(scrollY);
        for (int i = 0; i < entries.size(); i++) {
            int ry = startY + i * rowH;
            if (ry + rowH < y - 6 || ry > y + h + 6) {
                continue;
            }
            TimelineEntry ev = entries.get(i);
            int lampCol = telegraphEventColor(ev.eventType());

            // 左侧 MM:SS 时间戳
            String ts = formatSeconds(ev.relativeSeconds());
            g.drawString(font, ts, x + 8, ry + 11, SRETheme.withAlpha(SRETheme.GOLD_DIM, alpha), false);

            // 电报轨菱形信号灯
            CinemaUiBridge.drawDiamond(g, railX, ry + 15, 3, SRETheme.withAlpha(lampCol, alpha));

            // 柔和电报纸带底
            int bx = railX + 14;
            int bw = Math.max(80, w - (bx - x) - 14);
            g.fillGradient(bx, ry + 2, bx + bw, ry + rowH - 2,
                    SRETheme.withAlpha(0xFF17131E, 0.76F * alpha),
                    SRETheme.withAlpha(0xFF100D15, 0.56F * alpha));
            g.fill(bx, ry + 2, bx + 2, ry + rowH - 2, SRETheme.withAlpha(lampCol, 0.85F * alpha));

            int tx = bx + 8;
            int rightLimit = bx + bw - 8;
            // 施动者 1× 角色旗帜
            if (!ev.actorRoleId().isBlank()) {
                RoleFlagRenderer.drawFramedFlag(g, RoleFlagRenderer.resolveRoleSpriteById(ev.actorRoleId()),
                        tx, ry + 5, 1, roleColor(findRole(ev.actorRoleId())), alpha, false);
                tx += 23;
            }
            // 目标方 1× 角色旗帜（居右形成双旗对峙）
            if (!ev.targetRoleId().isBlank()) {
                int targetX = rightLimit - 19;
                RoleFlagRenderer.drawFramedFlag(g, RoleFlagRenderer.resolveRoleSpriteById(ev.targetRoleId()),
                        targetX, ry + 5, 1, roleColor(findRole(ev.targetRoleId())), alpha,
                        ev.eventType().toLowerCase(Locale.ROOT).contains("kill")
                                || ev.eventType().toLowerCase(Locale.ROOT).contains("death"));
                rightLimit = targetX - 6;
            }

            int avail = Math.max(30, rightLimit - tx);
            g.drawString(font, MapUiGraphics.clip(font, ev.summary(), avail),
                    tx, ry + 11, SRETheme.withAlpha(SRETheme.IVORY, alpha), false);
        }
        g.disableScissor();

        if (maxScrollY > 1.0F) {
            int thumbH = Math.max(22, Math.round(h * (h / (float) totalH)));
            int thumbY = y + Math.round((h - thumbH) * (scrollY / maxScrollY));
            UiSurface.scrollbar(g, x + w - UiSurface.SCROLL_WIDTH, y, h, thumbY, thumbH, false);
        }
    }

    private void renderAutoCloseFooter(GuiGraphics g, int x, int y, int w) {
        boolean paused = autoClosePaused || isTabPauseHeld();
        float ratio = Mth.clamp(autoCloseRemaining / AUTO_CLOSE_SECONDS, 0.0F, 1.0F);

        int barY = y + 3;
        g.fill(x, barY, x + w, barY + 2, 0x33604B30);
        int litW = Math.round(w * ratio);
        g.fillGradient(x, barY, x + litW, barY + 2,
                paused ? SRETheme.GOLD_DIM : SRETheme.GOLD,
                paused ? SRETheme.GOLD : SRETheme.GILT);

        Component hint = paused
                ? Component.translatable("gui.sre.settlement.auto_close_paused")
                : Component.translatable("gui.sre.settlement.auto_close", Math.max(1, (int) Math.ceil(autoCloseRemaining)));
        g.drawCenteredString(font, hint, x + w / 2, y + 9, SRETheme.MUTED);
    }

    private void drawMiniButton(GuiGraphics g, int x, int y, int w, int h, String label,
                                boolean selected, boolean hovered, int accent, float alpha) {
        UiSurface.controlCard(g, x, y, w, h, hovered ? 1.0F : 0.0F, selected, true, accent, alpha);
        int textCol = selected ? SRETheme.GILT : (hovered ? SRETheme.IVORY : SRETheme.BODY);
        g.drawCenteredString(font, MapUiGraphics.clip(font, label, w - 8),
                x + w / 2, y + (h - 8) / 2, SRETheme.withAlpha(textCol, alpha));
    }

    // ══════════════════════════════════════════════════════════════════
    // 交互控制
    // ══════════════════════════════════════════════════════════════════

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (act == Act.ACT1_BANNER) {
            if (mvpEntry != null) {
                act = Act.ACT2_MVP;
                actElapsed = 0.0F;
                mvpSpring.snap(0.0F);
            } else {
                enterAct3(true);
            }
            playClick(1.15F);
            return true;
        }
        if (act == Act.ACT2_MVP) {
            enterAct3(true);
            playClick(1.15F);
            return true;
        }
        // 第三幕交互：任意点击暂停自动关闭
        autoClosePaused = true;
        if (isInside(mouseX, mouseY, tabCastX, tabCastY, tabCastW, tabCastH)) {
            if (activeTab != Tab.CAST) {
                activeTab = Tab.CAST;
                scrollY = scrollTargetY = 0.0F;
                playClick(1.10F);
            }
            return true;
        }
        if (isInside(mouseX, mouseY, tabTeleX, tabTeleY, tabTeleW, tabTeleH)) {
            if (activeTab != Tab.TELEGRAPH) {
                activeTab = Tab.TELEGRAPH;
                scrollY = scrollTargetY = 0.0F;
                playClick(1.10F);
            }
            return true;
        }
        if (isInside(mouseX, mouseY, closeBtnX, closeBtnY, closeBtnW, closeBtnH)) {
            playClick(0.95F);
            if (minecraft != null) {
                minecraft.setScreen(null);
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (act == Act.ACT3_MANIFEST && verticalAmount != 0) {
            autoClosePaused = true;
            scrollTargetY = Mth.clamp(scrollTargetY - (float) verticalAmount * 36.0F, 0.0F, maxScrollY);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_TAB
                || (minecraft != null && minecraft.options != null && minecraft.options.keyPlayerList.matches(keyCode, scanCode))) {
            tabKeyHeld = true;
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (minecraft != null) {
                minecraft.setScreen(null);
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_SPACE || keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            if (act == Act.ACT1_BANNER) {
                if (mvpEntry != null) {
                    act = Act.ACT2_MVP;
                    actElapsed = 0.0F;
                    mvpSpring.snap(0.0F);
                } else {
                    enterAct3(true);
                }
                return true;
            }
            if (act == Act.ACT2_MVP) {
                enterAct3(true);
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_TAB
                || (minecraft != null && minecraft.options != null && minecraft.options.keyPlayerList.matches(keyCode, scanCode))) {
            tabKeyHeld = false;
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    // ══════════════════════════════════════════════════════════════════
    // 数据衍生与本地化辅助
    // ══════════════════════════════════════════════════════════════════

    private void rebuildDerivedData() {
        GameUtils.WinStatus[] values = GameUtils.WinStatus.values();
        int ord = snapshot.winStatusOrdinal();
        this.winStatus = (ord >= 0 && ord < values.length) ? values[ord] : GameUtils.WinStatus.NONE;

        Minecraft mc = Minecraft.getInstance();
        SREGameRoundEndComponent roundEnd = (mc != null && mc.level != null)
                ? SREGameRoundEndComponent.KEY.get(mc.level) : null;
        UUID localId = (mc != null && mc.player != null) ? mc.player.getUUID() : null;

        String looseWinner = snapshot.looseEndWinnerName().isBlank() ? null : snapshot.looseEndWinnerName();
        Component winnerComp = looseWinner != null
                ? Component.literal(looseWinner)
                : (roundEnd != null ? roundEnd.getCustomWinners() : Component.empty());

        SRERole myRole = (mc != null && mc.player != null && SREClient.gameComponent != null)
                ? SREClient.gameComponent.getRole(mc.player) : null;

        if (roundEnd != null) {
            Component endComp = RoundTextRenderer.getEndText(myRole, winStatus, winnerComp, roundEnd);
            Component msgComp = RoundTextRenderer.getWinMessage(roundEnd, looseWinner);
            this.headlineText = endComp != null ? endComp.getString() : fallbackHeadline(winStatus);
            this.subtitleText = msgComp != null ? msgComp.getString() : "";
        } else {
            this.headlineText = fallbackHeadline(winStatus);
            this.subtitleText = "";
        }
        if (this.headlineText == null || this.headlineText.isBlank()) {
            this.headlineText = fallbackHeadline(winStatus);
        }

        // 胜方主题色与 4× 旗帜
        this.winFlagSprite = RoleFlagRenderer.resolveWinStatusSprite(winStatus, snapshot.customWinnerId());
        if ((snapshot.customWinnerColor() & 0x00FFFFFF) != 0
                && (winStatus == GameUtils.WinStatus.CUSTOM || winStatus == GameUtils.WinStatus.CUSTOM_COMPONENT)) {
            this.factionAccent = 0xFF000000 | (snapshot.customWinnerColor() & 0x00FFFFFF);
            this.factionGlow = SRETheme.blendColors(this.factionAccent, SRETheme.GILT, 0.35F);
        } else {
            switch (winStatus) {
                case KILLERS, LOOSE_END -> {
                    this.factionAccent = 0xFFD94A4E;
                    this.factionGlow = 0xFFFF6D66;
                }
                case PASSENGERS, TIME -> {
                    this.factionAccent = 0xFF6BC986;
                    this.factionGlow = 0xFFF3CF83;
                }
                case LOVERS -> {
                    this.factionAccent = 0xFFE58AEF;
                    this.factionGlow = 0xFFFFBDF5;
                }
                default -> {
                    this.factionAccent = SRETheme.GOLD;
                    this.factionGlow = SRETheme.GILT;
                }
            }
        }

        // 个人胜负与 MVP 定位
        this.localPlayerWon = false;
        this.mvpEntry = null;
        UUID mvpId = snapshot.mvpUuid().orElse(null);
        for (PlayerEntry p : snapshot.players()) {
            if (localId != null && localId.equals(p.uuid())) {
                this.localPlayerWon = p.winner();
            }
            if (mvpId != null && mvpId.equals(p.uuid())) {
                this.mvpEntry = p;
            }
        }
        if (!this.localPlayerWon && roundEnd != null && localId != null) {
            this.localPlayerWon = roundEnd.didWin(localId);
        }

        // 按阵营分组并排序（胜者优先 → 存活优先 → 击杀降序）
        Map<Integer, List<PlayerEntry>> buckets = new LinkedHashMap<>();
        int[] order = {
                RoundSettlementSnapshotPayload.TEAM_KILLER,
                RoundSettlementSnapshotPayload.TEAM_VIGILANTE,
                RoundSettlementSnapshotPayload.TEAM_CIVILIAN,
                RoundSettlementSnapshotPayload.TEAM_NEUTRAL,
                RoundSettlementSnapshotPayload.TEAM_LOOSE_END
        };
        for (int b : order) {
            buckets.put(b, new ArrayList<>());
        }
        for (PlayerEntry p : snapshot.players()) {
            buckets.computeIfAbsent(p.teamBucket(), k -> new ArrayList<>()).add(p);
        }

        factionGroups.clear();
        Comparator<PlayerEntry> comp = Comparator
                .comparing(PlayerEntry::winner).reversed()
                .thenComparing(PlayerEntry::dead)
                .thenComparing(Comparator.comparingInt(PlayerEntry::kills).reversed());
        for (var e : buckets.entrySet()) {
            if (e.getValue().isEmpty()) {
                continue;
            }
            e.getValue().sort(comp);
            int alive = 0;
            for (PlayerEntry p : e.getValue()) {
                if (!p.dead()) {
                    alive++;
                }
            }
            factionGroups.add(new FactionGroup(e.getKey(), teamLabel(e.getKey()), teamAccent(e.getKey()),
                    e.getValue(), alive));
        }
    }

    private String buildRoundMetaLine() {
        List<String> parts = new ArrayList<>();
        if (!snapshot.mapId().isBlank()) {
            MapDisplayInfo info = MapIntroClientCache.get(snapshot.mapId());
            String mapName = info != null && info.displayName() != null && !info.displayName().isBlank()
                    ? Component.translatableWithFallback(info.displayName(), info.displayName()).getString()
                    : snapshot.mapId();
            parts.add(mapName);
        }
        if (!snapshot.modeId().isBlank()) {
            String path = VoteModePresentation.path(snapshot.modeId());
            Component fallback = Component.translatableWithFallback("game_mode.noellesroles." + path,
                    Component.translatableWithFallback("game_mode.starrailexpress." + path, path).getString());
            parts.add(VoteModePresentation.name(snapshot.modeId(), fallback).getString());
        }
        if (snapshot.durationSeconds() > 0) {
            parts.add(formatSeconds(snapshot.durationSeconds()));
        }
        return String.join("  ·  ", parts);
    }

    private String buildPlayerMicroStats(PlayerEntry entry) {
        List<String> parts = new ArrayList<>();
        if (entry.kills() > 0) {
            parts.add(Component.translatable("gui.sre.settlement.stat.kills", entry.kills()).getString());
        }
        if (entry.tasks() > 0) {
            parts.add(Component.translatable("gui.sre.settlement.stat.tasks", entry.tasks()).getString());
        }
        parts.add(Component.translatable(entry.dead()
                ? "gui.sre.settlement.status.eliminated"
                : "gui.sre.settlement.status.survived").getString());
        return String.join(" · ", parts);
    }

    @Nullable
    private static SRERole findRole(@Nullable String rawId) {
        if (rawId == null || rawId.isBlank()) {
            return null;
        }
        ResourceLocation parsed = ResourceLocation.tryParse(rawId.trim());
        if (parsed != null) {
            SRERole exact = TMMRoles.ROLES.get(parsed);
            if (exact != null) {
                return exact;
            }
        }
        String lower = rawId.trim().toLowerCase(Locale.ROOT);
        int colon = lower.indexOf(':');
        String path = colon >= 0 ? lower.substring(colon + 1) : lower;
        for (SRERole role : TMMRoles.ROLES.values()) {
            if (role != null && role.identifier() != null && path.equals(role.identifier().getPath())) {
                return role;
            }
        }
        return null;
    }

    private static String roleDisplayName(@Nullable String roleId) {
        SRERole role = findRole(roleId);
        if (role != null) {
            return role.getName().getString();
        }
        if (roleId == null || roleId.isBlank()) {
            return Component.translatable("gui.sre.settlement.role.unknown").getString();
        }
        return roleId;
    }

    private static int roleColor(@Nullable SRERole role) {
        return role != null && role.getColor() != 0 ? (0xFF000000 | role.getColor()) : SRETheme.GOLD;
    }

    private static String teamLabel(int bucket) {
        return switch (bucket) {
            case RoundSettlementSnapshotPayload.TEAM_KILLER ->
                    Component.translatable("gui.sre.settlement.team.killer").getString();
            case RoundSettlementSnapshotPayload.TEAM_VIGILANTE ->
                    Component.translatable("gui.sre.settlement.team.vigilante").getString();
            case RoundSettlementSnapshotPayload.TEAM_NEUTRAL ->
                    Component.translatable("gui.sre.settlement.team.neutral").getString();
            case RoundSettlementSnapshotPayload.TEAM_LOOSE_END ->
                    Component.translatable("gui.sre.settlement.team.loose_end").getString();
            default -> Component.translatable("gui.sre.settlement.team.civilian").getString();
        };
    }

    private static int teamAccent(int bucket) {
        return switch (bucket) {
            case RoundSettlementSnapshotPayload.TEAM_KILLER -> 0xFFE05C60;
            case RoundSettlementSnapshotPayload.TEAM_VIGILANTE -> 0xFF62B8E0;
            case RoundSettlementSnapshotPayload.TEAM_NEUTRAL -> 0xFFE3B152;
            case RoundSettlementSnapshotPayload.TEAM_LOOSE_END -> 0xFFC86FE0;
            default -> 0xFF72C687;
        };
    }

    private static CinemaSculptAssets.Art pickMedalArt(String titleKey, CinemaSculptAssets.Art fallback) {
        String lower = titleKey == null ? "" : titleKey.toLowerCase(Locale.ROOT);
        if (lower.contains("kill") || lower.contains("hunter")) {
            return CinemaSculptAssets.Art.MEDAL_HUNTER;
        }
        if (lower.contains("task") || lower.contains("passenger")) {
            return CinemaSculptAssets.Art.MEDAL_PASSENGER;
        }
        if (lower.contains("surviv")) {
            return CinemaSculptAssets.Art.MEDAL_SURVIVOR;
        }
        return fallback;
    }

    private static int telegraphEventColor(String eventType) {
        String lower = eventType == null ? "" : eventType.toLowerCase(Locale.ROOT);
        if (lower.contains("kill") || lower.contains("death") || lower.contains("poison") || lower.contains("elimin")) {
            return SRETheme.RED;
        }
        if (lower.contains("task") || lower.contains("reviv") || lower.contains("heal")) {
            return SRETheme.GREEN;
        }
        if (lower.contains("meeting") || lower.contains("bell") || lower.contains("vote")) {
            return SRETheme.BLUE;
        }
        return SRETheme.GILT;
    }

    private static String fallbackHeadline(GameUtils.WinStatus status) {
        return switch (status) {
            case KILLERS -> Component.translatable("announcement.star.win.killers", "").getString();
            case PASSENGERS, TIME -> Component.translatable("announcement.star.win.passengers", "").getString();
            default -> Component.translatable("gui.sre.settlement.title").getString();
        };
    }

    private static String formatSeconds(int seconds) {
        int s = Math.max(0, seconds);
        return String.format(Locale.ROOT, "%02d:%02d", s / 60, s % 60);
    }

    private static boolean isInside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void playClick(float pitch) {
        if (minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), pitch, 0.40F));
        }
    }

    private record FactionGroup(int bucket, String label, int accentColor, List<PlayerEntry> entries, int aliveCount) {
    }
}
