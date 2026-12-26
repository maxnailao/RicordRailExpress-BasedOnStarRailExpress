package io.wifi.starrailexpress.client.gui.screen.ingame;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import io.wifi.starrailexpress.cca.CS2InventoryComponent;
import io.wifi.starrailexpress.client.data.ClientPlayerDataCache;
import io.wifi.starrailexpress.data.PlayerEconomyManager;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import io.wifi.starrailexpress.util.ItemSkinManager;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.client.data.CS2ClientBoxCache;
import org.agmas.noellesroles.client.screen.CS2ShopScreen;
import org.agmas.noellesroles.client.screen.VintageTrainTicketTheme;
import org.agmas.noellesroles.cs2.CS2BlackMarketManager;
import org.agmas.noellesroles.cs2.CS2SkinInfo;
import org.agmas.noellesroles.cs2.ShopConfig;
import org.agmas.noellesroles.cs2.network.BlackMarketBuyC2SPayload;
import org.agmas.noellesroles.cs2.network.BlackMarketCancelC2SPayload;
import org.agmas.noellesroles.cs2.network.BlackMarketClaimC2SPayload;
import org.agmas.noellesroles.cs2.network.BlackMarketListC2SPayload;
import org.agmas.noellesroles.cs2.network.BlackMarketSyncRequestC2SPayload;
import org.agmas.noellesroles.cs2.network.DailyShopBuyC2SPayload;
import org.agmas.noellesroles.cs2.network.DailyShopSyncRequestC2SPayload;
import org.agmas.noellesroles.cs2.network.MythicShopBuyC2SPayload;
import org.agmas.noellesroles.cs2.network.ShopBuyC2SPayload;
import org.agmas.noellesroles.cs2.network.ShopSellC2SPayload;

import java.lang.reflect.Type;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 复古列车 · 补给商城界面（透明老式火车票风格）。
 * <p>
 * 顶部四个黄铜车票分页：补给商店 / 自由市场 / 每日特惠 / 神话商城。
 * 完整保留原有购买数量、自由市场上架/下架/快速出售/领取收入、每日 00:00 刷新及神话碎片兑换后端协议。
 * </p>
 */
public class ShopScreen extends Screen {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final int COIN_GOLD = 0xFF8A5E14;
    private static final int SHARD_PLUM = 0xFF6B3E80;

    private enum Tab { SHOP, MARKET, DAILY, MYTH }
    private Tab tab = Tab.SHOP;
    private static final String[] TAB_LABELS = {"补给商店", "自由市场", "每日特惠", "神话商城"};

    // 商店分页：类型分类（钥匙 / 箱子 / 皮肤）
    private static final String[] CATEGORY_LABELS = {"钥匙", "箱子", "皮肤"};
    private static final String[] CATEGORY_IDS = {"key", "box", "skin"};
    private int category = 0;

    private final Map<String, Integer> cellBuyCount = new HashMap<>();
    private final Map<String, Long> buyPressTime = new HashMap<>();

    private static final class CellHit {
        final int x, y, w, h, price;
        final String type, id, name;
        int minusX, minusY, minusW, minusH;
        int plusX, plusY, plusW, plusH;
        int buyX, buyY, buyW, buyH;

        CellHit(int x, int y, int w, int h, String type, String id, String name, int price) {
            this.x = x; this.y = y; this.w = w; this.h = h;
            this.type = type; this.id = id; this.name = name; this.price = price;
        }
        boolean contains(int mx, int my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
        boolean inMinus(int mx, int my) { return mx >= minusX && mx < minusX + minusW && my >= minusY && my < minusY + minusH; }
        boolean inPlus(int mx, int my) { return mx >= plusX && mx < plusX + plusW && my >= plusY && my < plusY + plusH; }
        boolean inBuy(int mx, int my) { return mx >= buyX && mx < buyX + buyW && my >= buyY && my < buyY + buyH; }
    }
    private final List<CellHit> shopCells = new ArrayList<>();

    // ── 自由市场状态 ──
    private static final Gson GSON = new Gson();
    private static final int MAX_LISTINGS = CS2BlackMarketManager.MAX_LISTINGS_PER_PLAYER;
    private static final int MARKET_PER_PAGE = 8;
    private static final int MARKET_COLS = 4;

    private boolean listingMode = false;
    private int marketPage = 0;
    private int listPage = 0;
    private int myPendingCoins = 0;
    private int myPendingShards = 0;
    private String listingCurrency = "coin";
    private EditBox priceInputBox;
    private String selListType = "", selListId = "", selListName = "";
    private int pBoxX, pBoxY;
    private final List<MarketRow> marketRows = new ArrayList<>();
    private final List<ListableItem> listableItems = new ArrayList<>();
    private final Set<String> ownListingIds = new HashSet<>();
    private final List<MarketHit> marketHits = new ArrayList<>();

    // ── 快速出售 ──
    private boolean sellMode = false;
    private int sellPage = 0;
    private final List<ListableItem> sellableItems = new ArrayList<>();

    // ── 神话商城（由管理员 GUI 动态上架与定价，登录/修改时全服热同步） ──
    private static final int MYTH_PER_PAGE = 5;
    private static final int MYTH_COLS = 5;
    private int mythPage = 0;
    private final List<org.agmas.noellesroles.cs2.crate.MythicShopEntry> mythEntries = new ArrayList<>();

    // ── 每日商店 ──
    private static final int DAILY_PER_PAGE = 8;
    private static final int DAILY_COLS = 4;
    private int dailyPage = 0;
    private final List<DailyRow> dailyRows = new ArrayList<>();

    private static final FactionCardType[] CARD_ORDER = {
            FactionCardType.KILLER, FactionCardType.CIVILIAN,
            FactionCardType.NEUTRAL, FactionCardType.NEUTRAL_FOR_KILLER };

    private static final class DailyRow {
        final int slot, price, quality;
        final String itemType, name, desc, skinId;
        final boolean purchased;

        DailyRow(int slot, String itemType, int quality, int price, boolean purchased, String name, String desc, String skinId) {
            this.slot = slot; this.itemType = itemType; this.quality = quality;
            this.price = price; this.purchased = purchased; this.name = name;
            this.desc = desc; this.skinId = skinId;
        }
    }

    private static final class MarketRow {
        final String listingId, sellerName, itemType, itemId, displayName, currency;
        final int price;
        boolean own;

        MarketRow(String listingId, String sellerName, String itemType, String itemId, String displayName, int price, String currency) {
            this.listingId = listingId; this.sellerName = sellerName; this.itemType = itemType;
            this.itemId = itemId; this.displayName = displayName; this.price = price;
            this.currency = currency == null ? "coin" : currency;
        }
    }

    private static final class ListableItem {
        final String type, id, name;
        int count;
        final int quality;

        ListableItem(String type, String id, String name, int count, int quality) {
            this.type = type; this.id = id; this.name = name; this.count = count; this.quality = quality;
        }
    }

    private static final class MarketHit {
        final int x, y, w, h;
        final String action;
        final MarketRow row;
        final ListableItem listable;

        MarketHit(int x, int y, int w, int h, String action, MarketRow row, ListableItem listable) {
            this.x = x; this.y = y; this.w = w; this.h = h; this.action = action;
            this.row = row; this.listable = listable;
        }
        boolean contains(int mx, int my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }

    private static final class MarketListingData {
        String listingId, sellerUuid, sellerName, itemType, itemId, currency;
        int price;
    }

    private final Screen parent;
    private int ticketX, ticketY, ticketW, ticketH;
    private int tabY, tabH = 19;
    private int contentX, contentY, contentW, contentBottom;
    private float openAnim = 0.0f;

    public ShopScreen(Screen parent) {
        super(Component.literal("复古列车 · 补给商城"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        openAnim = 0.0f;

        int desiredW = Math.min(Math.round(width * 0.80f), 492);
        int desiredH = Math.min(Math.round(height * 0.80f), 278);
        ticketW = Math.min(width - 34, Math.max(320, desiredW));
        ticketH = Math.min(height - 26, Math.max(204, desiredH));
        if (ticketW > width - 16) ticketW = Math.max(240, width - 16);
        if (ticketH > height - 16) ticketH = Math.max(176, height - 16);
        ticketX = (width - ticketW) / 2;
        ticketY = (height - ticketH) / 2;

        tabY = ticketY + 32;
        contentX = ticketX + 12;
        contentY = tabY + tabH + 4;
        contentW = ticketW - 24;
        contentBottom = ticketY + ticketH - 30;

        // 价格输入框（紧邻底部返回按钮）
        pBoxX = ticketX + 74;
        pBoxY = ticketY + ticketH - 24;
        priceInputBox = new EditBox(font, pBoxX, pBoxY, 72, 16, Component.literal("价格"));
        priceInputBox.setMaxLength(10);
        priceInputBox.setFilter(ShopScreen::isDigitsOnly);
        priceInputBox.setHint(Component.literal("输入价格").withStyle(net.minecraft.ChatFormatting.GRAY));
        priceInputBox.setVisible(false);
        addRenderableWidget(priceInputBox);

        addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                ticketX + 12, ticketY + ticketH - 24, 56, 16, Component.literal("◀ 返回"),
                b -> minecraft.setScreen(parent != null ? parent : new MenuHubScreen()),
                VintageTrainTicketTheme.ButtonStyle.BRASS));

        ClientPlayNetworking.send(new BlackMarketSyncRequestC2SPayload());
        refreshMarketData();
        refreshMythData();
        ClientPlayNetworking.send(new DailyShopSyncRequestC2SPayload());
        refreshDailyData();
    }

    private static boolean isDigitsOnly(String s) {
        if (s == null || s.isEmpty()) return true;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }

    private void syncPriceBoxState(boolean focus) {
        if (priceInputBox == null) return;
        boolean shouldShow = tab == Tab.MARKET && listingMode && !selListType.isEmpty();
        priceInputBox.setVisible(shouldShow);
        if (shouldShow && focus) {
            this.setFocused(priceInputBox);
            priceInputBox.setFocused(true);
        } else if (!shouldShow) {
            priceInputBox.setFocused(false);
            if (this.getFocused() == priceInputBox) {
                this.setFocused(null);
            }
        }
    }

    public void onMarketSync() {
        refreshMarketData();
        if (sellMode) {
            rebuildSellItems();
        }
    }

    public void onDailySync() {
        refreshDailyData();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float timeSec = VintageTrainTicketTheme.timeSeconds();
        openAnim = Math.min(1.0f, openAnim + 0.1f);

        // 1. 轻透世界背景
        VintageTrainTicketTheme.drawBackdrop(g, width, height, timeSec);

        int enterY = Math.round((1.0f - VintageTrainTicketTheme.easeOutCubic(openAnim)) * 8.0f);
        g.pose().pushPose();
        g.pose().translate(0, enterY, 0);

        // 2. 复古列车主票面
        VintageTrainTicketTheme.drawTicketPanel(g, font, ticketX, ticketY, ticketW, ticketH, timeSec, false);

        // 3. 顶部票头（标题 + 币/碎片黄铜铭牌 + 时钟）
        renderTicketHeader(g, timeSec);

        // 4. 四大复古分栏标签
        renderTabBar(g, mouseX, mouseY - enterY, timeSec);

        // 5. 内嵌陈旧纸内容凹槽
        VintageTrainTicketTheme.drawInsetWell(g, contentX, contentY, contentW, Math.max(40, contentBottom - contentY));

        // 6. 分页内容
        int my = mouseY - enterY;
        switch (tab) {
            case SHOP -> renderShopTab(g, mouseX, my, timeSec);
            case MARKET -> renderMarketTab(g, mouseX, my, timeSec);
            case DAILY -> renderDailyTab(g, mouseX, my, timeSec);
            case MYTH -> renderMythTab(g, mouseX, my, timeSec);
        }

        // 7. 底部撕票虚线
        VintageTrainTicketTheme.drawPerforatedDividerHorizontal(g, ticketX + 12, contentBottom + 2, ticketW - 24);
        g.pose().popPose();

        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    }

    private void renderTicketHeader(GuiGraphics g, float timeSec) {
        int hx = ticketX + 16;
        int hy = ticketY + 13;
        float pulse = 0.7f + 0.3f * Mth.sin(timeSec * 3.0f);
        VintageTrainTicketTheme.drawDiamondLamp(g, hx + 4, hy + 5, 3, VintageTrainTicketTheme.LAMP_AMBER, pulse);
        g.drawString(font, "列车补给商城", hx + 12, hy + 1, VintageTrainTicketTheme.INK_DARK, false);

        String timeStr = LocalTime.now().format(TIME_FMT);
        int clockW = font.width(timeStr) + 8;
        int rightEdge = ticketX + ticketW - 14;
        int clockX = rightEdge - clockW;
        g.fill(clockX, hy - 1, clockX + clockW, hy + 11, VintageTrainTicketTheme.PAPER_INNER);
        VintageTrainTicketTheme.drawOutline(g, clockX, hy - 1, clockW, 12, VintageTrainTicketTheme.BRASS_DARK);
        g.drawString(font, timeStr, clockX + 4, hy + 1, VintageTrainTicketTheme.INK_MUTED, false);

        if (minecraft.player != null) {
            int coins = PlayerEconomyManager.getCoinNum(minecraft.player);
            int shards = CS2InventoryComponent.KEY.get(minecraft.player).getMythicShards();
            String shardStr = "碎片 " + shards;
            String coinStr = "币 " + coins;
            int shardW = font.width(shardStr) + 8;
            int coinW = font.width(coinStr) + 8;

            int sx = clockX - shardW - 5;
            g.fill(sx, hy - 1, sx + shardW, hy + 11, VintageTrainTicketTheme.PAPER_INNER);
            VintageTrainTicketTheme.drawOutline(g, sx, hy - 1, shardW, 12, 0x99825396);
            g.drawString(font, shardStr, sx + 4, hy + 1, SHARD_PLUM, false);

            int cx = sx - coinW - 4;
            g.fill(cx, hy - 1, cx + coinW, hy + 11, VintageTrainTicketTheme.PAPER_INNER);
            VintageTrainTicketTheme.drawOutline(g, cx, hy - 1, coinW, 12, VintageTrainTicketTheme.BRASS_MAIN);
            g.drawString(font, coinStr, cx + 4, hy + 1, COIN_GOLD, false);
        }

        VintageTrainTicketTheme.drawPerforatedDividerHorizontal(g, ticketX + 12, tabY - 3, ticketW - 24);
    }

    private void renderTabBar(GuiGraphics g, int mouseX, int mouseY, float timeSec) {
        int gap = 4;
        int each = (contentW - gap * (TAB_LABELS.length - 1)) / TAB_LABELS.length;
        for (int i = 0; i < TAB_LABELS.length; i++) {
            int x = contentX + i * (each + gap);
            int w = (i == TAB_LABELS.length - 1) ? (contentX + contentW - x) : each;
            Tab t = Tab.values()[i];
            boolean sel = t == tab;
            boolean hov = mouseX >= x && mouseX < x + w && mouseY >= tabY && mouseY < tabY + tabH;
            VintageTrainTicketTheme.drawBrassTab(g, font, x, tabY, w, tabH, TAB_LABELS[i], sel, hov, timeSec);
        }
    }

    // ───────────────────────── 补给商店 ─────────────────────────

    private void renderShopTab(GuiGraphics g, int mouseX, int mouseY, float timeSec) {
        shopCells.clear();
        int x = contentX + 6;
        int y = contentY + 5;
        int w = contentW - 12;

        // 类型选择签（钥匙 / 箱子 / 皮肤）
        int catW = 50;
        int catGap = 5;
        int cx = x;
        for (int i = 0; i < CATEGORY_LABELS.length; i++) {
            boolean sel = i == category;
            boolean hov = mouseX >= cx && mouseX < cx + catW && mouseY >= y && mouseY < y + 16;
            VintageTrainTicketTheme.drawBrassTab(g, font, cx, y, catW, 16, CATEGORY_LABELS[i], sel, hov, timeSec);
            cx += catW + catGap;
        }

        String wantType = CATEGORY_IDS[category];
        List<ShopConfig.ShopItem> items = new ArrayList<>();
        for (ShopConfig.ShopItem it : ShopConfig.getInstance().getShopItems()) {
            if (wantType.equals(it.type)) items.add(it);
        }
        int gy = y + 21;
        if (items.isEmpty()) {
            g.drawCenteredString(font, "该分类暂无在售补给", contentX + contentW / 2, gy + 36, VintageTrainTicketTheme.INK_MUTED);
            return;
        }

        int cols = 4;
        int gap = 6;
        int cellW = (w - gap * (cols - 1)) / cols;
        int availH = Math.max(54, contentBottom - 6 - gy);
        int cellH = Math.min(62, Math.max(52, (availH - gap) / 2));

        for (int i = 0; i < items.size(); i++) {
            ShopConfig.ShopItem it = items.get(i);
            int col = i % cols;
            int row = i / cols;
            int ix = x + col * (cellW + gap);
            int iy = gy + row * (cellH + gap);
            if (iy + cellH > contentBottom - 2) break;

            boolean hov = mouseX >= ix && mouseX < ix + cellW && mouseY >= iy && mouseY < iy + cellH;
            VintageTrainTicketTheme.drawTicketCard(g, ix, iy, cellW, cellH,
                    VintageTrainTicketTheme.BRASS_MAIN, true, false, hov, hov ? 0.6f : 0f);

            // 左侧小物品图标
            drawTypedIcon(g, it.type, it.id, ix + 4, iy + 5, 16);

            String label = truncate(it.name, cellW - 26);
            g.drawString(font, label, ix + 23, iy + 5, VintageTrainTicketTheme.INK_DARK, false);
            g.drawString(font, it.price + " 币", ix + 23, iy + 16, COIN_GOLD, false);

            // 底部控制行：- 数量 + [购买]
            int ctrlH = 14;
            int ctrlY = iy + cellH - ctrlH - 4;
            int count = cellBuyCount.getOrDefault(it.id, 1);
            String cs = String.valueOf(count);
            int minusX = ix + 4;
            int numX = minusX + ctrlH + 2;
            int numW = Math.max(font.width(cs), 10);
            int plusX = numX + numW + 2;
            int buyW = Math.max(28, Math.min(34, cellW - (plusX - ix) - ctrlH - 8));
            int buyX = ix + cellW - 4 - buyW;

            drawSmallBrassBtn(g, minusX, ctrlY, ctrlH, ctrlH, "-", false, mouseX, mouseY);
            g.drawString(font, cs, numX + (numW - font.width(cs)) / 2, ctrlY + 3, VintageTrainTicketTheme.INK_DARK, false);
            drawSmallBrassBtn(g, plusX, ctrlY, ctrlH, ctrlH, "+", false, mouseX, mouseY);

            int inset = 0, drop = 0;
            Long pt0 = buyPressTime.get(it.id);
            if (pt0 != null) {
                long el = System.currentTimeMillis() - pt0;
                if (el >= 0 && el < 220) {
                    float wave = (float) Math.sin((el / 220f) * Math.PI);
                    inset = Math.round(2f * wave);
                    drop = Math.round(1.5f * wave);
                } else {
                    buyPressTime.remove(it.id);
                }
            }
            drawActionPill(g, buyX + inset, ctrlY + drop, Math.max(6, buyW - inset * 2), Math.max(6, ctrlH - drop * 2),
                    "购买", VintageTrainTicketTheme.STAMP_GREEN, true, mouseX, mouseY);

            CellHit ch = new CellHit(ix, iy, cellW, cellH, it.type, it.id, it.name, it.price);
            ch.minusX = minusX; ch.minusY = ctrlY; ch.minusW = ctrlH; ch.minusH = ctrlH;
            ch.plusX = plusX; ch.plusY = ctrlY; ch.plusW = ctrlH; ch.plusH = ctrlH;
            ch.buyX = buyX; ch.buyY = ctrlY; ch.buyW = buyW; ch.buyH = ctrlH;
            shopCells.add(ch);
        }
    }

    // ───────────────────────── 自由市场 ─────────────────────────

    private void refreshMarketData() {
        marketRows.clear();
        ownListingIds.clear();
        myPendingCoins = CS2ShopScreen.getMyPendingCoins();
        myPendingShards = CS2ShopScreen.getMyPendingShards();
        String myUuid = minecraft.player != null ? minecraft.player.getUUID().toString() : "";
        try {
            Type lt = new TypeToken<List<MarketListingData>>() {}.getType();
            List<MarketListingData> data = GSON.fromJson(CS2ShopScreen.getMarketDataCache(), lt);
            if (data != null) {
                for (MarketListingData d : data) {
                    MarketRow r = new MarketRow(d.listingId, d.sellerName, d.itemType, d.itemId,
                            listingDisplayName(d.itemType, d.itemId), d.price, d.currency);
                    if (d.sellerUuid != null && d.sellerUuid.equals(myUuid)) {
                        r.own = true;
                        ownListingIds.add(d.listingId);
                    }
                    marketRows.add(r);
                }
            }
        } catch (Exception ignored) {
        }

        listableItems.clear();
        if (minecraft.player != null) {
            CS2InventoryComponent inv = CS2InventoryComponent.KEY.get(minecraft.player);
            for (var e : inv.getBoxes().entrySet())
                if (e.getValue() > 0) listableItems.add(new ListableItem("box", e.getKey(), boxName(e.getKey()), e.getValue(), -1));
            for (var e : inv.getSkins().entrySet())
                if (e.getValue() > 0) listableItems.add(new ListableItem("skin", e.getKey(), CS2SkinInfo.getName(e.getKey()), e.getValue(), skinQuality(e.getKey())));
            for (var e : inv.getMusicBoxes().entrySet())
                if (e.getValue() > 0) listableItems.add(new ListableItem("musicbox", e.getKey(), musicBoxName(e.getKey()), e.getValue(), -1));
            var bp = ClientPlayerDataCache.backpack(minecraft.player.getUUID());
            for (FactionCardType t : CARD_ORDER) {
                int c = bp.cards.getOrDefault(t, 0);
                if (c > 0) listableItems.add(new ListableItem("card", t.questKey, cardName(t), c, -1));
            }
        }
        clampPages();
    }

    private static int skinQuality(String skinId) {
        String[] p = skinId.split("/", 2);
        if (p.length < 2) return -1;
        var inner = ItemSkinManager.getSkins().get(p[0]);
        if (inner == null) return -1;
        var skin = inner.get(p[1]);
        if (skin == null) return -1;
        return ItemSkinManager.qualityFromColor(skin.getColor());
    }

    private void renderMarketTab(GuiGraphics g, int mouseX, int mouseY, float timeSec) {
        marketHits.clear();
        int cx = contentX + 6;
        int cw = contentW - 12;
        int cy = contentY + 5;
        int py = contentBottom - 20;

        if (listingMode) {
            renderListing(g, mouseX, mouseY, cx, cy, cw, py);
            return;
        }
        if (sellMode) {
            renderSell(g, mouseX, mouseY, cx, cy, cw, py);
            return;
        }

        int own = ownListingIds.size();
        boolean atLimit = own >= MAX_LISTINGS;
        drawActionPill(g, cx, cy, 88, 16, "+ 上架 (" + own + "/" + MAX_LISTINGS + ")",
                VintageTrainTicketTheme.STAMP_GREEN, !atLimit, mouseX, mouseY);
        marketHits.add(new MarketHit(cx, cy, 88, 16, "listBtn", null, null));

        drawActionPill(g, cx + 93, cy, 66, 16, "快速出售",
                VintageTrainTicketTheme.BRASS_MAIN, true, mouseX, mouseY);
        marketHits.add(new MarketHit(cx + 93, cy, 66, 16, "sellBtn", null, null));

        if (myPendingCoins > 0 || myPendingShards > 0) {
            StringBuilder sb = new StringBuilder("领取");
            boolean has = false;
            if (myPendingCoins > 0) { sb.append(" ").append(myPendingCoins).append("币"); has = true; }
            if (myPendingShards > 0) { if (has) sb.append("/"); sb.append(myPendingShards).append("碎"); }
            String lbl = sb.toString();
            int w = Math.max(76, font.width(lbl) + 12);
            drawActionPill(g, cx + 164, cy, w, 16, lbl, 0xFFB87A24, true, mouseX, mouseY);
            marketHits.add(new MarketHit(cx + 164, cy, w, 16, "claimBtn", null, null));
        }

        int gy = cy + 21;
        int gap = 5;
        int cellW = (cw - gap * (MARKET_COLS - 1)) / MARKET_COLS;
        int cellH = Math.max(44, (py - 4 - gy - gap) / 2);

        if (marketRows.isEmpty()) {
            g.drawCenteredString(font, "自由市场暂无挂单商品", contentX + contentW / 2, gy + 32, VintageTrainTicketTheme.INK_MUTED);
        } else {
            int start = marketPage * MARKET_PER_PAGE;
            for (int i = 0; i < MARKET_PER_PAGE; i++) {
                int idx = start + i;
                if (idx >= marketRows.size()) break;
                int col = i % MARKET_COLS, row = i / MARKET_COLS;
                int ix = cx + col * (cellW + gap), iy = gy + row * (cellH + gap);
                MarketRow r = marketRows.get(idx);
                boolean hov = mouseX >= ix && mouseX < ix + cellW && mouseY >= iy && mouseY < iy + cellH;
                boolean shardRow = "shard".equals(r.currency);
                VintageTrainTicketTheme.drawTicketCard(g, ix, iy, cellW, cellH,
                        shardRow ? 0xFF825396 : VintageTrainTicketTheme.BRASS_MAIN, true, r.own, hov, hov ? 0.6f : 0f);

                drawTypedIcon(g, r.itemType, r.itemId, ix + 4, iy + 5, 16);
                g.drawString(font, truncate(r.displayName, cellW - 25), ix + 23, iy + 5, VintageTrainTicketTheme.INK_DARK, false);
                g.drawString(font, truncate(r.sellerName, cellW - 25), ix + 23, iy + 16, VintageTrainTicketTheme.INK_MUTED, false);
                g.drawString(font, r.price + (shardRow ? " 碎片" : " 币"), ix + 5, iy + cellH - 13,
                        shardRow ? SHARD_PLUM : COIN_GOLD, false);
                String act = r.own ? "下架" : "购买";
                g.drawString(font, act, ix + cellW - 5 - font.width(act), iy + cellH - 13,
                        r.own ? VintageTrainTicketTheme.STAMP_CRIMSON : VintageTrainTicketTheme.STAMP_GREEN, false);
                marketHits.add(new MarketHit(ix, iy, cellW, cellH, "row", r, null));
            }
        }
        renderPagination(g, mouseX, mouseY, cx, py, cw, marketPage, pageCount(marketRows.size()), "m");
    }

    private void renderListing(GuiGraphics g, int mouseX, int mouseY, int cx, int cy, int cw, int py) {
        g.drawString(font, "选择要上架的藏品 (" + ownListingIds.size() + "/" + MAX_LISTINGS + ")",
                cx, cy + 2, VintageTrainTicketTheme.INK_DARK, false);
        drawActionPill(g, cx + cw - 44, cy, 44, 15, "返回", VintageTrainTicketTheme.STAMP_CRIMSON, true, mouseX, mouseY);
        marketHits.add(new MarketHit(cx + cw - 44, cy, 44, 15, "cancelList", null, null));

        int gy = cy + 19;
        int gap = 5;
        int cellW = (cw - gap * (MARKET_COLS - 1)) / MARKET_COLS;
        int cellH = Math.max(44, (py - 4 - gy - gap) / 2);

        if (listableItems.isEmpty()) {
            g.drawCenteredString(font, "仓库中没有可上架的藏品", contentX + contentW / 2, gy + 32, VintageTrainTicketTheme.INK_MUTED);
        } else {
            int start = listPage * MARKET_PER_PAGE;
            for (int i = 0; i < MARKET_PER_PAGE; i++) {
                int idx = start + i;
                if (idx >= listableItems.size()) break;
                int col = i % MARKET_COLS, row = i / MARKET_COLS;
                int ix = cx + col * (cellW + gap), iy = gy + row * (cellH + gap);
                ListableItem it = listableItems.get(idx);
                boolean sel = it.type.equals(selListType) && it.id.equals(selListId);
                boolean hov = mouseX >= ix && mouseX < ix + cellW && mouseY >= iy && mouseY < iy + cellH;
                int qCol = it.quality >= 0 ? VintageTrainTicketTheme.qualityColor(it.quality) : VintageTrainTicketTheme.BRASS_MAIN;
                VintageTrainTicketTheme.drawTicketCard(g, ix, iy, cellW, cellH, qCol, it.quality > 0, sel, hov, (sel || hov) ? 0.8f : 0f);

                drawTypedIcon(g, it.type, it.id, ix + 4, iy + 6, 16);
                g.drawString(font, truncate(it.name, cellW - 25), ix + 23, iy + 6, VintageTrainTicketTheme.INK_DARK, false);
                String sub = it.quality >= 0 ? VintageTrainTicketTheme.qualityName(it.quality) : ("x" + it.count);
                g.drawString(font, sub, ix + 23, iy + 18, it.quality >= 0 ? qCol : VintageTrainTicketTheme.INK_MUTED, false);
                marketHits.add(new MarketHit(ix, iy, cellW, cellH, "listable", null, it));
            }
        }
        renderPagination(g, mouseX, mouseY, cx, py, cw, listPage, pageCount(listableItems.size()), "l");

        if (!selListType.isEmpty()) {
            int rowY = pBoxY;
            int toggleX = pBoxX + 76;
            int confirmX = toggleX + 48;
            int cancelX = confirmX + 58;
            boolean shard = "shard".equals(listingCurrency);
            drawActionPill(g, toggleX, rowY, 44, 16, shard ? "碎片" : "货币",
                    shard ? 0xFF825396 : VintageTrainTicketTheme.BRASS_MAIN, true, mouseX, mouseY);
            marketHits.add(new MarketHit(toggleX, rowY, 44, 16, "curToggle", null, null));
            drawActionPill(g, confirmX, rowY, 54, 16, "确认上架",
                    VintageTrainTicketTheme.STAMP_GREEN, true, mouseX, mouseY);
            marketHits.add(new MarketHit(confirmX, rowY, 54, 16, "confirm", null, null));
            drawActionPill(g, cancelX, rowY, 40, 16, "取消",
                    VintageTrainTicketTheme.STAMP_CRIMSON, true, mouseX, mouseY);
            marketHits.add(new MarketHit(cancelX, rowY, 40, 16, "cancelList", null, null));
        }
    }

    // ───────────────────────── 快速出售 ─────────────────────────

    private void rebuildSellItems() {
        sellableItems.clear();
        if (minecraft.player == null) return;
        CS2InventoryComponent inv = CS2InventoryComponent.KEY.get(minecraft.player);
        for (var e : inv.getBoxes().entrySet())
            if (e.getValue() > 0) sellableItems.add(new ListableItem("box", e.getKey(), boxName(e.getKey()), e.getValue(), -1));
        for (var e : inv.getSkins().entrySet())
            if (e.getValue() > 0) sellableItems.add(new ListableItem("skin", e.getKey(), CS2SkinInfo.getName(e.getKey()), e.getValue(), skinQuality(e.getKey())));
        for (var e : inv.getMusicBoxes().entrySet())
            if (e.getValue() > 0) sellableItems.add(new ListableItem("musicbox", e.getKey(), musicBoxName(e.getKey()), e.getValue(), -1));
    }

    private static int sellPrice(ListableItem it) {
        var sp = ShopConfig.getInstance().getSellPriceConfig();
        return switch (it.type) {
            case "box" -> sp.boxPrices.getOrDefault(it.id, 10);
            case "musicbox" -> sp.musicBoxSellPrice;
            case "skin" -> it.quality == 5
                    ? CS2InventoryComponent.MYTHIC_SHARD_SELL_AMOUNT
                    : sp.getSkinPriceByQuality(it.quality);
            default -> 0;
        };
    }

    private void renderSell(GuiGraphics g, int mouseX, int mouseY, int cx, int cy, int cw, int py) {
        g.drawString(font, "快速出售 · 点击藏品立即回收", cx, cy + 2, VintageTrainTicketTheme.INK_DARK, false);
        drawActionPill(g, cx + cw - 44, cy, 44, 15, "返回", VintageTrainTicketTheme.STAMP_CRIMSON, true, mouseX, mouseY);
        marketHits.add(new MarketHit(cx + cw - 44, cy, 44, 15, "sellBack", null, null));

        int gy = cy + 19;
        int gap = 5;
        int cellW = (cw - gap * (MARKET_COLS - 1)) / MARKET_COLS;
        int cellH = Math.max(44, (py - 4 - gy - gap) / 2);

        if (sellableItems.isEmpty()) {
            g.drawCenteredString(font, "仓库中没有可回收的藏品", contentX + contentW / 2, gy + 32, VintageTrainTicketTheme.INK_MUTED);
        } else {
            int start = sellPage * MARKET_PER_PAGE;
            for (int i = 0; i < MARKET_PER_PAGE; i++) {
                int idx = start + i;
                if (idx >= sellableItems.size()) break;
                int col = i % MARKET_COLS, row = i / MARKET_COLS;
                int ix = cx + col * (cellW + gap), iy = gy + row * (cellH + gap);
                ListableItem it = sellableItems.get(idx);
                boolean hov = mouseX >= ix && mouseX < ix + cellW && mouseY >= iy && mouseY < iy + cellH;
                int qCol = it.quality >= 0 ? VintageTrainTicketTheme.qualityColor(it.quality) : VintageTrainTicketTheme.BRASS_MAIN;
                VintageTrainTicketTheme.drawTicketCard(g, ix, iy, cellW, cellH, qCol, it.quality > 0, false, hov, hov ? 0.6f : 0f);

                drawTypedIcon(g, it.type, it.id, ix + 4, iy + 5, 16);
                g.drawString(font, truncate(it.name, cellW - 25), ix + 23, iy + 5, VintageTrainTicketTheme.INK_DARK, false);
                g.drawString(font, "x" + it.count, ix + 23, iy + 16, VintageTrainTicketTheme.INK_MUTED, false);

                boolean shard = "skin".equals(it.type) && it.quality == 5;
                g.drawString(font, "卖 " + sellPrice(it) + (shard ? "碎" : "币"), ix + 5, iy + cellH - 13,
                        shard ? SHARD_PLUM : COIN_GOLD, false);
                String act = "回收";
                g.drawString(font, act, ix + cellW - 5 - font.width(act), iy + cellH - 13, VintageTrainTicketTheme.STAMP_GREEN, false);
                marketHits.add(new MarketHit(ix, iy, cellW, cellH, "sellItem", null, it));
            }
        }
        renderPagination(g, mouseX, mouseY, cx, py, cw, sellPage, pageCount(sellableItems.size()), "s");
    }

    // ───────────────────────── 神话商城 ─────────────────────────

    public void onMythicShopSync() {
        refreshMythData();
    }

    private void refreshMythData() {
        mythEntries.clear();
        mythEntries.addAll(org.agmas.noellesroles.client.data.MythicShopClientCache.entries());
        clampPages();
    }

    private void renderMythTab(GuiGraphics g, int mouseX, int mouseY, float timeSec) {
        marketHits.clear();
        int cx = contentX + 6;
        int cw = contentW - 12;
        int cy = contentY + 5;
        int py = contentBottom - 20;

        int shards = minecraft.player != null
                ? CS2InventoryComponent.KEY.get(minecraft.player).getMythicShards() : 0;
        g.drawString(font, "✦ 持有神话碎片: " + shards + "  ·  每开 1 箱获 1 碎片（不含音乐盒/贴纸箱）",
                cx, cy + 2, SHARD_PLUM, false);

        int gy = cy + 16;
        int gap = 5;
        int cellW = (cw - gap * (MYTH_COLS - 1)) / MYTH_COLS;
        int cellH = Math.max(76, py - 4 - gy);

        if (mythEntries.isEmpty()) {
            g.drawCenteredString(font, "神话商店暂未上架商品", contentX + contentW / 2, gy + 32, VintageTrainTicketTheme.INK_MUTED);
        } else {
            int start = mythPage * MYTH_PER_PAGE;
            for (int i = 0; i < MYTH_PER_PAGE; i++) {
                int idx = start + i;
                if (idx >= mythEntries.size()) break;
                var entry = mythEntries.get(idx);
                String skinId = entry.skinId();
                int price = entry.shardPrice();
                int q = skinQuality(skinId);
                int qCol = q >= 0 ? VintageTrainTicketTheme.qualityColor(q) : 0xFFB83E35;
                int ix = cx + i * (cellW + gap), iy = gy;
                boolean hov = mouseX >= ix && mouseX < ix + cellW && mouseY >= iy && mouseY < iy + cellH;
                VintageTrainTicketTheme.drawTicketCard(g, ix, iy, cellW, cellH, qCol, true, false, hov, hov ? 0.7f : 0f);

                g.drawCenteredString(font, truncate(CS2SkinInfo.getName(skinId), cellW - 6),
                        ix + cellW / 2, iy + 5, VintageTrainTicketTheme.INK_DARK);

                int boxS = Math.min(cellW - 14, Math.max(28, cellH - 68));
                int bx = ix + (cellW - boxS) / 2;
                int by = iy + 17;
                VintageTrainTicketTheme.drawStageFrame(g, bx, by, boxS, boxS, timeSec);
                int iconSize = Math.max(16, boxS - 8);
                drawSafeSkinIcon(g, skinId, bx + (boxS - iconSize) / 2, by + (boxS - iconSize) / 2, iconSize);

                g.drawCenteredString(font, price + " 碎片", ix + cellW / 2, iy + cellH - 31, SHARD_PLUM);
                boolean canBuy = shards >= price;
                drawActionPill(g, ix + 5, iy + cellH - 19, cellW - 10, 15, "兑换",
                        0xFF825396, canBuy, mouseX, mouseY);
                if (canBuy) {
                    marketHits.add(new MarketHit(ix + 5, iy + cellH - 19, cellW - 10, 15, "buy:" + skinId, null, null));
                }
            }
        }
        renderPagination(g, mouseX, mouseY, cx, py, cw, mythPage,
                pageCount(mythEntries.size(), MYTH_PER_PAGE), "my");
    }

    private void buyMyth(String skinId) {
        if (minecraft.player == null) return;
        var opt = org.agmas.noellesroles.client.data.MythicShopClientCache.findBySkinId(skinId);
        if (opt.isEmpty()) {
            tell("§c该商品已下架");
            return;
        }
        int price = opt.get().shardPrice();
        int shards = CS2InventoryComponent.KEY.get(minecraft.player).getMythicShards();
        if (shards < price) {
            tell("§c神话碎片不足，需要 " + price + " 枚");
            return;
        }
        ClientPlayNetworking.send(new MythicShopBuyC2SPayload(skinId));
    }

    // ───────────────────────── 每日商店 ─────────────────────────

    private void refreshDailyData() {
        dailyRows.clear();
        try {
            com.google.gson.JsonObject root = com.google.gson.JsonParser
                    .parseString(CS2ShopScreen.getDailyShopCache()).getAsJsonObject();
            if (root.has("items")) {
                for (var el : root.getAsJsonArray("items")) {
                    com.google.gson.JsonObject o = el.getAsJsonObject();
                    int slot = o.get("slot").getAsInt();
                    String itemId = o.get("itemId").getAsString();
                    String itemType = o.get("itemType").getAsString();
                    int quality = o.get("quality").getAsInt();
                    int price = o.get("price").getAsInt();
                    boolean purchased = o.has("purchased") && o.get("purchased").getAsBoolean();
                    String name = "musicbox".equals(itemType)
                            ? musicBoxName(itemId.substring("musicbox/".length()))
                            : CS2SkinInfo.getName(itemId);
                    String desc = "musicbox".equals(itemType) ? "" : CS2SkinInfo.getDescription(itemId);
                    dailyRows.add(new DailyRow(slot, itemType, quality, price, purchased, name, desc,
                            "musicbox".equals(itemType) ? null : itemId));
                }
            }
        } catch (Exception ignored) {
        }
        clampPages();
    }

    private void renderDailyTab(GuiGraphics g, int mouseX, int mouseY, float timeSec) {
        marketHits.clear();
        int cx = contentX + 6;
        int cw = contentW - 12;
        int cy = contentY + 5;
        int py = contentBottom - 20;

        g.drawString(font, "✦ 列车每日特惠 · 00:00 刷新  |  倒计时 " + nextRefreshCountdown(),
                cx, cy + 2, VintageTrainTicketTheme.INK_BODY, false);

        int gy = cy + 16;
        int gap = 5;
        int cellW = (cw - gap * (DAILY_COLS - 1)) / DAILY_COLS;
        int cellH = Math.max(48, (py - 4 - gy - gap) / 2);

        if (dailyRows.isEmpty()) {
            g.drawCenteredString(font, "今日暂无特惠商品", contentX + contentW / 2, gy + 32, VintageTrainTicketTheme.INK_MUTED);
        } else {
            int start = dailyPage * DAILY_PER_PAGE;
            for (int i = 0; i < DAILY_PER_PAGE; i++) {
                int idx = start + i;
                if (idx >= dailyRows.size()) break;
                int col = i % DAILY_COLS, row = i / DAILY_COLS;
                int ix = cx + col * (cellW + gap), iy = gy + row * (cellH + gap);
                DailyRow d = dailyRows.get(idx);
                boolean hov = mouseX >= ix && mouseX < ix + cellW && mouseY >= iy && mouseY < iy + cellH;
                int qCol = VintageTrainTicketTheme.qualityColor(Math.max(0, d.quality));
                VintageTrainTicketTheme.drawTicketCard(g, ix, iy, cellW, cellH, qCol, true, d.purchased, hov, hov ? 0.6f : 0f);

                if (d.skinId != null) {
                    drawSafeSkinIcon(g, d.skinId, ix + 5, iy + 6, 18);
                } else {
                    g.renderFakeItem(new ItemStack(Items.MUSIC_DISC_13), ix + 5, iy + 6);
                }

                g.drawString(font, truncate(d.name, cellW - 28), ix + 26, iy + 6, VintageTrainTicketTheme.INK_DARK, false);
                String qTag = VintageTrainTicketTheme.qualityName(Math.max(0, d.quality))
                        + ("musicbox".equals(d.itemType) ? "·唱片" : "·皮肤");
                g.drawString(font, truncate(qTag, cellW - 28), ix + 26, iy + 17, qCol, false);

                g.drawString(font, d.price + " 币", ix + 5, iy + cellH - 13, COIN_GOLD, false);
                if (d.purchased) {
                    String lbl = "已购";
                    g.drawString(font, lbl, ix + cellW - 5 - font.width(lbl), iy + cellH - 13, VintageTrainTicketTheme.INK_FAINT, false);
                } else {
                    String lbl = "购买";
                    g.drawString(font, lbl, ix + cellW - 5 - font.width(lbl), iy + cellH - 13, VintageTrainTicketTheme.STAMP_GREEN, false);
                    marketHits.add(new MarketHit(ix, iy, cellW, cellH, "dbuy:" + d.slot, null, null));
                }
            }
        }
        renderPagination(g, mouseX, mouseY, cx, py, cw, dailyPage, pageCount(dailyRows.size()), "d");
    }

    private void buyDaily(int slot) {
        if (minecraft.player == null) return;
        for (DailyRow d : dailyRows) {
            if (d.slot == slot) {
                if (d.purchased) { tell("§c今日已购买过该商品"); return; }
                int coins = PlayerEconomyManager.getCoinNum(minecraft.player);
                if (coins < d.price) { tell("§c货币不足，需要 " + d.price + " 货币"); return; }
                break;
            }
        }
        ClientPlayNetworking.send(new DailyShopBuyC2SPayload(slot));
    }

    // ───────────────────────── 公共复古绘制工具 ─────────────────────────

    private void renderPagination(GuiGraphics g, int mouseX, int mouseY, int cx, int py, int cw, int page, int pages, String tag) {
        drawSmallBrassBtn(g, cx, py, 20, 15, "◀", page <= 0, mouseX, mouseY);
        if (page > 0) marketHits.add(new MarketHit(cx, py, 20, 15, "prev:" + tag, null, null));
        g.drawCenteredString(font, "第 " + (page + 1) + " / " + pages + " 页", cx + cw / 2, py + 4, VintageTrainTicketTheme.INK_BODY);
        drawSmallBrassBtn(g, cx + cw - 20, py, 20, 15, "▶", page >= pages - 1, mouseX, mouseY);
        if (page < pages - 1) marketHits.add(new MarketHit(cx + cw - 20, py, 20, 15, "next:" + tag, null, null));
    }

    private void drawSmallBrassBtn(GuiGraphics g, int x, int y, int w, int h, String label, boolean disabled, int mouseX, int mouseY) {
        boolean hov = !disabled && mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        int bg = disabled ? VintageTrainTicketTheme.PAPER_CARD_DISABLED
                : (hov ? VintageTrainTicketTheme.PAPER_CARD_SELECTED : VintageTrainTicketTheme.PAPER_INNER);
        int border = disabled ? 0x66776655 : (hov ? VintageTrainTicketTheme.BRASS_MAIN : VintageTrainTicketTheme.BRASS_DARK);
        g.fill(x, y, x + w, y + h, bg);
        VintageTrainTicketTheme.drawOutline(g, x, y, w, h, border);
        g.drawCenteredString(font, label, x + w / 2, y + (h - font.lineHeight) / 2 + 1,
                disabled ? VintageTrainTicketTheme.INK_FAINT : VintageTrainTicketTheme.INK_DARK);
    }

    private void drawActionPill(GuiGraphics g, int x, int y, int w, int h, String label, int baseColor, boolean enabled, int mouseX, int mouseY) {
        boolean hov = enabled && mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        int bg = !enabled ? VintageTrainTicketTheme.PAPER_CARD_DISABLED
                : (hov ? VintageTrainTicketTheme.withAlpha(baseColor, 255) : VintageTrainTicketTheme.withAlpha(baseColor, 225));
        int border = !enabled ? 0x66776655 : (hov ? VintageTrainTicketTheme.BRASS_BRIGHT : VintageTrainTicketTheme.BRASS_LIGHT);
        g.fill(x, y, x + w, y + h, bg);
        if (enabled) {
            g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x33FFFFFF);
        }
        VintageTrainTicketTheme.drawOutline(g, x, y, w, h, border);
        g.drawCenteredString(font, truncate(label, w - 4), x + w / 2, y + (h - font.lineHeight) / 2 + 1,
                enabled ? VintageTrainTicketTheme.INK_CREAM : VintageTrainTicketTheme.INK_FAINT);
    }

    private void drawTypedIcon(GuiGraphics g, String type, String id, int x, int y, int size) {
        if ("skin".equals(type)) {
            drawSafeSkinIcon(g, id, x, y, size);
            return;
        }
        if ("card".equals(type)) {
            VintageTrainTicketTheme.drawCardTexture(g, VintageTrainTicketTheme.getFactionCardTexture(id), x, y, size);
            return;
        }
        ItemStack stack = switch (type) {
            case "box" -> org.agmas.noellesroles.cs2.crate.CrateRegistry.boxIconStack(id);
            case "key" -> org.agmas.noellesroles.cs2.crate.CrateRegistry.keyIconStack(id);
            case "musicbox", "music" -> new ItemStack(Items.MUSIC_DISC_13);
            default -> new ItemStack(Items.NAME_TAG);
        };
        if (size == 16) {
            g.renderFakeItem(stack, x, y);
        } else {
            float sc = size / 16f;
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(sc, sc, 1f);
            g.renderFakeItem(stack, 0, 0);
            g.pose().popPose();
        }
    }

    private void drawSafeSkinIcon(GuiGraphics g, String skinId, int x, int y, int size) {
        ItemStack stack = VintageTrainTicketTheme.resolveSafeSkinStack(skinId);
        if (stack == null) return;
        if (size == 16) {
            g.renderFakeItem(stack, x, y);
        } else {
            float scale = size / 16f;
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(scale, scale, 1f);
            g.renderFakeItem(stack, 0, 0);
            g.pose().popPose();
        }
    }

    // ───────────────────────── 分页/交互/数据辅助 ─────────────────────────

    private int pageCount(int total) {
        return Math.max(1, (int) Math.ceil(total / (double) MARKET_PER_PAGE));
    }

    private int pageCount(int total, int perPage) {
        return Math.max(1, (int) Math.ceil(total / (double) perPage));
    }

    private void clampPages() {
        marketPage = Mth.clamp(marketPage, 0, pageCount(marketRows.size()) - 1);
        listPage = Mth.clamp(listPage, 0, pageCount(listableItems.size()) - 1);
        mythPage = Mth.clamp(mythPage, 0, pageCount(mythEntries.size(), MYTH_PER_PAGE) - 1);
        dailyPage = Mth.clamp(dailyPage, 0, pageCount(dailyRows.size()) - 1);
        sellPage = Mth.clamp(sellPage, 0, pageCount(sellableItems.size()) - 1);
    }

    private boolean doMarketAction(MarketHit h) {
        switch (h.action) {
            case "listBtn" -> {
                if (ownListingIds.size() >= MAX_LISTINGS) {
                    tell("§c上架数量已达上限（最多 " + MAX_LISTINGS + " 件），请先下架其他商品");
                    return true;
                }
                listingMode = true;
                listPage = 0;
                listingCurrency = "coin";
                selListType = ""; selListId = ""; selListName = "";
                syncPriceBoxState(false);
            }
            case "claimBtn" -> ClientPlayNetworking.send(new BlackMarketClaimC2SPayload());
            case "curToggle" -> {
                listingCurrency = "coin".equals(listingCurrency) ? "shard" : "coin";
                syncPriceBoxState(true);
            }
            case "sellBtn" -> {
                sellMode = true;
                listingMode = false;
                sellPage = 0;
                rebuildSellItems();
                syncPriceBoxState(false);
            }
            case "sellBack" -> sellMode = false;
            case "prev:s" -> sellPage--;
            case "next:s" -> sellPage++;
            case "sellItem" -> {
                ClientPlayNetworking.send(new ShopSellC2SPayload(h.listable.type, h.listable.id));
                if (h.listable.count > 1) {
                    h.listable.count--;
                } else {
                    sellableItems.remove(h.listable);
                }
            }
            case "prev:m" -> marketPage--;
            case "next:m" -> marketPage++;
            case "prev:l" -> listPage--;
            case "next:l" -> listPage++;
            case "row" -> {
                if (h.row.own) {
                    ClientPlayNetworking.send(new BlackMarketCancelC2SPayload(h.row.listingId));
                } else {
                    boolean shardBuy = "shard".equals(h.row.currency);
                    if (minecraft.player != null) {
                        if (shardBuy) {
                            int sh = CS2InventoryComponent.KEY.get(minecraft.player).getMythicShards();
                            if (sh < h.row.price) { tell("§c神话碎片不足，需要 " + h.row.price + " 碎片"); return true; }
                        } else {
                            int coins = PlayerEconomyManager.getCoinNum(minecraft.player);
                            if (coins < h.row.price) { tell("§c货币不足，需要 " + h.row.price + " 货币"); return true; }
                        }
                    }
                    ClientPlayNetworking.send(new BlackMarketBuyC2SPayload(h.row.listingId));
                }
            }
            case "listable" -> {
                selListType = h.listable.type;
                selListId = h.listable.id;
                selListName = h.listable.name;
                if (priceInputBox != null) {
                    priceInputBox.setValue("");
                }
                syncPriceBoxState(true);
            }
            case "confirm" -> submitListing();
            case "cancelList" -> {
                listingMode = false;
                selListType = ""; selListId = ""; selListName = "";
                syncPriceBoxState(false);
            }
        }
        clampPages();
        return true;
    }

    private void submitListing() {
        if (selListType.isEmpty()) return;
        String s = priceInputBox != null ? priceInputBox.getValue().trim() : "";
        try {
            int price = Integer.parseInt(s);
            if (price > 0) {
                ClientPlayNetworking.send(new BlackMarketListC2SPayload(selListType, selListId, price, listingCurrency));
                listingMode = false;
                selListType = ""; selListId = ""; selListName = "";
                syncPriceBoxState(false);
            } else {
                tell("§c请输入有效的价格");
            }
        } catch (NumberFormatException e) {
            tell("§c请输入有效的价格");
        }
    }

    private static String nextRefreshCountdown() {
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        java.time.LocalDateTime next = now.toLocalDate().plusDays(1).atStartOfDay();
        long secs = java.time.Duration.between(now, next).getSeconds();
        return String.format("%02d:%02d:%02d", secs / 3600, (secs % 3600) / 60, secs % 60);
    }

    private static String boxName(String id) {
        String n = CS2ClientBoxCache.getBoxName(id);
        return !n.isEmpty() ? n : id.replace('_', ' ');
    }

    private static String musicBoxName(String id) {
        var b = io.wifi.starrailexpress.content.musicbox.MusicBoxRegistry.get(id);
        return b != null ? b.displayName().getString() : id;
    }

    private static String cardName(FactionCardType t) {
        return switch (t) {
            case KILLER -> "杀手职业卡";
            case CIVILIAN -> "平民职业卡";
            case NEUTRAL -> "中立职业卡";
            case NEUTRAL_FOR_KILLER -> "杀手中立职业卡";
            default -> t.questKey;
        };
    }

    private String listingDisplayName(String itemType, String itemId) {
        return switch (itemType) {
            case "box" -> boxName(itemId);
            case "musicbox" -> musicBoxName(itemId);
            case "card" -> cardName(FactionCardType.fromString(itemId));
            default -> CS2SkinInfo.getName(itemId);
        };
    }

    private void tell(String msg) {
        if (minecraft.player != null) minecraft.player.displayClientMessage(Component.literal(msg), true);
    }

    private String truncate(String s, int maxW) {
        return VintageTrainTicketTheme.clampText(font, s, maxW);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (tab == Tab.MARKET && listingMode && priceInputBox != null && priceInputBox.isVisible()
                && priceInputBox.mouseClicked(mouseX, mouseY, button)) {
            this.setFocused(priceInputBox);
            priceInputBox.setFocused(true);
            return true;
        }

        // 顶部 4 分页切换
        int gap = 4;
        int each = (contentW - gap * (TAB_LABELS.length - 1)) / TAB_LABELS.length;
        if (mouseY >= tabY && mouseY < tabY + tabH && mouseX >= contentX && mouseX < contentX + contentW) {
            for (int i = 0; i < TAB_LABELS.length; i++) {
                int tx = contentX + i * (each + gap);
                int tw = (i == TAB_LABELS.length - 1) ? (contentX + contentW - tx) : each;
                if (mouseX >= tx && mouseX < tx + tw) {
                    tab = Tab.values()[i];
                    shopCells.clear();
                    listingMode = false;
                    sellMode = false;
                    selListType = ""; selListId = ""; selListName = "";
                    syncPriceBoxState(false);
                    if (tab == Tab.MARKET) {
                        ClientPlayNetworking.send(new BlackMarketSyncRequestC2SPayload());
                        refreshMarketData();
                    } else if (tab == Tab.MYTH) {
                        refreshMythData();
                    } else if (tab == Tab.DAILY) {
                        ClientPlayNetworking.send(new DailyShopSyncRequestC2SPayload());
                        refreshDailyData();
                    }
                    Minecraft.getInstance().getSoundManager().play(
                            SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.05f));
                    return true;
                }
            }
        }

        if (tab == Tab.SHOP) {
            int x = contentX + 6;
            int cy = contentY + 5;
            int catW = 50, catGap = 5;
            for (int i = 0; i < CATEGORY_LABELS.length; i++) {
                int cx = x + i * (catW + catGap);
                if (mouseX >= cx && mouseX < cx + catW && mouseY >= cy && mouseY < cy + 16) {
                    category = i;
                    shopCells.clear();
                    Minecraft.getInstance().getSoundManager().play(
                            SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.08f));
                    return true;
                }
            }
            for (CellHit c : shopCells) {
                if (c.contains((int) mouseX, (int) mouseY)) {
                    int mx = (int) mouseX, my = (int) mouseY;
                    if (c.inMinus(mx, my)) {
                        int cur = cellBuyCount.getOrDefault(c.id, 1);
                        if (cur > 1) cellBuyCount.put(c.id, cur - 1);
                        return true;
                    }
                    if (c.inPlus(mx, my)) {
                        int cur = cellBuyCount.getOrDefault(c.id, 1);
                        if (cur < 99) cellBuyCount.put(c.id, cur + 1);
                        return true;
                    }
                    if (c.inBuy(mx, my)) {
                        buyPressTime.put(c.id, System.currentTimeMillis());
                        buy(c);
                        return true;
                    }
                    return true;
                }
            }
        } else if (tab == Tab.MARKET) {
            for (MarketHit h : marketHits) {
                if (h.contains((int) mouseX, (int) mouseY)) {
                    return doMarketAction(h);
                }
            }
        } else if (tab == Tab.MYTH) {
            for (MarketHit h : marketHits) {
                if (h.contains((int) mouseX, (int) mouseY)) {
                    String a = h.action;
                    if (a.equals("prev:my")) mythPage--;
                    else if (a.equals("next:my")) mythPage++;
                    else if (a.startsWith("buy:")) buyMyth(a.substring(4));
                    clampPages();
                    return true;
                }
            }
        } else if (tab == Tab.DAILY) {
            for (MarketHit h : marketHits) {
                if (h.contains((int) mouseX, (int) mouseY)) {
                    String a = h.action;
                    if (a.equals("prev:d")) dailyPage--;
                    else if (a.equals("next:d")) dailyPage++;
                    else if (a.startsWith("dbuy:")) buyDaily(Integer.parseInt(a.substring(5)));
                    clampPages();
                    return true;
                }
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (tab == Tab.MARKET && listingMode && priceInputBox != null && priceInputBox.isVisible()
                && priceInputBox.isFocused()) {
            if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
                return super.keyPressed(keyCode, scanCode, modifiers);
            }
            if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) {
                submitListing();
                return true;
            }
            priceInputBox.keyPressed(keyCode, scanCode, modifiers);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (tab == Tab.MARKET && listingMode && priceInputBox != null && priceInputBox.isVisible()
                && priceInputBox.isFocused()) {
            priceInputBox.charTyped(codePoint, modifiers);
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    private void buy(CellHit c) {
        if (minecraft.player == null) return;
        int n = cellBuyCount.getOrDefault(c.id, 1);
        if (n < 1) n = 1;
        long total = (long) c.price * n;
        int coins = PlayerEconomyManager.getCoinNum(minecraft.player);
        if (coins < total) {
            minecraft.player.displayClientMessage(
                    Component.literal("§c货币不足，购买 " + n + " 个共需 " + total + " 货币"), true);
            return;
        }
        for (int i = 0; i < n; i++) {
            ClientPlayNetworking.send(new ShopBuyC2SPayload(c.type, c.id));
        }
        io.wifi.starrailexpress.client.gui.lobby.LobbyLiveSyncBus.notifyAction(
                "shop", "已购入「" + c.name + "」×" + n,
                io.wifi.starrailexpress.client.ui.SRETheme.AMBER);
        if (n > 1) {
            tell("§a已提交购买 " + n + " 个「" + c.name + "」");
        }
    }

    @Override
    public void onClose() {
        if (minecraft != null && parent != null) {
            minecraft.setScreen(parent);
            return;
        }
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
