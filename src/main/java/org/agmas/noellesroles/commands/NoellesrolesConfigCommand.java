package org.agmas.noellesroles.commands;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;

import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.SRERole;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import org.agmas.harpymodloader.commands.argument.ModifierArgumentType;
import org.agmas.harpymodloader.commands.argument.RoleArgumentType;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.config.NoellesRolesConfig.SpawnInfo;
import org.agmas.noellesroles.init.InitModRolesMax;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.ArrayList;
import java.util.function.Consumer;
import java.util.stream.Collectors;

public class NoellesrolesConfigCommand {

  private static SpawnInfo getOrCreateRoleSpawnInfo(SRERole role) {
    return NoellesRolesConfig.instance().roleDetails.maps.computeIfAbsent(
        role.identifier(),
        k -> role.spawnInfo != null ? role.spawnInfo : new SpawnInfo());
  }

  private static SpawnInfo getOrCreateModifierSpawnInfo(SREModifier modifier) {
    return NoellesRolesConfig.instance().modifierDetails.maps.computeIfAbsent(
        modifier.identifier(),
        k -> modifier.spawnInfo != null ? modifier.spawnInfo : new SpawnInfo());
  }

  /**
   * 立即应用到运行时 role.spawnInfo、持久化写入 config/noellesroles.json 并同步客户端，
   * 避免修改未落盘以及被 /tmm:config reload 重载旧文件覆盖。
   */
  private static void saveAndApplyRole(SRERole role, SpawnInfo spinfo, MinecraftServer server) {
    NoellesRolesConfig.instance().roleDetails.maps.put(role.identifier(), spinfo);
    role.setSpawnInfo(spinfo);
    NoellesRolesConfig.HANDLER.save();
    if (server != null) {
      NoellesRolesConfig.HANDLER.syncToClient(server);
    }
  }

  private static void saveAndApplyModifier(SREModifier modifier, SpawnInfo spinfo, MinecraftServer server) {
    NoellesRolesConfig.instance().modifierDetails.maps.put(modifier.identifier(), spinfo);
    modifier.setSpawnInfo(spinfo);
    NoellesRolesConfig.HANDLER.save();
    if (server != null) {
      NoellesRolesConfig.HANDLER.syncToClient(server);
    }
  }

  private static int modifyRoleSpawnInfo(CommandSourceStack source, SRERole role,
      String field, Object displayValue, Consumer<SpawnInfo> mutator) {
    if (!role.canSetSpawnInfoInConfig()) {
      source.sendFailure(Component.translatable(
          "cmd.config.noellesroles.spawn.disabled",
          RoleUtils.getRoleOrModifierTypeName(role),
          RoleUtils.getRoleOrModifierNameWithColor(role)));
      return 0;
    }
    SpawnInfo spinfo = getOrCreateRoleSpawnInfo(role);
    mutator.accept(spinfo);
    saveAndApplyRole(role, spinfo, source.getServer());
    source.sendSuccess(
        () -> Component.translatable(
            "cmd.config.noellesroles.spawn.modified",
            RoleUtils.getRoleOrModifierTypeName(role),
            RoleUtils.getRoleOrModifierNameWithColor(role),
            field, displayValue),
        true);
    return 1;
  }

  private static int modifyModifierSpawnInfo(CommandSourceStack source, SREModifier modifier,
      String field, Object displayValue, Consumer<SpawnInfo> mutator) {
    if (!modifier.canSetSpawnInfoInConfig()) {
      source.sendFailure(Component.translatable(
          "cmd.config.noellesroles.spawn.disabled",
          RoleUtils.getRoleOrModifierTypeName(modifier),
          RoleUtils.getRoleOrModifierNameWithColor(modifier)));
      return 0;
    }
    SpawnInfo spinfo = getOrCreateModifierSpawnInfo(modifier);
    mutator.accept(spinfo);
    saveAndApplyModifier(modifier, spinfo, source.getServer());
    source.sendSuccess(
        () -> Component.translatable(
            "cmd.config.noellesroles.spawn.modified",
            RoleUtils.getRoleOrModifierTypeName(modifier),
            RoleUtils.getRoleOrModifierNameWithColor(modifier),
            field, displayValue),
        true);
    return 1;
  }

  public static void register() {
    CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
      dispatcher.register(Commands.literal("tmm:config")
          .requires(c -> c.hasPermission(SREConfig.instance().spawnInfoConfigRequiredPermission))
          .then(Commands.literal("spawn_info")
              .then(Commands.literal("role")
                  .then(Commands.argument("id", RoleArgumentType.create())
                      .executes(ctx -> {
                        SRERole role = RoleArgumentType.getRole(ctx, "id");
                        if (!role.canSetSpawnInfoInConfig()) {
                          ctx.getSource().sendFailure(Component.translatable(
                              "cmd.config.noellesroles.spawn.disabled",
                              RoleUtils.getRoleOrModifierTypeName(role),
                              RoleUtils.getRoleOrModifierNameWithColor(role)));
                          return 0;
                        }
                        SpawnInfo spinfo = getOrCreateRoleSpawnInfo(role);
                        Component msg = Component.translatable("cmd.config.noellesroles.spawn.info",
                                RoleUtils.getRoleOrModifierTypeName(role),
                                RoleUtils.getRoleOrModifierNameWithColor(role),
                                Component.literal(spinfo.minEnabledPlayer + "").withStyle(ChatFormatting.WHITE),
                                Component.literal(spinfo.maxEnabledPlayer + "").withStyle(ChatFormatting.WHITE),
                                Component.literal(spinfo.enableChance + "").withStyle(ChatFormatting.WHITE),
                                Component.literal(spinfo.maxSpawn + "").withStyle(ChatFormatting.WHITE),
                                Component.literal(spinfo.map.stream().collect(Collectors.joining(", ")))
                                    .withStyle(ChatFormatting.YELLOW))
                            .withStyle(ChatFormatting.AQUA);
                        ctx.getSource().sendSystemMessage(msg);
                        return 1;
                      })
                      .then(Commands.literal("reset")
                          .requires(source -> source.hasPermission(2))
                          .executes(ctx -> {
                            SRERole role = RoleArgumentType.getRole(ctx, "id");
                            if (!role.canSetSpawnInfoInConfig()) {
                              ctx.getSource().sendFailure(Component.translatable(
                                  "cmd.config.noellesroles.spawn.disabled",
                                  RoleUtils.getRoleOrModifierTypeName(role),
                                  RoleUtils.getRoleOrModifierNameWithColor(role)));
                              return 0;
                            }
                            SpawnInfo spinfo = getOrCreateRoleSpawnInfo(role);
                            spinfo.setEnableChance(role.defaultEnableChance)
                                .setMaps(new ArrayList<>(role.defaultSpawnMaps))
                                .setMax(role.defaultMaxCount)
                                .setMaxEnabledPlayer(role.defaultEnableMaxPlayerCount)
                                .setMinEnabledPlayer(role.defaultEnableNeedPlayerCount);
                            saveAndApplyRole(role, spinfo, ctx.getSource().getServer());
                            ctx.getSource().sendSuccess(() -> Component.translatable(
                                "cmd.config.noellesroles.spawn.reseted",
                                RoleUtils.getRoleOrModifierTypeName(role),
                                RoleUtils.getRoleOrModifierNameWithColor(role)), true);
                            return 1;
                          }))
                      .then(Commands.literal("set")
                          .requires(source -> source.hasPermission(2))
                          .then(Commands.literal("chance")
                              .then(Commands.argument("num", IntegerArgumentType.integer())
                                  .executes(ctx -> {
                                    int num = IntegerArgumentType.getInteger(ctx, "num");
                                    return modifyRoleSpawnInfo(ctx.getSource(),
                                        RoleArgumentType.getRole(ctx, "id"),
                                        "chance", num, s -> s.setEnableChance(num));
                                  })))
                          .then(Commands.literal("max_count")
                              .then(Commands.argument("num", IntegerArgumentType.integer())
                                  .executes(ctx -> {
                                    int num = IntegerArgumentType.getInteger(ctx, "num");
                                    return modifyRoleSpawnInfo(ctx.getSource(),
                                        RoleArgumentType.getRole(ctx, "id"),
                                        "max_count", num, s -> s.setMax(num));
                                  })))
                          .then(Commands.literal("min_player")
                              .then(Commands.argument("num", IntegerArgumentType.integer())
                                  .executes(ctx -> {
                                    int num = IntegerArgumentType.getInteger(ctx, "num");
                                    return modifyRoleSpawnInfo(ctx.getSource(),
                                        RoleArgumentType.getRole(ctx, "id"),
                                        "min_player", num, s -> s.setMinEnabledPlayer(num));
                                  })))
                          .then(Commands.literal("max_player")
                              .then(Commands.argument("num", IntegerArgumentType.integer())
                                  .executes(ctx -> {
                                    int num = IntegerArgumentType.getInteger(ctx, "num");
                                    return modifyRoleSpawnInfo(ctx.getSource(),
                                        RoleArgumentType.getRole(ctx, "id"),
                                        "max_player", num, s -> s.setMaxEnabledPlayer(num));
                                  })))
                          .then(Commands.literal("maps")
                              .then(Commands.literal("clear")
                                  .executes(ctx -> modifyRoleSpawnInfo(ctx.getSource(),
                                      RoleArgumentType.getRole(ctx, "id"),
                                      "map", "[EMPTY]", s -> s.map.clear())))
                              .then(Commands.argument("map", StringArgumentType.string())
                                  .then(Commands.literal("add")
                                      .executes(ctx -> {
                                        String map = StringArgumentType.getString(ctx, "map");
                                        return modifyRoleSpawnInfo(ctx.getSource(),
                                            RoleArgumentType.getRole(ctx, "id"),
                                            "map", "+=" + map, s -> s.map.add(map));
                                      }))
                                  .then(Commands.literal("remove")
                                      .executes(ctx -> {
                                        String map = StringArgumentType.getString(ctx, "map");
                                        return modifyRoleSpawnInfo(ctx.getSource(),
                                            RoleArgumentType.getRole(ctx, "id"),
                                            "map", "-=" + map, s -> s.map.remove(map));
                                      })))))))
              .then(Commands.literal("modifier")
                  .then(Commands.argument("id", ModifierArgumentType.create())
                      .executes(ctx -> {
                        SREModifier modifier = ModifierArgumentType.getModifier(ctx, "id");
                        if (!modifier.canSetSpawnInfoInConfig()) {
                          ctx.getSource().sendFailure(Component.translatable(
                              "cmd.config.noellesroles.spawn.disabled",
                              RoleUtils.getRoleOrModifierTypeName(modifier),
                              RoleUtils.getRoleOrModifierNameWithColor(modifier)));
                          return 0;
                        }
                        SpawnInfo spinfo = getOrCreateModifierSpawnInfo(modifier);
                        Component msg = Component.translatable("cmd.config.noellesroles.spawn.info",
                                RoleUtils.getRoleOrModifierTypeName(modifier),
                                RoleUtils.getRoleOrModifierNameWithColor(modifier),
                                Component.literal(spinfo.minEnabledPlayer + "").withStyle(ChatFormatting.WHITE),
                                Component.literal(spinfo.maxEnabledPlayer + "").withStyle(ChatFormatting.WHITE),
                                Component.literal(spinfo.enableChance + "").withStyle(ChatFormatting.WHITE),
                                Component.literal(spinfo.maxSpawn + "").withStyle(ChatFormatting.WHITE),
                                Component.literal(spinfo.map.stream().collect(Collectors.joining(", ")))
                                    .withStyle(ChatFormatting.YELLOW))
                            .withStyle(ChatFormatting.AQUA);
                        ctx.getSource().sendSystemMessage(msg);
                        return 1;
                      })
                      .then(Commands.literal("reset")
                          .requires(source -> source.hasPermission(2))
                          .executes(ctx -> {
                            SREModifier modifier = ModifierArgumentType.getModifier(ctx, "id");
                            if (!modifier.canSetSpawnInfoInConfig()) {
                              ctx.getSource().sendFailure(Component.translatable(
                                  "cmd.config.noellesroles.spawn.disabled",
                                  RoleUtils.getRoleOrModifierTypeName(modifier),
                                  RoleUtils.getRoleOrModifierNameWithColor(modifier)));
                              return 0;
                            }
                            SpawnInfo spinfo = getOrCreateModifierSpawnInfo(modifier);
                            spinfo.setEnableChance(modifier.defaultEnableChance)
                                .setMaps(new ArrayList<>(modifier.defaultSpawnMaps))
                                .setMax(modifier.defaultMaxCount)
                                .setMaxEnabledPlayer(modifier.defaultMaxPlayerCount)
                                .setMinEnabledPlayer(modifier.defaultNeedPlayerCount);
                            saveAndApplyModifier(modifier, spinfo, ctx.getSource().getServer());
                            ctx.getSource().sendSuccess(() -> Component.translatable(
                                "cmd.config.noellesroles.spawn.reseted",
                                RoleUtils.getRoleOrModifierTypeName(modifier),
                                RoleUtils.getRoleOrModifierNameWithColor(modifier)), true);
                            return 1;
                          }))
                      .then(Commands.literal("set")
                          .requires(source -> source.hasPermission(2))
                          .then(Commands.literal("chance")
                              .then(Commands.argument("num", IntegerArgumentType.integer())
                                  .executes(ctx -> {
                                    int num = IntegerArgumentType.getInteger(ctx, "num");
                                    return modifyModifierSpawnInfo(ctx.getSource(),
                                        ModifierArgumentType.getModifier(ctx, "id"),
                                        "chance", num, s -> s.setEnableChance(num));
                                  })))
                          .then(Commands.literal("max_count")
                              .then(Commands.argument("num", IntegerArgumentType.integer())
                                  .executes(ctx -> {
                                    int num = IntegerArgumentType.getInteger(ctx, "num");
                                    return modifyModifierSpawnInfo(ctx.getSource(),
                                        ModifierArgumentType.getModifier(ctx, "id"),
                                        "max_count", num, s -> s.setMax(num));
                                  })))
                          .then(Commands.literal("min_player")
                              .then(Commands.argument("num", IntegerArgumentType.integer())
                                  .executes(ctx -> {
                                    int num = IntegerArgumentType.getInteger(ctx, "num");
                                    return modifyModifierSpawnInfo(ctx.getSource(),
                                        ModifierArgumentType.getModifier(ctx, "id"),
                                        "min_player", num, s -> s.setMinEnabledPlayer(num));
                                  })))
                          .then(Commands.literal("max_player")
                              .then(Commands.argument("num", IntegerArgumentType.integer())
                                  .executes(ctx -> {
                                    int num = IntegerArgumentType.getInteger(ctx, "num");
                                    return modifyModifierSpawnInfo(ctx.getSource(),
                                        ModifierArgumentType.getModifier(ctx, "id"),
                                        "max_player", num, s -> s.setMaxEnabledPlayer(num));
                                  })))
                          .then(Commands.literal("maps")
                              .then(Commands.literal("clear")
                                  .executes(ctx -> modifyModifierSpawnInfo(ctx.getSource(),
                                      ModifierArgumentType.getModifier(ctx, "id"),
                                      "map", "[EMPTY]", s -> s.map.clear())))
                              .then(Commands.argument("map", StringArgumentType.string())
                                  .then(Commands.literal("add")
                                      .executes(ctx -> {
                                        String map = StringArgumentType.getString(ctx, "map");
                                        return modifyModifierSpawnInfo(ctx.getSource(),
                                            ModifierArgumentType.getModifier(ctx, "id"),
                                            "map", "+=" + map, s -> s.map.add(map));
                                      }))
                                  .then(Commands.literal("remove")
                                      .executes(ctx -> {
                                        String map = StringArgumentType.getString(ctx, "map");
                                        return modifyModifierSpawnInfo(ctx.getSource(),
                                            ModifierArgumentType.getModifier(ctx, "id"),
                                            "map", "-=" + map, s -> s.map.remove(map));
                                      })))))))));

      var configCommand = Commands.literal("tmm:config")
          .requires(source -> source.hasPermission(2)) // 需要OP权限
          .then(Commands.literal("noellesroles")
              .then(Commands.literal("reload")
                  .executes(context -> {
                    NoellesRolesConfig.HANDLER.load();
                    InitModRolesMax.applyRoleChanceFromConfig();
                    if (context.getSource().getServer() != null) {
                      NoellesRolesConfig.HANDLER.syncToClient(context.getSource().getServer());
                    }
                    context.getSource().sendSystemMessage(
                        Component.literal("NoellesRoles configuration reloaded successfully"));
                    return 1;
                  }))
              .then(Commands.literal("reset")
                  .executes(context -> {
                    NoellesRolesConfig.HANDLER.reset();
                    InitModRolesMax.applyRoleChanceFromConfig();
                    if (context.getSource().getServer() != null) {
                      NoellesRolesConfig.HANDLER.syncToClient(context.getSource().getServer());
                    }
                    return 1;
                  }))
              .then(Commands.literal("accidentalKillPunishment")
                  .then(Commands.argument("value", BoolArgumentType.bool())
                      .executes(context -> {
                        boolean value = BoolArgumentType.getBool(context, "value");
                        NoellesRolesConfig config = NoellesRolesConfig.HANDLER.instance();
                        config.accidentalKillPunishment = value;
                        NoellesRolesConfig.HANDLER.save();

                        String statusText = value ? "Enabled" : "Disabled";
                        context.getSource().sendSystemMessage(
                            Component.literal("Innocent Punishment " + statusText
                                    + " (accidentalKillPunishment = " + value + ")")
                                .withStyle(ChatFormatting.GREEN));
                        return 1;
                      })))
              .then(Commands.literal("skillEchoEvent")
                  .then(Commands.argument("value", BoolArgumentType.bool())
                      .executes(context -> {
                        boolean value = BoolArgumentType.getBool(context, "value");
                        NoellesRolesConfig config = NoellesRolesConfig.HANDLER.instance();
                        config.skillEchoEventEnabled = value;
                        NoellesRolesConfig.HANDLER.save();
                        context.getSource().sendSystemMessage(
                            Component.literal("Skill Echo Event " + (value ? "Enabled" : "Disabled"))
                                .withStyle(ChatFormatting.GREEN));
                        return 1;
                      })))
              .then(Commands.literal("skillEchoRandom")
                  .then(Commands.argument("value", BoolArgumentType.bool())
                      .executes(context -> {
                        boolean value = BoolArgumentType.getBool(context, "value");
                        NoellesRolesConfig config = NoellesRolesConfig.HANDLER.instance();
                        config.skillEchoRandomBroadcastEnabled = value;
                        NoellesRolesConfig.HANDLER.save();
                        context.getSource().sendSystemMessage(
                            Component.literal("Skill Echo Random Broadcast " + (value ? "Enabled" : "Disabled"))
                                .withStyle(ChatFormatting.GREEN));
                        return 1;
                      }))));
      dispatcher.register(configCommand);
    });
  }
}
