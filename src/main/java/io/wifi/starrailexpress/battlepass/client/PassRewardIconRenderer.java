package io.wifi.starrailexpress.battlepass.client;

import io.wifi.starrailexpress.battlepass.PassReward;
import io.wifi.starrailexpress.client.ui.CinemaSculptAssets;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.content.mail.MailRewardGrantService;
import io.wifi.starrailexpress.content.musicbox.MusicBox;
import io.wifi.starrailexpress.content.musicbox.MusicBoxRegistry;
import io.wifi.starrailexpress.content.sticker.StickerCatalog;
import io.wifi.starrailexpress.content.title.SpecialTitle;
import io.wifi.starrailexpress.content.title.SpecialTitles;
import io.wifi.starrailexpress.content.title.Title;
import io.wifi.starrailexpress.content.title.TitleClientCache;
import io.wifi.starrailexpress.util.ItemSkinManager;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.client.screen.VintageTrainTicketTheme;
import org.agmas.noellesroles.cs2.CS2BoxConfig;
import org.agmas.noellesroles.cs2.CS2BoxManager;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * 赛季通行证 12 类奖励统一真实图标与中文名解析器。
 * 供玩家车票轨程、玩家兑换阁、管理员编辑器与零代码资产货架共用，确保全站视觉完全一致。
 */
@Environment(EnvType.CLIENT)
public final class PassRewardIconRenderer {

    private static final ItemStack STACK_COIN = new ItemStack(Items.GOLD_INGOT);
    private static final ItemStack STACK_VOUCHER = new ItemStack(Items.NETHER_STAR);
    private static final ItemStack STACK_DRAW = new ItemStack(Items.AMETHYST_SHARD);
    private static final ItemStack STACK_BOX = new ItemStack(Items.CHEST);
    private static final ItemStack STACK_KEY = new ItemStack(Items.TRIPWIRE_HOOK);
    private static final ItemStack STACK_MUSIC = new ItemStack(Items.MUSIC_DISC_13);
    private static final ItemStack STACK_TITLE = new ItemStack(Items.NAME_TAG);
    private static final ItemStack STACK_CMD = new ItemStack(Items.COMMAND_BLOCK);
    private static final ItemStack STACK_SHARD = new ItemStack(Items.PRISMARINE_SHARD);
    private static final ItemStack STACK_PASS_XP = new ItemStack(Items.EXPERIENCE_BOTTLE);

    private PassRewardIconRenderer() {
    }

    /** 在 (x, y) 绘制边长为 size 的奖励真实图标，并在需要时绘制数量角标。 */
    public static void drawIcon(GuiGraphics g, Font font, PassReward r, int x, int y, int size, boolean showCount) {
        if (r == null || size <= 0) return;
        int itemX = x + (size - 16) / 2;
        int itemY = y + (size - 16) / 2;

        switch (r.type == null ? "" : r.type) {
            case PassReward.TYPE_VOUCHER -> {
                if (!CinemaSculptAssets.draw(g, CinemaSculptAssets.Art.WAX_SEAL_GOLD, x, y, size, size, 0xFFFFFFFF)) {
                    g.renderFakeItem(STACK_VOUCHER, itemX, itemY);
                }
            }
            case PassReward.TYPE_COIN -> g.renderFakeItem(STACK_COIN, itemX, itemY);
            case PassReward.TYPE_DRAW -> {
                if (!CinemaSculptAssets.draw(g, CinemaSculptAssets.Art.POCKET_WATCH_DIAL, x, y, size, size, 0xFFD9B6FF)) {
                    g.renderFakeItem(STACK_DRAW, itemX, itemY);
                }
            }
            case PassReward.TYPE_BOX -> g.renderFakeItem(STACK_BOX, itemX, itemY);
            case PassReward.TYPE_KEY -> g.renderFakeItem(STACK_KEY, itemX, itemY);
            case PassReward.TYPE_SKIN -> {
                String fullId = r.itemType + "/" + r.skinName;
                ItemStack skinStack = VintageTrainTicketTheme.resolveSafeSkinStack(fullId);
                if (skinStack != null && !skinStack.isEmpty()) {
                    g.renderFakeItem(skinStack, itemX, itemY);
                } else {
                    g.renderFakeItem(STACK_VOUCHER, itemX, itemY);
                }
            }
            case PassReward.TYPE_STICKER -> {
                ResourceLocation tex = StickerCatalog.texture(r.id);
                if (tex != null) {
                    int s = Math.max(4, size - 2);
                    UiSurface.safeBlit(g, tex, x + 1, y + 1, s, s, 0.0F, 0.0F, s, s, s, s);
                } else {
                    g.renderFakeItem(STACK_TITLE, itemX, itemY);
                }
            }
            case PassReward.TYPE_MUSICBOX -> g.renderFakeItem(STACK_MUSIC, itemX, itemY);
            case PassReward.TYPE_FACTION_CARD -> {
                ResourceLocation tex = VintageTrainTicketTheme.getFactionCardTexture(r.cardType);
                g.flush();
                VintageTrainTicketTheme.drawCardTexture(g, tex, x, y, size);
            }
            case PassReward.TYPE_SELF_SELECT_CARD -> {
                g.flush();
                VintageTrainTicketTheme.drawCardTexture(g, VintageTrainTicketTheme.CARD_TEX_SELFSELECT, x, y, size);
            }
            case PassReward.TYPE_TITLE -> {
                int color = resolveTitleColor(r.id, null);
                UiSurface.card(g, x, y + 2, size, Math.max(12, size - 4), 0xDD1A1424, color, 3);
                String tText = resolveTitleShort(r.id, null);
                String clipped = font.plainSubstrByWidth(tText, Math.max(10, size - 4));
                g.drawCenteredString(font, clipped, x + size / 2, y + (size - 8) / 2, color);
            }
            case PassReward.TYPE_COMMAND -> {
                if (r.command != null && r.command.startsWith(MailRewardGrantService.MAIL_CMD_SHARD)) {
                    g.renderFakeItem(STACK_SHARD, itemX, itemY);
                } else if (r.command != null && r.command.startsWith(MailRewardGrantService.MAIL_CMD_PASS_XP)) {
                    g.renderFakeItem(STACK_PASS_XP, itemX, itemY);
                } else if (MailRewardGrantService.MAIL_CMD_PASS_PREMIUM.equals(r.command)) {
                    if (!CinemaSculptAssets.draw(g, CinemaSculptAssets.Art.WAX_SEAL_GOLD, x, y, size, size, 0xFFFFE599)) {
                        g.renderFakeItem(STACK_VOUCHER, itemX, itemY);
                    }
                } else {
                    g.renderFakeItem(STACK_CMD, itemX, itemY);
                }
            }
            default -> g.renderFakeItem(STACK_COIN, itemX, itemY);
        }

        int displayCount = r.amount;
        boolean stackable = r.isStackableAmount();
        if (PassReward.TYPE_COMMAND.equals(r.type) && r.command != null) {
            if (r.command.startsWith(MailRewardGrantService.MAIL_CMD_SHARD)) {
                displayCount = MailRewardGrantService.parseMailSpecialAmount(r, MailRewardGrantService.MAIL_CMD_SHARD);
                stackable = true;
            } else if (r.command.startsWith(MailRewardGrantService.MAIL_CMD_PASS_XP)) {
                displayCount = MailRewardGrantService.parseMailSpecialAmount(r, MailRewardGrantService.MAIL_CMD_PASS_XP);
                stackable = true;
            }
        }
        if (showCount && stackable && displayCount > 1) {
            String cnt = "x" + displayCount;
            int cw = font.width(cnt);
            int bx = x + size - cw + 2;
            int by = y + size - 8;
            g.fill(bx - 2, by - 1, bx + cw + 1, by + 8, 0xCC0D0B14);
            g.drawString(font, cnt, bx, by, 0xFFFFF4CC, false);
        }
    }

    /** 解析人类友好的中文展示名（优先翻译与服内配置名称，绝不把裸 ID 扔给玩家）。 */
    public static String friendlyName(PassReward r, @Nullable BattlePassClientCache.AssetCatalog catalog) {
        if (r == null) return "";
        if (PassReward.TYPE_COMMAND.equals(r.type) && r.command != null) {
            if (r.command.startsWith(MailRewardGrantService.MAIL_CMD_SHARD)) {
                int amt = MailRewardGrantService.parseMailSpecialAmount(r, MailRewardGrantService.MAIL_CMD_SHARD);
                return "神话碎片 x" + amt;
            }
            if (r.command.startsWith(MailRewardGrantService.MAIL_CMD_PASS_XP)) {
                int amt = MailRewardGrantService.parseMailSpecialAmount(r, MailRewardGrantService.MAIL_CMD_PASS_XP);
                return "子夜航迹经验 +" + amt;
            }
            if (MailRewardGrantService.MAIL_CMD_PASS_PREMIUM.equals(r.command)) {
                return "解锁当期鎏金航迹";
            }
        }
        if (r.displayName != null && !r.displayName.isBlank()) {
            return r.amount > 1 && r.isStackableAmount() ? (r.displayName + " x" + r.amount) : r.displayName;
        }
        return switch (r.type == null ? "" : r.type) {
            case PassReward.TYPE_VOUCHER -> "曜金券 x" + r.amount;
            case PassReward.TYPE_COIN -> "金币 x" + r.amount;
            case PassReward.TYPE_DRAW -> "抽奖次数 x" + r.amount;
            case PassReward.TYPE_BOX -> resolveBoxName(r.id, catalog) + " x" + r.amount;
            case PassReward.TYPE_KEY -> resolveKeyName(r.id, catalog) + " x" + r.amount;
            case PassReward.TYPE_SKIN -> PassReward.skinTypeChinese(r.itemType) + "·" + r.skinName;
            case PassReward.TYPE_STICKER -> "贴纸·" + StickerCatalog.displayName(r.id).getString();
            case PassReward.TYPE_MUSICBOX -> "音乐盒·" + resolveMusicName(r.id) + (r.amount > 1 ? (" x" + r.amount) : "");
            case PassReward.TYPE_FACTION_CARD -> PassReward.factionCardLabel(r.cardType) + " x" + r.amount;
            case PassReward.TYPE_SELF_SELECT_CARD -> "自选职业卡 x" + r.amount;
            case PassReward.TYPE_TITLE -> "称号·" + resolveTitleShort(r.id, catalog);
            case PassReward.TYPE_COMMAND -> "特别指令礼";
            default -> r.label();
        };
    }

    public static int qualityAccent(PassReward r) {
        if (r == null) return SRETheme.GOLD;
        if (PassReward.TYPE_COMMAND.equals(r.type) && r.command != null) {
            if (r.command.startsWith(MailRewardGrantService.MAIL_CMD_SHARD)) return 0xFFFF66B2;
            if (r.command.startsWith(MailRewardGrantService.MAIL_CMD_PASS_XP)) return 0xFF68D6FF;
            if (MailRewardGrantService.MAIL_CMD_PASS_PREMIUM.equals(r.command)) return 0xFFF4C95D;
        }
        if (PassReward.TYPE_SKIN.equals(r.type)) {
            int col = ItemSkinManager.getColorFromName(r.itemType, r.skinName);
            if (col != -1) return col | 0xFF000000;
        }
        if (PassReward.TYPE_STICKER.equals(r.type)) {
            var st = StickerCatalog.get(r.id);
            if (st != null) return st.accent() | 0xFF000000;
        }
        if (PassReward.TYPE_TITLE.equals(r.type)) {
            return resolveTitleColor(r.id, null);
        }
        return r.accentColor();
    }

    public static String resolveBoxName(String boxId, @Nullable BattlePassClientCache.AssetCatalog catalog) {
        if (boxId == null || boxId.isBlank()) return "箱子";
        if (catalog != null && catalog.boxNames().containsKey(boxId)) {
            return catalog.boxNames().get(boxId);
        }
        try {
            CS2BoxConfig cfg = CS2BoxManager.getInstance().getBox(boxId);
            if (cfg != null && cfg.getBoxName() != null && !cfg.getBoxName().isBlank()) {
                return cfg.getBoxName();
            }
        } catch (Exception ignored) {
        }
        return boxId;
    }

    public static String resolveKeyName(String keyId, @Nullable BattlePassClientCache.AssetCatalog catalog) {
        if (keyId == null || keyId.isBlank()) return "钥匙";
        String base = keyId.endsWith("_key") ? keyId.substring(0, keyId.length() - 4) : keyId;
        String boxName = resolveBoxName(base, catalog);
        return boxName.equals(base) ? (keyId + "钥匙") : (boxName + "钥匙");
    }

    public static String resolveMusicName(String id) {
        MusicBox box = MusicBoxRegistry.get(id);
        return box != null ? box.displayName().getString() : (id == null ? "" : id);
    }

    public static String resolveTitleShort(String id, @Nullable BattlePassClientCache.AssetCatalog catalog) {
        if (id == null || id.isBlank()) return "称号";
        SpecialTitle sp = SpecialTitles.get(id);
        if (sp != null) return sp.asTitle().displayText();
        Title cached = TitleClientCache.get(id);
        if (cached != null) return cached.displayText();
        if (catalog != null && catalog.titleNames().containsKey(id)) {
            return catalog.titleNames().get(id);
        }
        return id;
    }

    public static int resolveTitleColor(String id, @Nullable BattlePassClientCache.AssetCatalog catalog) {
        SpecialTitle sp = SpecialTitles.get(id);
        if (sp != null) return sp.asTitle().rgb() | 0xFF000000;
        Title cached = TitleClientCache.get(id);
        if (cached != null) return cached.rgb() | 0xFF000000;
        if (catalog != null && catalog.titleColors().containsKey(id)) {
            return catalog.titleColors().get(id) | 0xFF000000;
        }
        return 0xFFF0D078;
    }

    public static boolean matchesSearch(String haystack, String query) {
        if (query == null || query.isBlank()) return true;
        if (haystack == null) return false;
        return haystack.toLowerCase(Locale.ROOT).contains(query.trim().toLowerCase(Locale.ROOT));
    }
}
