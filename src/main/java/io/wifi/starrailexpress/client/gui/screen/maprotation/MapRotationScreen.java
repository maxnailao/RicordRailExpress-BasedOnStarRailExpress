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

package io.wifi.starrailexpress.client.gui.screen.maprotation;

import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.client.gui.screen.MapSpecialRoleLines;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapBackdropRenderer;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics;
import io.wifi.starrailexpress.client.ui.CinemaSculptAssets;
import io.wifi.starrailexpress.client.ui.ProceduralMapStage;
import io.wifi.starrailexpress.client.ui.RoleFlagRenderer;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.network.MapIntroRequestPayload;
import net.exmo.sre.loading.CinemaUiBridge;
import io.wifi.starrailexpress.network.MapDisplayInfo;
import io.wifi.starrailexpress.network.MapIntroSyncPayload;
import io.wifi.starrailexpress.network.MapRotationSyncPayload;
import io.wifi.starrailexpress.network.MapRotationTogglePayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics.accentFromId;
import static io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics.approachFactor;
import static io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics.drawRectBorder;
import static io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics.easeOutCubic;
import static io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics.isInRect;
import static io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics.mix;
import static io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics.withAlpha;

/**
 * 地图轮换界面。与 {@code MapVoteScreen} 共用背景与配色。
 *
 * <p>
 * 玩家侧：只列出当前启用（{@code canSelect}）的地图，右侧是糅合了地图介绍屏数据的详情页。
 * 管理员侧：列出全部地图（停用的置灰并标 OFF），并在分类选项卡左侧多一枚纯色半透明按钮，
 * 用来启用 / 停用当前选中的地图。切换通过 {@link MapRotationTogglePayload} 上行，
 * 服务端校验权限、写盘后广播 {@link MapRotationSyncPayload}。
 */
public class MapRotationScreen extends Screen {

    // ---- 配色（月夜列车 · 曜石黄铜体系，零静态地图底图） ----
    private static final int TEXT = SRETheme.IVORY;
    private static final int TEXT_DIM = SRETheme.MUTED;
    private static final int TEXT_FAINT = 0xFF7B6B54;
    private static final int ACCENT = SRETheme.GOLD;
    private static final int ACCENT_BRIGHT = SRETheme.GILT;
    private static final int GREEN = SRETheme.GREEN;
    private static final int PANEL = SRETheme.SURFACE_TOP;
    private static final int PANEL_DARK = SRETheme.SURFACE_BOTTOM;
    private static final int DIVIDER = SRETheme.ROW_SEPARATOR;
    private static final int SELECT_BORDER = SRETheme.GILT;

    // ---- 布局 ----
    private static final int PAD = 24;
    private static final int TABS_Y = 58;
    private static final int TAB_H = 20;
    private static final int CONTENT_TOP = 88;
    private static final int BOTTOM_BAR = 34;
    private static final int ROW_H = 30;
    private static final int ROW_GAP = 2;
    private static final int ROW_HOVER_EXTRA = 40;
    private static final int DETAIL_PAD = 12;
    private static final int DETAIL_MIN_W = 180;
    private static final int LINE_H = 11;

    private final MapBackdropRenderer backdrop = new MapBackdropRenderer();
    private final ProceduralMapStage mapStage = new ProceduralMapStage();
    private float lastMouseX;
    private float lastMouseY;

    private final List<MapRow> allRows = new ArrayList<>();
    private final List<MapRow> visibleRows = new ArrayList<>();
    private final List<String> tabs = new ArrayList<>();

    private boolean loaded;
    private boolean requested;
    private boolean admin;

    private MapRow selectedRow;
    private MapRow hoveredRow;
    private int activeTab;
    private int hoveredTab = -1;
    private boolean hoveredToggle;

    private float introProgress;
    private float listScroll;
    private float listScrollTarget;
    private float detailScroll;
    private float detailScrollTarget;
    private float toggleHoverAnim;

    // 详情文本缓存：只在选中项 / 面板宽度 / 启用状态变化时重建
    private List<FormattedCharSequence> detailLines = List.of();
    private String detailCacheKey = "";

    private int listX;
    private int listW;
    private int listBottom;
    private int detailX;
    private int detailW;
    private boolean showDetail;
    private int toggleX;
    private int toggleW;

    @org.jetbrains.annotations.Nullable
    private final Screen parent;

    public MapRotationScreen() {
        this(null);
    }

    public MapRotationScreen(@org.jetbrains.annotations.Nullable Screen parent) {
        super(Component.translatable("gui.sre.map_rotation.logo"));
        this.parent = parent;
    }

    // ------------------------------------------------------------------
    // 初始化 / 数据
    // ------------------------------------------------------------------

    @Override
    protected void init() {
        super.init();
        introProgress = 0.0f;
        admin = minecraft != null && minecraft.player != null && minecraft.player.hasPermissions(2);
        backdrop.resize(width, height);
        // resize 会再次调用 init()，只在第一次请求数据
        if (!requested) {
            requested = true;
            ClientPlayNetworking.send(new MapIntroRequestPayload());
        }
    }

    /** 收到地图展示数据（与地图介绍屏共用同一个 S2C 包，内容已是解析好的 DTO）。 */
    public void updateFromPacket(MapIntroSyncPayload payload) {
        if (payload == null || payload.isIgnored()) {
            return; // 不兼容/损坏的包：保持现状
        }
        String previousId = selectedRow == null ? null : selectedRow.id;

        allRows.clear();
        for (MapDisplayInfo info : payload.maps()) {
            // 轮抽只管理「登记在投票配置里」的地图；管理员「显示全部」带回来的其它地图不参与开关
            if (info == null || info.id() == null || info.id().isBlank() || !info.hasVoteConfig()) {
                continue;
            }
            allRows.add(new MapRow(info));
        }
        loaded = true;

        buildTabs();
        applyFilter();
        resetListScroll();
        restoreSelection(previousId);
        invalidateDetail();
    }

    /** 管理员切换后服务端广播的启用状态。 */
    public void applyRotationSync(MapRotationSyncPayload payload) {
        Map<String, Boolean> states = new HashMap<>();
        for (MapRotationSyncPayload.Entry entry : payload.entries()) {
            states.put(entry.id(), entry.enabled());
        }
        for (MapRow row : allRows) {
            Boolean enabled = states.get(row.id);
            if (enabled != null) {
                row.enabled = enabled;
            }
        }
        String previousId = selectedRow == null ? null : selectedRow.id;
        applyFilter();
        restoreSelection(previousId);
        invalidateDetail();
    }

    /** 列表重建后按 id 找回原来选中的行（玩家侧地图被停用时会消失）。 */
    private void restoreSelection(String previousId) {
        selectedRow = null;
        if (previousId != null) {
            for (MapRow row : visibleRows) {
                if (row.id.equals(previousId)) {
                    selectedRow = row;
                    break;
                }
            }
        }
        if (selectedRow == null && !visibleRows.isEmpty()) {
            selectedRow = visibleRows.getFirst();
        }
    }

    private void buildTabs() {
        String previous = tabs.isEmpty() ? "" : tabs.get(Mth.clamp(activeTab, 0, tabs.size() - 1));
        tabs.clear();
        tabs.add("");
        Set<String> modes = new LinkedHashSet<>();
        for (MapRow row : allRows) {
            for (String mode : row.info.gameModes()) {
                if (mode != null && !mode.isBlank()) {
                    modes.add(mode);
                }
            }
        }
        tabs.addAll(modes);
        activeTab = Math.max(0, tabs.indexOf(previous));
    }

    private void applyFilter() {
        visibleRows.clear();
        String mode = tabs.isEmpty() ? "" : tabs.get(Mth.clamp(activeTab, 0, tabs.size() - 1));
        for (MapRow row : allRows) {
            // 玩家只看得到启用中的地图；管理员看得到全部，以便重新启用
            if (!admin && !row.enabled) {
                continue;
            }
            if (mode.isEmpty() || row.supportsMode(mode)) {
                visibleRows.add(row);
            }
        }
        // 不在这里重置滚动：管理员每次切换都会广播 applyRotationSync，
        // 否则所有玩家的列表都会被拽回顶部。滚动位置由 render 里按新内容高度 clamp。
    }

    private void resetListScroll() {
        listScroll = 0.0f;
        listScrollTarget = 0.0f;
    }

    private void invalidateDetail() {
        detailCacheKey = "";
        detailScroll = 0.0f;
        detailScrollTarget = 0.0f;
    }

    private void recalculateLayout() {
        listX = PAD;
        listW = (int) Mth.clamp(width * 0.312f, 144.0f, 312.0f);
        // 极端 GUI 缩放下（如 640x480 @ 4x → 160x120）height - BOTTOM_BAR 会低于 CONTENT_TOP，
        // 直接用会得到反向的 scissor 矩形；宁可让内容压到底部提示上，也不能出现非法矩形
        listBottom = Math.max(CONTENT_TOP + 24, height - BOTTOM_BAR);
        detailX = listX + listW + 16;
        detailW = width - PAD - detailX;
        showDetail = detailW >= DETAIL_MIN_W && listBottom - CONTENT_TOP >= 100;
        if (!showDetail) {
            listW = width - PAD * 2;
            detailW = 0;
        }
    }

    /** 详情面板顶部缩略图的高度，保证正文区至少还剩 40px。 */
    private int heroHeight() {
        int h = listBottom - CONTENT_TOP;
        return Math.min((int) Mth.clamp(h / 3.0f, 60.0f, 110.0f), h - 40);
    }

    // ------------------------------------------------------------------
    // 渲染
    // ------------------------------------------------------------------

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (selectedRow != null) {
            mapStage.setTarget(selectedRow.id, selectedRow.info, false);
        } else {
            mapStage.setTarget(null, null, false);
        }
        mapStage.renderStage(g, width, height, 0.68F, 1.0F);
        g.fill(0, 0, width, height, 0x6E09080E);
        CinemaUiBridge.drawCinemaVignette(g, width, height, 0.62F);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.lastMouseX = mouseX;
        this.lastMouseY = mouseY;
        advanceAnimation();
        recalculateLayout();
        // 地图被停用后列表会变短，把滚动位置收回合法范围
        listScrollTarget = Mth.clamp(listScrollTarget, 0.0f, maxListScroll());

        super.render(g, mouseX, mouseY, partialTick);

        renderHeader(g);
        renderToggleButton(g, mouseX, mouseY);
        renderTabs(g, mouseX, mouseY);
        renderList(g, mouseX, mouseY);
        if (showDetail) {
            renderDetail(g, mouseX, mouseY);
        }
        renderBottomHint(g);
        backdrop.renderOpenTransition(g);
    }

    private void advanceAnimation() {
        float dt = backdrop.advance(selectedRow == null ? null : selectedRow.id);
        introProgress = backdrop.introProgress();
        float nmx = width > 0 ? (lastMouseX / (float) width - 0.5F) * 2.0F : 0.0F;
        float nmy = height > 0 ? (lastMouseY / (float) height - 0.5F) * 2.0F : 0.0F;
        mapStage.update(dt, nmx, nmy, 0.45F);

        listScroll = Mth.lerp(approachFactor(dt, 16.0f), listScroll, listScrollTarget);
        detailScroll = Mth.lerp(approachFactor(dt, 16.0f), detailScroll, detailScrollTarget);
        toggleHoverAnim = MapUiGraphics.approach(toggleHoverAnim, hoveredToggle ? 1.0f : 0.0f, dt, 12.0f);

        for (MapRow row : allRows) {
            row.hoverAnim = MapUiGraphics.approach(row.hoverAnim, row == hoveredRow ? 1.0f : 0.0f, dt, 12.0f);
            row.selectAnim = MapUiGraphics.approach(row.selectAnim, row == selectedRow ? 1.0f : 0.0f, dt, 10.0f);
        }
    }

    private void renderHeader(GuiGraphics g) {
        float reveal = easeOutCubic(Mth.clamp(introProgress * 1.4f, 0.0f, 1.0f));
        int alpha = (int) (reveal * 255.0f);
        int slide = (int) ((1.0f - reveal) * 14.0f);

        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(PAD - slide, 16.0f, 0.0f);
        pose.scale(1.7f, 1.7f, 1.0f);
        g.drawString(font, Component.translatable("gui.sre.map_rotation.logo").withStyle(ChatFormatting.BOLD),
                0, 0, withAlpha(TEXT, alpha), false);
        pose.popPose();

        int logoH = (int) (font.lineHeight * 1.7f);
        g.fill(PAD - 8 - slide, 16, PAD - 5 - slide, 16 + logoH, withAlpha(ACCENT_BRIGHT, alpha));

        Component subtitle = Component.translatable(
                admin ? "gui.sre.map_rotation.subtitle_admin" : "gui.sre.map_rotation.subtitle");
        g.drawString(font, subtitle, PAD - slide, 16 + logoH + 4,
                withAlpha(TEXT_DIM, (int) (alpha * 0.9f)), false);

        Component counter = Component.translatable("gui.sre.map_rotation.enabled_count", enabledCount(),
                allRows.size());
        g.drawString(font, counter, PAD - slide, 16 + logoH + 16, withAlpha(TEXT_FAINT, (int) (alpha * 0.9f)), false);
    }

    /** 分类选项卡左侧的纯色半透明按钮：启用 / 停用当前选中地图。仅管理员可见。 */
    private void renderToggleButton(GuiGraphics g, int mouseX, int mouseY) {
        hoveredToggle = false;
        toggleW = 0;
        if (!admin) {
            return;
        }
        float reveal = easeOutCubic(Mth.clamp((introProgress - 0.12f) * 1.6f, 0.0f, 1.0f));
        int alpha = (int) (reveal * 255.0f);

        boolean actionable = selectedRow != null;
        Component label = Component.translatable(!actionable
                ? "gui.sre.map_rotation.button.none"
                : selectedRow.enabled ? "gui.sre.map_rotation.button.disable" : "gui.sre.map_rotation.button.enable");

        toggleX = PAD;
        toggleW = font.width(label) + 22;
        hoveredToggle = actionable && isInRect(mouseX, mouseY, toggleX, TABS_Y, toggleW, TAB_H);

        int accentColor = !actionable ? SRETheme.BORDER : (selectedRow.enabled ? SRETheme.SIGNAL : GREEN);
        UiSurface.controlCard(g, toggleX, TABS_Y, toggleW, TAB_H, toggleHoverAnim, false, actionable, accentColor, reveal);

        int textColor = actionable ? (hoveredToggle ? SRETheme.GILT : TEXT) : TEXT_FAINT;
        g.drawString(font, label, toggleX + 11, TABS_Y + (TAB_H - font.lineHeight) / 2 + 1,
                withAlpha(textColor, alpha), false);
    }

    private void renderTabs(GuiGraphics g, int mouseX, int mouseY) {
        hoveredTab = -1;
        if (tabs.size() <= 1) {
            return;
        }
        float reveal = easeOutCubic(Mth.clamp((introProgress - 0.12f) * 1.6f, 0.0f, 1.0f));
        int alpha = (int) (reveal * 255.0f);
        int x = PAD + (toggleW > 0 ? toggleW + 8 : 0);
        int limit = width - PAD;

        for (int i = 0; i < tabs.size(); i++) {
            Component label = tabLabel(i);
            int w = font.width(label) + 20;
            if (x + w > limit) {
                break;
            }
            boolean active = i == activeTab;
            boolean hover = isInRect(mouseX, mouseY, x, TABS_Y, w, TAB_H);
            if (hover) {
                hoveredTab = i;
            }

            UiSurface.controlCard(g, x, TABS_Y, w, TAB_H, hover ? 0.85F : 0.0F, active, true, ACCENT, reveal);
            if (active) {
                CinemaUiBridge.drawDiamond(g, x + w / 2, TABS_Y + TAB_H - 2, 2, SRETheme.GILT);
            }
            g.drawString(font, label, x + 10, TABS_Y + (TAB_H - font.lineHeight) / 2 + 1,
                    withAlpha(active ? SRETheme.GILT : (hover ? TEXT : TEXT_DIM), alpha), false);
            x += w + 4;
        }
    }

    private void renderList(GuiGraphics g, int mouseX, int mouseY) {
        hoveredRow = null;
        if (!loaded) {
            g.drawString(font, Component.translatable("gui.sre.map_rotation.loading"),
                    listX, CONTENT_TOP + 8, TEXT_DIM, false);
            return;
        }
        if (visibleRows.isEmpty()) {
            g.drawString(font, Component.translatable("gui.sre.map_rotation.empty"),
                    listX, CONTENT_TOP + 8, TEXT_DIM, false);
            return;
        }

        boolean mouseInList = isInRect(mouseX, mouseY, listX, CONTENT_TOP, listW, listBottom - CONTENT_TOP);
        g.enableScissor(listX, CONTENT_TOP, listX + listW, listBottom);

        int y = CONTENT_TOP - (int) listScroll;
        for (int i = 0; i < visibleRows.size(); i++) {
            MapRow row = visibleRows.get(i);
            int rowH = rowHeight(row);

            // 严格裁剪：行完全出界时按行开 scissor 会得到反向矩形
            if (y + rowH > CONTENT_TOP && y < listBottom) {
                if (mouseInList && isInRect(mouseX, mouseY, listX, y, listW, rowH)) {
                    hoveredRow = row;
                }
                float entrance = easeOutCubic(Mth.clamp((introProgress - 0.16f - i * 0.03f) * 2.4f, 0.0f, 1.0f));
                drawRow(g, row, i, listX, y, listW, rowH, entrance);
            }

            y += rowH + ROW_GAP;
            if (i < visibleRows.size() - 1 && y - ROW_GAP > CONTENT_TOP && y < listBottom) {
                g.fill(listX + 6, y - 1, listX + listW - 6, y, DIVIDER);
            }
        }
        g.disableScissor();

        int contentH = y - ROW_GAP - (CONTENT_TOP - (int) listScroll);
        drawScrollbar(g, listX + listW - 3, CONTENT_TOP, listBottom, contentH, listScroll);
    }

    private void drawRow(GuiGraphics g, MapRow row, int index, int x, int y, int w, int h, float entrance) {
        int alpha = (int) (entrance * 255.0f);
        x -= (int) ((1.0f - entrance) * 18.0f);

        float hov = easeOutCubic(row.hoverAnim);
        float sel = easeOutCubic(row.selectAnim);
        boolean off = !row.enabled;

        ProceduralMapStage.StageTheme rowTheme = ProceduralMapStage.themeFor(row.id, row.info);
        UiSurface.controlCard(g, x, y, w, h, hov, sel > 0.45F, !off, rowTheme.accentColor(), entrance);

        int dim = off ? (int) (alpha * 0.55f) : alpha;
        g.drawString(font, String.format("%02d", index + 1), x + 9, y + 11,
                withAlpha(off ? TEXT_FAINT : mix(TEXT_FAINT, ACCENT_BRIGHT, Math.max(hov, sel)), dim), false);

        if (hov > 0.05f) {
            CinemaSculptAssets.draw(g, rowTheme.kind().crest, x + w - 42, y + h - 34, 30, 30,
                    SRETheme.withAlpha(0xFFFFFFFF, hov * 0.55F * entrance));
        }

        int pillW = 26;
        int nameW = w - 48 - pillW;
        g.drawString(font, MapUiGraphics.clip(font, row.name.getString(), nameW), x + 34, y + 11,
                withAlpha(off ? TEXT_FAINT : mix(TEXT_DIM, TEXT, 0.55f + 0.45f * Math.max(hov, sel)), dim), false);

        // ON / OFF 状态标
        Component pill = Component.translatable(row.enabled
                ? "gui.sre.map_rotation.state.on"
                : "gui.sre.map_rotation.state.off");
        int pillX = x + w - 10 - font.width(pill);
        g.drawString(font, pill, pillX, y + 11, withAlpha(row.enabled ? GREEN : SRETheme.SIGNAL, dim), false);

        if (hov > 0.01f) {
            int descAlpha = (int) (alpha * Mth.clamp((hov - 0.25f) / 0.75f, 0.0f, 1.0f));
            if (descAlpha > 4) {
                g.drawString(font, MapUiGraphics.clip(font, row.subtitle().getString(), w - 80), x + 34, y + 28,
                        withAlpha(TEXT_DIM, descAlpha), false);
            }
        }
    }

    private void renderDetail(GuiGraphics g, int mouseX, int mouseY) {
        int top = CONTENT_TOP;
        int h = listBottom - top;

        UiSurface.obsidianPanel(g, detailX, top, detailW, h, SRETheme.GOLD, 0.94F);

        if (selectedRow == null) {
            g.drawString(font, Component.translatable("gui.sre.map_rotation.detail_placeholder"),
                    detailX + DETAIL_PAD, top + DETAIL_PAD, TEXT_FAINT, false);
            return;
        }

        // 零贴图车站纹章头图 + 地图专属职业 1× 旗帜阵列
        int heroH = heroHeight();
        ProceduralMapStage.StageTheme st = ProceduralMapStage.themeFor(selectedRow.id, selectedRow.info);
        g.fillGradient(detailX + 2, top + 2, detailX + detailW - 2, top + heroH,
                SRETheme.withAlpha(st.skyTop(), 0.90F),
                SRETheme.withAlpha(st.skyHorizon(), 0.72F));
        CinemaUiBridge.fillRadialGlow(g, detailX + detailW * 0.5F, top + heroH * 0.48F,
                detailW * 0.44F, heroH * 0.65F,
                SRETheme.withAlpha(st.glowColor(), 0.22F), SRETheme.withAlpha(st.glowColor(), 0.0F), true);
        int crestSize = Math.min(heroH - 18, 56);
        if (crestSize >= 24) {
            CinemaSculptAssets.draw(g, st.kind().crest,
                    detailX + DETAIL_PAD, top + (heroH - 18 - crestSize) / 2 + 4, crestSize, crestSize, 0xFFFFFFFF);
        }

        List<SRERole> specialRoles = MapSpecialRoleLines.gatherRoles(selectedRow.info);
        if (!specialRoles.isEmpty() && detailW > crestSize + 90) {
            int maxFlags = Math.min(specialRoles.size(), Math.max(1, (detailW - crestSize - 56) / 22));
            int flagX = detailX + detailW - DETAIL_PAD - maxFlags * 22;
            int flagY = top + 10;
            for (int f = 0; f < maxFlags; f++) {
                SRERole role = specialRoles.get(f);
                int rc = role.color() != 0 ? (0xFF000000 | (role.color() & 0x00FFFFFF)) : SRETheme.GOLD;
                RoleFlagRenderer.drawFramedFlag(g, RoleFlagRenderer.resolveRoleSprite(role),
                        flagX + f * 22, flagY, 1, rc, 1.0F, false);
            }
        }
        UiSurface.brassRailDivider(g, detailX + 10, top + heroH, Math.max(16, detailW - 20), st.accentColor(), 0.9F);

        int nameX = detailX + DETAIL_PAD + (crestSize >= 24 ? crestSize + 10 : 0);
        g.drawString(font, MapUiGraphics.clip(font, selectedRow.name.getString(), Math.max(40, detailW - (nameX - detailX) - 44)),
                nameX, top + heroH - 16,
                selectedRow.enabled ? SRETheme.TITLE : TEXT_DIM, true);
        Component pill = Component.translatable(selectedRow.enabled
                ? "gui.sre.map_rotation.state.on"
                : "gui.sre.map_rotation.state.off");
        g.drawString(font, pill, detailX + detailW - DETAIL_PAD - font.width(pill), top + heroH - 16,
                selectedRow.enabled ? GREEN : SRETheme.SIGNAL, false);

        // 正文
        int bodyTop = top + heroH + 6;
        int bodyBottom = top + h - 6;
        int wrapW = detailW - DETAIL_PAD * 2 - 6;
        rebuildDetailIfNeeded(wrapW);

        g.enableScissor(detailX + 1, bodyTop, detailX + detailW - 1, bodyBottom);
        int y = bodyTop - (int) detailScroll;
        for (FormattedCharSequence line : detailLines) {
            if (y + LINE_H > bodyTop - LINE_H && y < bodyBottom) {
                g.drawString(font, line, detailX + DETAIL_PAD, y, TEXT, false);
            }
            y += LINE_H;
        }
        g.disableScissor();

        int contentH = detailLines.size() * LINE_H;
        drawScrollbar(g, detailX + detailW - 4, bodyTop, bodyBottom, contentH, detailScroll);
    }

    private void rebuildDetailIfNeeded(int wrapW) {
        String key = selectedRow.id + "|" + wrapW + "|" + selectedRow.enabled;
        if (key.equals(detailCacheKey)) {
            return;
        }
        detailCacheKey = key;
        detailLines = MapIntroDetail.build(font, wrapW, selectedRow.currentInfo());
        detailScrollTarget = Mth.clamp(detailScrollTarget, 0.0f, maxDetailScroll());
    }

    private void renderBottomHint(GuiGraphics g) {
        Component hint = Component.translatable(admin
                ? "gui.sre.map_rotation.hint_admin"
                : "gui.sre.map_rotation.hint");
        g.drawString(font, hint, PAD, height - 20, withAlpha(TEXT_FAINT, 220), false);
    }

    private void drawScrollbar(GuiGraphics g, int trackX, int top, int bottom, int contentH, float scroll) {
        int viewH = bottom - top;
        if (contentH <= viewH || viewH <= 0) {
            return;
        }
        int thumbH = Math.max(20, viewH * viewH / contentH);
        int maxScroll = contentH - viewH;
        int thumbY = top + (int) ((viewH - thumbH) * (scroll / maxScroll));
        UiSurface.scrollbar(g, trackX - 2, top, viewH, thumbY, thumbH, false);
    }

    // ------------------------------------------------------------------
    // 交互
    // ------------------------------------------------------------------

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (hoveredToggle && selectedRow != null) {
            submitToggle(selectedRow);
            playClick();
            return true;
        }
        if (hoveredTab >= 0 && hoveredTab != activeTab) {
            activeTab = hoveredTab;
            String previousId = selectedRow == null ? null : selectedRow.id;
            applyFilter();
            resetListScroll();
            restoreSelection(previousId);
            invalidateDetail();
            playClick();
            return true;
        }
        if (hoveredRow != null && hoveredRow != selectedRow) {
            selectedRow = hoveredRow;
            invalidateDetail();
            playClick();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
        if (showDetail && isInRect(mouseX, mouseY, detailX, CONTENT_TOP, detailW, listBottom - CONTENT_TOP)) {
            int max = maxDetailScroll();
            if (max <= 0) {
                return false;
            }
            detailScrollTarget = Mth.clamp(detailScrollTarget - (float) deltaY * 22.0f, 0.0f, max);
            return true;
        }
        int max = maxListScroll();
        if (max <= 0) {
            return false;
        }
        listScrollTarget = Mth.clamp(listScrollTarget - (float) deltaY * 28.0f, 0.0f, max);
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        switch (keyCode) {
            case 256 -> { // ESC
                onClose();
                return true;
            }
            case 264 -> { // Down
                moveSelection(1);
                return true;
            }
            case 265 -> { // Up
                moveSelection(-1);
                return true;
            }
            case 257 -> { // Enter：管理员快捷切换
                if (admin && selectedRow != null) {
                    submitToggle(selectedRow);
                    playClick();
                }
                return true;
            }
            default -> {
                return super.keyPressed(keyCode, scanCode, modifiers);
            }
        }
    }

    private void moveSelection(int direction) {
        if (visibleRows.isEmpty()) {
            return;
        }
        int current = selectedRow == null ? -1 : visibleRows.indexOf(selectedRow);
        int target = Mth.clamp(current + direction, 0, visibleRows.size() - 1);
        if (target == current) {
            return;
        }
        selectedRow = visibleRows.get(target);
        invalidateDetail();
        ensureVisible(selectedRow);
        playClick();
    }

    private void ensureVisible(MapRow row) {
        int y = 0;
        for (MapRow candidate : visibleRows) {
            if (candidate == row) {
                break;
            }
            y += rowHeight(candidate) + ROW_GAP;
        }
        int viewH = listBottom - CONTENT_TOP;
        if (y < listScrollTarget) {
            listScrollTarget = y;
        } else if (y + ROW_H + ROW_HOVER_EXTRA > listScrollTarget + viewH) {
            listScrollTarget = y + ROW_H + ROW_HOVER_EXTRA - viewH;
        }
        listScrollTarget = Mth.clamp(listScrollTarget, 0.0f, maxListScroll());
    }

    private void submitToggle(MapRow row) {
        if (!admin || minecraft == null || minecraft.player == null) {
            return;
        }
        // 不做本地乐观更新：等服务端校验权限、写盘后广播回来再改 UI
        ClientPlayNetworking.send(new MapRotationTogglePayload(row.id, !row.enabled));
        io.wifi.starrailexpress.client.gui.lobby.LobbyLiveSyncBus.notifyAction(
                "map_rotation", "地图轮换池已调整",
                io.wifi.starrailexpress.client.ui.SRETheme.BLUE);
    }

    private void playClick() {
        if (minecraft != null && minecraft.player != null) {
            minecraft.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.3f, 1.0f + (float) Math.random() * 0.15f);
        }
    }

    @Override
    public void removed() {
        backdrop.release();
        super.removed();
    }

    @Override
    public void onClose() {
        if (minecraft != null && minecraft.player != null) {
            minecraft.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.2f, 0.8f);
        }
        if (minecraft != null && parent != null) {
            minecraft.setScreen(parent);
            return;
        }
        super.onClose();
    }

    // ------------------------------------------------------------------
    // 计算
    // ------------------------------------------------------------------

    private int rowHeight(MapRow row) {
        return ROW_H + (int) (ROW_HOVER_EXTRA * easeOutCubic(row.hoverAnim));
    }

    private int maxListScroll() {
        int contentH = 0;
        for (MapRow row : visibleRows) {
            contentH += rowHeight(row) + ROW_GAP;
        }
        contentH = Math.max(0, contentH - ROW_GAP);
        return Math.max(0, contentH - (listBottom - CONTENT_TOP));
    }

    private int maxDetailScroll() {
        if (!showDetail) {
            return 0;
        }
        int viewH = (listBottom - 6) - (CONTENT_TOP + heroHeight() + 6);
        return Math.max(0, detailLines.size() * LINE_H - viewH);
    }

    private int enabledCount() {
        int count = 0;
        for (MapRow row : allRows) {
            if (row.enabled) {
                count++;
            }
        }
        return count;
    }

    private Component tabLabel(int index) {
        String mode = tabs.get(index);
        return mode.isEmpty()
                ? Component.translatable("gui.sre.map_rotation.tab_all")
                : MapIntroDetail.gameModeName(mode);
    }

    // ------------------------------------------------------------------

    private static final class MapRow {
        private final String id;
        private final MapDisplayInfo info;
        private final Component name;
        private final int accent;
        private boolean enabled;
        private float hoverAnim;
        private float selectAnim;

        private MapRow(MapDisplayInfo info) {
            this.id = info.id();
            this.info = info;
            this.name = MapIntroDetail.mapDisplayName(info.id(), info);
            this.accent = accentFromId(info.id());
            this.enabled = info.canSelect();
        }

        /**
         * 详情页要用当前的启用状态，而不是包里那份不可变的 canSelect ——
         * 管理员切换后只更新了 {@link #enabled}，否则"可被选择"那一行会一直显示旧值。
         */
        private MapDisplayInfo currentInfo() {
            if (info.canSelect() == enabled) {
                return info;
            }
            return info.withCanSelect(enabled);
        }

        /** 空的 gameModes 表示支持所有模式，与 {@code MapConfig.MapEntry.isSupportedGameMode} 一致。 */
        private boolean supportsMode(String mode) {
            List<String> modes = info.gameModes();
            if (modes == null || modes.isEmpty() || modes.getFirst().isBlank()) {
                return true;
            }
            return modes.contains(mode);
        }

        /** 悬停时展开的副标题：游戏模式 + 人数区间。 */
        private Component subtitle() {
            Component modes = MapIntroDetail.gameModesText(info.gameModes());
            if (info.minCount() > 0 && info.maxCount() > 0) {
                return Component.translatable("gui.sre.map_rotation.row_subtitle", modes,
                        Component.translatable("gui.sre.map_rotation.capacity", info.minCount(),
                                info.maxCount()));
            }
            if (info.maxCount() > 0) {
                return Component.translatable("gui.sre.map_rotation.row_subtitle", modes,
                        Component.translatable("gui.sre.map_rotation.capacity_max", info.maxCount()));
            }
            return modes;
        }
    }
}
