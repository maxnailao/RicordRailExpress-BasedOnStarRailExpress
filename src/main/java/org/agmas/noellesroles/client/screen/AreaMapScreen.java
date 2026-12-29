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

package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import org.agmas.noellesroles.packet.PortalDestinationPacket;
import org.agmas.noellesroles.packet.PortalTrailRequest;
import org.agmas.noellesroles.game.roles.innocence.qiyidazhuan.PortalRoleData;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.TaskBlockOverlayRenderer;
import org.agmas.noellesroles.client.map.AreaMapManager;
import org.agmas.noellesroles.client.map.AreaMapPointCategory;
import java.util.List;

import java.util.Map;

/**
 * 区域地图全屏界面。
 *
 * <p>左侧为地图画布：左键拖动平移、滚轮缩放；3D 模式下右键拖动旋转视角。
 * 右侧面板：2D/3D 视图切换（默认 2D）+ 任务点分类筛选列表。
 * 显示状态（视图模式、勾选分类）存于 {@link AreaMapManager}，与 HUD 小地图共享。
 */
public class AreaMapScreen extends Screen {

    // ui_style 色板
    private static final int BG_TOP = SRETheme.withAlpha(SRETheme.SCREEN_TOP, 0xF0);
    private static final int BG_BOTTOM = SRETheme.withAlpha(SRETheme.SCREEN_BOTTOM, 0xF0);
    private static final int PANEL_TOP = SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0xD8);
    private static final int PANEL_BOTTOM = SRETheme.withAlpha(SRETheme.SURFACE_BOTTOM, 0xD8);
    // 地图使用中性底色，避免透明边缘被棕色面板染脏；右侧仍遵循车票风格。
    private static final int MAP_BACKGROUND = 0xFF141B21;
    private static final int BORDER = SRETheme.BORDER;
    private static final int GOLD = SRETheme.GOLD;
    private static final int TEXT = SRETheme.TEXT;
    private static final int MUTED = SRETheme.MUTED;

    /** 3D 视图的纵向压扁系数（斜二测）。 */
    private static final float ISO_SQUASH = 0.55f;
    private static final float MIN_ZOOM = 0.5f;
    private static final float MAX_ZOOM = 14f;

    private static final int SIDE_W = 132;
    private static final int PAD = 8;

    // 视图状态（本次打开有效；模式与筛选存 AreaMapManager 跨界面保留）
    private float zoom = 3f;
    private double panCX, panCZ; // 视图中心（纹理格坐标）
    private float rotYaw = 0f;   // 3D 旋转角（度）
    private boolean viewInited = false;

    private boolean panning = false;
    private boolean rotating = false;
    private double catScroll = 0;

    // 画布区域
    private int canvasX0, canvasY0, canvasX1, canvasY1;
    // 右侧面板区域
    private int sideX0, sideY0, sideX1, sideY1;
    // 分类列表区域（在右侧面板内）
    private int catListY0, catListY1;
    private void initializeView() {
        if (choosingPortal) {
            panCX = AreaMapManager.getSizeX() / 2.0;
            panCZ = AreaMapManager.getSizeZ() / 2.0;
        } else {
            recenter();
        }
        zoom = fitZoom();
        viewInited = true;
    }

    private final boolean choosingPortal;
    private final boolean rift;
    private double pressX, pressY;
    private boolean dragged;

    public AreaMapScreen() {
        this(false);
    }

    public AreaMapScreen(boolean choosingPortal) {
        this(choosingPortal, false);
    }

    public AreaMapScreen(boolean choosingPortal, boolean rift) {
        super(Component.translatable(rift ? "gui.noellesroles.miejianguo.title"
                : choosingPortal ? "gui.noellesroles.qiyidazhuan.title" : "gui.noellesroles.area_map.title"));
        this.choosingPortal = choosingPortal;
        this.rift = rift;
    }

    private BlockPos portalPoint(double x, double y) {
        if (!viewInited || !AreaMapManager.hasData() || x <= canvasX0 || x >= canvasX1
                || y <= canvasY0 || y >= canvasY1 - 13) return null;
        double[] offset = screenDeltaToCell(x - (canvasX0 + canvasX1) / 2, y - (canvasY0 + canvasY1) / 2);
        // 底图的绘制尺寸会取整，逆变换同样补偿，否则小缩放时边缘可能偏一格。
        int w = AreaMapManager.getSizeX(), h = AreaMapManager.getSizeZ();
        double cx = (panCX + offset[0]) * zoom * w / Math.max(1, Math.round(w * zoom));
        double cz = (panCZ + offset[1]) * zoom * h / Math.max(1, Math.round(h * zoom));
        BlockPos sample = AreaMapManager.sampledPosition(cx, cz);
        if (rift || sample == null) return sample;
        // 大地图一个采样格可覆盖多个方块，按实际点击的方块判断。
        int step = AreaMapManager.getStep();
        BlockPos point = sample.offset(Mth.floor((cx - Math.floor(cx)) * step), 0,
                Mth.floor((cz - Math.floor(cz)) * step));
        var player = Minecraft.getInstance().player;
        if (player == null) return null;
        // 地图可能采到地表上的装饰物，最终支撑方块由服务端精确核对。
        return PortalRoleData.visited(player, point) || PortalRoleData.visited(player, point.below())
                || PortalRoleData.visited(player, point.above()) ? point : null;
    }

    @Override
    protected void init() {
        super.init();
        if (choosingPortal && !rift) ClientPlayNetworking.send(new PortalTrailRequest());
        sideX1 = width - PAD;
        sideX0 = sideX1 - SIDE_W;
        sideY0 = 28;
        sideY1 = height - PAD;
        canvasX0 = PAD;
        canvasY0 = 28;
        canvasX1 = sideX0 - PAD;
        canvasY1 = height - PAD;
        catListY0 = sideY0 + 66;
        catListY1 = sideY1 - 6;
        if (!viewInited && AreaMapManager.hasData()) {
            initializeView();
        }
    }

    private float fitZoom() {
        int nx = Math.max(1, AreaMapManager.getSizeX());
        int nz = Math.max(1, AreaMapManager.getSizeZ());
        float fit = Math.min((canvasX1 - canvasX0 - 20) / (float) nx, (canvasY1 - canvasY0 - 20) / (float) nz);
        return Mth.clamp(fit, MIN_ZOOM, MAX_ZOOM);
    }

    private void recenter() {
        Player player = Minecraft.getInstance().player;
        if (player != null) {
            panCX = AreaMapManager.worldToCellX(player.getX());
            panCZ = AreaMapManager.worldToCellZ(player.getZ());
        } else {
            panCX = AreaMapManager.getSizeX() / 2.0;
            panCZ = AreaMapManager.getSizeZ() / 2.0;
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        UiSurface.backdrop(g, width, height);
        // 画布面板（保留中性深蓝灰底色，避免透明地图边缘染脏）
        g.fill(canvasX0, canvasY0, canvasX1, canvasY1, MAP_BACKGROUND);
        g.renderOutline(canvasX0, canvasY0, canvasX1 - canvasX0, canvasY1 - canvasY0, BORDER);
        g.fill(canvasX0 + 1, canvasY0 + 1, canvasX1 - 1, canvasY0 + 2, SRETheme.withAlpha(SRETheme.BRASS_BRIGHT, 0x33));
        // 右侧曜石黄铜面板
        UiSurface.obsidianPanel(g, sideX0, sideY0, sideX1 - sideX0, sideY1 - sideY0, SRETheme.GOLD, 1.0F);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);

        if (!viewInited && AreaMapManager.hasData()) {
            initializeView();
        }

        // 标题
        g.drawString(font, title.copy().withStyle(ChatFormatting.BOLD), PAD + 2, 12, GOLD);
        renderCanvas(g, mouseX, mouseY);
        renderSidePanel(g, mouseX, mouseY);

        // 底部操作提示
        Component hint = Component.translatable(rift ? "gui.noellesroles.miejianguo.hint"
                : choosingPortal ? "gui.noellesroles.qiyidazhuan.hint"
                : AreaMapManager.mode3d
                ? "gui.noellesroles.area_map.hint3d"
                : "gui.noellesroles.area_map.hint");
        g.enableScissor(canvasX0 + 2, height - PAD - 13, canvasX1 - 2, height - PAD - 1);
        g.drawString(font, hint, canvasX0 + 4, height - PAD - 12, MUTED, false);
        g.disableScissor();
    }

    // ==================== 地图画布 ====================

    private void renderCanvas(GuiGraphics g, int mouseX, int mouseY) {
        if (!AreaMapManager.hasData()) {
            Component text = Component.translatable("gui.noellesroles.area_map.scanning");
            g.drawCenteredString(font, text, (canvasX0 + canvasX1) / 2, (canvasY0 + canvasY1) / 2 - 4, MUTED);
            return;
        }

        int ccx = (canvasX0 + canvasX1) / 2;
        int ccy = (canvasY0 + canvasY1) / 2;
        int texW = AreaMapManager.getSizeX();
        int texH = AreaMapManager.getSizeZ();
        int mapW = Math.max(1, Math.round(texW * zoom));
        int mapH = Math.max(1, Math.round(texH * zoom));
        float layerPx = Math.max(2f, zoom * 0.6f);
        FakeGuiGraphics fake = new FakeGuiGraphics(g);

        g.enableScissor(canvasX0 + 1, canvasY0 + 1, canvasX1 - 1, canvasY1 - 1);

        // 底图（3D 模式下旋转 + 纵向压扁）
        blitMapLayer(g, fake, AreaMapManager.getBaseTexture(), ccx, ccy, mapW, mapH, 0f);
        if (AreaMapManager.mode3d) {
            for (int layer = 0; layer < AreaMapManager.WALL_LAYERS; layer++) {
                blitMapLayer(g, fake, AreaMapManager.getWallTexture(layer),
                        ccx, ccy, mapW, mapH, (layer + 1) * layerPx);
            }
        }

        float lift = AreaMapManager.mode3d ? (AreaMapManager.WALL_LAYERS + 1) * layerPx : 0f;

        if (choosingPortal && !rift) renderTrail(g, ccx, ccy, mapW, mapH);

        // 任务点
        BlockPos hovered = null;
        AreaMapPointCategory hoveredCat = null;
        for (Map.Entry<BlockPos, Integer> entry : NoellesrolesClient.taskBlocks.entrySet()) {
            AreaMapPointCategory cat = AreaMapPointCategory.byTypeId(entry.getValue());
            if (cat == null || !AreaMapManager.visibleCategories.contains(cat)) continue;
            if (drawPoint(g, ccx, ccy, entry.getKey(), cat.color, lift, mouseX, mouseY)) {
                hovered = entry.getKey();
                hoveredCat = cat;
            }
        }
        if (AreaMapManager.visibleCategories.contains(AreaMapPointCategory.DOOR)) {
            for (BlockPos door : TaskBlockOverlayRenderer.RoomDoorPositions) {
                if (drawPoint(g, ccx, ccy, door, AreaMapPointCategory.DOOR.color, lift, mouseX, mouseY)) {
                    hovered = door;
                    hoveredCat = AreaMapPointCategory.DOOR;
                }
            }
        }

        renderPlayerMarker(g, ccx, ccy, lift);
        if (choosingPortal && !panning && !rotating) {
            BlockPos point = portalPoint(mouseX, mouseY);
            if (point != null) {
                int step = rift ? AreaMapManager.getStep() : 1;
                double[] center = cellToScreen(AreaMapManager.worldToCellX(point.getX() + step * 0.5),
                        AreaMapManager.worldToCellZ(point.getZ() + step * 0.5), ccx, ccy, 0);
                int px = (int) Math.round(center[0]), py = (int) Math.round(center[1]);
                g.renderOutline(px - 5, py - 5, 11, 11, 0xFFFF621A);
                g.fill(px - 1, py - 1, px + 2, py + 2, 0xFFFFDE79);
                g.drawString(font, point.getX() + ", " + point.getZ(), px + 8, py - 4, 0xFFFFB64A);
            }
        }

        g.disableScissor();
        // 首遍扫描进度
        if (!AreaMapManager.isFirstPassDone()) {
            Component text = Component.translatable("gui.noellesroles.area_map.scan_progress",
                    (int) (AreaMapManager.scanProgress() * 100));
            g.drawString(font, text, canvasX0 + 4, canvasY0 + 4, MUTED, false);
        }

        // 任务点悬浮提示
        if (hovered != null && isInRect(mouseX, mouseY, canvasX0, canvasY0,
                canvasX1 - canvasX0, canvasY1 - canvasY0)) {
            Component tip = hoveredCat.getName().copy().append(
                    Component.literal(" (" + hovered.getX() + ", " + hovered.getY() + ", " + hovered.getZ() + ")")
                            .withStyle(ChatFormatting.GRAY));
            g.renderTooltip(font, tip, mouseX, mouseY);
        }
    }

    /** 以画布中心为原点绘制一层地图纹理（2D 直绘，3D 加旋转与压扁）。 */
    private void blitMapLayer(GuiGraphics g, FakeGuiGraphics fake, net.minecraft.resources.ResourceLocation tex,
            int ccx, int ccy, int mapW, int mapH, float liftPx) {
        pushMapTransform(g.pose(), ccx, ccy, liftPx);
        fake.innerBlit(tex, 0, mapW, 0, mapH, 0, 0f, 1f, 0f, 1f, 1f, 1f, 1f, 1f);
        g.pose().popPose();
    }

    private void renderTrail(GuiGraphics g, int ccx, int ccy, int mapW, int mapH) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        int step = AreaMapManager.getStep();
        PoseStack pose = g.pose();
        pushMapTransform(pose, ccx, ccy, 0);
        pose.scale((float) mapW / AreaMapManager.getSizeX() / step,
                (float) mapH / AreaMapManager.getSizeZ() / step, 1);
        PortalRoleData.forEachVisited(player, pos -> {
            double cx = AreaMapManager.worldToCellX(pos.getX());
            double cz = AreaMapManager.worldToCellZ(pos.getZ());
            BlockPos surface = AreaMapManager.sampledPosition(cx, cz);
            if (surface == null || Math.abs(surface.getY() - pos.getY()) > 1) return;
            int x = (int) Math.round(cx * step), z = (int) Math.round(cz * step);
            g.fill(x, z, x + 1, z + 1, 0x8832EE70);
        });
        pose.popPose();
    }

    private void pushMapTransform(PoseStack pose, int ccx, int ccy, float liftPx) {
        pose.pushPose();
        pose.translate(ccx, ccy - liftPx, 0);
        if (AreaMapManager.mode3d) {
            pose.scale(1f, ISO_SQUASH, 1f);
            pose.mulPose(Axis.ZP.rotationDegrees(rotYaw));
        }
        pose.translate((float) (-panCX * zoom), (float) (-panCZ * zoom), 0);

    }

    /** 地图格坐标 → 画布屏幕坐标（与 {@link #blitMapLayer} 的变换一致）。 */
    private double[] cellToScreen(double cellX, double cellZ, int ccx, int ccy, float liftPx) {
        double dx = (cellX - panCX) * zoom;
        double dz = (cellZ - panCZ) * zoom;
        if (!AreaMapManager.mode3d) {
            return new double[] { ccx + dx, ccy + dz };
        }
        double rad = Math.toRadians(rotYaw);
        double cos = Math.cos(rad), sin = Math.sin(rad);
        double rx = dx * cos - dz * sin;
        double ry = (dx * sin + dz * cos) * ISO_SQUASH;
        return new double[] { ccx + rx, ccy + ry - liftPx };
    }

    /** 屏幕位移 → 地图格位移（拖动平移用，{@link #cellToScreen} 的逆变换）。 */
    private double[] screenDeltaToCell(double dx, double dy) {
        if (!AreaMapManager.mode3d) {
            return new double[] { dx / zoom, dy / zoom };
        }
        double rad = Math.toRadians(rotYaw);
        double cos = Math.cos(rad), sin = Math.sin(rad);
        double uy = dy / ISO_SQUASH;
        return new double[] { (dx * cos + uy * sin) / zoom, (-dx * sin + uy * cos) / zoom };
    }

    /** 绘制一个任务点，返回鼠标是否悬浮其上。 */
    private boolean drawPoint(GuiGraphics g, int ccx, int ccy, BlockPos pos, int color, float lift,
            int mouseX, int mouseY) {
        double cellX = AreaMapManager.worldToCellX(pos.getX() + 0.5);
        double cellZ = AreaMapManager.worldToCellZ(pos.getZ() + 0.5);
        double[] s = cellToScreen(cellX, cellZ, ccx, ccy, lift);
        int sx = (int) Math.round(s[0]);
        int sy = (int) Math.round(s[1]);
        if (sx < canvasX0 - 4 || sx > canvasX1 + 4 || sy < canvasY0 - 4 || sy > canvasY1 + 4) return false;
        g.fill(sx - 2, sy - 2, sx + 2, sy + 2, 0xAA000000);
        g.fill(sx - 1, sy - 1, sx + 1, sy + 1, color);
        return Math.abs(mouseX - sx) <= 3 && Math.abs(mouseY - sy) <= 3;
    }

    private void renderPlayerMarker(GuiGraphics g, int ccx, int ccy, float lift) {
        Player player = Minecraft.getInstance().player;
        if (player == null) return;
        double cellX = AreaMapManager.worldToCellX(player.getX());
        double cellZ = AreaMapManager.worldToCellZ(player.getZ());
        double[] s = cellToScreen(cellX, cellZ, ccx, ccy, lift);
        int sx = (int) Math.round(s[0]);
        int sy = (int) Math.round(s[1]);
        g.fill(sx - 3, sy - 3, sx + 3, sy + 3, 0xFF000000);
        g.fill(sx - 2, sy - 2, sx + 2, sy + 2, 0xFFFFFFFF);
        // 朝向点：沿玩家朝向偏移约 5px（格偏移 = 5/zoom，经同一变换投到屏幕）
        double yawRad = Math.toRadians(player.getYRot());
        double dirX = -Math.sin(yawRad), dirZ = Math.cos(yawRad);
        double[] tip = cellToScreen(cellX + dirX * 5.0 / zoom, cellZ + dirZ * 5.0 / zoom, ccx, ccy, lift);
        int tx = (int) Math.round(tip[0]);
        int ty = (int) Math.round(tip[1]);
        g.fill(tx - 1, ty - 1, tx + 1, ty + 1, GOLD);
    }

    // ==================== 右侧面板 ====================

    private void renderSidePanel(GuiGraphics g, int mouseX, int mouseY) {
        int x = sideX0 + 6;
        int y = sideY0 + 6;

        // 视图模式
        g.drawString(font, Component.translatable("gui.noellesroles.area_map.mode")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), x, y, GOLD, false);
        y += 12;
        int btnW = (sideX1 - sideX0 - 12 - 4) / 2;
        drawToggleButton(g, x, y, btnW, 16,
                Component.translatable("gui.noellesroles.area_map.mode.2d"),
                !AreaMapManager.mode3d, mouseX, mouseY);
        drawToggleButton(g, x + btnW + 4, y, btnW, 16,
                Component.translatable("gui.noellesroles.area_map.mode.3d"),
                AreaMapManager.mode3d, mouseX, mouseY);
        y += 20;

        // 回到玩家
        drawToggleButton(g, x, y, sideX1 - sideX0 - 12, 14,
                Component.translatable("gui.noellesroles.area_map.recenter"), false, mouseX, mouseY);
        y += 18;

        // 任务点标题 + 全选/清空
        Component pointsTitle = Component.translatable("gui.noellesroles.area_map.points");
        // 为两侧操作永久留位，长英文标题也不跨入全选/清空。
        Component all = Component.translatable("gui.noellesroles.area_map.all");
        Component none = Component.translatable("gui.noellesroles.area_map.none");
        int noneX = sideX1 - 6 - font.width(none);
        int allX = noneX - 6 - font.width(all);
        g.drawString(font, font.plainSubstrByWidth(pointsTitle.getString(), Math.max(1, allX - x - 4)), x, y, GOLD, false);
        boolean hoverAll = isInRect(mouseX, mouseY, allX - 1, y - 1, font.width(all) + 2, 10);
        boolean hoverNone = isInRect(mouseX, mouseY, noneX - 1, y - 1, font.width(none) + 2, 10);
        g.drawString(font, all, allX, y, hoverAll ? GOLD : MUTED, false);
        g.drawString(font, none, noneX, y, hoverNone ? GOLD : MUTED, false);

        // 分类列表（可滚动）
        var cats = List.of(AreaMapPointCategory.values());
        int rowH = 13;
        int listH = catListY1 - catListY0;
        int contentH = cats.size() * rowH;
        double maxScroll = Math.max(0, contentH - listH);
        catScroll = Mth.clamp(catScroll, 0, maxScroll);

        Component hoveredCategory = null;
        g.enableScissor(sideX0 + 1, catListY0, sideX1 - 1, catListY1);
        int rowY = catListY0 - (int) catScroll;
        for (AreaMapPointCategory cat : cats) {
            boolean enabled = AreaMapManager.visibleCategories.contains(cat);
            boolean hover = isInRect(mouseX, mouseY, sideX0 + 1, rowY, sideX1 - sideX0 - 2, rowH)
                    && mouseY >= catListY0 && mouseY < catListY1;
            if (hover) {
                g.fill(sideX0 + 1, rowY, sideX1 - 1, rowY + rowH, 0x22FFFFFF);
                hoveredCategory = cat.getName();
            }
            // 勾选框
            int boxX = x;
            int boxY = rowY + 2;
            g.renderOutline(boxX, boxY, 9, 9, enabled ? GOLD : SRETheme.CARD_BORDER);
            if (enabled) {
                g.fill(boxX + 2, boxY + 2, boxX + 7, boxY + 7, cat.color);
            }
            // 色点 + 名称
            g.fill(x + 13, rowY + 4, x + 18, rowY + 9, cat.color);
            String label = cat.getName().getString();
            int maxLabel = sideX1 - x - 27;
            if (font.width(label) > maxLabel) label = font.plainSubstrByWidth(label, maxLabel-font.width("…")) + "…";
            g.drawString(font, label, x + 24, rowY + 3, enabled ? TEXT : MUTED, false);
            rowY += rowH;
        }
        g.disableScissor();
        if (hoveredCategory != null) g.renderTooltip(font, font.split(hoveredCategory, Math.min(240, width - 16)), mouseX, mouseY);

        // 滚动条
        if (maxScroll > 0) {
            int trackH = listH;
            int thumbH = Math.max(18, (int) (trackH * (listH / (double) contentH)));
            int thumbY = catListY0 + (int) ((trackH - thumbH) * (catScroll / maxScroll));
            UiSurface.scrollbar(g, sideX1 - 6, catListY0, trackH, thumbY, thumbH, false);
        }
    }

    private void drawToggleButton(GuiGraphics g, int x, int y, int w, int h, Component label,
            boolean active, int mouseX, int mouseY) {
        boolean hover = isInRect(mouseX, mouseY, x, y, w, h);
        UiSurface.controlCard(g, x, y, w, h, hover ? 0.9F : 0.0F, active, true, SRETheme.GOLD, 1.0F);
        g.drawCenteredString(font, label, x + w / 2, y + (h - 8) / 2, active ? SRETheme.TITLE : (hover ? TEXT : MUTED));
    }

    // ==================== 交互 ====================

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // 视图模式按钮
        int x = sideX0 + 6;
        int y = sideY0 + 18;
        int btnW = (sideX1 - sideX0 - 12 - 4) / 2;
        if (button == 0 && isInRect((int) mouseX, (int) mouseY, x, y, btnW, 16)) {
            AreaMapManager.mode3d = false;
            playClick();
            return true;
        }
        if (button == 0 && isInRect((int) mouseX, (int) mouseY, x + btnW + 4, y, btnW, 16)) {
            AreaMapManager.mode3d = true;
            playClick();
            return true;
        }
        // 回到玩家
        if (button == 0 && isInRect((int) mouseX, (int) mouseY, x, y + 20, sideX1 - sideX0 - 12, 14)) {
            recenter();
            rotYaw = 0f;
            playClick();
            return true;
        }
        // 全选/清空
        int headY = y + 38;
        Component all = Component.translatable("gui.noellesroles.area_map.all");
        Component none = Component.translatable("gui.noellesroles.area_map.none");
        int noneX = sideX1 - 6 - font.width(none);
        int allX = noneX - 6 - font.width(all);
        if (button == 0 && isInRect((int) mouseX, (int) mouseY, allX - 1, headY - 1, font.width(all) + 2, 10)) {
            AreaMapManager.visibleCategories.addAll(java.util.List.of(AreaMapPointCategory.values()));
            playClick();
            return true;
        }
        if (button == 0 && isInRect((int) mouseX, (int) mouseY, noneX - 1, headY - 1, font.width(none) + 2, 10)) {
            AreaMapManager.visibleCategories.clear();
            playClick();
            return true;
        }
        // 分类勾选
        if (button == 0 && mouseX >= sideX0 + 1 && mouseX <= sideX1 - 1
                && mouseY >= catListY0 && mouseY < catListY1) {
            int idx = (int) ((mouseY - catListY0 + catScroll) / 13);
            var cats = List.of(AreaMapPointCategory.values());
            if (idx >= 0 && idx < cats.size()) {
                AreaMapPointCategory category = cats.get(idx);
                if (!AreaMapManager.visibleCategories.remove(category)) AreaMapManager.visibleCategories.add(category);
                playClick();
                return true;
            }
        }
        // 画布拖动
        if (isInRect((int) mouseX, (int) mouseY, canvasX0, canvasY0, canvasX1 - canvasX0, canvasY1 - canvasY0)) {
            if (button == 0) {
                pressX = mouseX;
                pressY = mouseY;
                dragged = false;
                panning = true;
                return true;
            }
            if (button == 1 && AreaMapManager.mode3d) {
                rotating = true;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (panning && button == 0) {
            if (choosingPortal && !dragged) {
                if (Math.hypot(mouseX - pressX, mouseY - pressY) < 3) return true;
                dragged = true;
                dragX = mouseX - pressX;
                dragY = mouseY - pressY;
            }
            double[] d = screenDeltaToCell(dragX, dragY);
            panCX -= d[0];
            panCZ -= d[1];
            return true;
        }
        if (rotating && button == 1) {
            rotYaw += (float) dragX * 0.5f;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && choosingPortal && panning && !dragged
                && Math.hypot(mouseX - pressX, mouseY - pressY) < 3) {
            panning = false;
            BlockPos point = portalPoint(mouseX, mouseY);
            if (point != null) {
                ClientPlayNetworking.send(new PortalDestinationPacket(point.getX(), point.getZ()));
                playClick();
                onClose();
            }
            return true;
        }
        if (button == 0) panning = false;
        if (button == 1) rotating = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        // 分类列表滚动
        if (mouseX >= sideX0 && mouseX <= sideX1 && mouseY >= catListY0 && mouseY <= catListY1) {
            catScroll -= verticalAmount * 13;
            return true;
        }
        // 画布缩放（2D 下以鼠标位置为锚点）
        if (isInRect((int) mouseX, (int) mouseY, canvasX0, canvasY0, canvasX1 - canvasX0, canvasY1 - canvasY0)) {
            float oldZoom = zoom;
            zoom = Mth.clamp(zoom * (float) Math.pow(1.2, verticalAmount), MIN_ZOOM, MAX_ZOOM);
            if (!AreaMapManager.mode3d && zoom != oldZoom) {
                int ccx = (canvasX0 + canvasX1) / 2;
                int ccy = (canvasY0 + canvasY1) / 2;
                double cellUnderX = panCX + (mouseX - ccx) / oldZoom;
                double cellUnderZ = panCZ + (mouseY - ccy) / oldZoom;
                panCX = cellUnderX - (mouseX - ccx) / zoom;
                panCZ = cellUnderZ - (mouseY - ccy) / zoom;
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ==================== 工具 ====================

    private static boolean isInRect(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static int blendColors(int c1, int c2, float t) {
        int a1 = c1 >>> 24, r1 = (c1 >> 16) & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = c1 & 0xFF;
        int a2 = c2 >>> 24, r2 = (c2 >> 16) & 0xFF, g2 = (c2 >> 8) & 0xFF, b2 = c2 & 0xFF;
        return ((int) (a1 + (a2 - a1) * t) << 24) | ((int) (r1 + (r2 - r1) * t) << 16)
                | ((int) (g1 + (g2 - g1) * t) << 8) | (int) (b1 + (b2 - b1) * t);
    }

    private static void playClick() {
        Minecraft.getInstance().getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.0F));
    }
}
