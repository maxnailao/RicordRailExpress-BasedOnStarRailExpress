package io.wifi.starrailexpress.index;

import com.mojang.serialization.Codec;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.content.item.component.SREWritableBookContent;
import io.wifi.starrailexpress.content.item.component.SREWrittenBookContent;
import io.wifi.starrailexpress.content.sticker.StickerPlacement;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;

import org.jetbrains.annotations.NotNull;

import java.util.function.UnaryOperator;

public interface SREDataComponentTypes {
    DataComponentType<String> POISONER = register("poisoner",
            stringBuilder -> stringBuilder.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));
    DataComponentType<String> ARMORER = register("armorer",
            stringBuilder -> stringBuilder.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));
    /**
     * 虚拟护盾试剂的「放置者」UUID。
     *
     * <p>放在食物盘 / 饮料盘上的虚拟护盾试剂，会在盘子方块实体上留下 {@code virtualArmorer}，
     * 由下一个拿取食物的玩家把这枚标记搬到物品上（与 {@link #ARMORER} 完全同一套流程），
     * 喝下时才结算成虚拟护盾点数条（见 {@code VirtualShieldComponent}）。
     * 移植自 SRE 的同名数据组件。
     */
    DataComponentType<String> VIRTUAL_ARMORER = register("virtual_armorer",
            stringBuilder -> stringBuilder.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));
    DataComponentType<Boolean> USED = register("used",
            stringBuilder -> stringBuilder.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));
    DataComponentType<String> OWNER = register("owner",
            stringBuilder -> stringBuilder.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));
    DataComponentType<String> SKIN = register("skin",
            stringBuilder -> stringBuilder.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));
    DataComponentType<ResourceLocation> TEXTURE = register("texture",
            (builder) -> builder.persistent(ResourceLocation.CODEC).networkSynchronized(ResourceLocation.STREAM_CODEC));
    DataComponentType<Boolean> SCOPE_ATTACHED = register("scope_attached",
            stringBuilder -> stringBuilder.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));
    DataComponentType<Integer> AMMO_COUNT = register("ammo_count",
            stringBuilder -> stringBuilder.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));
    DataComponentType<Integer> WEAPON_USED_TIME = register("weapon_used_time",
            stringBuilder -> stringBuilder.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));
    // 标记：该物品（赞助者 plush）替代了开局信封，右键应打开游戏介绍 GUI 而非放置方块
    DataComponentType<Boolean> SPONSOR_INTRO = register("sponsor_intro",
            stringBuilder -> stringBuilder.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    /** 自定义列车物品的编号（同一个 custom_item 物品靠它区分不同自定义物品）。 */
    DataComponentType<String> CUSTOM_ITEM_ID = register("custom_item_id",
            stringBuilder -> stringBuilder.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));
    /**
     * 自定义列车物品的「已用次数」（耐久消耗）。
     *
     * <p>
     * 刻意<b>不占用</b>原版 {@code MAX_DAMAGE} 组件：所有自定义列车物品共用同一个注册物品，
     * 耐久上限只能实时读配置（改完配置重载立即生效），所以物品堆上只存「已经用了几次」，
     * 耐久条由 {@code CustomItem} 的 {@code isBarVisible/getBarWidth/getBarColor} 自己画。
     */
    DataComponentType<Integer> CUSTOM_ITEM_DAMAGE = register("custom_item_damage",
            stringBuilder -> stringBuilder.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));
    /** 自定义方块的编号（同一个 custom_block 方块 / 物品靠它区分不同自定义方块）。 */
    DataComponentType<String> CUSTOM_BLOCK_ID = register("custom_block_id",
            stringBuilder -> stringBuilder.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));

    DataComponentType<String> CUFF_APPLIER = register("cuff_applier",
            builder -> builder.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));

    /**
     * 贴在刀 / 手枪 / 球棒上的贴纸（最多 3 张）。
     *
     * <p>
     * 数据只记录「贴纸 ID + 在道具平面上的位置 / 大小 / 旋转」，效果由客户端
     * {@code StickerItemRenderer} 在物品渲染时叠加；切换皮肤时由
     * {@code StickerHelper.clearStickersForSkinType} 自动清空。
     */
    DataComponentType<java.util.List<StickerPlacement>> STICKERS = register("stickers",
            builder -> builder.persistent(StickerPlacement.LIST_CODEC)
                    .networkSynchronized(StickerPlacement.LIST_STREAM_CODEC).cacheEncoding());

    private static <T> DataComponentType<T> register(String name,
            @NotNull UnaryOperator<DataComponentType.Builder<T>> builderOperator) {
        return Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, SRE.id(name),
                builderOperator.apply(DataComponentType.builder()).build());
    }

    // 更多字数限制的书编辑component
    public static DataComponentType<SREWritableBookContent> WRITABLE_BOOK_CONTENT = register("writable_book_content",
            (builder) -> builder.persistent(SREWritableBookContent.CODEC)
                    .networkSynchronized(SREWritableBookContent.STREAM_CODEC).cacheEncoding());
    public static final DataComponentType<SREWrittenBookContent> WRITTEN_BOOK_CONTENT = register("written_book_content",
            (builder) -> builder.persistent(SREWrittenBookContent.CODEC)
                    .networkSynchronized(SREWrittenBookContent.STREAM_CODEC).cacheEncoding());
}
