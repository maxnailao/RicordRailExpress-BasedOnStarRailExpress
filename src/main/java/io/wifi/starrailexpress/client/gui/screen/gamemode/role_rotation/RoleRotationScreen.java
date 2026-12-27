package io.wifi.starrailexpress.client.gui.screen.gamemode.role_rotation;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.client.gui.screen.WithParentScreenPauseScreen;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics;
import io.wifi.starrailexpress.client.ui.CinemaSculptAssets;
import io.wifi.starrailexpress.client.ui.RoleFlagRenderer;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.content.vote.client.RoleRotationCache;
import io.wifi.starrailexpress.content.vote.client.VoteFlowFrame;
import io.wifi.starrailexpress.network.RoleRotationSelectC2SPacket;
import net.exmo.sre.loading.CinemaUiBridge;
import net.exmo.sre.loading.CinemaUiBridge.FrameClock;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FastColor.ARGB32;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.screen.RoleIntroduceScreen;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.*;

/**
 * <b>轮选职业剧场界面（月夜列车 · Art-Deco 曜石黄铜 V2）</b>。
 *
 * <p>
 * 完整保留原轮选同步、不可见脱敏（{@code isHideSelections} / {@code concealCandidateDetails}）、
 * 滚轮/拖动滚动条、自动定位、快捷介绍页与 ESC 暂停菜单，全面升级为曜石雕花面板、复古怀表倒计时、
 * 2× 燕尾丝绒职业旗帜展卡与已选定火漆印章。
 * </p>
 */
public class RoleRotationScreen extends Screen {
    private static final int PAD = 12;
    private static final int GAP = 10;
    private static final int MIN_LEFT_W = 186;
    private static final int MAX_LEFT_W = 284;
    private static final int PLAYER_ROW_H = 30;
    private static final int CARD_H = 114;
    private static final int DETAIL_LINE_H = 12;
    private static final int TOOLTIP_W = 200;

    private final FrameClock clock = new FrameClock();
    private final float[] cardHover = new float[4];

    private int leftX, leftY, leftW, panelH;
    private int rightX, rightY, rightW, cardW, cardY, cardGap;
    private int detailX, detailY, detailW, detailH;

    private int tickCounter;
    private int maxSecondsSeen = 30;
    private int playerListScroll;
    private int maxPlayerListScroll;
    private int hoveredCardIndex = -1;
    private int hoveredDetailIndex = -1;
    private int hoveredPlayerIndex = -1;

    private boolean scrolling;
    private double scrollBarClickOffset;

    private int lastAutoScrollRow = -1;
    private int autoScrollTarget;
    private boolean autoScrolling;

    public RoleRotationScreen() {
        super(Component.translatable("gui.sre.role_rotation.title").withStyle(ChatFormatting.GOLD));
    }

    @Override
    protected void init() {
        super.init();
        computeLayout();
        calculateScroll();
        int sec = RoleRotationCache.getDisplaySeconds();
        if (sec > maxSecondsSeen) {
            maxSecondsSeen = sec;
        }
    }

    private void computeLayout() {
        int outerPad = width < 480 ? 6 : PAD;
        int sectionGap = width < 480 ? 6 : GAP;
        leftX = outerPad;
        leftY = outerPad + 26;
        panelH = Math.max(130, height - leftY - outerPad - 12);
        leftW = width < 520
                ? Mth.clamp((int) (width * 0.29F), 116, 168)
                : Mth.clamp((int) (width * 0.27F), MIN_LEFT_W, MAX_LEFT_W);
        rightX = leftX + leftW + sectionGap;
        rightY = leftY;
        rightW = Math.max(140, width - rightX - outerPad);
        int innerPad = rightW < 260 ? 6 : PAD;
        cardGap = rightW < 280 ? 4 : GAP;
        cardY = rightY + 52;
        int availCardsW = Math.max(120, rightW - innerPad * 2);
        cardW = Math.max(28, (availCardsW - cardGap * 3) / 4);
        detailX = rightX + innerPad;
        detailY = cardY + CARD_H + sectionGap;
        detailW = rightW - innerPad * 2;
        detailH = Math.max(60, rightY + panelH - detailY - innerPad);
    }

    private void calculateScroll() {
        int listH = getPlayerListHeight();
        int totalContent = RoleRotationCache.getTotalPlayers() * PLAYER_ROW_H;
        maxPlayerListScroll = Math.max(0, totalContent - listH);
        playerListScroll = Mth.clamp(playerListScroll, 0, maxPlayerListScroll);
    }

    private int getPlayerListHeight() {
        return Math.max(48, panelH - 54);
    }

    private int scrollBarX() {
        return leftX + leftW - PAD - UiSurface.SCROLL_WIDTH;
    }

    private int scrollBarY() {
        return leftY + PAD + 24;
    }

    private int scrollBarH() {
        return getPlayerListHeight();
    }

    private int thumbHeight() {
        int h = scrollBarH();
        int content = Math.max(h, RoleRotationCache.getTotalPlayers() * PLAYER_ROW_H);
        return Math.max(20, h * h / content);
    }

    private int thumbTopY() {
        int h = scrollBarH();
        int thumb = thumbHeight();
        return scrollBarY() + (int) ((h - thumb) * (playerListScroll / (double) Math.max(1, maxPlayerListScroll)));
    }

    @Override
    public void tick() {
        super.tick();
        tickCounter++;
        RoleRotationCache.tickTimers();
        int sec = RoleRotationCache.getDisplaySeconds();
        if (sec > maxSecondsSeen) {
            maxSecondsSeen = sec;
        }
        updateAutoScroll();
    }

    private void renderOverlayMessageOnScreen(GuiGraphics context, int mouseX, int mouseY, float delta) {
        if (minecraft == null || minecraft.gui == null) {
            return;
        }
        var message = minecraft.gui.overlayMessageString;
        int displaytime = minecraft.gui.overlayMessageTime;
        if (message == null || displaytime <= 0) {
            return;
        }
        float f = (float) displaytime - delta;
        int i = Math.min(255, (int) (f * 255.0F / 20.0F));
        if (i > 8) {
            int j = minecraft.gui.animateOverlayMessageColor
                    ? Mth.hsvToArgb(f / 50.0F, 0.7F, 0.6F, i)
                    : ARGB32.color(i, -1);
            int twidth = font.width(message);
            context.drawStringWithBackdrop(font, message, (width - twidth) / 2, 5, twidth, j);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float dt = clock.tick();
        super.render(g, mouseX, mouseY, partialTick);
        computeLayout();
        calculateScroll();
        hoveredCardIndex = -1;
        hoveredDetailIndex = -1;
        hoveredPlayerIndex = -1;

        drawTitleBar(g);
        UiSurface.obsidianPanel(g, leftX, leftY, leftW, panelH, SRETheme.GOLD, 0.94F);
        UiSurface.obsidianPanel(g, rightX, rightY, rightW, panelH, SRETheme.GOLD, 0.94F);

        drawPlayerList(g, mouseX, mouseY);
        drawTurnInfo(g);
        drawRoleArea(g, mouseX, mouseY, dt);
        drawFooter(g);

        renderPlayerRoleTooltip(g, mouseX, mouseY);
        renderOverlayMessageOnScreen(g, mouseX, mouseY, partialTick);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        VoteFlowFrame.renderBackground(g, width, height);
    }

    private void drawTitleBar(GuiGraphics g) {
        CinemaUiBridge.drawLeftText(g, title.getString(), PAD + 2, 10, 14, width / 2, SRETheme.GILT, true);
        Component turn = Component.translatable("gui.sre.role_rotation.current_round",
                RoleRotationCache.getCurrentRoundIndex());
        g.drawString(font, turn, width - PAD - font.width(turn), 14, SRETheme.IVORY, false);
        g.fillGradient(PAD, 31, width - PAD, 32, 0x66D9A441, 0x18D9A441);
    }

    private void drawPlayerList(GuiGraphics g, int mouseX, int mouseY) {
        int x = leftX + PAD;
        int y = leftY + PAD + 24;
        int w = leftW - PAD * 2;
        int h = getPlayerListHeight();

        Component listTitle = Component.translatable("gui.sre.role_rotation.player_list");
        g.drawString(font, listTitle, x, leftY + PAD + 4, SRETheme.GILT, false);
        g.fill(x, leftY + PAD + 18, x + w, leftY + PAD + 19, 0x3AD9A441);

        List<Map.Entry<UUID, Integer>> players = getSortedPlayers();
        Set<UUID> roundPlayers = RoleRotationCache.getRoundCandidates().keySet();

        int hoverZoneW = maxPlayerListScroll > 0 ? w - UiSurface.SCROLL_WIDTH - 4 : w;
        g.enableScissor(x, y, x + w, y + h);
        int drawY = y - playerListScroll;
        for (int i = 0; i < players.size(); i++) {
            Map.Entry<UUID, Integer> entry = players.get(i);
            UUID uuid = entry.getKey();
            int rowY = drawY + i * PLAYER_ROW_H;
            if (rowY + PLAYER_ROW_H < y || rowY > y + h) {
                continue;
            }
            boolean rowHover = inside(mouseX, mouseY, x, rowY, hoverZoneW, PLAYER_ROW_H - 3);
            if (rowHover) {
                hoveredPlayerIndex = i;
            }
            boolean inThisRound = roundPlayers.contains(uuid);
            int rowAccent = inThisRound ? SRETheme.GREEN : SRETheme.GOLD;
            UiSurface.controlCard(g, x, rowY, hoverZoneW, PLAYER_ROW_H - 3,
                    rowHover ? 0.9F : 0.0F, inThisRound, true, rowAccent, 0.88F);

            String index = "#" + entry.getValue();
            g.drawString(font, index, x + 7, rowY + 9,
                    rowHover ? SRETheme.GILT : (inThisRound ? SRETheme.GREEN : SRETheme.MUTED), false);

            SRERole concrete = getConcreteRoleAtRow(i);
            int rightEdge = x + hoverZoneW - 6;
            if (concrete != null) {
                int flagX = rightEdge - 18;
                RoleFlagRenderer.drawFramedFlag(g, RoleFlagRenderer.resolveRoleSprite(concrete),
                        flagX, rowY + 3, 1, getRoleDisplayColor(concrete), 0.95F, false);
                rightEdge = flagX - 5;
            }

            Component roleName = selectedRoleText(uuid);
            int roleColor = roleName.getStyle().getColor() != null ? roleName.getStyle().getColor().getValue() : SRETheme.BLUE;
            if (rowHover && concrete != null) {
                roleColor = SRETheme.GILT;
            }
            int textStart = x + 32;
            String shown = MapUiGraphics.clip(font, roleName.getString(), Math.max(28, rightEdge - textStart));
            g.drawString(font, shown, Math.max(textStart, rightEdge - font.width(shown)), rowY + 9, roleColor, false);
        }
        g.disableScissor();

        if (maxPlayerListScroll > 0) {
            UiSurface.scrollbar(g, scrollBarX(), scrollBarY(), scrollBarH(), thumbTopY(), thumbHeight(), scrolling);
        }
    }

    private Component selectedRoleText(UUID uuid) {
        String rolePath = RoleRotationCache.getSelectedRoles().get(uuid);
        if (RoleRotationCache.isHideSelections() && !isLocalPlayer(uuid)) {
            return rolePath == null
                    ? Component.translatable("gui.sre.role_rotation.hidden_unselected").withStyle(ChatFormatting.DARK_GRAY)
                    : Component.translatable("gui.sre.role_rotation.hidden_selected").withStyle(ChatFormatting.GREEN);
        }
        if (rolePath == null) {
            return Component.literal("?").withStyle(ChatFormatting.DARK_GRAY);
        }
        if (RoleRotationCache.getRandomChoosers().contains(uuid)) {
            return Component.translatable("gui.sre.role_rotation.random").withStyle(ChatFormatting.GOLD);
        }
        SRERole role = getRoleByPath(rolePath);
        if (role == null) {
            return Component.literal(rolePath).withStyle(ChatFormatting.AQUA);
        }
        if (role.isFlag("inner.role_rotation.hidden")) {
            return Component.translatable("gui.sre.role_rotation.random").withStyle(ChatFormatting.GOLD);
        }
        int factionColor = getFactionColor(role);
        return RoleUtils.getRoleName(role).withStyle(style -> style.withColor(factionColor));
    }

    private boolean isLocalPlayer(UUID uuid) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.getUUID().equals(uuid);
    }

    private int getFactionColor(SRERole role) {
        if (role.isVigilanteTeam()) return 0xFF22BBCC;
        if (role.canUseKiller()) return SRETheme.RED;
        if (role.isInnocent()) return SRETheme.GREEN;
        if (role.isNeutralForKiller()) return 0xFFAA44CC;
        if (role.isNeutrals()) return SRETheme.GOLD;
        return SRETheme.BLUE;
    }

    private int getRoleDisplayColor(SRERole role) {
        if (role.isNeutralForKiller()) return 0xFFAA44CC;
        return role.getColor() | 0xFF000000;
    }

    private List<Map.Entry<UUID, Integer>> getSortedPlayers() {
        List<Map.Entry<UUID, Integer>> players = new ArrayList<>(RoleRotationCache.getRotationOrder().entrySet());
        players.sort(Comparator.comparingInt(Map.Entry::getValue));
        return players;
    }

    private SRERole getConcreteRoleAtRow(int row) {
        List<Map.Entry<UUID, Integer>> players = getSortedPlayers();
        if (row < 0 || row >= players.size()) {
            return null;
        }
        UUID uuid = players.get(row).getKey();
        if (RoleRotationCache.isHideSelections() && !isLocalPlayer(uuid)) {
            return null;
        }
        String rolePath = RoleRotationCache.getSelectedRoles().get(uuid);
        if (rolePath == null || RoleRotationCache.getRandomChoosers().contains(uuid)) {
            return null;
        }
        SRERole role = getRoleByPath(rolePath);
        if (role == null || role.isFlag("inner.role_rotation.hidden")) {
            return null;
        }
        return role;
    }

    private void renderPlayerRoleTooltip(GuiGraphics g, int mouseX, int mouseY) {
        if (scrolling || hoveredPlayerIndex < 0) {
            return;
        }
        SRERole role = getConcreteRoleAtRow(hoveredPlayerIndex);
        if (role == null) {
            return;
        }
        List<FormattedCharSequence> lines = new ArrayList<>();
        lines.add(RoleUtils.getRoleName(role).copy()
                .withStyle(style -> style.withBold(true).withColor(role.getColor() | 0xFF000000))
                .getVisualOrderText());
        lines.addAll(font.split(RoleUtils.getRoleSimpleDescription(role), TOOLTIP_W));
        g.renderTooltip(font, lines, mouseX, mouseY);
    }

    private void drawTurnInfo(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        int x = rightX + PAD;
        int y = rightY + PAD;

        int seconds = Math.max(0, RoleRotationCache.getDisplaySeconds());
        UiSurface.drawPocketWatch(g, font, x + 19.0F, y + 17.0F, 36, seconds, Math.max(maxSecondsSeen, Math.max(15, seconds)), 1.0F);

        int textX = x + 46;
        if (!RoleRotationCache.isSelecting()) {
            Component phase = Component.translatable("gui.sre.role_rotation.adjust_phase");
            g.drawString(font, phase, textX, y + 12, SRETheme.GILT, false);
        } else {
            Component label = Component.translatable("gui.sre.role_rotation.current_round",
                    RoleRotationCache.getCurrentRoundIndex());
            g.drawString(font, label, textX, y + 12, SRETheme.IVORY, false);
        }

        int myIndex = RoleRotationCache.getMyRotationIndex();
        if (myIndex > 0) {
            Component mine = Component.translatable("gui.sre.role_rotation.your_index", myIndex)
                    .withStyle(ChatFormatting.AQUA);
            g.drawString(font, mine, rightX + rightW - PAD - font.width(mine), y + 12, SRETheme.BLUE, false);
        }
        g.fill(x, rightY + 46, rightX + rightW - PAD, rightY + 47, 0x3AD9A441);
    }

    private void drawRoleArea(GuiGraphics g, int mouseX, int mouseY, float dt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        UUID myUuid = mc.player.getUUID();
        boolean hasSelected = RoleRotationCache.getSelectedRoles().containsKey(myUuid);
        boolean isMyTurn = RoleRotationCache.isMyTurn();
        boolean canChoose = isMyTurn && !hasSelected && RoleRotationCache.isSelecting();
        boolean concealCandidateDetails = RoleRotationCache.isHideSelections() && !hasSelected;

        if (!isMyTurn && !hasSelected) {
            drawWaitingText(g);
            return;
        }

        List<String> myCandidates = RoleRotationCache.getMyCandidates();

        if (hasSelected) {
            String selectedPath = RoleRotationCache.getSelectedRoles().get(myUuid);
            hoveredDetailIndex = detailIndexForSelected(selectedPath, myCandidates);
            drawDetail(g, selectedPath, myCandidates, false, true);
            return;
        }

        // 右侧选角主舞台：斜射体积聚光束 + 4 张微弧斜置「命运塔罗牌」
        float t = CinemaUiBridge.motionEnabled() ? CinemaUiBridge.continuousSeconds() : 0.0F;
        if (!CinemaUiBridge.fast() && (hoveredCardIndex >= 0 || canChoose)) {
            int spotIdx = hoveredCardIndex >= 0 ? hoveredCardIndex : 1;
            float targetX = detailX + spotIdx * (cardW + cardGap) + cardW * 0.5F;
            com.mojang.blaze3d.vertex.BufferBuilder beam = CinemaUiBridge.beginQuads(g);
            org.joml.Matrix4f m = g.pose().last().pose();
            int cTop = SRETheme.withAlpha(0xFFFFE5A6, 0.14F);
            int cBot = 0x00FFE5A6;
            CinemaUiBridge.putQuad(beam, m,
                    rightX + rightW * 0.5F - 22.0F, rightY + 46.0F, cTop,
                    rightX + rightW * 0.5F + 22.0F, rightY + 46.0F, cTop,
                    targetX + cardW * 0.85F, cardY + CARD_H + 18.0F, cBot,
                    targetX - cardW * 0.85F, cardY + CARD_H + 18.0F, cBot);
            CinemaUiBridge.finishBatch(beam, true);
        }

        // 先画未悬停牌，再画悬停牌保证浮起塔罗牌永远在最上层
        for (int i = 0; i < 4; i++) {
            int x = detailX + i * (cardW + cardGap);
            boolean hover = canChoose && inside(mouseX, mouseY, x, cardY, cardW, CARD_H);
            if (hover) {
                hoveredCardIndex = i;
                hoveredDetailIndex = i;
            }
            cardHover[i] = SRETheme.approach(cardHover[i], hover ? 1.0F : 0.0F, dt, 14.0F);
        }
        for (int pass = 0; pass < 2; pass++) {
            if (pass == 1) {
                g.flush();
            }
            for (int i = 0; i < 4; i++) {
                boolean isHov = (i == hoveredCardIndex);
                if ((pass == 0 && isHov) || (pass == 1 && !isHov)) continue;
                int x = detailX + i * (cardW + cardGap);
                float fanOffset = i - 1.5F;
                float tiltDeg = fanOffset * 2.6F * (1.0F - cardHover[i] * 0.92F);
                int archDrop = Math.round(fanOffset * fanOffset * 3.0F * (1.0F - cardHover[i]));
                if (isHov) {
                    g.pose().pushPose();
                    g.pose().translate(0.0F, 0.0F, 30.0F);
                }
                try {
                    drawRoleCard(g, x, cardY + archDrop, cardW, CARD_H, i, myCandidates, cardHover[i], canChoose,
                            concealCandidateDetails, tiltDeg, t);
                } finally {
                    if (isHov) {
                        g.flush();
                        g.pose().popPose();
                    }
                }
            }
        }

        drawDetail(g, null, myCandidates, concealCandidateDetails, false);
    }

    private void drawRoleCard(GuiGraphics g, int x, int y, int w, int h, int index, List<String> candidates,
                              float hover, boolean enabled, boolean concealCandidateDetails,
                              float tiltDeg, float timeSec) {
        int liftY = y - Math.round(hover * 7.0F);
        int accent = SRETheme.GOLD;
        SRERole role = (index < 3 && index < candidates.size()) ? getRoleByPath(candidates.get(index)) : null;
        if (role != null) {
            accent = concealCandidateDetails ? getFactionColor(role) : getRoleDisplayColor(role);
        }

        var pose = g.pose();
        pose.pushPose();
        try {
            float cx = x + w * 0.5F;
            float cy = liftY + h * 0.5F;
            pose.translate(cx, cy, 0.0F);
            if (Math.abs(tiltDeg) > 0.02F && CinemaUiBridge.motionEnabled()) {
                pose.mulPose(new org.joml.Quaternionf().rotationZ(tiltDeg * Mth.DEG_TO_RAD));
            }
            pose.translate(-cx, -cy, 0.0F);

            if (hover > 0.08F) {
                CinemaUiBridge.fillRadialGlow(g, cx, cy, w * 0.78F, h * 0.68F,
                        SRETheme.withAlpha(accent, 0.28F * hover), accent & 0x00FFFFFF, true);
            }
            UiSurface.controlCard(g, x, liftY, w, h, hover, false, enabled, accent, 0.95F);
            // 顶部塔罗双金丝饰线
            g.fillGradient(x + 4, liftY + 2, x + w - 4, liftY + 4,
                    SRETheme.withAlpha(accent, 0.85F), SRETheme.withAlpha(SRETheme.GILT, 0.65F));

            if (index == 3) {
                drawRandomCard(g, x, liftY, w, h, enabled, hover);
                return;
            }
            if (index >= candidates.size()) {
                g.drawCenteredString(font, "-", x + w / 2, liftY + h / 2 - 4, SRETheme.MUTED);
                return;
            }
            if (role == null) {
                Component fallback = concealCandidateDetails ? Component.literal("?")
                        : Component.literal(candidates.get(index));
                drawCenteredWrapped(g, fallback, x + 6, liftY + 34, w - 12,
                        concealCandidateDetails ? SRETheme.MUTED : SRETheme.IVORY);
                return;
            }

            Component faction = getRoleFactionText(role);
            int factionColor = faction.getStyle().getColor() != null ? faction.getStyle().getColor().getValue() : SRETheme.IVORY;
            if (concealCandidateDetails) {
                // 不可见轮选：严禁泄露具体角色旗帜，仅展示旋转黄金星盘纹章与阵营
                CinemaSculptAssets.drawRotated(g, CinemaSculptAssets.Art.MAP_CREST_RANDOM,
                        x + w * 0.5F, liftY + 34.0F, 46.0F, 46.0F,
                        CinemaUiBridge.motionEnabled() ? timeSec * 14.0F + index * 30.0F : 0.0F,
                        SRETheme.withAlpha(factionColor, 0.94F));
                g.drawCenteredString(font, MapUiGraphics.clip(font, faction.getString(), w - 12),
                        x + w / 2, liftY + 64, factionColor);
            } else {
                // 风动 2× 清晰像素专属旗帜悬挂于燕尾丝绒黄铜挂旗
                int flagScale = w >= 92 ? 2 : 1;
                RoleFlagRenderer.drawWavingVelvetPennantFlag(g, RoleFlagRenderer.resolveRoleSprite(role),
                        x + w * 0.5F, liftY + 7.0F, flagScale, accent, 1.0F, false, 0.0F,
                        timeSec, 0.45F + hover * 0.35F, index * 1.4F);
                g.drawCenteredString(font, MapUiGraphics.clip(font, RoleUtils.getRoleName(role).getString(), w - 10),
                        x + w / 2, liftY + h - 40, hover > 0.25F ? SRETheme.GILT : SRETheme.IVORY);
                g.drawCenteredString(font, MapUiGraphics.clip(font, faction.getString(), w - 10),
                        x + w / 2, liftY + h - 28, factionColor);
            }
            Component hint = Component.translatable("gui.sre.role_rotation.click_to_select");
            g.drawCenteredString(font, MapUiGraphics.clip(font, hint.getString(), w - 10),
                    x + w / 2, liftY + h - 14, enabled ? SRETheme.GREEN : SRETheme.MUTED);
        } finally {
            pose.popPose();
        }
    }

    private void drawRandomCard(GuiGraphics g, int x, int y, int w, int h, boolean enabled, float hover) {
        CinemaSculptAssets.draw(g, CinemaSculptAssets.Art.MAP_CREST_RANDOM,
                x + w / 2 - 24, y + 12, 48, 48, SRETheme.withAlpha(SRETheme.GILT, 0.88F + 0.12F * hover));
        g.drawCenteredString(font, Component.translatable("gui.sre.role_rotation.random"),
                x + w / 2, y + h - 38, SRETheme.GILT);
        Component hint = Component.translatable("gui.sre.role_rotation.click_to_random");
        g.drawCenteredString(font, MapUiGraphics.clip(font, hint.getString(), w - 10),
                x + w / 2, y + h - 14, enabled ? SRETheme.GOLD : SRETheme.MUTED);
    }

    private void drawDetail(GuiGraphics g, String selectedPath, List<String> candidates,
                            boolean concealCandidateDetails, boolean showSelectedSeal) {
        int boxY = showSelectedSeal ? cardY : detailY;
        int boxH = showSelectedSeal ? (rightY + panelH - cardY - PAD) : detailH;
        g.fillGradient(detailX, boxY, detailX + detailW, boxY + boxH, 0x99131019, 0xB80A0910);
        g.fill(detailX, boxY, detailX + detailW, boxY + 1, 0x4AD9A441);

        SRERole role = null;
        if (hoveredDetailIndex >= 0 && hoveredDetailIndex < 3 && hoveredDetailIndex < candidates.size()) {
            role = getRoleByPath(candidates.get(hoveredDetailIndex));
        } else if (selectedPath != null) {
            role = getRoleByPath(selectedPath);
        }

        if (role == null) {
            Component text = hoveredDetailIndex == 3
                    ? Component.translatable("gui.sre.role_rotation.random")
                    : Component.translatable("gui.sre.role_rotation.waiting");
            g.drawCenteredString(font, text, detailX + detailW / 2, boxY + boxH / 2 - 4,
                    hoveredDetailIndex == 3 ? SRETheme.GILT : SRETheme.MUTED);
            return;
        }

        if (concealCandidateDetails) {
            Component faction = getRoleFactionText(role);
            int factionColor = faction.getStyle().getColor() != null ? faction.getStyle().getColor().getValue() : SRETheme.IVORY;
            g.drawCenteredString(font, faction, detailX + detailW / 2, boxY + boxH / 2 - 4, factionColor);
            return;
        }

        int roleColor = getRoleDisplayColor(role);
        int textX = detailX + PAD;
        // 宽裕高度时在左侧悬挂 2× 燕尾丝绒职业旗帜
        if (detailW >= 240 && boxH >= 74) {
            RoleFlagRenderer.drawVelvetPennantFlag(g, RoleFlagRenderer.resolveRoleSprite(role),
                    detailX + 36.0F, boxY + Math.min(boxH * 0.5F, 52.0F), 2, roleColor, 1.0F, false, 0.0F);
            textX = detailX + 74;
        }

        int y = boxY + PAD;
        int availW = Math.max(80, detailX + detailW - PAD - textX - (showSelectedSeal ? 58 : 0));
        CinemaUiBridge.drawLeftText(g, RoleUtils.getRoleName(role).getString(), textX, y - 2, 16, availW, roleColor, true);

        Component faction = getRoleFactionText(role);
        int factionCol = faction.getStyle().getColor() != null ? faction.getStyle().getColor().getValue() : SRETheme.IVORY;
        g.drawString(font, faction, detailX + detailW - PAD - font.width(faction), y + 2, factionCol, false);

        int textY = y + 25;
        List<FormattedCharSequence> lines = font.split(RoleUtils.getRoleSimpleDescription(role), availW);
        int visible = Math.max(1, (boxY + boxH - PAD - textY) / DETAIL_LINE_H);
        for (int i = 0; i < visible && i < lines.size(); i++) {
            g.drawString(font, lines.get(i), textX, textY + i * DETAIL_LINE_H, SRETheme.BODY, false);
        }

        if (showSelectedSeal) {
            UiSurface.drawWaxSeal(g, font, detailX + detailW - 38.0F, boxY + boxH - 36.0F, 50.0F,
                    Component.translatable("gui.sre.vote_flow.voted").getString(),
                    UiSurface.SealStyle.GOLD, 1.0F, 1.0F);
        }
    }

    private int detailIndexForSelected(String selectedPath, List<String> candidates) {
        if (selectedPath != null) {
            for (int i = 0; i < Math.min(3, candidates.size()); i++) {
                if (selectedPath.equals(candidates.get(i))) {
                    return i;
                }
            }
        }
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && RoleRotationCache.getRandomChoosers().contains(mc.player.getUUID()) ? 3 : -1;
    }

    private void drawFooter(GuiGraphics g) {
        Component hint = Component.translatable("gui.sre.role_rotation.scroll_hint");
        g.drawCenteredString(font, hint, width / 2, height - 13, SRETheme.MUTED);
    }

    private void drawCenteredWrapped(GuiGraphics g, Component text, int x, int y, int w, int color) {
        List<FormattedCharSequence> lines = font.split(text, w);
        for (int i = 0; i < Math.min(3, lines.size()); i++) {
            g.drawCenteredString(font, lines.get(i), x + w / 2, y + i * font.lineHeight, color);
        }
    }

    private void drawWaitingText(GuiGraphics g) {
        Component waiting = Component.translatable("gui.sre.role_rotation.wait_for_others");
        int centerX = rightX + rightW / 2;
        int centerY = rightY + panelH / 2;
        CinemaSculptAssets.draw(g, CinemaSculptAssets.Art.MAP_CREST_EXPRESS,
                centerX - 36, centerY - 62, 72, 72, SRETheme.withAlpha(SRETheme.GOLD, 0.55F));
        CinemaUiBridge.drawHeadline(g, waiting.getString(), centerX, centerY + 18, 14, rightW - PAD * 2,
                SRETheme.IVORY, false);
    }

    private Component getRoleFactionText(SRERole role) {
        if (role.isVigilanteTeam()) {
            return Component.translatable("display.type.role.vigilante").withStyle(s -> s.withColor(0xFF22BBCC));
        } else if (role.isInnocent()) {
            return Component.translatable("display.type.role.innocent").withStyle(s -> s.withColor(0xFF44BB66));
        } else if (role.canUseKiller()) {
            return Component.translatable("display.type.role.killer").withStyle(s -> s.withColor(0xFFCC2233));
        } else if (role.isNeutralForKiller()) {
            return Component.translatable("display.type.role.neutral_for_killer_2").withStyle(s -> s.withColor(0xFFAA44CC));
        } else if (role.isNeutrals()) {
            return Component.translatable("display.type.role.neutral_special").withStyle(s -> s.withColor(0xFFCCAA22));
        }
        return Component.literal("Unknown").withStyle(ChatFormatting.GRAY);
    }

    private void updateAutoScroll() {
        int anchor = computeAnchorRow();
        if (anchor != lastAutoScrollRow) {
            lastAutoScrollRow = anchor;
            autoScrolling = anchor >= 0;
            if (anchor >= 0) {
                int listH = scrollBarH();
                int rowTop = anchor * PLAYER_ROW_H;
                int rowBottom = rowTop + PLAYER_ROW_H;
                int margin = PLAYER_ROW_H;
                if (rowTop < playerListScroll + margin) {
                    autoScrollTarget = Math.max(0, rowTop - margin);
                } else if (rowBottom > playerListScroll + listH - margin) {
                    autoScrollTarget = Math.min(maxPlayerListScroll, rowBottom + margin - listH);
                } else {
                    autoScrollTarget = playerListScroll;
                }
            }
        }
        if (!autoScrolling) {
            return;
        }
        int diff = autoScrollTarget - playerListScroll;
        if (diff == 0) {
            autoScrolling = false;
            return;
        }
        int step = Math.min(60, Math.max(1, (int) Math.ceil(Math.abs(diff) * 0.25)));
        playerListScroll = Mth.clamp(playerListScroll + Integer.signum(diff) * step, 0, maxPlayerListScroll);
        if (playerListScroll == autoScrollTarget) {
            autoScrolling = false;
        }
    }

    private int computeAnchorRow() {
        if (!RoleRotationCache.isSelecting()) {
            return -1;
        }
        List<Map.Entry<UUID, Integer>> players = getSortedPlayers();
        Set<UUID> roundPlayers = RoleRotationCache.getRoundCandidates().keySet();
        for (int i = 0; i < players.size(); i++) {
            UUID uuid = players.get(i).getKey();
            if (roundPlayers.contains(uuid) && !RoleRotationCache.getSelectedRoles().containsKey(uuid)) {
                return i;
            }
        }
        return -1;
    }

    private void cancelAutoScroll() {
        autoScrolling = false;
        lastAutoScrollRow = computeAnchorRow();
    }

    private boolean handleScrollBarClick(double mouseX, double mouseY) {
        if (maxPlayerListScroll <= 0) {
            return false;
        }
        int barX = scrollBarX();
        int barY = scrollBarY();
        int barH = scrollBarH();
        if (mouseX < barX - 2 || mouseX > barX + UiSurface.SCROLL_WIDTH + 2 || mouseY < barY || mouseY > barY + barH) {
            return false;
        }
        int thumb = thumbHeight();
        int thumbY = thumbTopY();
        if (mouseY >= thumbY && mouseY <= thumbY + thumb) {
            scrolling = true;
            scrollBarClickOffset = mouseY - thumbY;
        } else {
            int trackLen = barH - thumb;
            if (trackLen > 0) {
                double ratio = Mth.clamp((mouseY - barY - thumb / 2.0) / trackLen, 0.0, 1.0);
                playerListScroll = (int) Math.round(ratio * maxPlayerListScroll);
            }
        }
        cancelAutoScroll();
        return true;
    }

    private void playClickSound() {
        if (minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.0F, 0.45F));
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (handleScrollBarClick(mouseX, mouseY)) {
                return true;
            }
            if (hoveredPlayerIndex >= 0) {
                SRERole role = getConcreteRoleAtRow(hoveredPlayerIndex);
                if (role != null) {
                    playClickSound();
                    Minecraft.getInstance().setScreen(new RoleIntroduceScreen(this, role));
                    return true;
                }
            }
            if (hoveredCardIndex >= 0 && canChooseNow()) {
                playClickSound();
                ClientPlayNetworking.send(new RoleRotationSelectC2SPacket(hoveredCardIndex));
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean canChooseNow() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null
                && RoleRotationCache.isSelecting()
                && RoleRotationCache.isMyTurn()
                && !RoleRotationCache.getSelectedRoles().containsKey(mc.player.getUUID());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (inside(mouseX, mouseY, leftX, leftY, leftW, panelH) && maxPlayerListScroll > 0) {
            cancelAutoScroll();
            playerListScroll = Mth.clamp(playerListScroll - (int) Math.signum(scrollY) * PLAYER_ROW_H, 0, maxPlayerListScroll);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (scrolling) {
            int barY = scrollBarY();
            int barH = scrollBarH();
            int thumb = thumbHeight();
            int trackLen = barH - thumb;
            if (trackLen > 0) {
                double pos = Mth.clamp(mouseY - barY - scrollBarClickOffset, 0.0, trackLen);
                playerListScroll = (int) Math.round(pos / trackLen * maxPlayerListScroll);
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (scrolling) {
            scrolling = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256 && minecraft != null) {
            minecraft.setScreen(new WithParentScreenPauseScreen(this, true));
            return true;
        }
        if (NoellesrolesClient.roleIntroClientBind.matches(keyCode, scanCode)) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                String rolePath = RoleRotationCache.getSelectedRoles().get(mc.player.getUUID());
                SRERole role = getRoleByPath(rolePath);
                if (role != null) {
                    mc.setScreen(new RoleIntroduceScreen(this, role));
                }
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    public void updateData() {
        calculateScroll();
    }

    private SRERole getRoleByPath(String path) {
        if (path == null || path.isBlank()) {
            return null;
        }
        ResourceLocation id = ResourceLocation.tryParse(path);
        if (id != null) {
            SRERole role = TMMRoles.ROLES.get(id);
            if (role != null) {
                return role;
            }
        }
        for (var role : TMMRoles.ROLES.entrySet()) {
            if (role.getKey().getPath().equals(path)) {
                return role.getValue();
            }
        }
        return null;
    }

    private static boolean inside(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }
}
