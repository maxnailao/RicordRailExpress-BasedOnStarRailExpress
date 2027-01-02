package org.agmas.noellesroles.game.roles.neutral.chara;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.replay.GameReplayData;
import io.wifi.starrailexpress.api.replay.GameReplayUtils;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.utils.ReplayEventLog;
import org.jetbrains.annotations.Nullable;

/**
 * Chara / Frisk 事件回放与面向全体的回放 Meta 批注入口。
 * <p>
 * 仅使用服务端/通用安全组件 API（不引用任何客户端类），所有文本均经 {@code ReplayEventLog}
 * 或 {@code SRE.REPLAY_MANAGER.recordCustomEvent} 写入回放时间线，自动同步到聊天回放、
 * 大厅电子回放屏、结算电报轴与历史战绩。
 */
public final class CharaReplay {
    public static final String WINNING_TEAM_ID = "chara";
    private static final ResourceLocation UT_FONT = Noellesroles.id("ut_pixel");
    private static final int CRIMSON = 0xFF263E;
    private static final int GOLD = 0xFFDA69;
    private static final String KEY_PREFIX = "replay.event.chara.";
    private static final String META_PREFIX = "replay.event.chara.meta.";

    private CharaReplay() {}

    public static boolean isErasedReplay(@Nullable GameReplayData data) {
        return data != null && isErasedWinner(data.getWinningTeam());
    }

    public static boolean isErasedWinner(@Nullable String winningTeam) {
        return winningTeam != null && WINNING_TEAM_ID.equalsIgnoreCase(winningTeam);
    }

    /** 将 UT 像素字与暗红/金黄样式应用到回放 Meta 文案（服务端安全）。 */
    public static MutableComponent pixel(String key, int color, boolean bold, Object... args) {
        return Component.translatable(key, args).withStyle(style -> style.withFont(UT_FONT).withColor(color).withBold(bold));
    }

    public static MutableComponent crimsonPixel(String key, boolean bold, Object... args) {
        return pixel(key, CRIMSON, bold, args);
    }

    public static MutableComponent goldPixel(String key, Object... args) {
        return pixel(key, GOLD, false, args);
    }

    public static MutableComponent overwrittenHeader() {
        return Component.translatable("sre.replay.header").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)
                .append(" ").append(crimsonPixel("sre.replay.chara.overwritten_tag", false));
    }

    public static MutableComponent crimsonText(Component text) {
        return text.copy().withStyle(style -> style.withFont(UT_FONT).withColor(CRIMSON));
    }

    private static void recordStyled(Component component) {
        try {
            if (SRE.REPLAY_MANAGER != null) {
                SRE.REPLAY_MANAGER.recordCustomEvent(component);
            }
        } catch (RuntimeException | LinkageError t) {
            SRE.LOGGER.warn("Failed to record Chara meta replay event", t);
        }
    }

    private static Component safePlayer(Player player) {
        try {
            return ReplayEventLog.player(player);
        } catch (RuntimeException | LinkageError t) {
            return ReplayEventLog.name(player);
        }
    }

    private static Component safePlayerList(List<ServerPlayer> players) {
        MutableComponent list = Component.empty();
        for (int i = 0; i < players.size(); i++) {
            if (i > 0) list.append(Component.literal("、").withStyle(ChatFormatting.GRAY));
            list.append(safePlayer(players.get(i)));
        }
        return list;
    }

    static void cross(String action, ServerPlayer chara, Player other) {
        recordStyled(Component.translatable(KEY_PREFIX + "cross." + action, safePlayer(chara),
                safePlayer(other == null ? chara : other)));
    }

    static void conspiracyRefused(ServerPlayer conspirator, ServerPlayer chara) {
        ReplayEventLog.recordPlayers(KEY_PREFIX + "conspiracy_refused", conspirator, chara);
        recordStyled(crimsonPixel(META_PREFIX + "conspiracy_refused", false));
    }

    static void conspiracyWrongDie(ServerPlayer conspirator) {
        recordStyled(crimsonPixel(META_PREFIX + "conspiracy_wrong_die", false));
    }

    static void manipulatorBlocked(ServerPlayer controller, ServerPlayer chara) {
        ReplayEventLog.recordPlayers(KEY_PREFIX + "manipulator_blocked", controller, chara);
        recordStyled(crimsonPixel(META_PREFIX + "manipulator_blocked", false));
    }

    static void voodooRefused(ServerPlayer voodoo, ServerPlayer chara) {
        ReplayEventLog.recordPlayers(KEY_PREFIX + "voodoo_refused", voodoo, chara);
        recordStyled(crimsonPixel(META_PREFIX + "voodoo_refused", false));
    }

    static void voodooSurvived(ServerPlayer voodoo, ServerPlayer chara) {
        ReplayEventLog.recordPlayers(KEY_PREFIX + "voodoo_survived", voodoo, chara);
        recordStyled(crimsonPixel(META_PREFIX + "voodoo_survived", false));
    }

    static void recorderMeta(String kind) {
        recordStyled(crimsonPixel(META_PREFIX + "recorder_" + kind, false));
    }

    // ── 和平线（Frisk / LV 1） ──────────────────────────────────────────

    static void check(ServerPlayer owner, ServerPlayer target, boolean uneasy) {
        ReplayEventLog.recordPlayers(uneasy ? "replay.event.chara.check_uneasy" : "replay.event.chara.check_clear",
                owner, target);
    }

    static void spare(ServerPlayer owner, ServerPlayer target) {
        ReplayEventLog.recordPlayers("replay.event.chara.spare", owner, target);
    }

    static void protect(ServerPlayer owner, ServerPlayer target) {
        ReplayEventLog.recordPlayers("replay.event.chara.protect", owner, target);
    }

    static void protectSave(ServerPlayer owner, ServerPlayer target, @Nullable Player killer) {
        if (killer != null && killer != target) {
            ReplayEventLog.recordPlayers("replay.event.chara.protect_save_killer", owner, target, killer);
        } else {
            ReplayEventLog.recordPlayers("replay.event.chara.protect_save", owner, target);
        }
    }

    static void calm(ServerPlayer owner, ServerPlayer target, boolean danger) {
        ReplayEventLog.recordPlayers(danger ? "replay.event.chara.calm_danger" : "replay.event.chara.calm",
                owner, target);
    }

    static void hopeStage(ServerPlayer owner, int stage) {
        if (stage == 2) ReplayEventLog.recordPlayers("replay.event.chara.hope2", owner);
        else if (stage == 3) ReplayEventLog.recordPlayers("replay.event.chara.hope3", owner);
    }

    static void saveSuccess(ServerPlayer frisk, ServerPlayer target) {
        ReplayEventLog.recordPlayers("replay.event.chara.save_success", frisk, target);
    }

    static void saveBreak(ServerPlayer target, ServerPlayer frisk) {
        ReplayEventLog.recordPlayers("replay.event.chara.save_break", target, frisk);
    }

    static void wakeAlly(ServerPlayer rescuer, ServerPlayer pacified) {
        ReplayEventLog.recordPlayers("replay.event.chara.wake_ally", rescuer, pacified);
    }

    // ── 存档点与进食回血 ────────────────────────────────────────────────

    static void starPlace(ServerPlayer owner) {
        ReplayEventLog.recordPlayers("replay.event.chara.star_place", owner);
    }

    static void starLoad(ServerPlayer owner) {
        ReplayEventLog.recordPlayers("replay.event.chara.star_load", owner);
    }

    static void starRefuse(ServerPlayer owner, @Nullable Player killer) {
        if (killer != null && killer != owner) {
            ReplayEventLog.recordPlayers("replay.event.chara.star_refuse_killer", owner, killer);
        } else {
            ReplayEventLog.recordPlayers("replay.event.chara.star_refuse", owner);
        }
    }

    static void starCorrupt(ServerPlayer owner, @Nullable ServerPlayer breaker) {
        if (breaker != null && breaker != owner) {
            ReplayEventLog.recordPlayers("replay.event.chara.star_corrupt", breaker, owner);
        } else {
            ReplayEventLog.recordPlayers("replay.event.chara.star_corrupt_unknown", owner);
        }
    }

    static void healFood(ServerPlayer owner, ItemStack stack, int healed) {
        if (healed <= 0) return;
        Component itemName = stack == null || stack.isEmpty()
                ? Component.literal("?")
                : stack.getHoverName().copy();
        ReplayEventLog.record("replay.event.chara.heal_food", safePlayer(owner), itemName, healed);
    }

    // ── 堕落与屠杀线（Chara / LV 2 ~ LV 20） ────────────────────────────

    static void hijack(ServerPlayer owner, String outcome) {
        String key = "refugee_hijack_" + outcome;
        ReplayEventLog.recordPlayers(KEY_PREFIX + key, owner);
        recordStyled(crimsonPixel(META_PREFIX + key, false));
    }

    static void fall(ServerPlayer owner) {
        ReplayEventLog.recordPlayers("replay.event.chara.fall", owner);
        recordStyled(crimsonPixel("replay.event.chara.meta.fall", false));
    }

    static void absorb(ServerPlayer owner, @Nullable UUID bodyUuid, int level) {
        if (bodyUuid != null && SRE.REPLAY_MANAGER != null && SRE.REPLAY_MANAGER.currentReplayData != null) {
            try {
                Component victim = GameReplayUtils.getReplayPlayerDisplayText(
                        bodyUuid, SRE.REPLAY_MANAGER, SRE.REPLAY_MANAGER.currentReplayData, true);
                ReplayEventLog.record("replay.event.chara.absorb", safePlayer(owner), victim, level);
                return;
            } catch (RuntimeException | LinkageError ignored) {
            }
        }
        ReplayEventLog.record("replay.event.chara.absorb_unknown", safePlayer(owner), level);
    }

    static void levelMilestone(ServerPlayer owner, int previous, int current) {
        if (current >= 13 && previous < 13 && current < 19) {
            ReplayEventLog.recordPlayers("replay.event.chara.lv13", owner);
        } else if (current >= 7 && previous < 7 && current < 13) {
            ReplayEventLog.recordPlayers("replay.event.chara.lv7", owner);
        }
    }

    static void parry(ServerPlayer owner, Player attacker, boolean countered) {
        ReplayEventLog.recordPlayers(countered ? "replay.event.chara.parry_counter" : "replay.event.chara.parry",
                owner, attacker);
    }

    static void huntMark(ServerPlayer owner, ServerPlayer target) {
        ReplayEventLog.recordPlayers("replay.event.chara.hunt_mark", owner, target);
    }

    static void huntBounty(ServerPlayer owner, Player victim) {
        ReplayEventLog.recordPlayers("replay.event.chara.hunt_bounty", owner, victim);
    }

    static void slotBreak(ServerPlayer owner, ServerPlayer target, boolean weapon) {
        ReplayEventLog.recordPlayers(weapon ? "replay.event.chara.slot_break_weapon"
                : "replay.event.chara.slot_break_empty", owner, target);
    }

    static void eraseKill(ServerPlayer caster, List<ServerPlayer> killed, boolean single) {
        if (killed.size() == 1) ReplayEventLog.recordPlayers(single ? "replay.event.chara.erase_single_kill"
                : "replay.event.chara.erase_kill_one", caster, killed.getFirst());
        else ReplayEventLog.record("replay.event.chara.erase_kill_multi", safePlayer(caster), killed.size());
    }

    static void eraseShield(ServerPlayer caster, List<ServerPlayer> broken, boolean single) {
        ReplayEventLog.record(single ? "replay.event.chara.erase_single_shield" : "replay.event.chara.erase_shield",
                safePlayer(caster), safePlayerList(broken));
    }

    static void bellTrip(ServerPlayer reporter) {
        ReplayEventLog.recordPlayers("replay.event.chara.bell_trip", reporter);
    }

    static void bellArm(ServerPlayer caster) {
        ReplayEventLog.recordPlayers("replay.event.chara.bell_arm", caster);
    }

    static void bellCut() {
        ReplayEventLog.record("replay.event.chara.bell_cut");
        recordStyled(crimsonPixel("replay.event.chara.meta.nobody", false));
    }

    static void genocideStart(ServerPlayer owner, List<ServerPlayer> officers, int durationTicks) {
        int seconds = Math.max(1, durationTicks / 20);
        if (officers == null || officers.isEmpty()) {
            ReplayEventLog.record("replay.event.chara.genocide_start_no_judge", safePlayer(owner), seconds);
        } else {
            ReplayEventLog.record("replay.event.chara.genocide_start",
                    safePlayer(owner), safePlayerList(officers), seconds);
        }
    }

    static void judgeMiss(ServerPlayer judge, Player attacker) {
        ReplayEventLog.recordPlayers("replay.event.chara.judge_miss", judge, attacker);
    }

    static void judgeShield(ServerPlayer judge, Player attacker) {
        ReplayEventLog.recordPlayers("replay.event.chara.judge_shield", judge, attacker);
    }

    static void judgeFell(ServerPlayer judge, int bonusSeconds) {
        if (bonusSeconds > 0) {
            ReplayEventLog.record("replay.event.chara.judge_fell_bonus", safePlayer(judge), bonusSeconds);
        } else {
            ReplayEventLog.recordPlayers("replay.event.chara.judge_fell", judge);
        }
    }

    static void genocideRewind(ServerPlayer owner, boolean timeout) {
        ReplayEventLog.recordPlayers(KEY_PREFIX + (timeout ? "genocide_rewind_timeout" : "genocide_rewind_repel"), owner);
        recordStyled(crimsonPixel(META_PREFIX + "genocide_rewind", false));
    }

    static void genocideTimeout(ServerPlayer owner) {
        ReplayEventLog.recordPlayers("replay.event.chara.genocide_timeout", owner);
    }

    static void eraseChoice(ServerPlayer owner) {
        ReplayEventLog.recordPlayers("replay.event.chara.erase_choice", owner);
    }

    static void eraseDone(@Nullable ServerPlayer owner) {
        if (owner != null) {
            ReplayEventLog.recordPlayers("replay.event.chara.erase_done", owner);
        }
        recordStyled(crimsonPixel("replay.event.chara.meta.erase_slash", true));
    }

    /**
     * 对局结算前写入时间线尾部的 Meta 批注（面向全体玩家）。
     *
     * @return 是否写入了批注
     */
    static boolean recordRoundMetaNote(ServerLevel level, CharaRoleData data, boolean erased, boolean peace) {
        if (erased) {
            int variant = Math.floorMod((int) (level.getGameTime() ^ System.currentTimeMillis()), 3);
            recordStyled(crimsonPixel("replay.event.chara.meta.end_erased." + variant, false));
            return true;
        }
        if (peace) {
            if (data.soulless) {
                recordStyled(crimsonPixel("replay.event.chara.meta.end_soulless_peace", false));
            } else {
                recordStyled(goldPixel("replay.event.chara.meta.end_peace"));
            }
            return true;
        }
        if (data.timeoutLoss || data.judgeLoss) {
            recordStyled(crimsonPixel("replay.event.chara.meta.end_judge_loss", false));
            return true;
        }
        return false;
    }

    // ── 结算电报轴分级（高光筛选，避免刷屏挤占 40 条电报上限） ─────────

    /**
     * 若自定义回放事件属于应当登上结算电报轴的 Chara 关键事件或 Meta 批注，
     * 返回对应的电报事件类型标识；否则返回 {@code null}。
     */
    @Nullable
    public static String classifyForSettlement(@Nullable Component text) {
        if (text == null || !(text.getContents() instanceof TranslatableContents tc)) {
            return null;
        }
        String key = tc.getKey();
        if (key == null || !key.startsWith(KEY_PREFIX)) {
            return null;
        }
        if (key.startsWith(META_PREFIX)) {
            if ("replay.event.chara.meta.end_peace".equals(key)) return "CHARA_META_PEACE";
            if ("replay.event.chara.meta.erase_slash".equals(key)) return "CHARA_ERASE";
            return "CHARA_META";
        }
        if (key.startsWith(KEY_PREFIX + "cross.wanghun_")) return "CHARA_EVENT";
        return switch (key.substring(KEY_PREFIX.length())) {
            case "erase_choice", "erase_done", "refugee_hijack_erase" -> "CHARA_ERASE";
            case "fall", "lv7", "lv13", "parry_counter", "bell_cut",
                    "slot_break_weapon", "erase_single_kill", "erase_kill_one", "erase_kill_multi", "bell_trip",
                    "genocide_start", "genocide_start_no_judge", "refugee_hijack_start",
                    "judge_fell", "judge_fell_bonus" -> "CHARA_GENOCIDE";
            case "hope3", "protect_save", "protect_save_killer", "save_success" -> "CHARA_PEACE";
            case "save_break", "wake_ally", "star_refuse", "star_refuse_killer",
                    "star_corrupt", "star_corrupt_unknown", "judge_miss", "genocide_timeout",
                    "conspiracy_refused", "manipulator_blocked", "voodoo_refused", "voodoo_survived",
                    "genocide_rewind_repel", "genocide_rewind_timeout",
                    "refugee_hijack_repel", "refugee_hijack_timeout",
                    "cross.cowboy_justice", "cross.cowboy_justice_hit", "cross.cowboy_justice_kill", "cross.cowboy_justice_miss",
                    "cross.orange_counter", "cross.orange_kill", "cross.orange_still", "cross.orange_whiff",
                    "cross.green_block", "cross.green_tray_smash",
                    "cross.purple_persist",
                    "cross.cyan_dodge", "cross.cyan_stab", "cross.cyan_kill", "cross.cyan_flinch", "cross.cyan_whiff",
                    "cross.souls_echo" -> "CHARA_EVENT";
            default -> null;
        };
    }
}
