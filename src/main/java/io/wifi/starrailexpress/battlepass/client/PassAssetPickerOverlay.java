package io.wifi.starrailexpress.battlepass.client;

import io.wifi.starrailexpress.battlepass.PassReward;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.content.mail.MailRewardGrantService;
import io.wifi.starrailexpress.content.musicbox.MusicBox;
import io.wifi.starrailexpress.content.musicbox.MusicBoxRegistry;
import io.wifi.starrailexpress.content.sticker.StickerCatalog;
import io.wifi.starrailexpress.content.title.SpecialTitles;
import io.wifi.starrailexpress.content.title.Title;
import io.wifi.starrailexpress.content.title.TitleClientCache;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import io.wifi.starrailexpress.util.ItemSkinManager;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.agmas.noellesroles.cs2.CS2BoxConfig;
import org.agmas.noellesroles.cs2.CS2BoxManager;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * 零代码「点图标上架」可视化资产货架弹层（支持实时搜索、分类筛选、快捷数量与连续点击上架；彻底不含神话碎片）。
 */
@Environment(EnvType.CLIENT)
public final class PassAssetPickerOverlay {
    private static final String[] CATEGORIES = {
            "货币/抽卡", "外观皮肤", "箱子/钥匙", "武器贴纸", "音乐盒", "职业卡", "称号", "自定义指令"
    };
    private static final String[] SHORT_CATEGORIES = {
            "货币", "皮肤", "箱钥", "贴纸", "音乐盒", "职业卡", "称号", "指令"
    };
    private static final String[] SKIN_FILTERS = {
            "all", "revolver", "knife", "hat", "back", "bat", "grenade"
    };
    private static final String[] SKIN_FILTER_LABELS = {
            "全部", "左轮", "小刀", "帽子", "背饰", "球棒", "手雷"
    };
    private static final int[] QUICK_AMOUNTS = {1, 2, 5, 10, 50, 100, 200, 500};

    private final boolean mailExtraMode;
    private boolean open = false;
    private String headerTitle = "从图标货架挑选奖励";
    private int category = 0;
    private int skinFilterIdx = 0;
    private int amount = 1;
    private int scrollRow = 0;
    private String lastAddedHint = "";

    private BattlePassClientCache.AssetCatalog catalog = BattlePassClientCache.AssetCatalog.empty();
    private Consumer<PassReward> onPick;

    private final EditBox searchBox;
    private final EditBox cmdBox;
    private final EditBox cmdNameBox;

    private int x0, y0, w, h;
    private final List<Hit> hits = new ArrayList<>();

    private record Hit(int x, int y, int w, int h, Runnable action) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private record Entry(PassReward template, String title, String subtitle, String searchKey) {
    }

    public PassAssetPickerOverlay(Font font) {
        this(font, false);
    }

    /**
     * @param mailExtraMode 仅邮件发件台传 {@code true}，开放神话碎片/航迹经验/鎏金航迹等邮件专属奖励；
     *                      赛季通行证编辑器固定传 {@code false}，严格禁止神话碎片进入通行证。
     */
    public PassAssetPickerOverlay(Font font, boolean mailExtraMode) {
        this.mailExtraMode = mailExtraMode;
        this.searchBox = new EditBox(font, 0, 0, 160, 16, Component.literal("搜索物品名或ID"));
        this.searchBox.setHint(Component.literal("搜索中文名或ID..."));
        this.searchBox.setMaxLength(64);
        this.searchBox.setResponder(s -> scrollRow = 0);

        this.cmdBox = new EditBox(font, 0, 0, 280, 18, Component.literal("服务端指令"));
        this.cmdBox.setHint(Component.literal("如 give {player} minecraft:diamond 1"));
        this.cmdBox.setMaxLength(256);

        this.cmdNameBox = new EditBox(font, 0, 0, 180, 18, Component.literal("展示名称"));
        this.cmdNameBox.setHint(Component.literal("玩家看到的名称（如 特别礼盒）"));
        this.cmdNameBox.setMaxLength(64);
    }

    public boolean isOpen() {
        return open;
    }

    public void open(String title, BattlePassClientCache.AssetCatalog catalog, Consumer<PassReward> onPick) {
        this.headerTitle = title == null ? "从图标货架挑选奖励" : title;
        this.catalog = catalog == null ? BattlePassClientCache.AssetCatalog.empty() : catalog;
        this.onPick = onPick;
        this.open = true;
        this.scrollRow = 0;
        this.lastAddedHint = "";
        this.searchBox.setValue("");
    }

    public void close() {
        this.open = false;
        this.searchBox.setFocused(false);
        this.cmdBox.setFocused(false);
        this.cmdNameBox.setFocused(false);
    }

    public void render(GuiGraphics g, Font font, int screenW, int screenH, int mx, int my, float pt) {
        if (!open) return;
        hits.clear();

        int marginX = screenW >= 500 ? 40 : 12;
        int marginY = screenH >= 300 ? 36 : 12;
        w = Math.min(640, screenW - marginX);
        h = Math.min(370, Math.max(200, screenH - marginY));
        x0 = (screenW - w) / 2;
        y0 = (screenH - h) / 2;

        g.flush();
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 300.0F);
        try {
            g.fill(0, 0, screenW, screenH, 0xCC07060D);
            UiSurface.obsidianPanel(g, x0, y0, w, h, 0xFFF4C95D, 1.0F);
            g.fill(x0 + 1, y0 + 1, x0 + w - 1, y0 + 26, 0xDD1C1626);
            String fullTitle = headerTitle + (w >= 460 ? "  (点击图标即刻添加，可连选多个)" : "");
            g.drawString(font, font.plainSubstrByWidth(fullTitle, w - 74), x0 + 10, y0 + 9, 0xFFF4C95D, false);

            // 关闭按钮
            drawBtn(g, font, x0 + w - 58, y0 + 4, 52, 18, "完成关闭", 0xFF5CE09A, true, mx, my, this::close);

            // 8 个分类页签
            int tabY = y0 + 30;
            int tabGap = 3;
            int tabW = (w - 20 - tabGap * (CATEGORIES.length - 1)) / CATEGORIES.length;
            for (int i = 0; i < CATEGORIES.length; i++) {
                final int idx = i;
                int tx = x0 + 10 + i * (tabW + tabGap);
                boolean active = category == i;
                drawBtn(g, font, tx, tabY, tabW, 18, tabW < 44 ? SHORT_CATEGORIES[i] : CATEGORIES[i], active ? 0xFFF4C95D : SRETheme.BORDER, true, mx, my, () -> {
                    playClick();
                    category = idx;
                    scrollRow = 0;
                    if (idx == 0 && amount < 10) amount = 100;
                    else if (idx != 0) amount = 1;
                });
            }

            // 搜索框 + 皮肤子筛选（自适应宽度防右侧截断/重叠）
            int filterY = y0 + 52;
            int searchW = category == 1 ? Math.min(150, w - 218) : Math.min(260, w - 20);
            searchBox.setX(x0 + 10);
            searchBox.setY(filterY);
            searchBox.setWidth(searchW);
            if (category != 7) {
                searchBox.render(g, mx, my, pt);
            }

            if (category == 1) {
                int sx = x0 + 10 + searchW + 6;
                int availChipW = (x0 + w - 10) - sx;
                int chipGap = 2;
                int sw = Math.min(36, (availChipW - chipGap * (SKIN_FILTERS.length - 1)) / SKIN_FILTERS.length);
                for (int i = 0; i < SKIN_FILTERS.length; i++) {
                    final int idx = i;
                    drawBtn(g, font, sx, filterY, sw, 16, SKIN_FILTER_LABELS[i],
                            skinFilterIdx == i ? 0xFFFF9654 : SRETheme.BORDER, true, mx, my, () -> {
                                playClick();
                                skinFilterIdx = idx;
                                scrollRow = 0;
                            });
                    sx += sw + chipGap;
                }
            }

            int gridY = y0 + 74;
            int gridH = h - 124;

            if (category == 7) {
                renderCommandTab(g, font, x0 + 14, y0 + 58, w - 28, mx, my, pt);
            } else {
                renderIconGrid(g, font, x0 + 10, gridY, w - 20, gridH, mx, my);
            }

            // 底部数量调节条与反馈
            int footY = y0 + h - 44;
            UiSurface.brassRailDivider(g, x0 + 10, footY - 4, w - 20, SRETheme.GOLD, 0.55F);

            if (category != 7) {
                String amtLabel = (w < 390 ? "数量 " : "上架数量: ") + amount;
                g.drawString(font, amtLabel, x0 + 10, footY + 5, 0xFFF4C95D, false);
                int qx = x0 + 10 + font.width(amtLabel) + 8;
                drawBtn(g, font, qx, footY, 18, 17, "-", SRETheme.BORDER, amount > 1, mx, my, () -> {
                    playClick();
                    amount = Math.max(1, amount - 1);
                });
                qx += 21;
                drawBtn(g, font, qx, footY, 18, 17, "+", SRETheme.BORDER, true, mx, my, () -> {
                    playClick();
                    amount++;
                });
                qx += 24;
                int quickStep = Math.min(31, (x0 + w - 10 - qx) / QUICK_AMOUNTS.length);
                for (int q : QUICK_AMOUNTS) {
                    final int val = q;
                    drawBtn(g, font, qx, footY, quickStep - 2, 17, String.valueOf(q),
                            amount == q ? 0xFFF4C95D : SRETheme.BORDER, true, mx, my, () -> {
                                playClick();
                                amount = val;
                            });
                    qx += quickStep;
                }
            }

            String tip = lastAddedHint.isEmpty()
                    ? (category == 7 ? "填写名称和指令后，点击确认添加。" : "点击图标添加奖励，滚轮翻页。")
                    : lastAddedHint;
            g.drawString(font, font.plainSubstrByWidth(tip, w - 20), x0 + 10, y0 + h - 18,
                    lastAddedHint.isEmpty() ? SRETheme.MUTED : 0xFF7AF0AD, false);
        } finally {
            g.pose().popPose();
        }
    }

    private void renderIconGrid(GuiGraphics g, Font font, int gx, int gy, int gw, int gh, int mx, int my) {
        List<Entry> items = buildEntries();
        UiSurface.card(g, gx, gy, gw, gh, SRETheme.OBSIDIAN_DEEP, SRETheme.BORDER, UiSurface.RADIUS_ROW);

        if (items.isEmpty()) {
            g.drawCenteredString(font, "没有找到匹配的物品（可清空搜索词重试）", gx + gw / 2, gy + gh / 2 - 4, SRETheme.MUTED);
            return;
        }

        int cellW = 86;
        int cellH = 56;
        int gap = 5;
        int cols = Math.max(3, (gw - 12) / (cellW + gap));
        cellW = (gw - 12 - gap * (cols - 1)) / cols;
        int visibleRows = Math.max(1, (gh - 10) / (cellH + gap));
        int totalRows = (items.size() + cols - 1) / cols;
        scrollRow = Math.max(0, Math.min(Math.max(0, totalRows - visibleRows), scrollRow));

        for (int r = 0; r < visibleRows; r++) {
            int rowIdx = scrollRow + r;
            for (int c = 0; c < cols; c++) {
                int idx = rowIdx * cols + c;
                if (idx >= items.size()) break;
                Entry entry = items.get(idx);
                int cx = gx + 6 + c * (cellW + gap);
                int cy = gy + 5 + r * (cellH + gap);
                boolean hov = mx >= cx && mx < cx + cellW && my >= cy && my < cy + cellH;
                int accent = PassRewardIconRenderer.qualityAccent(entry.template);

                UiSurface.controlCard(g, cx, cy, cellW, cellH, hov ? 1.0F : 0.0F, false, true,
                        hov ? 0xFFFFE599 : accent, 1.0F);
                // 顶部品质色条
                g.fill(cx + 2, cy + 2, cx + cellW - 2, cy + 4, accent);

                // 真实物品图标
                PassReward preview = entry.template.copy();
                if (preview.isStackableAmount()) preview.amount = amount;
                PassRewardIconRenderer.drawIcon(g, font, preview, cx + (cellW - 22) / 2, cy + 7, 22, false);

                // 中文主名 + 副标签
                g.drawCenteredString(font, font.plainSubstrByWidth(entry.title, cellW - 8),
                        cx + cellW / 2, cy + 33, hov ? 0xFFFFF4CC : SRETheme.IVORY);
                g.drawCenteredString(font, font.plainSubstrByWidth(entry.subtitle, cellW - 8),
                        cx + cellW / 2, cy + 44, SRETheme.MUTED);

                hits.add(new Hit(cx, cy, cellW, cellH, () -> {
                    PassReward chosen = entry.template.copy();
                    if (chosen.isStackableAmount()) {
                        chosen.amount = Math.max(1, amount);
                    } else if (PassReward.TYPE_COMMAND.equals(chosen.type) && chosen.command != null) {
                        if (chosen.command.startsWith(MailRewardGrantService.MAIL_CMD_SHARD)) {
                            chosen = MailRewardGrantService.mailShard(Math.max(1, amount));
                        } else if (chosen.command.startsWith(MailRewardGrantService.MAIL_CMD_PASS_XP)) {
                            chosen = MailRewardGrantService.mailPassXp(Math.max(1, amount));
                        }
                    }
                    chosen.normalized();
                    if (onPick != null) {
                        onPick.accept(chosen);
                    }
                    playClick();
                    lastAddedHint = "已添加：" + PassRewardIconRenderer.friendlyName(chosen, catalog);
                }));
            }
        }
    }

    private void renderCommandTab(GuiGraphics g, Font font, int x, int y, int cw, int mx, int my, float pt) {
        g.drawString(font, font.plainSubstrByWidth("高级自定义指令奖励（普通皮肤/箱子/卡牌请直接使用前方图标货架）", cw), x, y, SRETheme.MUTED, false);
        g.drawString(font, "玩家展示名称：", x, y + 22, SRETheme.IVORY, false);
        cmdNameBox.setX(x + 88);
        cmdNameBox.setY(y + 18);
        cmdNameBox.setWidth(Math.min(260, cw - 92));
        cmdNameBox.render(g, mx, my, pt);

        g.drawString(font, "服务端指令：", x, y + 48, SRETheme.IVORY, false);
        cmdBox.setX(x + 88);
        cmdBox.setY(y + 44);
        cmdBox.setWidth(Math.max(120, cw - 92));
        cmdBox.render(g, mx, my, pt);

        drawBtn(g, font, x + 88, y + 74, 140, 22, "确认添加此指令奖励", 0xFF5CE09A, true, mx, my, () -> {
            String cmd = cmdBox.getValue().trim();
            if (cmd.isEmpty()) {
                lastAddedHint = "请先填写要执行的服务端指令";
                return;
            }
            PassReward rw = PassReward.command(cmd, cmdNameBox.getValue().trim());
            if (onPick != null) onPick.accept(rw);
            playClick();
            lastAddedHint = "已添加自定义指令奖励：" + rw.label();
        });
    }

    private List<Entry> buildEntries() {
        String q = searchBox.getValue().trim();
        List<Entry> list = new ArrayList<>();
        switch (category) {
            case 0 -> {
                addIfMatch(list, q, PassReward.voucher(1), "曜金券", "高阶独立货币", "曜金券 voucher");
                addIfMatch(list, q, PassReward.coin(1), "场外金币", "票务通用货币", "金币 coin");
                addIfMatch(list, q, PassReward.draw(1), "午夜抽奖次数", "轮盘抽卡机会", "抽奖 draw loot");
                if (mailExtraMode) {
                    addIfMatch(list, q, MailRewardGrantService.mailShard(1), "神话碎片", "邮件特供稀缺", "神话碎片 shard mythic");
                    addIfMatch(list, q, MailRewardGrantService.mailPassXp(100), "子夜航迹经验", "直接提升通行证", "经验 passxp xp 通行证 航迹");
                    addIfMatch(list, q, MailRewardGrantService.mailPassPremium(), "解锁鎏金航迹", "开通当期进阶轨", "鎏金航迹 premium 通行证");
                }
            }
            case 1 -> {
                String filter = SKIN_FILTERS[skinFilterIdx % SKIN_FILTERS.length];
                Map<String, java.util.HashMap<String, ItemSkinManager.Skin>> allSkins = ItemSkinManager.getSkins();
                List<String> types = new ArrayList<>(allSkins.keySet());
                types.sort(Comparator.naturalOrder());
                for (String type : types) {
                    if (!"all".equals(filter) && !type.equalsIgnoreCase(filter)) continue;
                    var skins = allSkins.get(type);
                    if (skins == null) continue;
                    List<String> names = new ArrayList<>(skins.keySet());
                    names.sort(Comparator.naturalOrder());
                    for (String skinName : names) {
                        if ("default".equalsIgnoreCase(skinName)) continue;
                        PassReward r = PassReward.skin(type, skinName);
                        String typeCn = PassReward.skinTypeChinese(type);
                        addIfMatch(list, q, r, skinName, typeCn + "皮肤", type + " " + typeCn + " " + skinName);
                    }
                }
            }
            case 2 -> {
                Set<String> boxIds = new LinkedHashSet<>(catalog.boxes());
                try {
                    for (CS2BoxConfig b : CS2BoxManager.getInstance().getAllBoxes()) {
                        boxIds.add(b.getBoxId());
                    }
                } catch (Exception ignored) {
                }
                for (String bid : boxIds) {
                    String cn = PassRewardIconRenderer.resolveBoxName(bid, catalog);
                    addIfMatch(list, q, PassReward.box(bid, 1), cn, "典藏箱子", bid + " " + cn + " 箱子 box");
                    String keyId = bid + "_key";
                    addIfMatch(list, q, PassReward.key(keyId, 1), cn + "钥匙", "配套钥匙", keyId + " " + cn + " 钥匙 key");
                }
            }
            case 3 -> {
                for (StickerCatalog.Sticker st : StickerCatalog.all()) {
                    String cn = StickerCatalog.displayName(st.id()).getString();
                    addIfMatch(list, q, PassReward.sticker(st.id(), 150), cn, "武器贴纸", st.id() + " " + cn + " 贴纸");
                }
            }
            case 4 -> {
                for (MusicBox mb : MusicBoxRegistry.getAll()) {
                    String cn = mb.displayName().getString();
                    addIfMatch(list, q, PassReward.musicbox(mb.id(), 1), cn, "凯旋音乐盒", mb.id() + " " + cn + " 音乐盒");
                }
            }
            case 5 -> {
                addIfMatch(list, q, PassReward.selfSelectCard(1), "自选职业卡", "任选全场职业", "自选职业卡 selfselect");
                addIfMatch(list, q, PassReward.factionCard(FactionCardType.KILLER, 1), "杀手阵营卡", "提升杀手概率", "杀手卡 killer");
                addIfMatch(list, q, PassReward.factionCard(FactionCardType.CIVILIAN, 1), "平民阵营卡", "指定平民职业", "平民卡 civilian");
                addIfMatch(list, q, PassReward.factionCard(FactionCardType.NEUTRAL, 1), "中立阵营卡", "提升中立概率", "中立卡 neutral");
                addIfMatch(list, q, PassReward.factionCard(FactionCardType.NEUTRAL_FOR_KILLER, 1), "杀手中立卡", "狼侧中立卡", "杀手中立卡 neutral_for_killer");
            }
            case 6 -> {
                Set<String> titleIds = new LinkedHashSet<>(catalog.titles());
                for (var sp : SpecialTitles.all()) titleIds.add(sp.id());
                for (Title t : TitleClientCache.all()) titleIds.add(t.id());
                for (String tid : titleIds) {
                    String cn = PassRewardIconRenderer.resolveTitleShort(tid, catalog);
                    addIfMatch(list, q, PassReward.title(tid, 200), cn, "玩家称号", tid + " " + cn + " 称号");
                }
            }
            default -> {
            }
        }
        return list;
    }

    private static void addIfMatch(List<Entry> out, String q, PassReward rw, String title, String sub, String keys) {
        if (PassRewardIconRenderer.matchesSearch(keys, q)) {
            out.add(new Entry(rw, title, sub, keys));
        }
    }

    public boolean mouseClicked(double mx, double my, int button) {
        if (!open) return false;
        if (category != 7 && searchBox.mouseClicked(mx, my, button)) {
            searchBox.setFocused(true);
            return true;
        }
        if (category == 7) {
            if (cmdNameBox.mouseClicked(mx, my, button)) {
                cmdNameBox.setFocused(true);
                cmdBox.setFocused(false);
                return true;
            }
            if (cmdBox.mouseClicked(mx, my, button)) {
                cmdBox.setFocused(true);
                cmdNameBox.setFocused(false);
                return true;
            }
        }
        searchBox.setFocused(false);
        cmdBox.setFocused(false);
        cmdNameBox.setFocused(false);

        if (button == 0) {
            for (int i = hits.size() - 1; i >= 0; i--) {
                if (hits.get(i).contains(mx, my)) {
                    hits.get(i).action().run();
                    return true;
                }
            }
        }
        // 点击弹层外部空白区域关闭
        if (mx < x0 || mx > x0 + w || my < y0 || my > y0 + h) {
            close();
            return true;
        }
        return true;
    }

    public boolean mouseScrolled(double mx, double my, double scrollY) {
        if (!open) return false;
        int dir = scrollY > 0 ? -1 : (scrollY < 0 ? 1 : 0);
        if (dir != 0) {
            scrollRow = Math.max(0, scrollRow + dir);
        }
        return true;
    }

    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (!open) return false;
        if (keyCode == 256) { // ESC
            close();
            return true;
        }
        if (category != 7 && searchBox.isFocused()) return searchBox.keyPressed(keyCode, scanCode, modifiers);
        if (category == 7 && cmdNameBox.isFocused()) return cmdNameBox.keyPressed(keyCode, scanCode, modifiers);
        if (category == 7 && cmdBox.isFocused()) return cmdBox.keyPressed(keyCode, scanCode, modifiers);
        return true;
    }

    public boolean charTyped(char codePoint, int modifiers) {
        if (!open) return false;
        if (category != 7 && searchBox.isFocused()) return searchBox.charTyped(codePoint, modifiers);
        if (category == 7 && cmdNameBox.isFocused()) return cmdNameBox.charTyped(codePoint, modifiers);
        if (category == 7 && cmdBox.isFocused()) return cmdBox.charTyped(codePoint, modifiers);
        return true;
    }

    private void drawBtn(GuiGraphics g, Font font, int x, int y, int bw, int bh, String text,
                         int accent, boolean enabled, int mx, int my, Runnable action) {
        boolean hov = enabled && mx >= x && mx < x + bw && my >= y && my < y + bh;
        UiSurface.controlCard(g, x, y, bw, bh, hov ? 1.0F : 0.0F, false, enabled, accent, 1.0F);
        g.drawCenteredString(font, font.plainSubstrByWidth(text, bw - 4), x + bw / 2, y + (bh - 8) / 2,
                enabled ? (hov ? 0xFFFFF4CC : SRETheme.IVORY) : SRETheme.MUTED);
        if (enabled) {
            hits.add(new Hit(x, y, bw, bh, action));
        }
    }

    private static void playClick() {
        Minecraft.getInstance().getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.12F, 0.38F));
    }
}
