package org.agmas.noellesroles.game.apocalypse;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.wifi.starrailexpress.index.TMMEntities;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSavedData.Act;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSavedData.Era;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSavedData.Playback;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSyncPayload.Event;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static com.mojang.brigadier.arguments.IntegerArgumentType.*;
import static net.minecraft.commands.Commands.*;
import static org.agmas.noellesroles.game.apocalypse.ApocalypseManager.*;

final class ApocalypseCommand {
    private ApocalypseCommand() {}

    static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> {
            var trigger = argument("player", EntityArgument.player());
            var seal = argument("player", EntityArgument.player()).executes(c ->
                    apply(c, Knight.forRole(RoleUtils.getPlayerRole(target(c)), false), false, false, false));
            var inscribe = literal("inscribe");
            var remove = literal("uninscribe");
            for (Knight type : Knight.values()) {
                trigger.then(literal(type.id()).executes(c -> apply(c, type, true, true, false))
                        .then(argument("record", BoolArgumentType.bool())
                                .executes(c -> apply(c, type, true, flag(c, "record"), false))
                                .then(argument("force", BoolArgumentType.bool()).executes(c ->
                                        apply(c, type, true, flag(c, "record"), flag(c, "force"))))));
                seal.then(literal(type.id()).executes(c -> apply(c, type, false, false, false))
                        .then(argument("force", BoolArgumentType.bool()).executes(c ->
                                apply(c, type, false, false, flag(c, "force")))));
                inscribe.then(literal(type.id()).executes(c -> inscribe(c.getSource(), type, c.getSource().getTextName()))
                        .then(argument("carrierName", StringArgumentType.string()).executes(c ->
                                inscribe(c.getSource(), type, StringArgumentType.getString(c, "carrierName")))));
                remove.then(literal(type.id()).executes(c -> data(c).uninscribe(c.getSource().getLevel(), type)
                        ? summary(c.getSource()) : fail(c.getSource(), "missing")));
            }
            var act = literal("act");
            act.then(literal("next").executes(c -> nextAct(c, true))
                    .then(argument("playEffect", BoolArgumentType.bool()).executes(c -> nextAct(c, flag(c, "playEffect")))));
            var transition = literal("transition");
            for (String target : List.of("act2", "act3", "cycle_dawn", "cycle_ashes")) {
                var branch = literal(target).executes(c -> transition(c, target, false));
                if (!target.equals("act3")) branch.then(argument("afterSettlement", BoolArgumentType.bool())
                        .executes(c -> transition(c, target, flag(c, "afterSettlement"))));
                transition.then(branch);
            }
            for (Act next : Act.values()) {
                act.then(literal(Integer.toString(next.ordinal() + 1)).executes(c -> change(c, next, false))
                        .then(argument("playEffect", BoolArgumentType.bool()).executes(c -> change(c, next, flag(c, "playEffect")))));
            }
            var add = literal("add");
            var finish = literal("finish");
            for (Era era : Era.values()) {
                String key = era.name().toLowerCase(Locale.ROOT);
                add.then(literal(key).executes(c -> {
                    data(c).addSimulatedHistory(c.getSource().getLevel(), era);
                    return summary(c.getSource());
                }));
                finish.then(literal(key).executes(c -> {
                    var level = c.getSource().getLevel();
                    data(c).forceFinishCycle(level, era);
                    return summary(c.getSource());
                }));
            }
            var chronicle = literal("chronicle").executes(c -> summary(c.getSource()))
                    .then(remove).then(literal("history").then(add))
                    .then(literal("open").executes(c -> {
                        var player = c.getSource().getPlayerOrException();
                        data(c).packet().send(player);
                        ApocalypseChronicleSyncPayload.effect(Event.OPEN_CHRONICLE).send(player);
                        return 1;
                    }))
                    .then(literal("set_count").then(argument("count", integer(0, 99)).executes(c -> {
                        var level = c.getSource().getLevel();
                        var data = data(c);
                        int count = getInteger(c, "count");
                        data.setAwakeningCount(level, count);
                        return summary(c.getSource());
                    })));
            dispatcher.register(literal("sre:apocalypse").requires(source -> source.hasPermission(2))
                    .then(chronicle).then(act).then(transition).then(inscribe).then(previews()).then(trumpets()).then(seventh()).then(trials())
                    .then(literal("cycle").then(finish).then(literal("reset").executes(c -> {
                        data(c).reset(c.getSource().getLevel());
                        return summary(c.getSource());
                    })))
                    .then(literal("trigger").then(trigger)).then(literal("seal").then(seal))
                    .then(literal("status").executes(c -> {
                        var level = c.getSource().getLevel();
                        c.getSource().sendSuccess(() -> message("status", revealed(level), hosts(level)), false);
                        return 1;
                    }))
                    .then(literal("reset").executes(c -> {
                        reset(c.getSource().getLevel());
                        c.getSource().sendSuccess(() -> message("reset"), false);
                        return 1;
                    })));
        });
    }

    private static LiteralArgumentBuilder<CommandSourceStack> previews() {
        var root = literal("preview");
        var rift = literal("rift").executes(c -> preview(c, Event.DUALITY, "rift_soul", 0, 0));
        for (String variant : List.of("soul", "judge", "duel", "1", "2", "3", "4")) {
            rift.then(literal(variant).executes(c -> preview(c, Event.DUALITY, "rift_" + variant, 0, 0)));
        }
        root.then(rift);
        root.then(literal("loosen_judge").executes(c -> preview(c, Event.SEVENTH_LOOSEN, "loosen_judge", 10, 0)));
        for (Event e : new Event[]{Event.TRANSITION, Event.CYCLE, Event.CYCLE_DAWN, Event.CYCLE_ASHES,
                Event.OMEN, Event.SEVENTH_LOOSEN, Event.STOP_PREVIEW, Event.BATTLE}) {
            String key = e == Event.SEVENTH_LOOSEN ? "loosen" : e == Event.STOP_PREVIEW ? "stop" : e.name().toLowerCase(Locale.ROOT);
            root.then(literal(key).executes(c -> preview(c, e, key, 0, 0)));
        }
        for (String name : ("white_awaken red_awaken black_awaken pale_awaken soul_awaken judge_awaken wave "
                + "revive revive_break sanctuary tracer tracer_pierce tracer_kill act2_scene gavel mourning pressure chime stamp cleanse "
                + "chain trail smoke ash_curl tide eclipse trumpet1 trumpet2 trumpet3 trumpet4").split(" "))
            root.then(literal(name).executes(c -> preview(c, Event.DUALITY, name, 0, 0)));
        var beacon = literal("beacon");
        for (String name : new String[]{"bell", "siren", "risen", "broken"})
            beacon.then(literal(name).executes(c -> preview(c, Event.DUALITY, "beacon_" + name, 0, 0)));
        root.then(beacon).then(literal("trumpet").then(argument("number", integer(1, 4))
                .executes(c -> preview(c, Event.DUALITY, "trumpet" + getInteger(c, "number"), 0, 0))
                .then(argument("balance", integer(-100, 100)).executes(c ->
                        preview(c, Event.DUALITY, "trumpet" + getInteger(c, "number"), getInteger(c, "balance"), 0)))))
                .then(literal("buffer").executes(c -> preview(c, Event.BUFFER, "buffer", 10, 0))
                        .then(argument("seconds", integer(5, 30)).executes(c ->
                                preview(c, Event.BUFFER, "buffer", getInteger(c, "seconds"), 0))))
                .then(literal("silence").executes(c -> preview(c, Event.SILENCE, "silence", 0, 0))
                        .then(literal("observer").executes(c -> preview(c, Event.SILENCE, "observer", 0, 0))))
                .then(literal("silence_flow").executes(c -> preview(c, Event.SILENCE, "silence_flow", 0, 0)));
        for (Event e : new Event[]{Event.DAWN, Event.ASHES}) {
            String key = e.name().toLowerCase(Locale.ROOT);
            root.then(literal(key).executes(c -> preview(c, e, key, e == Event.DAWN ? 4 : 2, 6))
                    .then(argument("reveals", integer(0, 100)).executes(c -> preview(c, e, key, getInteger(c, "reveals"), 6))
                            .then(argument("total", integer(1, 100)).executes(c ->
                                    preview(c, e, key, getInteger(c, "reveals"), getInteger(c, "total"))))));
        }
        return root;
    }

    private static int preview(CommandContext<CommandSourceStack> c, Event event, String name, int value, int total)
            throws CommandSyntaxException {
        var tag = new CompoundTag();
        tag.putBoolean("preview", true);
        tag.putString("event", name);
        if ("loosen_judge".equals(name)) {
            tag.putString("reason", "killed");
            tag.putInt("seconds", value);
        } else if (total > 0) {
            int r = event == Event.DAWN ? Math.clamp(value, total / 2 + 1, total) : Math.min(value, total / 2);
            tag.putInt("reveals", r);
            tag.putInt("total", total);
            name += " " + r + "/" + total;
        } else if (event == Event.BUFFER) tag.putInt("seconds", value);
        else tag.putInt("balance", value);
        ApocalypseChronicleSyncPayload.effect(event, tag).send(c.getSource().getPlayerOrException());
        return ok(c, "preview", name);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> seventh() {
        return literal("seventh_seal").executes(c -> open(c, 0, 0))
                .then(literal("open").executes(c -> open(c, 0, 0))
                        .then(argument("simReveal", integer(0, 100)).executes(c -> open(c, getInteger(c, "simReveal"), 0))
                                .then(argument("simKeep", integer(0, 100)).executes(c ->
                                        open(c, getInteger(c, "simReveal"), getInteger(c, "simKeep"))))))
                .then(literal("buffer").executes(c -> buffer(c, config().seventhSealBufferSeconds))
                        .then(argument("seconds", integer(3, 60)).executes(c -> buffer(c, getInteger(c, "seconds")))))
                .then(literal("skip").executes(c -> phase(c, SeventhSealManager.skip(c.getSource().getLevel()), "skip")))
                .then(literal("stop").executes(c -> {
                    var level = c.getSource().getLevel();
                    boolean stopped = SeventhSealManager.clear(level);
                    if (stopped) data(c).interruptSeventhSeal(level);
                    return phase(c, stopped, "stop");
                }))
                .then(literal("observer").then(argument("player", EntityArgument.player()).executes(c ->
                        phase(c, SeventhSealManager.observer(target(c)), "observer", target(c).getName()))));
    }

    private static int phase(CommandContext<CommandSourceStack> c, boolean done, String key, Object... args) {
        return done ? ok(c, key, args) : fail(c.getSource(), running(c.getSource().getLevel()) ? "phase" : "inactive");
    }

    private static int open(CommandContext<CommandSourceStack> c, int r, int k) {
        return phase(c, SeventhSealManager.force(c.getSource().getLevel(), r, k), "open", r, k);
    }

    private static int buffer(CommandContext<CommandSourceStack> c, int seconds) {
        return phase(c, SeventhSealManager.buffer(c.getSource().getLevel(), seconds), "buffer", seconds);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> trumpets() {
        var root = literal("trumpet");
        for (int i = 0; i <= 4; i++) {
            int number = i;
            root.then(literal(i == 0 ? "off" : Integer.toString(i)).executes(c -> trumpet(c, number, 0))
                    .then(argument("balance", integer(-100, 100)).executes(c -> trumpet(c, number, getInteger(c, "balance")))));
        }
        var trigger = literal("trigger");
        for (String kind : new String[]{"tide", "eclipse", "ash"})
            trigger.then(literal(kind).executes(c -> TrumpetOmenManager.debugTrigger(c.getSource().getLevel(),
                    c.getSource().getPlayerOrException(), kind) ? ok(c, "weather", kind) : fail(c.getSource(), "inactive")));
        return root.then(trigger).then(literal("balance").then(argument("value", integer(-100, 100)).executes(c -> {
            int value = getInteger(c, "value");
            return TrumpetOmenManager.debugBalance(c.getSource().getLevel(), value)
                    ? ok(c, "balance", value) : fail(c.getSource(), "inactive");
        })));
    }

    private static int trumpet(CommandContext<CommandSourceStack> c, int number, int balance) {
        return TrumpetOmenManager.debug(c.getSource().getLevel(), number, balance) > 0
                ? ok(c, "trumpet", number, balance) : fail(c.getSource(), "inactive");
    }

    private static LiteralArgumentBuilder<CommandSourceStack> trials() {
        return literal("trial")
                .then(literal("grant").then(argument("player", EntityArgument.player()).executes(c -> {
                    var p = target(c);
                    if (!running(p.serverLevel())) return fail(c.getSource(), "inactive");
                    grantTrial(p);
                    if (!hasRevelation(p)) {
                        var hosts = Component.empty();
                        for (var seal : Knight.values()) if (isActiveActHost(p.serverLevel(), seal.host()))
                            hosts.append(" ").append(seal.host().getName());
                        return ok(c, "hosts", p.getName(), hosts.getString().isEmpty() ? "—" : hosts);
                    }
                    return ok(c, "grant", p.getName());
                })))
                .then(literal("deaths").then(argument("count", integer(0)).executes(c -> {
                    var level = c.getSource().getLevel();
                    if (!running(level)) return fail(c.getSource(), "inactive");
                    round(level).omen.deaths = getInteger(c, "count");
                    return ok(c, "deaths", round(level).omen.deaths);
                })))
                .then(literal("guilty").then(argument("player", EntityArgument.player())
                        .then(argument("kills", integer(0)).executes(c -> {
                            var p = target(c);
                            if (!running(p.serverLevel())) return fail(c.getSource(), "inactive");
                            int kills = getInteger(c, "kills");
                            round(p.serverLevel()).progress(p).dual.kills = kills;
                            return ok(c, "guilty", p.getName(), kills);
                        }))))
                .then(literal("silence").then(argument("player", EntityArgument.player()).executes(c -> silence(c, 4))
                        .then(argument("seconds", integer(1, 60)).executes(c -> silence(c, getInteger(c, "seconds"))))))
                .then(literal("corpse").executes(c -> corpse(c, false))
                        .then(argument("ashen", BoolArgumentType.bool()).executes(c -> corpse(c, flag(c, "ashen")))));
    }

    private static int silence(CommandContext<CommandSourceStack> c, int seconds) throws CommandSyntaxException {
        var p = target(c);
        if (!running(p.serverLevel())) return fail(c.getSource(), "inactive");
        DualityCombat.applyCourtSilence(p, round(p.serverLevel()), ticks(seconds));
        return ok(c, "silence", p.getName(), seconds);
    }

    private static int corpse(CommandContext<CommandSourceStack> c, boolean ashen) throws CommandSyntaxException {
        var p = c.getSource().getPlayerOrException();
        var level = p.serverLevel();
        if (!running(level)) return fail(c.getSource(), "inactive");
        var body = TMMEntities.PLAYER_BODY.create(level);
        if (body == null) return fail(c.getSource(), "spawn");
        body.setPlayerUuid(p.getUUID());
        body.getComponent().isFakeBody = false;
        body.getComponent().setOwnerName(p.getScoreboardName(), false);
        body.moveTo(p.getX(), p.getY(), p.getZ(), p.getYRot(), 0);
        if (ashen) {
            body.addTag("seventh_seal_ash");
            body.getComponent().setDeathReason(SeventhSealManager.BETRAYED.toString(), false);
            body.getComponent().setAshen(true);
        }
        if (!level.addFreshEntity(body)) return fail(c.getSource(), "spawn");
        round(level).bodies = bodies(level);
        return ok(c, ashen ? "ashen" : "corpse");
    }

    private static int nextAct(CommandContext<CommandSourceStack> c, boolean effect) {
        return switch (data(c).currentAct()) {
            case ACT_1_HORSEMEN -> change(c, Act.ACT_2_DUALITY, effect);
            case ACT_2_DUALITY -> change(c, Act.ACT_3_SEVENTH_SEAL, effect);
            case ACT_3_SEVENTH_SEAL -> {
                var level = c.getSource().getLevel();
                if (effect) data(c).forceFinishCycle(level, Era.DAWN);
                else data(c).forceFinishCycle(level, Era.DAWN, Playback.SILENT);
                yield summary(c.getSource());
            }
        };
    }

    private static int transition(CommandContext<CommandSourceStack> c, String target, boolean deferred) {
        var level = c.getSource().getLevel();
        var playback = deferred ? Playback.NEXT_SCREEN : Playback.NOW;
        switch (target) {
            case "act2" -> data(c).transitionToDuality(level, playback);
            case "act3" -> {
                if (SeventhSealManager.active(level)) return buffer(c, 10);
                data(c).changeAct(level, Act.ACT_3_SEVENTH_SEAL, true);
            }
            default -> data(c).forceFinishCycle(level, target.equals("cycle_dawn") ? Era.DAWN : Era.ASHES, playback);
        }
        return ok(c, deferred ? "transition_pending" : "transition", target);
    }

    private static int change(CommandContext<CommandSourceStack> c, Act act, boolean effect) {
        var level = c.getSource().getLevel();
        if (act == Act.ACT_3_SEVENTH_SEAL && effect && SeventhSealManager.active(level)) return buffer(c, 20);
        data(c).changeAct(level, act, effect);
        return summary(c.getSource());
    }

    private static int inscribe(CommandSourceStack source, Knight seal, String name) {
        var level = source.getLevel();
        UUID id = source.getEntity() == null ? new UUID(0, 0) : source.getEntity().getUUID();
        if (!ApocalypseChronicleSavedData.get(level).inscribe(level, seal, id, name)) {
            source.sendFailure(message("chronicle.duplicate"));
            return 0;
        }
        return summary(source);
    }

    private static int apply(CommandContext<CommandSourceStack> c, Knight seal, boolean trigger, boolean record,
                             boolean force) throws CommandSyntaxException {
        var source = c.getSource();
        var p = target(c);
        var level = p.serverLevel();
        var role = RoleUtils.getPlayerRole(p);
        if (!SeventhSealManager.active(level)) return fail(source, "inactive");
        if (paused(level) || io.wifi.starrailexpress.cca.SREGameTimeComponent.KEY.get(level).isTimeFrozen()) return fail(source, "paused");
        var data = ApocalypseChronicleSavedData.get(level);
        if (!force && seal != null && data.currentAct() != seal.act)
            return fail(source, "act", data.currentAct().ordinal() + 1, seal.act.ordinal() + 1);
        if (!alive(p) && !(force && p.isCreative() && p.isAlive())) return fail(source, "dead");
        if (ApocalypseKnightRole.isKnight(role) && !force) return fail(source, "knight");
        if (seal == null) return fail(source, "no_host");
        if (!force && !trigger && role != seal.host()) return fail(source, "host", seal.host().getName());
        if (!trigger && !force && round(level).progress(p).sealed) return fail(source, "sealed");
        if (force) {
            data.changeActSilent(level, seal.act);
            if (!trigger || role == null) prepareHost(p, seal);
        } else if (role == null) return fail(source, "role");
        if (!trigger) return issueSeal(p, seal, true) ? ok(c, "seal", p.getName(), seal.role().getName())
                : fail(source, "inventory");
        if (!reveal(p, seal, true, record)) return fail(source, "role");
        var feedback = message(record ? "triggered_recorded" : "triggered_unrecorded",
                seal.role().getName(), seal.act.ordinal() + 1, data.count(seal.act),
                seal.act == Act.ACT_1_HORSEMEN ? config().act1RequiredSeals : config().act2RequiredSeals);
        if (data.pendingActTransition()) feedback.append(message("transition_pending"));
        source.sendSuccess(() -> feedback, false);
        return 1;
    }

    private static ServerPlayer target(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        return EntityArgument.getPlayer(c, "player");
    }

    private static boolean flag(CommandContext<CommandSourceStack> c, String name) {
        return BoolArgumentType.getBool(c, name);
    }

    private static ApocalypseChronicleSavedData data(CommandContext<CommandSourceStack> c) {
        return ApocalypseChronicleSavedData.get(c.getSource().getLevel());
    }

    private static int ok(CommandContext<CommandSourceStack> c, String key, Object... args) {
        c.getSource().sendSuccess(() -> message("debug." + key, args), false);
        return 1;
    }

    private static int fail(CommandSourceStack source, String key, Object... args) {
        source.sendFailure(message("debug." + key, args));
        return 0;
    }

    private static int summary(CommandSourceStack source) {
        var data = ApocalypseChronicleSavedData.get(source.getLevel());
        var text = message("chronicle.heading", data.cycleNumber(), data.currentAct().ordinal() + 1)
                .append(" · ").append(message("chronicle.count", data.actAwakeningCount()));
        for (Knight seal : Knight.values()) {
            var entry = data.inscription(seal);
            text.append("\n").append(message("chronicle." + seal.id()))
                    .append("  ").append(entry == null ? "—" : entry.carrierName());
        }
        source.sendSuccess(() -> text, false);
        return 1;
    }
}
