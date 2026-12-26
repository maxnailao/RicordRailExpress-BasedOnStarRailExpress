package io.wifi.starrailexpress.content.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import io.wifi.starrailexpress.cca.CS2InventoryComponent;
import io.wifi.starrailexpress.content.musicbox.MusicBoxRegistry;
import io.wifi.starrailexpress.content.sticker.StickerCatalog;
import io.wifi.starrailexpress.util.ItemSkinManager;
import org.agmas.noellesroles.cs2.CS2BoxConfig;
import org.agmas.noellesroles.cs2.CS2BoxManager;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;
import java.util.stream.Collectors;

/**
 * /giveCS2box &lt;player&gt; box|key|skin|music|sticker|shard &lt;id/数量&gt;
 * <p>
 * 给予玩家 CS2 仓库系统中的箱子、钥匙、皮肤、音乐盒、贴纸或神话碎片。sticker all 解锁全部贴纸。
 * 特殊分支: /giveCS2box &lt;player&gt; skin all 发放除帽子分类外的所有皮肤。
 * 仅 OP（权限等级≥2）可用。
 * </p>
 * <p>回退策略：整个文件删除即可。</p>
 */
public final class GiveCS2BoxCommand {

    private GiveCS2BoxCommand() {}

    /** 箱子 ID 自动补全 */
    private static final SuggestionProvider<CommandSourceStack> BOX_ID_SUGGESTIONS =
            (context, builder) -> SharedSuggestionProvider.suggest(
                    CS2BoxManager.getInstance().getBoxIds(),
                    builder);

    /** 钥匙 ID 自动补全（从所有箱子配置的 keyName 提取） */
    private static final SuggestionProvider<CommandSourceStack> KEY_ID_SUGGESTIONS =
            (context, builder) -> {
                var keyIds = CS2BoxManager.getInstance().getAllBoxes().stream()
                        .map(CS2BoxConfig::getKeyName)
                        .filter(k -> k != null && !k.isEmpty())
                        .distinct()
                        .collect(Collectors.toList());
                return SharedSuggestionProvider.suggest(keyIds, builder);
            };

    /** 皮肤 ID 自动补全（格式: itemType/skinName，另支持 all 发放全部） */
    private static final SuggestionProvider<CommandSourceStack> SKIN_ID_SUGGESTIONS =
            (context, builder) -> {
                var skinIds = new java.util.ArrayList<String>();
                skinIds.add("all");
                for (var entry : ItemSkinManager.getSkins().entrySet()) {
                    String itemType = entry.getKey();
                    for (String skinName : entry.getValue().keySet()) {
                        if (!"default".equals(skinName)) {
                            String fullId = itemType + "/" + skinName;
                            if ("back/back_cat_maid".equals(fullId)) {
                                continue; // 暂不开放加入仓库，仅通过 /sre:back 或 /maid 指令穿脱
                            }
                            skinIds.add(fullId);
                            if ("back/nachoneko_newoutfit".equals(fullId)) {
                                skinIds.add("/cheeseoutfit/back/nachoneko_newoutfit");
                            }
                        }
                    }
                }
                return SharedSuggestionProvider.suggest(skinIds, builder);
            };

    /** 音乐盒 ID 自动补全 */
    private static final SuggestionProvider<CommandSourceStack> MUSIC_ID_SUGGESTIONS =
            (context, builder) -> SharedSuggestionProvider.suggest(
                    MusicBoxRegistry.getAll().stream().map(b -> b.id()),
                    builder);

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("giveCS2box")
                .requires(source -> source.hasPermission(2))
                .then(Commands.argument("player", EntityArgument.players())

                        // box 子命令
                        .then(Commands.literal("box")
                                .then(Commands.argument("boxId", StringArgumentType.greedyString())
                                        .suggests(BOX_ID_SUGGESTIONS)
                                        .executes(ctx -> execute(ctx.getSource(),
                                                EntityArgument.getPlayers(ctx, "player"),
                                                "box",
                                                StringArgumentType.getString(ctx, "boxId")))))

                        // key 子命令
                        .then(Commands.literal("key")
                                .then(Commands.argument("keyId", StringArgumentType.word())
                                        .suggests(KEY_ID_SUGGESTIONS)
                                        .executes(ctx -> execute(ctx.getSource(),
                                                EntityArgument.getPlayers(ctx, "player"),
                                                "key",
                                                StringArgumentType.getString(ctx, "keyId")))))
    
                        // skin 子命令（greedyString 支持 knife/skinName 格式，无需引号）
                        .then(Commands.literal("skin")
                                // skin all 分支：发放除帽子分类外的所有皮肤
                                .then(Commands.literal("all")
                                        .executes(ctx -> executeAllSkins(ctx.getSource(),
                                                EntityArgument.getPlayers(ctx, "player"))))
                                .then(Commands.argument("skinId", StringArgumentType.greedyString())
                                        .suggests(SKIN_ID_SUGGESTIONS)
                                        .executes(ctx -> execute(ctx.getSource(),
                                                EntityArgument.getPlayers(ctx, "player"),
                                                "skin",
                                                StringArgumentType.getString(ctx, "skinId")))))

                        .then(Commands.literal("sticker")
                                .then(Commands.literal("all")
                                        .executes(ctx -> giveStickers(ctx.getSource(),
                                                EntityArgument.getPlayers(ctx, "player"), "all")))
                                .then(Commands.argument("stickerId", StringArgumentType.greedyString())
                                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                                StickerCatalog.all().stream().map(StickerCatalog.Sticker::id), builder))
                                        .executes(ctx -> giveStickers(ctx.getSource(),
                                                EntityArgument.getPlayers(ctx, "player"),
                                                StringArgumentType.getString(ctx, "stickerId")))))

                        // shard 子命令：发放神话碎片
                        .then(Commands.literal("shard")
                                .then(Commands.argument("count", IntegerArgumentType.integer(1, 1_000_000))
                                        .executes(ctx -> giveShards(ctx.getSource(),
                                                EntityArgument.getPlayers(ctx, "player"),
                                                IntegerArgumentType.getInteger(ctx, "count")))))

                        // music 子命令
                        .then(Commands.literal("music")
                                .then(Commands.argument("musicId", StringArgumentType.word())
                                        .suggests(MUSIC_ID_SUGGESTIONS)
                                        .executes(ctx -> execute(ctx.getSource(),
                                                EntityArgument.getPlayers(ctx, "player"),
                                                "music",
                                                StringArgumentType.getString(ctx, "musicId")))))));
    }

    private static String normalizeSkinId(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.startsWith("/cheeseoutfit/")) {
            return s.substring("/cheeseoutfit/".length());
        }
        if (s.startsWith("cheeseoutfit/")) {
            return s.substring("cheeseoutfit/".length());
        }
        return s;
    }

    private static int execute(CommandSourceStack source,
                               Collection<ServerPlayer> targets,
                               String type,
                               String rawId) {
        final String id = "skin".equals(type) ? normalizeSkinId(rawId) : rawId;
        if ("skin".equals(type) && "back/back_cat_maid".equals(id)) {
            source.sendFailure(Component.literal("§c猫耳黑白女仆装暂不加入仓库，请使用 /maid <玩家> on|off 或 /sre:back equip|unequip <玩家> 控制穿脱"));
            return 0;
        }
        // 验证 ID 是否存在
        if ("box".equals(type)) {
            CS2BoxConfig config = CS2BoxManager.getInstance().getBox(id);
            if (config == null) {
                source.sendFailure(Component.literal("§c未知的箱子 ID: " + id
                        + "。可用箱子: " + CS2BoxManager.getInstance().getBoxIds()));
                return 0;
            }
        }

        for (ServerPlayer target : targets) {
            CS2InventoryComponent inv = CS2InventoryComponent.KEY.get(target);
            if ("box".equals(type)) {
                inv.addBox(id, 1);
            } else if ("key".equals(type)) {
                inv.addKey(id, 1);
            } else if ("skin".equals(type)) {
                inv.addSkin(id, 1);
                // 同时解锁皮肤（双系统：PlayerEconomyManager + CCA 组件，避免皮肤界面装备校验被拒）
                String[] parts = id.split("/");
                if (parts.length >= 2) {
                    io.wifi.starrailexpress.util.ItemSkinManager.unlockSkinForItemType(target, parts[0], parts[1]);
                    io.wifi.starrailexpress.cca.SREPlayerSkinsComponent.KEY.get(target).syncSkinsToClient();
                }
            } else if ("music".equals(type)) {
                inv.addMusicBox(id, 1);
                // 同时添加到 MusicBoxPlayerComponent
                io.wifi.starrailexpress.content.musicbox.MusicBoxPlayerComponent musicComp =
                        io.wifi.starrailexpress.content.musicbox.MusicBoxPlayerComponent.KEY.get(target);
                musicComp.addMusicBox(id);
            }

            String typeLabel = switch (type) {
                case "box" -> "箱子";
                case "key" -> "钥匙";
                case "skin" -> "皮肤";
                case "music" -> "音乐盒";
                default -> type;
            };
            target.displayClientMessage(
                    Component.literal("§6[CS2] §a你获得了 " + typeLabel + ": §e" + id)
                            .withStyle(ChatFormatting.GOLD), true);
        }

        String typeLabel = switch (type) {
            case "box" -> "箱子";
            case "key" -> "钥匙";
            case "skin" -> "皮肤";
            case "music" -> "音乐盒";
            default -> type;
        };
        final String typeLabelFinal = typeLabel;
        source.sendSuccess(() -> Component.literal("§a[CS2] 已将 " + typeLabelFinal + " [" + id + "] 赠予 "
                + targets.size() + " 名玩家"), true);
        return targets.size();
    }

    private static int giveShards(CommandSourceStack source, Collection<ServerPlayer> targets, int count) {
        if (count <= 0) {
            source.sendFailure(Component.literal("§c神话碎片数量必须大于 0"));
            return 0;
        }
        for (ServerPlayer target : targets) {
            CS2InventoryComponent inv = CS2InventoryComponent.KEY.get(target);
            inv.addMythicShards(count);
            inv.sync();
            target.displayClientMessage(
                    Component.literal("§6[CS2] §a你获得了 神话碎片: §e" + count)
                            .withStyle(ChatFormatting.GOLD), true);
        }
        source.sendSuccess(() -> Component.literal("§a[CS2] 已将神话碎片 [" + count + "] 赠予 "
                + targets.size() + " 名玩家"), true);
        return targets.size();
    }

    private static int giveStickers(CommandSourceStack source, Collection<ServerPlayer> targets, String input) {
        boolean all = "all".equals(input);
        // 也可直接粘贴奖池配置中的 sticker/<id>。
        String id = input.startsWith("sticker/") ? input.substring("sticker/".length()) : input;
        if (!all && !StickerCatalog.isValid(id)) {
            source.sendFailure(Component.literal("未知贴纸 ID：" + id + "，请使用 Tab 查看可用贴纸。"));
            return 0;
        }
        int changed = 0;
        int added = 0;
        for (ServerPlayer target : targets) {
            var inventory = CS2InventoryComponent.KEY.get(target);
            int count = all ? inventory.unlockAllStickers() : (inventory.unlockSticker(id) ? 1 : 0);
            if (count == 0) continue;
            changed++;
            added += count;
            Component message = all
                    ? Component.literal("[CS2] 已解锁全部贴纸，本次新增 " + count + " 款")
                    : Component.literal("[CS2] 已解锁贴纸 ").append(StickerCatalog.displayName(id));
            target.displayClientMessage(message.copy().withStyle(ChatFormatting.GOLD), true);
        }
        String reward = all ? "全部贴纸（共 " + StickerCatalog.size() + " 款）" : "贴纸 [" + id + "]";
        String summary = "[CS2] " + reward + "，" + changed + " 名玩家新增 " + added
                + " 项解锁，" + (targets.size() - changed) + " 名玩家已拥有。";
        source.sendSuccess(() -> Component.literal(summary), true);
        return targets.size();
    }

    /**
     * skin all 分支：发放除帽子分类外的所有皮肤
     * <p>
     * 排除规则：
     * 1. 帽子分类（hat）整体排除
     * 2. default 默认皮肤排除
     * 3. 双形态特别皮肤的内部形态变体排除（如 revolver_shengxuan_1、knife_anxing_2，
     *    其基础皮肤已存在时变体仅供渲染使用，不可单独装备）
     * </p>
     */
    private static int executeAllSkins(CommandSourceStack source, Collection<ServerPlayer> targets) {
        // 收集所有可发放皮肤 [itemType, skinName]
        var allSkins = new java.util.ArrayList<String[]>();
        for (var entry : ItemSkinManager.getSkins().entrySet()) {
            String itemType = entry.getKey();
            if (ItemSkinManager.SkinTypes.HAT.equals(itemType)
                    || ItemSkinManager.SkinTypes.BACK.equals(itemType)) {
                continue; // 排除帽子与背饰分类（仅支持指定 skinId 单独指令发放）
            }
            for (String skinName : entry.getValue().keySet()) {
                if ("default".equals(skinName)) {
                    continue;
                }
                // 跳过双形态特别皮肤的形态变体（基础皮肤已注册时）
                if ((skinName.endsWith("_1") || skinName.endsWith("_2"))
                        && entry.getValue().containsKey(skinName.substring(0, skinName.length() - 2))) {
                    continue;
                }
                allSkins.add(new String[]{itemType, skinName});
            }
        }
        if (allSkins.isEmpty()) {
            source.sendFailure(Component.literal("§c未找到可发放的皮肤"));
            return 0;
        }

        int total = allSkins.size();
        for (ServerPlayer target : targets) {
            CS2InventoryComponent inv = CS2InventoryComponent.KEY.get(target);
            // 批量添加到仓库（组件内部仅同步一次）
            inv.addSkins(allSkins.stream().map(p -> p[0] + "/" + p[1]).toList());
            // 双系统解锁：PlayerEconomyManager + CCA 组件，避免皮肤界面装备校验被拒
            for (String[] pair : allSkins) {
                ItemSkinManager.unlockSkinForItemType(target, pair[0], pair[1]);
            }
            io.wifi.starrailexpress.cca.SREPlayerSkinsComponent.KEY.get(target).syncSkinsToClient();
            target.displayClientMessage(
                    Component.literal("§6[CS2] §a你获得了全部皮肤（共 §e" + total + "§a 款，不含帽子分类）")
                            .withStyle(ChatFormatting.GOLD), true);
        }

        source.sendSuccess(() -> Component.literal("§a[CS2] 已将全部皮肤（共 " + total
                + " 款，不含帽子分类）赠予 " + targets.size() + " 名玩家"), true);
        return targets.size();
    }
}
