package io.wifi.starrailexpress.content.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.network.OpenRoleRateUpScreenPayload;
import io.wifi.starrailexpress.rateup.RoleRateUpManager;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.agmas.harpymodloader.commands.argument.ModifierArgumentType;
import org.agmas.harpymodloader.commands.argument.RoleArgumentType;
import org.agmas.harpymodloader.modifiers.HMLModifiers;

public final class RoleRateUpCommand {
    private RoleRateUpCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("sre:rateup")
                .executes(ctx -> openScreen(ctx, false))
                .then(Commands.literal("view").executes(ctx -> openScreen(ctx, false)))
                .then(Commands.literal("list").executes(RoleRateUpCommand::list))
                .then(Commands.literal("edit").requires(source -> source.hasPermission(2))
                        .executes(ctx -> openScreen(ctx, true)))
                .then(Commands.literal("enable").requires(source -> source.hasPermission(2))
                        .executes(ctx -> {
                            int charaRate = RoleRateUpManager.getState().rateForRole("noellesroles:chara");
                            int res = update(ctx, () -> RoleRateUpManager.setEnabled(true), "enabled");
                            if (charaRate > 0) reactChara(ctx, "ui_rateup_up", charaRate);
                            return res;
                        }))
                .then(Commands.literal("disable").requires(source -> source.hasPermission(2))
                        .executes(ctx -> {
                            int charaRate = RoleRateUpManager.getState().rateForRole("noellesroles:chara");
                            int res = update(ctx, () -> RoleRateUpManager.setEnabled(false), "disabled");
                            if (charaRate > 0) reactChara(ctx, "ui_rateup_off", charaRate);
                            return res;
                        }))
                .then(Commands.literal("announce").requires(source -> source.hasPermission(2))
                        .then(Commands.literal("on").executes(ctx -> update(ctx,
                                () -> RoleRateUpManager.setAnnounceOnStart(true), "announce_on")))
                        .then(Commands.literal("off").executes(ctx -> update(ctx,
                                () -> RoleRateUpManager.setAnnounceOnStart(false), "announce_off"))))
                .then(Commands.literal("set").requires(source -> source.hasPermission(2))
                        .then(Commands.literal("role").then(Commands.argument("role", RoleArgumentType.create())
                                .then(Commands.argument("percent", IntegerArgumentType.integer(0, 100))
                                        .executes(ctx -> {
                                            var role = RoleArgumentType.getRole(ctx, "role");
                                            if (!RoleRateUpManager.isConfigurableRole(role)) {
                                                ctx.getSource().sendFailure(Component.translatable(
                                                        "commands.sre.rateup.ineligible"));
                                                return 0;
                                            }
                                            String roleId = role.identifier().toString();
                                            int oldRate = RoleRateUpManager.getState().rateForRole(roleId);
                                            int newRate = IntegerArgumentType.getInteger(ctx, "percent");
                                            int res = update(ctx, () -> RoleRateUpManager.setRoleRate(roleId, newRate), "updated");
                                            if ("noellesroles:chara".equals(roleId) && oldRate != newRate) {
                                                if (newRate == 100) reactChara(ctx, "ui_rateup_max");
                                                else if (newRate > oldRate) reactChara(ctx, "ui_rateup_up", newRate);
                                                else if (newRate == 0) reactChara(ctx, "ui_rateup_remove");
                                                else reactChara(ctx, "ui_rateup_down", newRate);
                                            }
                                            return res;
                                        }))))
                        .then(Commands.literal("modifier").then(Commands.argument("modifier", ModifierArgumentType.create())
                                .then(Commands.argument("percent", IntegerArgumentType.integer(0, 100))
                                        .executes(ctx -> update(ctx, () -> RoleRateUpManager.setModifierRate(
                                                ModifierArgumentType.getModifier(ctx, "modifier").identifier().toString(),
                                                IntegerArgumentType.getInteger(ctx, "percent")), "updated"))))))
                .then(Commands.literal("clear").requires(source -> source.hasPermission(2))
                        .executes(ctx -> clearWithChara(ctx, RoleRateUpManager::clearAll))
                        .then(Commands.literal("all").executes(ctx -> clearWithChara(ctx, RoleRateUpManager::clearAll)))
                        .then(Commands.literal("roles").executes(ctx -> clearWithChara(ctx, RoleRateUpManager::clearRoles)))
                        .then(Commands.literal("modifiers").executes(ctx -> update(ctx, () -> RoleRateUpManager.clearModifiers(), "updated"))))
                .then(Commands.literal("reload").requires(source -> source.hasPermission(2))
                        .executes(ctx -> result(ctx, RoleRateUpManager.reloadFromDisk(), "reloaded"))));
    }

    private static int openScreen(CommandContext<CommandSourceStack> ctx, boolean admin) throws CommandSyntaxException {
        var player = ctx.getSource().getPlayerOrException();
        RoleRateUpManager.syncTo(player);
        ServerPlayNetworking.send(player, new OpenRoleRateUpScreenPayload(admin));
        return 1;
    }

    private static int list(CommandContext<CommandSourceStack> ctx) {
        var state = RoleRateUpManager.getState();
        ctx.getSource().sendSuccess(() -> Component.translatable("commands.sre.rateup.status",
                toggle(state.enabled), toggle(state.announceOnStart)), false);
        state.roleRates.forEach((id, rate) -> {
            ResourceLocation key = ResourceLocation.tryParse(id);
            var role = key != null ? TMMRoles.ROLES.get(key) : null;
            Component label = role != null ? role.getName() : Component.literal(id);
            ctx.getSource().sendSuccess(() -> Component.translatable("commands.sre.rateup.role", label, rate), false);
        });
        state.modifierRates.forEach((id, rate) -> {
            ResourceLocation key = ResourceLocation.tryParse(id);
            var modifier = key != null
                    ? HMLModifiers.snapshot().stream().filter(m -> m.identifier().equals(key)).findFirst().orElse(null)
                    : null;
            Component label = modifier != null ? modifier.getName() : Component.literal(id);
            ctx.getSource().sendSuccess(() -> Component.translatable("commands.sre.rateup.modifier", label, rate), false);
        });
        return 1;
    }

    private static Component toggle(boolean enabled) {
        return Component.translatable(enabled ? "options.on" : "options.off");
    }

    private static int clearWithChara(CommandContext<CommandSourceStack> ctx, Runnable action) {
        boolean hadChara = RoleRateUpManager.getState().rateForRole("noellesroles:chara") > 0;
        int res = update(ctx, action, "updated");
        if (hadChara) reactChara(ctx, "ui_rateup_remove");
        return res;
    }

    private static void reactChara(CommandContext<CommandSourceStack> ctx, String key, Object... args) {
        var player = ctx.getSource().getPlayer();
        if (player != null) {
            org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets.react(player, key, args);
        }
    }

    private static int update(CommandContext<CommandSourceStack> ctx, Runnable action, String message) {
        action.run();
        return result(ctx, true, message);
    }

    private static int result(CommandContext<CommandSourceStack> ctx, boolean success, String message) {
        if (!success) {
            ctx.getSource().sendFailure(Component.translatable("commands.sre.rateup.failed"));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.translatable("commands.sre.rateup." + message), false);
        return 1;
    }
}
