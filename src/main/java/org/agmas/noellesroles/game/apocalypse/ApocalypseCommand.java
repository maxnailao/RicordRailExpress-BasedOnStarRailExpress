package org.agmas.noellesroles.game.apocalypse;

import com.mojang.brigadier.arguments.BoolArgumentType;
import net.minecraft.commands.CommandSourceStack;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSavedData.Act;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSyncPayload.Event;
import java.util.UUID;
import java.util.Locale;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.apocalypse.ApocalypseManager.Knight;
import org.agmas.noellesroles.utils.RoleUtils;

final class ApocalypseCommand {
    private ApocalypseCommand() {}

    static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> {
            var trigger = Commands.argument("player", EntityArgument.player());
            var seal = Commands.argument("player", EntityArgument.player()).executes(context -> {
                ServerPlayer player = EntityArgument.getPlayer(context, "player");
                return apply(context.getSource(), player, Knight.forRole(RoleUtils.getPlayerRole(player), false), false, false);
            });
            var inscribe = Commands.literal("inscribe");
            for (Knight type : Knight.values()) {
                trigger.then(Commands.literal(type.id())
                        .executes(c -> apply(c.getSource(), EntityArgument.getPlayer(c, "player"), type, true, true))
                        .then(Commands.argument("record", BoolArgumentType.bool()).executes(c ->
                                apply(c.getSource(), EntityArgument.getPlayer(c, "player"), type, true,
                                        BoolArgumentType.getBool(c, "record")))));
                seal.then(Commands.literal(type.id()).executes(c ->
                        apply(c.getSource(), EntityArgument.getPlayer(c, "player"), type, false, false)));
                inscribe.then(Commands.literal(type.id()).executes(c -> {
                    var source = c.getSource();
                    var level = source.getLevel();
                    UUID id = source.getEntity() == null ? new UUID(0, 0) : source.getEntity().getUUID();
                    if (!ApocalypseChronicleSavedData.get(level).inscribe(level, type, id, source.getTextName())) {
                        source.sendFailure(ApocalypseManager.message("chronicle.duplicate"));
                        return 0;
                    }
                    return summary(source);
                }));
            }
            var act = Commands.literal("act");
            for (Act next : Act.values()) {
                act.then(Commands.literal(Integer.toString(next.ordinal() + 1)).executes(c -> {
                    var level = c.getSource().getLevel();
                    ApocalypseChronicleSavedData.get(level).changeAct(level, next);
                    return summary(c.getSource());
                }));
            }
            var preview = Commands.literal("preview");
            for (Event event : new Event[]{Event.TRANSITION, Event.CYCLE, Event.OMEN, Event.SILENCE, Event.DAWN, Event.ASHES}) {
                preview.then(Commands.literal(event.name().toLowerCase(Locale.ROOT)).executes(c -> {
                    ApocalypseChronicleSyncPayload.effect(event).send(c.getSource().getPlayerOrException());
                    if (event.ordinal() >= Event.SILENCE.ordinal()) c.getSource().sendSuccess(
                            () -> ApocalypseManager.message("seventh.preview." + event.name().toLowerCase(Locale.ROOT)), false);
                    return 1;
                }));
            }
            for (String name : new String[]{"soul_awaken", "judge_awaken", "revive", "sanctuary", "gavel", "wave", "tracer", "revive_break",
                    "trumpet1", "trumpet2", "trumpet3", "trumpet4"}) {
                preview.then(Commands.literal(name).executes(c -> {
                    DualityCombat.signal(c.getSource().getPlayerOrException(), name);
                    return 1;
                }));
            }
            var trumpet = Commands.literal("trumpet");
            for (int i = 0; i <= 4; i++) {
                int number = i;
                trumpet.then(Commands.literal(i == 0 ? "off" : Integer.toString(i))
                        .executes(c -> TrumpetOmenManager.debug(c.getSource().getLevel(), number, 0))
                        .then(Commands.argument("balance", com.mojang.brigadier.arguments.IntegerArgumentType.integer(-100, 100))
                                .executes(c -> TrumpetOmenManager.debug(c.getSource().getLevel(), number,
                                        com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "balance")))));
            }
            dispatcher.register(Commands.literal("sre:apocalypse").requires(source -> source.hasPermission(2))
                    .then(Commands.literal("chronicle").executes(c -> summary(c.getSource())))
                    .then(Commands.literal("seventh_seal").executes(c -> {
                        if (SeventhSealManager.force(c.getSource().getLevel())) return 1;
                        c.getSource().sendFailure(ApocalypseManager.message("seventh.unavailable"));
                        return 0;
                    }))
                    .then(trumpet).then(act).then(inscribe).then(preview)
                    .then(Commands.literal("cycle").then(Commands.literal("reset").executes(c -> {
                        var level = c.getSource().getLevel();
                        ApocalypseChronicleSavedData.get(level).reset(level);
                        return summary(c.getSource());
                    })))
                    .then(Commands.literal("trigger").then(trigger))
                    .then(Commands.literal("seal").then(seal))
                    .then(Commands.literal("status").executes(context -> {
                        ServerLevel level = context.getSource().getLevel();
                        context.getSource().sendSuccess(() -> ApocalypseManager.message("status",
                                ApocalypseManager.revealed(level), ApocalypseManager.hosts(level)), false);
                        return 1;
                    }))
                    .then(Commands.literal("reset").executes(context -> {
                        ApocalypseManager.reset(context.getSource().getLevel());
                        context.getSource().sendSuccess(() -> ApocalypseManager.message("reset"), false);
                        return 1;
                    })));
        });
    }

    private static int apply(CommandSourceStack source, ServerPlayer player, Knight seal, boolean trigger, boolean record) {
        if (seal != null && (trigger ? ApocalypseManager.reveal(player, seal, true, record)
                : ApocalypseManager.issueSeal(player, seal, true))) {
            if (trigger) {
                var data = ApocalypseChronicleSavedData.get(player.serverLevel());
                var feedback = ApocalypseManager.message(record ? "triggered_recorded" : "triggered_unrecorded",
                        seal.role().getName(), seal.act.ordinal() + 1, data.count(seal.act),
                        seal.act == Act.ACT_1_HORSEMEN ? ApocalypseManager.config().act1RequiredSeals
                                : ApocalypseManager.config().act2RequiredSeals);
                if (data.pendingActTransition()) feedback.append(ApocalypseManager.message("transition_pending"));
                source.sendSuccess(() -> feedback, false);
            }
            return 1;
        }
        source.sendFailure(ApocalypseManager.message("invalid"));
        return 0;
    }

    private static int summary(CommandSourceStack source) {
        var data = ApocalypseChronicleSavedData.get(source.getLevel());
        var text = ApocalypseManager.message("chronicle.heading", data.cycleNumber(), data.currentAct().ordinal() + 1)
                .append(" · ").append(ApocalypseManager.message("chronicle.count", data.actAwakeningCount()));
        for (Knight seal : Knight.values()) {
            var entry = data.inscription(seal);
            text.append("\n").append(ApocalypseManager.message("chronicle." + seal.id()))
                    .append("  ").append(entry == null ? "—" : entry.carrierName());
        }
        source.sendSuccess(() -> text, false);
        return 1;
    }
}
