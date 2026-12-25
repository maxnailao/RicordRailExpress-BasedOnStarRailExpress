package io.wifi.starrailexpress.client.gui.lobby;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.gui.screen.PlayerStatsScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.AnnouncementScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.ClientOptionsScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.EventScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.MenuHubScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.RoleCardScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.ShopScreen;
import io.wifi.starrailexpress.client.gui.screen.maprotation.MapRotationScreen;
import io.wifi.starrailexpress.client.gui.screen.rateup.RoleRateUpEditScreen;
import io.wifi.starrailexpress.client.gui.screen.rateup.RoleRateUpViewScreen;
import io.wifi.starrailexpress.client.gui.screen.roster.RoleRosterEditScreen;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.content.mail.MailboxScreen;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import org.agmas.noellesroles.client.screen.CS2WarehouseScreen;
import org.agmas.noellesroles.client.screen.GameManagementScreen;
import org.agmas.noellesroles.client.screen.LootInfoScreen;
import org.agmas.noellesroles.client.screen.RoleIntroduceScreen;
import org.agmas.noellesroles.client.screen.SkinPreviewScreen;
import org.agmas.noellesroles.packet.Loot.LootPoolsInfoCheckC2SPacket;
import org.agmas.noellesroles.utils.lottery.LotteryManager;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.Objects;

/**
 * <b>大厅跨屏深度联动总线（LobbyLiveSyncBus）</b>。
 *
 * <p>
 * 贯穿《午夜天文深井巨轮》主菜单与全部 15 个大厅子页的核心状态神经中枢：
 * <ul>
 *     <li>维护活跃的 {@link MenuHubScreen} 会话锚点，使子页间经由「天文联轨」连续跳转后按 {@code ESC}
 *     始终一步返回同一个活体巨轮实例，杜绝多层套娃栈与状态丢失；</li>
 *     <li>记录离开主轮时的基线快照与子页内主动操作事件，归位时自动比对差值并向巨轮投递
 *     {@link ReturnEcho}（驱动 260ms 反向归位动画、双追针回锁、齿轮微振与鎏金同步提示）；</li>
 *     <li>为悬浮联轨条提供 500ms 节流的实时大厅遥测快照与跨页统一路由。</li>
 * </ul>
 * </p>
 */
@Environment(EnvType.CLIENT)
public final class LobbyLiveSyncBus {

    private static final long SNAPSHOT_TTL_MS = 500L;
    private static final long ECHO_EXPIRE_MS = 90_000L;

    /** 返回主轮时交付给巨轮的联动回响载荷。 */
    public record ReturnEcho(
            String entryId,
            String message,
            int accentColor,
            boolean stateChanged
    ) {
    }

    private static WeakReference<MenuHubScreen> activeHub = new WeakReference<>(null);
    private static boolean sessionActive;
    private static boolean inSubscreen;
    private static String currentEntryId = "";

    @Nullable
    private static SalonLiveDataSnapshot departureSnapshot;
    private static boolean departureUltraPerf;

    // 子页内显式操作回响（如购买、领邮件、领活动、保存轮换/配置、切卡）
    private static String pendingEchoEntryId = "";
    private static String pendingEchoMessage = "";
    private static int pendingEchoAccent = SRETheme.GILT;
    private static long pendingEchoAtMs;

    // 联轨内即时反馈轻提示
    private static String railToast = "";
    private static int railToastColor = SRETheme.GILT;
    private static long railToastUntilMs;

    // 500ms 节流遥测缓存（供顶沿联轨条实时读取）
    @Nullable
    private static SalonLiveDataSnapshot cachedLiveSnapshot;
    private static long cachedLiveAtMs;

    private LobbyLiveSyncBus() {
    }

    /** 从巨轮主屏进入任意子页前开启联动会话并记录基线快照。 */
    public static void beginSession(MenuHubScreen hub, String entryId, @Nullable SalonLiveDataSnapshot snapshot) {
        activeHub = new WeakReference<>(hub);
        sessionActive = hub != null;
        inSubscreen = sessionActive;
        currentEntryId = entryId == null ? "" : entryId;
        departureSnapshot = snapshot;
        SREClientConfig cfg = SREClientConfig.instance();
        departureUltraPerf = cfg != null && cfg.isUltraPerfMode();
        pendingEchoEntryId = "";
        pendingEchoMessage = "";
        pendingEchoAtMs = 0L;
        cachedLiveSnapshot = snapshot;
        cachedLiveAtMs = System.currentTimeMillis();
    }

    /** 在子页之间横向跳转或进入下级子页时更新当前所在入口 ID。 */
    public static void onEnterSubscreen(String entryId) {
        if (entryId != null && !entryId.isEmpty()) {
            currentEntryId = entryId;
        }
        if (sessionActive) {
            inSubscreen = true;
        }
    }

    /** 主轮彻底关闭退回大厅世界时结束会话，确保不干扰后续独立打开的界面。 */
    public static void endSession() {
        sessionActive = false;
        inSubscreen = false;
        activeHub = new WeakReference<>(null);
        currentEntryId = "";
        departureSnapshot = null;
        pendingEchoEntryId = "";
        pendingEchoMessage = "";
        pendingEchoAtMs = 0L;
        railToast = "";
        railToastUntilMs = 0L;
    }

    public static boolean isSessionActive() {
        return sessionActive && activeHub.get() != null;
    }

    @Nullable
    public static MenuHubScreen activeHub() {
        return sessionActive ? activeHub.get() : null;
    }

    public static String currentEntryId() {
        return currentEntryId;
    }

    /** 子页内执行关键变更后调用，向巨轮登记回响并在联轨条上弹出即时反馈。 */
    public static void notifyAction(String entryId, String message, int accentColor) {
        if (message == null || message.isEmpty()) {
            return;
        }
        String resolvedId = (entryId != null && !entryId.isEmpty()) ? entryId : currentEntryId;
        pendingEchoEntryId = resolvedId;
        pendingEchoMessage = message;
        pendingEchoAccent = accentColor == 0 ? SRETheme.GILT : accentColor;
        pendingEchoAtMs = System.currentTimeMillis();
        flashRailToast(message, pendingEchoAccent);
        invalidateSnapshot();
    }

    /** 在顶沿联轨条下方显示短暂鎏金微提示（不覆盖原界面内容）。 */
    public static void flashRailToast(String message, int accentColor) {
        railToast = message == null ? "" : message;
        railToastColor = accentColor == 0 ? SRETheme.GILT : accentColor;
        railToastUntilMs = System.currentTimeMillis() + 2400L;
    }

    public static String activeRailToast() {
        return System.currentTimeMillis() < railToastUntilMs ? railToast : "";
    }

    public static int activeRailToastColor() {
        return railToastColor;
    }

    public static void invalidateSnapshot() {
        cachedLiveAtMs = 0L;
    }

    /** 获取 500ms 节流的实时大厅快照（零每帧重复采样开销）。 */
    public static SalonLiveDataSnapshot cachedSnapshot(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (cachedLiveSnapshot == null || now - cachedLiveAtMs >= SNAPSHOT_TTL_MS) {
            cachedLiveSnapshot = SalonLiveDataSnapshot.capture(mc);
            cachedLiveAtMs = now;
        }
        return cachedLiveSnapshot;
    }

    /**
     * 玩家返回 {@link MenuHubScreen} 时消费本次联动回响。
     * <p>若未处于子页返回会话则返回 {@code null}；否则先取显式操作事件，再自动对比离开前后快照差异。</p>
     */
    @Nullable
    public static ReturnEcho consumeReturnEcho(@Nullable SalonLiveDataSnapshot now) {
        if (!sessionActive || !inSubscreen) {
            return null;
        }
        inSubscreen = false;
        String entryId = currentEntryId;
        long nowMs = System.currentTimeMillis();

        // 1. 优先消费子页主动上报的显式变更
        if (!pendingEchoMessage.isEmpty() && nowMs - pendingEchoAtMs <= ECHO_EXPIRE_MS) {
            ReturnEcho echo = new ReturnEcho(
                    pendingEchoEntryId.isEmpty() ? entryId : pendingEchoEntryId,
                    pendingEchoMessage,
                    pendingEchoAccent,
                    true);
            clearPendingEcho();
            departureSnapshot = now;
            return echo;
        }

        // 2. 自动比对离开主轮与回归主轮时的核心状态差值
        SalonLiveDataSnapshot prev = departureSnapshot;
        SREClientConfig cfg = SREClientConfig.instance();
        boolean curUltra = cfg != null && cfg.isUltraPerfMode();
        departureSnapshot = now;
        clearPendingEcho();

        if (prev != null && now != null) {
            if (prev.activeRoleCardIndex() != now.activeRoleCardIndex()) {
                String msg = now.activeRoleCardIndex() >= 0
                        ? ("职业卡已装填：" + now.activeRoleCardLabel())
                        : "职业卡已卸下 · 巨轮已同步";
                return new ReturnEcho("role_cards", msg,
                        now.activeRoleCardIndex() >= 0 ? SRETheme.GREEN : SRETheme.GOLD, true);
            }
            if (now.unreadMailCount() < prev.unreadMailCount() || now.claimableMailCount() < prev.claimableMailCount()) {
                return new ReturnEcho("mail", "列车信箱已清点 · 徽标已同步", SRETheme.GILT, true);
            }
            if (prev.hasRateUp() != now.hasRateUp() || !Objects.equals(prev.rateUpLabel(), now.rateUpLabel())) {
                return new ReturnEcho("role_rate_up", "概率 UP 已更新：" + now.rateUpLabel(), SRETheme.AMBER, true);
            }
            if (prev.gameplayTipsEnabled() != now.gameplayTipsEnabled() || departureUltraPerf != curUltra) {
                departureUltraPerf = curUltra;
                return new ReturnEcho("client_options", "客户端偏好已即时同步至巨轮", 0xFF9CD4FF, true);
            }
            if (prev.participating() != now.participating()) {
                return new ReturnEcho("participation",
                        now.participating() ? "发车队列已切为满弦" : "发车队列已切为暂留",
                        now.participating() ? SRETheme.GREEN : SRETheme.AMBER, true);
            }
            if (!Objects.equals(prev.showcaseMapName(), now.showcaseMapName())) {
                return new ReturnEcho("map_rotation", "热门路线已刷新：" + now.showcaseMapName(), SRETheme.BLUE, true);
            }
        }

        departureUltraPerf = curUltra;
        return new ReturnEcho(entryId, "", SRETheme.GILT, false);
    }

    private static void clearPendingEcho() {
        pendingEchoEntryId = "";
        pendingEchoMessage = "";
        pendingEchoAtMs = 0L;
    }

    /** 将任意已接入的大厅子页实例反查为其注册表入口 ID；非大厅子页返回 {@code null}。 */
    @Nullable
    public static String entryIdForScreen(@Nullable Screen screen) {
        if (screen == null) return null;
        if (screen instanceof RoleCardScreen) return "role_cards";
        if (screen instanceof io.wifi.starrailexpress.battlepass.client.BattlePassScreen) return "battle_pass";
        if (screen instanceof CS2WarehouseScreen) return "warehouse";
        if (screen instanceof ShopScreen) return "shop";
        if (screen instanceof LootInfoScreen) return "lottery";
        if (screen instanceof SkinPreviewScreen) return "accessories";
        if (screen instanceof RoleRateUpEditScreen || screen instanceof RoleRateUpViewScreen) return "role_rate_up";
        if (screen instanceof MailboxScreen) return "mail";
        if (screen instanceof EventScreen) return "events";
        if (screen instanceof AnnouncementScreen) return "announcements";
        if (screen instanceof RoleIntroduceScreen) return "role_introduce";
        if (screen instanceof MapRotationScreen) return "map_rotation";
        if (screen instanceof PlayerStatsScreen) return "player_stats";
        if (screen instanceof ClientOptionsScreen) return "client_options";
        if (screen instanceof GameManagementScreen) return "game_management";
        if (screen instanceof RoleRosterEditScreen) return "role_rotation";
        return null;
    }

    /** 统一返回活体巨轮主菜单（若原实例已回收则平滑重建）。 */
    public static void returnToHub(Minecraft mc) {
        if (mc == null) return;
        MenuHubScreen hub = activeHub();
        playDetent(mc, 1.02F);
        if (hub != null) {
            mc.setScreen(hub);
        } else {
            mc.setScreen(new MenuHubScreen());
        }
    }

    /** 在联轨内一键横向跳转至目标大厅子页，保持父锚点始终指向同一巨轮，杜绝多层套娃。 */
    public static void jumpToSubscreen(Minecraft mc, String targetId, int slideDirection) {
        if (mc == null || targetId == null || targetId.isEmpty()) return;
        if (targetId.equals(currentEntryId) && entryIdForScreen(mc.screen) != null
                && targetId.equals(entryIdForScreen(mc.screen))) {
            return;
        }
        MenuHubScreen hub = activeHub();
        Screen parentAnchor = hub != null ? hub : mc.screen;
        SalonLiveDataSnapshot snap = cachedSnapshot(mc);

        Screen target = createScreenFor(targetId, parentAnchor, snap);
        if (target == null) {
            return;
        }
        onEnterSubscreen(targetId);
        HorologiumTransition.playRailSlide(slideDirection, accentFor(targetId));
        playDetent(mc, slideDirection >= 0 ? 1.18F : 0.94F);
        mc.setScreen(target);
    }

    /** 在子页联轨上直接原位切换参战/暂留队列（零离开当前子页）。 */
    public static void toggleParticipationInline(Minecraft mc) {
        if (mc == null || mc.player == null || mc.player.connection == null) return;
        SalonLiveDataSnapshot snap = cachedSnapshot(mc);
        boolean next = !snap.participating();
        mc.player.connection.sendCommand("tmm:participate");
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.LEVER_CLICK, next ? 1.20F : 0.80F, 0.55F));
        notifyAction("participation", next ? "已切为满弦 · 准点登车" : "已切为卸弦 · 暂留站台",
                next ? SRETheme.GREEN : SRETheme.AMBER);
    }

    @Nullable
    private static Screen createScreenFor(String id, @Nullable Screen parent, SalonLiveDataSnapshot snap) {
        return switch (id) {
            case "role_cards" -> new RoleCardScreen(parent);
            case "battle_pass" -> new io.wifi.starrailexpress.battlepass.client.BattlePassScreen(parent);
            case "warehouse" -> new CS2WarehouseScreen(parent);
            case "shop" -> new ShopScreen(parent);
            case "lottery" -> {
                if (LotteryManager.getInstance().getLotteryPools().isEmpty()) {
                    ClientPlayNetworking.send(new LootPoolsInfoCheckC2SPacket());
                }
                yield new LootInfoScreen(0, 0, 0, parent);
            }
            case "accessories" -> new SkinPreviewScreen(parent);
            case "role_rate_up" -> snap.operator() ? new RoleRateUpEditScreen(parent) : new RoleRateUpViewScreen(parent);
            case "mail" -> new MailboxScreen(parent);
            case "events" -> new EventScreen(parent);
            case "announcements" -> new AnnouncementScreen(parent);
            case "role_introduce" -> new RoleIntroduceScreen(parent);
            case "map_rotation" -> new MapRotationScreen(parent);
            case "player_stats" -> snap.playerUuid() != null ? new PlayerStatsScreen(snap.playerUuid(), parent) : null;
            case "client_options" -> new ClientOptionsScreen(parent);
            case "game_management" -> snap.operator() ? new GameManagementScreen(parent) : null;
            case "role_rotation" -> snap.operator() ? new RoleRosterEditScreen(parent) : null;
            default -> null;
        };
    }

    public static int accentFor(String id) {
        if (id == null) return SRETheme.GOLD;
        return switch (id) {
            case "role_cards" -> SRETheme.GREEN;
            case "battle_pass" -> 0xFFF4C95D;
            case "warehouse", "role_rate_up" -> SRETheme.GILT;
            case "shop", "events" -> SRETheme.AMBER;
            case "lottery", "game_management", "role_rotation" -> SRETheme.EMBER;
            case "accessories", "map_rotation", "player_stats", "client_options" -> SRETheme.BLUE;
            case "mail" -> SRETheme.SIGNAL;
            default -> SRETheme.GOLD;
        };
    }

    private static void playDetent(Minecraft mc, float pitch) {
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), pitch, 0.42F));
    }
}
