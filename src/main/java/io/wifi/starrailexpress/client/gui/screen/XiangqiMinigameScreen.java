package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.content.minigame.xiangqi.XiangqiSession;
import io.wifi.starrailexpress.network.packet.XiangqiJoinC2SPacket;
import io.wifi.starrailexpress.network.packet.XiangqiMoveC2SPacket;
import io.wifi.starrailexpress.network.packet.XiangqiStateS2CPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/**
 * 象棋小游戏客户端界面
 * <p>
 * 联机对战：两名玩家通过服务器匹配。先加入者为红方（先行）。
 * 吃掉对方的将/帅即获胜。
 * </p>
 */
public class XiangqiMinigameScreen extends Screen {

    private static final int ROWS = 10;
    private static final int COLS = 9;
    private static final int SPACING = 36;
    private static final int RIVER_H = 24;
    private static final int BOARD_W = (COLS - 1) * SPACING;   // 288
    private static final int BOARD_H = (ROWS - 1) * SPACING + RIVER_H; // 384
    private static final int PIECE_SIZE = 32;
    private static final int BG_COLOR = 0xFFC8A84E;
    private static final int LINE_COLOR = 0xFF000000;
    private static final int RIVER_COLOR = 0xFFB8944A;
    private static final int SELECT_COLOR = 0xAA00FF00;

    private static final ResourceLocation PIECE_TEX =
            ResourceLocation.fromNamespaceAndPath("noellesroles", "textures/gui/xiangqi/qizimoban.png");
    private static final ResourceLocation GHOST_TEX =
            ResourceLocation.fromNamespaceAndPath("noellesroles", "textures/gui/xiangqi/daifangzhi.png");

    // 棋子汉字（索引: pieceType 1-7）
    private static final String[] RED_CHARS = {"", "帅", "仕", "相", "马", "车", "炮", "兵"};
    private static final String[] BLACK_CHARS = {"", "将", "士", "象", "马", "车", "炮", "卒"};

    // 状态
    private enum State { WAITING, PLAYING, ENDED }
    private State state = State.WAITING;

    private final byte[] boardData = new byte[ROWS * COLS];
    private boolean isRed = true;
    private UUID currentTurn = null;
    private UUID localUUID = null;
    private UUID winnerUUID = null;
    private String redName = "", blackName = "";
    private String endMessage = null;

    // 选中棋子（逻辑坐标，未翻转）
    private int selRow = -1, selCol = -1;
    // 鼠标位置（用于待落子预览）
    private double lastMouseX, lastMouseY;

    // 移动动画
    private static final long ANIM_DURATION = 300; // 毫秒
    private int animFromRow = -1, animFromCol = -1;
    private int animToRow = -1, animToCol = -1;
    private long animStartTime = 0;

    private final Runnable onSuccess;

    public XiangqiMinigameScreen(BlockPos pos, Runnable onSuccess) {
        super(Component.translatable("screen.starrailexpress.xiangqi.title"));
        this.onSuccess = onSuccess;
    }

    @Override
    protected void init() {
        super.init();
        if (minecraft != null && minecraft.player != null)
            localUUID = minecraft.player.getUUID();
        ClientPlayNetworking.send(new XiangqiJoinC2SPacket(XiangqiJoinC2SPacket.ACTION_JOIN));
    }

    @Override
    public void onClose() {
        // 仅在界面真正关闭时通知服务端离开（removed() 在打开暂停菜单等临时覆盖时也会触发，会导致误判负）
        ClientPlayNetworking.send(new XiangqiJoinC2SPacket(XiangqiJoinC2SPacket.ACTION_LEAVE));
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() { return false; }

    // ══════════════════════════════════════════════
    // 网络数据接收
    // ══════════════════════════════════════════════

    public void onStateReceived(XiangqiStateS2CPacket packet) {
        byte[] prevBoard = new byte[ROWS * COLS];
        System.arraycopy(boardData, 0, prevBoard, 0, ROWS * COLS);
        System.arraycopy(packet.boardData(), 0, boardData, 0, ROWS * COLS);
        isRed = packet.isRed();
        currentTurn = packet.currentTurn();
        redName = packet.redName();
        blackName = packet.blackName();

        switch (packet.action()) {
            case XiangqiStateS2CPacket.WAITING -> state = State.WAITING;
            case XiangqiStateS2CPacket.GAME_START -> {
                state = State.PLAYING;
                selRow = -1; selCol = -1;
                animFromRow = -1; // 开局无动画
            }
            case XiangqiStateS2CPacket.MOVE -> {
                state = State.PLAYING;
                selRow = -1; selCol = -1;
                detectAndStartAnimation(prevBoard, boardData);
            }
            case XiangqiStateS2CPacket.WIN -> {
                state = State.ENDED;
                winnerUUID = packet.winner();
                endMessage = (winnerUUID != null && winnerUUID.equals(localUUID))
                        ? Component.translatable("screen.starrailexpress.xiangqi.win").getString()
                        : Component.translatable("screen.starrailexpress.xiangqi.lose").getString();
            }
            case XiangqiStateS2CPacket.OPPONENT_LEFT -> {
                state = State.ENDED;
                endMessage = Component.translatable("screen.starrailexpress.xiangqi.opponent_left").getString();
            }
        }
    }

    /** 比较前后棋盘状态，检测走子并触发动画 */
    private void detectAndStartAnimation(byte[] prev, byte[] curr) {
        int fromIdx = -1, toIdx = -1;
        byte movedPiece = 0;
        for (int i = 0; i < ROWS * COLS; i++) {
            if (prev[i] != 0 && curr[i] == 0) {
                fromIdx = i;
            }
            if (prev[i] != curr[i] && curr[i] != 0 && prev[i] != curr[i]) {
                toIdx = i;
                movedPiece = curr[i];
            }
        }
        if (fromIdx >= 0 && toIdx >= 0) {
            animFromRow = fromIdx / COLS; animFromCol = fromIdx % COLS;
            animToRow = toIdx / COLS; animToCol = toIdx % COLS;
            animStartTime = System.currentTimeMillis();
        }
    }

    // ══════════════════════════════════════════════
    // 坐标转换（视角翻转：黑方看到己方棋子在底部）
    // ══════════════════════════════════════════════

    /** 逻辑行 → 屏幕行 */
    private int viewRow(int r) { return isRed ? r : (ROWS - 1 - r); }
    /** 逻辑列 → 屏幕列 */
    private int viewCol(int c) { return isRed ? c : (COLS - 1 - c); }
    /** 屏幕行 → 逻辑行 */
    private int logicRow(int vr) { return isRed ? vr : (ROWS - 1 - vr); }
    /** 屏幕列 → 逻辑列 */
    private int logicCol(int vc) { return isRed ? vc : (COLS - 1 - vc); }

    /** 获取屏幕坐标处的逻辑棋子 */
    private byte getViewPiece(int vr, int vc) {
        return boardData[logicRow(vr) * COLS + logicCol(vc)];
    }

    /** 逻辑行对应的像素 Y（含楚河偏移） */
    private int rowToPixelY(int r) { return r <= 4 ? r * SPACING : r * SPACING + RIVER_H; }
    /** 逻辑列对应的像素 X */
    private int colToPixelX(int c) { return c * SPACING; }

    // ══════════════════════════════════════════════
    // 渲染
    // ══════════════════════════════════════════════

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);

        int cx = this.width / 2, cy = this.height / 2;
        int boardLeft = cx - BOARD_W / 2;
        int boardTop = cy - BOARD_H / 2;

        if (state == State.WAITING) { renderWaiting(g, cx, cy); return; }

        // 棋盘背景
        g.fill(boardLeft - 4, boardTop - 4, boardLeft + BOARD_W + 4, boardTop + BOARD_H + 4, 0xFF8B7040);
        g.fill(boardLeft, boardTop, boardLeft + BOARD_W, boardTop + BOARD_H, BG_COLOR);

        drawGrid(g, boardLeft, boardTop);
        drawPalaceDiagonals(g, boardLeft, boardTop);
        drawRiver(g, boardLeft, boardTop);
        drawPositionMarkers(g, boardLeft, boardTop);
        drawPieces(g, boardLeft, boardTop);
        drawSelection(g, boardLeft, boardTop);
        drawGhostPiece(g, boardLeft, boardTop);
        drawInfoBar(g, cx, boardTop - 28);

        if (state == State.ENDED) drawEndOverlay(g, cx, cy);
    }

    // ── 网格 ──

    private void drawGrid(GuiGraphics g, int bl, int bt) {
        // 10 条横线
        for (int r = 0; r < ROWS; r++) {
            int y = bt + rowToPixelY(r);
            g.fill(bl, y, bl + BOARD_W, y + 1, LINE_COLOR);
        }
        // 9 条竖线（楚河处断开）
        for (int c = 0; c < COLS; c++) {
            int x = bl + colToPixelX(c);
            // 上半部分（行0-4）
            g.fill(x, bt, x + 1, bt + rowToPixelY(4) + 1, LINE_COLOR);
            // 下半部分（行5-9）
            int y5 = bt + rowToPixelY(5);
            g.fill(x, y5, x + 1, bt + rowToPixelY(9) + 1, LINE_COLOR);
        }
        // 边线贯穿楚河
        g.fill(bl, bt, bl + 1, bt + BOARD_H, LINE_COLOR);
        g.fill(bl + BOARD_W - 1, bt, bl + BOARD_W, bt + BOARD_H, LINE_COLOR);
    }

    // ── 九宫斜线 ──

    private void drawPalaceDiagonals(GuiGraphics g, int bl, int bt) {
        drawX(g, bl, bt, 3, 0, 5, 2); // 黑方九宫
        drawX(g, bl, bt, 3, 7, 5, 9); // 红方九宫
    }

    private void drawX(GuiGraphics g, int bl, int bt, int c1, int r1, int c2, int r2) {
        int x1 = bl + colToPixelX(c1), y1 = bt + rowToPixelY(r1);
        int x2 = bl + colToPixelX(c2), y2 = bt + rowToPixelY(r2);
        drawLine(g, x1, y1, x2, y2);
        drawLine(g, bl + colToPixelX(c2), y1, bl + colToPixelX(c1), y2);
    }

    private void drawLine(GuiGraphics g, int x1, int y1, int x2, int y2) {
        int steps = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
        for (int i = 0; i <= steps; i++) {
            int x = x1 + (x2 - x1) * i / steps;
            int y = y1 + (y2 - y1) * i / steps;
            g.fill(x, y, x + 1, y + 1, LINE_COLOR);
        }
    }

    // ── 楚河汉界 ──

    private void drawRiver(GuiGraphics g, int bl, int bt) {
        int riverY = bt + rowToPixelY(4) + 1;
        int riverBottom = bt + rowToPixelY(5);
        g.fill(bl + 1, riverY, bl + BOARD_W - 1, riverBottom, RIVER_COLOR);

        // 楚河汉界（根据视角翻转）
        String left = isRed ? "楚 河" : "汉 界";
        String right = isRed ? "汉 界" : "楚 河";
        int textY = riverY + (riverBottom - riverY) / 2 - 4;
        g.drawString(this.font, left, bl + BOARD_W / 4 - 18, textY, 0xFF6B5030);
        g.drawString(this.font, right, bl + BOARD_W * 3 / 4 - 18, textY, 0xFF6B5030);
    }

    // ── 位置标记（十字花） ──

    private void drawPositionMarkers(GuiGraphics g, int bl, int bt) {
        // 炮位: (2,1),(2,7),(7,1),(7,7)
        int[][] cannonPos = {{2,1},{2,7},{7,1},{7,7}};
        for (int[] p : cannonPos) drawCross(g, bl, bt, p[0], p[1]);
        // 兵/卒位
        for (int c = 0; c < 9; c += 2) { drawCross(g, bl, bt, 3, c); drawCross(g, bl, bt, 6, c); }
    }

    private void drawCross(GuiGraphics g, int bl, int bt, int r, int c) {
        int x = bl + colToPixelX(viewCol(c));
        int y = bt + rowToPixelY(viewRow(r));
        int s = 4, gap = 2;
        // 四角小短线（避开边缘）
        if (c > 0) {
            g.fill(x - gap - s, y - gap - 1, x - gap, y - gap, LINE_COLOR);
            g.fill(x - gap - 1, y - gap - s, x - gap, y - gap, LINE_COLOR);
            g.fill(x - gap - s, y + gap, x - gap, y + gap + 1, LINE_COLOR);
            g.fill(x - gap - 1, y + gap, x - gap, y + gap + s, LINE_COLOR);
        }
        if (c < 8) {
            g.fill(x + gap, y - gap - 1, x + gap + s, y - gap, LINE_COLOR);
            g.fill(x + gap, y - gap - s, x + gap + 1, y - gap, LINE_COLOR);
            g.fill(x + gap, y + gap, x + gap + s, y + gap + 1, LINE_COLOR);
            g.fill(x + gap, y + gap, x + gap + 1, y + gap + s, LINE_COLOR);
        }
    }

    // ── 棋子（含平移动画） ──

    private void drawPieces(GuiGraphics g, int bl, int bt) {
        float animProgress = getAnimProgress();
        boolean animActive = animFromRow >= 0 && animProgress < 1.0f;

        for (int vr = 0; vr < ROWS; vr++) {
            for (int vc = 0; vc < COLS; vc++) {
                byte p = getViewPiece(vr, vc);
                if (p == 0) continue;

                int logicR = logicRow(vr), logicC = logicCol(vc);
                float px = bl + colToPixelX(vc) - PIECE_SIZE / 2f;
                float py = bt + rowToPixelY(vr) - PIECE_SIZE / 2f;

                // 平移动画偏移
                if (animActive && logicR == animToRow && logicC == animToCol) {
                    int fromVr = viewRow(animFromRow), fromVc = viewCol(animFromCol);
                    float fromPx = bl + colToPixelX(fromVc) - PIECE_SIZE / 2f;
                    float fromPy = bt + rowToPixelY(fromVr) - PIECE_SIZE / 2f;
                    px = fromPx + (px - fromPx) * animProgress;
                    py = fromPy + (py - fromPy) * animProgress;
                }

                int ipx = Math.round(px), ipy = Math.round(py);

                // 底图
                g.blit(PIECE_TEX, ipx, ipy, 0, 0, PIECE_SIZE, PIECE_SIZE, PIECE_SIZE, PIECE_SIZE);

                // 汉字
                int type = XiangqiSession.getType(p);
                int side = XiangqiSession.getSide(p);
                String ch = (side == 0) ? RED_CHARS[type] : BLACK_CHARS[type];
                int color = (side == 0) ? 0xFFCC0000 : 0xFF111111;
                int shadowColor = (side == 0) ? 0xFF440000 : 0xFF555555;
                int charW = this.font.width(ch);
                int textX = (PIECE_SIZE - charW) / 2 + 1;
                int textY = (PIECE_SIZE - 9) / 2;

                g.drawString(this.font, ch, ipx + textX + 1, ipy + textY + 1, shadowColor, false);
                g.drawString(this.font, ch, ipx + textX, ipy + textY, color, false);
            }
        }
    }

    /** 计算动画进度 [0, 1]，使用 easeOut 缓动 */
    private float getAnimProgress() {
        if (animFromRow < 0) return 1.0f;
        long elapsed = System.currentTimeMillis() - animStartTime;
        float t = Math.min(1.0f, (float) elapsed / ANIM_DURATION);
        // easeOut: 1 - (1-t)^2
        return 1.0f - (1.0f - t) * (1.0f - t);
    }

    // ── 选中高亮 ──

    private void drawSelection(GuiGraphics g, int bl, int bt) {
        if (selRow < 0) return;
        int vc = viewCol(selCol), vr = viewRow(selRow);
        int px = bl + colToPixelX(vc) - PIECE_SIZE / 2;
        int py = bt + rowToPixelY(vr) - PIECE_SIZE / 2;
        g.fill(px - 2, py - 2, px + PIECE_SIZE + 2, py + PIECE_SIZE + 2, SELECT_COLOR);
    }

    // ── 待落子预览 ──

    private void drawGhostPiece(GuiGraphics g, int bl, int bt) {
        if (selRow < 0 || state != State.PLAYING) return;
        if (currentTurn == null || !currentTurn.equals(localUUID)) return;

        // 反算鼠标指向的棋盘交叉点
        float relX = (float) (lastMouseX - bl);
        float relY = (float) (lastMouseY - bt);
        int vc = Math.round(relX / SPACING);
        int vr;
        if (relY <= rowToPixelY(4) + SPACING / 2f) {
            vr = Math.round(relY / SPACING);
        } else {
            vr = Math.round((relY - RIVER_H) / SPACING);
        }
        if (vr < 0 || vr >= ROWS || vc < 0 || vc >= COLS) return;

        int lr = logicRow(vr), lc = logicCol(vc);
        // 不能指向已选棋子本身
        if (lr == selRow && lc == selCol) return;
        // 客户端本地校验走法合法性
        if (!XiangqiSession.isValidMoveClient(boardData, selRow, selCol, lr, lc)) return;

        int px = bl + colToPixelX(vc) - PIECE_SIZE / 2;
        int py = bt + rowToPixelY(vr) - PIECE_SIZE / 2;
        g.blit(GHOST_TEX, px, py, 0, 0, PIECE_SIZE, PIECE_SIZE, PIECE_SIZE, PIECE_SIZE);
    }

    // ── 信息栏 ──

    private void drawInfoBar(GuiGraphics g, int cx, int y) {
        g.fill(cx - BOARD_W / 2, y, cx + BOARD_W / 2, y + 22, 0xEE1A1A2E);
        g.renderOutline(cx - BOARD_W / 2, y, BOARD_W, 22, 0xFF4A4A6A);

        boolean myTurn = currentTurn != null && currentTurn.equals(localUUID);
        String turnText = myTurn
                ? Component.translatable("screen.starrailexpress.xiangqi.your_turn").getString()
                : Component.translatable("screen.starrailexpress.xiangqi.opponent_turn").getString();
        int turnColor = myTurn ? 0x55FF55 : 0xFF8888;
        g.drawString(this.font, turnText, cx - BOARD_W / 2 + 10, y + 7, turnColor);

        String names = redName + " vs " + blackName;
        g.drawString(this.font, names, cx + BOARD_W / 2 - this.font.width(names) - 10, y + 7, 0xBBBBBB);
    }

    // ── 等待 / 结束 ──

    private void renderWaiting(GuiGraphics g, int cx, int cy) {
        g.fill(cx - 120, cy - 40, cx + 120, cy + 40, 0xEE1A1A2E);
        g.renderOutline(cx - 120, cy - 40, 240, 80, 0xFF4A4A6A);
        g.drawCenteredString(this.font,
                Component.translatable("screen.starrailexpress.xiangqi.waiting").getString(),
                cx, cy - 8, 0xFFFFFF);
    }

    private void drawEndOverlay(GuiGraphics g, int cx, int cy) {
        g.fill(cx - 100, cy - 20, cx + 100, cy + 20, 0xCC000000);
        g.drawCenteredString(this.font, endMessage, cx, cy - 4, 0xFFFF4444);
    }

    // ══════════════════════════════════════════════
    // 交互
    // ══════════════════════════════════════════════

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        super.mouseMoved(mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (state != State.PLAYING || button != 0) return super.mouseClicked(mouseX, mouseY, button);
        if (currentTurn == null || !currentTurn.equals(localUUID)) return true; // 不是自己回合

        int cx = this.width / 2, cy = this.height / 2;
        int boardLeft = cx - BOARD_W / 2, boardTop = cy - BOARD_H / 2;
        float relX = (float) (mouseX - boardLeft);
        float relY = (float) (mouseY - boardTop);

        // 反算屏幕坐标
        int vc = Math.round(relX / SPACING);
        // 需要处理楚河偏移
        int vr;
        if (relY <= rowToPixelY(4) + SPACING / 2f) {
            vr = Math.round(relY / SPACING);
        } else {
            vr = Math.round((relY - RIVER_H) / SPACING);
        }
        if (vr < 0 || vr >= ROWS || vc < 0 || vc >= COLS) return true;

        int lr = logicRow(vr), lc = logicCol(vc);
        byte target = boardData[lr * COLS + lc];
        boolean targetIsMine = target != 0 && (XiangqiSession.getSide(target) == 0) == isRed;

        if (selRow >= 0) {
            if (targetIsMine) {
                // 点击己方棋子：切换选中
                selRow = lr; selCol = lc;
            } else {
                // 尝试移动
                ClientPlayNetworking.send(new XiangqiMoveC2SPacket(selRow, selCol, lr, lc));
                selRow = -1; selCol = -1;
            }
        } else if (targetIsMine) {
            selRow = lr; selCol = lc;
        }
        return true;
    }
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        MinigameUI.dim(g, width, height);
    }
}
