package io.wifi.starrailexpress.content.title;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;

/**
 * 一个**特殊称号**的定义：管理员不能自由创建，只有代码里注册过的才算数
 * （见 {@link SpecialTitles}），发放用 {@code /sre:title special <玩家> <id>}。
 *
 * <h2>和普通称号的区别</h2>
 * 普通称号是纯文本 + 颜色（{@link Title}），特殊称号在名字旁显示为**一枚图片徽章**：
 * 贴图在 {@code assets/starrailexpress/textures/title/} 下，通过位图字体
 * （{@link SpecialTitles#FONT}）映射到私有区字形，再把「字形 + 字体」塞进名字组件。
 *
 * <p>好处是它仍然只是名字组件的一部分，所以
 * **聊天 / 玩家列表 / 头顶名牌 / 准星名字** 会全部自动显示，不需要额外的客户端渲染代码。
 *
 * @param id           称号 id（{@link TitlePlayerComponent} 里存的就是它）
 * @param text         纯文本（仓库列表 / 命令回执用，不参与名字渲染）
 * @param colorHex     文本颜色，{@code RRGGBB}
 * @param suffix       true = 显示在名字后，false = 显示在名字前
 * @param badgeTexture 徽章贴图（{@code textures/...png}，客户端 blit 用）
 * @param glyph        位图字体里的字形字符（每个特殊称号必须唯一）
 */
public record SpecialTitle(String id, String text, String colorHex, boolean suffix,
                           ResourceLocation badgeTexture, char glyph) {

    /**
     * 这个特殊称号对应的普通定义。
     *
     * <p>用于：仓库列表 / 命令回执 / 客户端缓存 —— 这些地方只需要文本和颜色，
     * 不能让它们把特殊称号当成「未知 id」。
     *
     * <p>注意 id 必须原样保留（不能用 {@link Title#of}，那会重新哈希出一个新 id）。
     */
    public Title asTitle() {
        return new Title(id, text, colorHex, suffix);
    }

    /** 纯徽章组件（不含空格）：白色 + 位图字体，保证贴图不被染色 */
    public MutableComponent badge() {
        return Component.literal(String.valueOf(glyph))
                .withStyle(Style.EMPTY
                        .withFont(SpecialTitles.FONT)
                        .withColor(TextColor.fromRgb(0xFFFFFF)));
    }

    /**
     * 拼在名字旁用的徽章：按位置补一个空格（和 {@link Title#spacedComponent()} 对齐）。
     */
    public MutableComponent spacedBadge() {
        return Component.literal(suffix ? " " : "")
                .append(badge())
                .append(Component.literal(suffix ? "" : " "));
    }
}
