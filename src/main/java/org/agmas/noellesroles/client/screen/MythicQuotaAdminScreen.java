package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.util.ItemSkinManager;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.client.data.MythicShopClientCache;
import org.agmas.noellesroles.cs2.CS2SkinInfo;
import org.agmas.noellesroles.cs2.crate.CrateDefinition;
import org.agmas.noellesroles.cs2.crate.CrateRegistry;
import org.agmas.noellesroles.cs2.crate.MythicShopEntry;
import org.agmas.noellesroles.cs2.crate.WeeklyMythicQuotaManager;
import org.agmas.noellesroles.cs2.network.MythicAdminSaveC2SPayload;
import org.agmas.noellesroles.cs2.network.MythicAdminSyncRequestC2SPayload;
import org.agmas.noellesroles.cs2.network.MythicAdminSyncS2CPayload;
import org.agmas.noellesroles.cs2.network.MythicShopAdminSaveC2SPayload;
import org.agmas.noellesroles.cs2.network.MythicShopSyncS2CPayload;
import org.agmas.noellesroles.cs2.network.RedstonePoolAdminSaveC2SPayload;
import org.agmas.noellesroles.cs2.network.RedstonePoolSyncS2CPayload;

import java.util.*;

/**
 * 管理员专用三分页神话管理控制台：
 * <ul>
 *     <li><b>分页 1 · 当期 1% 神话配额池</b>：按箱子独立设置每个箱子的每周配额、重置计数、勾选当期 1% 神话饰品池；</li>
 *     <li><b>分页 2 · 神话商店上架定价</b>：手动上架/下架任意饰品或皮肤，并为每件商品独立设定神话碎片价格；</li>
 *     <li><b>分页 3 · 红石箱子奖池配置</b>：自由往红石箱子内塞入或移出任意红皮/饰品，保存立即全服热生效。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public class MythicQuotaAdminScreen extends Screen {

    public enum AdminTab {
        QUOTA_POOL("当期神话配额池"),
        MYTHIC_SHOP("神话商店定价"),
        REDSTONE_CRATE("红石箱子奖池");

        final String label;
        AdminTab(String label) { this.label = label; }
    }

    private enum FilterTab {
        ALL("全部"),
        ACTIVE("已启用"),
        MYTHIC("神话"),
        LEGENDARY("传说"),
        HAT("帽子"),
        BACK("背饰"),
        WEAPON("武器");

        final String label;
        FilterTab(String label) { this.label = label; }
    }

    private final Screen parent;
    private AdminTab currentTab;

    // ── Tab 1: 各箱子独立每周配额与动态红皮概率状态 ──
    private double dropChance = WeeklyMythicQuotaManager.DEFAULT_DROP_CHANCE;
    private final LinkedHashMap<String, Integer> crateQuotas = new LinkedHashMap<>();
    private final LinkedHashMap<String, Integer> crateUsed = new LinkedHashMap<>();
    private String selectedQuotaCrateId = "wooden_crate";
    private String weekKey = "--";
    private boolean resetUsedQueued = false;
    private final LinkedHashSet<String> selectedPool = new LinkedHashSet<>();

    // ── Tab 2: 神话商店上架与定价状态 ──
    private final LinkedHashMap<String, Integer> shopCatalog = new LinkedHashMap<>();
    private int defaultShopPrice = 150;

    // ── Tab 3: 红石箱子自定义奖池状态 ──
    private final LinkedHashSet<String> redstonePool = new LinkedHashSet<>();

    private final List<String> allCandidates = new ArrayList<>();
    private final List<String> filteredCandidates = new ArrayList<>();
    private FilterTab activeFilter = FilterTab.ALL;

    private int panelX, panelY, panelW, panelH;
    private int crateStripX, crateStripY, crateStripW, crateStripH;
    private int listX, listY, listW, listH;
    private int scrollRows = 0;
    private static final int COLS = 2;
    private static final int ROW_H = 28;
    private static final int GAP = 5;

    private EditBox numberBox;
    private EditBox chanceBox;
    private EditBox searchBox;
    private VintageTrainTicketTheme.TicketButton quotaTabBtn;
    private VintageTrainTicketTheme.TicketButton shopTabBtn;
    private VintageTrainTicketTheme.TicketButton redstoneTabBtn;
    private String lastSearch = "";

    private String toastMessage = "";
    private long toastUntilMs = 0L;

    public MythicQuotaAdminScreen(Screen parent) {
        this(parent, AdminTab.QUOTA_POOL);
    }

    public MythicQuotaAdminScreen(Screen parent, AdminTab initialTab) {
        super(Component.literal("神话配额 · 商店 · 红石箱子管理"));
        this.parent = parent;
        this.currentTab = initialTab != null ? initialTab : AdminTab.QUOTA_POOL;
        for (CrateDefinition def : CrateRegistry.mythicBonusCrates()) {
            crateQuotas.put(def.id(), WeeklyMythicQuotaManager.DEFAULT_WEEKLY_QUOTA);
            crateUsed.put(def.id(), 0);
        }
        loadShopCacheIntoEditor();
        this.redstonePool.addAll(CrateRegistry.defaultRedstonePool());
    }

    private void loadShopCacheIntoEditor() {
        shopCatalog.clear();
        for (MythicShopEntry e : MythicShopClientCache.entries()) {
            shopCatalog.put(e.skinId(), e.shardPrice());
        }
    }

    public void applySync(MythicAdminSyncS2CPayload payload) {
        this.weekKey = payload.weekKey() != null && !payload.weekKey().isEmpty() ? payload.weekKey() : "--";
        if (!Double.isNaN(payload.dropChance()) && !Double.isInfinite(payload.dropChance())) {
            this.dropChance = Mth.clamp(payload.dropChance(), 0.0, 1.0);
        }
        this.resetUsedQueued = false;
        this.crateQuotas.clear();
        this.crateUsed.clear();
        for (CrateDefinition def : CrateRegistry.mythicBonusCrates()) {
            String boxId = def.id();
            int q = payload.crateQuotas() != null
                    ? payload.crateQuotas().getOrDefault(boxId, WeeklyMythicQuotaManager.DEFAULT_WEEKLY_QUOTA)
                    : WeeklyMythicQuotaManager.DEFAULT_WEEKLY_QUOTA;
            int u = payload.crateUsed() != null ? payload.crateUsed().getOrDefault(boxId, 0) : 0;
            this.crateQuotas.put(boxId, q);
            this.crateUsed.put(boxId, u);
        }
        this.selectedPool.clear();
        if (payload.poolIds() != null) {
            this.selectedPool.addAll(payload.poolIds());
        }
        if (currentTab == AdminTab.QUOTA_POOL) {
            if (this.numberBox != null) {
                this.numberBox.setValue(String.valueOf(currentCrateQuota()));
            }
            if (this.chanceBox != null) {
                this.chanceBox.setValue(formatPercentNumber(this.dropChance));
            }
        }
        if (payload.feedback() != null && !payload.feedback().isEmpty()) {
            showToast(payload.feedback());
        }
        refreshTopTabLabels();
        rebuildFilteredList();
    }

    public void applyShopSync(MythicShopSyncS2CPayload payload) {
        loadShopCacheIntoEditor();
        if (payload.feedback() != null && !payload.feedback().isEmpty()) {
            showToast(payload.feedback());
        }
        refreshTopTabLabels();
        rebuildFilteredList();
    }

    public void applyRedstonePoolSync(RedstonePoolSyncS2CPayload payload) {
        this.redstonePool.clear();
        if (payload.poolIds() != null) {
            this.redstonePool.addAll(payload.poolIds());
        }
        if (payload.feedback() != null && !payload.feedback().isEmpty()) {
            showToast(payload.feedback());
        }
        refreshTopTabLabels();
        rebuildFilteredList();
    }

    private void refreshTopTabLabels() {
        if (quotaTabBtn != null) {
            quotaTabBtn.setMessage(Component.literal((currentTab == AdminTab.QUOTA_POOL ? "✦ " : "")
                    + "当期" + formatPercentLabel(dropChance) + "配额(" + selectedPool.size() + ")"));
        }
        if (shopTabBtn != null) {
            shopTabBtn.setMessage(Component.literal((currentTab == AdminTab.MYTHIC_SHOP ? "✦ " : "")
                    + "神话商店(" + shopCatalog.size() + ")"));
        }
        if (redstoneTabBtn != null) {
            redstoneTabBtn.setMessage(Component.literal((currentTab == AdminTab.REDSTONE_CRATE ? "✦ " : "")
                    + "红石箱子池(" + redstonePool.size() + ")"));
        }
    }

    private int currentCrateQuota() {
        return crateQuotas.getOrDefault(selectedQuotaCrateId, WeeklyMythicQuotaManager.DEFAULT_WEEKLY_QUOTA);
    }

    private int currentCrateUsed() {
        return crateUsed.getOrDefault(selectedQuotaCrateId, 0);
    }

    private void selectQuotaCrate(String boxId) {
        if (!CrateRegistry.isValidBoxId(boxId)) return;
        flushNumberBox();
        this.selectedQuotaCrateId = boxId;
        if (this.numberBox != null) {
            this.numberBox.setValue(String.valueOf(currentCrateQuota()));
        }
    }

    private void showToast(String msg) {
        this.toastMessage = msg;
        this.toastUntilMs = System.currentTimeMillis() + 3_000L;
    }

    private void switchTab(AdminTab next) {
        if (this.currentTab == next) return;
        flushNumberBox();
        this.currentTab = next;
        this.scrollRows = 0;
        this.rebuildWidgets();
    }

    @Override
    protected void init() {
        super.init();

        if (minecraft == null || minecraft.player == null || !minecraft.player.hasPermissions(2)) {
            if (minecraft != null && minecraft.player != null) {
                minecraft.player.displayClientMessage(Component.literal("§c需要管理员权限才能打开神话管理界面"), false);
            }
            onClose();
            return;
        }

        allCandidates.clear();
        allCandidates.addAll(CrateRegistry.allAdminSelectableSkins());

        panelW = Math.min(width - 20, 580);
        panelH = Math.min(height - 14, 386);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;

        int innerX = panelX + 16;
        int innerW = panelW - 32;

        // ── 顶部三分页切换按钮 ──
        int tabY = panelY + 25;
        int topGap = 5;
        int topTabW = (innerW - topGap * 2) / 3;
        quotaTabBtn = addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                innerX, tabY, topTabW, 18,
                Component.literal((currentTab == AdminTab.QUOTA_POOL ? "✦ " : "")
                        + "当期" + formatPercentLabel(dropChance) + "配额(" + selectedPool.size() + ")"),
                b -> switchTab(AdminTab.QUOTA_POOL),
                currentTab == AdminTab.QUOTA_POOL
                        ? VintageTrainTicketTheme.ButtonStyle.PRIMARY
                        : VintageTrainTicketTheme.ButtonStyle.BRASS));
        shopTabBtn = addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                innerX + topTabW + topGap, tabY, topTabW, 18,
                Component.literal((currentTab == AdminTab.MYTHIC_SHOP ? "✦ " : "") + "神话商店(" + shopCatalog.size() + ")"),
                b -> switchTab(AdminTab.MYTHIC_SHOP),
                currentTab == AdminTab.MYTHIC_SHOP
                        ? VintageTrainTicketTheme.ButtonStyle.PRIMARY
                        : VintageTrainTicketTheme.ButtonStyle.BRASS));
        redstoneTabBtn = addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                innerX + (topTabW + topGap) * 2, tabY, innerW - (topTabW + topGap) * 2, 18,
                Component.literal((currentTab == AdminTab.REDSTONE_CRATE ? "✦ " : "") + "红石箱子池(" + redstonePool.size() + ")"),
                b -> switchTab(AdminTab.REDSTONE_CRATE),
                currentTab == AdminTab.REDSTONE_CRATE
                        ? VintageTrainTicketTheme.ButtonStyle.PRIMARY
                        : VintageTrainTicketTheme.ButtonStyle.BRASS));

        // ── Tab 1 独立 8 箱选择器条 ──
        crateStripX = innerX;
        crateStripY = panelY + 57;
        crateStripW = innerW;
        crateStripH = 24;

        // ── 功能参数行 ──
        int ctrlY = (currentTab == AdminTab.QUOTA_POOL) ? (panelY + 85) : (panelY + 62);
        numberBox = null;
        chanceBox = null;
        if (currentTab == AdminTab.QUOTA_POOL) {
            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    innerX + 92, ctrlY, 28, 18, Component.literal("-5"),
                    b -> stepNumber(-5), VintageTrainTicketTheme.ButtonStyle.BRASS));
            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    innerX + 123, ctrlY, 28, 18, Component.literal("-1"),
                    b -> stepNumber(-1), VintageTrainTicketTheme.ButtonStyle.BRASS));

            numberBox = new EditBox(font, innerX + 154, ctrlY + 1, 40, 16, Component.literal("本箱配额"));
            numberBox.setMaxLength(4);
            numberBox.setFilter(s -> s.isEmpty() || s.chars().allMatch(Character::isDigit));
            numberBox.setValue(String.valueOf(currentCrateQuota()));
            addRenderableWidget(numberBox);

            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    innerX + 197, ctrlY, 28, 18, Component.literal("+1"),
                    b -> stepNumber(1), VintageTrainTicketTheme.ButtonStyle.BRASS));
            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    innerX + 228, ctrlY, 28, 18, Component.literal("+5"),
                    b -> stepNumber(5), VintageTrainTicketTheme.ButtonStyle.BRASS));

            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    innerX + 262, ctrlY, 82, 18, Component.literal("应用到全部箱"),
                    b -> {
                        flushNumberBox();
                        int val = currentCrateQuota();
                        List<CrateDefinition> targets = CrateRegistry.mythicBonusCrates();
                        for (CrateDefinition def : targets) {
                            crateQuotas.put(def.id(), val);
                        }
                        showToast("已将全部 " + targets.size() + " 个箱子配额设为 " + val + "（不含红石箱，记得保存）");
                    },
                    VintageTrainTicketTheme.ButtonStyle.BRASS));

            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    innerX + 348, ctrlY, 76, 18, Component.literal("重置已出数"),
                    b -> {
                        resetUsedQueued = true;
                        for (CrateDefinition def : CrateRegistry.mythicBonusCrates()) {
                            crateUsed.put(def.id(), 0);
                        }
                        showToast("已标记清零全箱本周已出数，点击「保存并生效」提交");
                    },
                    VintageTrainTicketTheme.ButtonStyle.DANGER));

            // ── 第二行：动态红皮概率(%) ──
            int chanceY = ctrlY + 21;
            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    innerX + 92, chanceY, 34, 18, Component.literal("-1%"),
                    b -> stepChancePercent(-1.0), VintageTrainTicketTheme.ButtonStyle.BRASS));
            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    innerX + 129, chanceY, 40, 18, Component.literal("-0.5%"),
                    b -> stepChancePercent(-0.5), VintageTrainTicketTheme.ButtonStyle.BRASS));
            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    innerX + 172, chanceY, 40, 18, Component.literal("-0.1%"),
                    b -> stepChancePercent(-0.1), VintageTrainTicketTheme.ButtonStyle.BRASS));

            chanceBox = new EditBox(font, innerX + 215, chanceY + 1, 48, 16, Component.literal("红皮概率%"));
            chanceBox.setMaxLength(6);
            chanceBox.setFilter(s -> s.isEmpty() || s.matches("\\d{0,3}(\\.\\d{0,2})?"));
            chanceBox.setValue(formatPercentNumber(dropChance));
            chanceBox.setResponder(raw -> {
                String trimmed = raw == null ? "" : raw.trim();
                if (trimmed.isEmpty() || trimmed.endsWith(".")) return;
                try {
                    double pct = Double.parseDouble(trimmed);
                    if (!Double.isNaN(pct) && !Double.isInfinite(pct)) {
                        double clampedPct = Mth.clamp(pct, 0.0, 100.0);
                        dropChance = Math.round(clampedPct * 100.0) / 10000.0;
                        refreshTopTabLabels();
                    }
                } catch (NumberFormatException ignored) {
                }
            });
            addRenderableWidget(chanceBox);

            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    innerX + 266, chanceY, 40, 18, Component.literal("+0.1%"),
                    b -> stepChancePercent(0.1), VintageTrainTicketTheme.ButtonStyle.BRASS));
            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    innerX + 309, chanceY, 40, 18, Component.literal("+0.5%"),
                    b -> stepChancePercent(0.5), VintageTrainTicketTheme.ButtonStyle.BRASS));
            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    innerX + 352, chanceY, 34, 18, Component.literal("+1%"),
                    b -> stepChancePercent(1.0), VintageTrainTicketTheme.ButtonStyle.BRASS));
            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    innerX + 392, chanceY, 58, 18, Component.literal("恢复1%"),
                    b -> {
                        dropChance = WeeklyMythicQuotaManager.DEFAULT_DROP_CHANCE;
                        if (chanceBox != null) chanceBox.setValue(formatPercentNumber(dropChance));
                        refreshTopTabLabels();
                        showToast("红皮概率已重置为 1.0%（点击保存生效）");
                    },
                    VintageTrainTicketTheme.ButtonStyle.BRASS));
        } else if (currentTab == AdminTab.MYTHIC_SHOP) {
            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    innerX + 94, ctrlY, 32, 18, Component.literal("-50"),
                    b -> stepNumber(-50), VintageTrainTicketTheme.ButtonStyle.BRASS));
            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    innerX + 129, ctrlY, 32, 18, Component.literal("-10"),
                    b -> stepNumber(-10), VintageTrainTicketTheme.ButtonStyle.BRASS));

            numberBox = new EditBox(font, innerX + 164, ctrlY + 1, 52, 16, Component.literal("上架碎片价"));
            numberBox.setMaxLength(6);
            numberBox.setFilter(s -> s.isEmpty() || s.chars().allMatch(Character::isDigit));
            numberBox.setValue(String.valueOf(defaultShopPrice));
            addRenderableWidget(numberBox);

            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    innerX + 219, ctrlY, 32, 18, Component.literal("+10"),
                    b -> stepNumber(10), VintageTrainTicketTheme.ButtonStyle.BRASS));
            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    innerX + 254, ctrlY, 32, 18, Component.literal("+50"),
                    b -> stepNumber(50), VintageTrainTicketTheme.ButtonStyle.BRASS));
        } else {
            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    innerX + 250, ctrlY, 108, 18, Component.literal("全选所有神话红皮"),
                    b -> {
                        int added = 0;
                        for (String id : allCandidates) {
                            if (qualityOf(id) == ItemSkinManager.QualityColor.UNBELIEVABLE.ordinal()) {
                                if (redstonePool.add(id)) added++;
                            }
                        }
                        rebuildFilteredList();
                        refreshTopTabLabels();
                        showToast("已补全全部神话红皮（新增 " + added + " 项，记得保存）");
                    },
                    VintageTrainTicketTheme.ButtonStyle.BRASS));
        }

        addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                innerX + innerW - 72, ctrlY, 72, 18, Component.literal("刷新同步"),
                b -> ClientPlayNetworking.send(new MythicAdminSyncRequestC2SPayload(false)),
                VintageTrainTicketTheme.ButtonStyle.BRASS));

        // ── 搜索栏 + 分类筛选按钮 ──
        int filterY = (currentTab == AdminTab.QUOTA_POOL) ? (ctrlY + 44) : (ctrlY + 23);
        searchBox = new EditBox(font, innerX, filterY + 1, 134, 16, Component.literal("搜索名称/ID"));
        searchBox.setHint(Component.literal("搜索饰品/皮肤..."));
        searchBox.setValue(lastSearch);
        addRenderableWidget(searchBox);

        FilterTab[] tabs = FilterTab.values();
        int tabStartX = innerX + 140;
        int availW = innerW - 140;
        int tabGap = 3;
        int tabW = Math.max(36, (availW - tabGap * (tabs.length - 1)) / tabs.length);
        for (int i = 0; i < tabs.length; i++) {
            FilterTab tab = tabs[i];
            int tx = tabStartX + i * (tabW + tabGap);
            String label = (tab == FilterTab.ACTIVE)
                    ? switch (currentTab) {
                        case QUOTA_POOL -> "已入选";
                        case MYTHIC_SHOP -> "已上架";
                        case REDSTONE_CRATE -> "已放入";
                    }
                    : tab.label;
            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    tx, filterY, tabW, 18, Component.literal(label),
                    b -> {
                        activeFilter = tab;
                        scrollRows = 0;
                        rebuildFilteredList();
                    },
                    VintageTrainTicketTheme.ButtonStyle.BRASS));
        }

        // ── 列表区几何 ──
        listX = innerX;
        listY = filterY + 22;
        listW = innerW - 10;
        listH = (panelY + panelH - 38) - listY;

        // ── 底部操作栏 ──
        int btnY = panelY + panelH - 29;
        if (currentTab == AdminTab.QUOTA_POOL) {
            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    innerX, btnY, 96, 20, Component.literal("恢复默认神话池"),
                    b -> {
                        selectedPool.clear();
                        selectedPool.addAll(CrateRegistry.defaultFeaturedMythicPool());
                        refreshTopTabLabels();
                        rebuildFilteredList();
                        showToast("已恢复默认神话池（未保存）");
                    },
                    VintageTrainTicketTheme.ButtonStyle.BRASS));

            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    innerX + 102, btnY, 68, 20, Component.literal("清空当期池"),
                    b -> {
                        selectedPool.clear();
                        refreshTopTabLabels();
                        rebuildFilteredList();
                    },
                    VintageTrainTicketTheme.ButtonStyle.DANGER));

            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    innerX + innerW - 156, btnY, 84, 20, Component.literal("保存并生效"),
                    b -> saveQuotaConfig(),
                    VintageTrainTicketTheme.ButtonStyle.PRIMARY));
        } else if (currentTab == AdminTab.MYTHIC_SHOP) {
            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    innerX, btnY, 108, 20, Component.literal("导入默认神话皮肤"),
                    b -> {
                        flushNumberBox();
                        int p = Math.max(1, defaultShopPrice);
                        for (String id : CrateRegistry.defaultFeaturedMythicPool()) {
                            shopCatalog.putIfAbsent(id, p);
                        }
                        refreshTopTabLabels();
                        rebuildFilteredList();
                        showToast("已按 " + p + " 碎片导入默认神话皮肤（未保存）");
                    },
                    VintageTrainTicketTheme.ButtonStyle.BRASS));

            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    innerX + 114, btnY, 68, 20, Component.literal("清空货架"),
                    b -> {
                        shopCatalog.clear();
                        refreshTopTabLabels();
                        rebuildFilteredList();
                    },
                    VintageTrainTicketTheme.ButtonStyle.DANGER));

            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    innerX + innerW - 164, btnY, 92, 20, Component.literal("保存并全服同步"),
                    b -> saveShopConfig(),
                    VintageTrainTicketTheme.ButtonStyle.PRIMARY));
        } else {
            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    innerX, btnY, 104, 20, Component.literal("恢复默认7款神话"),
                    b -> {
                        redstonePool.clear();
                        redstonePool.addAll(CrateRegistry.defaultRedstonePool());
                        refreshTopTabLabels();
                        rebuildFilteredList();
                        showToast("已恢复默认 7 款神话红皮（未保存）");
                    },
                    VintageTrainTicketTheme.ButtonStyle.BRASS));

            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    innerX + 110, btnY, 68, 20, Component.literal("清空箱子池"),
                    b -> {
                        redstonePool.clear();
                        refreshTopTabLabels();
                        rebuildFilteredList();
                    },
                    VintageTrainTicketTheme.ButtonStyle.DANGER));

            addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                    innerX + innerW - 164, btnY, 92, 20, Component.literal("保存并热生效"),
                    b -> saveRedstonePoolConfig(),
                    VintageTrainTicketTheme.ButtonStyle.PRIMARY));
        }

        addRenderableWidget(new VintageTrainTicketTheme.TicketButton(
                innerX + innerW - 66, btnY, 66, 20, Component.literal("返回"),
                b -> onClose(),
                VintageTrainTicketTheme.ButtonStyle.BRASS));

        rebuildFilteredList();
        ClientPlayNetworking.send(new MythicAdminSyncRequestC2SPayload(false));
    }

    private void stepNumber(int delta) {
        flushNumberBox();
        if (currentTab == AdminTab.QUOTA_POOL) {
            int next = Mth.clamp(currentCrateQuota() + delta, 0, 9999);
            crateQuotas.put(selectedQuotaCrateId, next);
            if (numberBox != null) numberBox.setValue(String.valueOf(next));
        } else if (currentTab == AdminTab.MYTHIC_SHOP) {
            defaultShopPrice = Mth.clamp(defaultShopPrice + delta, 1, 999_999);
            if (numberBox != null) numberBox.setValue(String.valueOf(defaultShopPrice));
        }
    }

    private void stepChancePercent(double deltaPercent) {
        flushNumberBox();
        double nextPct = Mth.clamp(dropChance * 100.0 + deltaPercent, 0.0, 100.0);
        dropChance = Math.round(nextPct * 100.0) / 10000.0;
        if (chanceBox != null) {
            chanceBox.setValue(formatPercentNumber(dropChance));
        }
        refreshTopTabLabels();
    }

    private static String formatPercentNumber(double ratio) {
        double pct = Mth.clamp(ratio, 0.0, 1.0) * 100.0;
        if (Math.abs(pct * 10.0 - Math.round(pct * 10.0)) < 1e-4) {
            return String.format(Locale.ROOT, "%.1f", pct);
        }
        return String.format(Locale.ROOT, "%.2f", pct);
    }

    private static String formatPercentLabel(double ratio) {
        return formatPercentNumber(ratio) + "%";
    }

    private void flushNumberBox() {
        if (numberBox != null) {
            String raw = numberBox.getValue().trim();
            if (!raw.isEmpty()) {
                try {
                    int parsed = Integer.parseInt(raw);
                    if (currentTab == AdminTab.QUOTA_POOL) {
                        crateQuotas.put(selectedQuotaCrateId, Mth.clamp(parsed, 0, 9999));
                    } else if (currentTab == AdminTab.MYTHIC_SHOP) {
                        defaultShopPrice = Mth.clamp(parsed, 1, 999_999);
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        if (chanceBox != null && currentTab == AdminTab.QUOTA_POOL) {
            String rawChance = chanceBox.getValue().trim();
            if (!rawChance.isEmpty()) {
                try {
                    double pct = Double.parseDouble(rawChance);
                    if (!Double.isNaN(pct) && !Double.isInfinite(pct)) {
                        double clampedPct = Mth.clamp(pct, 0.0, 100.0);
                        dropChance = Math.round(clampedPct * 100.0) / 10000.0;
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
    }

    private void saveQuotaConfig() {
        flushNumberBox();
        ClientPlayNetworking.send(new MythicAdminSaveC2SPayload(
                dropChance, new LinkedHashMap<>(crateQuotas), resetUsedQueued, new ArrayList<>(selectedPool)));
        resetUsedQueued = false;
    }

    private void saveShopConfig() {
        flushNumberBox();
        List<MythicShopEntry> list = new ArrayList<>(shopCatalog.size());
        for (Map.Entry<String, Integer> e : shopCatalog.entrySet()) {
            list.add(new MythicShopEntry(e.getKey(), Math.max(1, e.getValue())));
        }
        ClientPlayNetworking.send(new MythicShopAdminSaveC2SPayload(list));
    }

    private void saveRedstonePoolConfig() {
        if (redstonePool.isEmpty()) {
            showToast("红石箱子奖池不能为空，至少保留 1 项");
            return;
        }
        ClientPlayNetworking.send(new RedstonePoolAdminSaveC2SPayload(new ArrayList<>(redstonePool)));
    }

    private boolean isItemActive(String id) {
        return switch (currentTab) {
            case QUOTA_POOL -> selectedPool.contains(id);
            case MYTHIC_SHOP -> shopCatalog.containsKey(id);
            case REDSTONE_CRATE -> redstonePool.contains(id);
        };
    }

    private void rebuildFilteredList() {
        filteredCandidates.clear();
        String query = searchBox == null ? "" : searchBox.getValue().trim().toLowerCase(Locale.ROOT);
        for (String id : allCandidates) {
            if (!matchesFilter(id)) continue;
            if (!query.isEmpty()) {
                String cn = CS2SkinInfo.getName(id).toLowerCase(Locale.ROOT);
                if (!id.toLowerCase(Locale.ROOT).contains(query) && !cn.contains(query)) {
                    continue;
                }
            }
            filteredCandidates.add(id);
        }
        filteredCandidates.sort((a, b) -> {
            boolean sa = isItemActive(a);
            boolean sb = isItemActive(b);
            if (sa != sb) return sa ? -1 : 1;
            int qa = qualityOf(a);
            int qb = qualityOf(b);
            if (qa != qb) return Integer.compare(qb, qa);
            return a.compareTo(b);
        });
    }

    private boolean matchesFilter(String fullId) {
        int slash = fullId.indexOf('/');
        String type = slash > 0 ? fullId.substring(0, slash) : "";
        int quality = qualityOf(fullId);
        return switch (activeFilter) {
            case ALL -> true;
            case ACTIVE -> isItemActive(fullId);
            case MYTHIC -> quality == ItemSkinManager.QualityColor.UNBELIEVABLE.ordinal();
            case LEGENDARY -> quality == ItemSkinManager.QualityColor.LEGENDARY.ordinal();
            case HAT -> "hat".equals(type);
            case BACK -> "back".equals(type);
            case WEAPON -> "knife".equals(type) || "revolver".equals(type) || "bat".equals(type)
                    || "grenade".equals(type) || "bow".equals(type);
        };
    }

    private static int qualityOf(String fullId) {
        int slash = fullId.indexOf('/');
        if (slash <= 0) return 0;
        int color = ItemSkinManager.getColorFromName(fullId.substring(0, slash), fullId.substring(slash + 1));
        int q = ItemSkinManager.qualityFromColor(color);
        return Math.max(0, q);
    }

    private static String shortCrateLabel(CrateDefinition def) {
        String name = def.displayName();
        if (name.endsWith("箱子")) return name.substring(0, name.length() - 2);
        return name;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (searchBox != null) {
            String curSearch = searchBox.getValue();
            if (!curSearch.equals(lastSearch)) {
                lastSearch = curSearch;
                scrollRows = 0;
                rebuildFilteredList();
            }
        }

        float timeSec = VintageTrainTicketTheme.timeSeconds();
        VintageTrainTicketTheme.drawBackdrop(g, width, height, timeSec);
        VintageTrainTicketTheme.drawTicketPanel(g, font, panelX, panelY, panelW, panelH, timeSec, true);

        int cx = panelX + panelW / 2;
        int innerX = panelX + 16;
        int innerW = panelW - 32;

        g.drawCenteredString(font, "神话配额 · 商店 · 红石箱子管理控制台", cx, panelY + 11, VintageTrainTicketTheme.INK_DARK);

        if (currentTab == AdminTab.QUOTA_POOL) {
            int selQuota = currentCrateQuota();
            int selUsed = currentCrateUsed();
            int selRem = Math.max(0, selQuota - selUsed);
            String crateCn = CrateRegistry.boxDisplayName(selectedQuotaCrateId);
            String statusLine = "周期 " + weekKey + " · 红皮概率 " + formatPercentLabel(dropChance)
                    + " · 【" + crateCn + "】剩余 " + selRem + "/" + selQuota + " · 池 " + selectedPool.size() + " 项";
            g.drawCenteredString(font, statusLine, cx, panelY + 46, VintageTrainTicketTheme.INK_MUTED);
            renderCrateQuotaStrip(g, mouseX, mouseY);
            g.drawString(font, crateCn + "配额:", innerX, panelY + 90, VintageTrainTicketTheme.INK_DARK, false);
            g.drawString(font, "红皮概率(%):", innerX, panelY + 111, VintageTrainTicketTheme.STAMP_CRIMSON, false);
        } else if (currentTab == AdminTab.MYTHIC_SHOP) {
            String statusLine = "当前已上架 " + shopCatalog.size()
                    + " 件商品  ·  点击商品上架/改价（点价格套用上方输入价，-/+ 微调）";
            g.drawCenteredString(font, statusLine, cx, panelY + 47, VintageTrainTicketTheme.INK_MUTED);
            g.drawString(font, "上架默认碎片价:", innerX, panelY + 67, VintageTrainTicketTheme.INK_DARK, false);
        } else {
            String statusLine = "红石箱子当前已放入 " + redstonePool.size()
                    + " 项皮肤/饰品  ·  点击卡片自由塞入或移出，保存后奖池与预览立即生效";
            g.drawCenteredString(font, statusLine, cx, panelY + 47, VintageTrainTicketTheme.INK_MUTED);
            g.drawString(font, "红石箱子（redstone_crate）自定义奖池:", innerX, panelY + 67, VintageTrainTicketTheme.INK_DARK, false);
        }

        renderCandidateList(g, mouseX, mouseY);

        VintageTrainTicketTheme.drawPerforatedDividerHorizontal(g, innerX, panelY + panelH - 35, innerW);
        super.render(g, mouseX, mouseY, partialTick);

        if (!toastMessage.isEmpty() && System.currentTimeMillis() < toastUntilMs) {
            int tw = font.width(toastMessage) + 18;
            int tx = cx - tw / 2;
            int ty = panelY + panelH - 52;
            g.fill(tx, ty, tx + tw, ty + 16, 0xEE1F3A26);
            VintageTrainTicketTheme.drawOutline(g, tx, ty, tw, 16, 0xFF6AD488);
            g.drawCenteredString(font, toastMessage, cx, ty + 4, 0xFFE9FFEF);
        }
    }

    private void renderCrateQuotaStrip(GuiGraphics g, int mouseX, int mouseY) {
        List<CrateDefinition> crates = CrateRegistry.mythicBonusCrates();
        int count = crates.size();
        if (count == 0) return;
        int gap = 3;
        int chipW = (crateStripW - gap * (count - 1)) / count;
        for (int i = 0; i < count; i++) {
            CrateDefinition def = crates.get(i);
            int x = crateStripX + i * (chipW + gap);
            int y = crateStripY;
            boolean sel = def.id().equals(selectedQuotaCrateId);
            boolean hov = mouseX >= x && mouseX < x + chipW && mouseY >= y && mouseY < y + crateStripH;
            int bg = sel ? 0xFFE4CFA3 : (hov ? VintageTrainTicketTheme.PAPER_CARD : VintageTrainTicketTheme.PAPER_INNER);
            g.fill(x, y, x + chipW, y + crateStripH, bg);
            VintageTrainTicketTheme.drawOutline(g, x, y, chipW, crateStripH,
                    sel ? VintageTrainTicketTheme.STAMP_CRIMSON : VintageTrainTicketTheme.BRASS_DARK);
            g.fill(x + 1, y + 1, x + chipW - 1, y + 3, def.accentColor());

            int q = crateQuotas.getOrDefault(def.id(), WeeklyMythicQuotaManager.DEFAULT_WEEKLY_QUOTA);
            int u = crateUsed.getOrDefault(def.id(), 0);
            int rem = Math.max(0, q - u);
            String title = shortCrateLabel(def);
            g.drawCenteredString(font, title, x + chipW / 2, y + 5, VintageTrainTicketTheme.INK_DARK);
            int statCol = rem > 0 ? VintageTrainTicketTheme.STAMP_GREEN : VintageTrainTicketTheme.STAMP_CRIMSON;
            g.drawCenteredString(font, rem + "/" + q, x + chipW / 2, y + 14, statCol);
        }
    }

    private void renderCandidateList(GuiGraphics g, int mouseX, int mouseY) {
        VintageTrainTicketTheme.drawInsetWell(g, listX, listY, listW, listH);

        int cellW = (listW - 12 - GAP * (COLS - 1)) / COLS;
        int visibleRows = Math.max(1, (listH - 8) / (ROW_H + GAP));
        int totalRows = (filteredCandidates.size() + COLS - 1) / COLS;
        int maxScroll = Math.max(0, totalRows - visibleRows);
        scrollRows = Mth.clamp(scrollRows, 0, maxScroll);

        g.enableScissor(listX + 1, listY + 1, listX + listW - 1, listY + listH - 1);

        int startIdx = scrollRows * COLS;
        for (int i = startIdx; i < filteredCandidates.size(); i++) {
            int rel = i - startIdx;
            int row = rel / COLS;
            int col = rel % COLS;
            int cx = listX + 6 + col * (cellW + GAP);
            int cy = listY + 5 + row * (ROW_H + GAP);
            if (cy > listY + listH) break;

            String id = filteredCandidates.get(i);
            boolean active = isItemActive(id);
            boolean hovered = mouseX >= listX && mouseX < listX + listW
                    && mouseY >= listY && mouseY < listY + listH
                    && mouseX >= cx && mouseX < cx + cellW
                    && mouseY >= cy && mouseY < cy + ROW_H;

            int q = qualityOf(id);
            int qc = VintageTrainTicketTheme.qualityColor(q);
            int bg = active ? (hovered ? 0xFFE7D8B6 : 0xFFE1CFAA)
                    : (hovered ? VintageTrainTicketTheme.PAPER_CARD : VintageTrainTicketTheme.PAPER_INNER);
            g.fill(cx, cy, cx + cellW, cy + ROW_H, bg);
            VintageTrainTicketTheme.drawOutline(g, cx, cy, cellW, ROW_H,
                    active ? VintageTrainTicketTheme.STAMP_CRIMSON : VintageTrainTicketTheme.BRASS_DARK);
            g.fill(cx + 1, cy + 1, cx + 4, cy + ROW_H - 1, qc);

            ItemStack icon = VintageTrainTicketTheme.resolveSafeSkinStack(id);
            if (icon != null && !icon.isEmpty()) {
                g.renderFakeItem(icon, cx + 7, cy + 6);
            }

            if (currentTab == AdminTab.QUOTA_POOL || currentTab == AdminTab.REDSTONE_CRATE) {
                String cn = VintageTrainTicketTheme.clampText(font, CS2SkinInfo.getName(id), cellW - 76);
                g.drawString(font, cn, cx + 27, cy + 5, VintageTrainTicketTheme.INK_DARK, false);
                String sub = VintageTrainTicketTheme.qualityName(q) + " · " + id;
                g.drawString(font, VintageTrainTicketTheme.clampText(font, sub, cellW - 76),
                        cx + 27, cy + 16, VintageTrainTicketTheme.INK_MUTED, false);

                String badge = (currentTab == AdminTab.QUOTA_POOL)
                        ? (active ? "✓ 当期" : "+ 加入")
                        : (active ? "✓ 箱内" : "+ 塞入");
                int bw = font.width(badge) + 8;
                int bx = cx + cellW - bw - 5;
                int by = cy + 7;
                g.fill(bx, by, bx + bw, by + 14,
                        active ? VintageTrainTicketTheme.STAMP_CRIMSON : VintageTrainTicketTheme.BRASS_DARK);
                g.drawString(font, badge, bx + 4, by + 3, 0xFFFFF8E6, false);
            } else {
                int rightReserved = active ? 114 : 46;
                String cn = VintageTrainTicketTheme.clampText(font, CS2SkinInfo.getName(id), cellW - 32 - rightReserved);
                g.drawString(font, cn, cx + 27, cy + 5, VintageTrainTicketTheme.INK_DARK, false);
                String sub = VintageTrainTicketTheme.qualityName(q);
                g.drawString(font, sub, cx + 27, cy + 16, qc, false);

                if (active) {
                    int price = shopCatalog.getOrDefault(id, defaultShopPrice);
                    int by = cy + 7;
                    int xRemove = cx + cellW - 26;
                    int xPlus = xRemove - 18;
                    int xPrice = xPlus - 44;
                    int xMinus = xPrice - 18;

                    drawMiniBtn(g, xMinus, by, 16, 14, "-", VintageTrainTicketTheme.BRASS_DARK, mouseX, mouseY);
                    drawMiniBtn(g, xPrice, by, 42, 14, price + "碎", 0xFF6B3E80, mouseX, mouseY);
                    drawMiniBtn(g, xPlus, by, 16, 14, "+", VintageTrainTicketTheme.BRASS_DARK, mouseX, mouseY);
                    drawMiniBtn(g, xRemove, by, 22, 14, "撤", VintageTrainTicketTheme.STAMP_CRIMSON, mouseX, mouseY);
                } else {
                    int bw = 38;
                    int bx = cx + cellW - bw - 5;
                    int by = cy + 7;
                    drawMiniBtn(g, bx, by, bw, 14, "+上架", VintageTrainTicketTheme.STAMP_GREEN, mouseX, mouseY);
                }
            }
        }

        g.disableScissor();

        if (maxScroll > 0) {
            int thumbH = Math.max(16, listH * visibleRows / Math.max(1, totalRows));
            int travel = Math.max(1, listH - thumbH);
            int thumbY = listY + (int) ((long) travel * scrollRows / maxScroll);
            VintageTrainTicketTheme.drawBrassScrollbar(g, listX + listW + 3, listY, 5, listH, thumbY, thumbH, false);
        }
    }

    private void drawMiniBtn(GuiGraphics g, int x, int y, int w, int h, String label, int bg, int mx, int my) {
        boolean hov = mx >= x && mx < x + w && my >= y && my < y + h;
        g.fill(x, y, x + w, y + h, hov ? brighten(bg) : bg);
        g.drawCenteredString(font, label, x + w / 2, y + 3, 0xFFFFF8E6);
    }

    private static int brighten(int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = Math.min(255, ((argb >>> 16) & 0xFF) + 26);
        int g = Math.min(255, ((argb >>> 8) & 0xFF) + 26);
        int b = Math.min(255, (argb & 0xFF) + 26);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && currentTab == AdminTab.QUOTA_POOL
                && mouseX >= crateStripX && mouseX < crateStripX + crateStripW
                && mouseY >= crateStripY && mouseY < crateStripY + crateStripH) {
            List<CrateDefinition> crates = CrateRegistry.mythicBonusCrates();
            int count = crates.size();
            if (count > 0) {
                int gap = 3;
                int chipW = (crateStripW - gap * (count - 1)) / count;
                for (int i = 0; i < count; i++) {
                    int x = crateStripX + i * (chipW + gap);
                    if (mouseX >= x && mouseX < x + chipW) {
                        selectQuotaCrate(crates.get(i).id());
                        return true;
                    }
                }
            }
        }
        if (button == 0 && mouseX >= listX && mouseX < listX + listW
                && mouseY >= listY && mouseY < listY + listH) {
            int cellW = (listW - 12 - GAP * (COLS - 1)) / COLS;
            int startIdx = scrollRows * COLS;
            for (int i = startIdx; i < filteredCandidates.size(); i++) {
                int rel = i - startIdx;
                int row = rel / COLS;
                int col = rel % COLS;
                int cx = listX + 6 + col * (cellW + GAP);
                int cy = listY + 5 + row * (ROW_H + GAP);
                if (cy > listY + listH) break;
                if (mouseX >= cx && mouseX < cx + cellW && mouseY >= cy && mouseY < cy + ROW_H) {
                    String id = filteredCandidates.get(i);
                    if (currentTab == AdminTab.QUOTA_POOL) {
                        if (selectedPool.contains(id)) selectedPool.remove(id);
                        else selectedPool.add(id);
                        refreshTopTabLabels();
                        if (activeFilter == FilterTab.ACTIVE) rebuildFilteredList();
                        return true;
                    } else if (currentTab == AdminTab.REDSTONE_CRATE) {
                        if (redstonePool.contains(id)) redstonePool.remove(id);
                        else redstonePool.add(id);
                        refreshTopTabLabels();
                        if (activeFilter == FilterTab.ACTIVE) rebuildFilteredList();
                        return true;
                    } else {
                        handleShopCardClick(id, cx, cy, cellW, (int) mouseX, (int) mouseY);
                        refreshTopTabLabels();
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void handleShopCardClick(String id, int cx, int cy, int cellW, int mx, int my) {
        flushNumberBox();
        boolean listed = shopCatalog.containsKey(id);
        if (!listed) {
            shopCatalog.put(id, Math.max(1, defaultShopPrice));
            showToast("已上架 " + CS2SkinInfo.getName(id) + "（" + defaultShopPrice + " 碎片，记得保存）");
            if (activeFilter == FilterTab.ACTIVE) rebuildFilteredList();
            return;
        }
        int by = cy + 7;
        int xRemove = cx + cellW - 26;
        int xPlus = xRemove - 18;
        int xPrice = xPlus - 44;
        int xMinus = xPrice - 18;
        int step = hasShiftDown() ? 50 : 10;

        if (mx >= xRemove && mx < xRemove + 22 && my >= by && my < by + 14) {
            shopCatalog.remove(id);
            if (activeFilter == FilterTab.ACTIVE) rebuildFilteredList();
        } else if (mx >= xPlus && mx < xPlus + 16 && my >= by && my < by + 14) {
            int cur = shopCatalog.getOrDefault(id, defaultShopPrice);
            shopCatalog.put(id, Mth.clamp(cur + step, 1, 999_999));
        } else if (mx >= xMinus && mx < xMinus + 16 && my >= by && my < by + 14) {
            int cur = shopCatalog.getOrDefault(id, defaultShopPrice);
            shopCatalog.put(id, Mth.clamp(cur - step, 1, 999_999));
        } else if (mx >= xPrice && mx < xPrice + 42 && my >= by && my < by + 14) {
            shopCatalog.put(id, Math.max(1, defaultShopPrice));
            showToast("已将 " + CS2SkinInfo.getName(id) + " 设为 " + defaultShopPrice + " 碎片");
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= listX && mouseX < listX + listW && mouseY >= listY && mouseY < listY + listH) {
            scrollRows = Math.max(0, scrollRows - (int) Math.signum(scrollY));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
