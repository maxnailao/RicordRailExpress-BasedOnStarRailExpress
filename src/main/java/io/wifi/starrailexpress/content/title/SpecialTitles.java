package io.wifi.starrailexpress.content.title;

import io.wifi.starrailexpress.SRE;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 内置**特殊称号**注册表。
 *
 * <p>特殊称号不是管理员在游戏里创建的（那套是 {@link TitleSavedData}），而是写死在代码里，
 * 所以只需要 id 就能发放：{@code /sre:title special <玩家> <id>}。
 *
 * <h2>加一个新的特殊称号</h2>
 * <ol>
 *   <li>把徽章 PNG 放到 {@code assets/starrailexpress/textures/title/<名字>.png}；</li>
 *   <li>在 {@code assets/starrailexpress/font/special_titles.json} 里加一条 bitmap provider，
 *       给它一个**没用过的私有区字形**（本文件约定 {@code \uE790} 起）；</li>
 *   <li>在下面 {@link #QI_ZUI} 旁边加一个 {@link SpecialTitle} 并在 static 块里 {@code register(...)}。</li>
 * </ol>
 *
 * <p>徽章位图字体的像素尺寸和偏移写在字体 json 的 {@code height} / {@code ascent} 里：
 * 现在是 1:1（68x18）。如果觉得名字那一行被撑得太高，把这两个值一起改小即可
 * （例如 12/12 → 45x12），Java 侧不用动。
 */
public final class SpecialTitles {

    /** 位图字体 id：对应 {@code assets/starrailexpress/font/special_titles.json} */
    public static final ResourceLocation FONT = SRE.id("special_titles");

    /** id -> 定义，保持注册顺序（命令补全 / 目录展示都稳定） */
    private static final Map<String, SpecialTitle> REGISTRY = new LinkedHashMap<>();

    // ────────────────────────────────────────────────────────────
    // 内置特殊称号表（加一行 = 加一个特殊称号）
    // ────────────────────────────────────────────────────────────

    /** 祇罪：黑底红边的「罪」字徽章，字形 \uE790 */
    public static final SpecialTitle QI_ZUI = new SpecialTitle(
            "qi_zui", "祇罪", "B01A1A", false,
            SRE.id("textures/title/qi_zui.png"), '\uE790');

    public static final SpecialTitle DAWN = new SpecialTitle(
            "dawn_keeper", "破晓执印者", "F7F4FF", false,
            SRE.id("textures/title/dawn_keeper.png"), '\uE791');
    public static final SpecialTitle ASHES = new SpecialTitle(
            "ash_keeper", "灰烬执印者", "FF6A2A", false,
            SRE.id("textures/title/ash_keeper.png"), '\uE792');
    public static final SpecialTitle SURVIVOR = new SpecialTitle(
            "ash_survivor", "灰烬幸存者", "E9B28E", false,
            SRE.id("textures/title/ash_survivor.png"), '\uE793');

    static {
        register(QI_ZUI);
        register(DAWN);
        register(ASHES);
        register(SURVIVOR);
    }

    private SpecialTitles() {
    }

    // ── 注册 / 查询 ──

    private static void register(SpecialTitle title) {
        if (REGISTRY.containsKey(title.id())) {
            throw new IllegalStateException("重复的特殊称号 id: " + title.id());
        }
        for (SpecialTitle other : REGISTRY.values()) {
            if (other.glyph() == title.glyph()) {
                throw new IllegalStateException(
                        "特殊称号字形重复: " + title.id() + " 与 " + other.id() + " 都用 \\u"
                                + Integer.toHexString(title.glyph()).toUpperCase());
            }
        }
        REGISTRY.put(title.id(), title);
    }

    @Nullable
    public static SpecialTitle get(@Nullable String id) {
        return id == null ? null : REGISTRY.get(id);
    }

    public static Collection<SpecialTitle> all() {
        return Collections.unmodifiableCollection(REGISTRY.values());
    }

    /** 所有特殊称号 id（命令补全用） */
    public static List<String> ids() {
        return List.copyOf(REGISTRY.keySet());
    }

    /** 转成普通 {@link Title} 列表（拼进客户端定义表 / 命令目录展示） */
    public static List<Title> catalogTitles() {
        List<Title> out = new ArrayList<>(REGISTRY.size());
        for (SpecialTitle title : REGISTRY.values()) {
            out.add(title.asTitle());
        }
        return out;
    }

    /** 文本里是否包含任意特殊称号的徽章字形（诊断 / 去重用） */
    public static boolean containsGlyph(@Nullable String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        for (SpecialTitle title : REGISTRY.values()) {
            if (text.indexOf(title.glyph()) >= 0) {
                return true;
            }
        }
        return false;
    }
}
