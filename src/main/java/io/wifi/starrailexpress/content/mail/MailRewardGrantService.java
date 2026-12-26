package io.wifi.starrailexpress.content.mail;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.battlepass.BattlePassDataManager;
import io.wifi.starrailexpress.battlepass.PassReward;
import io.wifi.starrailexpress.battlepass.PassRewardGrantService;
import io.wifi.starrailexpress.cca.CS2InventoryComponent;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * 邮件结构化奖励发放器（纯服务端安全，无客户端类引用）。
 * <p>
 * 复用 {@link PassRewardGrantService} 发放 12 类通行证标准资产（含职业卡仓容前置校验，不吞卡），
 * 同时支持邮件专属扩展奖励（神话碎片、子夜航迹经验、解锁鎏金航迹），绝不污染通行证自身的禁碎片红线。
 */
public final class MailRewardGrantService {
    public static final String MAIL_CMD_SHARD = "@mail:shard:";
    public static final String MAIL_CMD_PASS_XP = "@mail:pass_xp:";
    public static final String MAIL_CMD_PASS_PREMIUM = "@mail:pass_premium";

    private MailRewardGrantService() {
    }

    /** 构造邮件专属「神话碎片」奖励条目（禁止用于通行证）。 */
    public static PassReward mailShard(int amount) {
        int safe = Math.max(1, Math.min(1_000_000, amount));
        PassReward r = PassReward.command(MAIL_CMD_SHARD + safe, "神话碎片");
        r.amount = safe;
        return r;
    }

    /** 构造邮件专属「子夜航迹经验」奖励条目。 */
    public static PassReward mailPassXp(int amount) {
        int safe = Math.max(1, Math.min(1_000_000, amount));
        PassReward r = PassReward.command(MAIL_CMD_PASS_XP + safe, "子夜航迹经验");
        r.amount = safe;
        return r;
    }

    /** 构造邮件专属「解锁当期鎏金航迹」奖励条目。 */
    public static PassReward mailPassPremium() {
        PassReward r = PassReward.command(MAIL_CMD_PASS_PREMIUM, "解锁当期鎏金航迹");
        r.amount = 1;
        return r;
    }

    public static boolean isMailSpecial(PassReward r) {
        return r != null && PassReward.TYPE_COMMAND.equals(r.type)
                && r.command != null && r.command.startsWith("@mail:");
    }

    public static int parseMailSpecialAmount(PassReward r, String prefix) {
        if (r == null || r.command == null || !r.command.startsWith(prefix)) return 1;
        String tail = r.command.substring(prefix.length()).trim();
        try {
            return Math.max(1, Integer.parseInt(tail));
        } catch (NumberFormatException e) {
            return Math.max(1, r.amount);
        }
    }

    /** 校验邮件中携带的所有结构化奖励是否合法（允许邮件专属的碎片/通行证扩展项）。 */
    public static String validateForMail(PassReward raw) {
        if (raw == null) return "奖励条目为空";
        PassReward r = raw.copy();
        if (isMailSpecial(r)) {
            if (r.command.startsWith(MAIL_CMD_SHARD)) {
                int amt = parseMailSpecialAmount(r, MAIL_CMD_SHARD);
                return amt > 0 && amt <= 1_000_000 ? null : "神话碎片数量无效";
            }
            if (r.command.startsWith(MAIL_CMD_PASS_XP)) {
                int amt = parseMailSpecialAmount(r, MAIL_CMD_PASS_XP);
                return amt > 0 && amt <= 1_000_000 ? null : "航迹经验数量无效";
            }
            if (MAIL_CMD_PASS_PREMIUM.equals(r.command)) {
                return null;
            }
            return "未知邮件特供奖励: " + r.command;
        }
        return r.validate();
    }

    /** 前置校验（如职业卡与自选卡仓容上限），不通过时绝不标记邮件已领取。 */
    public static PassRewardGrantService.CheckResult canGrantAll(ServerPlayer player, List<PassReward> rewards) {
        if (player == null) return PassRewardGrantService.CheckResult.fail("玩家不存在");
        if (rewards == null || rewards.isEmpty()) return PassRewardGrantService.CheckResult.pass();
        List<PassReward> standard = new ArrayList<>();
        for (PassReward r : rewards) {
            if (r != null && !isMailSpecial(r)) {
                standard.add(r);
            }
        }
        return PassRewardGrantService.canGrantAll(player, standard);
    }

    /** 执行全量结构化奖励发放并返回可读明细。 */
    public static List<String> grantAll(ServerPlayer player, List<PassReward> rewards, String source) {
        List<String> granted = new ArrayList<>();
        if (player == null || rewards == null || rewards.isEmpty()) {
            return granted;
        }
        List<PassReward> standard = new ArrayList<>();
        List<PassReward> specials = new ArrayList<>();
        for (PassReward raw : rewards) {
            if (raw == null) continue;
            PassReward copy = raw.copy();
            if (isMailSpecial(copy)) {
                specials.add(copy);
            } else {
                standard.add(copy);
            }
        }

        if (!standard.isEmpty()) {
            granted.addAll(PassRewardGrantService.grantAll(player, standard, source));
        }

        for (PassReward sp : specials) {
            try {
                if (sp.command.startsWith(MAIL_CMD_SHARD)) {
                    int amount = parseMailSpecialAmount(sp, MAIL_CMD_SHARD);
                    CS2InventoryComponent inv = CS2InventoryComponent.KEY.get(player);
                    inv.addMythicShards(amount);
                    CS2InventoryComponent.KEY.sync(player);
                    granted.add("神话碎片 x" + amount);
                } else if (sp.command.startsWith(MAIL_CMD_PASS_XP)) {
                    int amount = parseMailSpecialAmount(sp, MAIL_CMD_PASS_XP);
                    int actual = BattlePassDataManager.addExperience(player, amount, false, "邮件奖励");
                    granted.add("子夜航迹经验 +" + (actual > 0 ? actual : amount));
                } else if (MAIL_CMD_PASS_PREMIUM.equals(sp.command)) {
                    boolean unlocked = BattlePassDataManager.grantPremiumByAdmin(player, source);
                    granted.add(unlocked ? "已解锁当期鎏金航迹" : "鎏金航迹（已拥有）");
                }
            } catch (Exception e) {
                SRE.LOGGER.warn("[Mail] Failed to grant special mail reward '{}' to {} ({})",
                        sp.command, player.getGameProfile().getName(), source, e);
            }
        }
        return granted;
    }
}
