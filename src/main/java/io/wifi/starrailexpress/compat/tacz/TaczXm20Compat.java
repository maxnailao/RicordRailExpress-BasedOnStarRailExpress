package io.wifi.starrailexpress.compat.tacz;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * TaCZ-Refabricated 兼容入口（安全门面）：
 * 仅在检测到已安装 {@code tacz} 模组时才会加载 {@link TaczXm20Bridge}，
 * 避免无 TaCZ 环境或数据生成阶段出现类加载异常。
 */
public final class TaczXm20Compat {

    public static final String TACZ_MOD_ID = "tacz";
    public static final ResourceLocation XM20_GUN_ID = SRE.id("xm_20");
    public static final ResourceLocation XM20_AMMO_ID = SRE.id("magnum_bullet");
    public static final ResourceLocation XM20_DEFAULT_SCOPE_ID = SRE.id("xm_20_scope");

    private static volatile boolean initialized = false;
    private static volatile boolean clientInitialized = false;

    private TaczXm20Compat() {
    }

    public static boolean isLoaded() {
        return FabricLoader.getInstance().isModLoaded(TACZ_MOD_ID);
    }

    public static void init() {
        if (initialized || !isLoaded()) {
            return;
        }
        initialized = true;
        TaczXm20Bridge.init();
    }

    public static void initClient() {
        if (clientInitialized || !isLoaded()) {
            return;
        }
        clientInitialized = true;
        TaczXm20ClientBridge.init();
    }

    /** 是否为 TaCZ 版 XM-20 枪械物品栈。 */
    public static boolean isTaczXm20(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !isLoaded()) {
            return false;
        }
        return TaczXm20Bridge.isTaczXm20(stack);
    }

    /** 是否为任意版本 XM-20（TaCZ 枪械或原版兼容物品）。 */
    public static boolean isXm20Any(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        return stack.is(TMMItems.XM_20) || isTaczXm20(stack);
    }

    /** 玩家是否正在使用 TaCZ 版 XM-20 开镜/瞄准（由 TaCZ 自动同步客户端与多人视角）。 */
    public static boolean isAimingTaczXm20(Player player) {
        if (player == null || !isLoaded()) {
            return false;
        }
        return TaczXm20Bridge.isAimingTaczXm20(player);
    }

    /** 构建雪原猎手使用的 XM-20（TaCZ 已安装时返回 TaCZ 栓动枪栈，空仓 0/2 便于开局单发压弹）。 */
    public static ItemStack createXm20Stack() {
        if (isLoaded()) {
            return TaczXm20Bridge.createXm20Stack();
        }
        return TMMItems.XM_20.getDefaultInstance();
    }

    /** 构建 XM-20 配套马格南子弹栈。 */
    public static ItemStack createXm20AmmoStack(int count) {
        int safeCount = Math.max(1, count);
        if (isLoaded()) {
            return TaczXm20Bridge.createXm20AmmoStack(safeCount);
        }
        return new ItemStack(TMMItems.MAGNUM_BULLET, safeCount);
    }

    /** 构建 XM-20 配套瞄准镜（TaCZ 已安装时返回 TaCZ 8x 真倍镜配件）。 */
    public static ItemStack createXm20ScopeStack() {
        if (isLoaded()) {
            return TaczXm20Bridge.createXm20ScopeStack();
        }
        return TMMItems.SCOPE.getDefaultInstance();
    }

    /** TaCZ 版 XM-20 当前是否已安装倍镜配件。 */
    public static boolean hasTaczScopeAttached(ItemStack gunStack) {
        if (gunStack == null || gunStack.isEmpty() || !isLoaded()) {
            return false;
        }
        return TaczXm20Bridge.hasTaczScopeAttached(gunStack);
    }

    /** 玩家背包中是否有可安装到 XM-20 上的倍镜（TaCZ 倍镜配件或旧版倍镜物品）。 */
    public static boolean hasScopeItemInInventory(Player player) {
        if (player == null || !isLoaded()) {
            return false;
        }
        return TaczXm20Bridge.hasScopeItemInInventory(player);
    }

    /** 服务端执行 Shift+左键 快捷装卸 TaCZ XM-20 倍镜。 */
    public static void handleServerScopeAction(ServerPlayer player, ItemStack gunStack, boolean install, boolean inSniperStance) {
        if (player == null || gunStack == null || gunStack.isEmpty() || !isLoaded()) {
            return;
        }
        TaczXm20Bridge.handleServerScopeAction(player, gunStack, install, inSniperStance);
    }

    /**
     * 获取 TaCZ 多变体物品（枪械 / 弹药 / 配件 / 弹药盒）的唯一子标识键；
     * 非 TaCZ 物品或未安装 TaCZ 时返回 {@code null}，用于区分共用同一基础 Item 的不同枪械/子弹/配件。
     */
    public static String getTaczVariantKey(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !isLoaded()) {
            return null;
        }
        return TaczXm20Bridge.getTaczVariantKey(stack);
    }
}
