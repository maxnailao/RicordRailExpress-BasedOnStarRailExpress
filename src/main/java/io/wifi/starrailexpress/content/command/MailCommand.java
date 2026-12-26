package io.wifi.starrailexpress.content.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import io.wifi.starrailexpress.battlepass.PassReward;
import io.wifi.starrailexpress.content.mail.Mail;
import io.wifi.starrailexpress.content.mail.MailAdminServerNetwork;
import io.wifi.starrailexpress.content.mail.MailRewardGrantService;
import io.wifi.starrailexpress.content.mail.OfflineMailService;
import io.wifi.starrailexpress.content.musicbox.MusicBoxRegistry;
import io.wifi.starrailexpress.content.sticker.StickerCatalog;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import io.wifi.starrailexpress.util.ItemSkinManager;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.selector.EntitySelectorParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.cs2.crate.CrateRegistry;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 邮件管理命令（推荐使用可视化发件台：{@code /mail}、{@code /mail ui} 或直接点邮箱右上角「发件管理」）。
 *
 * <pre>
 * /mail                           打开可视化邮件管理后台（支持离线单发、图标货架选奖、模板与邮箱查阅）
 * /mail ui                        同上
 * /mail send &lt;玩家/离线名/UUID/all&gt; &lt;标题&gt; &lt;正文&gt; [附加项...]
 * /mail box  &lt;玩家/离线名/UUID/all&gt; &lt;箱子ID&gt; [数量]
 * /mail key  &lt;玩家/离线名/UUID/all&gt; &lt;钥匙ID&gt; [数量]
 * /mail list &lt;玩家名/UUID&gt;         查看在线或离线玩家邮箱
 * /mail clear &lt;玩家名/UUID&gt;        清空在线或离线玩家邮箱
 * </pre>
 */
public final class MailCommand {

    private MailCommand() {
    }

    private static final SimpleCommandExceptionType ERR_NO_ITEM =
            new SimpleCommandExceptionType(Component.literal("未知的物品 id"));
    private static final SimpleCommandExceptionType ERR_BAD_CS2_TYPE =
            new SimpleCommandExceptionType(Component.literal("--cs2 的类型只能是 skin / box / key / music"));
    private static final SimpleCommandExceptionType ERR_UNKNOWN_CS2_ID =
            new SimpleCommandExceptionType(Component.literal("未知的仓库物品 id"));
    private static final SimpleCommandExceptionType ERR_BAD_FLAG =
            new SimpleCommandExceptionType(Component.literal("附加项参数不足或格式不对"));
    private static final SimpleCommandExceptionType ERR_UNKNOWN_CARD =
            new SimpleCommandExceptionType(Component.literal(
                    "--card 的类型只能是 killer / civilian / neutral / neutral_for_killer"));
    private static final SimpleCommandExceptionType ERR_UNKNOWN_STICKER =
            new SimpleCommandExceptionType(Component.literal("未知的贴纸 id（可用 all 解锁全部贴纸）"));
    private static final SimpleCommandExceptionType ERR_NOTHING =
            new SimpleCommandExceptionType(Component.literal("邮件既没有正文也没有附件，已取消发送"));

    /** 目标补全：在线 + 已知离线玩家 + all/@a */
    private static final com.mojang.brigadier.suggestion.SuggestionProvider<CommandSourceStack> TARGET_SUGGESTIONS =
            (context, builder) -> {
                List<String> ids = new ArrayList<>();
                ids.add("all");
                ids.add("@a");
                ids.add("@p");
                ids.add("@s");
                var server = context.getSource().getServer();
                if (server != null) {
                    for (OfflineMailService.KnownPlayer kp : OfflineMailService.allKnownPlayers(server)) {
                        ids.add(kp.name());
                    }
                }
                return SharedSuggestionProvider.suggest(ids, builder);
            };

    private static final com.mojang.brigadier.suggestion.SuggestionProvider<CommandSourceStack> PLAYER_SUGGESTIONS =
            (context, builder) -> {
                List<String> ids = new ArrayList<>();
                var server = context.getSource().getServer();
                if (server != null) {
                    for (OfflineMailService.KnownPlayer kp : OfflineMailService.allKnownPlayers(server)) {
                        ids.add(kp.name());
                    }
                }
                return SharedSuggestionProvider.suggest(ids, builder);
            };

    private static final com.mojang.brigadier.suggestion.SuggestionProvider<CommandSourceStack> BOX_ID_SUGGESTIONS =
            (context, builder) -> SharedSuggestionProvider.suggest(CrateRegistry.allBoxIds(), builder);

    private static final com.mojang.brigadier.suggestion.SuggestionProvider<CommandSourceStack> KEY_ID_SUGGESTIONS =
            (context, builder) -> SharedSuggestionProvider.suggest(CrateRegistry.allKeyIds(), builder);

    /** 附加项补全 */
    private static final com.mojang.brigadier.suggestion.SuggestionProvider<CommandSourceStack> FLAG_SUGGESTIONS =
            (context, builder) -> {
                List<String> ids = new ArrayList<>();
                ids.add("--money");
                ids.add("--item");
                ids.add("--cs2");
                ids.add("--box");
                ids.add("--key");
                ids.add("--skin");
                ids.add("--card");
                ids.add("--selfselect");
                ids.add("--sticker");
                ids.add("--shard");
                ids.add("--voucher");
                ids.add("--passxp");
                ids.add("--passpremium");
                ids.add("--days");
                ids.add("--cs2 skin");
                ids.add("--cs2 box");
                ids.add("--cs2 key");
                ids.add("--cs2 music");
                for (FactionCardType type : FactionCardType.values()) {
                    if (type != FactionCardType.NONE) {
                        ids.add("--card " + type.questKey);
                    }
                }
                ids.add("--sticker all");
                for (StickerCatalog.Sticker sticker : StickerCatalog.all()) {
                    ids.add("--sticker " + sticker.id());
                }
                for (var entry : ItemSkinManager.getSkins().entrySet()) {
                    for (String skinName : entry.getValue().keySet()) {
                        if (!"default".equals(skinName)) {
                            ids.add("--cs2 skin " + entry.getKey() + "/" + skinName);
                            ids.add("--skin " + entry.getKey() + "/" + skinName);
                        }
                    }
                }
                // 箱子 / 钥匙（统一从 CrateRegistry 获取）
                for (String boxId : CrateRegistry.allBoxIds()) {
                    ids.add("--box " + boxId);
                    ids.add("--cs2 box " + boxId);
                }
                for (String keyId : CrateRegistry.allKeyIds()) {
                    ids.add("--key " + keyId);
                    ids.add("--cs2 key " + keyId);
                }
                for (var mb : MusicBoxRegistry.getAll()) {
                    ids.add("--cs2 music " + mb.id());
                }
                for (ResourceLocation rl : BuiltInRegistries.ITEM.keySet()) {
                    ids.add("--item " + rl);
                }
                return SharedSuggestionProvider.suggest(ids, builder);
            };

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("mail")
                .requires(source -> source.hasPermission(2))
                .executes(MailCommand::openUi)

                .then(Commands.literal("ui")
                        .executes(MailCommand::openUi))

                .then(Commands.literal("send")
                        .then(Commands.argument("targets", StringArgumentType.word())
                                .suggests(TARGET_SUGGESTIONS)
                                .then(Commands.argument("title", StringArgumentType.string())
                                        .then(Commands.argument("content", StringArgumentType.string())
                                                .executes(ctx -> send(ctx, ""))
                                                .then(Commands.argument("flags", StringArgumentType.greedyString())
                                                        .suggests(FLAG_SUGGESTIONS)
                                                        .executes(ctx -> send(ctx,
                                                                StringArgumentType.getString(ctx, "flags"))))))))

                .then(Commands.literal("box")
                        .then(Commands.argument("targets", StringArgumentType.word())
                                .suggests(TARGET_SUGGESTIONS)
                                .then(Commands.argument("boxId", StringArgumentType.word())
                                        .suggests(BOX_ID_SUGGESTIONS)
                                        .executes(ctx -> sendQuickCrateOrKey(ctx, true,
                                                StringArgumentType.getString(ctx, "targets"),
                                                StringArgumentType.getString(ctx, "boxId"),
                                                1))
                                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 9999))
                                                .executes(ctx -> sendQuickCrateOrKey(ctx, true,
                                                        StringArgumentType.getString(ctx, "targets"),
                                                        StringArgumentType.getString(ctx, "boxId"),
                                                        IntegerArgumentType.getInteger(ctx, "count")))))))

                .then(Commands.literal("key")
                        .then(Commands.argument("targets", StringArgumentType.word())
                                .suggests(TARGET_SUGGESTIONS)
                                .then(Commands.argument("keyId", StringArgumentType.word())
                                        .suggests(KEY_ID_SUGGESTIONS)
                                        .executes(ctx -> sendQuickCrateOrKey(ctx, false,
                                                StringArgumentType.getString(ctx, "targets"),
                                                StringArgumentType.getString(ctx, "keyId"),
                                                1))
                                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 9999))
                                                .executes(ctx -> sendQuickCrateOrKey(ctx, false,
                                                        StringArgumentType.getString(ctx, "targets"),
                                                        StringArgumentType.getString(ctx, "keyId"),
                                                        IntegerArgumentType.getInteger(ctx, "count")))))))

                .then(Commands.literal("list")
                        .then(Commands.argument("target", StringArgumentType.word())
                                .suggests(PLAYER_SUGGESTIONS)
                                .executes(MailCommand::list)))

                .then(Commands.literal("clear")
                        .then(Commands.argument("target", StringArgumentType.word())
                                .suggests(PLAYER_SUGGESTIONS)
                                .executes(MailCommand::clear))));
    }

    private static int openUi(CommandContext<CommandSourceStack> ctx) {
        if (!(ctx.getSource().getEntity() instanceof ServerPlayer player)) {
            ctx.getSource().sendFailure(Component.literal("请在游戏中执行 /mail 或 /mail ui 打开可视化发件台；控制台请使用 /mail send"));
            return 0;
        }
        MailAdminServerNetwork.openAdminScreen(player, ctx.getSource().getServer());
        return 1;
    }

    // =========================================================================
    // 发送（已升级：支持单个离线玩家 + 结构化奖励 PassReward）
    // =========================================================================

    private static int send(CommandContext<CommandSourceStack> ctx, String flags)
            throws CommandSyntaxException {
        String rawTargets = StringArgumentType.getString(ctx, "targets");
        String title = StringArgumentType.getString(ctx, "title");
        String content = StringArgumentType.getString(ctx, "content");

        List<ItemStack> attachments = new ArrayList<>();
        List<PassReward> rewards = new ArrayList<>();
        List<String> commands = new ArrayList<>();
        int days = 0;

        String[] tok = flags.trim().isEmpty() ? new String[0] : flags.trim().split("\\s+");
        for (int i = 0; i < tok.length; i++) {
            String flag = tok[i];
            switch (flag) {
                case "--money" -> {
                    int amount = readInt(tok, ++i, "--money");
                    if (amount <= 0) throw ERR_BAD_FLAG.create();
                    rewards.add(PassReward.coin(amount));
                }
                case "--days" -> days = Math.max(0, readInt(tok, ++i, "--days"));
                case "--item" -> {
                    String id = readStr(tok, ++i, "--item");
                    int count = readOptionalInt(tok, i + 1);
                    if (count > 0) i++;
                    Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
                    if (item == null || item == Items.AIR) throw ERR_NO_ITEM.create();
                    attachments.add(new ItemStack(item, Math.max(1, count)));
                }
                case "--cs2" -> {
                    String type = readStr(tok, ++i, "--cs2").toLowerCase();
                    String id = readStr(tok, ++i, "--cs2");
                    int count = readOptionalInt(tok, i + 1);
                    if (count > 0) i++;
                    rewards.addAll(cs2Rewards(type, id, Math.max(1, count)));
                }
                case "--box" -> {
                    String id = readStr(tok, ++i, "--box");
                    int count = readOptionalInt(tok, i + 1);
                    if (count > 0) i++;
                    rewards.addAll(cs2Rewards("box", id, Math.max(1, count)));
                }
                case "--key" -> {
                    String id = readStr(tok, ++i, "--key");
                    int count = readOptionalInt(tok, i + 1);
                    if (count > 0) i++;
                    rewards.addAll(cs2Rewards("key", id, Math.max(1, count)));
                }
                case "--skin" -> {
                    String id = readStr(tok, ++i, "--skin");
                    int count = readOptionalInt(tok, i + 1);
                    if (count > 0) i++;
                    rewards.addAll(cs2Rewards("skin", id, Math.max(1, count)));
                }
                case "--card" -> {
                    String typeStr = readStr(tok, ++i, "--card");
                    int count = readOptionalInt(tok, i + 1);
                    if (count > 0) i++;
                    FactionCardType ct = FactionCardType.fromString(typeStr);
                    if (ct == FactionCardType.NONE) throw ERR_UNKNOWN_CARD.create();
                    rewards.add(PassReward.factionCard(ct, clampCardCount(Math.max(1, count))));
                }
                case "--selfselect" -> {
                    int count = readOptionalInt(tok, i + 1);
                    if (count > 0) i++;
                    rewards.add(PassReward.selfSelectCard(clampCardCount(Math.max(1, count))));
                }
                case "--sticker" -> {
                    String raw = readStr(tok, ++i, "--sticker");
                    String id = raw.startsWith("sticker/") ? raw.substring("sticker/".length()) : raw;
                    if ("all".equals(id)) {
                        commands.add("giveCS2box {player} sticker all");
                    } else {
                        if (!StickerCatalog.isValid(id)) throw ERR_UNKNOWN_STICKER.create();
                        rewards.add(PassReward.sticker(id, 150));
                    }
                }
                case "--shard" -> {
                    int amount = readInt(tok, ++i, "--shard");
                    if (amount <= 0 || amount > 1_000_000) throw ERR_BAD_FLAG.create();
                    rewards.add(MailRewardGrantService.mailShard(amount));
                }
                case "--voucher" -> {
                    int amount = readInt(tok, ++i, "--voucher");
                    if (amount <= 0 || amount > 1_000_000) throw ERR_BAD_FLAG.create();
                    rewards.add(PassReward.voucher(amount));
                }
                case "--passxp" -> {
                    int amount = readInt(tok, ++i, "--passxp");
                    if (amount <= 0 || amount > 1_000_000) throw ERR_BAD_FLAG.create();
                    rewards.add(MailRewardGrantService.mailPassXp(amount));
                }
                case "--passpremium" -> rewards.add(MailRewardGrantService.mailPassPremium());
                default -> throw ERR_BAD_FLAG.create();
            }
        }

        if (content.isBlank() && attachments.isEmpty() && rewards.isEmpty() && commands.isEmpty()) {
            throw ERR_NOTHING.create();
        }

        var server = ctx.getSource().getServer();
        Map<UUID, OfflineMailService.KnownPlayer> targets = new LinkedHashMap<>();
        boolean toAll = "all".equalsIgnoreCase(rawTargets) || "*".equals(rawTargets) || "@a".equals(rawTargets);

        if (toAll) {
            for (OfflineMailService.KnownPlayer kp : OfflineMailService.allKnownPlayers(server)) {
                targets.put(kp.uuid(), kp);
            }
            if (targets.isEmpty()) {
                ctx.getSource().sendFailure(Component.literal("服务器没有已知玩家"));
                return 0;
            }
        } else {
            for (String part : rawTargets.split(",")) {
                String sel = part.trim();
                if (sel.isEmpty()) continue;
                if (sel.startsWith("@")) {
                    try {
                        var parser = new EntitySelectorParser(new com.mojang.brigadier.StringReader(sel), true);
                        List<ServerPlayer> found = parser.parse().findPlayers(ctx.getSource());
                        for (ServerPlayer p : found) {
                            targets.put(p.getUUID(), new OfflineMailService.KnownPlayer(
                                    p.getUUID(), p.getGameProfile().getName(), true, System.currentTimeMillis()));
                        }
                    } catch (Exception e) {
                        ctx.getSource().sendFailure(Component.literal("选择器无效: " + sel));
                        return 0;
                    }
                } else {
                    OfflineMailService.KnownPlayer kp = OfflineMailService.resolvePlayer(server, sel);
                    if (kp == null) {
                        ctx.getSource().sendFailure(Component.literal("找不到在线或离线玩家: " + sel));
                        return 0;
                    }
                    targets.put(kp.uuid(), kp);
                }
            }
            if (targets.isEmpty()) {
                ctx.getSource().sendFailure(Component.literal("没有匹配到任何玩家: " + rawTargets));
                return 0;
            }
        }

        long now = System.currentTimeMillis();
        long expiresAt = days > 0 ? now + (long) days * 24L * 60L * 60L * 1000L : 0L;
        String sender = ctx.getSource().getTextName();
        Mail template = new Mail(UUID.randomUUID(), sender, title, content,
                attachments, rewards, commands, now, expiresAt);

        int sentOnline = 0;
        int sentOffline = 0;
        int failedOffline = 0;
        for (OfflineMailService.KnownPlayer kp : targets.values()) {
            boolean isOnline = server != null && server.getPlayerList().getPlayer(kp.uuid()) != null;
            boolean ok = OfflineMailService.deliverAny(server, kp.uuid(), template.copyWithNewId());
            if (ok) {
                if (isOnline) sentOnline++;
                else sentOffline++;
            } else {
                failedOffline++;
            }
        }

        final int total = sentOnline + sentOffline;
        final int onCount = sentOnline;
        final int offCount = sentOffline;
        final int offFail = failedOffline;
        final int rwCount = rewards.size();
        final int itemCount = attachments.size();
        final int validDays = days;
        ctx.getSource().sendSuccess(() -> Component.literal(
                "已发送邮件「" + title + "」：在线 " + onCount + " 人"
                        + (offCount > 0 ? "，离线 " + offCount + " 人（上线自动到账）" : "")
                        + (offFail > 0 ? "，§c离线失败 " + offFail + " 人§r" : "")
                        + (rwCount > 0 ? " §a结构化奖励x" + rwCount : "")
                        + (itemCount > 0 ? " §a实体物品x" + itemCount : "")
                        + (validDays > 0 ? " §7有效期 " + validDays + " 天" : "")
                        + (itemCount > 0 && offCount > 0
                                ? "\n§e提示：普通背包物品附件对离线玩家不持久化；职业卡、金币、曜金券、皮肤、箱子、贴纸、音乐盒、称号与神话碎片均完整支持离线投递。"
                                : ""))
                .withStyle(s -> s.withColor(0x00FF00)), true);
        return total;
    }

    /**
     * 快捷邮件发放箱子或钥匙：
     * {@code /mail box <玩家/离线名/UUID/all> <boxId> [数量]} /
     * {@code /mail key <玩家/离线名/UUID/all> <keyId> [数量]}
     */
    private static int sendQuickCrateOrKey(CommandContext<CommandSourceStack> ctx,
                                           boolean isBox,
                                           String rawTargets,
                                           String assetId,
                                           int count) throws CommandSyntaxException {
        int safeCount = Math.max(1, Math.min(9999, count));
        if (isBox) {
            if (!CrateRegistry.isValidBoxId(assetId)) {
                ctx.getSource().sendFailure(Component.literal("§c未知的箱子 ID: " + assetId
                        + "。可用箱子: " + CrateRegistry.allBoxIds()));
                return 0;
            }
        } else {
            if (!CrateRegistry.isValidKeyId(assetId)) {
                ctx.getSource().sendFailure(Component.literal("§c未知的钥匙 ID: " + assetId
                        + "。可用钥匙: " + CrateRegistry.allKeyIds()));
                return 0;
            }
        }

        var server = ctx.getSource().getServer();
        Map<UUID, OfflineMailService.KnownPlayer> targets = new LinkedHashMap<>();
        boolean toAll = "all".equalsIgnoreCase(rawTargets) || "*".equals(rawTargets) || "@a".equals(rawTargets);
        if (toAll) {
            for (OfflineMailService.KnownPlayer kp : OfflineMailService.allKnownPlayers(server)) {
                targets.put(kp.uuid(), kp);
            }
            if (targets.isEmpty()) {
                ctx.getSource().sendFailure(Component.literal("服务器没有已知玩家"));
                return 0;
            }
        } else {
            for (String part : rawTargets.split(",")) {
                String sel = part.trim();
                if (sel.isEmpty()) continue;
                if (sel.startsWith("@")) {
                    try {
                        var parser = new EntitySelectorParser(new com.mojang.brigadier.StringReader(sel), true);
                        List<ServerPlayer> found = parser.parse().findPlayers(ctx.getSource());
                        for (ServerPlayer p : found) {
                            targets.put(p.getUUID(), new OfflineMailService.KnownPlayer(
                                    p.getUUID(), p.getGameProfile().getName(), true, System.currentTimeMillis()));
                        }
                    } catch (Exception e) {
                        ctx.getSource().sendFailure(Component.literal("选择器无效: " + sel));
                        return 0;
                    }
                } else {
                    OfflineMailService.KnownPlayer kp = OfflineMailService.resolvePlayer(server, sel);
                    if (kp == null) {
                        ctx.getSource().sendFailure(Component.literal("找不到在线或离线玩家: " + sel));
                        return 0;
                    }
                    targets.put(kp.uuid(), kp);
                }
            }
            if (targets.isEmpty()) {
                ctx.getSource().sendFailure(Component.literal("没有匹配到任何玩家: " + rawTargets));
                return 0;
            }
        }

        String displayName = isBox ? CrateRegistry.boxDisplayName(assetId) : CrateRegistry.keyDisplayName(assetId);
        String title = isBox ? "补给箱发放" : "补给箱钥匙发放";
        String content = "管理员通过列车邮箱向你发放了 " + displayName + " x" + safeCount + "，请及时领取查收！";
        PassReward reward = isBox ? PassReward.box(assetId, safeCount) : PassReward.key(assetId, safeCount);
        reward.displayName = displayName;

        long now = System.currentTimeMillis();
        String sender = ctx.getSource().getTextName();
        Mail template = new Mail(UUID.randomUUID(), sender, title, content,
                List.of(), List.of(reward), List.of(), now, 0L);

        int sentOnline = 0;
        int sentOffline = 0;
        int failedOffline = 0;
        for (OfflineMailService.KnownPlayer kp : targets.values()) {
            boolean isOnline = server != null && server.getPlayerList().getPlayer(kp.uuid()) != null;
            boolean ok = OfflineMailService.deliverAny(server, kp.uuid(), template.copyWithNewId());
            if (ok) {
                if (isOnline) sentOnline++;
                else sentOffline++;
            } else {
                failedOffline++;
            }
        }

        final int total = sentOnline + sentOffline;
        final int onCount = sentOnline;
        final int offCount = sentOffline;
        final int offFail = failedOffline;
        ctx.getSource().sendSuccess(() -> Component.literal(
                "已通过邮件发放「" + displayName + " x" + safeCount + "」：在线 " + onCount + " 人"
                        + (offCount > 0 ? "，离线 " + offCount + " 人（上线自动到账）" : "")
                        + (offFail > 0 ? "，§c离线失败 " + offFail + " 人§r" : ""))
                .withStyle(s -> s.withColor(0x00FF00)), true);
        return total;
    }

    private static List<PassReward> cs2Rewards(String type, String id, int count) throws CommandSyntaxException {
        String sub = switch (type) {
            case "skin" -> "skin";
            case "box" -> "box";
            case "key" -> "key";
            case "music" -> "music";
            default -> throw ERR_BAD_CS2_TYPE.create();
        };
        if (!isKnownCs2Id(sub, id)) {
            throw ERR_UNKNOWN_CS2_ID.create();
        }
        List<PassReward> out = new ArrayList<>();
        switch (sub) {
            case "box" -> out.add(PassReward.box(id, count));
            case "key" -> out.add(PassReward.key(id, count));
            case "music" -> out.add(PassReward.musicbox(id, count));
            case "skin" -> {
                int slash = id.indexOf('/');
                String itemType = id.substring(0, slash);
                String skinName = id.substring(slash + 1);
                for (int n = 0; n < count; n++) {
                    out.add(PassReward.skin(itemType, skinName));
                }
            }
            default -> {
            }
        }
        return out;
    }

    private static int clampCardCount(int count) {
        return Math.max(1, Math.min(999, count));
    }

    private static boolean isKnownCs2Id(String sub, String id) {
        switch (sub) {
            case "box" -> {
                return org.agmas.noellesroles.cs2.crate.CrateRegistry.isValidBoxId(id);
            }
            case "key" -> {
                return org.agmas.noellesroles.cs2.crate.CrateRegistry.isValidKeyId(id);
            }
            case "music" -> {
                return MusicBoxRegistry.get(id) != null;
            }
            case "skin" -> {
                int slash = id.indexOf('/');
                if (slash <= 0) return false;
                String itemType = id.substring(0, slash);
                String skinName = id.substring(slash + 1);
                var skins = ItemSkinManager.getSkins(itemType);
                return skins != null && skins.containsKey(skinName);
            }
            default -> {
                return false;
            }
        }
    }

    private static String readStr(String[] tok, int idx, String flag) throws CommandSyntaxException {
        if (idx >= tok.length || tok[idx].startsWith("--")) throw ERR_BAD_FLAG.create();
        return tok[idx];
    }

    private static int readInt(String[] tok, int idx, String flag) throws CommandSyntaxException {
        String s = readStr(tok, idx, flag);
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            throw ERR_BAD_FLAG.create();
        }
    }

    private static int readOptionalInt(String[] tok, int idx) {
        if (idx >= tok.length) return -1;
        try {
            return Integer.parseInt(tok[idx]);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    // =========================================================================
    // 查看 / 清空（支持在线与单个离线玩家）
    // =========================================================================

    private static int list(CommandContext<CommandSourceStack> ctx) {
        String query = StringArgumentType.getString(ctx, "target");
        var server = ctx.getSource().getServer();
        OfflineMailService.KnownPlayer kp = OfflineMailService.resolvePlayer(server, query);
        if (kp == null) {
            ctx.getSource().sendFailure(Component.literal("找不到在线或离线玩家: " + query));
            return 0;
        }
        List<Mail> mails = OfflineMailService.peek(server, kp.uuid());
        String stateTag = kp.online() ? "§a[在线]" : "§7[离线]";
        ctx.getSource().sendSuccess(() -> Component.literal(
                "§e" + kp.name() + " " + stateTag + " §7共 " + mails.size() + " 封邮件"), false);
        for (Mail m : mails) {
            StringBuilder tags = new StringBuilder();
            if (!m.rewards.isEmpty()) tags.append(" 奖励x").append(m.rewards.size());
            if (!m.attachments.isEmpty()) tags.append(" 物品x").append(m.attachments.size());
            if (!m.claimCommands.isEmpty()) tags.append(" 指令x").append(m.claimCommands.size());
            if (m.isExpired()) tags.append(" §c已过期");
            else if (!m.claimed && m.hasRewards()) tags.append(" §a可领取");
            else if (m.claimed) tags.append(" §7已领取");
            final String line = "  §8- §f" + m.title + " §7by " + m.sender + tags;
            ctx.getSource().sendSuccess(() -> Component.literal(line), false);
        }
        return 1;
    }

    private static int clear(CommandContext<CommandSourceStack> ctx) {
        String query = StringArgumentType.getString(ctx, "target");
        var server = ctx.getSource().getServer();
        OfflineMailService.KnownPlayer kp = OfflineMailService.resolvePlayer(server, query);
        if (kp == null) {
            ctx.getSource().sendFailure(Component.literal("找不到在线或离线玩家: " + query));
            return 0;
        }
        int removed = OfflineMailService.adminClearMailbox(server, kp.uuid());
        ctx.getSource().sendSuccess(() -> Component.literal(
                        "已清空 " + kp.name() + (kp.online() ? "" : "（离线）") + " 的 " + removed + " 封邮件")
                .withStyle(s -> s.withColor(0xFFAA00)), true);
        return removed;
    }
}
