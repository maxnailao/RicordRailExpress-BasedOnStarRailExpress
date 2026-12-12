package io.wifi.starrailexpress.content.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import io.wifi.starrailexpress.content.title.SpecialTitle;
import io.wifi.starrailexpress.content.title.SpecialTitles;
import io.wifi.starrailexpress.content.title.Title;
import io.wifi.starrailexpress.content.title.TitleManager;
import io.wifi.starrailexpress.content.title.TitlePlayerComponent;
import io.wifi.starrailexpress.content.title.TitleSavedData;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;
import java.util.List;

/**
 * 称号管理命令（管理员）。
 *
 * <pre>
 * /sre:title grant &lt;玩家&gt; &lt;颜色&gt; &lt;pre|suf&gt; &lt;称号文本…&gt;
 * /sre:title special &lt;玩家&gt; &lt;特殊称号id&gt;
 * /sre:title revoke &lt;玩家&gt; &lt;称号id&gt;
 * /sre:title list [玩家]
 * /sre:title catalog
 * /sre:title delete &lt;称号id&gt;
 * </pre>
 *
 * <p>颜色支持 MC 的 16 个颜色名（{@code gold}/{@code red}/…）或 {@code #RRGGBB}。
 * 称号文本放最后，用 greedyString 所以**可以带空格**。
 *
 * <p>{@code special} 发放的是**代码里注册的图片徽章称号**（{@link SpecialTitles}），
 * 不能现创建，只能用内置 id。
 */
public final class TitleCommand {

    private TitleCommand() {
    }

    /** 颜色名补全：16 个 MC 颜色 */
    private static final SuggestionProvider<CommandSourceStack> COLOR_SUGGESTIONS =
            (context, builder) -> SharedSuggestionProvider.suggest(
                    List.of("white", "gold", "yellow", "aqua", "blue", "green", "dark_green",
                            "red", "dark_red", "light_purple", "dark_purple", "gray", "dark_gray",
                            "black", "dark_aqua", "dark_blue"),
                    builder);

    /** 已存在称号 id 的补全（管理员创建的 + 内置特殊称号） */
    private static SuggestionProvider<CommandSourceStack> TITLE_ID_SUGGESTIONS =
            (context, builder) -> SharedSuggestionProvider.suggest(
                    java.util.stream.Stream.concat(
                            TitleSavedData.get(context.getSource().getServer()).all().stream()
                                    .map(Title::id),
                            SpecialTitles.ids().stream()),
                    builder);

    /** 内置特殊称号 id 的补全 */
    private static final SuggestionProvider<CommandSourceStack> SPECIAL_ID_SUGGESTIONS =
            (context, builder) -> SharedSuggestionProvider.suggest(SpecialTitles.ids(), builder);

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("sre:title")
                .requires(source -> source.hasPermission(2))

                // ── 发放 ──
                .then(Commands.literal("grant")
                        .then(Commands.argument("player", EntityArgument.players())
                                .then(Commands.argument("color", StringArgumentType.word())
                                        .suggests(COLOR_SUGGESTIONS)
                                        .then(Commands.argument("pos", StringArgumentType.word())
                                                .suggests((c, b) -> SharedSuggestionProvider
                                                        .suggest(List.of("pre", "suf"), b))
                                                .then(Commands.argument("text", StringArgumentType.greedyString())
                                                        .executes(ctx -> grant(
                                                                ctx.getSource(),
                                                                EntityArgument.getPlayers(ctx, "player"),
                                                                StringArgumentType.getString(ctx, "color"),
                                                                StringArgumentType.getString(ctx, "pos"),
                                                                StringArgumentType.getString(ctx, "text"))))))))

                // ── 发放内置特殊称号（图片徽章）──
                .then(Commands.literal("special")
                        .then(Commands.argument("player", EntityArgument.players())
                                .then(Commands.argument("titleId", StringArgumentType.word())
                                        .suggests(SPECIAL_ID_SUGGESTIONS)
                                        .executes(ctx -> special(
                                                ctx.getSource(),
                                                EntityArgument.getPlayers(ctx, "player"),
                                                StringArgumentType.getString(ctx, "titleId"))))))

                // ── 收回 ──
                .then(Commands.literal("revoke")
                        .then(Commands.argument("player", EntityArgument.players())
                                .then(Commands.argument("titleId", StringArgumentType.word())
                                        .suggests(TITLE_ID_SUGGESTIONS)
                                        .executes(ctx -> revoke(
                                                ctx.getSource(),
                                                EntityArgument.getPlayers(ctx, "player"),
                                                StringArgumentType.getString(ctx, "titleId"))))))

                // ── 查询某个玩家拥有什么 ──
                .then(Commands.literal("list")
                        .executes(ctx -> list(ctx.getSource(), List.of(ctx.getSource().getPlayerOrException())))
                        .then(Commands.argument("player", EntityArgument.players())
                                .executes(ctx -> list(ctx.getSource(),
                                        EntityArgument.getPlayers(ctx, "player")))))

                // ── 全部称号定义 ──
                .then(Commands.literal("catalog")
                        .executes(ctx -> catalog(ctx.getSource())))

                // ── 诊断：打印队伍 / 组件 / 最终显示名（排查"列表有、公屏没有"）──
                .then(Commands.literal("debug")
                        .executes(ctx -> debug(ctx.getSource(), ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> debug(ctx.getSource(),
                                        EntityArgument.getPlayer(ctx, "player")))))

                // ── 删除称号定义（所有人都会失去它）──
                .then(Commands.literal("delete")
                        .then(Commands.argument("titleId", StringArgumentType.word())
                                .suggests(TITLE_ID_SUGGESTIONS)
                                .executes(ctx -> delete(ctx.getSource(),
                                        StringArgumentType.getString(ctx, "titleId"))))));
    }

    // ────────────────────────────────────────────────────────────

    private static int grant(CommandSourceStack source, Collection<ServerPlayer> targets,
            String rawColor, String rawPos, String rawText) {
        String text = rawText == null ? "" : rawText.trim();
        if (text.isEmpty()) {
            source.sendFailure(Component.literal("§c称号文本不能为空"));
            return 0;
        }
        if (text.length() > Title.MAX_TEXT_LENGTH) {
            source.sendFailure(Component.literal("§c称号太长（最多 " + Title.MAX_TEXT_LENGTH
                    + " 个字符，当前 " + text.length() + "）"));
            return 0;
        }
        String color = Title.parseColor(rawColor);
        if (color == null) {
            source.sendFailure(Component.literal("§c无法识别的颜色: " + rawColor
                    + "。用 16 色名（gold/red/aqua…）或 #RRGGBB"));
            return 0;
        }
        // 位置：先校验，再决定前后，避免 default 分支里发错误信息却继续往下走
        String pos = rawPos.toLowerCase();
        boolean suffix;
        switch (pos) {
            case "suf", "suffix", "after", "post" -> suffix = true;
            case "pre", "prefix", "before" -> suffix = false;
            default -> {
                source.sendFailure(Component.literal("§c位置只能是 pre（名字前）或 suf（名字后），收到: " + rawPos));
                return 0;
            }
        }

        TitleSavedData data = TitleSavedData.get(source.getServer());
        Title title = data.putIfAbsent(Title.of(text, color, suffix));

        for (ServerPlayer target : targets) {
            TitlePlayerComponent comp = TitlePlayerComponent.KEY.get(target);
            boolean isNew = comp.grant(title.id());
            TitleManager.apply(source.getServer(), target, data);
            target.displayClientMessage(
                    Component.literal(isNew ? "§a你获得了称号：" : "§e你已经有这个称号了：")
                            .append(title.component()),
                    false);
        }

        Component where = Component.literal(suffix ? "名字后" : "名字前");
        // 定义表变了，推给所有在线玩家，客户端才能把 id 渲染成带颜色的文本
        io.wifi.starrailexpress.content.title.TitleNetwork.broadcastCatalog(source.getServer());
        source.sendSuccess(() -> Component.literal("§a已发放称号 ")
                .append(title.component())
                .append(Component.literal(" §7(id=" + title.id() + "，颜色 #" + color + "，位置 " + where.getString() + ") 给 "))
                .append(Component.literal(targets.size() + " 名玩家")), true);
        return targets.size();
    }

    /**
     * 发放**内置特殊称号**（图片徽章，定义在 {@link SpecialTitles}）。
     *
     * <p>和 {@code grant} 的区别：这里不创建定义、不校验颜色/文本，只校验 id 是内置的；
     * 徽章怎么画由代码 + 位图字体决定。
     */
    private static int special(CommandSourceStack source, Collection<ServerPlayer> targets,
            String specialId) {
        SpecialTitle special = SpecialTitles.get(specialId);
        if (special == null) {
            source.sendFailure(Component.literal("§c没有这个特殊称号: " + specialId
                    + "。可用: " + String.join(", ", SpecialTitles.ids())));
            return 0;
        }
        TitleSavedData data = TitleSavedData.get(source.getServer());
        for (ServerPlayer target : targets) {
            TitlePlayerComponent comp = TitlePlayerComponent.KEY.get(target);
            boolean isNew = comp.grant(special.id());
            TitleManager.apply(source.getServer(), target, data);
            target.displayClientMessage(
                    Component.literal(isNew ? "§b你获得了特殊称号：" : "§e你已经拥有这个特殊称号了：")
                            .append(special.asTitle().component()),
                    false);
        }
        source.sendSuccess(() -> Component.literal("§b已发放特殊称号 ")
                .append(special.asTitle().component())
                .append(Component.literal(" §7(id=" + special.id() + ") 给 "
                        + targets.size() + " 名玩家（到仓库-称号里装备后显示）")), true);
        return targets.size();
    }

    private static int revoke(CommandSourceStack source, Collection<ServerPlayer> targets, String titleId) {
        TitleSavedData data = TitleSavedData.get(source.getServer());
        // 特殊称号不在 data 里，必须走 resolve
        Title title = TitleManager.resolve(source.getServer(), titleId);
        String label = title == null ? titleId : title.displayText();
        int n = 0;
        for (ServerPlayer target : targets) {
            TitlePlayerComponent comp = TitlePlayerComponent.KEY.get(target);
            if (comp.revoke(titleId)) {
                // 如果正装备着，组件已经清空装备，这里把记分板也同步掉
                TitleManager.apply(source.getServer(), target, data);
                target.displayClientMessage(
                        Component.literal("§c你的称号已被收回：" + label), false);
                n++;
            }
        }
        if (n == 0) {
            source.sendFailure(Component.literal("§c目标玩家没有这个称号：" + label));
            return 0;
        }
        final int count = n;
        source.sendSuccess(() -> Component.literal("§a已收回 " + count + " 名玩家的称号：" + label), true);
        return count;
    }

    private static int list(CommandSourceStack source, Collection<ServerPlayer> targets) {
        TitleSavedData data = TitleSavedData.get(source.getServer());
        for (ServerPlayer target : targets) {
            TitlePlayerComponent comp = TitlePlayerComponent.KEY.get(target);
            source.sendSuccess(() -> Component.literal("§6=== " + target.getName().getString()
                    + " 的称号（" + comp.getOwned().size() + " 个）==="), false);
            if (comp.getOwned().isEmpty()) {
                source.sendSuccess(() -> Component.literal("  §7（无）"), false);
                continue;
            }
            for (String id : comp.getOwned()) {
                Title t = TitleManager.resolve(source.getServer(), id);
                boolean equipped = comp.isEquipped(id);
                if (t == null) {
                    source.sendSuccess(() -> Component.literal("  §7[已失效] " + id), false);
                    continue;
                }
                boolean special = SpecialTitles.get(id) != null;
                source.sendSuccess(() -> Component.literal("  " + (equipped ? "§a✔ " : "§7- "))
                        .append(t.component())
                        .append(Component.literal(" §8(id=" + id + ", "
                                + (special ? "§b[特殊] §8" : "")
                                + (t.suffix() ? "名字后" : "名字前") + ")")),
                        false);
            }
        }
        return targets.size();
    }

    private static int catalog(CommandSourceStack source) {
        TitleSavedData data = TitleSavedData.get(source.getServer());
        List<SpecialTitle> specials = new java.util.ArrayList<>(SpecialTitles.all());
        List<Title> all = data.all();
        int total = specials.size() + all.size();
        source.sendSuccess(() -> Component.literal("§6=== 全部称号（" + total + " 个，其中特殊 "
                + specials.size() + " 个）==="), false);
        if (total == 0) {
            source.sendSuccess(() -> Component.literal("  §7（还没有任何称号，用 /sre:title grant 创建）"), false);
            return 0;
        }
        // 内置特殊称号（代码定义，delete 删不掉，用 revoke 收回）
        for (SpecialTitle s : specials) {
            Title t = s.asTitle();
            source.sendSuccess(() -> Component.literal("  ").append(t.component())
                    .append(Component.literal(" §b[特殊] §8" + (t.suffix() ? "名字后" : "名字前")
                            + " id=" + s.id())), false);
        }
        for (Title t : all) {
            source.sendSuccess(() -> Component.literal("  ").append(t.component())
                    .append(Component.literal(" §8#" + t.colorHex() + " "
                            + (t.suffix() ? "名字后" : "名字前") + " id=" + t.id())), false);
        }
        return total;
    }

    /**
     * 诊断命令：打印玩家当前的队伍、组件装备状态，以及**服务端**最终的
     * {@code getDisplayName()} 是否带上了徽章。
     *
     * <p>排查「玩家列表有、公屏没有」时很有用：公屏名字是服务端用
     * {@code getDisplayName()} 拼进 {@code ChatType.Bound} 的。
     */
    private static int debug(CommandSourceStack source, ServerPlayer target) {
        TitlePlayerComponent comp = TitlePlayerComponent.KEY.get(target);
        net.minecraft.world.scores.PlayerTeam team = target.getTeam();
        Component display = target.getDisplayName();
        boolean isTitleTeam = team != null && team.getName().startsWith("sre_title_");
        boolean hasBadge = SpecialTitles.containsGlyph(display.getString());
        source.sendSuccess(() -> Component.literal("§6[称号调试] " + target.getName().getString()
                + " §7team=" + (team == null ? "null" : team.getName())
                + (isTitleTeam ? " §a(称号队伍)" : " §c(非称号队伍)")
                + " §7equipped=" + comp.getEquipped()
                + " §7owned=[" + String.join(",", comp.getOwned()) + "]"), false);
        source.sendSuccess(() -> Component.literal("§7服务端显示名含徽章: "
                + (hasBadge ? "§a是" : "§c否") + " §7| 队伍前缀长度: "
                + (team == null ? 0 : team.getPlayerPrefix().getString().length())), false);
        // 把服务端拼出来的显示名直接回显到聊天框：用来区分「服务端没拼上」和「客户端没画出来」
        Component sample = Component.literal("§7[称号自检] §r<")
                .append(display.copy())
                .append(Component.literal("> 这是一条自检消息"));
        target.sendSystemMessage(sample);
        return 1;
    }

    private static int delete(CommandSourceStack source, String titleId) {
        // 内置特殊称号是代码定义的，删不掉 —— 只能 revoke 收回
        if (SpecialTitles.get(titleId) != null) {
            source.sendFailure(Component.literal("§c" + titleId
                    + " 是内置特殊称号，不能删除；要收回请用 /sre:title revoke"));
            return 0;
        }
        TitleSavedData data = TitleSavedData.get(source.getServer());
        Title title = data.get(titleId);
        if (title == null) {
            source.sendFailure(Component.literal("§c没有这个称号: " + titleId));
            return 0;
        }
        // 先从所有玩家身上收回，避免留下"拥有但定义不存在"的悬挂记录
        int cleared = 0;
        for (ServerPlayer p : source.getServer().getPlayerList().getPlayers()) {
            TitlePlayerComponent comp = TitlePlayerComponent.KEY.get(p);
            if (comp.revoke(titleId)) {
                TitleManager.apply(source.getServer(), p, data);
                p.displayClientMessage(Component.literal("§c称号已被管理员删除：" + title.displayText()), false);
                cleared++;
            }
        }
        data.remove(titleId);
        TitleManager.removeTeam(source.getServer(), title);
        io.wifi.starrailexpress.content.title.TitleNetwork.broadcastCatalog(source.getServer());
        final int c = cleared;
        source.sendSuccess(() -> Component.literal("§a已删除称号定义 " + title.displayText()
                + "（从 " + c + " 名在线玩家身上收回）"), true);
        return 1;
    }
}
