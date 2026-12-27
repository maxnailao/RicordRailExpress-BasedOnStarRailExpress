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
import org.agmas.noellesroles.cs2.crate.CrateRegistry;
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
                    CrateRegistry.allBoxIds(),
                    builder);

    /** 钥匙 ID 自动补全 */
    private static final SuggestionProvider<CommandSourceStack> KEY_ID_SUGGESTIONS =
            (context, builder) -> SharedSuggestionProvider.suggest(
                    CrateRegistry.allKeyIds(),
                    builder);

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

                        // box 子命令：/giveCS2box <player> box <boxId> [count]
                        .then(Commands.literal("box")
                                .then(Commands.argument("boxId", StringArgumentType.word())
                                        .suggests(BOX_ID_SUGGESTIONS)
                                        .executes(ctx -> execute(ctx.getSource(),
                                                EntityArgument.getPlayers(ctx, "player"),
                                                "box",
                                                StringArgumentType.getString(ctx, "boxId"),
                                                1))
                                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 9999))
                                                .executes(ctx -> execute(ctx.getSource(),
                                                        EntityArgument.getPlayers(ctx, "player"),
                                                        "box",
                                                        StringArgumentType.getString(ctx, "boxId"),
                                                        IntegerArgumentType.getInteger(ctx, "count"))))))

                        // key 子命令：/giveCS2box <player> key <keyId> [count]
                        .then(Commands.literal("key")
                                .then(Commands.argument("keyId", StringArgumentType.word())
                                        .suggests(KEY_ID_SUGGESTIONS)
                                        .executes(ctx -> execute(ctx.getSource(),
                                                EntityArgument.getPlayers(ctx, "player"),
                                                "key",
                                                StringArgumentType.getString(ctx, "keyId"),
                                                1))
                                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 9999))
                                                .executes(ctx -> execute(ctx.getSource(),
                                                        EntityArgument.getPlayers(ctx, "player"),
                                                        "key",
                                                        StringArgumentType.getString(ctx, "keyId"),
                                                        IntegerArgumentType.getInteger(ctx, "count"))))))
    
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
        return execute(source, targets, type, rawId, 1);
    }

    private static int execute(CommandSourceStack source,
                               Collection<ServerPlayer> targets,
                               String type,
                               String rawId,
                               int count) {
        final int amount = Math.max(1, count);
        final String id = "skin".equals(type) ? normalizeSkinId(rawId) : rawId;
        // 严格校验箱子与钥匙 ID
        if ("box".equals(type)) {
            if (!CrateRegistry.isValidBoxId(id)) {
                source.sendFailure(Component.literal("§c未知的箱子 ID: " + id
                        + "。可用箱子: " + CrateRegistry.allBoxIds()));
                return 0;
            }
        } else if ("key".equals(type)) {
            if (!CrateRegistry.isValidKeyId(id)) {
                source.sendFailure(Component.literal("§c未知的钥匙 ID: " + id
                        + "。可用钥匙: " + CrateRegistry.allKeyIds()));
                return 0;
            }
        }

        String displayName = switch (type) {
            case "box" -> CrateRegistry.boxDisplayName(id);
            case "key" -> CrateRegistry.keyDisplayName(id);
            default -> id;
        };

        for (ServerPlayer target : targets) {
            CS2InventoryComponent inv = CS2InventoryComponent.KEY.get(target);
            if ("box".equals(type)) {
                inv.addBox(id, amount);
            } else if ("key".equals(type)) {
                inv.addKey(id, amount);
            } else if ("skin".equals(type)) {
                inv.addSkin(id, amount);
                // 同时解锁皮肤（双系统：PlayerEconomyManager + CCA 组件，避免皮肤界面装备校验被拒）
                String[] parts = id.split("/");
                if (parts.length >= 2) {
                    io.wifi.starrailexpress.util.ItemSkinManager.unlockSkinForItemType(target, parts[0], parts[1]);
                    io.wifi.starrailexpress.cca.SREPlayerSkinsComponent.KEY.get(target).syncSkinsToClient();
                }
            } else if ("music".equals(type)) {
                inv.addMusicBox(id, amount);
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
            String qtySuffix = amount > 1 ? " x" + amount : "";
            target.displayClientMessage(
                    Component.literal("§6[CS2] §a你获得了 " + typeLabel + ": §e" + displayName + qtySuffix)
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
        final String qtySuffixFinal = amount > 1 ? " x" + amount : "";
        source.sendSuccess(() -> Component.literal("§a[CS2] 已将 " + typeLabelFinal + " [" + displayName + "]"
                + qtySuffixFinal + " 赠予 " + targets.size() + " 名玩家"), true);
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
