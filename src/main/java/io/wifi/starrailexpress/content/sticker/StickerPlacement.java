package io.wifi.starrailexpress.content.sticker;

import com.mojang.serialization.Codec;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;

import java.util.List;
import java.util.Locale;

/**
 * 一张「已经贴到道具上」的贴纸。
 *
 * <p>
 * 平面贴纸使用<b>道具本地平面坐标</b>（0..1，与 16×16 的物品贴图一一对应）：
 * <ul>
 * <li>{@code x}：贴纸中心在道具平面上的横向位置，0 = 左边缘，1 = 右边缘；</li>
 * <li>{@code y}：贴纸中心在道具平面上的纵向位置，0 = 底边，1 = 顶边（和模型坐标一致，不是屏幕坐标）；</li>
 * <li>{@code size}：贴纸边长，单位同样是「道具宽度 = 1」；</li>
 * <li>{@code rotation}：绕贴纸中心的旋转角（度，逆时针为正）。</li>
 * </ul>
 *
 * <p>
 * 序列化刻意用紧凑字符串（{@code id|x|y|size|rotation}，后四项是千分比 / 整度），
 * 比逐字段 compound 更省 NBT 与网络字节；解析永远不抛异常（坏数据退化成默认值），
 * 避免一条损坏的贴纸把整件物品的组件解码带崩。
 *
 * @param id       贴纸 ID（见 {@link StickerCatalog}）
 * @param x        横向位置 0..1
 * @param y        纵向位置 0..1
 * @param size     边长 0.08..0.9
 * @param rotation 旋转角度（度），规范到 (-180, 180]
 */
public record StickerPlacement(String id, float x, float y, float size, float rotation, Surface surface) {
    // 3D 时 x、y、z 是模型包围盒内的归一化坐标。法线独立保存，避免依赖资源包的面顺序。
    public record Surface(float z, int nx, int ny, int nz) {
        public Surface {
            z = Float.isFinite(z) ? Mth.clamp(z, 0, 1) : 0.5F;
            nx = Mth.clamp(nx, -1000, 1000);
            ny = Mth.clamp(ny, -1000, 1000);
            nz = Mth.clamp(nz, -1000, 1000);
            if (nx == 0 && ny == 0 && nz == 0) nz = 1000;
        }
    }

    public StickerPlacement(String id, float x, float y, float size, float rotation) {
        this(id, x, y, size, rotation, null);
    }

    /** 单件道具最多贴几张。 */
    public static final int MAX_PER_ITEM = 3;

    /** 边长下限：再小在物品图标里就看不见了。 */
    public static final float MIN_SIZE = 0.08F;
    /** 边长上限：再大就整块盖住皮肤了，留一点余地。 */
    public static final float MAX_SIZE = 0.9F;

    public static final Codec<StickerPlacement> CODEC = Codec.STRING
            .xmap(StickerPlacement::parse, StickerPlacement::encode);

    /** 组件里存的是 {@link List}；列表元素本身仍是每张一个字符串。 */
    public static final Codec<List<StickerPlacement>> LIST_CODEC = CODEC.listOf();

    public static final StreamCodec<io.netty.buffer.ByteBuf, StickerPlacement> STREAM_CODEC =
            ByteBufCodecs.STRING_UTF8.map(StickerPlacement::parse, StickerPlacement::encode);

    public static final StreamCodec<io.netty.buffer.ByteBuf, List<StickerPlacement>> LIST_STREAM_CODEC =
            ByteBufCodecs.collection(java.util.ArrayList::new, STREAM_CODEC);

    /** 位置 / 大小 / 角度全部夹到合法区间；ID 不做校验（校验在 {@link StickerHelper#sanitize}）。 */
    public StickerPlacement clamped() {
        return new StickerPlacement(
                id == null ? "" : id,
                Mth.clamp(x, 0.0F, 1.0F),
                Mth.clamp(y, 0.0F, 1.0F),
                Mth.clamp(size, MIN_SIZE, MAX_SIZE),
                normalizeRotation(rotation), surface);
    }

    /** 旋转角规范到 (-180, 180]。 */
    public static float normalizeRotation(float degrees) {
        if (!Float.isFinite(degrees)) {
            return 0.0F;
        }
        float wrapped = degrees % 360.0F;
        if (wrapped > 180.0F) {
            wrapped -= 360.0F;
        } else if (wrapped <= -180.0F) {
            wrapped += 360.0F;
        }
        return wrapped;
    }

    public String encode() {
        return id + "|" + Math.round(x * 1000.0F)
                + "|" + Math.round(y * 1000.0F)
                + "|" + Math.round(size * 1000.0F)
                + "|" + Math.round(rotation)
                + (surface == null ? "" : "|" + Math.round(surface.z * 1000) + "|"
                        + surface.nx + "|" + surface.ny + "|" + surface.nz);
    }

    /** 永不抛异常的宽松解析：缺字段 / 坏数字都用默认值补齐。 */
    public static StickerPlacement parse(String raw) {
        String text = raw == null ? "" : raw;
        String[] parts = text.split("\\|", -1);
        String id = parts.length > 0 ? parts[0].trim() : "";
        float x = parts.length > 1 ? parseThousand(parts[1], 0.5F) : 0.5F;
        float y = parts.length > 2 ? parseThousand(parts[2], 0.5F) : 0.5F;
        float size = parts.length > 3 ? parseThousand(parts[3], 0.32F) : 0.32F;
        float rotation = 0.0F;
        if (parts.length > 4) {
            try {
                rotation = Float.parseFloat(parts[4].trim());
            } catch (NumberFormatException ignored) {
                rotation = 0.0F;
            }
        }
        Surface surface = null;
        if (parts.length == 9) {
            try {
                surface = new Surface(Integer.parseInt(parts[5]) / 1000F, Integer.parseInt(parts[6]),
                        Integer.parseInt(parts[7]), Integer.parseInt(parts[8]));
            } catch (NumberFormatException ignored) {
                // 损坏的空间信息退回旧平面格式。
            }
        }
        return new StickerPlacement(id, x, y, size, rotation, surface).clamped();
    }

    private static float parseThousand(String raw, float fallback) {
        try {
            return Integer.parseInt(raw.trim()) / 1000.0F;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    /** 给 UI / 日志用的可读形式（不走翻译键）。 */
    public String debugString() {
        return String.format(Locale.ROOT, "%s@(%.3f,%.3f) x%.3f r%.1f", id, x, y, size, rotation);
    }
}
