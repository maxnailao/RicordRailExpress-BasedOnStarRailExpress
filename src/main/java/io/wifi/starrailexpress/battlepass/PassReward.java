package io.wifi.starrailexpress.battlepass;

import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;

import java.util.List;
import java.util.Locale;

/**
 * 赛季通行证统一奖励条目（12 类资产，服务端/客户端共用，无客户端类依赖）。
 * <p>
 * <b>重要约束</b>：神话碎片（{@code shard}）定位为极度稀缺资产，严格禁止在通行证中配置或发放。
 */
public final class PassReward {
    public static final String TYPE_COIN = "coin";
    public static final String TYPE_VOUCHER = "voucher";
    public static final String TYPE_DRAW = "draw";
    public static final String TYPE_BOX = "box";
    public static final String TYPE_KEY = "key";
    public static final String TYPE_SKIN = "skin";
    public static final String TYPE_STICKER = "sticker";
    public static final String TYPE_MUSICBOX = "musicbox";
    public static final String TYPE_FACTION_CARD = "faction_card";
    public static final String TYPE_SELF_SELECT_CARD = "self_select_card";
    public static final String TYPE_TITLE = "title";
    public static final String TYPE_COMMAND = "command";

    public static final List<String> ALL_TYPES = List.of(
            TYPE_VOUCHER, TYPE_COIN, TYPE_DRAW,
            TYPE_SKIN, TYPE_BOX, TYPE_KEY, TYPE_STICKER, TYPE_MUSICBOX,
            TYPE_FACTION_CARD, TYPE_SELF_SELECT_CARD, TYPE_TITLE, TYPE_COMMAND
    );

    public String type = TYPE_COIN;
    /** 数量（适用于货币/箱子/钥匙/音乐盒/职业卡等，默认 1） */
    public int amount = 1;
    /** 资产 ID（箱子/钥匙/贴纸/音乐盒/称号） */
    public String id = "";
    /** 皮肤物品类型（如 revolver / knife / hat / back / bat / grenade） */
    public String itemType = "";
    /** 皮肤名称 ID */
    public String skinName = "";
    /** 阵营卡类型键（killer / civilian / neutral / neutral_for_killer） */
    public String cardType = "";
    /** 自定义指令（支持 {player} / {uuid} 占位符） */
    public String command = "";
    /** 可选的自定义展示名称 */
    public String displayName = "";
    /** 重复拥有（贴纸/称号/皮肤可选）时的折算金币补偿 */
    public int fallbackCoins = 0;
    /** 重复拥有时的折算曜金券补偿 */
    public int fallbackVouchers = 0;

    public PassReward() {
    }

    public static PassReward coin(int amount) {
        PassReward r = new PassReward();
        r.type = TYPE_COIN;
        r.amount = Math.max(1, amount);
        return r;
    }

    public static PassReward voucher(int amount) {
        PassReward r = new PassReward();
        r.type = TYPE_VOUCHER;
        r.amount = Math.max(1, amount);
        return r;
    }

    public static PassReward draw(int amount) {
        PassReward r = new PassReward();
        r.type = TYPE_DRAW;
        r.amount = Math.max(1, amount);
        return r;
    }

    public static PassReward box(String id, int amount) {
        PassReward r = new PassReward();
        r.type = TYPE_BOX;
        r.id = safe(id);
        r.amount = Math.max(1, amount);
        return r;
    }

    public static PassReward key(String id, int amount) {
        PassReward r = new PassReward();
        r.type = TYPE_KEY;
        r.id = safe(id);
        r.amount = Math.max(1, amount);
        return r;
    }

    public static PassReward skin(String itemType, String skinName) {
        PassReward r = new PassReward();
        r.type = TYPE_SKIN;
        r.itemType = safe(itemType);
        r.skinName = safe(skinName);
        r.amount = 1;
        return r;
    }

    public static PassReward sticker(String id, int fallbackCoins) {
        PassReward r = new PassReward();
        r.type = TYPE_STICKER;
        r.id = safe(id);
        r.amount = 1;
        r.fallbackCoins = Math.max(0, fallbackCoins);
        return r;
    }

    public static PassReward musicbox(String id, int amount) {
        PassReward r = new PassReward();
        r.type = TYPE_MUSICBOX;
        r.id = safe(id);
        r.amount = Math.max(1, amount);
        return r;
    }

    public static PassReward factionCard(FactionCardType cardType, int amount) {
        PassReward r = new PassReward();
        r.type = TYPE_FACTION_CARD;
        r.cardType = cardType == null ? "civilian" : cardType.questKey;
        r.amount = Math.max(1, amount);
        return r;
    }

    public static PassReward selfSelectCard(int amount) {
        PassReward r = new PassReward();
        r.type = TYPE_SELF_SELECT_CARD;
        r.amount = Math.max(1, amount);
        return r;
    }

    public static PassReward title(String id, int fallbackCoins) {
        PassReward r = new PassReward();
        r.type = TYPE_TITLE;
        r.id = safe(id);
        r.amount = 1;
        r.fallbackCoins = Math.max(0, fallbackCoins);
        return r;
    }

    public static PassReward command(String cmd, String displayName) {
        PassReward r = new PassReward();
        r.type = TYPE_COMMAND;
        r.command = safe(cmd);
        r.displayName = safe(displayName);
        r.amount = 1;
        return r;
    }

    public PassReward normalized() {
        type = type == null ? TYPE_COIN : type.trim().toLowerCase(Locale.ROOT);
        if (amount <= 0) amount = 1;
        id = safe(id);
        itemType = safe(itemType).toLowerCase(Locale.ROOT);
        skinName = safe(skinName);
        cardType = safe(cardType).toLowerCase(Locale.ROOT);
        command = safe(command);
        displayName = safe(displayName);
        if (fallbackCoins < 0) fallbackCoins = 0;
        if (fallbackVouchers < 0) fallbackVouchers = 0;
        return this;
    }

    public PassReward copy() {
        PassReward c = new PassReward();
        c.type = this.type;
        c.amount = this.amount;
        c.id = this.id;
        c.itemType = this.itemType;
        c.skinName = this.skinName;
        c.cardType = this.cardType;
        c.command = this.command;
        c.displayName = this.displayName;
        c.fallbackCoins = this.fallbackCoins;
        c.fallbackVouchers = this.fallbackVouchers;
        return c.normalized();
    }

    /** 基础结构合法性校验，返回 null 表示通过，否则返回中文错误原因。 */
    public String validate() {
        normalized();
        if ("shard".equals(type) || "mythic_shard".equals(type) || "mythic_shards".equals(type)) {
            return "神话碎片为极度稀缺资产，禁止在子夜航迹中配置或发放";
        }
        if (!ALL_TYPES.contains(type)) {
            return "未知奖励类型: " + type;
        }
        return switch (type) {
            case TYPE_BOX -> {
                if (id.isEmpty()) yield "奖励类型 box 缺少资产 id";
                if (!org.agmas.noellesroles.cs2.crate.CrateRegistry.isValidBoxId(id)) {
                    yield "未知或已废弃的箱子 id: " + id;
                }
                yield null;
            }
            case TYPE_KEY -> {
                if (id.isEmpty()) yield "奖励类型 key 缺少资产 id";
                if (!org.agmas.noellesroles.cs2.crate.CrateRegistry.isValidKeyId(id)) {
                    yield "未知或已废弃的钥匙 id: " + id;
                }
                yield null;
            }
            case TYPE_STICKER, TYPE_MUSICBOX, TYPE_TITLE ->
                    id.isEmpty() ? ("奖励类型 " + type + " 缺少资产 id") : null;
            case TYPE_SKIN ->
                    (itemType.isEmpty() || skinName.isEmpty()) ? "皮肤奖励必须同时填写 itemType 与 skinName" : null;
            case TYPE_FACTION_CARD ->
                    FactionCardType.fromString(cardType) == FactionCardType.NONE
                            ? ("无效的阵营卡类型: " + cardType) : null;
            case TYPE_COMMAND -> {
                if (command.isEmpty()) yield "自定义指令奖励缺少 command";
                if (command.startsWith("@mail:") || command.toLowerCase(Locale.ROOT).contains("shard")) {
                    yield "神话碎片及邮件专属指令禁止配置在子夜航迹中";
                }
                yield null;
            }
            default -> null;
        };
    }

    /** 生成简短可读中文标签（用于 UI 槽位、邮件清单与聊天提示）。 */
    public String label() {
        if (displayName != null && !displayName.isBlank()) {
            return amount > 1 && isStackableAmount() ? (displayName + " x" + amount) : displayName;
        }
        return switch (type == null ? "" : type) {
            case TYPE_COIN -> "金币 x" + amount;
            case TYPE_VOUCHER -> "曜金券 x" + amount;
            case TYPE_DRAW -> "抽奖 x" + amount;
            case TYPE_BOX -> (org.agmas.noellesroles.cs2.crate.CrateRegistry.isValidBoxId(id)
                    ? org.agmas.noellesroles.cs2.crate.CrateRegistry.boxDisplayName(id)
                    : "箱子[" + id + "]") + " x" + amount;
            case TYPE_KEY -> (org.agmas.noellesroles.cs2.crate.CrateRegistry.isValidKeyId(id)
                    ? org.agmas.noellesroles.cs2.crate.CrateRegistry.keyDisplayName(id)
                    : "钥匙[" + id + "]") + " x" + amount;
            case TYPE_SKIN -> skinName + " (" + skinTypeChinese(itemType) + ")";
            case TYPE_STICKER -> "贴纸[" + id + "]";
            case TYPE_MUSICBOX -> "音乐盒[" + id + "] x" + amount;
            case TYPE_FACTION_CARD -> factionCardLabel(cardType) + " x" + amount;
            case TYPE_SELF_SELECT_CARD -> "自选职业卡 x" + amount;
            case TYPE_TITLE -> "称号[" + id + "]";
            case TYPE_COMMAND -> "特别指令礼";
            default -> "奖励 x" + amount;
        };
    }

    /** 简短类型中文名（供界面分类着色与编辑器下拉）。 */
    public static String typeChineseName(String type) {
        return switch (type == null ? "" : type) {
            case TYPE_COIN -> "场外金币";
            case TYPE_VOUCHER -> "曜金券";
            case TYPE_DRAW -> "抽奖次数";
            case TYPE_BOX -> "典藏箱子";
            case TYPE_KEY -> "箱子钥匙";
            case TYPE_SKIN -> "外观皮肤";
            case TYPE_STICKER -> "武器贴纸";
            case TYPE_MUSICBOX -> "音乐盒";
            case TYPE_FACTION_CARD -> "阵营职业卡";
            case TYPE_SELF_SELECT_CARD -> "自选职业卡";
            case TYPE_TITLE -> "玩家称号";
            case TYPE_COMMAND -> "自定义指令";
            default -> "未知";
        };
    }

    public static String skinTypeChinese(String itemType) {
        return switch (itemType == null ? "" : itemType.toLowerCase(Locale.ROOT)) {
            case "revolver" -> "左轮";
            case "knife" -> "小刀";
            case "bat" -> "球棒";
            case "grenade" -> "手雷";
            case "hat" -> "帽子";
            case "back" -> "背饰";
            case "bow" -> "弓";
            case "crossbow" -> "弩";
            default -> itemType == null ? "外观" : itemType;
        };
    }

    /** 对应推荐强调色（ARGB，契合月夜曜石黄铜色盘）。 */
    public int accentColor() {
        return switch (type == null ? "" : type) {
            case TYPE_VOUCHER -> 0xFFF4C95D;
            case TYPE_COIN -> 0xFFE5B454;
            case TYPE_DRAW -> 0xFFB88CFF;
            case TYPE_BOX, TYPE_KEY -> 0xFF68B6E8;
            case TYPE_SKIN -> 0xFFFF9654;
            case TYPE_STICKER, TYPE_MUSICBOX -> 0xFF6CD6A4;
            case TYPE_FACTION_CARD -> 0xFFD86B6B;
            case TYPE_SELF_SELECT_CARD -> 0xFFE3A84B;
            case TYPE_TITLE -> 0xFFF0D078;
            case TYPE_COMMAND -> 0xFFAAB8D0;
            default -> 0xFFD4AF37;
        };
    }

    public boolean isStackableAmount() {
        return switch (type == null ? "" : type) {
            case TYPE_COIN, TYPE_VOUCHER, TYPE_DRAW,
                    TYPE_BOX, TYPE_KEY, TYPE_MUSICBOX, TYPE_FACTION_CARD, TYPE_SELF_SELECT_CARD -> true;
            default -> false;
        };
    }

    public static String factionCardLabel(String key) {
        FactionCardType t = FactionCardType.fromString(key);
        return switch (t) {
            case KILLER -> "杀手卡";
            case CIVILIAN -> "平民卡";
            case NEUTRAL -> "中立卡";
            case NEUTRAL_FOR_KILLER -> "杀手中立卡";
            default -> "阵营卡";
        };
    }

    private static String safe(String s) {
        return s == null ? "" : s.trim();
    }
}
