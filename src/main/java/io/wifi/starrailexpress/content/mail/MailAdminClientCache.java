package io.wifi.starrailexpress.content.mail;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import io.wifi.starrailexpress.battlepass.client.BattlePassClientCache;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

/**
 * 邮件管理后台客户端缓存与发包封装。
 */
@Environment(EnvType.CLIENT)
public final class MailAdminClientCache {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final Type TEMPLATE_LIST_TYPE = new TypeToken<List<MailTemplateStore.MailTemplate>>() {
    }.getType();

    private static volatile AdminSnapshot lastSnapshot = null;

    public record PlayerEntry(String uuid, String name, boolean online, long lastSeenMs) {
    }

    public record AdminSnapshot(
            List<PlayerEntry> players,
            BattlePassClientCache.AssetCatalog catalog,
            List<MailTemplateStore.MailTemplate> templates,
            String inspectedUuid,
            String inspectedName,
            List<Mail> inspectedMails,
            String feedbackMessage,
            boolean feedbackError,
            long receivedAtMs
    ) {
        public static AdminSnapshot empty() {
            return new AdminSnapshot(
                    List.of(),
                    BattlePassClientCache.AssetCatalog.empty(),
                    List.of(),
                    "", "", List.of(),
                    "", false, 0L);
        }
    }

    private MailAdminClientCache() {
    }

    public static void clear() {
        lastSnapshot = null;
    }

    public static AdminSnapshot lastSnapshot() {
        return lastSnapshot;
    }

    public static AdminSnapshot update(MailAdminDataS2CPayload payload) {
        List<PlayerEntry> players = new ArrayList<>();
        try {
            JsonElement el = JsonParser.parseString(payload.playersJson());
            if (el.isJsonArray()) {
                for (JsonElement item : el.getAsJsonArray()) {
                    if (!item.isJsonObject()) continue;
                    JsonObject o = item.getAsJsonObject();
                    String uuid = o.has("uuid") ? o.get("uuid").getAsString() : "";
                    String name = o.has("name") ? o.get("name").getAsString() : "";
                    boolean online = o.has("online") && o.get("online").getAsBoolean();
                    long seen = o.has("lastSeenMs") ? o.get("lastSeenMs").getAsLong() : 0L;
                    if (!uuid.isBlank() && !name.isBlank()) {
                        players.add(new PlayerEntry(uuid, name, online, seen));
                    }
                }
            }
        } catch (Exception ignored) {
        }

        BattlePassClientCache.AssetCatalog catalog = BattlePassClientCache.parseCatalog(payload.catalogJson());

        List<MailTemplateStore.MailTemplate> templates = new ArrayList<>();
        try {
            List<MailTemplateStore.MailTemplate> parsed = GSON.fromJson(payload.templatesJson(), TEMPLATE_LIST_TYPE);
            if (parsed != null) {
                for (MailTemplateStore.MailTemplate t : parsed) {
                    if (t != null) templates.add(t.normalized());
                }
            }
        } catch (Exception ignored) {
        }

        List<Mail> inspectedMails = new ArrayList<>();
        try {
            JsonElement el = JsonParser.parseString(payload.inspectedMailsJson());
            if (el.isJsonArray()) {
                JsonArray arr = el.getAsJsonArray();
                for (JsonElement m : arr) {
                    try {
                        inspectedMails.add(Mail.fromJsonMeta(GSON.toJson(m)));
                    } catch (Exception ignored) {
                    }
                }
            }
        } catch (Exception ignored) {
        }

        AdminSnapshot snap = new AdminSnapshot(
                players,
                catalog,
                templates,
                payload.inspectedUuid() == null ? "" : payload.inspectedUuid(),
                payload.inspectedName() == null ? "" : payload.inspectedName(),
                inspectedMails,
                payload.feedbackMessage() == null ? "" : payload.feedbackMessage(),
                payload.feedbackError(),
                System.currentTimeMillis()
        );
        lastSnapshot = snap;
        return snap;
    }

    public static void requestOpen() {
        sendAction(MailAdminActionC2SPayload.ACT_OPEN, "", "", "");
    }

    public static void requestRefresh(String inspectedUuid, String inspectedName) {
        sendAction(MailAdminActionC2SPayload.ACT_REFRESH, inspectedUuid, inspectedName, "");
    }

    public static void sendMail(MailAdminServerNetwork.SendMailRequest req) {
        sendAction(MailAdminActionC2SPayload.ACT_SEND, "", "", GSON.toJson(req));
    }

    public static void inspectPlayer(String queryOrUuid) {
        sendAction(MailAdminActionC2SPayload.ACT_INSPECT_PLAYER, queryOrUuid, "", "");
    }

    public static void deleteMail(String playerUuid, String mailId) {
        sendAction(MailAdminActionC2SPayload.ACT_DELETE_MAIL, playerUuid, mailId, "");
    }

    public static void clearPlayer(String playerUuid) {
        sendAction(MailAdminActionC2SPayload.ACT_CLEAR_PLAYER, playerUuid, "", "");
    }

    public static void saveTemplate(MailTemplateStore.MailTemplate tpl) {
        sendAction(MailAdminActionC2SPayload.ACT_SAVE_TEMPLATE, "", "", GSON.toJson(tpl));
    }

    public static void deleteTemplate(String templateId) {
        sendAction(MailAdminActionC2SPayload.ACT_DELETE_TEMPLATE, templateId, "", "");
    }

    private static void sendAction(String act, String arg1, String arg2, String json) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() == null) return;
        ClientPlayNetworking.send(new MailAdminActionC2SPayload(act, arg1, arg2, json));
    }
}
