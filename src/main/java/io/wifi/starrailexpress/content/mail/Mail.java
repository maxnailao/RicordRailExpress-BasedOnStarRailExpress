package io.wifi.starrailexpress.content.mail;

import com.google.gson.*;
import com.google.gson.reflect.TypeToken;
import io.wifi.starrailexpress.battlepass.PassReward;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 邮件数据模型。
 * <p>
 * 每封邮件拥有唯一 id、标题、正文、结构化奖励列表（{@link PassReward}，支持全品类虚拟资产与离线完整持久化）、
 * 可选的实体背包附件列表（ItemStack）、领取时执行的服务端兼容指令、已读/已领取标记以及发送与过期时间戳。
 */
public class Mail {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final Type REWARD_LIST_TYPE = new TypeToken<List<PassReward>>() {
    }.getType();

    /** 邮件唯一 ID */
    public final UUID id;
    /** 发送者名称（显示用） */
    public String sender;
    /** 邮件标题 */
    public String title;
    /** 邮件正文 */
    public String content;
    /** 实体背包物品附件列表 */
    public List<ItemStack> attachments;
    /** 结构化虚拟/资产奖励列表（与通行证 12 类资产完全统一，支持客户端图标展示与离线持久化） */
    public List<PassReward> rewards;
    /** 领取时在服务端执行的兼容指令列表（{player} 占位符会替换为玩家名） */
    public List<String> claimCommands;
    /** 是否已领取附件 */
    public boolean claimed;
    /** 是否已读 */
    public boolean read;
    /** 发送时间戳 (epoch millis) */
    public long sentAt;
    /** 过期时间戳 (epoch millis)，0 表示永不过期 */
    public long expiresAt;

    public Mail(UUID id, String sender, String title, String content,
                List<ItemStack> attachments, List<String> claimCommands,
                long sentAt, long expiresAt) {
        this(id, sender, title, content, attachments, null, claimCommands, sentAt, expiresAt);
    }

    public Mail(UUID id, String sender, String title, String content,
                List<ItemStack> attachments, List<PassReward> rewards,
                List<String> claimCommands, long sentAt, long expiresAt) {
        this.id = id;
        this.sender = sender == null ? "系统" : sender;
        this.title = title == null ? "" : title;
        this.content = content == null ? "" : content;
        this.attachments = attachments != null ? new ArrayList<>(attachments) : new ArrayList<>();
        this.rewards = new ArrayList<>();
        if (rewards != null) {
            for (PassReward r : rewards) {
                if (r != null) {
                    this.rewards.add(r.copy());
                }
            }
        }
        this.claimCommands = claimCommands != null ? new ArrayList<>(claimCommands) : new ArrayList<>();
        this.claimed = false;
        this.read = false;
        this.sentAt = sentAt;
        this.expiresAt = expiresAt;
    }

    /** 克隆一封带新 UUID 的副本，用于群发给多名玩家时各自独立存储。 */
    public Mail copyWithNewId() {
        List<ItemStack> stackCopies = new ArrayList<>(attachments.size());
        for (ItemStack s : attachments) {
            stackCopies.add(s.copy());
        }
        return new Mail(UUID.randomUUID(), sender, title, content,
                stackCopies, rewards, claimCommands, sentAt, expiresAt);
    }

    /** 邮件是否有任何可领取奖励（物品附件 / 结构化奖励 / 兼容指令） */
    public boolean hasRewards() {
        return !attachments.isEmpty() || !rewards.isEmpty() || !claimCommands.isEmpty();
    }

    /** 邮件是否可以被删除（已领取或无附件） */
    public boolean canDelete() {
        return claimed || !hasRewards();
    }

    /** 邮件是否已过期 */
    public boolean isExpired() {
        return expiresAt > 0 && System.currentTimeMillis() > expiresAt;
    }

    // =========================================================================
    // NBT 序列化（用于 CCA sync & 本地存档）
    // =========================================================================

    public CompoundTag toNbt(HolderLookup.Provider provider) {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Id", id);
        tag.putString("Sender", sender);
        tag.putString("Title", title);
        tag.putString("Content", content);
        tag.putBoolean("Claimed", claimed);
        tag.putBoolean("Read", read);
        tag.putLong("SentAt", sentAt);
        tag.putLong("ExpiresAt", expiresAt);

        ListTag itemsTag = new ListTag();
        for (ItemStack stack : attachments) {
            itemsTag.add(stack.saveOptional(provider));
        }
        tag.put("Attachments", itemsTag);

        if (!rewards.isEmpty()) {
            tag.putString("RewardsJson", GSON.toJson(rewards));
        }

        ListTag cmdsTag = new ListTag();
        for (String cmd : claimCommands) {
            CompoundTag cmdTag = new CompoundTag();
            cmdTag.putString("Cmd", cmd);
            cmdsTag.add(cmdTag);
        }
        tag.put("Commands", cmdsTag);
        return tag;
    }

    public static Mail fromNbt(CompoundTag tag, HolderLookup.Provider provider) {
        UUID id = tag.getUUID("Id");
        String sender = tag.getString("Sender");
        String title = tag.getString("Title");
        String content = tag.getString("Content");
        long sentAt = tag.getLong("SentAt");
        long expiresAt = tag.getLong("ExpiresAt");

        List<ItemStack> attachments = new ArrayList<>();
        ListTag itemsTag = tag.getList("Attachments", Tag.TAG_COMPOUND);
        for (int i = 0; i < itemsTag.size(); i++) {
            ItemStack stack = ItemStack.parseOptional(provider, itemsTag.getCompound(i));
            if (!stack.isEmpty()) {
                attachments.add(stack);
            }
        }

        List<PassReward> rewards = parseRewardsJson(tag.getString("RewardsJson"));

        List<String> commands = new ArrayList<>();
        ListTag cmdsTag = tag.getList("Commands", Tag.TAG_COMPOUND);
        for (int i = 0; i < cmdsTag.size(); i++) {
            commands.add(cmdsTag.getCompound(i).getString("Cmd"));
        }

        Mail mail = new Mail(id, sender, title, content, attachments, rewards, commands, sentAt, expiresAt);
        mail.claimed = tag.getBoolean("Claimed");
        mail.read = tag.getBoolean("Read");
        return mail;
    }

    // =========================================================================
    // JSON 序列化（用于 MySQL 存储 & 本地离线待收队列）
    // =========================================================================

    public String toJson() {
        JsonObject obj = new JsonObject();
        obj.addProperty("id", id.toString());
        obj.addProperty("sender", sender);
        obj.addProperty("title", title);
        obj.addProperty("content", content);
        obj.addProperty("claimed", claimed);
        obj.addProperty("read", read);
        obj.addProperty("sentAt", sentAt);
        obj.addProperty("expiresAt", expiresAt);

        if (!rewards.isEmpty()) {
            obj.add("rewards", GSON.toJsonTree(rewards));
        }

        JsonArray cmds = new JsonArray();
        for (String cmd : claimCommands) {
            cmds.add(cmd);
        }
        obj.add("commands", cmds);
        return GSON.toJson(obj);
    }

    /**
     * 从 JSON 反序列化邮件（含结构化 {@link #rewards} 与 {@link #claimCommands}；
     * 实体背包 ItemStack 需在有 RegistryAccess 的上下文通过 NBT 还原）。
     */
    public static Mail fromJsonMeta(String json) {
        JsonObject obj = JsonParser.parseString(json).getAsJsonObject();
        UUID id = UUID.fromString(obj.get("id").getAsString());
        String sender = obj.has("sender") ? obj.get("sender").getAsString() : "System";
        String title = obj.has("title") ? obj.get("title").getAsString() : "";
        String content = obj.has("content") ? obj.get("content").getAsString() : "";
        long sentAt = obj.has("sentAt") ? obj.get("sentAt").getAsLong() : 0;
        long expiresAt = obj.has("expiresAt") ? obj.get("expiresAt").getAsLong() : 0;

        List<PassReward> rewards = new ArrayList<>();
        if (obj.has("rewards") && obj.get("rewards").isJsonArray()) {
            try {
                List<PassReward> parsed = GSON.fromJson(obj.get("rewards"), REWARD_LIST_TYPE);
                if (parsed != null) {
                    for (PassReward r : parsed) {
                        if (r != null) rewards.add(r.normalized());
                    }
                }
            } catch (Exception ignored) {
            }
        }

        List<String> commands = new ArrayList<>();
        if (obj.has("commands") && obj.get("commands").isJsonArray()) {
            for (JsonElement e : obj.getAsJsonArray("commands")) {
                commands.add(e.getAsString());
            }
        }

        Mail mail = new Mail(id, sender, title, content, new ArrayList<>(), rewards, commands, sentAt, expiresAt);
        mail.claimed = obj.has("claimed") && obj.get("claimed").getAsBoolean();
        mail.read = obj.has("read") && obj.get("read").getAsBoolean();
        return mail;
    }

    private static List<PassReward> parseRewardsJson(String raw) {
        List<PassReward> out = new ArrayList<>();
        if (raw == null || raw.isBlank()) return out;
        try {
            List<PassReward> parsed = GSON.fromJson(raw, REWARD_LIST_TYPE);
            if (parsed != null) {
                for (PassReward r : parsed) {
                    if (r != null) out.add(r.normalized());
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }
}
