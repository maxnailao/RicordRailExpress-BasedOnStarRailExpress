package io.wifi.starrailexpress.content.sticker;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 贴纸目录（服务端 / 客户端共用）。
 *
 * <p>
 * 目录里只有「ID + 强调色」这类纯数据；贴纸图片是独立 PNG：
 * {@code assets/starrailexpress/textures/sticker/<id>.png}（走<b>独立纹理</b>，不进方块图集），
 * 名字走翻译键 {@code sre.sticker.<id>.name}。
 *
 * <p>
 * 加新贴纸：把 PNG 放进上面的目录、在 {@link #STICKERS} 末尾追加一条、补三份语言文件即可。
 * 服务端也用这份目录做校验（未知 ID 的贴纸会被拒绝写入组件），所以两端目录必须一致——
 * 它随模组 jar 一起发，天然一致。
 */
public final class StickerCatalog {

    /** 一张可贴的贴纸：ID + 调色板 / 界面强调色。 */
    public record Sticker(String id, int accent) {
    }

    /**
     * 全部贴纸（顺序即 UI 里贴纸库的展示顺序）。
     *
     * <p>
     * 注意：ID 会写进物品组件，<b>已发布的 ID 不要再改</b>，新贴纸一律追加到末尾。
     */
    private static final List<Sticker> STICKERS = List.of(
            new Sticker("star", 0xFFD9A441),
            new Sticker("heart", 0xFFC63434),
            new Sticker("skull", 0xFFEAE2D4),
            new Sticker("lightning", 0xFFF0C878),
            new Sticker("train", 0xFFD9A441),
            new Sticker("ticket", 0xFFEAE2D4),
            new Sticker("clover", 0xFF4A8C5A),
            new Sticker("eye", 0xFF5EB7D8),
            new Sticker("crown", 0xFFD9A441),
            new Sticker("anchor", 0xFF8A7346),
            new Sticker("moon", 0xFFEAE2D4),
            new Sticker("cherry", 0xFFC63434),
            new Sticker("major_fu_la_wa", 0xFF92BEE9),
            new Sticker("major_love_moran", 0xFF86CCD9),
            new Sticker("major_mf12345", 0xFFDBBD7C));

    private static final ResourceLocation FALLBACK_TEXTURE = SRE.id("textures/sticker/star.png");

    private StickerCatalog() {
    }

    public static List<Sticker> all() {
        return STICKERS;
    }

    public static int size() {
        return STICKERS.size();
    }

    @Nullable
    public static Sticker get(String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        for (Sticker sticker : STICKERS) {
            if (sticker.id().equals(id)) {
                return sticker;
            }
        }
        return null;
    }

    public static boolean isValid(@Nullable String id) {
        return get(id) != null;
    }

    /**
     * 贴纸 PNG 的纹理地址（{@code starrailexpress:textures/sticker/<id>.png}）。
     *
     * <p>
     * 未知 ID 返回 {@code null}：渲染器直接跳过，不会让坏数据刷一屏紫黑缺失纹理。
     */
    @Nullable
    public static ResourceLocation texture(@Nullable String id) {
        return isValid(id) ? SRE.id("textures/sticker/" + id + ".png") : null;
    }

    /** 渲染兜底用的纹理（找不到时给贴纸库图标用）。 */
    public static ResourceLocation fallbackTexture() {
        return FALLBACK_TEXTURE;
    }

    public static String nameKey(String id) {
        return "sre.sticker." + id + ".name";
    }

    public static Component displayName(String id) {
        return Component.translatableWithFallback(nameKey(id), id);
    }
}
