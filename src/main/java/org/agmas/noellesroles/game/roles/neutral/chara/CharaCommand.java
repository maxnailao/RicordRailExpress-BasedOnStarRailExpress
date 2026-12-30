package org.agmas.noellesroles.game.roles.neutral.chara;

import org.agmas.noellesroles.game.transition.LooseEndPreviewPayload;
import org.agmas.noellesroles.role.ModRoles;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaPackets.Scene;

import static net.minecraft.commands.Commands.*;

public final class CharaCommand {
    private CharaCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var root = literal("sre:chara");
        root.then(literal("status")
                .executes(ctx -> status(ctx.getSource(), ctx.getSource().getPlayerOrException()))
                .then(argument("player", EntityArgument.player()).requires(s -> s.hasPermission(2))
                        .executes(ctx -> status(ctx.getSource(), EntityArgument.getPlayer(ctx, "player")))));
        root.then(literal("reset_soul")
                .executes(ctx -> soul(ctx.getSource(), ctx.getSource().getPlayerOrException(), false))
                .then(argument("player", EntityArgument.player()).requires(s -> s.hasPermission(2))
                        .executes(ctx -> soul(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"), false))));
        root.then(literal("set_soul").requires(s -> s.hasPermission(2))
                .then(argument("player", EntityArgument.player()).then(argument("value", BoolArgumentType.bool())
                        .executes(ctx -> soul(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"),
                                BoolArgumentType.getBool(ctx, "value"))))));
        root.then(literal("set_lv").requires(s -> s.hasPermission(2))
                .then(argument("player", EntityArgument.player()).then(argument("lv", IntegerArgumentType.integer(1, 20))
                        .executes(ctx -> change(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"),
                                IntegerArgumentType.getInteger(ctx, "lv"))))));
        root.then(literal("set_hope").requires(source -> source.hasPermission(2))
                .then(argument("player", EntityArgument.player()).then(argument("stage", IntegerArgumentType.integer(1, 3))
                        .executes(ctx -> {
                            var player = EntityArgument.getPlayer(ctx, "player");
                            if (!CharaRole.human(player) || !GameUtils.isPlayerAliveAndSurvival(player)) return 0;
                            CharaRole.data(player).setHope(player, IntegerArgumentType.getInteger(ctx, "stage"));
                            return status(ctx.getSource(), player);
                        }))));
        root.then(literal("pacify").requires(source -> source.hasPermission(2))
                .then(argument("player", EntityArgument.player()).executes(ctx -> {
                    var target = EntityArgument.getPlayer(ctx, "player");
                    return CharaMeta.pacify(target.serverLevel(), target, null) ? 1 : 0;
                })));
        var preview = literal("preview").requires(source -> source.hasPermission(2));
        preview.then(literal("genocide_rewind").executes(ctx -> {
            var player = ctx.getSource().getPlayerOrException();
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player, CharaPackets.rewind("repel", 142, 218));
            return 1;
        }));
        preview.then(literal("refugee_hijack").executes(ctx -> {
            var player = ctx.getSource().getPlayerOrException();
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player,
                    new LooseEndPreviewPayload(6000, io.wifi.starrailexpress.api.TMMRoles.CIVILIAN.identifier(),
                            ModRoles.CHARA.identifier(), true));
            return 1;
        }));
        root.then(literal("force_hijack").requires(s -> s.hasPermission(2))
                .executes(ctx -> forceHijack(ctx.getSource(), ctx.getSource().getPlayerOrException()))
                .then(argument("player", EntityArgument.player()).executes(ctx ->
                        forceHijack(ctx.getSource(), EntityArgument.getPlayer(ctx, "player")))));
        preview.then(literal("dialogue").executes(ctx -> {
            var player = ctx.getSource().getPlayerOrException();
            CharaPackets.say(player, "preview");
            return 1;
        }));
        for (Scene scene : new Scene[]{Scene.CONTRACT, Scene.REFUSE, Scene.LOAD, Scene.PACIFIST_SOULLESS}) {
            preview.then(literal(scene.name().toLowerCase(java.util.Locale.ROOT)).executes(ctx -> {
                CharaPackets.play(ctx.getSource().getPlayerOrException(), scene);
                return 1;
            }));
        }
        for (String name : java.util.List.of("slash", "block", "miss", "mercy")) {
            preview.then(literal(name).executes(ctx -> {
                var player = ctx.getSource().getPlayerOrException();
                var type = switch (name) {
                    case "slash" -> CharaPackets.FxType.KNIFE_CRIT;
                    case "block" -> CharaPackets.FxType.BLOCK;
                    case "miss" -> CharaPackets.FxType.MISS;
                    default -> CharaPackets.FxType.REFUSE_3D;
                };
                CharaPackets.sendFx(player,
                        new CharaPackets.WorldFx(type, player.getEyePosition().add(player.getLookAngle().scale(3))));
                return 1;
            }));
        }
        root.then(preview);
        root.then(literal("trigger").requires(s -> s.hasPermission(2))
                .then(literal("judgement").executes(ctx -> trigger(ctx.getSource(), 19)))
                .then(literal("genocide").executes(ctx -> trigger(ctx.getSource(), 19)))
                .then(literal("erase").executes(ctx -> trigger(ctx.getSource(), 20)))
                .then(literal("refugee_hijack")
                        .executes(ctx -> triggerRefugeeHijack(ctx.getSource(), ctx.getSource().getPlayerOrException(), 8))
                        .then(argument("player", EntityArgument.player())
                                .executes(ctx -> triggerRefugeeHijack(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"), 8))
                                .then(argument("seconds", IntegerArgumentType.integer(0, 60))
                                        .executes(ctx -> triggerRefugeeHijack(ctx.getSource(),
                                                EntityArgument.getPlayer(ctx, "player"),
                                                IntegerArgumentType.getInteger(ctx, "seconds")))))));
        dispatcher.register(root);
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("message.noellesroles.chara." + key, args)
                .withStyle(style -> style.withFont(org.agmas.noellesroles.Noellesroles.id("ut_pixel")));
    }

    private static int soul(CommandSourceStack source, ServerPlayer p, boolean value) {
        CharaArchiveSavedData.get(p.serverLevel()).setSoul(p, value);
        return status(source, p);
    }

    private static int forceHijack(CommandSourceStack source, ServerPlayer player) {
        var level = player.serverLevel();
        var refugee = RefugeeComponent.KEY.get(level);
        refugee.forceHijack(player.getUUID());
        var game = SREGameWorldComponent.KEY.get(level);
        if (game.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE) {
            String reason = refugee.hijackExclusionReason(level);
            if (reason != null) {
                source.sendSuccess(() -> Component.translatable("command.noellesroles.chara.force_hijack_blocked",
                        player.getName(), Component.translatable("command.noellesroles.chara.hijack_block." + reason)), false);
                return 1;
            }
        }
        hijackDialogue(source, player);
        source.sendSuccess(() -> Component.translatable("command.noellesroles.chara.force_hijack", player.getName()), false);
        return 1;
    }

    private static int triggerRefugeeHijack(CommandSourceStack source, ServerPlayer player, int seconds) {
        var level = player.serverLevel();
        var game = SREGameWorldComponent.KEY.get(level);
        if (game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) {
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player,
                    new LooseEndPreviewPayload(Math.max(4, seconds) * 1000,
                            io.wifi.starrailexpress.api.TMMRoles.CIVILIAN.identifier(),
                            ModRoles.CHARA.identifier(), true));
            source.sendSuccess(() -> Component.translatable("command.noellesroles.chara.trigger_hijack_preview", player.getName()), false);
            return 1;
        }
        var refugee = RefugeeComponent.KEY.get(level);
        String reason = refugee.hijackExclusionReason(level);
        if (reason != null) {
            source.sendFailure(Component.translatable("command.noellesroles.chara.force_hijack_blocked",
                    player.getName(), Component.translatable("command.noellesroles.chara.hijack_block." + reason)));
            return 0;
        }
        org.agmas.harpymodloader.component.WorldModifierComponent.KEY.get(level)
                .addModifier(player.getUUID(), pro.fazeclan.river.stupid_express.constants.SEModifiers.REFUGEE);
        player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        player.setCamera(player);
        refugee.forceHijack(player.getUUID());
        refugee.addPendingRevival(player.getUUID(), player.getX(), player.getY(), player.getZ(), seconds * 20);
        hijackDialogue(source, player);
        source.sendSuccess(() -> Component.translatable("command.noellesroles.chara.trigger_hijack_started",
                player.getName(), seconds), false);
        return 1;
    }

    private static void hijackDialogue(CommandSourceStack source, ServerPlayer target) {
        var executor = source.getEntity() instanceof ServerPlayer player ? player : null;
        if (executor == null || executor == target) CharaPackets.react(target, "meta.cmd_hijack_self");
        else {
            CharaPackets.react(executor, "meta.cmd_hijack_other", target.getScoreboardName());
            CharaPackets.react(target, "meta.cmd_hijack_target", executor.getScoreboardName());
        }
    }
    private static int status(CommandSourceStack source, ServerPlayer p) {
        var a = CharaArchiveSavedData.get(p.serverLevel()).profile(p.getUUID());
        var d = CharaRole.data(p);
        Component form = d == null ? text("inactive") : Component.translatable(
                "hud.noellesroles.chara." + (d.level == 1 ? "human" : "fallen"), d.level);
        source.sendSuccess(() -> text("status", p.getScoreboardName(), form,
                text(d != null && d.star != null ? "yes" : "no"), a.getInt("erasedCount"),
                a.getInt("victimErasedCount"), a.getInt("killedCharaCount"),
                a.hasUUID("lastNemesisUuid") ? a.getString("lastNemesisName") : "—",
                text(a.getBoolean("soulless") ? "yes" : "no"), a.getLong("soulAcceptedAt"),
                a.getLong("lastTauntAt")), false);
        return 1;
    }

    private static int trigger(CommandSourceStack source, int lv) {
        var candidates = new java.util.ArrayList<ServerPlayer>();
        CharaRole.each(source.getLevel(), p -> {
            if (CharaRole.data(p) != null && GameUtils.isPlayerAliveAndSurvival(p)) candidates.add(p);
        });
        return change(source, candidates.isEmpty() ? null : candidates.getFirst(), lv);
    }

    private static int change(CommandSourceStack source, ServerPlayer p, int lv) {
        var d = CharaRole.data(p);
        if (d == null || !GameUtils.isPlayerAliveAndSurvival(p) || CharaMeta.locked(p.level())
                || SREGameWorldComponent.KEY.get(p.level()).getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) {
            source.sendFailure(text("command_unavailable"));
            return 0;
        }
        CharaMeta.setLevel(p, d, lv);
        return status(source, p);
    }
}
