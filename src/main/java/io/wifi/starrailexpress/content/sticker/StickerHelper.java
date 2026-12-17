package io.wifi.starrailexpress.content.sticker;

import io.wifi.starrailexpress.content.item.SkinableItem;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.util.ItemSkinManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 贴纸系统的公共数据入口：读写组件、判断「能不能贴」、切换皮肤时清空。
 *
 * <h2>哪些道具能贴</h2>
 * 「刀 / 手枪 / 球棒」这一整族武器：判定走 {@link SkinableItem#getItemSkinType()}，
 * 把所有皮肤类型里<b>不是</b>手雷 / 帽子 / 弓 / 弩 / 投掷物的都视为可贴武器。
 *
 * <p>
 * 之所以不直接写死 {@code knife / revolver / bat}：左轮家族里有一部分枪（消音手枪、燧发枪、
 * 德林杰、海盗弯刀……）为了不被主皮肤覆盖，声明了<b>独立皮肤类型</b>（如
 * {@code silenced_pistol} / {@code pirate_flintlock} / {@code haidaowandao}），
 * 按那三个常量判断会把它们漏掉；反过来手雷 / 弓弩又不该被贴纸。
 *
 * <h2>为什么存成物品组件</h2>
 * 贴纸跟着道具走（掉落、交易、塞进箱子都还在），所以写进 {@link SREDataComponentTypes#STICKERS}，
 * 由原版容器 / 物品包同步，不需要自己维护玩家维度的数据表。
 */
public final class StickerHelper {

    /**
     * 明确不支持贴纸的皮肤类型：手雷 / 帽子 / 弓 / 弩，以及投掷类（飞刀、手里剑）。
     * 其余（含各枪械/刀具的独立皮肤类型）都按武器处理。
     */
    private static final java.util.Set<String> NOT_STICKERABLE_TYPES = java.util.Set.of(
            ItemSkinManager.SkinTypes.GRENADE,
            ItemSkinManager.SkinTypes.HAT,
            ItemSkinManager.SkinTypes.BOW,
            ItemSkinManager.SkinTypes.CROSSBOW,
            "thrown_knife",
            "ninja_shuriken");

    private StickerHelper() {
    }

    /** 某个道具的皮肤类型；不是可贴武器时返回 {@code null}。 */
    @Nullable
    public static String stickerableType(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof SkinableItem skinable)) {
            return null;
        }
        String type = skinable.getItemSkinType();
        if (type == null) {
            return null;
        }
        return NOT_STICKERABLE_TYPES.contains(type) ? null : type;
    }

    public static boolean isStickerable(ItemStack stack) {
        return stickerableType(stack) != null;
    }

    /** 已贴的贴纸（不可变视图；没有组件时返回空列表）。 */
    public static List<StickerPlacement> get(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return List.of();
        }
        List<StickerPlacement> list = stack.get(SREDataComponentTypes.STICKERS);
        return list == null ? List.of() : list;
    }

    public static int count(ItemStack stack) {
        return get(stack).size();
    }

    /**
     * 写入贴纸：自动过滤未知 ID、夹紧数值、最多保留 3 张；
     * 清空时直接移除组件（保持物品干净，也方便「没有贴纸」的快速判定）。
     */
    public static void set(ItemStack stack, @Nullable List<StickerPlacement> placements) {
        if (!isStickerable(stack)) {
            return;
        }
        List<StickerPlacement> clean = sanitize(placements);
        if (clean.isEmpty()) {
            stack.remove(SREDataComponentTypes.STICKERS);
        } else {
            stack.set(SREDataComponentTypes.STICKERS, List.copyOf(clean));
        }
    }

    public static void clear(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        stack.remove(SREDataComponentTypes.STICKERS);
    }

    /** 过滤 + 夹紧 + 截断到 3 张（服务端与 UI 共用的唯一校验入口）。 */
    public static List<StickerPlacement> sanitize(@Nullable List<StickerPlacement> placements) {
        if (placements == null || placements.isEmpty()) {
            return List.of();
        }
        List<StickerPlacement> result = new ArrayList<>(StickerPlacement.MAX_PER_ITEM);
        for (StickerPlacement placement : placements) {
            if (placement == null || !StickerCatalog.isValid(placement.id())) {
                continue;
            }
            result.add(placement.clamped());
            if (result.size() >= StickerPlacement.MAX_PER_ITEM) {
                break;
            }
        }
        return result;
    }

    /**
     * 玩家切换某个类型的皮肤后，清空其背包里该类型武器上的贴纸。
     *
     * <p>
     * 只清「同一皮肤类型」的道具：换刀皮肤不会误伤球棒 / 手枪。
     * 仅在服务端调用（客户端背包只是服务端状态的副本，不能在这里改）。
     */
    public static void clearStickersForSkinType(@Nullable Player player, @Nullable String skinType) {
        if (!(player instanceof ServerPlayer serverPlayer) || skinType == null || skinType.isBlank()) {
            return;
        }
        if (player.level() == null || player.level().isClientSide()) {
            return;
        }
        boolean changed = false;
        for (ItemStack stack : player.getInventory().items) {
            changed |= clearIfType(stack, skinType);
        }
        changed |= clearIfType(player.getInventory().offhand.get(0), skinType);
        if (changed) {
            // 手持物品在容器菜单槽位里，立即广播一次，客户端不用等下一 tick 的脏检查
            serverPlayer.containerMenu.broadcastChanges();
        }
    }

    private static boolean clearIfType(ItemStack stack, String skinType) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (!skinType.equals(stickerableType(stack))) {
            return false;
        }
        // 已经拿过的物品可能仍带旧 SKIN，必须使其在下次手持时重新读取装备方案。
        boolean changed = stack.remove(SREDataComponentTypes.SKIN) != null;
        return stack.remove(SREDataComponentTypes.STICKERS) != null || changed;
    }
}
