package org.agmas.noellesroles.commands;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.game.moment.FinalDuelManager;
import org.agmas.noellesroles.game.moment.MomentType;
import org.agmas.noellesroles.packet.FinalDuelSettingsC2SPacket;
import org.jetbrains.annotations.Nullable;

public final class FinalDuelCommand {
    private static final String KEY = "commands.noellesroles.duel.";

    private FinalDuelCommand() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> {
            var trigger = Commands.literal("trigger").executes(ctx -> trigger(ctx.getSource(), null));
            for (var track : FinalDuelManager.TRACKS) {
                trigger.then(Commands.literal(track.id()).executes(ctx -> trigger(ctx.getSource(), track)));
            }
            dispatcher.register(Commands.literal("sre:duel").requires(source -> source.hasPermission(2))
                    .then(trigger)
                    .then(Commands.literal("stop").executes(ctx -> stop(ctx.getSource())))
                    .then(Commands.literal("chance")
                            .executes(ctx -> report(ctx.getSource(), false))
                            .then(Commands.argument("chance", IntegerArgumentType.integer(0, 100))
                                    .executes(ctx -> {
                                        NoellesRolesConfig.instance().finalDuelEventChance =
                                                IntegerArgumentType.getInteger(ctx, "chance");
                                        NoellesRolesConfig.HANDLER.save();
                                        FinalDuelSettingsC2SPacket.sync(ctx.getSource().getServer());
                                        return report(ctx.getSource(), false);
                                    })))
                    .then(Commands.literal("status").executes(ctx -> report(ctx.getSource(), true))));
        });
    }

    private static int trigger(CommandSourceStack source, @Nullable MomentType requested) {
        var track = FinalDuelManager.trigger(source.getLevel(), requested);
        if (track == null) {
            source.sendFailure(Component.translatable("commands.noellesroles.moment.not_active"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(KEY + "started", FinalDuelManager.trackName(track)), false);
        return 1;
    }

    private static int stop(CommandSourceStack source) {
        if (!FinalDuelManager.stop(source.getLevel())) {
            source.sendFailure(Component.translatable(KEY + "not_playing"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(KEY + "stopped"), false);
        return 1;
    }

    private static int report(CommandSourceStack source, boolean detailed) {
        var config = NoellesRolesConfig.instance();
        var level = source.getLevel();
        var settings = Component.translatable(KEY + "chance",
                Component.translatable(config.enableFinalDuelEvent ? "options.on" : "options.off"),
                config.finalDuelEventChance);
        source.sendSuccess(() -> detailed ? Component.translatable(KEY + "status", settings,
                Component.translatable(FinalDuelManager.hasTriggered(level) ? "gui.yes" : "gui.no"),
                FinalDuelManager.trackName(FinalDuelManager.current(level)),
                FinalDuelManager.trackName(FinalDuelManager.lastPlayedTrack())) : settings, false);
        return 1;
    }
}
