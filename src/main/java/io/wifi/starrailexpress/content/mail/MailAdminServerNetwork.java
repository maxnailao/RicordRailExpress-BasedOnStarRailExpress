package io.wifi.starrailexpress.content.mail;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.battlepass.BattlePassConfigManager;
import io.wifi.starrailexpress.battlepass.PassReward;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 邮件管理后台服务端网络处理（纯服务端安全，严禁引用任何客户端类）。
 */
public final class MailAdminServerNetwork {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    public static final class SendMailRequest {
        /** "selected" | "online_all" | "everyone_all" */
        public String mode = "selected";
        /** 已勾选玩家的 UUID 列表 */
        public List<String> targetUuids = new ArrayList<>();
        /** 额外手动输入的离线玩家名或 UUID 列表 */
        public List<String> manualTargets = new ArrayList<>();
        public String sender = "";
        public String title = "";
        public String content = "";
        public int validDays = 0;
        public List<PassReward> rewards = new ArrayList<>();
    }

    private MailAdminServerNetwork() {
    }

    public static void handleAction(ServerPlayer admin, MinecraftServer server, MailAdminActionC2SPayload payload) {
        if (admin == null || payload == null) return;
        if (!admin.hasPermissions(2)) {
            admin.sendSystemMessage(Component.literal("[列车邮箱] 权限不足：仅 OP（权限等级 >= 2）可使用发件管理。")
                    .withStyle(ChatFormatting.RED));
            return;
        }

        switch (payload.action()) {
            case MailAdminActionC2SPayload.ACT_OPEN ->
                    sendAdminSnapshot(admin, server, true, "", "", "", false);

            case MailAdminActionC2SPayload.ACT_REFRESH ->
                    sendAdminSnapshot(admin, server, false, payload.arg1(), payload.arg2(), "已刷新玩家名册与邮箱数据", false);

            case MailAdminActionC2SPayload.ACT_SEND ->
                    handleSend(admin, server, payload.payloadJson());

            case MailAdminActionC2SPayload.ACT_INSPECT_PLAYER ->
                    handleInspect(admin, server, payload.arg1());

            case MailAdminActionC2SPayload.ACT_DELETE_MAIL ->
                    handleDeleteMail(admin, server, payload.arg1(), payload.arg2());

            case MailAdminActionC2SPayload.ACT_CLEAR_PLAYER ->
                    handleClearPlayer(admin, server, payload.arg1());

            case MailAdminActionC2SPayload.ACT_SAVE_TEMPLATE ->
                    handleSaveTemplate(admin, server, payload.payloadJson());

            case MailAdminActionC2SPayload.ACT_DELETE_TEMPLATE -> {
                MailTemplateStore.delete(payload.arg1());
                sendAdminSnapshot(admin, server, false, "", "", "已删除邮件模板", false);
            }

            default -> {
            }
        }
    }

    public static void openAdminScreen(ServerPlayer admin, MinecraftServer server) {
        if (admin == null || !admin.hasPermissions(2)) return;
        sendAdminSnapshot(admin, server, true, "", "", "", false);
    }

    private static void handleSend(ServerPlayer admin, MinecraftServer server, String json) {
        SendMailRequest req;
        try {
            req = GSON.fromJson(json, SendMailRequest.class);
        } catch (Exception e) {
            sendAdminSnapshot(admin, server, false, "", "", "发件请求解析失败：" + e.getMessage(), true);
            return;
        }
        if (req == null) {
            sendAdminSnapshot(admin, server, false, "", "", "发件请求为空", true);
            return;
        }

        String title = req.title == null ? "" : req.title.trim();
        String content = req.content == null ? "" : req.content;
        String senderName = (req.sender == null || req.sender.isBlank())
                ? admin.getGameProfile().getName()
                : req.sender.trim();
        int days = Math.max(0, Math.min(3650, req.validDays));

        List<PassReward> rewards = new ArrayList<>();
        if (req.rewards != null) {
            for (PassReward r : req.rewards) {
                if (r == null) continue;
                PassReward clean = r.copy();
                String err = MailRewardGrantService.validateForMail(clean);
                if (err != null) {
                    sendAdminSnapshot(admin, server, false, "", "", "附件校验失败：" + err, true);
                    return;
                }
                rewards.add(clean);
            }
        }

        if (title.isEmpty()) {
            sendAdminSnapshot(admin, server, false, "", "", "请填写邮件标题后再发送", true);
            return;
        }
        if (content.isBlank() && rewards.isEmpty()) {
            sendAdminSnapshot(admin, server, false, "", "", "邮件正文与奖励附件不能同时为空", true);
            return;
        }

        // 解析目标收件人（支持单个/多个离线玩家、在线全服、全服含离线）
        Map<UUID, OfflineMailService.KnownPlayer> targets = new LinkedHashMap<>();
        List<String> unresolved = new ArrayList<>();
        String mode = req.mode == null ? "selected" : req.mode.trim().toLowerCase();

        if ("everyone_all".equals(mode)) {
            for (OfflineMailService.KnownPlayer kp : OfflineMailService.allKnownPlayers(server)) {
                targets.put(kp.uuid(), kp);
            }
        } else if ("online_all".equals(mode)) {
            if (server != null) {
                long now = System.currentTimeMillis();
                for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                    targets.put(p.getUUID(), new OfflineMailService.KnownPlayer(
                            p.getUUID(), p.getGameProfile().getName(), true, now));
                }
            }
        } else {
            Map<UUID, OfflineMailService.KnownPlayer> byId = new LinkedHashMap<>();
            Map<String, OfflineMailService.KnownPlayer> byName = new LinkedHashMap<>();
            for (var known : OfflineMailService.allKnownPlayers(server)) {
                byId.put(known.uuid(), known);
                byName.putIfAbsent(known.name().toLowerCase(java.util.Locale.ROOT), known);
            }
            if (req.targetUuids != null) {
                for (String rawId : req.targetUuids) {
                    if (rawId == null || rawId.isBlank()) continue;
                    OfflineMailService.KnownPlayer kp;
                    try {
                        kp = byId.get(UUID.fromString(rawId.trim()));
                    } catch (IllegalArgumentException invalidId) {
                        kp = null;
                    }
                    if (kp == null) kp = OfflineMailService.resolvePlayer(server, rawId.trim());
                    if (kp != null) {
                        targets.put(kp.uuid(), kp);
                    } else {
                        unresolved.add(rawId.trim());
                    }
                }
            }
            if (req.manualTargets != null) {
                for (String raw : req.manualTargets) {
                    if (raw == null || raw.isBlank()) continue;
                    for (String piece : raw.split("[,，\\s]+")) {
                        String one = piece.trim();
                        if (one.isEmpty()) continue;
                        OfflineMailService.KnownPlayer kp = byName.get(one.toLowerCase(java.util.Locale.ROOT));
                        if (kp == null) kp = OfflineMailService.resolvePlayer(server, one);
                        if (kp != null) {
                            targets.put(kp.uuid(), kp);
                        } else {
                            unresolved.add(one);
                        }
                    }
                }
            }
        }

        if (!unresolved.isEmpty()) {
            sendAdminSnapshot(admin, server, false, "", "",
                    "找不到以下玩家（未进过服或拼写错误）：" + String.join("、", unresolved), true);
            return;
        }
        if (targets.isEmpty()) {
            sendAdminSnapshot(admin, server, false, "", "", "请至少选择或输入 1 位收件玩家", true);
            return;
        }

        long now = System.currentTimeMillis();
        long expiresAt = days > 0 ? now + days * 24L * 60L * 60L * 1000L : 0L;
        Mail template = new Mail(UUID.randomUUID(), senderName, title, content,
                List.of(), rewards, List.of(), now, expiresAt);

        int onlineOk = 0;
        int offlineOk = 0;
        int failed = 0;
        String lastInspectedUuid = "";
        String lastInspectedName = "";

        for (OfflineMailService.KnownPlayer kp : targets.values()) {
            boolean isOnline = server != null && server.getPlayerList().getPlayer(kp.uuid()) != null;
            boolean ok = OfflineMailService.deliverAny(server, kp.uuid(), template.copyWithNewId());
            if (ok) {
                if (isOnline) onlineOk++;
                else offlineOk++;
                if (targets.size() == 1) {
                    lastInspectedUuid = kp.uuid().toString();
                    lastInspectedName = kp.name();
                }
            } else {
                failed++;
            }
        }

        StringBuilder fb = new StringBuilder();
        fb.append("已发送「").append(title).append("」：在线 ").append(onlineOk).append(" 人");
        if (offlineOk > 0) fb.append("，离线 ").append(offlineOk).append(" 人（上线自动到账）");
        if (failed > 0) fb.append("，失败 ").append(failed).append(" 人");
        if (!rewards.isEmpty()) fb.append("，含 ").append(rewards.size()).append(" 项奖励");

        sendAdminSnapshot(admin, server, false, lastInspectedUuid, lastInspectedName, fb.toString(), failed > 0);
    }

    private static void handleInspect(ServerPlayer admin, MinecraftServer server, String query) {
        OfflineMailService.KnownPlayer kp = OfflineMailService.resolvePlayer(server, query);
        if (kp == null) {
            sendAdminSnapshot(admin, server, false, "", "", "找不到玩家：" + query, true);
            return;
        }
        String label = kp.name() + (kp.online() ? " [在线]" : " [离线]");
        sendAdminSnapshot(admin, server, false, kp.uuid().toString(), kp.name(),
                "已加载玩家 " + label + " 的邮箱记录", false);
    }

    private static void handleDeleteMail(ServerPlayer admin, MinecraftServer server, String playerUuidStr, String mailIdStr) {
        try {
            UUID playerUuid = UUID.fromString(playerUuidStr.trim());
            UUID mailId = UUID.fromString(mailIdStr.trim());
            OfflineMailService.KnownPlayer kp = OfflineMailService.resolvePlayer(server, playerUuidStr);
            String name = kp == null ? playerUuidStr : kp.name();
            boolean ok = OfflineMailService.adminDeleteMail(server, playerUuid, mailId);
            sendAdminSnapshot(admin, server, false, playerUuid.toString(), name,
                    ok ? ("已删除 " + name + " 的 1 封邮件") : "未找到邮件或删除失败，请刷新后核对", !ok);
        } catch (Exception e) {
            sendAdminSnapshot(admin, server, false, "", "", "删除参数格式无效", true);
        }
    }

    private static void handleClearPlayer(ServerPlayer admin, MinecraftServer server, String playerUuidStr) {
        try {
            UUID playerUuid = UUID.fromString(playerUuidStr.trim());
            OfflineMailService.KnownPlayer kp = OfflineMailService.resolvePlayer(server, playerUuidStr);
            String name = kp == null ? playerUuidStr : kp.name();
            int removed = OfflineMailService.adminClearMailbox(server, playerUuid);
            sendAdminSnapshot(admin, server, false, playerUuid.toString(), name,
                    removed < 0 ? "清空失败，请刷新后核对" : "已清空玩家 " + name + " 共 " + removed + " 封邮件", removed < 0);
        } catch (Exception e) {
            sendAdminSnapshot(admin, server, false, "", "", "清空参数格式无效", true);
        }
    }

    private static void handleSaveTemplate(ServerPlayer admin, MinecraftServer server, String json) {
        try {
            MailTemplateStore.MailTemplate tpl = GSON.fromJson(json, MailTemplateStore.MailTemplate.class);
            if (tpl == null) {
                sendAdminSnapshot(admin, server, false, "", "", "模板数据为空", true);
                return;
            }
            tpl.normalized();
            MailTemplateStore.saveOrUpdate(tpl);
            sendAdminSnapshot(admin, server, false, "", "", "已保存邮件模板「" + tpl.name + "」", false);
        } catch (Exception e) {
            sendAdminSnapshot(admin, server, false, "", "", "模板保存失败：" + e.getMessage(), true);
        }
    }

    private static void sendAdminSnapshot(ServerPlayer admin, MinecraftServer server, boolean openScreen,
                                          String inspectedUuid, String inspectedName,
                                          String feedback, boolean error) {
        JsonArray playersArr = new JsonArray();
        for (OfflineMailService.KnownPlayer kp : OfflineMailService.allKnownPlayers(server)) {
            JsonObject o = new JsonObject();
            o.addProperty("uuid", kp.uuid().toString());
            o.addProperty("name", kp.name());
            o.addProperty("online", kp.online());
            o.addProperty("lastSeenMs", kp.lastSeenMs());
            playersArr.add(o);
        }

        String catalogJson = BattlePassConfigManager.buildAssetCatalogJson(server);
        String templatesJson = GSON.toJson(MailTemplateStore.loadAll());

        JsonArray inspectedArr = new JsonArray();
        String finalName = inspectedName == null ? "" : inspectedName;
        if (inspectedUuid != null && !inspectedUuid.isBlank()) {
            try {
                UUID uid = UUID.fromString(inspectedUuid);
                if (finalName.isBlank()) {
                    OfflineMailService.KnownPlayer kp = OfflineMailService.resolvePlayer(server, inspectedUuid);
                    if (kp != null) finalName = kp.name();
                }
                for (Mail m : OfflineMailService.peek(server, uid)) {
                    inspectedArr.add(JsonParser.parseString(m.toJson()));
                }
            } catch (IllegalArgumentException ignored) {
            }
        }

        ServerPlayNetworking.send(admin, new MailAdminDataS2CPayload(
                openScreen,
                GSON.toJson(playersArr),
                catalogJson,
                templatesJson,
                inspectedUuid == null ? "" : inspectedUuid,
                finalName,
                GSON.toJson(inspectedArr),
                feedback == null ? "" : feedback,
                error
        ));
    }
}
