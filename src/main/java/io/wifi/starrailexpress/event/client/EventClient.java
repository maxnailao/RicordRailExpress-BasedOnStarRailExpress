package io.wifi.starrailexpress.event.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import io.wifi.starrailexpress.event.EventEntry;
import io.wifi.starrailexpress.event.network.EventClaimC2SPayload;
import io.wifi.starrailexpress.event.network.EventImageRequestC2SPayload;
import io.wifi.starrailexpress.event.network.EventImageS2CPayload;
import io.wifi.starrailexpress.event.network.EventProgressS2CPayload;
import io.wifi.starrailexpress.event.network.EventRequestC2SPayload;
import io.wifi.starrailexpress.event.network.EventSyncS2CPayload;
import net.exmo.sre.EXSREClient;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/** 活动系统客户端缓存：列表 JSON + 图片按需拉取 + 击杀进度 + 奖励/条件汉化显示。 */
@Environment(EnvType.CLIENT)
public final class EventClient {

    private static final Logger LOGGER = LoggerFactory.getLogger("sre-events-client");

    private static final List<EventEntry> ENTRIES = new ArrayList<>();
    private static final Map<String, int[]> PROGRESS = new HashMap<>();
    /** 图片 id → 已注册纹理 */
    private static final Map<String, ResourceLocation> TEX_CACHE = new java.util.HashMap<>();
    /** 图片 id → 原始宽高（等比绘制用） */
    private static final Map<String, int[]> DIMS = Collections.synchronizedMap(new HashMap<>());
    private static final Map<String, Long> RETRY_AT = new HashMap<>();
    private static final Map<String, Long> IMAGE_JOBS = new HashMap<>();
    private static long jobId;
    private static java.time.LocalDate serverDay;
    private static boolean receivedList;
    private static long nextRequest;

    private EventClient() {}

    public static void register() {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            TEX_CACHE.values().forEach(client.getTextureManager()::release);
            TEX_CACHE.clear();
            DIMS.clear();
            IMAGE_JOBS.clear();
            RETRY_AT.clear();
            ENTRIES.clear();
            PROGRESS.clear();
            receivedList = false;
            serverDay = null;
            nextRequest = 0;
        });
        ClientPlayNetworking.registerGlobalReceiver(EventSyncS2CPayload.ID,
                (payload, context) -> context.client().execute(() -> applyList(payload.listJson())));
        ClientPlayNetworking.registerGlobalReceiver(EventImageS2CPayload.ID,
                (payload, context) -> context.client().execute(() -> storeImage(payload.imageId(), payload.data())));
        ClientPlayNetworking.registerGlobalReceiver(EventProgressS2CPayload.ID,
                (payload, context) -> context.client().execute(() -> {
                    synchronized (PROGRESS) {
                        int[] c = payload.counts() == null ? new int[0] : payload.counts();
                        int[] arr = new int[2 + c.length];
                        arr[0] = payload.claimed() ? 1 : 0;
                        arr[1] = payload.claimable() ? 1 : 0;
                        System.arraycopy(c, 0, arr, 2, c.length);
                        PROGRESS.put(payload.packKey(), arr);
                    }
                }));
    }

    public static void requestSync() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() != null) {
            ClientPlayNetworking.send(new EventRequestC2SPayload());
            nextRequest = net.minecraft.Util.getMillis() + 5000;
        }
    }

    public static boolean hasRequestedSync() {
        return receivedList || net.minecraft.Util.getMillis() < nextRequest;
    }

    public static List<EventEntry> entries() {
        return Collections.unmodifiableList(ENTRIES);
    }

    /** 当前日期是否处于活动起止窗口内（起止可空，空侧不限制） */
    public static boolean inWindow(EventEntry e) {
        return e.activeOn(serverDay == null ? java.time.LocalDate.now() : serverDay);
    }

    /** 距结束还剩几天；无结束日期返回 Long.MIN_VALUE，已过期返回负数 */
    public static long remainingDays(EventEntry e) {
        if (e.endDate() == null || e.endDate().isEmpty()) return Long.MIN_VALUE;
        try {
            return java.time.temporal.ChronoUnit.DAYS.between(
                    serverDay == null ? java.time.LocalDate.now() : serverDay,
                    java.time.LocalDate.parse(e.endDate().trim()));
        } catch (Exception ex) {
            return Long.MIN_VALUE;
        }
    }

    /** {claimed, claimable, counts...}，键为 eventId#包号 */
    public static int[] progress(String packKey) {
        synchronized (PROGRESS) {
            return PROGRESS.get(packKey);
        }
    }

    public static java.util.List<io.wifi.starrailexpress.event.EventPack> packs(EventEntry e) {
        return io.wifi.starrailexpress.event.EventPack.parse(e.condition(), e.rewards());
    }

    /** 打包前的原始奖励串（';' 分隔）直接转显示文本 */
    public static String packRewardDisplayOf(String raw) {
        return displayRewards(raw);
    }

    /** 单包奖励的中文显示 */
    public static String packRewardDisplay(io.wifi.starrailexpress.event.EventPack pack) {
        List<String> parts = new ArrayList<>();
        for (String r : pack.rewards()) parts.add(displayRewards(r));
        String s = String.join(" · ", parts);
        return s.isEmpty() ? "无" : s;
    }

    /** 结构化奖励串 → 中文显示（旧自由文本原样透传；' | ' 任务包分隔与 ' ; ' 同权） */
    public static String displayRewards(String raw) {
        if (raw == null || raw.isEmpty()) return "无";
        StringBuilder sb = new StringBuilder();
        for (String t : raw.split("[;|]")) {
            String tok = t.trim();
            if (tok.isEmpty()) continue;
            if (sb.length() > 0) sb.append(" · ");
            int c = tok.indexOf(':');
            String k = c < 0 ? tok : tok.substring(0, c);
            String v = c < 0 ? "" : tok.substring(c + 1).trim();
            switch (k) {
                case "coin" -> sb.append("货币 ×").append(v);
                case "voucher" -> sb.append(net.minecraft.network.chat.Component.translatable("sre.event.voucher", v).getString());
                case "pass_xp" -> sb.append(net.minecraft.network.chat.Component.translatable("sre.event.pass_xp", v).getString());
                case "shard" -> sb.append("神话碎片 ×").append(v);
                case "draw" -> sb.append("抽数 ×").append(v);
                case "skin" -> sb.append(skinName(v));
                default -> sb.append(tok);
            }
        }
        return sb.toString();
    }

    /** 条件串显示：支持多条件（; 分隔），逐条转中文，用 “ 且 ” 连接 */
    public static String displayCondition(String cond) {
        if (cond == null || cond.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (String raw : cond.split(";")) {
            String tok = raw.trim();
            if (tok.isEmpty()) continue;
            if (sb.length() > 0) sb.append(" 且 ");
            sb.append(condDisplay(io.wifi.starrailexpress.event.EventCondition.parse(tok)));
        }
        return sb.toString();
    }

    /** 单条条件的中文显示 */
    public static String condDisplay(io.wifi.starrailexpress.event.EventCondition c) {
        if (c == null) return "";
        switch (c.kind()) {
            case io.wifi.starrailexpress.event.EventCondition.ANY:
                return "击杀 " + c.target() + " 人";
            case io.wifi.starrailexpress.event.EventCondition.ROLE:
                return "以" + roleDisplay(c.arg()) + "击杀 " + c.target() + " 人";
            case io.wifi.starrailexpress.event.EventCondition.WEAPON:
                return "以" + weaponDisplay(c.arg()) + "击杀 " + c.target() + " 人";
            default:
                return "";
        }
    }

    /** 条件串每条的目标值数组（顺序与包内 conditions/counts 一致；不可计数条件为 0） */
    public static int[] condTargets(String cond) {
        if (cond == null || cond.isEmpty()) return new int[0];
        String[] parts = cond.split(";");
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            out[i] = io.wifi.starrailexpress.event.EventCondition.parse(parts[i].trim()).target();
        }
        return out;
    }

    /** 条件串每条的显示名数组（顺序与 counts 向量一致，供详情页逐条渲染） */
    public static String[] condDisplays(String cond) {
        if (cond == null || cond.isEmpty()) return new String[0];
        String[] parts = cond.split(";");
        String[] out = new String[parts.length];
        for (int i = 0; i < parts.length; i++) {
            out[i] = condDisplay(io.wifi.starrailexpress.event.EventCondition.parse(parts[i].trim()));
        }
        return out;
    }

    /** 职业 id（namespace:path）→ 中文职业名，失败回退原 id */
    private static String roleDisplay(String roleId) {
        if (roleId == null || roleId.isEmpty()) return "指定职业";
        try {
            net.minecraft.resources.ResourceLocation rl = net.minecraft.resources.ResourceLocation.tryParse(roleId);
            if (rl != null) {
                String n = org.agmas.noellesroles.utils.RoleUtils.getRoleName(rl).getString();
                if (n != null && !n.isEmpty()) return n;
            }
        } catch (Throwable ignored) {}
        return roleId;
    }

    /** 武器类别 → 中文，与 EventManager.weaponTypeOf 的取值对齐 */
    private static String weaponDisplay(String type) {
        if (type == null) return "指定武器";
        switch (type) {
            case "knife": return "刀";
            case "gun": return "枪";
            case "bat": return "棍棒";
            case "grenade": return "手雷";
            case "bow": return "弓箭";
            case "trident": return "三叉戟";
            default: return type;
        }
    }

    private static String skinName(String id) {
        try {
            String n = org.agmas.noellesroles.cs2.CS2SkinInfo.getName(id);
            return (n == null || n.isEmpty()) ? id : n;
        } catch (Exception e) {
            return id;
        }
    }

    /** 配置界面本地预览：写入缓存并注册纹理后立即可以绘制 */
    public static void putLocalImage(String imageId, byte[] data) {
        storeImage(imageId, data);
    }

    /** 在指定框内等比居中绘制活动图片；纹理不可用时触发补拉并返回 false */
    public static boolean drawImage(GuiGraphics g, String imageId, int x, int y, int boxW, int boxH) {
        ResourceLocation tex = ensureTexture(imageId);
        if (tex == null) return false;
        int[] d = DIMS.get(imageId);
        double s = Math.min(boxW / (double) Math.max(1, d[0]), boxH / (double) Math.max(1, d[1]));
        int dw = Math.max(1, (int) (d[0] * s));
        int dh = Math.max(1, (int) (d[1] * s));
        int dx = x + (boxW - dw) / 2;
        int dy = y + (boxH - dh) / 2;
        g.blit(tex, dx, dy, dw, dh, 0, 0, d[0], d[1], d[0], d[1]);
        return true;
    }

    private static ResourceLocation ensureTexture(String id) {
        ResourceLocation cached = TEX_CACHE.get(id);
        if (cached != null) return cached;
        if (id == null || id.isBlank() || IMAGE_JOBS.containsKey(id)) return null;
        Long retry = RETRY_AT.get(id);
        if (retry == null) {
            loadImage(id, null);
        } else if (net.minecraft.Util.getMillis() >= retry) {
            requestImage(id);
        }
        return null;
    }

    private static void requestImage(String id) {
        RETRY_AT.put(id, net.minecraft.Util.getMillis() + 15000);
        if (Minecraft.getInstance().getConnection() != null) {
            ClientPlayNetworking.send(new EventImageRequestC2SPayload(id));
        }
    }

    private static void storeImage(String id, byte[] data) {
        if (data == null || data.length == 0) {
            IMAGE_JOBS.remove(id);
            RETRY_AT.put(id, net.minecraft.Util.getMillis() + 60000);
            return;
        }
        loadImage(id, data);
    }

    private static void loadImage(String id, byte[] data) {
        String safe = sanitize(id);
        if (safe.isEmpty() || safe.contains("..") || !safe.equals(id)) return;
        Path file = imageDir().resolve(safe + ".png");
        long job = ++jobId;
        IMAGE_JOBS.put(id, job);
        Minecraft mc = Minecraft.getInstance();
        CompletableFuture.supplyAsync(() -> {
            try {
                if (data == null && !Files.isRegularFile(file)) return null;
                NativeImage image = NativeImage.read(data == null ? Files.readAllBytes(file) : data);
                if (data != null) {
                    try {
                        Files.createDirectories(file.getParent());
                        Files.write(file, data);
                    } catch (java.io.IOException ex) {
                        LOGGER.warn("活动图片缓存写入失败 {}", file, ex);
                    }
                }
                return image;
            } catch (Exception ex) {
                LOGGER.warn("活动图片加载失败 {}", file, ex);
                return null;
            }
        }, net.minecraft.Util.ioPool()).thenAcceptAsync(image -> {
            if (!IMAGE_JOBS.remove(id, job)) {
                if (image != null) image.close();
                return;
            }
            if (image == null) {
                if (data == null) requestImage(id);
                else RETRY_AT.put(id, net.minecraft.Util.getMillis() + 60000);
                return;
            }
            RETRY_AT.remove(id);
            var textures = mc.getTextureManager();
            var location = textures.register("sre_event", new DynamicTexture(image));
            ResourceLocation old = TEX_CACHE.put(id, location);
            DIMS.put(id, new int[]{image.getWidth(), image.getHeight()});
            if (old != null) textures.release(old);
        }, mc);
    }

    private static Path imageDir() {
        return Paths.get(EXSREClient.CONFIG_PATH + "/sre_events/images");
    }

    private static String sanitize(String id) {
        return id.replaceAll("[^A-Za-z0-9_.\\-]", "");
    }

    private static synchronized void applyList(String json) {
        try {
            JsonElement root = JsonParser.parseString(json);
            if (!root.isJsonArray()) return;
            List<EventEntry> parsed = new ArrayList<>();
            for (JsonElement el : root.getAsJsonArray()) {
                JsonObject o = el.getAsJsonObject();
                parsed.add(new EventEntry(
                        str(o, "id"), str(o, "title"), str(o, "content"), str(o, "rewards"),
                        str(o, "condition"), str(o, "startDate"), str(o, "endDate"),
                        o.has("featured") && o.get("featured").getAsBoolean(),
                        str(o, "imageId"),
                        o.has("createdAt") ? o.get("createdAt").getAsLong() : 0L));
            }
            ENTRIES.clear();
            ENTRIES.addAll(parsed);
            String day = parsed.isEmpty() ? "" : str(root.getAsJsonArray().get(0).getAsJsonObject(), "serverDay");
            serverDay = day.isEmpty() ? null : java.time.LocalDate.parse(day);
            Set<String> ids = new HashSet<>();
            receivedList = true;
            for (EventEntry e : parsed) {
                int count = packs(e).size();
                for (int i = 0; i < count; i++) ids.add(e.id() + "#" + i);
            }
            synchronized (PROGRESS) {
                PROGRESS.keySet().retainAll(ids);
            }
        } catch (Exception ignored) {
        }
    }

    /** 领取任务键（服务端校验后回推新进度，界面自动变"已领取"） */
    public static void requestClaim(String packKey) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() != null) {
            ClientPlayNetworking.send(new EventClaimC2SPayload(packKey));
        }
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }
}