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

import com.mojang.blaze3d.vertex.BufferBuilder;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics;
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
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * <b>第一幕 · 午夜总站模式调度大屏</b>。
 *
 * <p>
 * 彻底摒弃沉重的双箱子灰框：采用无框感纵深站台布局，左侧机械翻牌式列车班次列表配物理弹簧滑出与实时得票光轨，
 * 右侧影院级模式大字排版、星盘水印与点击投票时落下的不规则滴蜡绯红火漆印章及金火星飞溅。
 * </p>
 */
public final class GameModeVoteScreen extends Screen {
    private static final int ROW_H = 34;

    private final FrameClock clock = new FrameClock();
    private final Map<Integer, Spring> rowSprings = new HashMap<>();
    private final Spring sealSpring = new Spring(0.0F, 340.0F, 18.0F);

    private int focusIndex;
    private int hoveredIndex = -1;
    private float scroll;
    private float scrollTarget;
    private long openedAt;
    private long focusChangedAt;
    private long stampAt;
    private int maxSecondsSeen = 25;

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
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        VoteFlowFrame.renderBackground(g, width, height);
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
        VoteFlowFrame.renderProgress(g, font, b, 0, null, remaining, maxSecondsSeen);

        float intro = SRETheme.easeOutCubic((System.currentTimeMillis() - openedAt) / 380.0F);
        int contentY = b.y() + 56;
        int contentH = b.h() - 68;

        if (b.w() < 520) {
            renderCompact(g, mouseX, mouseY, b, contentY, contentH, dt);
            VoteFlowTransition.render(g, width, height);
            return;
        }

        int listW = Mth.clamp((int) (b.w() * 0.48F), 220, 410);
        int gap = 22;
        int detailX = b.x() + listW + gap;
        int detailW = b.w() - listW - gap;
        int slide = Math.round((1.0F - intro) * 18.0F);

        // 左侧柔和暗曜石阅读渐变底（无生硬四边线框）
        g.fillGradient(b.x() - slide, contentY, b.x() - slide + listW, contentY + contentH,
                0xA8121018, 0xCC0B0910);
        g.fill(b.x() - slide, contentY, b.x() - slide + listW, contentY + 1, 0x55D9A441);

        // 中央垂直暗铜分割细轨 + 菱形节点
        int sepX = b.x() + listW + gap / 2;
        g.fillGradient(sepX, contentY + 8, sepX + 1, contentY + contentH - 8, 0x10D9A441, 0x48D9A441);
        CinemaUiBridge.drawDiamond(g, sepX, contentY + contentH / 2, 3, 0xAAD9A441);

        renderBoard(g, mouseX, mouseY, b.x() - slide, contentY, listW, contentH, dt);
        renderDetail(g, detailX + slide, contentY, detailW, contentH, dt);
        VoteFlowTransition.render(g, width, height);
    }

    private void renderCompact(GuiGraphics g, int mouseX, int mouseY, VoteFlowFrame.Bounds b,
                               int contentY, int contentH, float dt) {
        int detailH = 68;
        int boardH = Math.max(96, contentH - detailH - 8);
        g.fillGradient(b.x(), contentY, b.x() + b.w(), contentY + boardH, 0xA8121018, 0xCC0B0910);
        renderBoard(g, mouseX, mouseY, b.x(), contentY, b.w(), boardH, dt);

        List<VoteOption> options = ClientVoteCache.getOptions();
        if (!options.isEmpty()) {
            VoteOption option = options.get(Mth.clamp(focusIndex, 0, options.size() - 1));
            int dy = contentY + boardH + 8;
            UiSurface.obsidianPanel(g, b.x(), dy, b.w(), detailH, SRETheme.GOLD, 0.92F);
            g.drawString(font, MapUiGraphics.clip(font, VoteModePresentation.name(option).getString(), b.w() - 24),
                    b.x() + 12, dy + 9, SRETheme.GILT, false);
            var lines = font.split(VoteModePresentation.description(option), b.w() - 24);
            for (int i = 0; i < Math.min(3, lines.size()); i++) {
                g.drawString(font, lines.get(i), b.x() + 12, dy + 23 + i * 12, SRETheme.BODY, false);
            }
        }
    }

    private void renderBoard(GuiGraphics g, int mouseX, int mouseY, int x, int y, int w, int h, float dt) {
        List<VoteOption> options = ClientVoteCache.getOptions();
        int headerH = 28;
        g.drawString(font, Component.translatable("gui.sre.vote_flow.departures").withStyle(ChatFormatting.BOLD),
                x + 12, y + 10, SRETheme.GILT, false);
        if (ClientVoteCache.isShowResults()) {
            Component votesLabel = Component.translatable("gui.sre.vote_flow.votes");
            g.drawString(font, votesLabel, x + w - 14 - font.width(votesLabel), y + 10, SRETheme.MUTED, false);
        }
        g.fill(x + 10, y + headerH - 1, x + w - 10, y + headerH, 0x3AD9A441);

        int viewportY = y + headerH + 2;
        int viewportH = Math.max(24, h - headerH - 10);
        int contentH = options.size() * ROW_H;
        int maxScroll = Math.max(0, contentH - viewportH);
        scrollTarget = Mth.clamp(scrollTarget, 0, maxScroll);
        scroll = SRETheme.approach(scroll, scrollTarget, dt, 16.0F);

        int totalVotes = 0;
        if (ClientVoteCache.isShowResults()) {
            for (int v : ClientVoteCache.getResults().values()) {
                totalVotes += Math.max(0, v);
            }
        }

        hoveredIndex = -1;
        g.enableScissor(x, viewportY, x + w, viewportY + viewportH);
        long now = System.currentTimeMillis();
        for (int i = 0; i < options.size(); i++) {
            int rowY = viewportY + i * ROW_H - Math.round(scroll);
            if (rowY + ROW_H < viewportY - 4 || rowY > viewportY + viewportH + 4) {
                continue;
            }
            float rowIn = SRETheme.easeOutCubic((now - openedAt - i * 32L) / 280.0F);
            boolean hover = mouseX >= x + 4 && mouseX < x + w - 6 && mouseY >= rowY && mouseY < rowY + ROW_H
                    && mouseY >= viewportY && mouseY < viewportY + viewportH;
            boolean selected = ClientVoteCache.getSelectedIndices().contains(i);
            boolean focused = i == focusIndex;
            if (hover) {
                hoveredIndex = i;
                if (i != focusIndex) {
                    changeFocus(i);
                }
            }

            Spring sp = rowSprings.computeIfAbsent(i, k -> new Spring(0.0F, 260.0F, 20.0F));
            float lift = CinemaUiBridge.motionEnabled()
                    ? sp.step((hover || focused || selected) ? 1.0F : 0.0F, dt)
                    : ((hover || focused || selected) ? 1.0F : 0.0F);

            int slideX = Math.round((1.0F - rowIn) * 20.0F + lift * 6.0F);
            int rx = x + 6 + slideX;
            int rw = Math.max(40, w - 16 - Math.round(lift * 6.0F));
            int ry = rowY + 2;
            int rh = ROW_H - 4;

            // 机械翻牌底面：曜石暖铜光效 + 无厚重外盒
            int topBg = selected
                    ? SRETheme.withAlpha(0xFF3E2D16, (0.72F + 0.14F * lift) * rowIn)
                    : SRETheme.withAlpha(SRETheme.blendColors(0xFF15121A, 0xFF281F1B, lift), (0.55F + 0.25F * lift) * rowIn);
            int botBg = SRETheme.withAlpha(0xFF0E0C13, 0.78F * rowIn);
            g.fillGradient(rx, ry, rx + rw, ry + rh, topBg, botBg);

            // 左侧暖琥珀光柱（选中更亮更宽）
            int pillarW = selected ? 3 : (lift > 0.15F ? 2 : 1);
            int pillarCol = selected ? SRETheme.GILT : (lift > 0.15F ? SRETheme.GOLD : SRETheme.CARD_BORDER);
            g.fill(rx, ry + 3, rx + pillarW, ry + rh - 3, SRETheme.withAlpha(pillarCol, rowIn));

            // 复古翻牌编号框
            String num = String.format("%02d", i + 1);
            int boxX = rx + 10;
            int boxY = ry + (rh - 14) / 2;
            g.fill(boxX, boxY, boxX + 20, boxY + 14, SRETheme.withAlpha(0xFF0A090E, 0.90F * rowIn));
            g.fill(boxX, boxY + 7, boxX + 20, boxY + 8, SRETheme.withAlpha(0xFF2A211A, 0.70F * rowIn));
            g.drawCenteredString(font, num, boxX + 10, boxY + 3,
                    SRETheme.withAlpha(selected ? SRETheme.GILT : SRETheme.MUTED, rowIn));

            // 模式名称
            Component localizedName = VoteModePresentation.name(options.get(i));
            int reserved = ClientVoteCache.isShowResults() ? 92 : 52;
            String clipped = MapUiGraphics.clip(font, localizedName.getString(), Math.max(36, rw - reserved));
            int nameColor = selected ? SRETheme.GILT : (lift > 0.35F ? SRETheme.IVORY : SRETheme.BODY);
            g.drawString(font, clipped, boxX + 28, ry + (rh - 8) / 2, SRETheme.withAlpha(nameColor, rowIn), false);

            // 实时票数与底部比例发光铜条
            if (ClientVoteCache.isShowResults()) {
                int votes = ClientVoteCache.getResults().getOrDefault(i, 0);
                String voteStr = String.valueOf(votes);
                int vx = rx + rw - 10 - font.width(voteStr);
                g.drawString(font, voteStr, vx, ry + (rh - 8) / 2,
                        SRETheme.withAlpha(selected ? SRETheme.GILT : SRETheme.MUTED, rowIn), false);
                if (totalVotes > 0 && votes > 0) {
                    float share = Mth.clamp(votes / (float) totalVotes, 0.0F, 1.0F);
                    int barW = Math.max(4, Math.round((rw - 8) * share));
                    g.fillGradient(rx + 4, ry + rh - 2, rx + 4 + barW, ry + rh - 1,
                            SRETheme.withAlpha(SRETheme.GOLD, 0.85F * rowIn),
                            SRETheme.withAlpha(SRETheme.GILT, 0.95F * rowIn));
                }
            } else if (lift > 0.06F) {
                int half = Math.round((rw - 12) * 0.5F * lift);
                int mid = rx + rw / 2;
                g.fill(mid - half, ry + rh - 2, mid + half, ry + rh - 1,
                        SRETheme.withAlpha(SRETheme.GOLD, 0.72F * lift * rowIn));
            }
        }
        g.disableScissor();

        if (maxScroll > 0) {
            int thumbH = Math.max(20, viewportH * viewportH / contentH);
            int thumbY = viewportY + Math.round((viewportH - thumbH) * scroll / maxScroll);
            UiSurface.scrollbar(g, x + w - 7, viewportY, viewportH, thumbY, thumbH, false);
        }
    }

    private void renderDetail(GuiGraphics g, int x, int y, int w, int h, float dt) {
        List<VoteOption> options = ClientVoteCache.getOptions();
        if (options.isEmpty()) {
            return;
        }
        focusIndex = Mth.clamp(focusIndex, 0, options.size() - 1);
        VoteOption option = options.get(focusIndex);
        boolean selected = ClientVoteCache.getSelectedIndices().contains(focusIndex);

        float detailIn = SRETheme.easeOutCubic((System.currentTimeMillis() - focusChangedAt) / 240.0F);
        int shiftY = Math.round((1.0F - detailIn) * 10.0F);
        float centerX = x + w * 0.5F;

        // 背后缓慢旋转的星盘水印与柔光（无任何矩形框）
        float spin = CinemaUiBridge.motionEnabled() ? CinemaUiBridge.continuousSeconds() * 6.0F : 0.0F;
        int dialSize = Mth.clamp(Math.min(w, h) - 32, 110, 210);
        CinemaUiBridge.fillRadialGlow(g, centerX, y + h * 0.36F, w * 0.45F, h * 0.35F,
                SRETheme.withAlpha(selected ? SRETheme.GILT : SRETheme.GOLD, (selected ? 0.20F : 0.11F) * detailIn),
                0x00D9A441, true);
        CinemaUiBridge.drawSpinningSprite(g, SpriteId.OUTER_DIAL, Math.round(centerX), y + h / 2 - 12,
                dialSize, spin, SRETheme.withAlpha(SRETheme.GOLD, 0.14F * detailIn));

        // 顶部细眉题
        Component service = Component.translatable("gui.sre.vote_flow.current_service");
        g.drawCenteredString(font, service, Math.round(centerX), y + 18 + shiftY,
                SRETheme.withAlpha(SRETheme.GOLD_DIM, detailIn));

        // 影院大字标题（Skija 高清字距 + 偶尔掠过的金属扫光）
        String title = VoteModePresentation.name(option).getString();
        int headlineSize = w >= 320 ? 24 : 18;
        int titleY = y + 40 + shiftY;
        CinemaUiBridge.drawHeadline(g, title, Math.round(centerX), titleY, headlineSize, w - 24,
                SRETheme.withAlpha(selected ? SRETheme.GILT : SRETheme.IVORY, detailIn), false);
        float sweep = (CinemaUiBridge.continuousSeconds() * 0.42F) % 2.4F;
        if (sweep <= 1.0F) {
            CinemaUiBridge.drawHeadlineGlint(g, title, Math.round(centerX), titleY, headlineSize, w - 24,
                    sweep, detailIn * 0.72F);
        }

        // 中央菱形黄铜分界轨
        int divY = titleY + headlineSize + 14;
        CinemaUiBridge.drawDivider(g, Math.round(centerX), divY, Math.round((w - 56) * detailIn), detailIn * 0.90F);

        // 宽松优雅的简介排版
        Component description = VoteModePresentation.description(option);
        int lineY = divY + 18;
        var lines = font.split(description, Math.max(80, w - 44));
        for (var line : lines) {
            if (lineY + font.lineHeight > y + h - 68) {
                break;
            }
            g.drawCenteredString(font, line, Math.round(centerX), lineY + shiftY,
                    SRETheme.withAlpha(SRETheme.BODY, detailIn));
            lineY += 15;
        }

        // 底部状态提示与实体绯红滴蜡火漆印章
        float sealTarget = selected ? 1.0F : 0.0F;
        float sealVal = CinemaUiBridge.motionEnabled() ? sealSpring.step(sealTarget, dt) : sealTarget;
        if (sealVal > 0.04F) {
            float sealCx = x + w - 48.0F;
            float sealCy = y + h - 46.0F;
            float stampScale = 1.0F + Math.max(0.0F, (1.0F - sealVal)) * 0.45F;
            UiSurface.drawWaxSeal(g, font, sealCx, sealCy, 54.0F,
                    Component.translatable("gui.sre.vote_flow.voted").getString(),
                    UiSurface.SealStyle.CRIMSON, stampScale * Mth.clamp(sealVal, 0.0F, 1.08F),
                    Mth.clamp(sealVal, 0.0F, 1.0F));

            // 落印瞬间飞溅的金色火星（0.55s）
            float sparkT = (System.currentTimeMillis() - stampAt) / 550.0F;
            if (sparkT >= 0.0F && sparkT < 1.0F && CinemaUiBridge.motionEnabled()) {
                renderStampSparks(g, sealCx, sealCy, sparkT);
            }
        }

        Component state = selected
                ? Component.translatable("gui.sre.vote_flow.voted")
                : Component.translatable("gui.sre.vote_flow.select_hint");
        g.drawCenteredString(font, MapUiGraphics.clip(font, state.getString(), w - 24),
                Math.round(centerX), y + h - 22, selected ? SRETheme.GILT : SRETheme.MUTED);
    }

    private static void renderStampSparks(GuiGraphics g, float cx, float cy, float t) {
        BufferBuilder buf = CinemaUiBridge.beginQuads(g);
        Matrix4f m = g.pose().last().pose();
        float ease = SRETheme.easeOutCubic(t);
        float alpha = 1.0F - t;
        for (int i = 0; i < 14; i++) {
            float a = i * (Mth.TWO_PI / 14.0F) + 0.25F;
            float dist = 16.0F + ease * (26.0F + (i % 3) * 14.0F);
            float sx = cx + Mth.cos(a) * dist;
            float sy = cy + Mth.sin(a) * dist;
            CinemaUiBridge.putStrokeSegment(buf, m, sx, sy,
                    sx - Mth.cos(a) * (6.0F * alpha), sy - Mth.sin(a) * (6.0F * alpha),
                    1.2F, SRETheme.withAlpha(i % 2 == 0 ? SRETheme.GILT : SRETheme.EMBER, alpha * 0.90F));
        }
        CinemaUiBridge.finishBatch(buf, true);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && hoveredIndex >= 0) {
            changeFocus(hoveredIndex);
            submit();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scrollTarget -= (float) verticalAmount * ROW_H * 1.5F;
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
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

    private void moveFocus(int direction) {
        int size = ClientVoteCache.getOptions().size();
        if (size == 0) {
            return;
        }
        changeFocus(Mth.clamp(focusIndex + direction, 0, size - 1));
        float rowTop = focusIndex * ROW_H;
        VoteFlowFrame.Bounds b = VoteFlowFrame.layout(width, height);
        int viewportH = b.h() - (b.w() < 520 ? 156 : 112);
        if (rowTop < scrollTarget) {
            scrollTarget = rowTop;
        }
        if (rowTop + ROW_H > scrollTarget + viewportH) {
            scrollTarget = rowTop + ROW_H - viewportH;
        }
        playClick(1.18F);
    }

    private void changeFocus(int index) {
        int next = Mth.clamp(index, 0, Math.max(0, ClientVoteCache.getOptions().size() - 1));
        if (next != focusIndex) {
            focusChangedAt = System.currentTimeMillis();
        }
        focusIndex = next;
    }

    private void submit() {
        if (ClientVoteCache.getOptions().isEmpty()) {
            return;
        }
        ClientPlayNetworking.send(new VoteCastC2SPacket(List.of(focusIndex)));
        ClientVoteCache.onVoteSubmitted(List.of(focusIndex));
        stampAt = System.currentTimeMillis();
        sealSpring.snap(0.25F);
        playClick(0.95F);
    }

    private void playClick(float pitch) {
        if (minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), pitch, 0.45F));
        }
    }
}
