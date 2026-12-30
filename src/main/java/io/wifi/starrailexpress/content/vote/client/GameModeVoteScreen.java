/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.content.vote.client;

import org.agmas.noellesroles.game.roles.neutral.chara.client.CharaUiMeta;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics;
import io.wifi.starrailexpress.client.ui.CinemaSculptAssets;
import io.wifi.starrailexpress.client.ui.RoleFlagRenderer;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.content.vote.VoteOption;
import io.wifi.starrailexpress.content.vote.network.VoteCastC2SPacket;
import io.wifi.starrailexpress.content.vote.network.VoteSyncS2CPacket;
import net.exmo.sre.loading.CinemaUiBridge;
import net.exmo.sre.loading.CinemaUiBridge.FrameClock;
import net.exmo.sre.loading.CinemaUiBridge.Spring;
import net.exmo.sre.loading.CinemaUiBridge.SpriteId;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * <b>第一幕 V4 · 午夜机车驾驶室：巨型弧形黄铜传令钟（Locomotive Brass Engine-Order Telegraph）</b>。
 *
 * <p>
 * 彻底砸碎传统“左表右字”排版：左半屏化作老式蒸汽机车头那台宏伟的<b>弧形黄铜传令刻度盘</b>与
 * 锚定画外轴心的<b>重型物理弹簧换挡拉杆</b>（每划过一格响起棘轮咔哒声、内嵌水银鎏金气压票数灯管）；
 * 右半屏无框悬浮针对模式定制的 <b>Skija 3× 双层机械活体徽记</b>（左轮弹巢悬停真转 60°、轮选齿轮环绕真实职业旗帜）
 * 与 <b>Solari 真·上下折页机械翻牌</b>；投票拉闸瞬间喷出压缩蒸汽、落 12 瓣绯红火漆并沿架空铜线射出金色脉冲直冲顶栏；
 * 左下角常驻贯通第一至三幕的 {@link OpeningRolePassDrawer} 黄铜检票职业卡暗匣。
 * </p>
 */
public final class GameModeVoteScreen extends Screen {
    private static final int VISIBLE_SLOTS = 7;

    private final FrameClock clock = new FrameClock();
    private final Map<Integer, Spring> notchSprings = new HashMap<>();
    private final Spring leverAngleSpring = new Spring(0.0F, 240.0F, 17.0F);
    private final Spring sealSpring = new Spring(0.0F, 340.0F, 17.0F);
    private final Spring revolverSpinSpring = new Spring(0.0F, 220.0F, 18.0F);

    private int focusIndex;
    private String previousTitle = "";
    private int hoveredIndex = -1;
    private float arcScroll;
    private float arcScrollTarget;
    private long openedAt;
    private long focusChangedAt;
    private long stampAt;
    private float revolverTargetDeg;
    private int maxSecondsSeen = 25;

    // 轨道小旗样本缓存（轮选徽记环绕）
    private List<SRERole> sampleOrbitRoles = List.of();

    public GameModeVoteScreen() {
        super(Component.translatable("gui.sre.vote_flow.mode"));
    }

    public void updateData(VoteSyncS2CPacket packet) {
        int size = ClientVoteCache.getOptions().size();
        if (size > 0) {
            focusIndex = Mth.clamp(focusIndex, 0, size - 1);
        }
        int rem = ClientVoteCache.getRemainingSeconds();
        if (rem > maxSecondsSeen) {
            maxSecondsSeen = rem;
        }
    }

    @Override
    protected void init() {
        OpeningRolePassDrawer.SHARED.closeDrawer();
        openedAt = System.currentTimeMillis();
        focusChangedAt = openedAt;
        if (!ClientVoteCache.getSelectedIndices().isEmpty()) {
            focusIndex = ClientVoteCache.getSelectedIndices().iterator().next();
            sealSpring.snap(1.0F);
        } else {
            sealSpring.snap(0.0F);
        }
        int rem = ClientVoteCache.getRemainingSeconds();
        if (rem > maxSecondsSeen) {
            maxSecondsSeen = rem;
        }
        List<SRERole> pick = new ArrayList<>();
        for (SRERole r : TMMRoles.ROLES.values()) {
            if (r != null && r.identifier() != null && pick.size() < 4) {
                pick.add(r);
            }
        }
        sampleOrbitRoles = pick;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // 3D 大厅 → 模式投票：0.36s 丝滑曜石幕布渐入（彻底消除 1 帧硬切！）
        float enterAlpha = CinemaUiBridge.motionEnabled()
                ? SRETheme.easeOutCubic(Mth.clamp((System.currentTimeMillis() - openedAt) / 360.0F, 0.0F, 1.0F))
                : 1.0F;
        if (enterAlpha >= 0.99F) {
            VoteFlowFrame.renderBackground(g, width, height);
        } else {
            g.fillGradient(0, 0, width, height,
                    SRETheme.withAlpha(0xFF0B0D16, enterAlpha),
                    SRETheme.withAlpha(0xFF06070C, enterAlpha));
            CinemaUiBridge.fillRadialGlow(g, width * 0.5F, height * 0.5F, width * 0.45F, 22.0F,
                    SRETheme.withAlpha(SRETheme.GILT, 0.24F * (1.0F - enterAlpha)), 0x00F3CF83, true);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float dt = clock.tick();
        super.render(g, mouseX, mouseY, partialTick);

        VoteFlowFrame.Bounds b = VoteFlowFrame.layout(width, height);
        int remaining = ClientVoteCache.getRemainingSeconds();
        if (remaining > maxSecondsSeen) {
            maxSecondsSeen = remaining;
        }

        // 投票拉闸瞬间 2.5px 物理微震
        float stampSec = (System.currentTimeMillis() - stampAt) / 1000.0F;
        float shakeX = 0.0F, shakeY = 0.0F;
        if (stampAt > 0L && stampSec < 0.24F && CinemaUiBridge.motionEnabled()) {
            float mag = (1.0F - stampSec / 0.24F) * 2.6F;
            shakeX = Mth.sin(stampSec * 82.0F) * mag;
            shakeY = Mth.cos(stampSec * 96.0F) * mag * 0.7F;
        }

        float drawerCover = OpeningRolePassDrawer.SHARED.expandedAlpha();
        if (drawerCover < 0.96F) {
            g.pose().pushPose();
            g.pose().translate(shakeX, shakeY, 0.0F);

            VoteFlowFrame.renderProgress(g, font, b, 0, null, remaining, maxSecondsSeen);

            float intro = SRETheme.easeOutCubic((System.currentTimeMillis() - openedAt) / 420.0F);
            int stageTop = b.y() + 48;
            // 严格为左下角黄铜职业卡暗匣留出安全高度（绝不与卡槽及探出牌角重叠！）
            int stageBottom = height - 68;
            int stageH = Math.max(120, stageBottom - stageTop);

            if (b.w() < 520) {
                renderCompactTelegraph(g, mouseX, mouseY, b, stageTop, stageH, dt, intro);
            } else {
                renderBrassTelegraphArc(g, mouseX, mouseY, b, stageTop, stageH, dt, intro);
                renderModeStage(g, b, stageTop, stageH, dt, intro);
                renderTelegraphWirePulse(g, b, stageTop, stageH, stampSec);
            }
            g.pose().popPose();
        }

        // 贯通第一至三幕的左下角黄铜检票职业卡暗匣
        boolean modeCardsSupported = isLeadingOrFocusedModeSupportingCards();
        OpeningRolePassDrawer.SHARED.render(g, font, width, height, mouseX, mouseY, dt,
                modeCardsSupported, false, null, remaining);

        VoteFlowTransition.render(g, width, height);
    }

    // ══════════════════════════════════════════════════════════════════
    // 左侧：巨型弧形黄铜传令钟（Engine-Order Telegraph）+ 实体物理拉杆
    // ══════════════════════════════════════════════════════════════════

    private int computeVisibleSlots(int stageH, float arcR, float spreadDeg) {
        // 按弧面实际垂直跨度计算可容纳的不重叠铭牌数（每块至少 30px 中心间距，杜绝紧凑屏重叠误触）
        float chordH = 2.0F * (arcR + 6.0F) * Mth.sin(spreadDeg * 0.86F * Mth.DEG_TO_RAD);
        int byChord = Math.max(3, (int) Math.floor(chordH / 30.0F) + 1);
        int byStage = Math.max(3, stageH / 32);
        return Mth.clamp(Math.min(byChord, byStage), 3, VISIBLE_SLOTS);
    }

    private int currentArcVisibleSlots() {
        VoteFlowFrame.Bounds b = VoteFlowFrame.layout(width, height);
        int stageTop = b.y() + 50;
        int stageH = Math.max(150, Math.min(b.y() + b.h() - 6, height - 68) - stageTop);
        float arcR = Mth.clamp(b.w() * 0.22F, 124.0F, 192.0F);
        float spreadDeg = Math.min(40.0F, Math.max(24.0F, stageH * 0.135F));
        return computeVisibleSlots(stageH, arcR, spreadDeg);
    }

    private void renderBrassTelegraphArc(GuiGraphics g, int mouseX, int mouseY, VoteFlowFrame.Bounds b,
                                         int top, int h, float dt, float intro) {
        List<VoteOption> options = ClientVoteCache.getOptions();
        int count = options.size();

        // 传令钟弧心锚定在左缘外侧；严格把右侧边界锁死在左 44% 区域内，绝不撞击右侧模式徽记与翻牌！
        int leftZoneRight = b.x() + Math.round(b.w() * 0.44F);
        float pivotX = b.x() - Math.max(82.0F, b.w() * 0.16F);
        float pivotY = top + h * 0.48F;
        float arcR = Mth.clamp(b.w() * 0.22F, 124.0F, 192.0F);
        float innerR = arcR - 18.0F;
        float spreadDeg = Math.min(40.0F, Math.max(24.0F, h * 0.135F));
        int slotCap = computeVisibleSlots(h, arcR, spreadDeg);
        float maxScroll = Math.max(0.0F, count - slotCap);
        arcScrollTarget = Mth.clamp(arcScrollTarget, 0.0F, maxScroll);
        arcScroll = SRETheme.approach(arcScroll, arcScrollTarget, dt, 14.0F);

        // 1. 巨型双轨黄铜弧形机壳刻度盘
        var dial = CinemaUiBridge.quads(g, false);
        Matrix4f m = g.pose().last().pose();
        CinemaUiBridge.putArc(dial, m, pivotX, pivotY, innerR, arcR + 4.0F,
                -spreadDeg - 6.0F, (spreadDeg + 6.0F) * 2.0F,
                SRETheme.withAlpha(0xFF141018, 0.82F * intro), 36);
        CinemaUiBridge.putArc(dial, m, pivotX, pivotY, arcR + 2.5F, arcR + 4.5F,
                -spreadDeg - 6.0F, (spreadDeg + 6.0F) * 2.0F,
                SRETheme.withAlpha(SRETheme.GOLD, 0.82F * intro), 36);
        CinemaUiBridge.putArc(dial, m, pivotX, pivotY, innerR - 1.0F, innerR + 1.0F,
                -spreadDeg - 5.0F, (spreadDeg + 5.0F) * 2.0F,
                SRETheme.withAlpha(SRETheme.BRONZE, 0.60F * intro), 32);
        // 细密机械分度刻线
        for (int t = 0; t <= 24; t++) {
            float deg = Mth.lerp(t / 24.0F, -spreadDeg - 4.0F, spreadDeg + 4.0F);
            float rad = deg * Mth.DEG_TO_RAD;
            float r0 = (t % 4 == 0) ? (innerR + 2.0F) : (arcR - 5.0F);
            CinemaUiBridge.putStrokeSegment(dial, m,
                    pivotX + Mth.cos(rad) * r0, pivotY + Mth.sin(rad) * r0,
                    pivotX + Mth.cos(rad) * (arcR + 1.0F), pivotY + Mth.sin(rad) * (arcR + 1.0F),
                    (t % 4 == 0) ? 1.2F : 0.7F,
                    SRETheme.withAlpha(t % 4 == 0 ? SRETheme.GILT : SRETheme.BRONZE, 0.55F * intro));
        }

        // 统计总票数与领跑项
        int totalVotes = 0;
        int leadVotes = 0;
        if (ClientVoteCache.isShowResults()) {
            for (int v : ClientVoteCache.getResults().values()) {
                int c = Math.max(0, v);
                totalVotes += c;
                if (c > leadVotes) {
                    leadVotes = c;
                }
            }
        }

        // 2. 沿弧面排布的放射状黄铜模式铭牌卡槽（宽度严格受限于 leftZoneRight，动态按弧长保证零重叠！）
        hoveredIndex = -1;
        float visibleSpan = Math.min(count, slotCap);
        float targetLeverDeg = 0.0F;
        int maxAllowedPlateW = Math.max(118, leftZoneRight - Math.round(pivotX + arcR + 24.0F));
        int plateW = Mth.clamp(maxAllowedPlateW, 118, 216);
        int plateH = 26;
        boolean drawerOpen = OpeningRolePassDrawer.SHARED.isExpanded();

        // 命中预检：只锁定鼠标距离铭牌中心最近的唯一项，防止边界处反复抖动切焦点
        int bestHover = -1;
        float bestHoverDist = Float.MAX_VALUE;
        if (!drawerOpen) {
            for (int i = 0; i < count; i++) {
                float rel = i - arcScroll;
                if (rel < -0.45F || rel > visibleSpan - 0.55F) {
                    continue;
                }
                float norm = visibleSpan <= 1 ? 0.5F : (rel / (visibleSpan - 1.0F));
                float deg = Mth.lerp(norm, -spreadDeg * 0.86F, spreadDeg * 0.86F);
                float rad = deg * Mth.DEG_TO_RAD;
                float notchX = pivotX + Mth.cos(rad) * (arcR + 6.0F);
                float notchY = pivotY + Mth.sin(rad) * (arcR + 6.0F);
                int px = Math.round(notchX + 10.0F);
                int py = Math.round(notchY - plateH * 0.5F);
                if (mouseX >= px - 10 && mouseX < px + plateW + 6 && mouseY >= py && mouseY < py + plateH) {
                    float dist = Math.abs(mouseY - notchY);
                    if (dist < bestHoverDist) {
                        bestHoverDist = dist;
                        bestHover = i;
                    }
                }
            }
        }
        hoveredIndex = bestHover;
        if (hoveredIndex >= 0 && hoveredIndex != focusIndex) {
            changeFocus(hoveredIndex, true);
        }

        for (int i = 0; i < count; i++) {
            float rel = i - arcScroll;
            if (rel < -0.6F || rel > visibleSpan - 0.4F) {
                continue;
            }
            float norm = visibleSpan <= 1 ? 0.5F : (rel / (visibleSpan - 1.0F));
            float deg = Mth.lerp(norm, -spreadDeg * 0.86F, spreadDeg * 0.86F);
            if (i == focusIndex) {
                targetLeverDeg = deg;
            }
            float rad = deg * Mth.DEG_TO_RAD;
            float edgeVis = 1.0F - Mth.clamp(Math.max(-rel, rel - (visibleSpan - 1.0F)) * 1.4F, 0.0F, 1.0F);
            float rowIn = SRETheme.easeOutCubic((System.currentTimeMillis() - openedAt - i * 28L) / 280.0F) * edgeVis;
            if (rowIn <= 0.02F) {
                continue;
            }

            float notchX = pivotX + Mth.cos(rad) * (arcR + 6.0F);
            float notchY = pivotY + Mth.sin(rad) * (arcR + 6.0F);
            int px = Math.round(notchX + 10.0F);
            int py = Math.round(notchY - plateH * 0.5F);

            boolean hover = (i == hoveredIndex);
            boolean selected = ClientVoteCache.getSelectedIndices().contains(i);
            boolean focused = (i == focusIndex);

            Spring sp = notchSprings.computeIfAbsent(i, k -> new Spring(0.0F, 280.0F, 19.0F));
            float lift = CinemaUiBridge.motionEnabled()
                    ? sp.step((hover || focused || selected) ? 1.0F : 0.0F, dt)
                    : ((hover || focused || selected) ? 1.0F : 0.0F);

            int drawX = px + Math.round(lift * 10.0F + (1.0F - rowIn) * 20.0F);
            int votes = ClientVoteCache.isShowResults() ? Math.max(0, ClientVoteCache.getResults().getOrDefault(i, 0)) : 0;
            boolean leading = leadVotes > 0 && votes == leadVotes;

            // 弧缘信号灯珠与连杆铆钉
            if (selected || focused || leading) {
                CinemaUiBridge.fillRadialGlow(g, notchX, notchY, 16.0F, 14.0F,
                        SRETheme.withAlpha(selected ? SRETheme.SIGNAL : SRETheme.GILT, 0.42F * rowIn),
                        0x00D9A441, true);
            }
            CinemaUiBridge.drawDiamond(g, Math.round(notchX), Math.round(notchY), (selected || focused) ? 4 : 3,
                    SRETheme.withAlpha(selected ? SRETheme.GILT : (focused ? SRETheme.IVORY : SRETheme.BRONZE), rowIn));

            // 放射状黄铜切角铭牌
            int topBg = selected
                    ? SRETheme.withAlpha(0xFF422C16, (0.86F + 0.10F * lift) * rowIn)
                    : SRETheme.withAlpha(SRETheme.blendColors(0xFF15121B, 0xFF2B211C, lift), (0.72F + 0.22F * lift) * rowIn);
            int botBg = SRETheme.withAlpha(0xFF0C0A12, 0.88F * rowIn);
            g.fillGradient(drawX, py, drawX + plateW, py + plateH, topBg, botBg);
            g.fill(drawX, py + 2, drawX + (selected ? 3 : 2), py + plateH - 2,
                    SRETheme.withAlpha(selected ? SRETheme.GILT : (focused ? SRETheme.GOLD : SRETheme.BORDER), rowIn));
            g.fill(drawX, py, drawX + plateW, py + 1,
                    SRETheme.withAlpha(selected || focused ? SRETheme.GILT : SRETheme.BRONZE, (0.35F + 0.55F * lift) * rowIn));

            // 班次编号小铜牌
            String num = String.format("%02d", i + 1);
            g.drawString(font, num, drawX + 8, py + 10,
                    SRETheme.withAlpha(selected ? SRETheme.GILT : SRETheme.GOLD_DIM, rowIn), false);

            // 模式名
            String name = VoteModePresentation.name(options.get(i)).getString();
            int nameAvail = plateW - (ClientVoteCache.isShowResults() ? 58 : 30);
            g.drawString(font, MapUiGraphics.clip(font, name, Math.max(36, nameAvail)),
                    drawX + 26, py + 10,
                    SRETheme.withAlpha(selected ? SRETheme.GILT : (focused ? SRETheme.IVORY : SRETheme.BODY), rowIn), false);

            // 右侧水银鎏金玻璃气压灯管（实时票数）
            if (ClientVoteCache.isShowResults()) {
                int tubeX = drawX + plateW - 30;
                int tubeY = py + 5;
                int tubeH = plateH - 10;
                g.fill(tubeX, tubeY, tubeX + 5, tubeY + tubeH, SRETheme.withAlpha(0xFF07060B, 0.90F * rowIn));
                float share = totalVotes > 0 ? Mth.clamp(votes / (float) totalVotes, 0.0F, 1.0F) : 0.0F;
                if (share > 0.01F) {
                    int fillH = Math.max(2, Math.round(tubeH * share));
                    g.fillGradient(tubeX + 1, tubeY + tubeH - fillH, tubeX + 4, tubeY + tubeH,
                            SRETheme.withAlpha(SRETheme.GILT, rowIn), SRETheme.withAlpha(SRETheme.GOLD, rowIn));
                }
                String vStr = String.valueOf(votes);
                g.drawString(font, vStr, drawX + plateW - 8 - font.width(vStr), py + 10,
                        SRETheme.withAlpha(leading ? SRETheme.GILT : SRETheme.MUTED, rowIn), false);
            }
        }

        // 3. 重型实体黄铜换挡拉杆（带过冲物理弹簧 + 拉闸蒸汽喷射！）
        float leverDeg = CinemaUiBridge.motionEnabled() ? leverAngleSpring.step(targetLeverDeg, dt) : targetLeverDeg;
        float lRad = leverDeg * Mth.DEG_TO_RAD;
        float tipX = pivotX + Mth.cos(lRad) * (arcR + 5.0F);
        float tipY = pivotY + Mth.sin(lRad) * (arcR + 5.0F);
        float midX = pivotX + Mth.cos(lRad) * (arcR * 0.62F);
        float midY = pivotY + Mth.sin(lRad) * (arcR * 0.62F);

        var lever = CinemaUiBridge.quads(g, false);
        CinemaUiBridge.putStrokeSegment(lever, m, pivotX, pivotY + 3.0F, tipX, tipY + 3.0F, 5.5F,
                SRETheme.withAlpha(0xFF050408, 0.65F * intro));
        CinemaUiBridge.putStrokeSegment(lever, m, pivotX, pivotY, tipX, tipY, 4.2F,
                SRETheme.withAlpha(SRETheme.BRONZE, 0.95F * intro));
        CinemaUiBridge.putStrokeSegment(lever, m, midX, midY, tipX, tipY, 2.0F,
                SRETheme.withAlpha(SRETheme.GILT, 0.95F * intro));
        CinemaUiBridge.putDiamond(lever, m, tipX, tipY, 6.2F, SRETheme.withAlpha(SRETheme.GILT, intro));
        CinemaUiBridge.putDiamond(lever, m, tipX, tipY, 3.0F, SRETheme.withAlpha(SRETheme.SIGNAL, intro));

        // 拉闸瞬间从轴心方向喷出的压缩蒸汽云团
        float steamT = (System.currentTimeMillis() - stampAt) / 680.0F;
        if (stampAt > 0L && steamT >= 0.0F && steamT < 1.0F && CinemaUiBridge.motionEnabled()) {
            var puffs = CinemaUiBridge.triangles(g, true);
            float ease = SRETheme.easeOutCubic(steamT);
            float fade = (1.0F - steamT) * (1.0F - steamT);
            for (int i = 0, puffCount = Math.round(6 * clock.densityScale()); i < puffCount; i++) {
                float a = lRad + (i - 2.5F) * 0.16F;
                float dist = (arcR * 0.55F) + ease * (76.0F + i * 12.0F);
                float sx = pivotX + Mth.cos(a) * dist;
                float sy = pivotY + Mth.sin(a) * dist;
                float r = 14.0F + ease * (26.0F + (i % 3) * 8.0F);
                CinemaUiBridge.putRadialGlow(puffs, m, sx, sy, r, r * 0.72F,
                        SRETheme.withAlpha(0xFFFFEED0, 0.28F * fade), 0x00FFEED0, 14);
            }
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // 右侧：无框机械活体徽记 × 真·Solari 上下折页翻牌 × 绯红火漆印
    // ══════════════════════════════════════════════════════════════════

    private void renderModeStage(GuiGraphics g, VoteFlowFrame.Bounds b, int top, int h, float dt, float intro) {
        List<VoteOption> options = ClientVoteCache.getOptions();
        if (options.isEmpty()) {
            return;
        }
        focusIndex = Mth.clamp(focusIndex, 0, options.size() - 1);
        VoteOption option = options.get(focusIndex);
        boolean selected = ClientVoteCache.getSelectedIndices().contains(focusIndex);

        int stageX = b.x() + Math.round(b.w() * 0.48F);
        int stageW = Math.max(180, b.x() + b.w() - stageX - 6);
        float cx = stageX + stageW * 0.50F;
        float t = CinemaUiBridge.motionEnabled() ? CinemaUiBridge.continuousSeconds() : 0.0F;
        float flipT = Mth.clamp((System.currentTimeMillis() - focusChangedAt) / 260.0F, 0.0F, 1.0F);

        // 1. 专属双层机械活体徽记（根据可用高度自适配尺寸，给下方翻牌与简介留足空间）
        int emblemSize = Mth.clamp(Math.min(stageW - 64, Math.round(h * 0.36F)), 66, 118);
        float emblemCy = top + emblemSize * 0.52F + 6.0F;
        ModeArchetype archetype = classifyMode(option.resultId());

        CinemaUiBridge.fillRadialGlow(g, cx, emblemCy, emblemSize * 0.92F, emblemSize * 0.80F,
                SRETheme.withAlpha(selected ? SRETheme.GILT : SRETheme.GOLD, (selected ? 0.28F : 0.16F) * intro),
                0x00D9A441, true);
        CinemaUiBridge.drawSpinningSprite(g, SpriteId.OUTER_DIAL, Math.round(cx), Math.round(emblemCy),
                Math.round(emblemSize * 1.24F), t * 9.0F, SRETheme.withAlpha(SRETheme.GOLD, 0.24F * intro));

        float emblemRot = switch (archetype) {
            case REVOLVER -> CinemaUiBridge.motionEnabled()
                    ? revolverSpinSpring.step(revolverTargetDeg, dt) : revolverTargetDeg;
            case ROTATION -> t * 14.0F;
            case WHEEL -> t * 24.0F;
            case MURDER -> Mth.sin(t * 0.9F) * 6.0F;
        };
        CinemaSculptAssets.Art emblemArt = switch (archetype) {
            case MURDER -> CinemaSculptAssets.Art.MODE_EMBLEM_MURDER;
            case ROTATION -> CinemaSculptAssets.Art.MODE_EMBLEM_ROTATION;
            case REVOLVER -> CinemaSculptAssets.Art.MODE_EMBLEM_REVOLVER;
            case WHEEL -> CinemaSculptAssets.Art.MODE_EMBLEM_WHEEL;
        };
        CinemaSculptAssets.drawRotated(g, emblemArt, cx, emblemCy, emblemSize, emblemSize, emblemRot,
                SRETheme.withAlpha(0xFFFFFFFF, intro));

        // 轮选类模式：4 枚真实 14×17 职业旗帜绕机械大齿轮慢速公转！
        if (archetype == ModeArchetype.ROTATION && !sampleOrbitRoles.isEmpty()) {
            float orbitR = emblemSize * 0.52F;
            for (int i = 0; i < sampleOrbitRoles.size(); i++) {
                float a = -t * 0.65F + i * (Mth.TWO_PI / sampleOrbitRoles.size());
                int fx = Math.round(cx + Mth.cos(a) * orbitR) - 9;
                int fy = Math.round(emblemCy + Mth.sin(a) * orbitR) - 11;
                SRERole r = sampleOrbitRoles.get(i);
                int rc = r.getColor() != 0 ? (0xFF000000 | r.getColor()) : SRETheme.GOLD;
                RoleFlagRenderer.drawFramedFlag(g, RoleFlagRenderer.resolveRoleSprite(r), fx, fy, 1, rc, intro * 0.92F, false);
            }
        }

        // 2. 真·Solari 上下折页机械翻牌模式标题（按真实 CJK 字高 1.45x 设盒高，彻底零溢出！）
        String curTitle = VoteModePresentation.name(option).getString();
        int titleSize = stageW >= 320 ? 20 : 16;
        int flapW = Math.min(stageW - 18, Math.max(150, font.width(curTitle) * 2 + 54));
        int flapH = Math.round(titleSize * 1.48F) + 12;
        int flapX = Math.round(cx - flapW * 0.5F);
        int flapY = Math.round(emblemCy + emblemSize * 0.54F + 10.0F);
        renderSplitFlapPlate(g, flapX, flapY, flapW, flapH, previousTitle, curTitle, titleSize, flipT, selected, intro);

        // 3. 模式特性与是否支持职业卡徽记行（纯几何菱形 + 清晰中文，紧凑高度守卫防撞底栏）
        int metaY = flapY + flapH + 10;
        int descBottom = top + h - 26;
        if (CharaUiMeta.shouldShowVoteRefugeeTease(VoteModePresentation.path(option.resultId()))) descBottom = top + h - 38;
        if (metaY + 11 <= descBottom) {
            boolean supportsCards = OpeningRolePassDrawer.doesModeSupportCards(option.resultId());
            String cardBadge = supportsCards ? "本班次支持使用职业卡" : "[特殊规则] 职业卡开局自动退还";
            int badgeW = font.width(cardBadge);
            CinemaUiBridge.drawDiamond(g, Math.round(cx - badgeW * 0.5F) - 8, metaY + 4, 2,
                    SRETheme.withAlpha(supportsCards ? SRETheme.GILT : SRETheme.AMBER, intro));
            g.drawCenteredString(font, cardBadge, Math.round(cx), metaY,
                    SRETheme.withAlpha(supportsCards ? SRETheme.GILT : SRETheme.AMBER, intro));
        }

        // 4. 优雅简介文案
        int descY = metaY + 16;
        var lines = font.split(VoteModePresentation.description(option), Math.max(90, stageW - 36));
        for (var line : lines) {
            if (descY + font.lineHeight > descBottom) {
                break;
            }
            g.drawCenteredString(font, line, Math.round(cx), descY, SRETheme.withAlpha(SRETheme.BODY, intro));
            descY += 14;
        }

        // 5. 落票 12 瓣绯红滴蜡火漆印 + 火星
        float sealTarget = selected ? 1.0F : 0.0F;
        float sealVal = CinemaUiBridge.motionEnabled() ? sealSpring.step(sealTarget, dt) : sealTarget;
        if (sealVal > 0.04F) {
            float sealCx = Math.min(stageX + stageW - 34.0F, cx + flapW * 0.44F);
            float sealCy = flapY + flapH * 0.45F;
            float stampScale = (1.0F + Math.max(0.0F, 1.0F - sealVal) * 0.46F) * Mth.clamp(sealVal, 0.0F, 1.08F);
            UiSurface.drawWaxSeal(g, font, sealCx, sealCy, 48.0F,
                    Component.translatable("gui.sre.vote_flow.voted").getString(),
                    UiSurface.SealStyle.CRIMSON, stampScale, Mth.clamp(sealVal, 0.0F, 1.0F));

            float sparkT = (System.currentTimeMillis() - stampAt) / 520.0F;
            if (stampAt > 0L && sparkT >= 0.0F && sparkT < 1.0F && CinemaUiBridge.motionEnabled()) {
                renderStampSparks(g, sealCx, sealCy, sparkT);
            }
        }

        CharaUiMeta.renderVoteRefugeeTease(g, font, VoteModePresentation.path(option.resultId()),
                Math.round(cx), top + h - 34, stageW - 24);

        // 底部操控提示
        Component hint = selected
                ? Component.translatable("gui.sre.vote_flow.voted")
                : Component.translatable("gui.sre.vote_flow.select_hint");
        g.drawCenteredString(font, MapUiGraphics.clip(font, hint.getString(), stageW - 20),
                Math.round(cx), top + h - 18, selected ? SRETheme.GILT : SRETheme.MUTED);
    }

    /** 真实欧洲老火车站 Solari 上下折页机械翻牌：上半页压扁落幕、下半页翻转弹入 + 中央金属合页线。 */
    private void renderSplitFlapPlate(GuiGraphics g, int x, int y, int w, int h,
                                      String prevText, String curText, int textSize,
                                      float flipT, boolean selected, float alpha) {
        int midY = y + h / 2;
        int cx = x + w / 2;
        // 机械翻牌盒底板（上下两片微色差）
        g.fillGradient(x, y, x + w, midY, SRETheme.withAlpha(0xFF1A1620, 0.94F * alpha), SRETheme.withAlpha(0xFF100E16, 0.96F * alpha));
        g.fillGradient(x, midY, x + w, y + h, SRETheme.withAlpha(0xFF131019, 0.96F * alpha), SRETheme.withAlpha(0xFF0A090F, 0.98F * alpha));
        g.renderOutline(x, y, w, h, SRETheme.withAlpha(selected ? SRETheme.GILT : SRETheme.BRONZE, 0.85F * alpha));

        int textTop = y + (h - textSize) / 2;
        int col = SRETheme.withAlpha(selected ? SRETheme.GILT : SRETheme.IVORY, alpha);
        if (!CinemaUiBridge.motionEnabled() || flipT >= 0.99F || prevText.isBlank() || prevText.equals(curText)) {
            CinemaUiBridge.drawHeadline(g, curText, cx, textTop, textSize, w - 20, col, false);
        } else {
            // 上半底板：新标题上半截
            g.enableScissor(x + 2, y + 2, x + w - 2, midY);
            CinemaUiBridge.drawHeadline(g, curText, cx, textTop, textSize, w - 20, col, false);
            g.disableScissor();
            // 下半底板：旧标题下半截
            g.enableScissor(x + 2, midY, x + w - 2, y + h - 2);
            CinemaUiBridge.drawHeadline(g, prevText, cx, textTop, textSize, w - 20,
                    SRETheme.withAlpha(SRETheme.BODY, alpha * 0.82F), false);
            g.disableScissor();

            // 翻折动态页片（前 0.5s 旧页上半片向下压扁；后 0.5s 新页下半片向下弹开）
            var pose = g.pose();
            pose.pushPose();
            if (flipT < 0.5F) {
                float k = 1.0F - flipT * 2.0F;
                pose.translate(0.0F, midY, 0.0F);
                pose.scale(1.0F, Math.max(0.04F, k), 1.0F);
                pose.translate(0.0F, -midY, 0.0F);
                g.enableScissor(x + 2, y + 2, x + w - 2, midY);
                g.fill(x + 1, y + 1, x + w - 1, midY, SRETheme.withAlpha(0xFF17131D, 0.96F * alpha));
                CinemaUiBridge.drawHeadline(g, prevText, cx, textTop, textSize, w - 20,
                        SRETheme.withAlpha(SRETheme.IVORY, (0.45F + 0.55F * k) * alpha), false);
                g.disableScissor();
            } else {
                float k = SRETheme.easeOutCubic((flipT - 0.5F) * 2.0F);
                pose.translate(0.0F, midY, 0.0F);
                pose.scale(1.0F, Math.max(0.04F, k), 1.0F);
                pose.translate(0.0F, -midY, 0.0F);
                g.enableScissor(x + 2, midY, x + w - 2, y + h - 2);
                g.fill(x + 1, midY, x + w - 1, y + h - 1, SRETheme.withAlpha(0xFF13101A, 0.96F * alpha));
                CinemaUiBridge.drawHeadline(g, curText, cx, textTop, textSize, w - 20, col, false);
                g.disableScissor();
            }
            pose.popPose();
        }

        // 中央横向翻牌合页缝 + 左右金属铰链钉
        g.fill(x + 2, midY, x + w - 2, midY + 1, SRETheme.withAlpha(0xFF040407, 0.92F * alpha));
        g.fill(x - 1, midY - 2, x + 3, midY + 3, SRETheme.withAlpha(SRETheme.GOLD, alpha));
        g.fill(x + w - 3, midY - 2, x + w + 1, midY + 3, SRETheme.withAlpha(SRETheme.GOLD, alpha));
    }

    /** 投票拉闸瞬间沿架空铜线疾驰向顶栏 01 节点的金色脉冲电流！ */
    private void renderTelegraphWirePulse(GuiGraphics g, VoteFlowFrame.Bounds b, int top, int h, float stampSec) {
        if (stampAt <= 0L || stampSec < 0.0F || stampSec > 0.72F || !CinemaUiBridge.motionEnabled()) {
            return;
        }
        float p = SRETheme.easeOutCubic(stampSec / 0.72F);
        float startX = b.x() + b.w() * 0.36F;
        float startY = top + h * 0.45F;
        float endX = b.x() + 16.0F;
        float endY = b.y() + 31.0F;
        float px = Mth.lerp(p, startX, endX);
        float py = Mth.lerp(p, startY, endY) - Mth.sin(p * Mth.PI) * 34.0F;
        float fade = 1.0F - p;
        CinemaUiBridge.fillRadialGlow(g, px, py, 24.0F, 20.0F,
                SRETheme.withAlpha(0xFFFFEAB0, 0.85F * fade), 0x00FFEAB0, true);
        var buf = CinemaUiBridge.quads(g, true);
        Matrix4f m = g.pose().last().pose();
        CinemaUiBridge.putDiamond(buf, m, px, py, 4.5F, SRETheme.withAlpha(SRETheme.IVORY, fade));
    }

    private void renderCompactTelegraph(GuiGraphics g, int mouseX, int mouseY, VoteFlowFrame.Bounds b,
                                        int top, int h, float dt, float intro) {
        List<VoteOption> options = ClientVoteCache.getOptions();
        int detailH = 58;
        int boardH = Math.max(92, h - detailH - 8);
        int rowH = 28;
        float maxScroll = Math.max(0.0F, options.size() * rowH - boardH);
        arcScrollTarget = Mth.clamp(arcScrollTarget, 0.0F, maxScroll);
        arcScroll = SRETheme.approach(arcScroll, arcScrollTarget, dt, 16.0F);
        hoveredIndex = -1;
        boolean drawerOpen = OpeningRolePassDrawer.SHARED.isExpanded();

        g.enableScissor(b.x(), top, b.x() + b.w(), top + boardH);
        for (int i = 0; i < options.size(); i++) {
            int ry = top + i * rowH - Math.round(arcScroll);
            if (ry + rowH < top || ry > top + boardH) continue;
            boolean hov = !drawerOpen && mouseX >= b.x() && mouseX < b.x() + b.w() && mouseY >= ry && mouseY < ry + rowH;
            boolean sel = ClientVoteCache.getSelectedIndices().contains(i);
            if (hov) {
                hoveredIndex = i;
                if (i != focusIndex) changeFocus(i, false);
            }
            UiSurface.controlCard(g, b.x() + 2, ry + 2, b.w() - 4, rowH - 4, hov ? 1.0F : 0.0F, sel, true, SRETheme.GOLD, intro);
            g.drawString(font, MapUiGraphics.clip(font, VoteModePresentation.name(options.get(i)).getString(), b.w() - 44),
                    b.x() + 12, ry + 10, sel ? SRETheme.GILT : SRETheme.IVORY, false);
        }
        g.disableScissor();

        if (!options.isEmpty()) {
            VoteOption opt = options.get(Mth.clamp(focusIndex, 0, options.size() - 1));
            int dy = top + boardH + 6;
            UiSurface.obsidianPanel(g, b.x(), dy, b.w(), detailH, SRETheme.GOLD, 0.94F);
            g.drawString(font, MapUiGraphics.clip(font, VoteModePresentation.name(opt).getString(), b.w() - 20),
                    b.x() + 10, dy + 8, SRETheme.GILT, false);
            var lines = font.split(VoteModePresentation.description(opt), b.w() - 20);
            boolean charaTease = CharaUiMeta.shouldShowVoteRefugeeTease(VoteModePresentation.path(opt.resultId()));
            for (int i = 0; i < Math.min(charaTease ? 1 : 2, lines.size()); i++) {
                g.drawString(font, lines.get(i), b.x() + 10, dy + 22 + i * 12, SRETheme.BODY, false);
            }
            CharaUiMeta.renderVoteRefugeeTease(g, font, VoteModePresentation.path(opt.resultId()),
                    b.x() + b.w() / 2, dy + 42, b.w() - 24);
        }
    }

    private static void renderStampSparks(GuiGraphics g, float cx, float cy, float t) {
        var buf = CinemaUiBridge.quads(g, true);
        Matrix4f m = g.pose().last().pose();
        float ease = SRETheme.easeOutCubic(t);
        float alpha = 1.0F - t;
        for (int i = 0; i < 16; i++) {
            float a = i * (Mth.TWO_PI / 16.0F) + 0.2F;
            float dist = 16.0F + ease * (28.0F + (i % 3) * 14.0F);
            float sx = cx + Mth.cos(a) * dist;
            float sy = cy + Mth.sin(a) * dist;
            CinemaUiBridge.putStrokeSegment(buf, m, sx, sy,
                    sx - Mth.cos(a) * (6.5F * alpha), sy - Mth.sin(a) * (6.5F * alpha),
                    1.25F, SRETheme.withAlpha(i % 2 == 0 ? SRETheme.GILT : SRETheme.EMBER, alpha * 0.92F));
        }
    }

    private enum ModeArchetype {
        MURDER, ROTATION, REVOLVER, WHEEL
    }

    private static ModeArchetype classifyMode(String rawId) {
        String p = VoteModePresentation.path(rawId).toLowerCase(Locale.ROOT);
        if (p.contains("rotation") || p.contains("role_pick") || p.contains("class_change")) {
            return ModeArchetype.ROTATION;
        }
        if (p.contains("loose") || p.contains("revolver") || p.contains("roulette") || p.contains("sniper")
                || p.contains("niko") || p.contains("brawl") || p.contains("war") || p.contains("pirate")) {
            return ModeArchetype.REVOLVER;
        }
        if (p.contains("wheel") || p.contains("chair") || p.contains("race") || p.contains("tag") || p.contains("hide")) {
            return ModeArchetype.WHEEL;
        }
        return ModeArchetype.MURDER;
    }

    private boolean isLeadingOrFocusedModeSupportingCards() {
        List<VoteOption> options = ClientVoteCache.getOptions();
        if (options.isEmpty()) {
            return true;
        }
        int checkIdx = Mth.clamp(focusIndex, 0, options.size() - 1);
        if (ClientVoteCache.isShowResults()) {
            int bestVotes = -1;
            for (var e : ClientVoteCache.getResults().entrySet()) {
                if (e.getValue() > bestVotes && e.getKey() >= 0 && e.getKey() < options.size()) {
                    bestVotes = e.getValue();
                    checkIdx = e.getKey();
                }
            }
        }
        return OpeningRolePassDrawer.doesModeSupportCards(options.get(checkIdx).resultId());
    }

    // ==================== 交互输入（优先交给黄铜职业卡暗匣） ====================

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (OpeningRolePassDrawer.SHARED.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button == 0 && hoveredIndex >= 0) {
            changeFocus(hoveredIndex, false);
            submit();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (OpeningRolePassDrawer.SHARED.mouseScrolled(mouseX, mouseY, verticalAmount)) {
            return true;
        }
        VoteFlowFrame.Bounds b = VoteFlowFrame.layout(width, height);
        if (b.w() < 520) {
            arcScrollTarget -= (float) verticalAmount * 32.0F;
        } else {
            arcScrollTarget -= (float) verticalAmount * 1.15F;
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (OpeningRolePassDrawer.SHARED.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }
        if (keyCode == 264 || keyCode == 265) {
            moveFocus(keyCode == 264 ? 1 : -1);
            return true;
        }
        if (keyCode == 257 || keyCode == 335) {
            submit();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (OpeningRolePassDrawer.SHARED.charTyped(codePoint, modifiers)) {
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    private void moveFocus(int direction) {
        int size = ClientVoteCache.getOptions().size();
        if (size == 0) {
            return;
        }
        int slotCap = currentArcVisibleSlots();
        int next = Mth.clamp(focusIndex + direction, 0, size - 1);
        changeFocus(next, true);
        if (next < arcScrollTarget) {
            arcScrollTarget = next;
        } else if (next >= arcScrollTarget + slotCap) {
            arcScrollTarget = next - slotCap + 1;
        }
    }

    private void changeFocus(int index, boolean playRatchet) {
        List<VoteOption> options = ClientVoteCache.getOptions();
        int next = Mth.clamp(index, 0, Math.max(0, options.size() - 1));
        if (next != focusIndex) {
            if (!options.isEmpty() && focusIndex >= 0 && focusIndex < options.size()) {
                previousTitle = VoteModePresentation.name(options.get(focusIndex)).getString();
            }
            focusChangedAt = System.currentTimeMillis();
            focusIndex = next;
            revolverTargetDeg += 60.0F;
            if (playRatchet) {
                playClick(1.04F + (next % 7) * 0.055F);
            }
        }
    }

    private void submit() {
        if (ClientVoteCache.getOptions().isEmpty()) {
            return;
        }
        ClientPlayNetworking.send(new VoteCastC2SPacket(List.of(focusIndex)));
        ClientVoteCache.onVoteSubmitted(List.of(focusIndex));
        stampAt = System.currentTimeMillis();
        sealSpring.snap(0.22F);
        revolverTargetDeg += 120.0F;
        playClick(0.92F);
    }

    private void playClick(float pitch) {
        if (minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), pitch, 0.45F));
        }
    }
}
