package io.wifi.starrailexpress.client.gui.settlement;

import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaIdentityClient;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaEraseTheater;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaUiMeta;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.RoundTextRenderer;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapIntroClientCache;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics;
import io.wifi.starrailexpress.client.ui.CinemaSculptAssets;
import io.wifi.starrailexpress.client.ui.RoleFlagRenderer;
import org.agmas.noellesroles.game.apocalypse.client.ApocalypseTheater;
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
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaClientConfig;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaClientArchive;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaFont;
import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaPeace;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * <b>对局结算 V4 · 《午夜特快号外》× 午夜侦探案卷桌（一镜到底连续演艺，数学级零重叠）</b>。
 *
 * <p>
 * 彻底删除割裂的三段 {@code switch(act)} 硬切，改由单根连续时间轴驱动所有核心元素连续变形归位（Hero Morph）：
 * <ul>
 * <li><b>0.0s – 1.7s（落幕裁决）</b>：全屏唯一远景星盘 + 4× 风动胜方燕尾大旗 + 活版熔金压印大字 +
 * 阵营叙事粒子 + 独立右下角 3× 熔融命运火漆；</li>
 * <li><b>1.7s – 3.4s（无缝变形 → 《午夜特快号外》头版 MVP）</b>：大旗、标题、火漆丝滑缩进顶部报头横幅
 * （旗帜转为严丝合缝的 1× 微章，绝不溢出），聚光灯照亮桌面、斜置银盐拍立得剪报滑入光圈，黄铜回形针别住
 * 3× 风动 MVP 专属职业旗，下方复古打字机逐字敲出 MVP 高光；</li>
 * <li><b>3.4s+（无缝展桌 → 午夜侦探案卷桌）</b>：同一份 MVP 剪报直接缩小滑入左上角唯一证物席（彻底消除重复 MVP），
 * 红金丝线牵连最多 3 枚高光铜勋章；右侧双书签页签呈现<b>「全员证物相片墙」</b>（2× 角色旗帜 + 阵亡旧照斜红痕 + 悬停详情栏）
 * 与<b>「凶案红线电报轴 + 本局局势心电折线图」</b>；点击/空格触发 0.28s 丝滑加速滑行而非瞬切。</li>
 * </ul>
 * </p>
 */
@Environment(EnvType.CLIENT)
public final class RoundSettlementScreen extends Screen {

    private static final float T_HEADER_MORPH_START = 1.65F;
    private static final float T_HEADER_MORPH_END = 2.22F;
    private static final float T_MVP_ENTER_START = 1.85F;
    private static final float T_MVP_ENTER_END = 2.38F;
    private static final float T_DESK_WITH_MVP_START = 3.38F;
    private static final float T_DESK_WITH_MVP_END = 3.98F;
    private static final float T_DESK_NO_MVP_START = 1.92F;
    private static final float T_DESK_NO_MVP_END = 2.45F;
    private static final float AUTO_CLOSE_SECONDS = 14.0F;
    private static final float EXIT_DISSOLVE_SECONDS = 0.34F;

    private enum Tab {
        CAST,
        TELEGRAPH
    }

    private RoundSettlementSnapshotPayload snapshot;
    private final CharaPeace peace = CharaClientArchive.takeSoullessPeace() ? new CharaPeace() : null;
    private CharaEraseTheater erase;
    private boolean again, selfHover;
    private float hoverSince;
    private int lastKillSecond;
    private UUID erasedWinner;

    public boolean erased() {
        return winStatus == GameUtils.WinStatus.CUSTOM && "chara".equals(snapshot.customWinnerId());
    }

    private final FrameClock clock = new FrameClock();
    private final Spring pennantDropSpring = new Spring(0.0F, 210.0F, 18.0F);
    private final Spring sealImpactSpring = new Spring(0.0F, 320.0F, 17.0F);
    private final SnowHunterSettlementAnim snowHunterAnim = new SnowHunterSettlementAnim();

    private float timeline;
    private float ambientTime;
    private boolean fastForwarding;
    private boolean closing;
    private float closeElapsed;
    private Tab activeTab = Tab.CAST;

    private float autoCloseRemaining = AUTO_CLOSE_SECONDS;
    private long lastAutoCloseNanos;
    private boolean autoClosePaused;
    private boolean tabKeyHeld;
    private boolean soundPlayed;
    private boolean mvpChimePlayed;

    private float scrollY;
    private float scrollTargetY;
    private float maxScrollY;

    // 悬停交互焦点
    @Nullable
    private PlayerEntry hoveredPlayer;
    private int hoveredTimelineIndex = -1;

    // 衍生只读数据
    private GameUtils.WinStatus winStatus = GameUtils.WinStatus.NONE;
    private String headlineText = "";
    private String subtitleText = "";
    private int factionAccent = SRETheme.GOLD;
    private int factionGlow = SRETheme.GILT;
    private ResourceLocation winFlagSprite;
    private ApocalypseTheater theater;
    private boolean spaceHeld;
    private boolean localPlayerWon;
    private boolean localPlayerParticipated;
    @Nullable
    private PlayerEntry mvpEntry;
    private final List<FactionGroup> factionGroups = new ArrayList<>();
    private final float[] tensionCurve = new float[28];

    // 动态交互热区
    private int tabCastX, tabCastY, tabCastW, tabCastH;
    private int tabTeleX, tabTeleY, tabTeleW, tabTeleH;
    private int closeBtnX, closeBtnY, closeBtnW, closeBtnH;

    public RoundSettlementScreen(RoundSettlementSnapshotPayload snapshot) {
        super(Component.translatable("gui.sre.settlement.title"));
        this.snapshot = snapshot;
        rebuildDerivedData();
    }

    public void applySnapshot(RoundSettlementSnapshotPayload fresh) {
        if (fresh == null) {
            return;
        }
        boolean atDesk = timeline >= deskEndTime();
        this.snapshot = fresh;
        rebuildDerivedData();
        if (atDesk && erase == null) showDesk();
    }

    @Override
    protected void init() {
        super.init();
        spaceHeld = GLFW.glfwGetKey(minecraft.getWindow().getWindow(), GLFW.GLFW_KEY_SPACE) == GLFW.GLFW_PRESS;
        rebuildDerivedData();
        if (erase != null) {
            if (erase.ready()) showDesk();
        } else if (!CinemaUiBridge.motionEnabled()) {
            // 低动效直达案卷终态，同时保持 14 秒自动关闭倒计时正常运转
            showDesk();
        } else if (timeline <= 0.001F) {
            pennantDropSpring.snap(0.0F);
            sealImpactSpring.snap(0.0F);
        }
        playEndPianoOnce();
    }

    private void showDesk() {
        timeline = deskEndTime();
        pennantDropSpring.snap(1.0F);
        sealImpactSpring.snap(1.0F);
        if (lastAutoCloseNanos == 0L) lastAutoCloseNanos = System.nanoTime();
    }

    private float apocalypseOffset() {
        return theater == null ? 0.0F : 5.50F - T_HEADER_MORPH_START;
    }

    private float deskStartTime() {
        return apocalypseOffset() + (mvpEntry != null ? T_DESK_WITH_MVP_START : T_DESK_NO_MVP_START);
    }

    private float deskEndTime() {
        return apocalypseOffset() + (mvpEntry != null ? T_DESK_WITH_MVP_END : T_DESK_NO_MVP_END);
    }

    private void playEndPianoOnce() {
        if (soundPlayed || minecraft == null) {
            return;
        }
        soundPlayed = true;
        if (erased()) return;
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(
                localPlayerWon ? TMMSounds.UI_PIANO_WIN : TMMSounds.UI_PIANO_LOSE, 1.0F, 0.85F));
    }

    @Override
    public void removed() {
        if (erase != null) erase.close();
        RoundSettlementClient.onScreenClosed();
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // 全屏自绘 2D 午夜剧场案卷桌，禁止原版模糊遮罩
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float dt = clock.tick();
        ambientTime += dt;
        if (erase != null && !closing) {
            boolean reading = erase.ready();
            erase.advance(dt);
            if (!reading && erase.ready()) showDesk();
            if (erase.time() < CharaEraseTheater.REVEAL) {
                erase.erase(g);
                return;
            }
            if (!erase.ready()) mouseX = mouseY = -1000;
        }
        if (closing) {
            closeElapsed += dt;
            if (erase == null && !CinemaUiBridge.motionEnabled() || closeElapsed >= (erase == null ? EXIT_DISSOLVE_SECONDS : .45F)) {
                if (minecraft != null) {
                    minecraft.setScreen(null);
                }
                return;
            }
        } else if (erase == null || erase.ready()) {
            advanceTimeline(dt);
        }

        float exitVis = closing ? (1.0F - SRETheme.easeOutCubic(Mth.clamp(closeElapsed / EXIT_DISSOLVE_SECONDS, 0.0F, 1.0F))) : 1.0F;

        // 计算连续时间轴的 3 组平滑插值进度（零硬切！）
        float standardTime = timeline - apocalypseOffset();
        float headerT = erase == null ? smoothRange(standardTime, T_HEADER_MORPH_START, T_HEADER_MORPH_END)
                : erase.fraction(CharaEraseTheater.INVASION, CharaEraseTheater.INVASION + 0.30F);
        float deskT = erase == null ? smoothRange(timeline, deskStartTime(), deskEndTime())
                : erase.fraction(CharaEraseTheater.INVASION + 0.14F, CharaEraseTheater.INVASION + 0.30F);
        float deskLayoutT = erase == null ? deskT : 1;
        float mvpInT = erase == null ? smoothRange(standardTime, T_MVP_ENTER_START, T_MVP_ENTER_END) : deskT;
        if (erase != null) exitVis = closing ? 1.0F - smoothRange(closeElapsed, 0.28F, 0.45F) : 1.0F;

        // 计算全屏严格防碰撞的数学网格布局
        Layout L = computeLayout();

        // 1. 共享单星盘剧场底幕 + 阵营叙事粒子（退出期随 exitVis 丝滑消融透出 3D 大厅！）
        renderTheaterBackdrop(g, headerT, deskT, exitVis);
        super.render(g, mouseX, mouseY, partialTick);

        // 2. 顶部宽银幕天鹅绒暗边（Chara 抹除演出跳过暗边，保持纯黑对比）
        float letterbox = SRETheme.easeOutCubic(Mth.clamp(timeline / 0.42F, 0.0F, 1.0F)) * (1.0F - headerT) * exitVis;
        if (erase == null && letterbox > 0.02F) {
            CinemaUiBridge.drawLetterbox(g, letterbox * 0.72F);
        }

        // 3. 交互式午夜侦探案卷桌
        snowHunterAnim.tick(dt, !closing && deskT * exitVis >= 0.88F && activeTab == Tab.CAST);
        hoveredPlayer = null;
        hoveredTimelineIndex = -1;
        g.pose().pushPose();
        if (erase != null) g.pose().translate(0, (1 - deskT) * 6, 0);
        if (deskT * exitVis > 0.02F) {
            renderCaseboardDesk(g, L, mouseX, mouseY, dt, deskT * exitVis);
        }

        // 4. 唯一 MVP 头版号外拍立得
        if (mvpEntry != null && mvpInT * exitVis > 0.01F) {
            renderMorphingMvpEvidence(g, L, mvpInT * exitVis, deskLayoutT);
        }

        // 5. 唯一胜方旗帜 + 胜方宣言 + 命运火漆
        g.pose().popPose();
        renderMorphingHeroAndMasthead(g, L, dt, headerT, deskT * exitVis, exitVis, mouseX, mouseY);

        // 6. 底部复古怀表倒计时与悬停案情检视条
        if (deskT * exitVis > 0.15F && (erase == null || erase.ready())) {
            renderFooterAndInspector(g, L, deskT * exitVis);
        } else if (!closing && !erased()) {
            float skipAlpha = Mth.clamp((timeline - 0.55F) / 0.35F, 0.0F, 1.0F) * (1.0F - deskT);
            if (skipAlpha > 0.04F) {
                g.drawCenteredString(font, Component.translatable("gui.sre.settlement.skip_hint"),
                        width / 2, height - 16, SRETheme.withAlpha(SRETheme.MUTED, skipAlpha * 0.80F));
            }
        }
        if (peace != null && deskT > .25F) peace.render(g, false);
        if (erase != null) {
            erase.caption(g, L.footerY);
        }
        if (closing && erase != null && closeElapsed > 0.24F) {
            g.fill(0, 0, width, height, SRETheme.withAlpha(0xFF000000, smoothRange(closeElapsed, 0.24F, 0.45F)));
        }
    }

    private void beginSmoothClose() {
        if (closing) {
            return;
        }
        if (erase == null && !CinemaUiBridge.motionEnabled()) {
            if (minecraft != null) {
                minecraft.setScreen(null);
            }
            return;
        }
        closing = true;
        closeElapsed = 0.0F;
    }

    private void advanceTimeline(float dt) {
        float endT = deskEndTime();
        if (timeline < endT) {
            float rate = fastForwarding ? 6.5F : 1.0F;
            timeline = Math.min(endT, timeline + dt * rate);
            if (mvpEntry != null && !mvpChimePlayed && timeline >= apocalypseOffset() + T_MVP_ENTER_START + 0.05F) {
                mvpChimePlayed = true;
                playClick(1.16F);
            }
            if (timeline >= endT) {
                fastForwarding = false;
                lastAutoCloseNanos = System.nanoTime();
            }
            return;
        }
        // 已抵达终态：14 秒真实墙钟倒计时
        long now = System.nanoTime();
        float realDt = lastAutoCloseNanos == 0L ? dt
                : Mth.clamp((now - lastAutoCloseNanos) / 1_000_000_000.0F, 0.0F, 0.5F);
        lastAutoCloseNanos = now;
        if (!autoClosePaused && !isTabPauseHeld()) {
            autoCloseRemaining -= realDt;
            if (autoCloseRemaining <= 0.0F) {
                beginSmoothClose();
            }
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 1. 共享底幕：唯一远景星盘 + 阵营专属叙事粒子
    // ══════════════════════════════════════════════════════════════════

    private void renderTheaterBackdrop(GuiGraphics g, float headerT, float deskT, float exitVis) {
        if (erase != null) {
            erase.backdrop(g,ambientTime,deskT,exitVis);
            return;
        }
        int topCol = SRETheme.withAlpha(SRETheme.blendColors(0xFF0A0911, factionAccent, 0.14F * (1.0F - deskT * 0.45F)), exitVis);
        int botCol = SRETheme.withAlpha(0xFF05050A, exitVis);
        if (theater != null) {
            topCol = SRETheme.withAlpha(topCol, .64F * exitVis);
            botCol = SRETheme.withAlpha(botCol, .78F * exitVis);
        }
        g.fillGradient(0, 0, width, height, topCol, botCol);

        float pulse = CinemaUiBridge.motionEnabled() ? (0.88F + 0.12F * Mth.sin(ambientTime * 1.4F)) : 1.0F;
        CinemaUiBridge.fillRadialGlow(g, width * 0.5F, height * Mth.lerp(headerT, 0.34F, 0.18F),
                width * 0.48F, height * 0.42F,
                SRETheme.withAlpha(factionGlow, (0.24F - deskT * 0.08F) * pulse * exitVis),
                factionGlow & 0x00FFFFFF, true);

        if (theater != null) theater.backdrop(g, timeline,
                exitVis * (1 - .7f * deskT));

        if (CinemaUiBridge.fast()) return;
        float spin = CinemaUiBridge.motionEnabled() ? ambientTime * 5.2F : 0.0F;
        int dial = Mth.clamp(Math.min(width, height) - 36, 150, 300);
        CinemaUiBridge.drawSpinningSprite(g, SpriteId.OUTER_DIAL, width / 2, height / 2,
                dial, spin, SRETheme.withAlpha(factionAccent, 0.12F * (1.0F - deskT * 0.40F) * exitVis));

        // 阵营叙事微粒
        var buf = CinemaUiBridge.quads(g, true);
        Matrix4f m = g.pose().last().pose();
        boolean killerRise = (winStatus == GameUtils.WinStatus.KILLERS || winStatus == GameUtils.WinStatus.LOOSE_END);
        boolean loversDance = (winStatus == GameUtils.WinStatus.LOVERS);
        int count = Math.round(34 * clock.densityScale());
        for (int i = 0; i < count; i++) {
            float seed = i * 0.6180339F;
            float phase = (ambientTime * (0.095F + (i % 6) * 0.024F) + seed * 11.7F) % 1.0F;
            float px = ((seed * 19.3F) % 1.0F) * width + Mth.sin(ambientTime * (loversDance ? 2.1F : 1.1F) + i) * (loversDance ? 22.0F : 14.0F);
            float py = killerRise ? (height - phase * (height + 28) + 14) : (phase * (height + 28) - 14);
            float pr = 1.2F + (i % 3) * 0.72F;
            int col = (i % 3 == 0) ? SRETheme.GILT : factionGlow;
            float pAlpha = (0.22F + (i % 4) * 0.07F) * (1.0F - deskT * 0.35F) * exitVis;
            CinemaUiBridge.putDiamond(buf, m, px, py, pr, SRETheme.withAlpha(col, pAlpha));
            if (loversDance && i % 2 == 0) {
                CinemaUiBridge.putDiamond(buf, m, px + 7.5F, py - 4.0F, pr * 0.78F,
                        SRETheme.withAlpha(0xFFFFD8F5, pAlpha * 0.85F));
            }
        }

        CinemaUiBridge.drawCinemaVignette(g, width, height, 0.78F * exitVis);
    }

    // ══════════════════════════════════════════════════════════════════
    // 2. Hero Morph #1：落幕大旗 + 活版压印大字 + 命运火漆 ──▶ 顶部报头横幅
    // ══════════════════════════════════════════════════════════════════

    /** Chara 抹除终局报头：3.30–4.20s 纯黑 2px 白框 UT 裁决，4.20s+ 折叠嵌入去色午夜特快报头。 */
    private void renderErasedMasthead(GuiGraphics g, Layout L, float headerT, float vis, int mx, int my) {
        if (vis < 0.025F) return;
        int stripX = L.pad + 10;
        int stripY = L.headerY + 3;
        int stripH = 24;
        closeBtnW = 86;
        closeBtnH = 22;
        closeBtnX = width - L.pad - closeBtnW - 8;
        closeBtnY = L.headerY + (L.headerH - closeBtnH) / 2;
        int sealCx = closeBtnX - 24;
        int maxTitleW = Math.max(96, sealCx - 20 - stripX);

        if (headerT > 0.04F) {
            float a = headerT * vis;
            panel(g, L.pad, L.headerY, width - L.pad * 2, L.headerH, 0, a);
            // 一道尖锐红线横向划裂去色午夜特快报头
            g.fill(L.pad + 2, L.headerY + 15, width - L.pad - 2, L.headerY + 16, SRETheme.withAlpha(0xFFFF1832, 0.82F * a));
            if (headerT > 0.65F) {
                float dockedA = smoothRange(headerT, 0.65F, 1.0F) * vis;
                erase.renderMastheadTitleStrip(g, stripX, stripY, maxTitleW, stripH, headlineText, dockedA);
                String meta = "THE MIDNIGHT EXPRESS · " + buildRoundMetaLine();
                g.drawString(font, MapUiGraphics.clip(font, meta, maxTitleW),
                        stripX + 2, L.headerY + 32, SRETheme.withAlpha(mutedInk(), dockedA), false);
                String seal = localPlayerParticipated ? Component.translatable(localPlayerWon
                        ? "gui.sre.settlement.seal.victory" : "gui.sre.settlement.seal.defeat").getString() : "观局";
                erase.renderDefacedSeal(g, sealCx, L.headerY + L.headerH * 0.5F, seal, dockedA);
                if (again) {
                    erase.renderAgainButton(g, closeBtnX, closeBtnY, closeBtnW, closeBtnH, dockedA);
                } else {
                    drawMiniButton(g, closeBtnX, closeBtnY, closeBtnW, closeBtnH,
                            CharaEraseTheater.label("close"), false,
                            isInside(mx, my, closeBtnX, closeBtnY, closeBtnW, closeBtnH), 0, dockedA);
                }
            }
        }
        int targetStripW = Math.min(maxTitleW, font.width(CharaFont.text(headlineText)) * 2 + 34);
        erase.renderVerdictBox(g, stripX, stripY, targetStripW, stripH, headlineText, vis);
    }

    private int rail() { return erase == null ? SRETheme.GOLD : 0xFF565B66; }

    private int highlight() { return erase == null ? SRETheme.GILT : 0xFFD2D6DE; }

    private int edge() { return erase == null ? SRETheme.BRONZE : 0xFF3E424B; }

    private int mutedInk() { return erase == null ? SRETheme.GOLD_DIM : 0xFF7D828E; }

    private void panel(GuiGraphics g, int x, int y, int w, int h, int accent, float a) {
        if (erase == null) {
            UiSurface.obsidianPanel(g, x, y, w, h, accent, a);
            return;
        }
        if (w <= 0 || h <= 0 || a <= 0.01F) return;
        // 抽干色彩的真实午夜特快冷灰曜石案卷板（保留原版建筑轮廓与角花，零红粉换皮）
        int x2 = x + w, y2 = y + h;
        g.fillGradient(x + 1, y + 1, x2 - 1, y2 - 1,
                SRETheme.withAlpha(0xFF121318, a), SRETheme.withAlpha(0xFF090A0D, a));
        int glowH = Math.min(22, h / 3);
        if (glowH > 2) {
            g.fillGradient(x + 2, y + 1, x2 - 2, y + 1 + glowH,
                    SRETheme.withAlpha(0xFF5A606D, 0.06F * a), 0x005A606D);
        }
        g.renderOutline(x, y, w, h, SRETheme.withAlpha(0xFF454A54, 0.88F * a));
        if (w > 16) {
            g.fill(x + 6, y + 1, x2 - 6, y + 2, SRETheme.withAlpha(0xFF6B717E, 0.24F * a));
            g.fill(x + 10, y2 - 2, x2 - 10, y2 - 1, SRETheme.withAlpha(0xFF454A54, 0.22F * a));
        }
        if (w >= 44 && h >= 40) {
            int cornerSize = Mth.clamp(Math.min(w, h) / 5, 12, 24);
            UiSurface.drawCornerFiligree(g, x, y, w, h, cornerSize, SRETheme.withAlpha(0xFF555A65, 0.68F * a));
        }
    }

    private void renderMorphingHeroAndMasthead(GuiGraphics g, Layout L, float dt, float headerT,
                                               float deskT, float exitVis, int mouseX, int mouseY) {
        if (erase != null) {
            renderErasedMasthead(g, L, headerT, exitVis, mouseX, mouseY);
            return;
        }
        float drop = CinemaUiBridge.motionEnabled() ? pennantDropSpring.step(1.0F, dt) : 1.0F;
        float cx = width * 0.5F;

        // 顶部报头底座（height=46px，严格预留 CJK 主副标题双行间距，零重叠！）
        if (headerT * exitVis > 0.04F) {
            panel(g, L.pad, L.headerY, width - L.pad * 2, L.headerH, factionAccent, 0.94F * headerT * exitVis);
            g.fillGradient(L.pad + 4, L.headerY + L.headerH - 2, width - L.pad - 4, L.headerY + L.headerH - 1,
                    SRETheme.withAlpha(factionAccent, 0.75F * headerT * exitVis), SRETheme.withAlpha(SRETheme.GILT, 0.35F * headerT * exitVis));
        }

        if (theater == ApocalypseTheater.JUDGE && headerT * exitVis > .04f) {
            int y = L.headerY + L.headerH - 2;
            g.fillGradient(L.pad + 4, y, width - L.pad - 4, y + 3,
                    SRETheme.withAlpha(0xffff2944, headerT * exitVis),
                    SRETheme.withAlpha(0xff397dff, headerT * exitVis));
        }

        // --- A. 唯一胜方旗帜 ---
        int heroFlagScale = height < 290 ? 3 : 4;
        float heroPennantH = (RoleFlagRenderer.BASE_WIDTH * heroFlagScale) * 1.82F * (144.0F / 96.0F);
        float heroRodY = Math.max(24.0F, height * 0.14F) - (1.0F - Mth.clamp(drop, 0.0F, 1.12F)) * 78.0F;
        float heroCy = heroRodY + heroPennantH * 0.5F;

        if (theater != null && CinemaUiBridge.motionEnabled() && headerT < 1) {
            theater.landing(g, cx, heroCy, (timeline - 2.35F) / 1.25F, exitVis * (1 - headerT));
        }

        float dockFlagCx = L.pad + 22.0F;
        float dockFlagCy = L.headerY + L.headerH * 0.5F;

        if (headerT < 0.82F) {
            float fadeOut = (1.0F - smoothRange(headerT, 0.35F, 0.82F)) * exitVis;
            float morphedScale = Mth.lerp(headerT, 1.0F, 0.32F);
            float curX = Mth.lerp(headerT, cx, dockFlagCx);
            float curY = Mth.lerp(headerT, heroRodY, dockFlagCy - 10.0F);
            var pose = g.pose();
            pose.pushPose();
            pose.translate(curX, curY, 0.0F);
            pose.scale(morphedScale, morphedScale, 1.0F);
            if (fadeOut > 0.15F) {
                float rodHalf = (RoleFlagRenderer.BASE_WIDTH * heroFlagScale) * 1.08F;
                g.fill(Math.round(-rodHalf), -2, Math.round(rodHalf), 1, SRETheme.withAlpha(SRETheme.GILT, fadeOut * 0.90F));
            }
            RoleFlagRenderer.drawWavingVelvetPennantFlag(g, winFlagSprite, 0.0F, 0.0F, heroFlagScale,
                    factionAccent, Mth.clamp(drop, 0.0F, 1.0F) * fadeOut, false, 0.0F,
                    ambientTime, 0.52F, 0.0F);
            pose.popPose();
        }
        if (headerT > 0.32F) {
            float miniIn = smoothRange(headerT, 0.32F, 0.82F) * exitVis;
            RoleFlagRenderer.drawMiniCrestFlag(g, winFlagSprite, dockFlagCx, dockFlagCy, factionAccent, miniIn);
        }

        // --- B. 唯一胜负宣言标题（真实 CJK 1.4x 行距：46px 报头里主标题 y+7，副标题 y+31，彻底不重叠！） ---
        float textIn = theater == null ? SRETheme.easeOutCubic(Mth.clamp((timeline - 0.22F) / 0.44F, 0.0F, 1.0F))
                : smoothRange(timeline, 1.5F, 2.25F);
        float heroTitleY = Math.min(height - 96.0F, heroRodY + heroPennantH + 22.0F);
        int heroFontPx = width >= 540 ? 26 : 20;
        int dockFontPx = 14;
        int dockTitleX = L.pad + 42;
        int dockTitleY = L.headerY + 7;
        int rightReserve = (deskT > 0.05F ? 138 : 68);
        int dockMaxW = Math.max(90, width - L.pad * 2 - 48 - rightReserve);

        if (headerT < 0.55F && textIn * exitVis > 0.02F) {
            float heroAlpha = (1.0F - smoothRange(headerT, 0.12F, 0.55F)) * textIn * exitVis;
            int drawY = Math.round(Mth.lerp(headerT, heroTitleY, dockTitleY));
            int drawPx = Math.round(Mth.lerp(headerT, heroFontPx, dockFontPx));
            int revealHalf = Math.max(14, Math.round((width * 0.44F) * textIn));
            g.enableScissor(Math.round(cx) - revealHalf, drawY - 12, Math.round(cx) + revealHalf, drawY + Math.round(drawPx * 1.5F) + 22);
            CinemaUiBridge.drawHeadline(g, headlineText, Math.round(cx), drawY, drawPx, width - 64,
                    SRETheme.withAlpha(SRETheme.IVORY, heroAlpha), false);
            float glintT = theater == null ? Mth.clamp((timeline - 0.52F) / 0.80F, 0.0F, 1.0F)
                    : smoothRange(timeline, 2.35F, 3.60F);
            if (glintT > 0.01F && glintT < 0.99F) {
                CinemaUiBridge.drawHeadlineGlint(g, headlineText, Math.round(cx), drawY, drawPx,
                        width - 64, glintT, heroAlpha * 0.88F);
            }
            g.disableScissor();
            int divY = drawY + Math.round(drawPx * 1.42F) + 8;
            CinemaUiBridge.drawDivider(g, Math.round(cx), divY,
                    Math.round(Math.min(300, width - 120) * textIn), heroAlpha * 0.90F);
            if (!subtitleText.isBlank()) {
                g.drawCenteredString(font, MapUiGraphics.clip(font, subtitleText, width - 96),
                        Math.round(cx), divY + 10, SRETheme.withAlpha(SRETheme.BODY, heroAlpha));
            }
        }
        if (headerT > 0.25F) {
            float mastAlpha = smoothRange(headerT, 0.25F, 0.78F) * exitVis;
            CinemaUiBridge.drawLeftText(g, headlineText, dockTitleX, dockTitleY, dockFontPx, dockMaxW,
                    SRETheme.withAlpha(SRETheme.IVORY, mastAlpha), true);
            String meta = "THE MIDNIGHT EXPRESS - " + buildRoundMetaLine();
            g.drawString(font, MapUiGraphics.clip(font, meta, dockMaxW), dockTitleX, L.headerY + 31,
                    SRETheme.withAlpha(SRETheme.GOLD_DIM, mastAlpha), false);
        }

        // --- C. 唯一命运火漆印 ---
        float stampTime = theater == null ? 0.46F : 2.35F;
        if (timeline >= stampTime) {
            float sealImpact = CinemaUiBridge.motionEnabled() ? sealImpactSpring.step(1.0F, dt) : 1.0F;
            float heroSealX = Math.min(width - 54.0F, cx + Math.max(108.0F, width * 0.22F));
            float heroSealY = Math.min(heroTitleY - 26.0F, heroCy + 10.0F);
            float dockSealX = width - L.pad - (deskT > 0.05F ? 108.0F : 28.0F);
            float dockSealY = L.headerY + L.headerH * 0.5F;

            float sx = Mth.lerp(headerT, heroSealX, dockSealX);
            float sy = Mth.lerp(headerT, heroSealY, dockSealY);
            float size = Mth.lerp(headerT, 60.0F, 32.0F);
            float impactScale = headerT < 0.05F
                    ? ((1.0F + Math.max(0.0F, 1.0F - sealImpact) * 0.50F) * Mth.clamp(sealImpact, 0.0F, 1.08F))
                    : 1.0F;
            String sealLabel = !localPlayerParticipated
                    ? "观局"
                    : Component.translatable(localPlayerWon ? "gui.sre.settlement.victory_seal" : "gui.sre.settlement.defeat_seal").getString();
            UiSurface.SealStyle style = !localPlayerParticipated
                    ? UiSurface.SealStyle.SILVER
                    : (localPlayerWon ? UiSurface.SealStyle.GOLD : UiSurface.SealStyle.SILVER);
            UiSurface.drawWaxSeal(g, font, sx, sy, size, sealLabel, style, impactScale, Mth.clamp(sealImpact, 0.0F, 1.0F) * exitVis);

            float rippleT = (timeline - stampTime) / 0.60F;
            if (rippleT >= 0.0F && rippleT < 1.0F && headerT < 0.2F && CinemaUiBridge.motionEnabled()) {
                var rip = CinemaUiBridge.quads(g, true);
                Matrix4f m = g.pose().last().pose();
                float r = 24.0F + SRETheme.easeOutCubic(rippleT) * 52.0F;
                CinemaUiBridge.putRing(rip, m, sx, sy, r - 2.0F, r,
                        SRETheme.withAlpha(localPlayerWon ? SRETheme.GILT : 0xFFAAB8CC, (1.0F - rippleT) * 0.72F * exitVis), 32);
            }
        }

        // --- D. 报头右端「合上案卷」按钮 ---
        if (deskT > 0.30F) {
            float btnAlpha = smoothRange(deskT, 0.30F, 0.90F) * exitVis;
            closeBtnW = 78;
            closeBtnH = 22;
            closeBtnX = width - L.pad - closeBtnW - 10;
            closeBtnY = L.headerY + (L.headerH - closeBtnH) / 2;
            boolean hovClose = isInside(mouseX, mouseY, closeBtnX, closeBtnY, closeBtnW, closeBtnH);
            drawMiniButton(g, closeBtnX, closeBtnY, closeBtnW, closeBtnH,
                    Component.translatable("gui.sre.settlement.close").getString(),
                    false, hovClose, SRETheme.GOLD, btnAlpha);
        } else {
            closeBtnW = 0;
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 3. Hero Morph #2：唯一 MVP 头版号外剪报（中心聚光灯 ──▶ 左上证物席）
    // ══════════════════════════════════════════════════════════════════

    private void renderMorphingMvpEvidence(GuiGraphics g, Layout L, float mvpInT, float deskT) {
        if (mvpEntry == null) {
            return;
        }
        int roleCol = roleColor(findRole(mvpEntry.roleId()));

        // A. 聚光灯中心特写态的外接盒
        float spotW = Mth.clamp(width * 0.48F, 246.0F, 360.0F);
        float spotH = Mth.clamp(height * 0.46F, 134.0F, 178.0F);
        float spotCx = width * 0.5F;
        float spotCy = height * 0.53F + (1.0F - mvpInT) * 64.0F;
        float spotTilt = Mth.lerp(mvpInT, -8.5F, -1.8F);

        // B. 案卷桌唯一证物席的外接盒（数学严丝合缝，绝不撞勋章/顶栏/右桌！）
        float dockW = L.mvpW;
        float dockH = L.mvpH;
        float dockCx = L.mvpX + dockW * 0.5F;
        float dockCy = L.mvpY + dockH * 0.5F;
        float dockTilt = L.wide ? -0.9F : 0.0F;

        float curCx = Mth.lerp(deskT, spotCx, dockCx);
        float curCy = Mth.lerp(deskT, spotCy, dockCy);
        float curW = Mth.lerp(deskT, spotW, dockW);
        float curH = Mth.lerp(deskT, spotH, dockH);
        float curTilt = Mth.lerp(deskT, spotTilt, dockTilt);

        // 体积舞台聚光灯（中心特写时耀眼摇曳，落桌后温柔收拢成暖色台灯晕）
        float spotStrength = mvpInT * (1.0F - deskT * 0.78F);
        if (erase == null && !CinemaUiBridge.fast() && spotStrength > 0.03F) {
            float sway = CinemaUiBridge.motionEnabled() ? Mth.sin(ambientTime * 1.15F) * 14.0F : 0.0F;
            var beam = CinemaUiBridge.quads(g, true);
            Matrix4f m = g.pose().last().pose();
            int cTop = SRETheme.withAlpha(0xFFFFE5A6, 0.20F * spotStrength);
            int cBot = 0x00FFE5A6;
            CinemaUiBridge.putQuad(beam, m,
                    curCx - 28.0F + sway, L.headerY + L.headerH, cTop,
                    curCx + 28.0F + sway, L.headerY + L.headerH, cTop,
                    curCx + curW * 0.72F, curCy + curH * 0.78F, cBot,
                    curCx - curW * 0.72F, curCy + curH * 0.78F, cBot);
        }

        // 绘制斜置《午夜特快号外》拍立得剪报主体
        var pose = g.pose();
        pose.pushPose();
        pose.translate(curCx, curCy, 0.0F);
        if (Math.abs(curTilt) > 0.05F && CinemaUiBridge.motionEnabled()) {
            pose.mulPose(new Quaternionf().rotationZ(curTilt * Mth.DEG_TO_RAD));
        }

        int x = Math.round(-curW * 0.5F);
        int y = Math.round(-curH * 0.5F);
        int iw = Math.max(80, Math.round(curW));
        int ih = Math.max(44, Math.round(curH));

        int ink = erase == null ? SRETheme.GILT : 0xFF7D828E;
        boolean charaMvp = erase != null && mvpEntry.winner();
        // 背后柔和阴影与鎏金背光（Chara 抹除态零光晕）
        if (erase == null) {
            CinemaUiBridge.fillRadialGlow(g, 0, 0, curW * 0.62F, curH * 0.68F,
                    SRETheme.withAlpha(ink, (0.28F - deskT * 0.14F) * mvpInT), 0x00F3CF83, true);
        }
        g.fill(x + 4, y + 5, x + iw + 4, y + ih + 5, SRETheme.withAlpha(0xFF040307, 0.62F * mvpInT));

        // 曜石雕花号外剪报卡片
        panel(g, x, y, iw, ih, ink, 0.96F * mvpInT);
        // 号外顶部红金报眉细带（抹除态改为冷灰细带）
        g.fillGradient(x + 4, y + 3, x + iw - 4, y + 6,
                SRETheme.withAlpha(ink, 0.90F * mvpInT),
                SRETheme.withAlpha(erase == null ? roleCol : 0xFF454A54, 0.72F * mvpInT));

        if (!L.wide && deskT > 0.55F) {
            // 极窄屏停靠紧凑单行条布局（绝不挤爆！）
            int av = Math.max(24, ih - 14);
            if (mvpEntry.dead() && mvpEntry.killedBySnowHunter()) {
                snowHunterAnim.renderVictimAvatar(g, RoundSettlementClient.resolveAvatarSkin(mvpEntry.uuid()),
                        mvpEntry.uuid(), x + 8, y + (ih - av) / 2, av, mvpInT, false);
            } else {
                UiSurface.drawPlayerAvatarTexture(g, RoundSettlementClient.resolveAvatarSkin(mvpEntry.uuid()),
                        x + 8, y + (ih - av) / 2, av, mvpInT, false);
            }
            int tx = x + 14 + av;
            int avail = Math.max(40, iw - (tx - x) - 34);
            if (charaMvp) {
                var head = CharaFont.text("ROUND MVP · Chara  LV 20");
                g.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(head, avail)),
                        tx, y + 9, SRETheme.withAlpha(0xFFFF1832, mvpInT), false);
            } else {
                g.drawString(font, MapUiGraphics.clip(font, "ROUND MVP · " + mvpEntry.name(), avail),
                        tx, y + 9, SRETheme.withAlpha(ink, mvpInT), false);
            }
            String sub = (charaMvp ? "Chara · " : displayRoleName(mvpEntry) + " · ") + buildPlayerMicroStats(mvpEntry);
            g.drawString(font, MapUiGraphics.clip(font, sub, avail), tx, y + 23,
                    SRETheme.withAlpha(erase == null ? SRETheme.BODY : 0xFF9EA3AE, mvpInT), false);
            RoleFlagRenderer.drawMiniCrestFlag(g, RoleFlagRenderer.resolveRoleSpriteById(mvpEntry.roleId()),
                    x + iw - 18, y + ih * 0.5F, erase == null ? roleCol : 0xFF6B717E, mvpInT);
        } else {
            // 宽屏 / 特写完整号外拍立得构图：左侧八角雕花肖像 + 右上黄铜回形针别住风动职业旗 + 下方打字机铭文
            int headerBandH = ih >= 120 ? 18 : 13;
            String mastText = ih >= 120 ? "EXTRA · ROUND MVP" : "ROUND MVP";
            g.drawString(font, mastText, x + 10, y + 8, SRETheme.withAlpha(ink, mvpInT), false);

            int innerTop = y + headerBandH + 6;
            int frameSize = Mth.clamp(Math.min(Math.round(iw * 0.34F), ih - headerBandH - 22), 44, 82);
            int frameX = x + 10;
            int frameY = innerTop + Math.max(0, (ih - headerBandH - 14 - frameSize) / 2);

            int hardware = erase == null ? 0xFFFFFFFF : 0xFF7B808C;
            CinemaSculptAssets.draw(g, CinemaSculptAssets.Art.MVP_PORTRAIT_FRAME,
                    frameX, frameY, frameSize, frameSize, SRETheme.withAlpha(hardware, mvpInT));
            int padAv = Math.max(6, Math.round(frameSize * 0.14F));
            if (mvpEntry.dead() && mvpEntry.killedBySnowHunter()) {
                snowHunterAnim.renderVictimAvatar(g, RoundSettlementClient.resolveAvatarSkin(mvpEntry.uuid()),
                        mvpEntry.uuid(), frameX + padAv, frameY + padAv, frameSize - padAv * 2, mvpInT, false);
            } else {
                UiSurface.drawPlayerAvatarTexture(g, RoundSettlementClient.resolveAvatarSkin(mvpEntry.uuid()),
                        frameX + padAv, frameY + padAv, frameSize - padAv * 2, mvpInT, mvpEntry.dead());
            }

            // 右上角：真实黄铜回形针别住的 MVP 职业挂旗（抹除态去色静止）
            int flagScale = (deskT < 0.45F && ih >= 140) ? 2 : 1;
            int flagZoneW = flagScale == 2 ? 50 : 28;
            float flagRodX = x + iw - flagZoneW * 0.5F - 6.0F;
            float flagRodY = y + headerBandH + 4.0F;
            RoleFlagRenderer.drawWavingVelvetPennantFlag(g, RoleFlagRenderer.resolveRoleSpriteById(mvpEntry.roleId()),
                    flagRodX, flagRodY, flagScale, erase == null ? roleCol : 0xFF646975, mvpInT, false, 3.5F,
                    erase == null ? ambientTime : 0F, 0.38F, 0.9F);
            CinemaSculptAssets.draw(g, CinemaSculptAssets.Art.BRASS_PAPERCLIP,
                    Math.round(flagRodX - 7.0F), Math.round(flagRodY - 12.0F), 14, 24,
                    SRETheme.withAlpha(hardware, mvpInT));

            // 中间文本区（严格锁死左=头像右边+10、右=挂旗左边-8，零碰撞！）
            int infoX = frameX + frameSize + 10;
            int infoRight = Math.round(flagRodX - flagZoneW * 0.5F - 6.0F);
            int infoW = Math.max(48, infoRight - infoX);

            if (charaMvp) {
                // 次元侵入剪报：原玩家名灰淡显示并被尖锐红线划掉，下方纯黑红框 ut_pixel 覆写 Chara / LV 20
                String origClip = MapUiGraphics.clip(font, mvpEntry.name(), infoW);
                g.drawString(font, origClip, infoX, innerTop + 2, SRETheme.withAlpha(0xFF686D78, mvpInT), false);
                g.fill(infoX - 1, innerTop + 6, infoX + font.width(origClip) + 1, innerTop + 7,
                        SRETheme.withAlpha(0xFFFF1832, mvpInT));

                int tagY = innerTop + 14;
                var charaTag = CharaFont.text("♥ Chara");
                int tagW = Math.min(infoW, font.width(charaTag) + 8);
                g.fill(infoX - 2, tagY - 1, infoX - 2 + tagW, tagY + 11, SRETheme.withAlpha(0xFF000000, mvpInT));
                g.renderOutline(infoX - 2, tagY - 1, tagW, 12, SRETheme.withAlpha(0xFFFF1832, mvpInT));
                g.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(charaTag, Math.max(12, tagW - 6))),
                        infoX + 1, tagY + 1, SRETheme.withAlpha(0xFFFF1832, mvpInT), false);

                int lvY = tagY + 14;
                if (lvY + 9 < y + ih - 5) {
                    g.drawString(font, CharaFont.text("LV 20"), infoX, lvY, SRETheme.withAlpha(0xFFFFFFFF, mvpInT), false);
                }
                int statY = lvY + 12;
                if (statY + 9 < y + ih - 5) {
                    g.drawString(font, MapUiGraphics.clip(font, buildPlayerMicroStats(mvpEntry), infoW),
                            infoX, statY, SRETheme.withAlpha(mutedInk(), mvpInT), false);
                }
            } else {
                // 复古打字机逐字敲击姓名（真实 CJK 1.4x 行距，杜绝与下方职业名相撞！）
                String fullName = mvpEntry.name();
                int nameSize = ih >= 142 ? 15 : 12;
                float reveal = CinemaUiBridge.motionEnabled() && deskT < 0.05F
                        ? Mth.clamp((timeline - apocalypseOffset() - 1.98F) * 26 / Math.max(1, fullName.length()), 0, 1) : 1;
                if (reveal < 1) g.enableScissor(infoX, innerTop, infoX + Math.round(infoW * reveal), innerTop + nameSize + 7);
                try {
                    CinemaUiBridge.drawLeftText(g, fullName, infoX, innerTop + 3, nameSize, infoW,
                            SRETheme.withAlpha(erase == null ? SRETheme.IVORY : 0xFFC2C6D0, mvpInT), true);
                } finally {
                    if (reveal < 1) g.disableScissor();
                }

                int roleY = innerTop + Math.round(nameSize * 1.42F) + 8;
                String roleLabel = displayRoleName(mvpEntry);
                int mvpRoleCol = erase != null ? 0xFF8C919D : (isFriskEntry(mvpEntry) ? 0xFFFFDA69 : roleCol);
                if (roleY + 10 < y + ih - 6) {
                    g.drawString(font, MapUiGraphics.clip(font, roleLabel, infoW),
                            infoX, roleY, SRETheme.withAlpha(mvpRoleCol, mvpInT), false);
                }

                int statY = roleY + 13;
                String stats = buildPlayerMicroStats(mvpEntry);
                if (statY + 10 < y + ih - 6) {
                    g.drawString(font, MapUiGraphics.clip(font, stats, infoW),
                            infoX, statY, SRETheme.withAlpha(ink, mvpInT), false);
                }

                int badgeY = statY + 13;
                if (badgeY + 10 < y + ih - 5) {
                    String mvpSub = Component.translatable("gui.sre.settlement.mvp_badge").getString();
                    g.drawString(font, MapUiGraphics.clip(font, mvpSub, infoW),
                            infoX, badgeY, SRETheme.withAlpha(SRETheme.BODY, mvpInT * 0.90F), false);
                }
            }
        }

        pose.popPose();
    }

    // ══════════════════════════════════════════════════════════════════
    // 4. 午夜侦探案卷桌（左列红金丝线勋章 + 右桌全员证物相片墙 / 凶案红线电报轴 & 心电图）
    // ══════════════════════════════════════════════════════════════════

    private void renderCaseboardDesk(GuiGraphics g, Layout L, int mouseX, int mouseY, float dt, float deskT) {
        // A. 宽屏左侧下半区：红金案情丝线牵连的最多 3 枚 Skija 高光铜勋章
        float medals = erase == null ? deskT : deskT * erase.fraction(CharaEraseTheater.DESK, CharaEraseTheater.DESK + 0.35F);
        if (L.wide && L.medalsH >= 48 && medals > .025F) {
            renderCaseboardMedalsColumn(g, L, medals);
        }

        // B. 右侧主案卷桌面（黄铜索引书签 + 内容裁剪区）
        int dx = L.deskX;
        int dy = erase != null ? L.deskY : L.deskY + Math.round((1.0F - deskT) * 24.0F);
        int dw = L.deskW;
        int dh = L.deskH;
        panel(g, dx, dy, dw, dh, rail(), 0.92F * deskT);

        // 双黄铜索引书签栏
        int tabBarY = dy + 8;
        tabCastW = Math.min(116, Math.max(76, (dw - 36) / 2));
        tabTeleW = tabCastW;
        tabCastH = 21;
        tabTeleH = 21;
        tabCastX = dx + 10;
        tabCastY = tabBarY;
        tabTeleX = tabCastX + tabCastW + 6;
        tabTeleY = tabBarY;

        drawMiniButton(g, tabCastX, tabCastY, tabCastW, tabCastH,
                Component.translatable("gui.sre.settlement.tab.cast").getString(),
                activeTab == Tab.CAST, isInside(mouseX, mouseY, tabCastX, tabCastY, tabCastW, tabCastH),
                highlight(), deskT);
        drawMiniButton(g, tabTeleX, tabTeleY, tabTeleW, tabTeleH,
                Component.translatable("gui.sre.settlement.tab.telegraph").getString(),
                activeTab == Tab.TELEGRAPH, isInside(mouseX, mouseY, tabTeleX, tabTeleY, tabTeleW, tabTeleH),
                highlight(), deskT);

        // 右上角事件/人数微标
        String countTag = activeTab == Tab.CAST
                ? (snapshot.players().size() + " 位登车旅客")
                : (snapshot.timeline().size() + " 份发报记录");
        if (dw - (tabTeleX + tabTeleW - dx) > font.width(countTag) + 18) {
            g.drawString(font, countTag, dx + dw - 12 - font.width(countTag), tabBarY + 6,
                    SRETheme.withAlpha(mutedInk(), deskT), false);
        }
        g.fill(dx + 10, tabBarY + 25, dx + dw - 10, tabBarY + 26, SRETheme.withAlpha(rail(), 0.35F * deskT));

        int viewX = dx + 10;
        int viewY = tabBarY + 30;
        int viewW = dw - 20;
        int viewH = Math.max(48, dy + dh - viewY - 8);

        scrollY = SRETheme.approach(scrollY, scrollTargetY, dt, 16.0F);
        if (activeTab == Tab.CAST) {
            renderCastPolaroids(g, viewX, viewY, viewW, viewH, mouseX, mouseY, deskT);
        } else {
            renderMurderWebTelegraph(g, viewX, viewY, viewW, viewH, mouseX, mouseY, deskT);
        }
    }

    private void renderCaseboardMedalsColumn(GuiGraphics g, Layout L, float deskT) {
        int x = L.leftX;
        int y = L.medalsY + Math.round((1.0F - deskT) * 20.0F);
        int w = L.leftW;
        int h = L.medalsH;

        panel(g, x, y, w, h, edge(), 0.88F * deskT);
        CinemaUiBridge.drawDiamond(g, x + 12, y + 12, 2, SRETheme.withAlpha(highlight(), deskT));
        g.drawString(font, "本局高光勋章", x + 19, y + 8, SRETheme.withAlpha(highlight(), deskT), false);
        g.fill(x + 10, y + 21, x + w - 10, y + 22, SRETheme.withAlpha(rail(), 0.32F * deskT));

        List<HighlightAward> awards = snapshot.awards();
        if (awards.isEmpty()) {
            g.drawCenteredString(font, "本局平稳落幕", x + w / 2, y + h / 2, SRETheme.withAlpha(SRETheme.MUTED, deskT));
            return;
        }

        // 从上方 MVP 证物席连下的精致红金侦探丝线！
        if (mvpEntry != null) {
            var thread = CinemaUiBridge.quads(g, false);
            Matrix4f m = g.pose().last().pose();
            CinemaUiBridge.putStrokeSegment(thread, m,
                    L.mvpX + L.mvpW * 0.5F, L.mvpY + L.mvpH - 2.0F,
                    x + 24.0F, y + 26.0F, 1.2F, SRETheme.withAlpha(SRETheme.SIGNAL, 0.65F * deskT));
            CinemaUiBridge.putDiamond(thread, m, x + 24.0F, y + 26.0F, 2.6F, SRETheme.withAlpha(highlight(), deskT));
        }

        int maxMedals = Math.min(3, Math.max(1, (h - 26) / 38));
        int shown = Math.min(maxMedals, awards.size());
        int rowH = Math.min(44, (h - 28) / Math.max(1, shown));
        CinemaSculptAssets.Art[] defaults = {
                CinemaSculptAssets.Art.MEDAL_HUNTER,
                CinemaSculptAssets.Art.MEDAL_PASSENGER,
                CinemaSculptAssets.Art.MEDAL_SURVIVOR
        };
        for (int i = 0; i < shown; i++) {
            HighlightAward aw = awards.get(i);
            int ry = y + 25 + i * rowH;
            int iconSize = Math.min(32, rowH - 6);
            CinemaSculptAssets.Art art = pickMedalArt(aw.titleKey(), defaults[i % defaults.length]);
            CinemaSculptAssets.draw(g, art, x + 8, ry + (rowH - iconSize) / 2, iconSize, iconSize,
                    SRETheme.withAlpha(erase == null ? 0xFFFFFFFF : 0xFF8C919C, deskT));
            int tx = x + 14 + iconSize;
            int avail = Math.max(36, w - (tx - x) - 8);
            String title = Component.translatableWithFallback(aw.titleKey(), aw.titleKey()).getString();
            g.drawString(font, MapUiGraphics.clip(font, title, avail), tx, ry + 5,
                    SRETheme.withAlpha(highlight(), deskT), false);
            boolean isErasedAward = erasedWinner != null && erasedWinner.equals(aw.playerUuid());
            if (isErasedAward) {
                var sub = CharaFont.text("Chara · " + aw.valueText());
                g.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(sub, avail)),
                        tx, ry + 18, SRETheme.withAlpha(0xFFFF1832, deskT), false);
            } else {
                g.drawString(font, MapUiGraphics.clip(font, aw.playerName() + " · " + aw.valueText(), avail),
                        tx, ry + 18, SRETheme.withAlpha(erase == null ? SRETheme.BODY : 0xFF9EA3AE, deskT), false);
            }
        }
    }

    /** 页签 ①：全员证物相片墙（2× 角色专属旗帜 + 银盐阵亡斜红痕 + 本人呼吸金框 + 悬停微浮）。 */
    private void renderCastPolaroids(GuiGraphics g, int x, int y, int w, int h,
                                     int mouseX, int mouseY, float alpha) {
        if (factionGroups.isEmpty()) {
            g.drawCenteredString(font, Component.translatable("gui.sre.settlement.no_players"),
                    x + w / 2, y + h / 2, SRETheme.withAlpha(SRETheme.MUTED, alpha));
            maxScrollY = 0.0F;
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        UUID localId = (mc != null && mc.player != null) ? mc.player.getUUID() : null;

        int listW = w - UiSurface.SCROLL_WIDTH - 4;
        int cols = listW >= 460 ? 3 : (listW >= 250 ? 2 : 1);
        int gapX = 7;
        int gapY = 6;
        int cardW = (listW - gapX * (cols - 1)) / cols;
        int cardH = snapshot.players().size() >= 18 ? 46 : 52;
        int groupHeadH = 19;

        int totalH = 0;
        for (FactionGroup grp : factionGroups) {
            int rows = (grp.entries.size() + cols - 1) / cols;
            totalH += groupHeadH + rows * (cardH + gapY) + 6;
        }
        maxScrollY = Math.max(0.0F, totalH - h);
        scrollTargetY = Mth.clamp(scrollTargetY, 0.0F, maxScrollY);

        g.enableScissor(x, y, x + w, y + h);
        int cursorY = y - Math.round(scrollY);
        int animIdx = 0;
        int loserIdx = 0;

        for (FactionGroup grp : factionGroups) {
            int grpCol = erase == null ? grp.accentColor : (grp.hasWinner ? 0xFFFF1832 : 0xFF7D828E);
            if (cursorY + groupHeadH >= y - 4 && cursorY <= y + h + 4) {
                g.fill(x, cursorY + 4, x + 3, cursorY + 14, SRETheme.withAlpha(grpCol, alpha));
                String head = grp.label + "  (" + grp.aliveCount + "/" + grp.entries.size() + ")";
                g.drawString(font, head, x + 8, cursorY + 5, SRETheme.withAlpha(grpCol, alpha), false);
                g.fillGradient(x + 12 + font.width(head), cursorY + 9, x + listW, cursorY + 10,
                        SRETheme.withAlpha(grpCol, 0.40F * alpha), grpCol & 0x00FFFFFF);
            }
            cursorY += groupHeadH;

            for (int i = 0; i < grp.entries.size(); i++) {
                int col = i % cols;
                int row = i / cols;
                int cx = x + col * (cardW + gapX);
                int cy = cursorY + row * (cardH + gapY);
                PlayerEntry p = grp.entries.get(i);
                int curLoserIdx = !p.winner() ? loserIdx++ : -1;
                if (cy + cardH >= y - 6 && cy <= y + h + 6) {
                    boolean isSelf = localId != null && localId.equals(p.uuid());
                    if (erase != null && !p.winner() && erase.renderLoserCover(g, cx, cy, cardW, cardH, curLoserIdx, alpha)) {
                        animIdx++;
                        continue;
                    }
                    boolean hov = isInside(mouseX, mouseY, cx, cy, cardW, cardH) && mouseY >= y && mouseY < y + h;
                    if (hov) {
                        hoveredPlayer = p;
                    }
                    float cardWave = erase != null ? alpha : Mth.clamp((alpha - animIdx * 0.02F) * 1.4F, 0.0F, 1.0F);
                    renderSinglePolaroidCard(g, p, cx, cy - (hov ? 2 : 0), cardW, cardH,
                            grpCol, isSelf, hov, cardWave);
                }
                animIdx++;
            }
            int rows = (grp.entries.size() + cols - 1) / cols;
            cursorY += rows * (cardH + gapY) + 6;
        }
        g.disableScissor();

        if (maxScrollY > 1.0F) {
            int thumbH = Math.max(22, Math.round(h * (h / (float) Math.max(1, totalH))));
            int thumbY = y + Math.round((h - thumbH) * (scrollY / maxScrollY));
            drawSettlementScrollbar(g, x + w - UiSurface.SCROLL_WIDTH, y, h, thumbY, thumbH, alpha);
        }
    }

    private void renderSinglePolaroidCard(GuiGraphics g, PlayerEntry p, int x, int y, int w, int h,
                                          int teamAccent, boolean isSelf, boolean hovered, float alpha) {
        if (alpha <= 0.02F) {
            return;
        }
        int roleCol = roleColor(findRole(p.roleId()));
        boolean winner = erase != null && p.winner();
        int accent = isSelf ? highlight() : (p.winner() ? teamAccent : SRETheme.BORDER);
        if (hovered && erase == null) {
            CinemaUiBridge.fillRadialGlow(g, x + w * 0.5F, y + h * 0.5F, w * 0.60F, h * 0.72F,
                    SRETheme.withAlpha(roleCol, 0.22F * alpha), roleCol & 0x00FFFFFF, true);
        }
        if (winner) {
            erase.renderWinnerUtCardFrame(g, x, y, w, h, hovered, alpha);
        } else if (erase != null) {
            g.fill(x, y, x + w, y + h, SRETheme.withAlpha(hovered ? 0xFF1A1C23 : 0xFF111217, alpha));
            g.renderOutline(x, y, w, h, SRETheme.withAlpha(hovered ? 0xFF8A909E : 0xFF424752, alpha));
        } else {
            UiSurface.controlCard(g, x, y, w, h, hovered ? 1.0F : 0.0F, p.winner() || isSelf, true, accent, alpha * 0.94F);
        }

        // 左侧复古肖像框（被雪原猎手击杀时播放「瞄准镜锁定 → 狙击枪射击弹孔 → 红 X」专属处决动画）
        int avSize = Math.min(30, h - 14);
        int avX = x + 6;
        int avY = y + (h - avSize) / 2;
        boolean snowHunterVictim = p.dead() && p.killedBySnowHunter();
        if (snowHunterVictim) {
            snowHunterAnim.renderVictimAvatarBase(g, RoundSettlementClient.resolveAvatarSkin(p.uuid()),
                    p.uuid(), avX, avY, avSize, alpha);
        } else {
            UiSurface.drawPlayerAvatarTexture(g, RoundSettlementClient.resolveAvatarSkin(p.uuid()),
                    avX, avY, avSize, alpha, p.dead());
        }

        // 右侧 2× 锐利角色专属旗帜（严格按卡片高度防溢出）
        int flagScale = h >= 48 && w >= 140 ? 2 : 1;
        int flagBoxW = RoleFlagRenderer.BASE_WIDTH * flagScale + Math.max(2, flagScale + 1) * 2;
        int flagBoxH = RoleFlagRenderer.BASE_HEIGHT * flagScale + Math.max(2, flagScale + 1) * 2;
        int flagX = x + w - flagBoxW - 6;
        int flagY = y + (h - flagBoxH) / 2;
        int flagAccent = winner ? 0xFFFF1832 : (erase != null ? 0xFF6B717E : roleCol);
        RoleFlagRenderer.drawFramedFlag(g, RoleFlagRenderer.resolveRoleSpriteById(p.roleId()),
                flagX, flagY, flagScale, flagAccent, alpha, p.dead());

        // 中部文案：玩家名 (+ 胜者 / YOU 角标) + 职业名 + 微战绩（无缺字特殊符号）
        int tx = avX + avSize + 7;
        int avail = Math.max(32, flagX - tx - 5);
        String prefix = p.winner() ? "[胜] " : "";
        String nameLine = prefix + p.name() + (isSelf ? " [你]" : "");
        int nameCol = erase != null ? 0xFFAEB3BE : (isSelf ? highlight() : (p.dead() ? SRETheme.MUTED : SRETheme.IVORY));
        boolean chara = org.agmas.noellesroles.role.ModRoles.CHARA.identifier().toString().equals(p.roleId());
        boolean frisk = chara && isFriskEntry(p);
        var alias = chara && !frisk && (erase == null || erase.time() >= CharaEraseTheater.INVASION)
                ? CharaIdentityClient.settlementName(p.uuid(), p.name(), prefix, isSelf, winner) : null;
        boolean selfGlitch = false;
        if (erase != null && isSelf && p.dead()) {
            if (hovered && !selfHover) hoverSince = ambientTime;
            selfHover = hovered;
            if (hovered && ambientTime - hoverSince < 0.15F && CharaEraseTheater.full()) {
                selfGlitch = true;
                nameLine = "_".repeat(Math.max(4, p.name().length()));
            }
        }
        if (winner) {
            var utName = alias != null ? alias : CharaFont.text("♥ Chara" + (isSelf ? " [你]" : ""));
            g.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(utName, avail)),
                    tx, y + 7, SRETheme.withAlpha(0xFFFF1832, alpha), false);
            g.drawString(font, CharaFont.text("LV 20"), tx, y + 19, SRETheme.withAlpha(0xFFFFFFFF, alpha), false);
            var utStats = CharaFont.text(buildPlayerMicroStats(p));
            g.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(utStats, avail)),
                    tx, y + h - 13, SRETheme.withAlpha(0xFF9EA3AE, alpha), false);
        } else {
            if (alias != null) {
                g.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(alias, avail)),
                        tx, y + 7, SRETheme.withAlpha(0xFFFF1832, alpha), false);
            } else if (selfGlitch) {
                var blank = CharaFont.text(nameLine);
                g.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(blank, avail)),
                        tx, y + 7, SRETheme.withAlpha(0xFFFFFFFF, alpha), false);
            } else {
                String clipped = MapUiGraphics.clip(font, nameLine, avail);
                g.drawString(font, clipped, tx, y + 7, SRETheme.withAlpha(nameCol, alpha), false);
                if (erase != null) {
                    g.fill(tx - 1, y + 11, tx + font.width(clipped) + 1, y + 12,
                            SRETheme.withAlpha(0xFFFF1832, alpha));
                }
            }
            int subCol = erase != null
                    ? SRETheme.blendColors(roleCol, 0xFF7D828E, 0.72F)
                    : (frisk ? 0xFFFFDA69 : p.dead() ? SRETheme.blendColors(roleCol, 0xFF7D8594, 0.55F) : roleCol);
            g.drawString(font, MapUiGraphics.clip(font, frisk ? "Frisk" : roleDisplayName(p.roleId()), avail),
                    tx, y + 19, SRETheme.withAlpha(subCol, alpha), false);
            g.drawString(font, MapUiGraphics.clip(font, buildPlayerMicroStats(p), avail),
                    tx, y + h - 13, SRETheme.withAlpha(erase != null ? 0xFF7D828E : (p.dead() ? 0xFFA36A6E : mutedInk()), alpha), false);
        }
        if (!winner) CharaUiMeta.scar(g, avX, avY, avSize, isSelf, timeline >= deskEndTime() && peace == null);
        if (snowHunterVictim) {
            snowHunterAnim.renderVictimOverlay(g, p.uuid(), avX, avY, avSize, alpha, true);
        }
        if (peace != null && peace.scarred()) CharaPeace.cross(g, x + 4, y + 3, w - 8, h - 6);
    }

    /** 页签 ②：凶案红线电报轴（双方 1× 旗帜动态红金连线对峙）+ 底部「本局局势心电折线图」！ */
    private void renderMurderWebTelegraph(GuiGraphics g, int x, int y, int w, int h,
                                          int mouseX, int mouseY, float alpha) {
        List<TimelineEntry> events = snapshot.timeline();
        if (events.isEmpty()) {
            g.drawCenteredString(font, Component.translatable("gui.sre.settlement.no_timeline"),
                    x + w / 2, y + h / 2, SRETheme.withAlpha(SRETheme.MUTED, alpha));
            maxScrollY = 0.0F;
            return;
        }

        // 底部留出 46px 专属「本局局势心电折线图」区（高度不足时优雅隐藏，零碰撞！）
        int ecgH = h >= 136 ? 46 : 0;
        int listH = Math.max(44, h - (ecgH > 0 ? ecgH + 8 : 0));
        int listW = w - UiSurface.SCROLL_WIDTH - 4;
        int rowH = 34;
        int totalH = events.size() * rowH;
        maxScrollY = Math.max(0.0F, totalH - listH);
        scrollTargetY = Mth.clamp(scrollTargetY, 0.0F, maxScrollY);

        boolean flatline = erased();
        int glitchRow = -1;
        if (flatline && CharaClientConfig.full() && CinemaUiBridge.motionEnabled() && ambientTime % 4.5F < .10F) {
            for (int i = events.size() - 1; i >= 0; i--) {
                String type = events.get(i).eventType();
                if ("CHARA_ERASE".equals(type) || "CHARA_META".equals(type)) {
                    glitchRow = i;
                    break;
                }
            }
        }
        int railX = x + 46;
        g.enableScissor(x, y, x + w, y + listH);
        g.fill(railX, y, railX + 1, y + listH, SRETheme.withAlpha(flatline ? 0xFFD92339 : rail(), 0.42F * alpha));

        float flow = CinemaUiBridge.motionEnabled() ? (ambientTime * 1.4F) % 1.0F : 0.5F;
        int bx = railX + 12;
        int bw = Math.max(64, listW - (bx - x));
        int first = Math.max(0, (Math.round(scrollY) - 4) / rowH - 1);
        int end = Math.min(events.size(), (Math.round(scrollY) + listH + 4) / rowH + 1);
        for (int i = first; i < end; i++) {
            int ry = y + i * rowH - Math.round(scrollY);
            if (ry + rowH < y - 4 || ry > y + listH + 4) {
                continue;
            }
            TimelineEntry ev = events.get(i);
            int lampCol = telegraphEventColor(ev.eventType());
            boolean hov = isInside(mouseX, mouseY, x, ry, listW, rowH - 3) && mouseY >= y && mouseY < y + listH;
            if (hov) {
                hoveredTimelineIndex = i;
            }

            // 左侧发报时间 + 铁轨信号灯
            g.drawString(font, i == glitchRow ? "99:99" : formatSeconds(ev.relativeSeconds()), x + 4, ry + 11,
                    SRETheme.withAlpha(hov ? highlight() : mutedInk(), alpha), false);
            CinemaUiBridge.drawDiamond(g, railX, ry + 15, hov ? 4 : 3, SRETheme.withAlpha(lampCol, alpha));

            // 右侧复古电报对峙条
            if (erase != null) {
                g.fill(bx, ry + 2, bx + bw, ry + rowH - 3, SRETheme.withAlpha(hov ? 0xFF1A1C23 : 0xFF101116, alpha * 0.92F));
                g.renderOutline(bx, ry + 2, bw, rowH - 5, SRETheme.withAlpha(hov ? 0xFFA8AEB8 : 0xFF424752, alpha * 0.92F));
            } else {
                UiSurface.controlCard(g, bx, ry + 2, bw, rowH - 5, hov ? 1.0F : 0.0F, false, true, lampCol, alpha * 0.90F);
            }

            int tx = bx + 8;
            int rightLimit = bx + bw - 8;
            boolean hasActor = !ev.actorRoleId().isBlank();
            boolean hasTarget = !ev.targetRoleId().isBlank();
            String eventType = ev.eventType().toLowerCase(Locale.ROOT);
            boolean lethal = eventType.contains("kill") || eventType.contains("death") || eventType.contains("elimin");

            if (hasActor) {
                RoleFlagRenderer.drawFramedFlag(g, RoleFlagRenderer.resolveRoleSpriteById(ev.actorRoleId()),
                        tx, ry + 5, 1, roleColor(findRole(ev.actorRoleId())), alpha, false);
                tx += 23;
            }
            if (hasTarget) {
                int targetX = rightLimit - 19;
                RoleFlagRenderer.drawFramedFlag(g, RoleFlagRenderer.resolveRoleSpriteById(ev.targetRoleId()),
                        targetX, ry + 5, 1, roleColor(findRole(ev.targetRoleId())), alpha, lethal);
                rightLimit = targetX - 6;
            }

            int avail = Math.max(30, rightLimit - tx);
            if (eventType.equals("chara_meta") || eventType.equals("chara_meta_peace") || eventType.equals("chara_erase")) {
                var body = CharaFont.text(net.minecraft.ChatFormatting.stripFormatting(ev.summary()));
                g.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(body, avail)),
                        tx, ry + 9, SRETheme.withAlpha(lampCol, alpha), false);
            } else {
                g.drawString(font, MapUiGraphics.clip(font, ev.summary(), avail),
                        tx, ry + 9, SRETheme.withAlpha(hov ? highlight() : SRETheme.IVORY, alpha), false);
            }
        }
        if (!CinemaUiBridge.fast()) {
            var line = CinemaUiBridge.quads(g, true);
            var m = g.pose().last().pose();
            int left = bx + 8 + 23;
            int right = bx + bw - 8 - 25;
            for (int i = first; i < end && right > left + 16; i++) {
                TimelineEntry ev = events.get(i);
                if (ev.actorRoleId().isBlank() || ev.targetRoleId().isBlank()) continue;
                float ly = y + (i + 1) * rowH - Math.round(scrollY) - 7.5F;
                int col = telegraphEventColor(ev.eventType());
                CinemaUiBridge.putStrokeSegment(line, m, left, ly, right, ly, 1,
                        SRETheme.withAlpha(col, (i == hoveredTimelineIndex ? 0.72F : 0.35F) * alpha));
                float dot = Mth.lerp((flow + i * 0.17F) % 1, (float) left, right);
                CinemaUiBridge.putDiamond(line, m, dot, ly, 2, SRETheme.withAlpha(highlight(), alpha));
            }
        }
        g.disableScissor();

        if (maxScrollY > 1.0F) {
            int thumbH = Math.max(20, Math.round(listH * (listH / (float) Math.max(1, totalH))));
            int thumbY = y + Math.round((listH - thumbH) * (scrollY / maxScrollY));
            drawSettlementScrollbar(g, x + w - UiSurface.SCROLL_WIDTH, y, listH, thumbY, thumbH, alpha);
        }

        // 底部创新视图：本局局势心电折线图（悬停电报条实时点亮对应冲突峰值！）
        if (ecgH > 0) {
            renderTensionWaveform(g, x, y + listH + 6, w, ecgH, alpha, flatline);
        }
    }

    private void renderTensionWaveform(GuiGraphics g, int x, int y, int w, int h, float alpha, boolean flatline) {
        UiSurface.roundRect(g, x, y, x + w, y + h, 2, SRETheme.withAlpha(0xFF0A0911, 0.88F * alpha));
        UiSurface.roundBorder(g, x, y, x + w, y + h, 2, 1, SRETheme.withAlpha(edge(), 0.65F * alpha));
        CinemaUiBridge.drawDiamond(g, x + 10, y + 8, 2, SRETheme.withAlpha(highlight(), alpha));
        String title = "本局局势心电图（悬停上方电报定位冲突时刻）";
        g.drawString(font, title, x + 17, y + 4,
                SRETheme.withAlpha(mutedInk(), alpha), false);

        int gx = x + 10;
        int gw = Math.max(40, w - 20);
        float activeW = flatline ? gw * Math.min(.96F,lastKillSecond/(float)Math.max(1,maxTimelineSeconds())) : gw;
        if (flatline) {
            var note = CharaFont.text(Component.translatable("gui.sre.settlement.chara.flatline").getString());
            int noteX = gx + gw - font.width(note);
            if (noteX >= x + 25 + font.width(title)) {
                g.drawString(font, note, noteX, y + 4, SRETheme.withAlpha(0xFFFF263E, alpha), false);
            }
        }
        int baseLineY = y + h - 8;
        int peakH = Math.max(12, h - 24);

        var ecg = CinemaUiBridge.quads(g, true);
        Matrix4f m = g.pose().last().pose();
        // 基线微刻
        CinemaUiBridge.putRect(ecg, m, gx, baseLineY, gx + gw, baseLineY + 0.8F, SRETheme.withAlpha(SRETheme.BORDER, 0.45F * alpha));

        int n = tensionCurve.length;
        for (int i = 0; i < n - 1; i++) {
            float x0 = gx + (i / (float) (n - 1)) * activeW;
            float x1 = gx + ((i + 1) / (float) (n - 1)) * activeW;
            float y0 = baseLineY - tensionCurve[i] * peakH;
            float y1 = baseLineY - tensionCurve[i + 1] * peakH;
            int segCol = (tensionCurve[i] > 0.55F || tensionCurve[i + 1] > 0.55F) ? SRETheme.SIGNAL : highlight();
            CinemaUiBridge.putStrokeSegment(ecg, m, x0, y0, x1, y1, 1.6F, SRETheme.withAlpha(segCol, 0.88F * alpha));
        }

        if (flatline) {
            float stopX = gx + activeW;
            float peakY = baseLineY - .95F * peakH;
            int red = SRETheme.withAlpha(0xFFFF263E, alpha);
            CinemaUiBridge.putStrokeSegment(ecg, m, stopX, baseLineY - tensionCurve[n - 1] * peakH,
                    stopX + 1, peakY, 1.6F, red);
            CinemaUiBridge.putStrokeSegment(ecg, m, stopX + 1, peakY, stopX + 2, baseLineY, 1.6F, red);
            CinemaUiBridge.putStrokeSegment(ecg, m, stopX + 2, baseLineY, gx + gw, baseLineY, 1.3F, red);
            float pulse = .65F;
            CinemaUiBridge.putDiamond(ecg, m, gx + gw, baseLineY, 2, SRETheme.withAlpha(0xFFD92339, pulse * alpha));
        }

        // 若悬停了某条电报事件：在心电图上高亮那精确时刻的脉冲灯塔！
        if (hoveredTimelineIndex >= 0 && hoveredTimelineIndex < snapshot.timeline().size()) {
            TimelineEntry ev = snapshot.timeline().get(hoveredTimelineIndex);
            int maxSec = Math.max(1, maxTimelineSeconds());
            float u = Mth.clamp(ev.relativeSeconds() / (float) maxSec, 0.0F, 1.0F);
            int bin = Mth.clamp(Math.round(u * (n - 1)), 0, n - 1);
            float hx = gx + bin / (float) (n - 1) * gw;
            float hy = flatline && ev.relativeSeconds() > lastKillSecond ? baseLineY : baseLineY - tensionCurve[Math.min(n-1,Math.round((hx-gx)*(n-1)/Math.max(1,activeW)))] * peakH;
            CinemaUiBridge.putStrokeSegment(ecg, m, hx, y + 15, hx, baseLineY + 2, 1.0F,
                    SRETheme.withAlpha(highlight(), 0.65F * alpha));
            CinemaUiBridge.putDiamond(ecg, m, hx, hy, 4.0F, SRETheme.withAlpha(SRETheme.IVORY, alpha));
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 5. 底部复古怀表倒计时与悬停案情检视条
    // ══════════════════════════════════════════════════════════════════

    private void renderFooterAndInspector(GuiGraphics g, Layout L, float alpha) {
        int x = L.pad;
        int y = L.footerY;
        int w = width - L.pad * 2;
        boolean paused = autoClosePaused || isTabPauseHeld();
        float ratio = Mth.clamp(autoCloseRemaining / AUTO_CLOSE_SECONDS, 0.0F, 1.0F);

        g.fill(x, y + 2, x + w, y + 4, SRETheme.withAlpha(erase == null ? 0xFF4A3A28 : 0xFF282B33, 0.45F * alpha));
        int litW = Math.round(w * ratio);
        g.fillGradient(x, y + 2, x + litW, y + 4,
                SRETheme.withAlpha(paused ? mutedInk() : rail(), alpha),
                SRETheme.withAlpha(paused ? rail() : highlight(), alpha));

        if (hoveredPlayer != null) {
            String inspect = "旅客检视: " + hoveredPlayer.name()
                    + " - " + displayRoleName(hoveredPlayer)
                    + " - " + buildPlayerMicroStats(hoveredPlayer)
                    + (hoveredPlayer.winner() ? " [本局胜者]" : "");
            g.drawCenteredString(font, MapUiGraphics.clip(font, inspect, w - 16),
                    x + w / 2, y + 9, SRETheme.withAlpha(highlight(), alpha));
        } else {
            Component hint = paused
                    ? Component.translatable("gui.sre.settlement.auto_close_paused")
                    : Component.translatable("gui.sre.settlement.auto_close", Math.max(1, (int) Math.ceil(autoCloseRemaining)));
            g.drawCenteredString(font, hint, x + w / 2, y + 9,
                    SRETheme.withAlpha(erase == null ? SRETheme.MUTED : 0xFF8C919E, alpha));
        }
    }

    private void drawSettlementScrollbar(GuiGraphics g, int x, int y, int h, int thumbY, int thumbH, float alpha) {
        if (erase == null) {
            UiSurface.scrollbar(g, x, y, h, thumbY, thumbH, false);
            return;
        }
        g.fill(x, y, x + UiSurface.SCROLL_WIDTH, y + h, SRETheme.withAlpha(0xFF15171D, alpha));
        g.fill(x, thumbY, x + UiSurface.SCROLL_WIDTH, thumbY + thumbH, SRETheme.withAlpha(0xFF565B66, alpha));
        g.fill(x, thumbY, x + 1, thumbY + thumbH, SRETheme.withAlpha(0xFF7D828E, alpha));
    }

    private void drawMiniButton(GuiGraphics g, int x, int y, int w, int h, String label,
                                boolean selected, boolean hovered, int accent, float alpha) {
        if (erase != null) {
            if (alpha < 0.025F) return;
            g.fill(x, y, x + w, y + h, SRETheme.withAlpha(selected ? 0xFF1E2028 : (hovered ? 0xFF191B22 : 0xFF101116), alpha));
            g.renderOutline(x, y, w, h, SRETheme.withAlpha(selected || hovered ? 0xFFA8AEB8 : 0xFF454A54, alpha));
            if (selected) g.fill(x + 2, y + h - 2, x + w - 2, y + h - 1, SRETheme.withAlpha(0xFFFF1832, alpha));
        } else UiSurface.controlCard(g, x, y, w, h, hovered ? 1.0F : 0.0F, selected, true, accent, alpha);
        int textCol = selected ? highlight() : (hovered ? SRETheme.IVORY : (erase != null ? 0xFFAEB3BE : SRETheme.BODY));
        g.drawCenteredString(font, MapUiGraphics.clip(font, label, w - 8),
                x + w / 2, y + (h - 8) / 2, SRETheme.withAlpha(textCol, alpha));
    }

    // ══════════════════════════════════════════════════════════════════
    // 数学防碰撞布局求解器（任意分辨率零重叠！）
    // ══════════════════════════════════════════════════════════════════

    private record Layout(
            int pad, int headerY, int headerH, int footerY,
            boolean wide,
            int leftX, int leftW,
            int mvpX, int mvpY, int mvpW, int mvpH,
            int medalsY, int medalsH,
            int deskX, int deskY, int deskW, int deskH) {
    }

    private Layout computeLayout() {
        int pad = width < 520 ? 8 : 14;
        int headerY = pad;
        int headerH = 46;
        int footerH = 24;
        int footerY = height - footerH - 4;
        int bodyTop = headerY + headerH + 8;
        int bodyBottom = footerY - 6;
        int bodyH = Math.max(80, bodyBottom - bodyTop);

        boolean wide = width >= 560 && bodyH >= 156;
        boolean hasMvp = mvpEntry != null;
        if (wide) {
            int leftW = Mth.clamp(Math.round(width * 0.30F), 184, 246);
            int leftX = pad;
            int mvpH = hasMvp ? Mth.clamp(Math.round(bodyH * 0.45F), 108, 148) : 0;
            int medalsY = hasMvp ? (bodyTop + mvpH + 8) : bodyTop;
            int medalsH = Math.max(0, bodyBottom - medalsY);
            int deskX = leftX + leftW + 10;
            int deskW = Math.max(200, width - pad - deskX);
            return new Layout(pad, headerY, headerH, footerY, true,
                    leftX, leftW,
                    leftX, bodyTop, leftW, mvpH,
                    medalsY, medalsH,
                    deskX, bodyTop, deskW, bodyH);
        } else {
            int fullW = Math.max(200, width - pad * 2);
            int mvpH = hasMvp ? 44 : 0;
            int deskY = bodyTop + (hasMvp ? mvpH + 6 : 0);
            int deskH = Math.max(60, bodyBottom - deskY);
            return new Layout(pad, headerY, headerH, footerY, false,
                    pad, fullW,
                    pad, bodyTop, fullW, mvpH,
                    0, 0,
                    pad, deskY, fullW, deskH);
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 交互控制（丝滑 6.5× 加速滑行快进，零瞬切！）
    // ══════════════════════════════════════════════════════════════════

    private void fastForward() {
        if (fastForwarding) return;
        fastForwarding = true;
        playClick(1.18F);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (closing) return true;
        if (erase != null && !erase.ready()) {
            if (button == 0) erase.skip();
            return true;
        }
        if (timeline < deskEndTime()) {
            fastForward();
            return true;
        }
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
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
        if (closeBtnW > 0 && isInside(mouseX, mouseY, closeBtnX, closeBtnY, closeBtnW, closeBtnH)) {
            again = erase != null && erase.owner;
            playClick(0.95F);
            beginSmoothClose();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (erase != null && !erase.ready()) return true;
        if (timeline >= deskStartTime() && verticalAmount != 0) {
            autoClosePaused = true;
            scrollTargetY = Mth.clamp(scrollTargetY - (float) verticalAmount * 36.0F, 0.0F, maxScrollY);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (erase != null && !erase.ready()) {
            if (keyCode == GLFW.GLFW_KEY_SPACE && !spaceHeld) {
                spaceHeld = true;
                erase.skip();
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_TAB
                || (minecraft != null && minecraft.options != null && minecraft.options.keyPlayerList.matches(keyCode, scanCode))) {
            tabKeyHeld = true;
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            beginSmoothClose();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_SPACE) {
            if (spaceHeld) return true;
            spaceHeld = true;
        }
        if (timeline < deskEndTime() && (keyCode == GLFW.GLFW_KEY_SPACE
                || keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)) {
            fastForward();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_SPACE) spaceHeld = false;
        if (keyCode == GLFW.GLFW_KEY_TAB
                || (minecraft != null && minecraft.options != null && minecraft.options.keyPlayerList.matches(keyCode, scanCode))) {
            tabKeyHeld = false;
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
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

    // ══════════════════════════════════════════════════════════════════
    // 数据衍生、局势心电曲线生成与本地化辅助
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

        theater = winStatus == GameUtils.WinStatus.CUSTOM || winStatus == GameUtils.WinStatus.CUSTOM_COMPONENT
                ? ApocalypseTheater.forWinner(snapshot.customWinnerId()) : null;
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

        this.localPlayerWon = false;
        this.localPlayerParticipated = false;
        this.mvpEntry = null;
        UUID mvpId = snapshot.mvpUuid().orElse(null);
        erasedWinner = null;
        for (PlayerEntry p : snapshot.players()) {
            if (erased() && p.winner()) erasedWinner = p.uuid();
            if (localId != null && localId.equals(p.uuid())) {
                this.localPlayerParticipated = true;
                this.localPlayerWon = p.winner();
            }
            if (mvpId != null && mvpId.equals(p.uuid())) {
                this.mvpEntry = p;
            }
        }
        if (erased()) {
            if (erase == null) erase = new CharaEraseTheater(localId != null && localId.equals(erasedWinner));
            factionAccent = 0xFF565B66;
            factionGlow = 0xFF3E424B;
            headlineText = Component.translatable("message.noellesroles.chara.erase").getString();
        }
        if (!this.localPlayerWon && roundEnd != null && localId != null && roundEnd.didWin(localId)) {
            this.localPlayerParticipated = true;
            this.localPlayerWon = true;
        }

        // 阵营分组（胜方所属阵营自动置顶！）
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
            int bucket = isFriskEntry(p) ? RoundSettlementSnapshotPayload.TEAM_CIVILIAN : p.teamBucket();
            buckets.computeIfAbsent(bucket, k -> new ArrayList<>()).add(p);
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
            boolean hasWinner = false;
            for (PlayerEntry p : e.getValue()) {
                if (!p.dead()) alive++;
                if (p.winner()) hasWinner = true;
            }
            factionGroups.add(new FactionGroup(e.getKey(), teamLabel(e.getKey()), teamAccent(e.getKey()),
                    e.getValue(), alive, hasWinner));
        }
        factionGroups.sort(Comparator.comparing(FactionGroup::hasWinner).reversed());

        // 计算「本局局势心电折线图」冲突峰值数组
        rebuildTensionCurve();
    }

    private void rebuildTensionCurve() {
        java.util.Arrays.fill(tensionCurve, 0.08F);
        List<TimelineEntry> events = snapshot.timeline();
        if (events.isEmpty()) {
            return;
        }
        int maxSec = Math.max(1, maxTimelineSeconds());
        lastKillSecond = maxSec;
        if (erased()) {
            lastKillSecond = events.stream().filter(ev -> "PLAYER_KILL".equalsIgnoreCase(ev.eventType()))
                    .mapToInt(TimelineEntry::relativeSeconds).max().orElse(maxSec);
            maxSec = Math.max(1,lastKillSecond);
        }
        float maxVal = 0.25F;
        for (TimelineEntry ev : events) {
            if (erased() && ev.relativeSeconds() > lastKillSecond) continue;
            float u = Mth.clamp(ev.relativeSeconds() / (float) maxSec, 0.0F, 1.0F);
            int bin = Mth.clamp(Math.round(u * (tensionCurve.length - 1)), 0, tensionCurve.length - 1);
            String lower = ev.eventType() == null ? "" : ev.eventType().toLowerCase(Locale.ROOT);
            float weight = switch (lower) {
                case "chara_erase" -> 0.65F;
                case "chara_genocide" -> 0.50F;
                case "chara_meta", "chara_meta_peace" -> 0.15F;
                case "chara_peace", "chara_event" -> 0.26F;
                default -> lower.contains("kill") || lower.contains("death") || lower.contains("elimin")
                        ? 0.55F : (lower.contains("meeting") || lower.contains("bell") ? 0.35F : 0.22F);
            };
            tensionCurve[bin] += weight;
            if (bin > 0) tensionCurve[bin - 1] += weight * 0.28F;
            if (bin + 1 < tensionCurve.length) tensionCurve[bin + 1] += weight * 0.28F;
            if (tensionCurve[bin] > maxVal) {
                maxVal = tensionCurve[bin];
            }
        }
        for (int i = 0; i < tensionCurve.length; i++) {
            tensionCurve[i] = Mth.clamp(tensionCurve[i] / maxVal, 0.06F, 1.0F);
        }
    }

    private int maxTimelineSeconds() {
        int max = Math.max(1, snapshot.durationSeconds());
        for (TimelineEntry ev : snapshot.timeline()) {
            if (ev.relativeSeconds() > max) {
                max = ev.relativeSeconds();
            }
        }
        return max;
    }

    private static float smoothRange(float t, float start, float end) {
        if (end <= start) {
            return t >= end ? 1.0F : 0.0F;
        }
        return SRETheme.easeInOutCubic(Mth.clamp((t - start) / (end - start), 0.0F, 1.0F));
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

    private boolean isFriskEntry(@Nullable PlayerEntry p) {
        if (p == null || !org.agmas.noellesroles.role.ModRoles.CHARA.identifier().toString().equals(p.roleId())) {
            return false;
        }
        if (erased() && p.winner()) {
            return false;
        }
        return p.teamBucket() == RoundSettlementSnapshotPayload.TEAM_CIVILIAN
                || CharaIdentityClient.frisk(p.uuid());
    }

    private String displayRoleName(PlayerEntry p) {
        if (erase != null && p.winner()) return "Chara  LV 20";
        return isFriskEntry(p) ? "Frisk" : roleDisplayName(p.roleId());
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
        return switch (lower) {
            case "chara_erase" -> 0xFFFF1E38;
            case "chara_meta" -> 0xFFFF263E;
            case "chara_meta_peace", "chara_peace" -> 0xFFFFDA69;
            case "chara_genocide" -> 0xFFD92339;
            case "chara_event" -> 0xFFE87A4A;
            default -> SRETheme.GILT;
        };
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

    private record FactionGroup(int bucket, String label, int accentColor, List<PlayerEntry> entries,
                                int aliveCount, boolean hasWinner) {
    }
}
