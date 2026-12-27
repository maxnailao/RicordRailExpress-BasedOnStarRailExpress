package org.agmas.noellesroles.game.roles.neutral.chara;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameUtils;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.api.time.TimeRewindSnapshot;

public final class CharaRoleData extends SimpleRoleData {
    final Set<UUID> spared = new HashSet<>();
    int required, kills, level = 1;
    final Set<UUID> met = new HashSet<>();
    int nextMemory;
    // 以二十分之一魂为单位，精确表示 0.35 魂宿敌奖励和 0.4 魂吸收。
    int souls, threshold;
    boolean soulless, peaceSaved, judgementActive, erased, restoring;
    long guardUntil, guardReady, stabUntil, narrationAt;
    int slashCooldown;
    long rescueAt, safeUntil, knifeAt, actAt;
    SaveStarEntity star;
    TimeRewindSnapshot snapshot;
    boolean capturing, peaceShown;
    private PlayerBodyEntity body;
    private int channel;
    private int spareCount;

    public CharaRoleData(RoleDataContext context) {
        super(context);
        scaleToRound();
    }

    void scaleToRound() {
        int n = SREGameWorldComponent.KEY.get(player.level()).getPlayerCount();
        required = Math.clamp((n * 45 + 99) / 100, 3, 7);
        threshold = n <= 9 ? 80 : n <= 15 ? 110 : 130;
    }

    @Override public void init() {
        if (player instanceof ServerPlayer p)
            soulless = CharaArchiveSavedData.get(p.serverLevel()).profile(p.getUUID()).getBoolean("soulless");
        equip();
        publish();
    }

    void equip() {
        var inventory = player.getInventory();
        if (level == 1 && !inventory.contains(new ItemStack(CharaItems.ACT)))
            player.addItem(new ItemStack(CharaItems.ACT));
        if (!inventory.hasAnyMatching(stack -> stack.is(CharaItems.KNIFE))) {
            ItemStack knife = new ItemStack(CharaItems.KNIFE);
            if (level > 1) awaken(knife);
            player.addItem(knife);
        }
    }

    private static void awaken(ItemStack stack) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putBoolean("chara_awakened", true));
    }

    void fall(ServerPlayer p) {
        if (level != 1) return;
        level = 2;
        p.getInventory().clearOrCountMatchingItems(s -> s.is(CharaItems.ACT), -1, p.inventoryMenu.getCraftSlots());
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            var stack = p.getInventory().getItem(i);
            if (stack.is(CharaItems.KNIFE)) awaken(stack);
        }
        CharaRole.sound(p, CharaSounds.HEART_CRACK);
        CharaRole.sound(p, CharaSounds.HEART_SHATTER);
        CharaRole.tell(p, "fall");
        CharaPackets.play(p, CharaPackets.Scene.FALL);
        publish();
    }

    void gain(ServerPlayer p, int amount) {
        souls = Math.min(threshold + 20, souls + amount);
        int next = souls >= threshold + 20 ? 20 : Math.min(19, 2 + souls * 17 / threshold);
        if (next > level) CharaRole.sound(p, CharaSounds.LEVEL_UP);
        int previous = level;
        level = next;
        if (next > previous) {
            CharaMeta.advance(p, this, previous);
        }
        publish();
    }

    void narrate(ServerPlayer owner, String key, Object... values) {
        long now = owner.level().getGameTime();
        if (now < narrationAt && !key.equals("slow")) return;
        narrationAt = now + 60;
        owner.sendSystemMessage(Component.translatable("message.noellesroles.chara." + key, values)
                .withStyle(ChatFormatting.RED));
        CharaRole.sound(owner, CharaSounds.TXT_CHARA);
    }

    void absorb(PlayerBodyEntity target) {
        if (body != target) {
            body = target;
            channel = 0;
        }
    }

    @Override public void serverTick() {
        var p = (ServerPlayer) player;
        if (slashCooldown > 0) slashCooldown--;
        if (CharaRole.data(p) != this || !GameUtils.isPlayerAliveAndSurvival(p) || CharaRole.blocked(p)) {
            guardUntil = stabUntil = 0;
            clearStar();
            body = null;
            return;
        }
        if (guardUntil > p.level().getGameTime() && !p.getMainHandItem().is(CharaItems.KNIFE)) {
            guardUntil = 0;
            publish();
        }
        if (p.tickCount % 5 == 0 && CharaRole.active(p))
            CharaArchiveSavedData.get(p.serverLevel()).encounter(p, this);
        if (star != null && (star.isRemoved() || star.level() != p.level())) clearStar();
        if (body != null) {
            if (!p.isShiftKeyDown() || !CharaRole.canAbsorb(p, body) || !p.hasLineOfSight(body)) body = null;
            else if (++channel >= 12) {
                if (!body.addTag("noellesroles.chara_drained")) {
                    body = null;
                    return;
                }
                p.serverLevel().sendParticles(DustParticleOptions.REDSTONE, body.getX(), body.getY() + .3,
                        body.getZ(), 12, .25, .2, .25, .02);
                CharaRole.sound(p, CharaSounds.SOUL_ABSORB);
                body = null;
                int previous = level;
                gain(p, 8);
                if (level > previous) narrate(p, "level", level);
            } else {
                p.displayClientMessage(Component.translatable("hud.noellesroles.chara.absorb", channel * 100 / 12)
                        .withStyle(ChatFormatting.RED), true);
            }
        }
        if (p.tickCount % 20 == 0 && (rescueAt >= p.level().getGameTime() - 20
                || SREAbilityPlayerComponent.KEY.get(p).hasCooldown())) publish();
    }

    void clearStar() {
        if (star == null && snapshot == null) return;
        var previous = star;
        star = null;
        snapshot = null;
        if (previous != null) previous.discard();
        publish();
    }

    @Override public void clear() {
        body = null;
        if (player instanceof ServerPlayer owner) CharaMeta.leave(owner.serverLevel(), owner);
        clearStar();
        if (player instanceof ServerPlayer p && !p.hasDisconnected()) {
            p.getInventory().clearOrCountMatchingItems(s -> s.is(CharaItems.ACT) || s.is(CharaItems.KNIFE)
                    || s.is(CharaItems.CUT),
                    -1, p.inventoryMenu.getCraftSlots());
            ServerPlayNetworking.send(p, new CharaPackets.State(new CompoundTag()));
        }
    }

    void publish() {
        if (!(player instanceof ServerPlayer p) || p.hasDisconnected()) return;
        var tag = new CompoundTag();
        writeToSyncNbt(tag, p.registryAccess());
        tag.putBoolean("star", star != null);
        if (star != null) {
            tag.putDouble("starX", star.getX());
            tag.putDouble("starY", star.getY());
            tag.putDouble("starZ", star.getZ());
        }
        long now = p.level().getGameTime();
        tag.putInt("guard", (int) Math.max(0, guardUntil - now));
        tag.putInt("block", (int) Math.max(0, guardReady - now));
        tag.putInt("load", SREAbilityPlayerComponent.KEY.get(p).getCooldown());
        tag.putInt("rescue", (int) Math.max(0, rescueAt - p.level().getGameTime()));
        ServerPlayNetworking.send(p, new CharaPackets.State(tag));
    }

    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.putInt("lv", level);
        tag.putInt("souls", souls);
        tag.putInt("threshold", threshold);
        tag.putInt("spared", player.level().isClientSide ? spareCount : spared.size());
        tag.putInt("required", required);
        tag.putBoolean("soulless", soulless);
        tag.putInt("slashCooldown", slashCooldown);
        tag.putBoolean("peaceSaved", peaceSaved);
        tag.putBoolean("judgementActive", judgementActive);
        tag.putBoolean("erased", erased);
    }

    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {
        level = tag.getInt("lv");
        souls = tag.getInt("souls");
        threshold = tag.getInt("threshold");
        spareCount = tag.getInt("spared");
        required = tag.getInt("required");
        soulless = tag.getBoolean("soulless");
        slashCooldown = tag.getInt("slashCooldown");
        peaceSaved = tag.getBoolean("peaceSaved");
        judgementActive = tag.getBoolean("judgementActive");
        erased = tag.getBoolean("erased");
    }

    // 外部回溯也不能撤销堕落、重复结算灵魂或重建星体。
    @Override public void writeToRewindNbt(CompoundTag tag, HolderLookup.Provider lookup) {}
    @Override public void readFromRewindNbt(CompoundTag tag, HolderLookup.Provider lookup) {}
}
