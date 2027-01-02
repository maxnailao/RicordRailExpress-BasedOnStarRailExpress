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

    /** 奶酪：冰蓝高光底板 + 三眼彩虹猫 + 经典奶酪徽章，字形 \uE791 */
    public static final SpecialTitle CHEESE = new SpecialTitle(
            "cheese", "奶酪", "55FFFF", false,
            SRE.id("textures/title/cheese.png"), '\uE791');

    /** 华吉亚：暗黑银红刀光框 + 决心红心 + Chara 笑脸徽章，字形 \uE792 */
    public static final SpecialTitle HUAJIYA = new SpecialTitle(
            "huajiya", "华吉亚", "DC143C", false,
            SRE.id("textures/title/huajiya.png"), '\uE792');

    /** 蛋黄派：暖金琥珀边底板 + 鸡蛋图标 + 蛋黄派徽章，字形 \uE793 */
    public static final SpecialTitle DANHUANGPAI = new SpecialTitle(
            "danhuangpai", "蛋黄派", "FFC83D", false,
            SRE.id("textures/title/danhuangpai.png"), '\uE793');

    /** 芙拉瓦：淡粉天蓝边框 + 蓝耳机与蓝花徽章，字形 \uE794 */
    public static final SpecialTitle FULAWA = new SpecialTitle(
            "fulawa", "芙拉瓦", "FFB7E2", false,
            SRE.id("textures/title/fulawa.png"), '\uE794');

    /** JiaLe：金色切角边框与手写签名。 */
    public static final SpecialTitle JIALE = new SpecialTitle(
            "jiale", "JiaLe", "D4AF37", false,
            SRE.id("textures/title/jiale.png"), '\uE795');

    /** nina：黑猫与星月夜空徽章。 */
    public static final SpecialTitle NINA = new SpecialTitle(
            "nina", "nina", "FFE991", false,
            SRE.id("textures/title/nina.png"), '\uE796');

    /** 清酒肆：星空底色与金红徽章。 */
    public static final SpecialTitle QING_JIU_SI = new SpecialTitle(
            "qing_jiu_si", "清酒肆", "FFF3BF", false,
            SRE.id("textures/title/qing_jiu_si.png"), '\uE797');

    /** 陌行：蓝底星月与红帽头像。 */
    public static final SpecialTitle MO_XING = new SpecialTitle(
            "mo_xing", "陌行", "FFD732", false,
            SRE.id("textures/title/mo_xing.png"), '\uE798');

    /** 晓空：紫龙环绕的淡紫色字样。 */
    public static final SpecialTitle XIAO_KONG = new SpecialTitle(
            "xiao_kong", "晓空", "DB98FF", false,
            SRE.id("textures/title/xiao_kong.png"), '\uE799');

    /** 天天：云朵左侧为蓝环，右侧用铁链将名字与金锭相连。 */
    public static final SpecialTitle TIAN_TIAN = new SpecialTitle(
            "tian_tian", "天天", "76D3FF", false,
            SRE.id("textures/title/tian_tian.png"), '\uE79A');

    /** 超大杯：灰金切角画框 + 创世纪风格「超大杯」书法徽章，字形 \uE79B */
    public static final SpecialTitle CHAODABEI = new SpecialTitle(
            "chaodabei", "超大杯", "F2C94C", false,
            SRE.id("textures/title/chaodabei.png"), '\uE79B');

    /** 阿远：粉色樱花车票与深莓红字样。 */
    public static final SpecialTitle A_YUAN = new SpecialTitle(
            "a_yuan", "阿远", "FF91B8", false,
            SRE.id("textures/title/a_yuan.png"), '\uE79C');

    /** 涟漪：蓝白双鱼、水波与气泡。 */
    public static final SpecialTitle LIAN_YI = new SpecialTitle(
            "lian_yi", "涟漪", "82CBFF", false,
            SRE.id("textures/title/lian_yi.png"), '\uE79D');

    static {
        register(QI_ZUI);
        register(CHEESE);
        register(HUAJIYA);
        register(DANHUANGPAI);
        register(FULAWA);
        register(JIALE);
        register(NINA);
        register(QING_JIU_SI);
        register(MO_XING);
        register(XIAO_KONG);
        register(TIAN_TIAN);
        register(CHAODABEI);
        register(A_YUAN);
        register(LIAN_YI);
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
