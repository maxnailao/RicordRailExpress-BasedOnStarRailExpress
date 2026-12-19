package org.agmas.noellesroles.commands;

import io.wifi.starrailexpress.network.packet.CustomParticleS2CPayload;
import org.agmas.noellesroles.game.roles.neutral.corruptcop.CorruptionTracker;
import org.agmas.noellesroles.packet.CorruptCopSpawnS2CPacket;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.game.transition.RoleTransitionPayload;
import org.agmas.noellesroles.game.transition.RoleTransitionRules;
import org.agmas.noellesroles.game.transition.RoleTransitionTheme;
import org.agmas.noellesroles.game.transition.RoleTransitionTier;
import org.agmas.noellesroles.role.ModRoles;

import java.util.List;

public final class RoleTransitionPreviewCommand {
    private RoleTransitionPreviewCommand() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(Commands.literal("role_transition_preview")
                    .requires(source -> source.hasPermission(2))
                    .then(Commands.literal("corrupt_cop")
                            .then(Commands.literal("self").executes(ctx -> cop(ctx, true, false, false))
                                    .then(Commands.literal("injustice").executes(ctx -> cop(ctx, true, true, false))))
                            .then(Commands.literal("other").executes(ctx -> cop(ctx, false, false, false))
                                    .then(Commands.literal("injustice").executes(ctx -> cop(ctx, false, true, false))))
                            .then(Commands.literal("moment").executes(ctx -> cop(ctx, false, false, true))))
                    .then(Commands.argument("theme", StringArgumentType.word())
                            .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                    List.of("awakening", "corruption", "disguise", "fate", "faction"), builder))
                            .then(Commands.argument("mode", StringArgumentType.word())
                                    .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                            List.of("normal", "grand", "quick"), builder))
                                    .executes(context -> preview(context, false, false))
                                    .then(roleArgument("oldRole")
                                            .executes(context -> preview(context, true, false))
                                            .then(roleArgument("newRole")
                                                    .executes(context -> preview(context, true, true)))))));
            dispatcher.register(Commands.literal("opening_ticket_test")
                    .requires(source -> source.hasPermission(2))
                    .executes(context -> opening(context, false))
                    .then(roleArgument("roleId").executes(context -> opening(context, true))));
        });
    }

    private static RequiredArgumentBuilder<CommandSourceStack, ResourceLocation> roleArgument(String name) {
        return Commands.argument(name, ResourceLocationArgument.id())
                .suggests((context, builder) -> SharedSuggestionProvider.suggestResource(TMMRoles.ROLES.keySet(), builder));
    }

    private static int cop(CommandContext<CommandSourceStack> ctx, boolean self, boolean injustice, boolean moment)
            throws CommandSyntaxException {
        var player = ctx.getSource().getPlayerOrException();
        if (!moment) {
            if (self) {
                ServerPlayNetworking.send(player, new RoleTransitionPayload(ModRoles.SHERIFF_ID,
                        ModRoles.CORRUPT_COP_ID, ModRoles.SHERIFF_ID, RoleTransitionTheme.CORRUPTION.id(),
                        RoleTransitionTier.GRAND.id(), false, 0xC92434, true, false, false, true));
            }
            ServerPlayNetworking.send(player, new CorruptCopSpawnS2CPacket(self, injustice));
        }
        var pos = self || moment ? player.position()
                : player.position().add(player.getLookAngle().multiply(1, 0, 1).normalize().scale(4));
        var entry = CustomParticleS2CPayload.Entry.at(moment ? CorruptionTracker.PULSE : CorruptionTracker.ASCEND,
                pos.x, pos.y, pos.z, moment ? 16 : 48, player.getYRot() + (self ? 0 : 180));
        ServerPlayNetworking.send(player, new CustomParticleS2CPayload(List.of(entry)));
        return 1;
    }

    private static int preview(CommandContext<CommandSourceStack> context, boolean hasOld, boolean hasNew)
            throws CommandSyntaxException {
        var source = context.getSource();
        var player = source.getPlayerOrException();
        var theme = RoleTransitionTheme.byId(StringArgumentType.getString(context, "theme"));
        String mode = StringArgumentType.getString(context, "mode");
        boolean quick = mode.equals("quick");
        var tier = quick ? RoleTransitionTier.NORMAL : RoleTransitionTier.byId(mode);
        if (theme == null || tier == null) {
            source.sendFailure(Component.literal("主题或模式无效，请从命令补全中选择。"));
            return 0;
        }
        var oldId = hasOld ? findRole(context, "oldRole") : switch (theme) {
            case AWAKENING -> ModRoles.CLOCKMAKER_ID;
            case CORRUPTION -> ModRoles.PRE_WITCH_ID;
            case DISGUISE -> ModRoles.VETERAN.identifier();
            case FATE -> ModRoles.GAMBLER_ID;
            case FACTION -> TMMRoles.CIVILIAN.identifier();
        };
        var newId = hasNew ? findRole(context, "newRole") : switch (theme) {
            case AWAKENING -> ModRoles.BETTER_VIGILANTE.identifier();
            case CORRUPTION -> ModRoles.MAJO_ID;
            case DISGUISE -> ModRoles.IMITATOR_ID;
            case FATE -> TMMRoles.KILLER.identifier();
            case FACTION -> ModRoles.SHERIFF_ID;
        };
        if (oldId == null || newId == null) {
            return invalidRole(source);
        }
        ServerPlayNetworking.send(player, new RoleTransitionPayload(oldId, newId, oldId, theme.id(), tier.id(),
                quick, 0, false, !quick, false, true));
        return 1;
    }

    private static int opening(CommandContext<CommandSourceStack> context, boolean explicitRole)
            throws CommandSyntaxException {
        var source = context.getSource();
        var player = source.getPlayerOrException();
        var role = SREGameWorldComponent.KEY.get(player.serverLevel()).getRole(player);
        ResourceLocation id = explicitRole ? findRole(context, "roleId") : role == null
                ? ModRoles.CLOCKMAKER_ID : RoleTransitionRules.captureOldDisplayRole(player, role);
        if (id == null) {
            return invalidRole(source);
        }
        ServerPlayNetworking.send(player, RoleTransitionRules.openingTicket(id));
        return 1;
    }

    private static ResourceLocation findRole(CommandContext<CommandSourceStack> context, String name) {
        var id = ResourceLocationArgument.getId(context, name);
        if (TMMRoles.ROLES.containsKey(id)) {
            return id;
        }
        if (!ResourceLocation.DEFAULT_NAMESPACE.equals(id.getNamespace())) {
            return null;
        }
        ResourceLocation match = null;
        for (var registered : TMMRoles.ROLES.keySet()) {
            if (registered.getPath().equals(id.getPath())) {
                if (match != null) {
                    return null;
                }
                match = registered;
            }
        }
        return match;
    }

    private static int invalidRole(CommandSourceStack source) {
        source.sendFailure(Component.literal("找不到唯一匹配的职业，请从补全中选择完整职业 ID。"));
        return 0;
    }
}
