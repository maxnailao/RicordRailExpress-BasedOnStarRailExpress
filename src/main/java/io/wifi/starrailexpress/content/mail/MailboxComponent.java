package io.wifi.starrailexpress.content.mail;

import com.google.gson.*;
import io.wifi.starrailexpress.SRE;
import net.exmo.sre.sync.MysqlPlayerDataStore;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

/**
 * 邮箱组件 – 挂载到每个玩家身上。
 * <p>
 * 功能：
 * <ul>
 *     <li>存储玩家的邮件列表</li>
 *     <li>自动同步到客户端（CCA AutoSync）</li>
 *     <li>定时同步到 MySQL 数据库</li>
 *     <li>支持领取附件 + 执行指令、标记已读、删除已读</li>
 *     <li>网络优化：脏标记 + 20 tick 批量同步</li>
 * </ul>
 */
public class MailboxComponent implements AutoSyncedComponent, ServerTickingComponent {

    private static final Logger LOGGER = LoggerFactory.getLogger(MailboxComponent.class);
    private static final Gson GSON = new GsonBuilder().create();

    public static final ComponentKey<MailboxComponent> KEY =
            ComponentRegistry.getOrCreate(SRE.id("mailbox"), MailboxComponent.class);

    /** MySQL data_key */
    private static final String DB_KEY = "mailbox";
    /** 最大邮件数量 */
    private static final int MAX_MAILS = 100;
    /** 同步间隔（ticks） */
    private static final int SYNC_INTERVAL = 20;

    private final Player player;
    private final List<Mail> mails = new ArrayList<>();

    // -- dirty tracking --
    private boolean dirty = false;
    private int tickCounter = 0;
    private boolean dbLoaded = false;
    private boolean databaseLoadPending = false;

    public MailboxComponent(Player player) {
        this.player = player;
    }

    public Player getPlayer() {
        return this.player;
    }

    // =========================================================================
    // 公开 API
    // =========================================================================

    /** 获取邮件列表（只读视图） */
    public List<Mail> getMails() {
        return java.util.Collections.unmodifiableList(mails);
    }

    /** 未读邮件数量 */
    public int getUnreadCount() {
        int count = 0;
        for (Mail m : mails) {
            if (!m.read && !m.isExpired()) count++;
        }
        return count;
    }

    /** 可领取邮件数量 */
    public int getClaimableCount() {
        int count = 0;
        for (Mail m : mails) {
            if (m.hasRewards() && !m.claimed && !m.isExpired()) count++;
        }
        return count;
    }

    /** 发送一封新邮件给这个玩家（服务端调用） */
    public boolean sendMail(Mail mail) {
        if (mails.size() >= MAX_MAILS) {
            // 移除最早的已领取或过期邮件
            pruneOldest();
        }
        if (mails.size() >= MAX_MAILS) {
            return false;
        }
        mails.add(mail);
        markDirty();
        return true;
    }

    /** 标记邮件为已读 */
    public void markRead(UUID mailId) {
        for (Mail m : mails) {
            if (m.id.equals(mailId) && !m.read) {
                m.read = true;
                markDirty();
                return;
            }
        }
    }

    /** 领取邮件附件、结构化奖励并执行兼容指令 */
    public boolean claimMail(UUID mailId) {
        return claimMail(mailId, true);
    }

    private boolean claimMail(UUID mailId, boolean syncNow) {
        if (!(player instanceof ServerPlayer serverPlayer)) return false;
        for (Mail m : mails) {
            if (m.id.equals(mailId) && !m.claimed && m.hasRewards() && !m.isExpired()) {
                // 先预检结构化奖励（如职业卡仓容上限），满仓时绝不吞卡或标记已领取
                if (!m.rewards.isEmpty()) {
                    var check = MailRewardGrantService.canGrantAll(serverPlayer, m.rewards);
                    if (!check.ok()) {
                        serverPlayer.displayClientMessage(Component.literal("[列车邮箱] " + check.reason())
                                .withStyle(ChatFormatting.RED), false);
                        return false;
                    }
                }
                // 1. 发放实体物品附件
                for (ItemStack stack : m.attachments) {
                    ItemStack copy = stack.copy();
                    if (!serverPlayer.getInventory().add(copy)) {
                        // 背包满了，丢到地上
                        serverPlayer.drop(copy, false);
                    }
                }
                // 2. 发放结构化奖励
                List<String> grantedLabels = List.of();
                if (!m.rewards.isEmpty()) {
                    grantedLabels = MailRewardGrantService.grantAll(serverPlayer, m.rewards, "mail:" + m.id);
                }
                // 3. 执行历史兼容指令（如通行证跨季补发 _claimmail）
                if (!m.claimCommands.isEmpty()) {
                    executeClaimCommands(serverPlayer, m.claimCommands);
                }
                m.claimed = true;
                m.read = true;
                markDirty();
                if (syncNow) sync();
                if (!grantedLabels.isEmpty()) {
                    serverPlayer.displayClientMessage(Component.literal(
                                    "[列车邮箱] 已领取「" + m.title + "」：" + String.join("、", grantedLabels))
                            .withStyle(ChatFormatting.GOLD), false);
                }
                return true;
            }
        }
        return false;
    }

    /** 一键领取所有可领取邮件 */
    public int claimAll() {
        if (!(player instanceof ServerPlayer)) return 0;
        int count = 0;
        for (Mail m : new ArrayList<>(mails)) {
            if (!m.claimed && m.hasRewards() && !m.isExpired()) {
                if (claimMail(m.id, false)) {
                    count++;
                }
            }
        }
        if (count > 0) {
            sync();
        }
        return count;
    }

    /** 删除一封邮件（必须已领取或无附件） */
    public boolean deleteMail(UUID mailId) {
        Iterator<Mail> it = mails.iterator();
        while (it.hasNext()) {
            Mail m = it.next();
            if (m.id.equals(mailId) && m.canDelete()) {
                it.remove();
                markDirty();
                sync();
                return true;
            }
        }
        return false;
    }

    /** 管理员强制删除指定邮件（忽略是否已领取） */
    public boolean forceDeleteMail(UUID mailId) {
        Iterator<Mail> it = mails.iterator();
        while (it.hasNext()) {
            Mail m = it.next();
            if (m.id.equals(mailId)) {
                it.remove();
                markDirty();
                return true;
            }
        }
        return false;
    }

    /** 删除所有已领取/已读邮件 */
    public int deleteAllClaimed() {
        int count = 0;
        Iterator<Mail> it = mails.iterator();
        while (it.hasNext()) {
            Mail m = it.next();
            if (m.canDelete() && m.read) {
                it.remove();
                count++;
            }
        }
        if (count > 0) {
            markDirty();
            sync();
        }
        return count;
    }

    /** 清空所有邮件（管理员操作） */
    public void clearAllMails() {
        if (!mails.isEmpty()) {
            mails.clear();
            markDirty();
        }
    }

    // =========================================================================
    // 内部方法
    // =========================================================================

    private void markDirty() {
        dirty = true;
    }

    private void pruneOldest() {
        // 先移除已过期的
        mails.removeIf(Mail::isExpired);
        // 如果还超了，移除最早的已领取邮件
        if (mails.size() >= MAX_MAILS) {
            mails.removeIf(m -> m.claimed);
        }
    }

    private void executeClaimCommands(ServerPlayer serverPlayer, List<String> commands) {
        MinecraftServer server = serverPlayer.getServer();
        if (server == null) return;
        String playerName = serverPlayer.getName().getString();
        for (String cmd : commands) {
            String one = cmd.replace("{player}", playerName).trim();
            if (one.isEmpty()) continue;
            // 每条指令独立执行（不要把多条用 ';' 拼在一起：performPrefixedCommand 不认链式指令）。
            // 成败判定：指令成功时会 sendSuccess→回调 success=true；失败时 sendFailure→success=false；
            // 而像 /tmm:money 在 officialVerify 未通过时直接 return 0、什么都不发，回调根本不会触发。
            // 三种情况都要能区分出来——旧实现 withSuppressedOutput() 且忽略返回值，
            // 玩家会静默什么都拿不到，所以这里显式记日志 + 告知玩家。
            final boolean[] ok = { false };
            CommandSourceStack source = server.createCommandSourceStack()
                    .withSuppressedOutput()
                    .withPermission(4)
                    .withCallback((success, result) -> {
                        if (success) {
                            ok[0] = true;
                        }
                    });
            try {
                server.getCommands().performPrefixedCommand(source, one);
                if (!ok[0]) {
                    reportClaimFailure(serverPlayer, playerName, one);
                }
            } catch (Exception e) {
                reportClaimFailure(serverPlayer, playerName, one);
                LOGGER.warn("Failed to execute mail claim command '{}' for player {}",
                        one, playerName, e);
            }
        }
    }

    /** 领取指令没生效时：写日志 + 私聊提示玩家（不给管理员看，因为发件人可能早已离线） */
    private void reportClaimFailure(ServerPlayer serverPlayer, String playerName, String command) {
        LOGGER.warn("Mail claim command '{}' for player {} did not succeed (返回 0 或无输出)。"
                + "常见原因：/tmm:money 需要 Harpymodloader.officialVerify 通过，"
                + "或 giveCS2box 的 id 不存在。", command, playerName);
        serverPlayer.displayClientMessage(Component
                .translatable("message.sre.mail.claim_command_failed", command)
                .withStyle(ChatFormatting.RED), false);
    }

    // =========================================================================
    // CCA sync
    // =========================================================================

    public void sync() {
        KEY.sync(this.player);
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer player) {
        return this.player == player;
    }

    @Override
    public void writeSyncPacket(RegistryFriendlyByteBuf buf, ServerPlayer recipient) {
        CompoundTag tag = new CompoundTag();
        writeToSyncNbt(tag, buf.registryAccess());
        buf.writeNbt(tag);
    }

    @Override
    public void applySyncPacket(RegistryFriendlyByteBuf buf) {
        CompoundTag tag = buf.readNbt();
        if (tag != null) {
            readFromSyncNbt(tag, buf.registryAccess());
        }
    }

    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag list = new ListTag();
        for (Mail m : mails) {
            if (!m.isExpired()) {
                list.add(m.toNbt(provider));
            }
        }
        tag.put("Mails", list);
    }

    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider provider) {
        mails.clear();
        ListTag list = tag.getList("Mails", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            mails.add(Mail.fromNbt(list.getCompound(i), provider));
        }
    }

    // =========================================================================
    // NBT 持久化（级别存储）
    // =========================================================================

    public void readFromNbt(CompoundTag tag, HolderLookup.Provider provider) {
        mails.clear();
        if (tag.contains("Mails", Tag.TAG_LIST)) {
            ListTag list = tag.getList("Mails", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                Mail m = Mail.fromNbt(list.getCompound(i), provider);
                if (!m.isExpired()) {
                    mails.add(m);
                }
            }
        }
    }

    public void writeToNbt(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag list = new ListTag();
        for (Mail m : mails) {
            if (!m.isExpired()) {
                list.add(m.toNbt(provider));
            }
        }
        tag.put("Mails", list);
    }

    // =========================================================================
    // Server Tick – 脏数据批量同步
    // =========================================================================

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer)) return;

        // 首次加载尝试从 MySQL 读取
        if (!dbLoaded) {
            dbLoaded = true;
            loadFromDatabase();
        }

        if (dirty && ++tickCounter >= SYNC_INTERVAL) {
            tickCounter = 0;
            sync();
            if (MysqlPlayerDataStore.isAvailable()) saveToDatabase();
            else dirty = false;
        }
    }

    // =========================================================================
    // MySQL 同步
    // =========================================================================

    private void loadFromDatabase() {
        if (!MysqlPlayerDataStore.isAvailable()) return;
        this.databaseLoadPending = true;
        MysqlPlayerDataStore.loadBatchAsync(player.getUUID(), List.of(DB_KEY))
                .thenAccept(records -> {
                    MysqlPlayerDataStore.SyncRecord record = records.get(DB_KEY);
                    if (player instanceof ServerPlayer sp && sp.getServer() != null) {
                        sp.getServer().execute(() -> {
                            this.databaseLoadPending = false;
                            if (record != null && record.payload() != null && !record.payload().isEmpty()) {
                                try {
                                    List<Mail> loaded = deserializeFromJson(record.payload());
                                    mergeFromDatabase(loaded);
                                    sync();
                                } catch (Exception e) {
                                    LOGGER.warn("Failed to load mailbox from DB for player {}",
                                            player.getName().getString(), e);
                                }
                            }
                        });
                    }
                })
                .exceptionally(throwable -> {
                    this.databaseLoadPending = false;
                    LOGGER.warn("Failed to load mailbox from DB for player {}",
                            player.getName().getString(), throwable);
                    return null;
                });
    }

    private void mergeFromDatabase(List<Mail> loaded) {
        boolean changed = false;
        for (Mail dbMail : loaded) {
            if (dbMail.isExpired()) continue;
            boolean exists = false;
            for (Mail local : mails) {
                if (local.id.equals(dbMail.id)) {
                    exists = true;
                    // DB 中更新的状态覆盖本地
                    if (dbMail.claimed && !local.claimed) {
                        local.claimed = true;
                        changed = true;
                    }
                    if (dbMail.read && !local.read) {
                        local.read = true;
                        changed = true;
                    }
                    break;
                }
            }
            if (!exists && mails.size() < MAX_MAILS) {
                mails.add(dbMail);
                changed = true;
            }
        }
        if (changed) markDirty();
    }

    private boolean saveToDatabase() {
        if (!MysqlPlayerDataStore.isAvailable() || this.databaseLoadPending) return false;
        String json = serializeToJson();
        long now = System.currentTimeMillis();
        dirty = false;
        MysqlPlayerDataStore.saveBatchAsync(player.getUUID(), Map.of(DB_KEY, json), now)
                .whenComplete((success, throwable) -> {
                    if (throwable != null) {
                        dirty = true;
                        LOGGER.warn("Failed to save mailbox to DB for player {}",
                                player.getName().getString(), throwable);
                        return;
                    }
                    if (!Boolean.TRUE.equals(success)) {
                        dirty = true;
                        LOGGER.warn("Mailbox DB save for player {} was rejected by remote revision; reloading first.",
                                player.getName().getString());
                        loadFromDatabase();
                    }
                });
        return true;
    }

    public boolean flushDatabaseSyncBlocking() {
        if (!MysqlPlayerDataStore.isAvailable() || this.databaseLoadPending) return false;
        boolean success = MysqlPlayerDataStore.saveBatchBlocking(
                player.getUUID(),
                Map.of(DB_KEY, serializeToJson()),
                System.currentTimeMillis(),
                4000L);
        if (success) {
            dirty = false;
            tickCounter = 0;
        } else {
            dirty = true;
            loadFromDatabase();
        }
        return success;
    }

    private String serializeToJson() {
        JsonArray arr = new JsonArray();
        for (Mail m : mails) {
            if (!m.isExpired()) {
                arr.add(JsonParser.parseString(m.toJson()));
            }
        }
        return GSON.toJson(arr);
    }

    private List<Mail> deserializeFromJson(String json) {
        List<Mail> result = new ArrayList<>();
        JsonArray arr = JsonParser.parseString(json).getAsJsonArray();
        for (JsonElement e : arr) {
            try {
                result.add(Mail.fromJsonMeta(e.toString()));
            } catch (Exception ex) {
                LOGGER.warn("Failed to parse mail from JSON", ex);
            }
        }
        return result;
    }
}
