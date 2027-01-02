package org.agmas.noellesroles.init;

import io.wifi.starrailexpress.api.data.RoleData;
import org.agmas.noellesroles.role_data.killer.AssassinRoleData;
import org.agmas.noellesroles.role_data.neutral.MonokumaRoleData;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleSkill;
import org.agmas.noellesroles.game.fake_steve.FakeSteveDirector;
import io.wifi.starrailexpress.api.replay.GameReplayUtils;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.content.item.CocktailItem;
import io.wifi.starrailexpress.content.item.component.SREWritableBookContent;
import io.wifi.starrailexpress.content.item.component.SREWrittenBookContent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.packet.EditNewspaperPacket;
import io.wifi.starrailexpress.util.SREItemUtils;
import io.wifi.starrailexpress.util.ShopEntry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.entity.EntityTypeTest;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.ModDataComponentTypes;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.content.block_entity.LotteryMachineBlockEntity;
import org.agmas.noellesroles.content.block_entity.VendingMachinesBlockEntity;
import org.agmas.noellesroles.content.entity.ThrowingKnifeEntity;
import org.agmas.noellesroles.content.item.ChefFoodItem;
import org.agmas.noellesroles.content.item.FireAxeItem;
import org.agmas.noellesroles.content.item.StalkerKnifeItem;
import org.agmas.noellesroles.content.item.ThrowingKnife;
import org.agmas.noellesroles.content.item.ZeroOneFiveShootPayload;
import org.agmas.noellesroles.events.OnVendingMachinesBuyItems;
import org.agmas.noellesroles.game.roles.innocence.broadcaster.BroadcasterPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.monitor.MonitorPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.philanthropist.PhilanthropistPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.pilot.PilotPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.voodoo.VoodooPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.creeper.CreeperPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.executioner.ExecutionerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.manipulator.ManipulatorPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.morphling.MorphlingPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.ninja.NinjaPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.party.PartyPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.shadow_falcon.ShadowFalconPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.stalker.StalkerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.swapper.SwapperPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.mortician.MorticianBodyMakerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.vulture.VulturePlayerComponent;
import org.agmas.noellesroles.packet.*;
import org.agmas.noellesroles.role.BounsRoles;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.agmas.noellesroles.voice.HeliumBuzzPlayerComponent;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;

import java.util.*;
import java.util.function.Predicate;

public class ModPacketsReciever {
  public static void registerPackets() {
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.IdentityScannerRequestC2SPacket.ID,
        (payload, context) -> context.server().execute(() ->
            org.agmas.noellesroles.game.scanner.IdentityScannerService.handleRequest(
                context.player(), payload.pos(), payload.scan())));

    // 对话 NPC：客户端选择对话选项，服务端校验后执行选项配置的命令（如有）
    ServerPlayNetworking.registerGlobalReceiver(DialogSelectC2SPacket.ID, (payload, context) -> {
      context.server().execute(() -> {
        ServerPlayer player = context.player();
        net.minecraft.world.entity.Entity entity = player.serverLevel().getEntity(payload.entityId());
        if (!(entity instanceof org.agmas.noellesroles.content.entity.DialogNpcEntity npc)) {
          return;
        }
        com.google.gson.JsonObject json = org.agmas.noellesroles.dialog.DialogDataManager
            .load(player.server, npc.getDialogId());
        if (json == null || !json.has("nodes") || !json.get("nodes").isJsonObject()) {
          return;
        }
        com.google.gson.JsonObject nodes = json.getAsJsonObject("nodes");
        if (!nodes.has(payload.nodeId()) || !nodes.get(payload.nodeId()).isJsonObject()) {
          return;
        }
        com.google.gson.JsonObject node = nodes.getAsJsonObject(payload.nodeId());
        if (!node.has("options") || !node.get("options").isJsonArray()) {
          return;
        }
        com.google.gson.JsonArray options = node.getAsJsonArray("options");
        if (payload.optionIndex() < 0 || payload.optionIndex() >= options.size()) {
          return;
        }
        com.google.gson.JsonElement element = options.get(payload.optionIndex());
        if (!element.isJsonObject()) {
          return;
        }
        com.google.gson.JsonObject option = element.getAsJsonObject();
        if (option.has("command") && option.get("command").isJsonPrimitive()) {
          String command = option.get("command").getAsString();
          player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), command);
        }
      });
    });

    ServerPlayNetworking.registerGlobalReceiver(VendingMachinesBuyC2SPacket.TYPE, (payload, context) -> {
      context.server().execute(() -> {
        try {
          ServerPlayer player = context.player();
          ServerLevel serverLevel = player.serverLevel();
          BlockEntity blockEntity = serverLevel.getBlockEntity(payload.blockPos());
          if (blockEntity instanceof VendingMachinesBlockEntity vendingMachinesBlockEntity) {
            List<ShopEntry> shops = vendingMachinesBlockEntity.getShops();
            Optional<ShopEntry> selectedEntry = Optional.empty();
            if (payload.slot() >= 0 && payload.slot() < shops.size()) {
              selectedEntry = Optional.of(shops.get(payload.slot()));
            }
            if (selectedEntry.isEmpty()) {
              selectedEntry = shops.stream()
                  .filter(a -> BuiltInRegistries.ITEM.getKey(a.stack().getItem()).toString().equals(payload.item()))
                  .findFirst();
            }
            selectedEntry.ifPresent(entry -> {
              if (!entry.hasEnoughCurrency(player)) {
                String messageKey = entry.currency() == ShopEntry.Currency.MINIGAME_TOKEN
                    ? "noellesroles.not_enough_minigame_token"
                    : "noellesroles.not_enough_money";
                player.displayClientMessage(Component.translatable(messageKey)
                    .withStyle(ChatFormatting.RED), true);
                ServerPlayNetworking.send(player,
                    new VendingBuyMessageCallBackS2CPacket(messageKey));
                player.connection.send(new ClientboundSoundPacket(
                    BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.UI_SHOP_BUY_FAIL),
                    SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 1.0F,
                    0.9F + player.getRandom().nextFloat() * 0.2F, player.getRandom().nextLong()));
                player.connection.send(new ClientboundSoundPacket(
                    BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.UI_SHOP_BUY),
                    SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 1.0F,
                    0.9F + player.getRandom().nextFloat() * 0.2F, player.getRandom().nextLong()));
                SRE.REPLAY_MANAGER.recordStoreBuy(player.getUUID(),
                    BuiltInRegistries.ITEM.getKey(entry.stack().getItem()),
                    entry.stack().getCount(), entry.price());
                return;
              } else {
                if (OnVendingMachinesBuyItems.EVENT.invoker().allowBuy(player, entry)) {
                  if (entry.onBuy(player)) {
                    entry.spendCurrency(player);
                    player.displayClientMessage(Component.translatable("noellesroles.bought_item")
                        .withStyle(ChatFormatting.GREEN), true);
                    ServerPlayNetworking.send(player,
                        new VendingBuyMessageCallBackS2CPacket("noellesroles.bought_item"));
                    player.connection.send(new ClientboundSoundPacket(
                        BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.UI_SHOP_BUY),
                        SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 1.0F,
                        0.9F + player.getRandom().nextFloat() * 0.2F,
                        player.getRandom().nextLong()));
                    SRE.REPLAY_MANAGER.recordStoreBuy(player.getUUID(),
                        BuiltInRegistries.ITEM.getKey(entry.stack().getItem()),
                        entry.stack().getCount(), entry.price());

                  } else {
                    player.displayClientMessage(Component.translatable("noellesroles.cant_buy_item")
                        .withStyle(ChatFormatting.RED), true);
                    ServerPlayNetworking.send(player,
                        new VendingBuyMessageCallBackS2CPacket("noellesroles.cant_buy_item"));
                    player.connection.send(new ClientboundSoundPacket(
                        BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.UI_SHOP_BUY_FAIL),
                        SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 1.0F,
                        0.9F + player.getRandom().nextFloat() * 0.2F,
                        player.getRandom().nextLong()));

                  }
                } else {
                  player.displayClientMessage(Component.translatable("noellesroles.cant_buy_item_event")
                      .withStyle(ChatFormatting.RED), true);
                  ServerPlayNetworking.send(player,
                      new VendingBuyMessageCallBackS2CPacket("noellesroles.cant_buy_item_event"));
                  player.connection.send(new ClientboundSoundPacket(
                      BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.UI_SHOP_BUY_FAIL),
                      SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 1.0F,
                      0.9F + player.getRandom().nextFloat() * 0.2F,
                      player.getRandom().nextLong()));
                }

              }

            });
          }
        } catch (Exception e) {
          e.printStackTrace();
        }
      });
    });
    ServerPlayNetworking.registerGlobalReceiver(LotteryMachineDrawC2SPacket.TYPE, (payload, context) -> {
      context.server().execute(() -> {
        try {
          ServerPlayer player = context.player();
          ServerLevel serverLevel = player.serverLevel();
          BlockEntity blockEntity = serverLevel.getBlockEntity(payload.blockPos());
          if (!(blockEntity instanceof LotteryMachineBlockEntity lotteryMachine)) {
            return;
          }
          if (!lotteryMachine.hasPrizes()) {
            sendLotteryResult(player, payload.blockPos(), false, "noellesroles.lottery.empty", ItemStack.EMPTY);
            playShopSound(player, false);
            return;
          }
          if (!lotteryMachine.canAfford(player)) {
            String messageKey = lotteryMachine.getDrawCurrency() == ShopEntry.Currency.MINIGAME_TOKEN
                ? "noellesroles.not_enough_minigame_token"
                : "noellesroles.not_enough_money";
            sendLotteryResult(player, payload.blockPos(), false, messageKey, ItemStack.EMPTY);
            playShopSound(player, false);
            return;
          }
          Optional<ShopEntry> selected = lotteryMachine.draw(player.getRandom());
          if (selected.isEmpty()) {
            sendLotteryResult(player, payload.blockPos(), false, "noellesroles.lottery.empty", ItemStack.EMPTY);
            playShopSound(player, false);
            return;
          }
          ShopEntry entry = selected.get();
          if (!entry.onBuy(player)) {
            sendLotteryResult(player, payload.blockPos(), false, "noellesroles.cant_buy_item", ItemStack.EMPTY);
            playShopSound(player, false);
            return;
          }
          lotteryMachine.spendDrawCost(player);
          ItemStack result = entry.stack().copy();
          sendLotteryResult(player, payload.blockPos(), true, "noellesroles.lottery.won", result);
          player.displayClientMessage(Component.translatable("noellesroles.lottery.won", result.getHoverName())
              .withStyle(ChatFormatting.GREEN), true);
          playShopSound(player, true);
          SRE.REPLAY_MANAGER.recordStoreBuy(player.getUUID(),
              BuiltInRegistries.ITEM.getKey(result.getItem()), result.getCount(), lotteryMachine.getDrawCost());
        } catch (Exception e) {
          e.printStackTrace();
        }
      });
    });
    ServerPlayNetworking.registerGlobalReceiver(ProblemSetEventC2SPacket.ID, (payload, context) -> {
      if (context.player().hasEffect(ModEffects.SAFE_TIME))// 安全时间
        return;
      ServerPlayer player = context.player();
      boolean isForced = payload.forced();
      var mainHandItem = player.getMainHandItem();
      var offHandItem = player.getOffhandItem();
      if (mainHandItem.is(FunnyItems.PROBLEM_SET)) {
        mainHandItem.shrink(1);
      } else {
        if (offHandItem.is(FunnyItems.PROBLEM_SET)) {
          offHandItem.shrink(1);
        }
      }
      var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());

      if (payload.success()) {
        var psc = SREPlayerShopComponent.KEY.get(player);
        if (isForced) {
          player.displayClientMessage(
              Component.translatable("death_reason.noellesroles.success").withStyle(ChatFormatting.GREEN), true);
          // 没奖励，太抠门了。
        } else {
          if (gameWorldComponent.isRole(player, RedHouseRoles.BAKA)) {
            player.displayClientMessage(
                Component.translatable("message.baka.problem_set.success").withStyle(ChatFormatting.GREEN), true);
            psc.addToBalance(200);
          } else {
            player.displayClientMessage(
                Component.translatable("message.baka.not_baka.problem_set.success").withStyle(ChatFormatting.GREEN),
                true);
            psc.addToBalance(100);
          }
        }
      } else {
        if (gameWorldComponent.isRole(player, RedHouseRoles.BAKA)) {
          player.displayClientMessage(
              Component.translatable("message.baka.problem_set.failed").withStyle(ChatFormatting.YELLOW), true);
          var pmc = SREPlayerMoodComponent.KEY.get(player);
          pmc.setMood(pmc.getMood() * 0.3f);
          return;
        }
        if (!gameWorldComponent.isRunning())
          return;
        if (isForced) {
          player.displayClientMessage(
              Component.translatable("message.exampler.problem_set.failed").withStyle(ChatFormatting.YELLOW),
              true);
          // 如果是小镇做题家给的则杀死玩家
          // 获取所有小镇做题家，给所有小镇做题家同时增加能量
          List<ServerPlayer> allExamplers = player.level().players().stream()
              .filter(p -> p instanceof ServerPlayer && gameWorldComponent.isRole(p, ModRoles.EXAMPLER))
              .map(p -> (ServerPlayer) p)
              .toList();
          ServerPlayer firstKiller = allExamplers.isEmpty() ? null : allExamplers.getFirst();
          for (ServerPlayer killer : allExamplers) {
            var abpc = SREAbilityPlayerComponent.KEY.get(killer);
            abpc.status++;
            // Noellesroles.LOGGER.info("Increase 1");
            if (abpc.status >= 3) {
              if (RoleUtils.insertStackInFreeSlot(killer, ModItems.ExamplerPsychoItemStack.copy())) {
                killer.displayClientMessage(
                    Component.translatable("message.exampler.get_test_psycho").withStyle(ChatFormatting.GOLD),
                    true);
                abpc.status -= 3;
              }
            }
            abpc.sync();
          }
          if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)) {
            var psc = SREPlayerShopComponent.KEY.get(player);
            if (psc.balance >= 100) {
              psc.addToBalance(-100);
              player.displayClientMessage(
                  Component.translatable("message.exampler.xiaozai", 100).withStyle(ChatFormatting.GREEN,
                      ChatFormatting.BOLD),
                  true);
            } else {
              GameUtils.killPlayer(player, true, firstKiller, Noellesroles.id("fail_exam"));
            }
          }
        } else {
          player.displayClientMessage(
              Component.translatable("message.baka.not_baka.problem_set.failed").withStyle(ChatFormatting.YELLOW),
              true);
          // 如果是baka给的则杀死玩家
          if (GameUtils.isPlayerAliveAndSurvival(player)) {
            GameUtils.killPlayer(player, true, null, Noellesroles.id("baka"));
          }
        }
        // player.displayClientMessage(Component.literal("Failed"), true);
      }
    });
    ServerPlayNetworking.registerGlobalReceiver(ChefCookC2SPacket.ID, (payload, context) -> {
      final var player = context.player();
      if (SREItemUtils.countItem(player, ModPacketsReciever::isChefCookableFood) < 1
          || SREItemUtils.countItem(player, ModItems.FOOD_STUFF) < 2) {
        player.displayClientMessage(Component.translatable("screen.noellesroles.chef.not_enough_food_stuff")
            .withStyle(ChatFormatting.RED), true);
        return;
      }
      shrinkMatchingItems(player, ModPacketsReciever::isChefCookableFood, 1);
      shrinkMatchingItems(player, foodStuff -> foodStuff.is(ModItems.FOOD_STUFF), 2);
      var cooked_food = ModItems.COOKED_FOOD.getDefaultInstance();
      cooked_food.set(ModDataComponentTypes.COOKED, ModDataComponentTypes.cookedFood(payload.cookInfo()));
      ChefFoodItem.randomModel(cooked_food);
      RoleUtils.insertStackInFreeSlot(player, cooked_food);
    });
    // 厨师「客户端」食物盘 / 饮料盘：客户端右键命中盘子时改发本包（服务端做放入 / 取出记账）
    ServerPlayNetworking.registerGlobalReceiver(ChefTrayInteractC2SPacket.ID, (payload, context) ->
        context.server().execute(() -> org.agmas.noellesroles.game.roles.neutral.chef.ChefTrayManager
            .onRightClick(context.player(), payload.pos())));
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.MORPH_PACKET, (payload, context) -> {
      if (context.player().hasEffect(ModEffects.SAFE_TIME))// 安全时间
        return;
      SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
          .get(context.player().level());
      SREAbilityPlayerComponent abilityPlayerComponent = (SREAbilityPlayerComponent) SREAbilityPlayerComponent.KEY
          .get(context.player());

      if (payload.player() == null)
        return;
      Player targetPlayer = context.player().level().getPlayerByUUID(payload.player());
      if (targetPlayer == null)
        return;

      boolean isVoodoo = gameWorldComponent.isRole(context.player(), ModRoles.VOODOO);
      if (isVoodoo || gameWorldComponent.isRole(context.player(), BounsRoles.LENGXIAO)) {
        // 巫毒/冷霄使用共享技能冷却。
        if (abilityPlayerComponent.cooldown > 0)
          return;
        abilityPlayerComponent.cooldown = GameConstants.getInTicks(0,
            NoellesRolesConfig.HANDLER.instance().voodooCooldown);
        abilityPlayerComponent.sync();
        VoodooPlayerComponent voodooPlayerComponent = (VoodooPlayerComponent) VoodooPlayerComponent.KEY
            .get(context.player());
        voodooPlayerComponent.setTarget(payload.player());
        if (isVoodoo && targetPlayer != context.player()) {
          org.agmas.noellesroles.game.roles.neutral.chara.CharaCrossRole.onVoodooBound(context.player(), targetPlayer);
        }

        // 回放记录：巫毒师/冷笑绑定玩家
        SRE.REPLAY_MANAGER.recordCustomEvent(
            Component.translatable("replay.event.voodoo.bind",
                GameReplayUtils.getReplayPlayerDisplayText(context.player(), true),
                GameReplayUtils.getReplayPlayerDisplayText(targetPlayer, true)));

      }
      // 占卜家：背包界面点击玩家头像选中占卜目标（复用变形包通道，不消耗冷却）
      if (gameWorldComponent.isRole(context.player(), ModRoles.DIVINER)) {
        io.wifi.starrailexpress.api.data.RoleData
            .getOptional(org.agmas.noellesroles.role_data.innocence.DivinerRoleData.class, context.player())
            .ifPresent(d -> d.setTarget(payload.player()));
      }
      if (gameWorldComponent.isRole(context.player(), ModRoles.MORPHLING)) {
        MorphlingPlayerComponent morphlingPlayerComponent = (MorphlingPlayerComponent) MorphlingPlayerComponent.KEY
            .get(context.player());
        // 变形使用自身独立冷却（morphTicks，负值表示冷却中），不受举刀假人共享技能冷却影响。
        if (morphlingPlayerComponent.getMorphTicks() != 0)
          return;
        morphlingPlayerComponent.startMorph(payload.player());
      }
    });
    // Hacker target selection packet handler
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.BlackkeSelectTargetC2SPacket.ID, (payload, context) -> {
      var hacker = context.player();
      context.server().execute(() -> {
        if (hacker.hasEffect(ModEffects.SAFE_TIME)) return; // Safe time
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(hacker.level());
        if (!gameWorldComponent.isRunning()) return;
        if (!gameWorldComponent.isRole(hacker, ModRoles.BLACKKE)) return;

        if (payload.target() == null) return;
        var target = hacker.level().getPlayerByUUID(payload.target());
        if (target == null) return;
        if (!(target instanceof ServerPlayer targetServerPlayer)) return;

        var blackkeComponent = org.agmas.noellesroles.game.roles.innocence.blackke.BlackkePlayerComponent.KEY.get(hacker);
        blackkeComponent.useSkillOnTarget(targetServerPlayer);
      });
    });

    ServerPlayNetworking.registerGlobalReceiver(ZhensouzheLinkPacket.ID, (payload, context) ->
        org.agmas.noellesroles.game.roles.innocence.zhensouzhe.ZhensouzheHandler.link(context.player(), payload));

    // 幻魔者恼鬼召唤目标选择包处理
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.HuanmozheVexTargetC2SPacket.ID, (payload, context) -> {
      var caster = context.player();
      context.server().execute(() -> {
        if (caster.hasEffect(ModEffects.SAFE_TIME)) return;
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(caster.level());
        if (!gameWorldComponent.isRunning()) return;
        if (!gameWorldComponent.isRole(caster, ModRoles.HUANMOZHE)) return;

        if (payload.target() == null) return;
        var target = caster.level().getPlayerByUUID(payload.target());
        if (target == null) return;
        if (!(target instanceof ServerPlayer targetServerPlayer)) return;

        var comp = org.agmas.noellesroles.component.ModComponents.HUANMOZHE.get(caster);
        if (comp == null) return;
        if (comp.skillStorage <= 0 || comp.vexDurationTimer > 0) return;
        // 仅可对平民阵营释放
        if (!gameWorldComponent.isInnocent(targetServerPlayer)) {
          caster.displayClientMessage(
              net.minecraft.network.chat.Component.translatable("message.noellesroles.huanmozhe.target_not_innocent")
                  .withStyle(net.minecraft.ChatFormatting.RED), true);
          return;
        }
        boolean success = comp.summonVexes(caster, targetServerPlayer);
        if (success) {
          comp.skillStorage--;
          comp.sync();
        }
      });
    });


    // 慈善家捐赠数据包处理
    ServerPlayNetworking.registerGlobalReceiver(PhilanthropistC2SPacket.ID, (payload, context) -> {
      var philanthropist = context.player();
      context.server().execute(() -> {
        if (philanthropist.hasEffect(ModEffects.SAFE_TIME)) return;
        if (payload.targetPlayer() == null) return;
        var target = philanthropist.level().getPlayerByUUID(payload.targetPlayer());
        if (!(target instanceof ServerPlayer targetPlayer)) return;

        var comp = PhilanthropistPlayerComponent.KEY.get(philanthropist);
        if (comp != null) {
          comp.useSkillOnTarget(targetPlayer);
        }
      });
    });


    // newspaperHandler
    ServerPlayNetworking.registerGlobalReceiver(EditNewspaperPacket.ID, (payload, context) -> {
      var player = context.player();
      var mainHandItem = player.getMainHandItem();
      if (mainHandItem.is(ModItems.NEWSPAPER)) {
        var titOpt = payload.title();
        if (titOpt.isPresent()) {
          var list = new ArrayList<Filterable<Component>>();
          for (var p : payload.pages()) {
            list.add(Filterable.passThrough(Component.literal(p)));
          }
          String title = titOpt.get();
          if (title.length() >= SREWrittenBookContent.TITLE_MAX_LENGTH) {
            title = title.substring(0, SREWrittenBookContent.TITLE_MAX_LENGTH);
          }
          String shortTitle = title;
          if (shortTitle.length() >= 10) {
            shortTitle = shortTitle.substring(0, 8) + "...";
          }
          mainHandItem.set(SREDataComponentTypes.WRITTEN_BOOK_CONTENT,
              new SREWrittenBookContent(Filterable.passThrough(title), player.getScoreboardName(), list, true));
          mainHandItem.set(DataComponents.ITEM_NAME,
              Component.translatable("item.noellesroles.newspaper.name",
                  Component.translatable("item.noellesroles.newspaper.title.warp", shortTitle)
                      .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)));

          if (mainHandItem.has(SREDataComponentTypes.WRITABLE_BOOK_CONTENT)) {
            mainHandItem.remove(SREDataComponentTypes.WRITABLE_BOOK_CONTENT);
          }
        } else {
          var list = new ArrayList<Filterable<String>>();
          for (var p : payload.pages()) {
            list.add(Filterable.passThrough(p));
          }
          mainHandItem.set(DataComponents.ITEM_NAME,
              Component.translatable("item.noellesroles.newspaper.draft",
                  Component.translatable("item.noellesroles.newspaper.draft.warp", player.getName()).withStyle(
                      ChatFormatting.ITALIC, ChatFormatting.GRAY)));
          mainHandItem.set(SREDataComponentTypes.WRITABLE_BOOK_CONTENT, new SREWritableBookContent(list));
        }
      }
    });
    // 静语者技能数据包处理
    ServerPlayNetworking.registerGlobalReceiver(SilencerC2SPacket.ID, (payload, context) -> {
      if (context.player().hasEffect(ModEffects.SAFE_TIME))
        return;
      SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
          .get(context.player().level());
      if (payload.targetPlayer() == null)
        return;
      if (context.player().level().getPlayerByUUID(payload.targetPlayer()) == null)
        return;
      if (gameWorldComponent.isRole(context.player(), ModRoles.SILENCER)) {
        org.agmas.noellesroles.game.roles.killer.silencer.SilencerPlayerComponent silencerComponent = org.agmas.noellesroles.game.roles.killer.silencer.SilencerPlayerComponent.KEY
            .get(context.player());
        if (silencerComponent != null) {
          silencerComponent.startSkill(payload.targetPlayer());
        }
      }
    });

    // 静语者帮助数据包处理（其他玩家右键静语者目标）
    ServerPlayNetworking.registerGlobalReceiver(SilencerHelpC2SPacket.ID, (payload, context) -> {
      ServerPlayer helper = context.player();
      ServerPlayer targetPlayer = context.player().level().getServer().getPlayerList()
          .getPlayer(payload.targetPlayer());
      if (targetPlayer == null)
        return;
      if (!GameUtils.isPlayerAliveAndSurvival(helper))
        return;
      if (!GameUtils.isPlayerAliveAndSurvival(targetPlayer))
        return;
      // Find the silencer who has targetPlayer as their target
      targetPlayer.level().players().forEach(p -> {
        if (p instanceof ServerPlayer sp && GameUtils.isPlayerAliveAndSurvival(sp)) {
          SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(sp.level());
          if (gw.isRole(sp, ModRoles.SILENCER)) {
            org.agmas.noellesroles.game.roles.killer.silencer.SilencerPlayerComponent sc = org.agmas.noellesroles.game.roles.killer.silencer.SilencerPlayerComponent.KEY
                .get(sp);
            if (sc != null && sc.phase == 2 && targetPlayer.getUUID().equals(sc.targetUUID)) {
              sc.helpTarget();
              // 提示帮助者
              helper.displayClientMessage(
                  Component.translatable("message.noellesroles.silencer.help_success"),
                  true);
            }
          }
        }
      });
    });

    ServerPlayNetworking.registerGlobalReceiver(NinjaAbilityC2SPacket.ID, (payload, context) -> {
      if (RoleSkill.blockForSpectator(context.player()))
        return;
      NinjaPlayerComponent comp = NinjaPlayerComponent.KEY.get(context.player());
      if (comp != null)
        comp.useAbility();
    });
    // 巫师“盔甲护身”：在背包选择玩家后赋予护盾
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.WizardShieldC2SPacket.ID,
        (payload, context) -> {
          if (context.player().hasEffect(ModEffects.SAFE_TIME))
            return;
          SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(context.player().level());
          if (payload.player() == null)
            return;
          if (!gameWorldComponent.isRole(context.player(), ModRoles.WIZARD))
            return;
          var wizard = io.wifi.starrailexpress.api.data.RoleData.getNullable(org.agmas.noellesroles.role_data.killer.WizardRoleData.class, context.player());
          if (wizard == null || wizard.selectedSpell != org.agmas.noellesroles.role_data.killer.WizardRoleData.Spell.ARMOR)
            return;
          var target = context.player().level().getPlayerByUUID(payload.player());
          if (target instanceof ServerPlayer stp) {
            wizard.grantShieldTo((ServerPlayer) context.player(), stp);
          }
        });

    // 魔法师「变形术」：在背包选择玩家后把目标随机变成动物（花费 / 冷却 / 校验都在 MageRole 里）
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.MagePolymorphC2SPacket.ID,
        (payload, context) -> {
          var caster = context.player();
          context.server().execute(
              () -> org.agmas.noellesroles.game.roles.innocence.mage.MageRole.castPolymorph(caster, payload.target()));
        });

    // 操纵师数据包处理
    ServerPlayNetworking.registerGlobalReceiver(WizardSwitchSpellC2SPacket.ID, (payload, context) -> {
      ServerPlayer player = context.player();
      if (player.hasEffect(ModEffects.SAFE_TIME))
        return;
      if (RoleSkill.blockForSpectator(player))
        return;
      SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
      if (!gameWorldComponent.isSkillAvailable)
        return;
      if (!gameWorldComponent.isRole(player, ModRoles.WIZARD))
        return;
      io.wifi.starrailexpress.api.data.RoleData.getOptional(org.agmas.noellesroles.role_data.killer.WizardRoleData.class, player).ifPresent(org.agmas.noellesroles.role_data.killer.WizardRoleData::cycleSpell);
    });

    ServerPlayNetworking.registerGlobalReceiver(ModPackets.MANIPULATOR_PACKET, (payload, context) -> {
      if (context.player().hasEffect(ModEffects.SAFE_TIME))// 安全时间
        return;
      SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
          .get(context.player().level());
      SREAbilityPlayerComponent abilityPlayerComponent = (SREAbilityPlayerComponent) SREAbilityPlayerComponent.KEY
          .get(context.player());

      if (payload.player() == null)
        return;
      if (abilityPlayerComponent.cooldown > 0)
        return;
      if (context.player().level().getPlayerByUUID(payload.player()) == null)
        return;

      if (gameWorldComponent.isRole(context.player(), ModRoles.MANIPULATOR)) {
        // 获取操纵师组件并设置目标；校验（标记/距离/事件）与冷却由 setTarget 内部处理
        ManipulatorPlayerComponent manipulatorPlayerComponent = (ManipulatorPlayerComponent) ManipulatorPlayerComponent.KEY
            .get(context.player());
        manipulatorPlayerComponent.setTarget(payload.player());
      }
    });

    // 阿蒙背包点选玩家包：附身到点选的成熟宿主身上（进入附身）。校验由 setPossessTarget 内部处理。
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.AMON_SELECT_TARGET_PACKET, (payload, context) -> {
      if (context.player().hasEffect(ModEffects.SAFE_TIME))// 安全时间
        return;
      if (payload.player() == null)
        return;
      SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
          .get(context.player().level());
      if (gameWorldComponent.isRole(context.player(), ModRoles.AMON)) {
        var amonData = io.wifi.starrailexpress.api.data.RoleData.getNullable(org.agmas.noellesroles.role_data.neutral.AmonRoleData.class, context.player());
        if (amonData != null) amonData.setPossessTarget(payload.player());
      }
    });

    // 木乃伊诅咒选人包：对点选的存活玩家施加一层诅咒，成功后才记入技能1冷却（层数已满/目标无效不进 CD）
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.packet.MunaiyiCurseSelectC2SPacket.ID, (payload, context) -> {
          ServerPlayer player = context.player();
          if (player.hasEffect(ModEffects.SAFE_TIME))// 安全时间
            return;
          if (payload.target() == null)
            return;
          if (RoleSkill.blockForSpectator(player))
            return;
          SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
              .get(player.level());
          if (!gameWorldComponent.isSkillAvailable)
            return;
          if (!gameWorldComponent.isRole(player, ModRoles.MUNAIYI_DESERT))
            return;
          var comp = org.agmas.noellesroles.game.roles.neutral.munaiyi_desert.MunaiyiDesertPlayerComponent.KEY
              .maybeGet(player).orElse(null);
          if (comp == null)
            return;
          SREAbilityPlayerComponent ability = (SREAbilityPlayerComponent) SREAbilityPlayerComponent.KEY.get(player);
          if (!ability.canUseSkill(
              org.agmas.noellesroles.game.roles.neutral.munaiyi_desert.MunaiyiDesertPlayerComponent.SKILL_CURSE))
            return;
          if (!(player.level().getPlayerByUUID(payload.target()) instanceof ServerPlayer target))
            return;
          if (!comp.applyCurse(target))
            return;
          RoleSkill.getDefinitions(ModRoles.MUNAIYI_DESERT).stream()
              .filter(d -> d.id().equals(
                  org.agmas.noellesroles.game.roles.neutral.munaiyi_desert.MunaiyiDesertPlayerComponent.SKILL_CURSE))
              .findFirst()
              .ifPresent(ability::markSkillUsed);
        });

    // 操纵师附身移动输入包：驱动被操控目标移动，或请求结束操控
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.packet.ManipulatorControlInputC2SPacket.ID, (payload, context) -> {
          ManipulatorPlayerComponent manipulatorPlayerComponent = (ManipulatorPlayerComponent) ManipulatorPlayerComponent.KEY
              .get(context.player());
          if (!manipulatorPlayerComponent.isControlling || manipulatorPlayerComponent.target == null)
            return;
          if (payload.stop()) {
            manipulatorPlayerComponent.stopControl(false);
            return;
          }
          var targetPlayer = context.player().level().getPlayerByUUID(manipulatorPlayerComponent.target);
          if (targetPlayer == null)
            return;
          var inControlCCA = org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA.KEY.get(targetPlayer);
          // 校验：发送者确实是该目标的操控者
          if (!context.player().getUUID().equals(inControlCCA.controller))
            return;
          inControlCCA.applyControlInput(payload.movementBits(), payload.yaw(), payload.pitch());
        });

    // 操纵师附身期间：以目标身份释放目标自身技能（冷却记在目标身上）
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.packet.ManipulatorAbilityC2SPacket.ID, (payload, context) -> {
          ManipulatorPlayerComponent manipulatorPlayerComponent = (ManipulatorPlayerComponent) ManipulatorPlayerComponent.KEY
              .get(context.player());
          if (!manipulatorPlayerComponent.isControlling || manipulatorPlayerComponent.target == null)
            return;
          var targetPlayer = context.player().level().getPlayerByUUID(manipulatorPlayerComponent.target);
          if (!(targetPlayer instanceof net.minecraft.server.level.ServerPlayer targetServerPlayer))
            return;
          var inControlCCA = org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA.KEY.get(targetPlayer);
          if (!context.player().getUUID().equals(inControlCCA.controller))
            return;
          RoleSkill.beginUsePossessed(targetServerPlayer);
        });

    // 密客：无人机远程驱动（本体不动，客户端把相机绑到无人机后转发按键）
    ServerPlayNetworking.registerGlobalReceiver(
            org.agmas.noellesroles.packet.CipherDroneControlC2SPacket.ID, (payload, context) -> {
              var sp = context.player();
              var comp = org.agmas.noellesroles.game.roles.neutral.cipher.CipherPlayerComponent.KEY.get(sp);
              var drone = comp.getDroneRef();
              if (drone != null && sp.getUUID().equals(drone.getOwner())) {
                drone.applyControlInput(payload.movementBits(), payload.yaw(), payload.pitch());
              }
            });

    // 密客：拼写 finish 完成 → 关闭无人机
    ServerPlayNetworking.registerGlobalReceiver(
            org.agmas.noellesroles.packet.CipherCloseDroneC2SPacket.ID, (payload, context) -> {
              org.agmas.noellesroles.game.roles.neutral.cipher.CipherPlayerComponent
                      .KEY.get(context.player()).requestClose();
            });

      ServerPlayNetworking.registerGlobalReceiver(TryThrowItemPacket.ID, (payload, context) -> {
      final var player = context.player();
      if (player.isSpectator())
        return;
      if (player.hasEffect(ModEffects.SAFE_TIME))// 安全时间
        return;
      ItemStack mainHandItem = player.getMainHandItem();
      if (mainHandItem.getItem() instanceof ThrowingKnife tk) {
        // 丢弃键投掷允许绕过普通刺击长冷却，但不能绕过刺客的开局限制。
        if (RoleData.test(AssassinRoleData.class, player, AssassinRoleData::isKnifeLocked))
          return;
        ItemCooldowns cooldowns1 = player.getCooldowns();
        Map<Item, ItemCooldowns.CooldownInstance> cooldowns = cooldowns1.cooldowns;
        if (GameUtils.isPlayerAliveAndSurvival(player) && cooldowns1.isOnCooldown(tk)
            && cooldowns.get(tk).endTime - cooldowns1.tickCount <= 20)
          return;
        if (!player.isCreative())
          mainHandItem.shrink(1);
        if (!cooldowns1.isOnCooldown(tk)) {
          cooldowns1.addCooldown(tk, 20);
        }
        ThrowingKnifeEntity entity = new ThrowingKnifeEntity(ModEntities.THROWING_KNIFE, player, player.level(),
            tk.getDefaultInstance());

        entity.setPos(player.getEyePosition().add(0, 0, 0));
        entity.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0f, 1.3f, 1.0f);
        entity.setOwner(player);
        player.level().addFreshEntity(entity);
        player.swing(InteractionHand.MAIN_HAND);
        ServerLevel serverLevel = player.serverLevel();
        if (mainHandItem.is(ModItems.THROWING_KNIFE)) {
          serverLevel.players().forEach(p -> {
            serverLevel.playSound(p, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.TRIDENT_THROW,
                SoundSource.PLAYERS, 1.0f, 1.0f);
          });
        }
      }
      if (player.getMainHandItem().getItem() instanceof StalkerKnifeItem stalkerKnifeItem) {
        if (SREGameWorldComponent.KEY.get(player.level()).isRole(player.getUUID(), ModRoles.STALKER)) {
          StalkerPlayerComponent stalkerPlayerComponent = StalkerPlayerComponent.KEY.get(player);
          if (stalkerPlayerComponent.phase == 3 && !stalkerPlayerComponent.isDashOnCooldown()) {
            if (stalkerKnifeItem.tryDashAttack(player, player.getMainHandItem(), player.serverLevel())) {
              stalkerPlayerComponent.dashCooldown = 50;
            }
          }
        }
      }
      // 阴阳剑Q键突进
      if (player.getMainHandItem()
          .getItem() instanceof org.agmas.noellesroles.game.roles.neutral.monokuma.YinYangSwordItem) {
        if (SREGameWorldComponent.KEY.get(player.level()).isRole(player.getUUID(), ModRoles.MONOKUMA)) {
          var comp = RoleData.getNullable(MonokumaRoleData.class, player);
          if (comp != null && comp.phase == 2) {
            org.agmas.noellesroles.game.roles.neutral.monokuma.YinYangSwordItem.performDashAttack(player);
          }
        }
      }
    });
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.VULTURE_PACKET, (payload, context) -> {
      final var player = context.player();
      SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
          .get(player.level());
      if (context.player().hasEffect(ModEffects.SAFE_TIME))// 安全时间
        return;
      if (!gameWorldComponent.isSkillAvailable) {
        player.displayClientMessage(
            Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
        return;
      }
      SREAbilityPlayerComponent abilityPlayerComponent = (SREAbilityPlayerComponent) SREAbilityPlayerComponent.KEY
          .get(player);

      boolean isVulture = gameWorldComponent.isRole(player, ModRoles.VULTURE);
      // 扮演者伪装为乌鸦时同样可以食尸（后续非秃鹫分支不依赖职业组件，无需额外伪装）
      boolean isWuyage = gameWorldComponent.isRole(player, ModRoles.WUYAGE_NANBANJIUUBIEBAN)
          || org.agmas.noellesroles.game.roles.killer.banyanzhe.BanyanzhePlayerComponent
              .isDisguisedAs(player, ModRoles.WUYAGE_NANBANJIUUBIEBAN_ID);
      if ((isVulture || isWuyage)
          && GameUtils.isPlayerAliveAndSurvival(player)) {
        if (abilityPlayerComponent.cooldown > 0)
          return;
        abilityPlayerComponent.sync();
        List<PlayerBodyEntity> playerBodyEntities = player.level().getEntities(
            EntityTypeTest.forExactClass(PlayerBodyEntity.class), player.getBoundingBox().inflate(10),
            (playerBodyEntity -> {
              return playerBodyEntity.getUUID().equals(payload.playerBody());
            }));
        if (!playerBodyEntities.isEmpty()) {
          PlayerBodyEntityComponent bodyDeathReasonComponent = PlayerBodyEntityComponent.KEY
              .get(playerBodyEntities.getFirst());
          if (!bodyDeathReasonComponent.vultured) {
            abilityPlayerComponent.cooldown = GameConstants.getInTicks(0,
                isVulture ? NoellesRolesConfig.HANDLER.instance().vultureEatCooldown
                    : NoellesRolesConfig.HANDLER.instance().wuyageEatCooldown);
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 2));
            if (isVulture) {
              VulturePlayerComponent vulturePlayerComponent = VulturePlayerComponent.KEY
                  .get(player);
              vulturePlayerComponent.bodiesEaten++;
              vulturePlayerComponent.sync();
              if (vulturePlayerComponent.bodiesEaten >= vulturePlayerComponent.bodiesRequired) {
                ArrayList<SRERole> shuffledKillerRoles = new ArrayList<>(Noellesroles.getEnableKillerRoles());
                shuffledKillerRoles.removeIf(role -> role.identifier().equals(ModRoles.EXECUTIONER_ID)
                    || role.identifier().equals(ModRoles.POISONER_ID)
                    || role.identifier().equals(ModRoles.WATER_GHOST_ID)
                    || role.identifier().equals(ModRoles.DIO_ID)
                    || Harpymodloader.VANNILA_ROLES.contains(role) || !role.canUseKiller()
                    || HarpyModLoaderConfig.HANDLER.instance().getDisabled()
                        .contains(role.identifier().getPath()));
                if (shuffledKillerRoles.isEmpty())
                  shuffledKillerRoles.add(TMMRoles.KILLER);
                Collections.shuffle(shuffledKillerRoles);

                SREPlayerShopComponent playerShopComponent = (SREPlayerShopComponent) SREPlayerShopComponent.KEY
                    .get(player);
                // 保存变成杀手之前的金币数量
                int originalBalance = playerShopComponent.balance;
                final var first = shuffledKillerRoles.getFirst();
                // gameWorldComponent.addRole(player, first);
                // ModdedRoleAssigned.EVENT.invoker().assignModdedRole(player,
                // first);
                RoleUtils.changeRole(player, first);
                // 继承变成杀手之前的40%金币 + 100 金币
                playerShopComponent.setBalance((int) ((float) originalBalance * 0.4));
                playerShopComponent.addToBalance(100);

                // 播放全场音效
                player.level().playSound(null, player.blockPosition(),
                    SoundEvents.HOGLIN_CONVERTED_TO_ZOMBIFIED,
                    SoundSource.MASTER, 2.0F, 1.0F);

                RoleUtils.sendWelcomeAnnouncement(player);
              }
            }

            bodyDeathReasonComponent.vultured = true;
            bodyDeathReasonComponent.sync();
          }
        }

      }
    });
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.SWAP_PACKET, (payload, context) -> {
      SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
          .get(context.player().level());
      if (context.player().hasEffect(ModEffects.SAFE_TIME))// 安全时间
        return;
      if (gameWorldComponent.isRole(context.player(), ModRoles.SWAPPER)) {
        SREAbilityPlayerComponent abilityPlayerComponent = SREAbilityPlayerComponent.KEY
            .get(context.player());
        if (!abilityPlayerComponent.canUseAbility())
          return;

        if (payload.player() != null && payload.player2() != null) {
          if (context.player().level().getPlayerByUUID(payload.player()) != null &&
              context.player().level().getPlayerByUUID(payload.player2()) != null) {

            SwapperPlayerComponent swapperComponent = ModComponents.SWAPPER.get(context.player());
            if (!swapperComponent.isSwapping) {
              swapperComponent.startSwap(payload.player(), payload.player2());
            }
          }
        }
      }
    });

    ServerPlayNetworking.registerGlobalReceiver(ModPackets.EXECUTIONER_SELECT_TARGET_PACKET,
        (payload, context) -> {
          // 检查是否启用了手动选择目标功能
          if (!NoellesRolesConfig.HANDLER.instance().executionerCanSelectTarget) {
            return; // 如果未启用，则忽略该数据包
          }
          SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
              .get(context.player().level());
          if (gameWorldComponent.isRole(context.player(), ModRoles.EXECUTIONER)) {
            ExecutionerPlayerComponent executionerPlayerComponent = ExecutionerPlayerComponent.KEY
                .get(context.player());
            if (executionerPlayerComponent.targetSelected)
              return;

            if (payload.target() != null) {
              Player targetPlayer = context.player().level().getPlayerByUUID(payload.target());
              if (targetPlayer != null && GameUtils.isPlayerAliveAndSurvival(targetPlayer)) {
                if (gameWorldComponent.getRole(targetPlayer).isInnocent()) {
                  executionerPlayerComponent.setTarget(payload.target());
                } else {
                  context.player().displayClientMessage(
                      Component.translatable("message.error.executioner.invalid_target"), true);
                }
              } else {
                context.player().displayClientMessage(
                    Component.translatable("message.error.executioner.target_not_found"), true);
              }
            }
          }
        });
    ServerPlayNetworking.registerGlobalReceiver(GamblerSelectRoleC2SPacket.ID,
        new GamblerSelectRoleC2SPacket.Receiver());

    // 神父咏诵：客户端提交一句台词，服务端校验并推进
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.packet.PriestChantC2SPacket.ID,
        (payload, context) ->
          context.server().execute(() ->
            org.agmas.noellesroles.game.roles.neutral.priest.PriestRole.submitLyric(
                context.player(), payload.text())));

    // 机动者滑铲：客户端只上报「疾跑中按下蹲键」/「滑铲中按下跳键」，位移与体力消耗由服务端结算
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.packet.JidongzheSlideC2SPacket.ID,
        (payload, context) ->
          context.server().execute(() -> {
            if (payload.slideJump()) {
              org.agmas.noellesroles.game.roles.innocence.jidongzhe.JidongzheRole.trySlideJump(context.player());
            } else {
              org.agmas.noellesroles.game.roles.innocence.jidongzhe.JidongzheRole.trySlide(context.player());
            }
          }));

    // 玩偶制作器：客户端提交「玩家名或 UUID」，服务端解析档案并产出该玩家的玩偶
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.packet.PlushMakerCraftC2SPacket.ID,
        (payload, context) ->
          context.server().execute(() ->
            org.agmas.noellesroles.content.block.PlushMakerBlock.craftFor(
                context.player(), payload.playerId())));

    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.BroadcasterC2SPacket.ID,
        (payload, context) -> {
          SREAbilityPlayerComponent abilityPlayerComponent = SREAbilityPlayerComponent.KEY
              .get(context.player());
          SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(context.player().level());
          SREPlayerShopComponent playerShopComponent = SREPlayerShopComponent.KEY.get(context.player());
          if (!GameUtils.isPlayerAliveAndSurvival(context.player())) {
            context.player().displayClientMessage(
                Component.translatable("message.noellesroles.fuck_death_send"),
                true);
            return;
          }

          // 模仿者使用广播员能力
          if (gameWorldComponent.isRole(context.player(), ModRoles.IMITATOR)) {
            org.agmas.noellesroles.game.roles.killer.imitator.ImitatorPlayerComponent imitComp = org.agmas.noellesroles.component.ModComponents.IMITATOR
                .get(context.player());
            if (!payload.onlySave()) {
              imitComp.useMessageAbility(context.player(), payload.message());
            }
            return;
          }

          if (gameWorldComponent.isRole(context.player(), ModRoles.BROADCASTER)) {
            BroadcasterPlayerComponent comp = BroadcasterPlayerComponent.KEY.get(context.player());
            String message = payload.message();
            boolean onlySave = payload.onlySave();
            if (onlySave) {
              comp.setStoredStr(message);
              return;
            }
            if (playerShopComponent.balance < 50) {
              context.player().displayClientMessage(
                  Component.translatable("message.noellesroles.insufficient_funds"),
                  true);
              comp.setStoredStr(message);
              if (context.player() instanceof ServerPlayer) {
                ServerPlayer player = (ServerPlayer) context.player();
                player.connection.send(new ClientboundSoundPacket(
                    BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.UI_SHOP_BUY_FAIL),
                    SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 1.0F,
                    0.9F + player.getRandom().nextFloat() * 0.2F, player.getRandom().nextLong()));
              }
              return;
            }
            if (message.length() > 256) {
              message = message.substring(0, 256);
            }
            if (comp != null) {
              comp.setStoredStr("");
            }
            playerShopComponent.balance -= 50;
            playerShopComponent.sync();

            // 记录广播员发送的消息
            Noellesroles.LOGGER.info("[Broadcaster] {} sent broadcast: {}", context.player().getName().getString(),
                message);

            for (ServerPlayer player : Objects.requireNonNull(context.player().getServer())
                .getPlayerList().getPlayers()) {
              org.agmas.noellesroles.packet.BroadcastMessageS2CPacket packet = new org.agmas.noellesroles.packet.BroadcastMessageS2CPacket(
                  Component.translatable("message.noellesroles.broadcaster.general",
                      Component.literal(message).withStyle(ChatFormatting.WHITE))
                      .withStyle(ChatFormatting.GREEN));
              net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player, packet);
            }
            abilityPlayerComponent.cooldown = 0;
            abilityPlayerComponent.sync();
          }
        });

    ServerPlayNetworking.registerGlobalReceiver(ModPackets.ABILITY_PACKET, (payload, context) -> {
      if (FakeSteveDirector.handleAbilityInput(context.player())) return;
      if (context.player().hasEffect(ModEffects.SAFE_TIME))// 安全时间
        return;
      RoleSkill.beginUseShifted(context.player());
    });
    ServerPlayNetworking.registerGlobalReceiver(UnifiedSkillInputC2SPacket.ID, (payload, context) -> {
      if (FakeSteveDirector.isReplaced(context.player())) {
        if (payload.phase() == RoleSkill.Phase.PRESS) FakeSteveDirector.handleAbilityInput(context.player());
        return;
      }
      if (context.player().hasEffect(ModEffects.SAFE_TIME)) {
        return;
      }
      RoleSkill.beginUse(context.player(), payload.target(), payload.slot(), payload.phase(), payload.forceShifted());
    });
    ServerPlayNetworking.registerGlobalReceiver(UnifiedSkillSelectC2SPacket.ID,
        (payload, context) -> {
          if (!FakeSteveDirector.isReplaced(context.player())) {
            if (org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRole.data(context.player()) != null)
              org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRole.selectSkill(context.player(), payload.slot());
            else RoleSkill.selectSkill(context.player(), payload.slot());
          }
        });
    ServerPlayNetworking.registerGlobalReceiver(AbilityWithTargetC2SPacket.ID, (payload, context) -> {
      if (FakeSteveDirector.handleAbilityInput(context.player())) return;
      RoleSkill.beginUseShiftedWithTarget(context.player(), payload.target());
    });
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.INSANE_KILLER_ABILITY_PACKET, (payload, context) -> {
      if (context.player().hasEffect(ModEffects.SAFE_TIME))// 安全时间
        return;
      if (RoleSkill.blockForSpectator(context.player()))
        return;
      ServerPlayer player = (ServerPlayer) context.player();
      var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
      if (!gameWorldComponent.isSkillAvailable) {
        player.displayClientMessage(
            Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
        return;
      }
      RoleSkill.beforeUse(player, ModRoles.INSANE_KILLER);
      InsaneKillerPlayerComponent component = InsaneKillerPlayerComponent.KEY.get(player);

      // 检查冷却
      if (component.cooldown > 0 && !component.isActive)
        return;

      component.toggleAbility();
      component.sync();
      RoleSkill.afterUse(player, ModRoles.INSANE_KILLER);
    });
    ServerPlayNetworking.registerGlobalReceiver(RecorderC2SPacket.TYPE, RecorderC2SPacket::handle);
    ServerPlayNetworking.registerGlobalReceiver(MercenaryContractSignC2SPacket.TYPE,
        MercenaryContractSignC2SPacket::handle);

    // 毒针命中包处理：与刀同构，客户端只报实体 id，服务端复检后结算（逻辑见 ToxinStabPayload#handle）
    ServerPlayNetworking.registerGlobalReceiver(ToxinStabPayload.ID, ToxinStabPayload::handle);

    // 消防斧攻击包处理
    ServerPlayNetworking.registerGlobalReceiver(FireAxeStabPayload.ID, (payload, context) -> {
      ServerPlayer player = context.player();
      if (context.player().hasEffect(ModEffects.SAFE_TIME))// 安全时间
        return;
      // 验证目标是否存在且在范围内
      var stabbed = player.serverLevel().getEntity(payload.target());
      io.wifi.starrailexpress.traindummy.TrainDummyEntity dummyTarget = stabbed instanceof io.wifi.starrailexpress.traindummy.TrainDummyEntity dummy
          && dummy.canReceiveHits() ? dummy : null;
      ServerPlayer target = stabbed instanceof ServerPlayer playerTarget ? playerTarget : null;
      if (target == null && dummyTarget == null)
        return;
      if (stabbed.distanceTo(player) > 3.0)
        return;

      // 检查目标是否存活
      if (dummyTarget == null && !GameUtils.isPlayerAliveAndSurvival(target)) {
        player.displayClientMessage(
            Component.translatable("item.noellesroles.fire_axe.target_dead")
                .withStyle(ChatFormatting.RED),
            true);
        return;
      }

      // 获取玩家手中的消防斧
      var stack = player.getMainHandItem();
      if (!stack.is(ModItems.FIRE_AXE)) {
        return;
      }

      if (!FireAxeItem.canKill(stack)) {
        player.displayClientMessage(
            Component.translatable("item.noellesroles.fire_axe.not_full_durability")
                .withStyle(ChatFormatting.RED),
            true);
        return;
      }

      // 检查冷却
      if (player.getCooldowns().isOnCooldown(ModItems.FIRE_AXE)) {
        player.displayClientMessage(
            Component.translatable("item.noellesroles.fire_axe.on_cooldown")
                .withStyle(ChatFormatting.RED),
            true);
        return;
      }

      if (!player.isCreative()) {
        stack.hurtAndBreak(FireAxeItem.KILL_DURABILITY_COST, player, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
        player.getCooldowns().addCooldown(ModItems.FIRE_AXE, 60 * 20); // 60秒冷却
      }

      // 执行击杀
      if (dummyTarget != null) {
        io.wifi.starrailexpress.traindummy.TrainDummyCombat.applyLethal(dummyTarget, player,
            FireAxeItem.DEATH_REASON_FIRE_AXE);
        dummyTarget.playSound(TMMSounds.ITEM_KNIFE_STAB, 1.0f, 1.0f);
      } else {
        GameUtils.killPlayer(target, true, player, FireAxeItem.DEATH_REASON_FIRE_AXE);
        target.playSound(TMMSounds.ITEM_KNIFE_STAB, 1.0f, 1.0f);
      }
      player.swing(InteractionHand.MAIN_HAND);

      // 回放记录
      if (SRE.REPLAY_MANAGER != null) {
        SRE.REPLAY_MANAGER.recordItemUse(player.getUUID(),
            net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(ModItems.FIRE_AXE));
      }
    });

    ServerPlayNetworking.registerGlobalReceiver(ModPackets.MONITOR_MARK_PACKET, (payload, context) -> {
      if (context.player().hasEffect(ModEffects.SAFE_TIME))// 安全时间
        return;
      SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
          .get(context.player().level());
      if (gameWorldComponent.isRole(context.player(), ModRoles.MONITOR)
          || org.agmas.noellesroles.game.roles.killer.banyanzhe.BanyanzhePlayerComponent
              .isDisguisedAs(context.player(), ModRoles.MONITOR_ID)) {
        MonitorPlayerComponent monitorComponent = MonitorPlayerComponent.KEY.get(context.player());

        // 检查冷却
        if (monitorComponent.canUseAbility()) {
          if (payload.target() != null) {
            Player targetPlayer = context.player().level().getPlayerByUUID(payload.target());
            if (targetPlayer != null && GameUtils.isPlayerAliveAndSurvival(targetPlayer)) {
              // 标记目标
              monitorComponent.markTarget(payload.target());

              // 发送成功消息
              context.player().displayClientMessage(
                  Component
                      .translatable("message.noellesroles.monitor.marked",
                          targetPlayer.getName().getString())
                      .withStyle(ChatFormatting.AQUA),
                  true);
            } else {
              context.player().displayClientMessage(
                  Component.translatable("message.noellesroles.monitor.target_not_found"), true);
            }
          }
        } else {
          // 冷却中
          context.player().displayClientMessage(
              Component.translatable("message.noellesroles.monitor.cooldown",
                  String.format("%.1f", monitorComponent.getCooldownSeconds())),
              true);
        }
      }
    });
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.WATER_GHOST_SKILL_PACKET,
        (payload, context) -> {
          if (context.player().hasEffect(ModEffects.SAFE_TIME))// 安全时间
            return;
          org.agmas.noellesroles.packet.WaterGhostUseSkillC2SPacket.handle(payload, context);
          ConfigWorldComponent.onPlayerUsedSkill(context.player());
        });

    // 苦力怕技能包处理
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.RicesRoleRhapsody.CREEPER_ABILITY_PACKET,
        (payload, context) -> {
          if (context.player().hasEffect(ModEffects.SAFE_TIME))// 安全时间
            return;
          if (RoleSkill.blockForSpectator(context.player()))
            return;
          ServerPlayer player = context.player();
          SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
              .get(player.level());

          if (!gameWorldComponent.isSkillAvailable) {
            player.displayClientMessage(
                Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
            return;
          }

          if (gameWorldComponent.isRole(player, BounsRoles.CREEPER)) {
            CreeperPlayerComponent creeperComponent = CreeperPlayerComponent.KEY.get(player);
            creeperComponent.ignite();
          }
        });

    // 交换者 G 键瞬移交换技能：与正前方目标交换位置
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.SwapperFrontSwapC2SPacket.ID,
        (payload, context) -> {
          if (context.player().hasEffect(ModEffects.SAFE_TIME))
            return;
          if (RoleSkill.blockForSpectator(context.player()))
            return;
          ServerPlayer player = context.player();
          SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
              .get(player.level());
          if (!gameWorldComponent.isSkillAvailable) {
            player.displayClientMessage(
                Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
            return;
          }
          if (gameWorldComponent.isRole(player, ModRoles.SWAPPER)) {
            ModComponents.SWAPPER.get(player).frontSwap(player);
          }
        });

    // 影隼技能包处理
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.RicesRoleRhapsody.SHADOW_FALCON_ABILITY_PACKET,
        (payload, context) -> {
          if (context.player().hasEffect(ModEffects.SAFE_TIME))
            return;
          if (RoleSkill.blockForSpectator(context.player()))
            return;
          ServerPlayer player = context.player();
          SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());

          if (!gameWorldComponent.isSkillAvailable) {
            player.displayClientMessage(
                Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
            return;
          }

          if (gameWorldComponent.isRole(player, ModRoles.SHADOW_FALCON)) {
            ShadowFalconPlayerComponent shadowFalconComponent = ShadowFalconPlayerComponent.KEY.get(player);
            // 蹲下优先脱下喷气背包和鞘翅，无条件优先执行
            if (player.isShiftKeyDown()) {
              shadowFalconComponent.removeJetpack();
              return;
            }
            // 使用技能
            shadowFalconComponent.useAbility();
          }
        });

    // 飞行员/影隼脱下喷气背包包处理
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.RicesRoleRhapsody.PILOT_REMOVE_JETPACK_PACKET,
        (payload, context) -> {
          if (context.player().hasEffect(ModEffects.SAFE_TIME))
            return;
          ServerPlayer player = context.player();
          SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());

          if (gameWorldComponent.isRole(player, ModRoles.PILOT)) {
            PilotPlayerComponent pilotComponent = PilotPlayerComponent.KEY.get(player);
            pilotComponent.removeJetpack();
          } else if (gameWorldComponent.isRole(player, ModRoles.SHADOW_FALCON)) {
            ShadowFalconPlayerComponent shadowFalconComponent = ShadowFalconPlayerComponent.KEY.get(player);
            shadowFalconComponent.removeJetpack();
          }
        });

    // 派对狂技能包处理
    ServerPlayNetworking.registerGlobalReceiver(PartyKillerC2SPacket.TYPE,
        (payload, context) -> {
          if (context.player().hasEffect(ModEffects.SAFE_TIME))
            return;
          ServerPlayer player = context.player();
          SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());

          if (!gameWorldComponent.isSkillAvailable) {
            player.displayClientMessage(
                Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
            return;
          }

          if (gameWorldComponent.isRole(player, ModRoles.PARTY_KILLER)) {
            if (payload.targetPlayer() == null) {
              player.displayClientMessage(
                  Component.translatable("message.noellesroles.party.no_target"), true);
              return;
            }
            Player target = player.level().getPlayerByUUID(payload.targetPlayer());
            if (target == null || !GameUtils.isPlayerAliveAndSurvival(target)) {
              player.displayClientMessage(
                  Component.translatable("message.noellesroles.party.target_not_found"), true);
              return;
            }

            // 检查冷却
            SREAbilityPlayerComponent ability = SREAbilityPlayerComponent.KEY.get(player);
            if (!ability.canUseAbility()) {
              player.displayClientMessage(Component.literal("技能冷却中"), true);
              return;
            }

            // 设置冷却 35秒
            ability.setCooldown(35 * 20);
            ability.sync();

            // 获取基于开局玩家数计算的阈值（已在游戏开始时初始化）
            PartyPlayerComponent pc = PartyPlayerComponent.KEY.get(player);
            int threshold = pc.getThreshold();

            // 为目标设置氦气变声（2分40秒 = 160秒 = 3200 ticks）
            HeliumBuzzPlayerComponent buzz = HeliumBuzzPlayerComponent.KEY.get(target);
            buzz.apply(160 * 20, 1); // 2分40秒，强度1

            // 记录到组件
            pc.addAffectedTarget(target.getUUID());
            pc.schedulePartySound(6 * 20); // 6秒后从当前位置播放
            pc.sync();

            // 回放记录：派对狂对玩家使用氦气变声
            SRE.REPLAY_MANAGER.recordCustomEvent(
                Component.translatable("replay.event.party.helium_voice",
                    GameReplayUtils.getReplayPlayerDisplayText(player, true),
                    GameReplayUtils.getReplayPlayerDisplayText(target, true)));

            // 检查是否达到触发阈值
            if (pc.getCount() >= threshold) {
              PartyPlayerComponent.triggerPartyTime((ServerLevel) player.level(), player);
              pc.clearCount(); // 只清零自己的计数
            }
          }
        });

    // ==================== 鹈鹕技能网络包处理 ====================
    ServerPlayNetworking.registerGlobalReceiver(PelicanEatC2SPacket.ID,
        (payload, context) -> {
          ServerPlayer player = context.player();
          if (player.isSpectator())
            return;
          SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
          if (!gameWorldComponent.isRole(player, ModRoles.PELICAN))
            return;
          // 亡命徒时刻结束后只在鹈鹕仍处于技能封禁效果时拦截，不能让全局状态永久阻断吞人。
          if (!gameWorldComponent.isSkillAvailable && player.hasEffect(ModEffects.SKILL_BANED)) {
            player.displayClientMessage(
                Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
            return;
          }
          org.agmas.noellesroles.game.roles.neutral.pelican.PelicanPlayerComponent comp = org.agmas.noellesroles.game.roles.neutral.pelican.PelicanPlayerComponent.KEY
              .get(player);
          // 蹲下释放，否则对鼠标准星目标吞噬
          if (player.isShiftKeyDown()) {
            comp.releaseLast();
          } else {
            // 寻找2.15格内有视线的最近存活玩家
            ServerPlayer target = null;
            double closest = 2.15D * 2.15D;
            for (ServerPlayer p : player.serverLevel()
                .getPlayers(p -> p != player && GameUtils.isPlayerAliveAndSurvival(p))) {
              double dist = player.distanceToSqr(p);
              if (dist < closest && player.hasLineOfSight(p)) {
                closest = dist;
                target = p;
              }
            }
            if (target != null) {
              comp.tryEat(target);
            } else {
              player.displayClientMessage(
                  Component.translatable("message.noellesroles.pelican.no_target").withStyle(ChatFormatting.RED), true);
            }
          }
        });

    // ==================== 愚者网络包处理 ====================

    // V键祷告/加入会议
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.game.roles.innocence.fool.FoolPrayerC2SPacket.ID,
        (payload, context) -> {
          if (context.player().hasEffect(ModEffects.SAFE_TIME))// 安全时间
            return;
          ServerPlayer player = context.player();
          SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
              .get(player.level());

          if (!gameWorldComponent.isSkillAvailable)
            return;

          org.agmas.noellesroles.game.roles.innocence.fool.PrayerHandler.startPrayer(player);
        });

    // 退出塔罗会
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.game.roles.innocence.fool.FoolLeaveMeetingC2SPacket.ID,
        (payload, context) -> {
          ServerPlayer player = context.player();
          org.agmas.noellesroles.game.roles.innocence.fool.TarotAssemblyManager.memberLeaveMeeting(player);
        });

    // 塔罗会投票
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.game.roles.innocence.fool.FoolTarotVoteC2SPacket.ID,
        (payload, context) -> {
          ServerPlayer player = context.player();
          org.agmas.noellesroles.game.roles.innocence.fool.TarotAssemblyManager.submitVote(player, payload.votedFor());
        });

    // 短管霰弹枪装备音效包处理
    ServerPlayNetworking.registerGlobalReceiver(ShortShotgunEquipPayload.ID, (payload, context) -> {
      ServerPlayer player = context.player();
      if (player.level().isClientSide)
        return;
      // 播放上膛音效，让附近所有玩家都能听到
      player.level().playSound(null, player.blockPosition(), NRSounds.SHOTGUNU_COCK, SoundSource.PLAYERS, 1.0F, 1.0F);
    });

    // 零一五枪射击包处理
    ServerPlayNetworking.registerGlobalReceiver(ZeroOneFiveShootPayload.ID, new ZeroOneFiveShootPayload.Receiver());

    // 建筑师技能包处理
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.RicesRoleRhapsody.BUILDER_ABILITY_PACKET,
        (payload, context) -> {
          if (context.player().hasEffect(ModEffects.SAFE_TIME))
            return;
          if (RoleSkill.blockForSpectator(context.player()))
            return;
          ServerPlayer player = context.player();
          SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());

          if (!gameWorldComponent.isSkillAvailable) {
            player.displayClientMessage(
                Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
            return;
          }

          if (gameWorldComponent.isRole(player, ModRoles.BUILDER)) {
            org.agmas.noellesroles.game.roles.innocence.builder.BuilderPlayerComponent builderComponent = org.agmas.noellesroles.component.ModComponents.BUILDER
                .get(player);

            // 蹲下按技能键切换模式（不受冷却影响）
            if (payload.shiftDown()) {
              builderComponent.switchMode();
              return;
            }

            // 根据当前模式使用技能
            if (builderComponent.isBuildMode()) {
              builderComponent.useBuildAbility();
            } else {
              builderComponent.useDemolishAbility();
            }
            ConfigWorldComponent.onPlayerUsedSkill(player);
          }
        });

    // 管家技能包处理
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.RicesRoleRhapsody.HOUSEKEEPER_ABILITY_PACKET,
        (payload, context) -> {
          if (context.player().hasEffect(ModEffects.SAFE_TIME))
            return;
          if (RoleSkill.blockForSpectator(context.player()))
            return;
          ServerPlayer player = context.player();
          SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());

          if (!gameWorldComponent.isSkillAvailable) {
            player.displayClientMessage(
                Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
            return;
          }

          if (gameWorldComponent.isRole(player, ModRoles.HOUSEKEEPER)) {
            org.agmas.noellesroles.game.roles.innocence.housekeeper.HousekeeperPlayerComponent housekeeperComponent = org.agmas.noellesroles.component.ModComponents.HOUSEKEEPER
                .get(player);

            // 蹲下按技能键切换家具类型
            if (payload.shiftDown()) {
              housekeeperComponent.cycleType();
              return;
            }

            // 放置家具
            housekeeperComponent.placeFurniture();
            ConfigWorldComponent.onPlayerUsedSkill(player);
          }
        });

    // 葬仪模式切换包处理
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.MORTICIAN_TOGGLE_MODE_PACKET, (payload, context) -> {
      if (context.player().hasEffect(ModEffects.SAFE_TIME))
        return;
      ServerPlayer player = context.player();
      SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());

      if (!gameWorldComponent.isSkillAvailable) {
        return;
      }

      if (gameWorldComponent.isRole(player, ModRoles.MORTICIAN_BODYMAKER)) {
        MorticianBodyMakerPlayerComponent morticianComponent = MorticianBodyMakerPlayerComponent.KEY.get(player);
        if (morticianComponent != null) {
          morticianComponent.toggleMode();
        }
      }
    });

    // 模仿者切换槽位包处理
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.IMITATOR_SWITCH_SLOT_PACKET, (payload, context) -> {
      if (context.player().hasEffect(ModEffects.SAFE_TIME))
        return;
      ServerPlayer player = context.player();
      SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());

      if (!gameWorldComponent.isSkillAvailable) {
        return;
      }

      if (gameWorldComponent.isRole(player, ModRoles.IMITATOR)) {
        org.agmas.noellesroles.game.roles.killer.imitator.ImitatorPlayerComponent imitatorComponent = org.agmas.noellesroles.component.ModComponents.IMITATOR
            .get(player);
        if (imitatorComponent != null) {
          imitatorComponent.switchSlot();
        }
      }
    });

    // 葬仪造尸包处理
    ServerPlayNetworking.registerGlobalReceiver(ModPackets.MORTICIAN_CREATE_BODY_PACKET, (payload, context) -> {
      ServerPlayer player = context.player();
      SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());

      if (gameWorldComponent.isRole(player, ModRoles.MORTICIAN_BODYMAKER)) {
        MorticianBodyMakerPlayerComponent morticianComponent = MorticianBodyMakerPlayerComponent.KEY.get(player);
        if (morticianComponent == null)
          return;

        // 安全时间内直接进入造尸冷却（必须在isSkillAvailable判断之前）
        if (context.player().hasEffect(ModEffects.SAFE_TIME)) {
          morticianComponent.bodyCreationCooldown = MorticianBodyMakerPlayerComponent.BODY_CREATION_COOLDOWN;
          morticianComponent.sync();
          return;
        }

        if (!gameWorldComponent.isSkillAvailable) {
          return;
        }

        // 检查造尸冷却
        if (!morticianComponent.canCreateBody()) {
          player.displayClientMessage(
              Component
                  .translatable("message.noellesroles.mortician_bodymaker.cooldown",
                      (morticianComponent.bodyCreationCooldown + 19) / 20)
                  .withStyle(ChatFormatting.RED),
              true);
          return;
        }

        // 找到目标玩家
        Player targetPlayer = player.level().getPlayerByUUID(payload.targetUuid());
        if (targetPlayer == null || !(targetPlayer instanceof ServerPlayer)) {
          player.displayClientMessage(
              Component.translatable("message.noellesroles.mortician_bodymaker.create_body.target_not_found")
                  .withStyle(ChatFormatting.RED),
              true);
          return;
        }

        // 创建尸体（冷却在createBody内部设置）
        morticianComponent.createBody((ServerPlayer) targetPlayer, payload.deathReason());
      }
    });

    // ==================== 咒术师网络包 ====================

    // 领域展开：背包点选一名已被诅咒且存活的目标，对其展开领域（校验 / 冷却由组件内部处理）
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.WarlockDomainC2SPacket.ID,
        (payload, context) -> {
          ServerPlayer player = context.player();
          SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
          if (!gameWorld.isSkillAvailable)
            return;
          if (player.hasEffect(ModEffects.SAFE_TIME))
            return;
          if (!gameWorld.isRole(player, ModRoles.WARLOCK))
            return;
          if (!GameUtils.isPlayerAliveAndSurvival(player))
            return;
          if (payload.target() == null)
            return;
          var comp = org.agmas.noellesroles.game.roles.killer.warlock.WarlockPlayerComponent.KEY
              .maybeGet(player).orElse(null);
          if (comp != null) {
            comp.tryOpenDomainOn(payload.target());
          }
        });

    // ==================== 西部牛仔·决斗网络包 ====================
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.CowboyDuelC2SPacket.ID,
        (payload, context) -> {
          ServerPlayer player = context.player();
          SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
          if (!gameWorld.isSkillAvailable)
            return;
          if (player.hasEffect(ModEffects.SAFE_TIME))
            return;
          if (!gameWorld.isRole(player, ModRoles.NIUZAI_JUEDOUBA))
            return;
          if (!GameUtils.isPlayerAliveAndSurvival(player))
            return;
          if (payload.target() == null)
            return;
          // 领域互斥 / 角色校验 / 金币扣除 / 传送都在 start() 内部统一处理
          org.agmas.noellesroles.game.roles.vigilante.cowboy.CowboyDuelManager.start(player,
              player.serverLevel().getServer().getPlayerList().getPlayer(payload.target()));
        });

    // ==================== 嬉命人网络包 ====================
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.EmbalmerC2SPacket.ID,
        (payload, context) -> {
          ServerPlayer player = context.player();
          SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
          if (!gameWorld.isSkillAvailable)
            return;
          if (player.hasEffect(ModEffects.SAFE_TIME))
            return;
          if (!gameWorld.isRole(player, ModRoles.EMBALMER))
            return;
          if (!GameUtils.isPlayerAliveAndSurvival(player))
            return;
          var defs = io.wifi.starrailexpress.api.RoleSkill.getSelectableDefinitions(ModRoles.EMBALMER);
          int masqueradeSlot = -1;
          for (int i = 0; i < defs.size(); i++) {
            if (org.agmas.noellesroles.role_data.killer.EmbalmerRoleData.MASQUERADE_SKILL_ID.equals(defs.get(i).id())) {
              masqueradeSlot = i;
              break;
            }
          }
          if (masqueradeSlot < 0)
            return;
          io.wifi.starrailexpress.api.RoleSkill.beginUse(
              player, null, masqueradeSlot, io.wifi.starrailexpress.api.RoleSkill.Phase.PRESS, false);
        });

    // 嬉命人·语音互换：背包 Screen 中选中两名玩家后交换两人的语音发声位置
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.EmbalmerVoiceSwapC2SPacket.ID,
        (payload, context) -> {
          ServerPlayer player = context.player();
          SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
          if (!gameWorld.isSkillAvailable)
            return;
          if (player.hasEffect(ModEffects.SAFE_TIME))
            return;
          if (player.hasEffect(ModEffects.SKILL_BANED) || player.hasEffect(ModEffects.SKILL_FREEZED))
            return;
          if (!gameWorld.isRole(player, ModRoles.EMBALMER))
            return;
          if (!GameUtils.isPlayerAliveAndSurvival(player))
            return;
          var comp = io.wifi.starrailexpress.api.data.RoleData.getNullable(
              org.agmas.noellesroles.role_data.killer.EmbalmerRoleData.class, player);
          if (comp == null)
            return;
          if (comp.voiceSwapCooldown > 0) {
            player.displayClientMessage(
                Component.translatable("message.noellesroles.embalmer.voice_swap.cooldown",
                    (comp.voiceSwapCooldown + 19) / 20)
                    .withStyle(ChatFormatting.RED),
                true);
            return;
          }
          ServerPlayer first = player.getServer().getPlayerList().getPlayer(payload.player());
          ServerPlayer second = player.getServer().getPlayerList().getPlayer(payload.player2());
          if (first == null || second == null || first == second)
            return;
          if (first.level() != player.level() || second.level() != player.level())
            return;
          if (!GameUtils.isPlayerAliveAndSurvival(first) || !GameUtils.isPlayerAliveAndSurvival(second))
            return;

          org.agmas.noellesroles.game.roles.killer.embalmer.EmbalmerVoiceSwapManager.swap(first, second,
              player.level().getGameTime());
          comp.voiceSwapCooldown =
              org.agmas.noellesroles.game.roles.killer.embalmer.EmbalmerVoiceSwapManager.COOLDOWN_TICKS;
          comp.sync();

          player.displayClientMessage(
              Component.translatable("message.noellesroles.embalmer.voice_swap.done", first.getName(),
                  second.getName()).withStyle(ChatFormatting.LIGHT_PURPLE),
              true);
        });

    // ==================== 窃皮者网络包 ====================
    ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.SkincrawlerC2SPacket.ID,
        (payload, context) -> {
          ServerPlayer player = context.player();
          SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
          if (!gameWorld.isSkillAvailable)
            return;
          if (player.hasEffect(ModEffects.SAFE_TIME))
            return;
          if (!gameWorld.isRole(player, ModRoles.SKINCRAWLER))
            return;
          if (!GameUtils.isPlayerAliveAndSurvival(player))
            return;
          var comp = org.agmas.noellesroles.game.roles.killer.skincrawler.SkincrawlerPlayerComponent.KEY.get(player);
          if (comp.stealCooldown > 0) {
            player.displayClientMessage(
                Component.translatable("message.noellesroles.skincrawler.cooldown", (comp.stealCooldown + 19) / 20)
                    .withStyle(ChatFormatting.RED),
                true);
            return;
          }
          io.wifi.starrailexpress.content.entity.PlayerBodyEntity body = null;
          for (io.wifi.starrailexpress.content.entity.PlayerBodyEntity b : player.serverLevel().getEntitiesOfClass(
              io.wifi.starrailexpress.content.entity.PlayerBodyEntity.class, player.getBoundingBox().inflate(3.0D))) {
            if (b.getPlayerUuid() != null && !b.getPlayerUuid().equals(player.getUUID())) {
              body = b;
              break;
            }
          }
          if (body != null) {
            UUID prev = comp.stolenSkin != null ? comp.stolenSkin : player.getUUID();
            comp.stolenSkin = body.getPlayerUuid();
            body.setPlayerUuid(prev);
            comp.stealCooldown = org.agmas.noellesroles.game.roles.killer.skincrawler.SkincrawlerPlayerComponent.STEAL_COOLDOWN;
            // 广播皮肤给所有玩家
            for (ServerPlayer p : player.serverLevel().getPlayers(p2 -> true)) {
              ServerPlayNetworking.send(p,
                  new org.agmas.noellesroles.packet.SkincrawlerSkinS2CPacket(player.getUUID(), comp.stolenSkin));
            }
            comp.sync();
            // 回放记录：窃皮者改变自身皮肤
            Player skincrawlerTarget = player.serverLevel().getPlayerByUUID(comp.stolenSkin);
            SRE.REPLAY_MANAGER.recordCustomEvent(
                Component.translatable("replay.event.skincrawler.change_skin",
                    GameReplayUtils.getReplayPlayerDisplayText(player, true),
                    skincrawlerTarget != null ? GameReplayUtils.getReplayPlayerDisplayText(skincrawlerTarget, true)
                        : Component.literal("<???>")));
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_LEATHER, net.minecraft.sounds.SoundSource.PLAYERS, 0.8f,
                1.0f);
            player.displayClientMessage(
                Component.translatable("message.noellesroles.skincrawler.stolen").withStyle(ChatFormatting.GOLD), true);
          } else {
            player.displayClientMessage(
                Component.translatable("message.noellesroles.skincrawler.no_body").withStyle(ChatFormatting.RED), true);
          }
        });

    ServerPlayNetworking.registerGlobalReceiver(PalmChargePacket.ID, (payload, context) ->
        org.agmas.noellesroles.game.roles.innocence.gangtiedan.ArmorRoleData.input(context.player(), payload.held()));

    ServerPlayNetworking.registerGlobalReceiver(PortalTrailRequest.ID, (payload, context) ->
        org.agmas.noellesroles.game.roles.innocence.qiyidazhuan.PortalRoleData.requestTrail(context.player()));
    ServerPlayNetworking.registerGlobalReceiver(PortalDestinationPacket.ID, (payload, context) -> {
      if (io.wifi.starrailexpress.cca.SREGameWorldComponent.getInstance(context.player())
          .isRole(context.player(), org.agmas.noellesroles.role.ModRoles.MIEJIANGUO))
        org.agmas.noellesroles.game.roles.killer.miejianguo.MieRole.select(context.player(), payload);
      else
        org.agmas.noellesroles.game.roles.innocence.qiyidazhuan.PortalRoleData.select(context.player(), payload);
    });

    // 船长舱门调度：选择目标房间门或取消（pos 为 null 表示取消）
    ServerPlayNetworking.registerGlobalReceiver(ConductorSelectDoorC2SPacket.ID, (payload, context) -> {
      context.server().execute(() -> {
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(context.player().level());
        if (!gameWorldComponent.isRole(context.player(), ModRoles.CONDUCTOR)) {
          return;
        }
        org.agmas.noellesroles.role_data.innocence.ConductorRoleData data =
            io.wifi.starrailexpress.api.data.RoleData.getNullable(
                org.agmas.noellesroles.role_data.innocence.ConductorRoleData.class, context.player());
        if (data != null) {
          data.selectDestination(payload.pos());
        }
      });
    });

    // 雕刻家：在雕刻界面里选定要雕刻的长相（服务端重新校验身份 / 石料 / 工具）
    ServerPlayNetworking.registerGlobalReceiver(
        org.agmas.noellesroles.packet.SculptorCarveC2SPacket.ID, (payload, context) ->
          context.server().execute(() -> org.agmas.noellesroles.role.SculptorRole.tryCarve(
              context.player(), payload.stoneEntityId(), payload.appearanceIndex())));
  }

  private static boolean isChefCookableFood(ItemStack food) {
    if (food.is(ModItems.FOOD_STUFF))
      return false;
    if (food.getItem() instanceof CocktailItem)
      return false;
    if (food.has(ModDataComponentTypes.COOKED))
      return false;
    return food.has(DataComponents.FOOD);
  }

  private static int shrinkMatchingItems(Player player, Predicate<ItemStack> predicate, int count) {
    int remaining = count;
    for (int i = 0; i < player.getInventory().getContainerSize() && remaining > 0; i++) {
      ItemStack stack = player.getInventory().getItem(i);
      if (stack.isEmpty() || !predicate.test(stack))
        continue;
      int toShrink = Math.min(remaining, stack.getCount());
      stack.shrink(toShrink);
      remaining -= toShrink;
      if (stack.isEmpty()) {
        player.getInventory().setItem(i, ItemStack.EMPTY);
      }
    }
    player.containerMenu.broadcastChanges();
    player.inventoryMenu.slotsChanged(player.getInventory());
    return count - remaining;
  }

  private static void sendLotteryResult(ServerPlayer player, BlockPos blockPos, boolean success, String messageKey,
      ItemStack result) {
    ServerPlayNetworking.send(player,
        new LotteryMachineResultS2CPacket(blockPos, success, messageKey, result == null ? ItemStack.EMPTY : result));
  }

  private static void playShopSound(ServerPlayer player, boolean success) {
    player.connection.send(new ClientboundSoundPacket(
        BuiltInRegistries.SOUND_EVENT.wrapAsHolder(success ? TMMSounds.UI_SHOP_BUY : TMMSounds.UI_SHOP_BUY_FAIL),
        SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 1.0F,
        0.9F + player.getRandom().nextFloat() * 0.2F, player.getRandom().nextLong()));
  }

}
