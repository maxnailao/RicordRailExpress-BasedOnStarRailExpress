package org.agmas.noellesroles.role_data.innocence;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 雕刻家（Sculptor）职业数据。
 *
 * <p>
 * 玩法：持续盯着一名存活玩家看 {@link #RECORD_SECONDS} 秒，即可记录他的长相。
 * 记录完成后，雕刻家可以用雕刻工具对着地上的石料右键，从已记录的长相里挑一个，
 * 把石料雕成那个玩家的雕像假人。
 * </p>
 *
 * <p>
 * 这里只维护「已记录的长相」和「当前正在凝视谁」两种状态；石料、雕像实体都由
 * {@code SculptorRole} 和实体类负责，避免 RoleData 里塞世界实体引用。
 * </p>
 */
public class SculptorRoleData extends SimpleRoleData {

    /** 记录一名玩家所需时间（秒）。 */
    public static final int RECORD_SECONDS = 10;
    /** 记录一名玩家所需 tick。 */
    public static final int RECORD_TICKS = RECORD_SECONDS * 20;

    /** 可以开始记录的最近距离（格）。 */
    public static final double MAX_RECORD_DISTANCE = 32.0D;

    /** 最多记录的长相数量，防止界面无限增长。 */
    public static final int MAX_RECORDED = 16;

    /** 一条已记录的长相。{@code name} 用于客户端拉取皮肤。 */
    public record Appearance(UUID uuid, String name) {
    }

    private final List<Appearance> appearances = new ArrayList<>();
    private UUID stareTarget;
    private int stareTicks;
    private boolean stareBrokenNotified;

    public SculptorRoleData(RoleDataContext context) {
        super(context);
    }

    /** 已记录的长相（只读副本，客户端界面可直接遍历）。 */
    public List<Appearance> recordedAppearances() {
        return List.copyOf(appearances);
    }

    public int recordedCount() {
        return appearances.size();
    }

    public boolean hasRecorded(UUID uuid) {
        if (uuid == null) {
            return false;
        }
        for (Appearance appearance : appearances) {
            if (uuid.equals(appearance.uuid())) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer p) {
        return p == this.player;
    }

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer sp)) {
            return;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(sp.level());
        if (!game.isRunning() || !game.isRole(sp, ModRoles.SCULPTOR)
                || !GameUtils.isPlayerAliveAndSurvival(sp)) {
            clearStare();
            return;
        }

        ServerPlayer target = findStaredPlayer(sp);
        if (target == null) {
            // 中途移开视线：只在已经认真看了一会儿后提示一次，避免刷屏
            if (stareTicks >= 20 && !stareBrokenNotified) {
                stareBrokenNotified = true;
                sp.displayClientMessage(
                        Component.translatable("message.noellesroles.sculptor.record_interrupted")
                                .withStyle(ChatFormatting.GRAY),
                        true);
            }
            clearStare();
            return;
        }

        if (!target.getUUID().equals(stareTarget)) {
            stareTarget = target.getUUID();
            stareTicks = 0;
            stareBrokenNotified = false;
        }
        stareTicks++;

        if (stareTicks >= RECORD_TICKS) {
            completeRecording(sp, target);
            return;
        }
        // 每秒给一次进度提示（actionbar，不会挡视野）
        if (stareTicks % 20 == 0) {
            sp.displayClientMessage(
                    Component.translatable("message.noellesroles.sculptor.recording",
                            target.getDisplayName(),
                            String.valueOf(stareTicks / 20),
                            String.valueOf(RECORD_SECONDS)).withStyle(ChatFormatting.GOLD),
                    true);
        }
    }

    /** 找出准星正前方、看得见、距离足够近的存活玩家。 */
    private ServerPlayer findStaredPlayer(ServerPlayer sp) {
        // 直接用准星射线命中实体包围盒：既允许看头也允许看身体，
        // 比“视线方向与实体中心夹角”更符合“盯着他看”的直觉。
        HitResult hit = ProjectileUtil.getHitResultOnViewVector(sp,
                entity -> entity instanceof ServerPlayer candidate
                        && candidate != sp
                        && GameUtils.isPlayerAliveAndSurvival(candidate),
                MAX_RECORD_DISTANCE);
        if (hit instanceof EntityHitResult entityHit
                && entityHit.getEntity() instanceof ServerPlayer target
                && sp.hasLineOfSight(target)) {
            return target;
        }
        return null;
    }

    /** 记录完成：写入长相并同步给本人。 */
    private void completeRecording(ServerPlayer sp, ServerPlayer target) {
        String name = target.getGameProfile().getName();
        if (name == null || name.isBlank()) {
            name = target.getName().getString();
        }
        boolean already = hasRecorded(target.getUUID());
        if (already) {
            sp.displayClientMessage(
                    Component.translatable("message.noellesroles.sculptor.already_recorded",
                            target.getDisplayName()).withStyle(ChatFormatting.GRAY),
                    true);
        } else if (appearances.size() >= MAX_RECORDED) {
            sp.displayClientMessage(
                    Component.translatable("message.noellesroles.sculptor.record_full",
                            String.valueOf(MAX_RECORDED)).withStyle(ChatFormatting.RED),
                    true);
        } else {
            appearances.add(new Appearance(target.getUUID(), name));
            sync();
            sp.displayClientMessage(
                    Component.translatable("message.noellesroles.sculptor.recorded",
                            target.getDisplayName()).withStyle(ChatFormatting.GREEN),
                    false);
            sp.playSound(SoundEvents.UI_STONECUTTER_TAKE_RESULT, 1.0F, 1.2F);
        }
        clearStare();
    }

    private void clearStare() {
        this.stareTarget = null;
        this.stareTicks = 0;
    }

    @Override
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        ListTag list = new ListTag();
        for (Appearance appearance : appearances) {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("uuid", appearance.uuid());
            entry.putString("name", appearance.name());
            list.add(entry);
        }
        tag.put("appearances", list);
    }

    @Override
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        appearances.clear();
        ListTag list = tag.getList("appearances", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            if (!entry.hasUUID("uuid")) {
                continue;
            }
            appearances.add(new Appearance(entry.getUUID("uuid"), entry.getString("name")));
        }
    }
}
