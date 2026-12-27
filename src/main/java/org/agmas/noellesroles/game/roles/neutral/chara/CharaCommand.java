package org.agmas.noellesroles.game.roles.neutral.chara;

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
        var preview = literal("preview").requires(s -> s.hasPermission(2));
        for (Scene scene : new Scene[]{Scene.CRASH, Scene.CONTRACT, Scene.SLASH, Scene.REFUSE,
                Scene.BLOCK, Scene.MERCY, Scene.MISS, Scene.LOAD, Scene.PACIFIST_SOULLESS}) {
            preview.then(literal(scene.name().toLowerCase(java.util.Locale.ROOT)).executes(ctx -> {
                ServerPlayer p = ctx.getSource().getPlayerOrException();
                CharaPackets.play(p, scene);
                if (scene == Scene.SLASH) CharaRole.sound(p, CharaSounds.SLASH);
                if (scene == Scene.BLOCK) CharaRole.sound(p, CharaSounds.BLOCK);
                if (scene == Scene.MERCY) CharaRole.sound(p, CharaSounds.CUT_BUTTON);
                if (scene == Scene.MISS) CharaRole.sound(p, CharaSounds.JUDGE_EYEFLASH);
                return 1;
            }));
        }
        root.then(preview);
        root.then(literal("trigger").requires(s -> s.hasPermission(2))
                .then(literal("judgement").executes(ctx -> trigger(ctx.getSource(), 19)))
                .then(literal("erase").executes(ctx -> trigger(ctx.getSource(), 20))));
        dispatcher.register(root);
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("message.noellesroles.chara." + key, args);
    }

    private static int soul(CommandSourceStack source, ServerPlayer p, boolean value) {
        CharaArchiveSavedData.get(p.serverLevel()).setSoul(p, value);
        return status(source, p);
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
