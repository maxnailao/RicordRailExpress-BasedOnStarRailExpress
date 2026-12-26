package io.wifi.starrailexpress.content.mail;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.battlepass.PassReward;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 管理员邮件常用模板库（持久化于 {@code config/sre_mail/templates.json}）。
 * 首次读取时自动生成常用默认模板，支持管理员在游戏内可视化发件台一键套用、保存或删除。
 */
public final class MailTemplateStore {
    private static final Gson PRETTY_GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Type LIST_TYPE = new TypeToken<List<MailTemplate>>() {
    }.getType();
    private static final Path FILE = Paths.get("config", "sre_mail", "templates.json");

    public static final class MailTemplate {
        public String id = "";
        public String name = "";
        public String sender = "列车邮政局";
        public String title = "";
        public String content = "";
        public int validDays = 0;
        public List<PassReward> rewards = new ArrayList<>();

        public MailTemplate() {
        }

        public MailTemplate normalized() {
            if (id == null || id.isBlank()) id = "tpl_" + UUID.randomUUID().toString().substring(0, 8);
            if (name == null || name.isBlank()) name = title == null || title.isBlank() ? "未命名模板" : title;
            if (sender == null || sender.isBlank()) sender = "列车邮政局";
            if (title == null) title = "";
            if (content == null) content = "";
            if (validDays < 0) validDays = 0;
            if (rewards == null) rewards = new ArrayList<>();
            List<PassReward> clean = new ArrayList<>();
            for (PassReward r : rewards) {
                if (r != null) clean.add(r.copy());
            }
            rewards = clean;
            return this;
        }
    }

    private MailTemplateStore() {
    }

    public static synchronized List<MailTemplate> loadAll() {
        if (!Files.isRegularFile(FILE)) {
            List<MailTemplate> defaults = createDefaults();
            saveAll(defaults);
            return defaults;
        }
        try {
            String raw = Files.readString(FILE, StandardCharsets.UTF_8);
            List<MailTemplate> parsed = PRETTY_GSON.fromJson(raw, LIST_TYPE);
            if (parsed == null || parsed.isEmpty()) {
                List<MailTemplate> defaults = createDefaults();
                saveAll(defaults);
                return defaults;
            }
            List<MailTemplate> out = new ArrayList<>();
            for (MailTemplate t : parsed) {
                if (t != null) out.add(t.normalized());
            }
            return out;
        } catch (Exception e) {
            SRE.LOGGER.warn("[Mail] Failed to load mail templates from {}", FILE, e);
            return createDefaults();
        }
    }

    public static synchronized List<MailTemplate> saveOrUpdate(MailTemplate tpl) {
        List<MailTemplate> list = loadAll();
        if (tpl == null) return list;
        tpl.normalized();
        boolean replaced = false;
        for (int i = 0; i < list.size(); i++) {
            if (tpl.id.equals(list.get(i).id)) {
                list.set(i, tpl);
                replaced = true;
                break;
            }
        }
        if (!replaced) {
            list.add(tpl);
        }
        saveAll(list);
        return list;
    }

    public static synchronized List<MailTemplate> delete(String id) {
        List<MailTemplate> list = loadAll();
        if (id != null && !id.isBlank()) {
            list.removeIf(t -> id.equals(t.id));
            saveAll(list);
        }
        return list;
    }

    private static List<MailTemplate> createDefaults() {
        List<MailTemplate> out = new ArrayList<>();

        MailTemplate comp = new MailTemplate();
        comp.id = "default_maintenance";
        comp.name = "维护补偿";
        comp.sender = "列车调度中心";
        comp.title = "【系统补偿】列车临时维护致歉礼";
        comp.content = "各位乘客好：\n\n因列车临时维护给大家带来不便，特奉上维护补偿，请点击下方领取查收！";
        comp.validDays = 14;
        comp.rewards.add(PassReward.coin(300));
        comp.rewards.add(PassReward.voucher(30));
        out.add(comp);

        MailTemplate cards = new MailTemplate();
        cards.id = "default_role_cards";
        cards.name = "职业卡补发";
        cards.sender = "列车票务处";
        cards.title = "【职业卡补发】您的车票凭证已送达";
        cards.content = "乘客您好：\n\n为您补发职业体验卡，请确认职业卡仓库留有空位后领取。";
        cards.validDays = 30;
        cards.rewards.add(PassReward.selfSelectCard(1));
        cards.rewards.add(PassReward.factionCard(FactionCardType.KILLER, 1));
        out.add(cards);

        MailTemplate event = new MailTemplate();
        event.id = "default_event_prize";
        event.name = "活动奖励";
        event.sender = "列车活动组";
        event.title = "【活动嘉奖】恭喜获得本期活动奖励";
        event.content = "恭喜您在本期活动中表现出色！奖励已随信附上，祝您旅途愉快。";
        event.validDays = 0;
        event.rewards.add(PassReward.voucher(100));
        event.rewards.add(PassReward.draw(2));
        out.add(event);

        return out;
    }

    private static void saveAll(List<MailTemplate> list) {
        try {
            Files.createDirectories(FILE.getParent());
            Path tmp = FILE.resolveSibling(FILE.getFileName() + ".tmp");
            Files.writeString(tmp, PRETTY_GSON.toJson(list), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException fallback) {
                Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            SRE.LOGGER.warn("[Mail] Failed to save mail templates to {}", FILE, e);
        }
    }
}
