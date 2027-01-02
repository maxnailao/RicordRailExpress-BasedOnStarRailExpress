package io.wifi.starrailexpress.content.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.backpack.BackpackManager;
import io.wifi.starrailexpress.progression.ProgressionDataManager;
import io.wifi.starrailexpress.progression.ProgressionState;
import io.wifi.starrailexpress.progression.SelfSelectClaimService;
import io.wifi.starrailexpress.progression.SelfSelectGate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.SREDisableManager;

public final class ProgressionCommand {
    private ProgressionCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("sre:pass")
                .then(Commands.literal("activate")
                        .then(Commands.argument("type", StringArgumentType.word())
                                .executes(context -> activate(
                                        context.getSource().getPlayerOrException(),
                                        StringArgumentType.getString(context, "type"),
                                        null))
                                .then(Commands.argument("role", StringArgumentType.greedyString())
                                        .executes(context -> activate(
                                                context.getSource().getPlayerOrException(),
                                                StringArgumentType.getString(context, "type"),
                                                StringArgumentType.getString(context, "role"))))))
                .then(Commands.literal("selfselect")
                        .then(Commands.argument("role", StringArgumentType.greedyString())
                                .executes(context -> selfSelect(
                                        context.getSource().getPlayerOrException(),
                                        StringArgumentType.getString(context, "role")))))
                // 职业卡界面「再次点击取消使用」走这里：撤销占位并退卡
                .then(Commands.literal("cancel")
                        .then(Commands.argument("type", StringArgumentType.word())
                                .executes(context -> cancel(
                                        context.getSource().getPlayerOrException(),
                                        StringArgumentType.getString(context, "type"))))));
    }

    private static int cancel(ServerPlayer player, String rawType) {
        if ("selfselect".equalsIgnoreCase(rawType) || "self_select".equalsIgnoreCase(rawType)) {
            if (io.wifi.starrailexpress.progression.PendingRoleCards.cancelSelfSelect(player)) {
                return 1;
            }
            player.displayClientMessage(Component.translatable("message.sre.pass.nothing_to_cancel"), true);
            return 0;
        }
        ProgressionState.FactionCardType type = ProgressionState.FactionCardType.fromString(rawType);
        if (type != ProgressionState.FactionCardType.NONE
                && io.wifi.starrailexpress.progression.PendingRoleCards.cancelFaction(player, type)) {
            return 1;
        }
        player.displayClientMessage(Component.translatable("message.sre.pass.nothing_to_cancel"), true);
        return 0;
    }

    /**
     * 使用职业卡。
     *
     * <p>平民卡可以带第二个参数指定具体平民职业（如 {@code sre:pass activate civilian doctor}）；
     * 其它卡忽略职业参数。
     */
    private static int activate(ServerPlayer player, String rawType, String rawRole) {
        ProgressionState.FactionCardType type = ProgressionState.FactionCardType.fromString(rawType);
        if (type == ProgressionState.FactionCardType.NONE) {
            player.displayClientMessage(Component.translatable("message.sre.pass.faction.assign_failed"), true);
            return 0;
        }
        SRERole civilianRole = null;
        if (rawRole != null && !rawRole.isBlank()) {
            if (type != ProgressionState.FactionCardType.CIVILIAN) {
                player.displayClientMessage(
                        Component.translatable("message.sre.pass.faction.role_only_civilian"), true);
                return 0;
            }
            ResourceLocation roleId = ResourceLocation.tryParse(rawRole);
            civilianRole = roleId == null ? null : TMMRoles.getRole(roleId);
            if (civilianRole == null) {
                player.displayClientMessage(Component.translatable("message.sre.pass.selfselect_failed"), true);
                return 0;
            }
            if (!io.wifi.starrailexpress.progression.PendingRoleCards.matchesFaction(civilianRole,
                    ProgressionState.FactionCardType.CIVILIAN)) {
                player.displayClientMessage(
                        Component.translatable("message.sre.pass.faction.civilian_wrong_role",
                                Harpymodloader.getRoleName(civilianRole)),
                        false);
                return 0;
            }
            if (SREDisableManager.isRoleDisabled(civilianRole)) {
                player.displayClientMessage(
                        Component.translatable("message.sre.pass.faction.civilian_role_disabled",
                                Harpymodloader.getRoleName(civilianRole)),
                        false);
                return 0;
            }
            SelfSelectGate.Deny deny = SelfSelectGate.check(civilianRole,
                    SelfSelectClaimService.currentPlayers(player));
            if (deny != SelfSelectGate.Deny.NONE) {
                player.displayClientMessage(
                        Component.translatable("message.sre.pass.faction.civilian_role_unavailable",
                                Harpymodloader.getRoleName(civilianRole),
                                SelfSelectGate.describeRequirement(civilianRole)),
                        false);
                return 0;
            }
        }
        if (!ProgressionDataManager.activateFactionCard(player, type, civilianRole)) {
            player.displayClientMessage(Component.translatable("message.sre.pass.faction.assign_failed"), true);
            return 0;
        }
        return 1;
    }

    private static int selfSelect(ServerPlayer player, String rawRole) {
        ResourceLocation roleId = ResourceLocation.tryParse(rawRole);
        SRERole role = roleId == null ? null : TMMRoles.getRole(roleId);
        // 本局被禁用的职业不可用自选卡（客户端已置灰并拦截，这里再挡一次防手打命令绕过）
        if (role != null && SREDisableManager.isRoleDisabled(role)) {
            player.displayClientMessage(
                    Component.translatable("message.sre.pass.selfselect_role_disabled",
                            Harpymodloader.getRoleName(role)),
                    true);
            return 0;
        }
        if (role == null) {
            player.displayClientMessage(Component.translatable("message.sre.pass.selfselect_failed"), true);
            return 0;
        }

        // 占位规则统一在 SelfSelectClaimService 里（人数门槛 / 先到先得 / 失败退还）
        SelfSelectClaimService.Result result = SelfSelectClaimService.claim(player, role);
        switch (result) {
            case OK -> {
                player.displayClientMessage(
                        Component.literal("已使用自选职业卡，本局职业锁定为：")
                                .append(Harpymodloader.getRoleName(role)),
                        true);
                // 绑定职业（毒师→医生、悍匪→钳工、迪奥→承太郎…）由角色分配阶段补入
                var companions = SelfSelectGate.companionsOf(role);
                if (!companions.isEmpty()) {
                    var names = companions.stream()
                            .map(c -> Harpymodloader.getRoleName(c).getString())
                            .collect(java.util.stream.Collectors.joining("、"));
                    player.displayClientMessage(
                            Component.literal("本局将同时生成绑定职业：").append(names), true);
                }
                return 1;
            }
            case SLOT_FULL -> {
                // 不生效且**没有扣卡**（等于返还自选卡）。
                //
                // ★ 只提示本人，不广播：广播会把"谁想选什么职业"告诉全服
                //   （围观者能据此推断阵营/战术），而他自己只是翻界面点了一下，
                //   没必要惊动所有人。
                // ★ 用聊天栏（false）而不是 actionbar（true）：actionbar 一闪而过，
                //   被挡的人容易漏看，反而以为卡被吃了。
                player.displayClientMessage(
                        Component.translatable("message.sre.pass.selfselect_claimed_self",
                                Harpymodloader.getRoleName(role),
                                Harpymodloader.getRoleCapacity(role)),
                        false);
                return 0;
            }
            case PLAYER_COUNT -> {
                // 人数不够：该职业本来就不该在这一局出现，自选同样拦下（不扣卡）
                player.displayClientMessage(
                        Component.translatable("message.sre.pass.selfselect_player_count",
                                Harpymodloader.getRoleName(role),
                                SelfSelectGate.describeRequirement(role),
                                SelfSelectClaimService.currentPlayers(player).size()),
                        true);
                return 0;
            }
            case WRONG_MAP -> {
                // 地图不对：特殊地图职业（雪原猎手 / 重刑犯…）只在特定地图刷新，不扣卡
                player.displayClientMessage(
                        Component.translatable("message.sre.pass.selfselect_wrong_map",
                                Harpymodloader.getRoleName(role),
                                String.valueOf(SelfSelectClaimService.currentMapName(player))),
                        true);
                return 0;
            }
            case NOT_SELECTABLE -> {
                player.displayClientMessage(
                        Component.translatable("message.sre.pass.selfselect_failed"), true);
                return 0;
            }
            case SAME_ROLE -> {
                player.displayClientMessage(
                        Component.literal("你本局已经选过这个职业了：")
                                .append(Harpymodloader.getRoleName(role)),
                        true);
                return 0;
            }
            case NO_CARD -> {
                player.displayClientMessage(Component.translatable("message.sre.pass.selfselect_failed"), true);
                return 0;
            }
            case DAILY_LIMIT -> {
                // 今天的自选卡额度用完了：卡没扣，未生效的对局不会计入次数
                int limit = Math.max(0, io.wifi.starrailexpress.backpack.BackpackManager.getEffectiveSelfSelectLimit(player));
                String reasonText = limit == 0
                        ? "§c你当前被禁止使用自选职业卡（0/0 次），尝试选择「"
                        : ("§c今日自选职业卡使用次数已达上限（" + limit + "/" + limit
                                + " 次，未生效对局不计次），尝试选择「");
                player.displayClientMessage(
                        Component.literal(reasonText)
                                .append(Harpymodloader.getRoleName(role))
                                .append(Component.literal("§c」未消耗卡片。")),
                        false);
                return 0;
            }
            case ROUND_LOCKED -> {
                player.displayClientMessage(
                        Component.literal("§c当前对局正在结算已选职业卡，请稍候再操作（卡片未消耗）。"),
                        false);
                return 0;
            }
            case OPPOSING_ROLE -> {
                // 场上有人已自选了互斥角色：不扣卡，聊天框提示
                // （和 SLOT_FULL 一样用聊天栏而不是 actionbar，避免一闪而过）
                player.displayClientMessage(
                        Component.translatable("message.sre.pass.selfselect_opposing",
                                Harpymodloader.getRoleName(role)),
                        false);
                return 0;
            }
            case FACTION_PENDING -> {
                // 本局已经用了职业卡（含平民卡指定职业）：不扣卡
                player.displayClientMessage(
                        Component.translatable("message.sre.pass.selfselect_faction_conflict"),
                        false);
                return 0;
            }
            case ROLE_DISABLED -> {
                player.displayClientMessage(
                        Component.translatable("message.sre.pass.selfselect_role_disabled",
                                Harpymodloader.getRoleName(role)),
                        false);
                return 0;
            }
            default -> {
                return 0;
            }
        }
    }
}
