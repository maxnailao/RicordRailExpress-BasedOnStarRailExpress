package org.agmas.noellesroles.game.apocalypse;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSyncPayload.Event;
import org.agmas.noellesroles.game.apocalypse.ApocalypseManager.Knight;

import java.util.*;

import static org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSavedData.Act.*;
import static org.agmas.noellesroles.game.apocalypse.ApocalypseManager.message;

public final class ApocalypseChronicleSavedData extends SavedData {
    public enum Act { ACT_1_HORSEMEN, ACT_2_DUALITY, ACT_3_SEVENTH_SEAL }
    public enum Era { DAWN, ASHES }
    public record InscriptionRecord(UUID carrierUuid, String carrierName, long timestamp, int roundIndex) {}
    public record CycleRecord(int cycle, Era era, Map<Knight, InscriptionRecord> seals, long finishedAt) {}

    private static final Factory<ApocalypseChronicleSavedData> FACTORY = new Factory<>(
            ApocalypseChronicleSavedData::new, (tag, provider) -> decode(tag), null);
    private int cycleNumber = 1;
    private Act currentAct = ACT_1_HORSEMEN;
    private int roundIndex;
    private int actAwakeningCount;
    private boolean pendingActTransition;
    private boolean pendingSeventhSeal;
    private final Map<Knight, InscriptionRecord> inscribedSeals = new EnumMap<>(Knight.class);
    private final List<CycleRecord> history = new ArrayList<>();

    public static ApocalypseChronicleSavedData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY,
                "noellesroles_apocalypse_chronicle");
    }

    public int cycleNumber() { return cycleNumber; }
    public Act currentAct() { return currentAct; }
    public int actAwakeningCount() { return actAwakeningCount; }
    public boolean pendingActTransition() { return pendingActTransition; }
    public boolean pendingSeventhSeal() { return pendingSeventhSeal; }
    public List<CycleRecord> history() { return Collections.unmodifiableList(history); }
    public InscriptionRecord inscription(Knight seal) { return inscribedSeals.get(seal); }
    public int count(Act act) {
        return (int) inscribedSeals.keySet().stream().filter(k -> k.act == act).count();
    }

    void beginRound(ServerLevel level) {
        if (pendingActTransition && currentAct == ACT_1_HORSEMEN) changeActSilent(level, ACT_2_DUALITY);
        if (seventhSealReady()) ApocalypseManager.onRoundStartSixSeals(level);
        else if (pendingSeventhSeal && currentAct == ACT_3_SEVENTH_SEAL
                && io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(level).getGameMode()
                        instanceof io.wifi.starrailexpress.game.modes.SREMurderGameMode)
            SeventhSealManager.recover(level);
        roundIndex++;
        setDirty();
        if (currentAct == ACT_2_DUALITY) {
            level.getServer().getPlayerList().broadcastSystemMessage(
                    message("chronicle.start", count(currentAct)).withColor(0x8C93A3), false);
        }
    }

    public void recordAwakening(ServerLevel level, Knight seal, ServerPlayer player) {
        if (seal.act != currentAct) return;
        boolean wasPending = pendingActTransition;
        boolean wasReady = seventhSealReady();
        actAwakeningCount++;
        inscribedSeals.putIfAbsent(seal, new InscriptionRecord(player.getUUID(), player.getScoreboardName(),
                System.currentTimeMillis(), Math.max(1, roundIndex)));
        evaluate(level);
        if (!wasPending && pendingActTransition && currentAct == ACT_1_HORSEMEN)
            ApocalypseManager.onAct1SealsCompleted(level);
        if (!wasReady && seventhSealReady()) ApocalypseManager.onSixSealsCompleted(level);
    }

    boolean inscribe(ServerLevel level, Knight seal, UUID id, String name) {
        if (inscribedSeals.putIfAbsent(seal, new InscriptionRecord(id, name, System.currentTimeMillis(),
                Math.max(1, roundIndex))) != null) return false;
        if (seal.act == currentAct) evaluate(level);
        else sync(level);
        return true;
    }

    boolean uninscribe(ServerLevel level, Knight seal) {
        if (inscribedSeals.remove(seal) == null) return false;
        if (currentAct == ACT_1_HORSEMEN) {
            pendingActTransition = ApocalypseManager.config().firstActComplete(count(currentAct), actAwakeningCount);
        }
        sync(level);
        return true;
    }

    void setAwakeningCount(ServerLevel level, int count) {
        actAwakeningCount = Math.max(0, count);
        if (currentAct == ACT_1_HORSEMEN) {
            pendingActTransition = ApocalypseManager.config().firstActComplete(count(currentAct), actAwakeningCount);
        }
        sync(level);
    }

    void setPendingSeventhSeal(ServerLevel level, boolean pending) {
        if (pending && currentAct != ACT_3_SEVENTH_SEAL) {
            currentAct = ACT_3_SEVENTH_SEAL;
            actAwakeningCount = 0;
            pendingActTransition = false;
            ApocalypseManager.onActChanged(level);
        }
        pendingSeventhSeal = pending;
        sync(level);
    }

    void addSimulatedHistory(ServerLevel level, Era era) {
        var sample = inscribedSeals.isEmpty() ? Map.<Knight, InscriptionRecord>of() : Map.copyOf(inscribedSeals);
        history.addFirst(new CycleRecord(Math.max(1, history.size() + 1), era, sample, System.currentTimeMillis()));
        if (history.size() > 20) history.removeLast();
        sync(level);
    }

    void forceFinishCycle(ServerLevel level, Era era) {
        completeCycle(level, era, false);
    }

    private void evaluate(ServerLevel level) {
        if (currentAct == ACT_1_HORSEMEN && ApocalypseManager.config()
                .firstActComplete(count(currentAct), actAwakeningCount)) {
            pendingActTransition = true;
        }
        sync(level);
    }

    void settle(ServerLevel level, boolean afterSettlement) {
        if (!pendingActTransition || currentAct != ACT_1_HORSEMEN) return;
        changeActSilent(level, ACT_2_DUALITY);
        if (afterSettlement) announceTransition(level, cycleNumber, Map.copyOf(inscribedSeals), true);
    }

    public boolean seventhSealReady() {
        return currentAct == ACT_2_DUALITY && ApocalypseManager.config()
                .secondActComplete(count(currentAct), actAwakeningCount);
    }

    public boolean beginSeventhSeal(ServerLevel level) {
        if (!seventhSealReady()) return false;
        changeAct(level, ACT_3_SEVENTH_SEAL);
        return true;
    }

    public void interruptSeventhSeal(ServerLevel level) {
        if (currentAct != ACT_3_SEVENTH_SEAL) return;
        pendingSeventhSeal = true;
        sync(level);
    }

    public void resumeSeventhSeal(ServerLevel level) {
        pendingSeventhSeal = false;
        sync(level);
    }

    void changeAct(ServerLevel level, Act next) {
        changeAct(level, next, false);
    }

    void changeAct(ServerLevel level, Act next, boolean forceEffect) {
        changeActSilent(level, next);
        if (forceEffect && next == ACT_2_DUALITY)
            announceTransition(level, cycleNumber, Map.copyOf(inscribedSeals), false);
    }

    void changeActSilent(ServerLevel level, Act next) {
        if (next == currentAct) return;
        if (currentAct == ACT_3_SEVENTH_SEAL && next != ACT_3_SEVENTH_SEAL) SeventhSealManager.clear(level);
        currentAct = next;
        actAwakeningCount = 0;
        pendingActTransition = pendingSeventhSeal = false;
        ApocalypseManager.onActChanged(level);
        sync(level);
    }

    private final Map<UUID, Set<String>> pendingTitles = new HashMap<>();

    void reward(UUID id, String title) {
        pendingTitles.computeIfAbsent(id, ignored -> new HashSet<>()).add(title);
        setDirty();
    }

    void deliver(ServerPlayer player) {
        var titles = pendingTitles.get(player.getUUID());
        if (titles == null) return;
        var component = io.wifi.starrailexpress.content.title.TitlePlayerComponent.KEY.get(player);
        for (var id : titles) {
            if (component.grant(id)) player.sendSystemMessage(message("seventh.reward",
                    message("seventh.title." + id)));
        }
        pendingTitles.remove(player.getUUID());
        setDirty();
    }

    public void finishCycle(ServerLevel level, Era era) {
        finishCycle(level, era, true);
    }

    public void finishCycle(ServerLevel level, Era era, boolean afterSettlement) {
        if (currentAct != ACT_3_SEVENTH_SEAL && !seventhSealReady()) return;
        completeCycle(level, era, afterSettlement);
    }

    private void completeCycle(ServerLevel level, Era era, boolean afterSettlement) {
        Map<Knight, InscriptionRecord> sealsSnapshot = Map.copyOf(inscribedSeals);
        int finishedCycle = cycleNumber;
        history.addFirst(new CycleRecord(finishedCycle, era, sealsSnapshot, System.currentTimeMillis()));
        if (history.size() > 20) history.removeLast();
        cycleNumber++;
        restart(level);
        announceCycle(level, era, finishedCycle, cycleNumber, sealsSnapshot, afterSettlement);
    }

    void reset(ServerLevel level) {
        SeventhSealManager.clear(level);
        history.clear();
        cycleNumber = 1;
        restart(level);
    }

    private void restart(ServerLevel level) {
        currentAct = ACT_1_HORSEMEN;
        roundIndex = actAwakeningCount = 0;
        pendingActTransition = pendingSeventhSeal = false;
        inscribedSeals.clear();
        ApocalypseManager.onActChanged(level);
        sync(level);
    }

    private void announceTransition(ServerLevel level, int cycle,
            Map<Knight, InscriptionRecord> sealsSnapshot, boolean afterSettlement) {
        level.getServer().getPlayerList().broadcastSystemMessage(message("chronicle.transition")
                .append(" · ").append(message("chronicle.transition.sub")).withColor(0x87BFFF), false);
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("afterSettlement", afterSettlement);
        tag.put("seals", writeSeals(sealsSnapshot));
        tag.putInt("cycle", cycle);
        ApocalypseChronicleSyncPayload.effect(Event.TRANSITION, tag).broadcast(level);
    }

    private void announceCycle(ServerLevel level, Era era, int finishedCycle, int nextCycle,
            Map<Knight, InscriptionRecord> sealsSnapshot, boolean afterSettlement) {
        boolean dawn = era == Era.DAWN;
        String subKey = dawn ? "chronicle.cycle_dawn.sub" : "chronicle.cycle_ashes.sub";
        level.getServer().getPlayerList().broadcastSystemMessage(
                message("chronicle.cycle_heading", nextCycle)
                        .append(" · ").append(message(subKey)).withColor(dawn ? 0xFFE6A3 : 0xFF845A), false);
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("afterSettlement", afterSettlement);
        tag.put("seals", writeSeals(sealsSnapshot));
        tag.putInt("finishedCycle", finishedCycle);
        tag.putInt("nextCycle", nextCycle);
        tag.putBoolean("dawn", dawn);
        ApocalypseChronicleSyncPayload.effect(dawn ? Event.CYCLE_DAWN : Event.CYCLE_ASHES, tag).broadcast(level);
    }

    ApocalypseChronicleSyncPayload packet() {
        return new ApocalypseChronicleSyncPayload(Event.SYNC, encode(new CompoundTag()));
    }

    private void sync(ServerLevel level) {
        setDirty();
        packet().broadcast(level);
    }

    private static CompoundTag writeSeals(Map<Knight, InscriptionRecord> seals) {
        CompoundTag result = new CompoundTag();
        seals.forEach((seal, record) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("carrierUuid", record.carrierUuid());
            entry.putString("carrierName", record.carrierName());
            entry.putLong("timestamp", record.timestamp());
            entry.putInt("roundIndex", record.roundIndex());
            result.put(seal.name(), entry);
        });
        return result;
    }

    private static Map<Knight, InscriptionRecord> readSeals(CompoundTag tag) {
        var seals = new EnumMap<Knight, InscriptionRecord>(Knight.class);
        for (Knight seal : Knight.values()) {
            CompoundTag entry = tag.getCompound(seal.name());
            if (entry.hasUUID("carrierUuid")) seals.put(seal, new InscriptionRecord(entry.getUUID("carrierUuid"),
                    entry.getString("carrierName"), entry.getLong("timestamp"), entry.getInt("roundIndex")));
        }
        return seals;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        // 仅磁盘快照携带崩服补开标记，在线同步不暴露待发奖励。
        encode(tag);
        if (currentAct == ACT_3_SEVENTH_SEAL) tag.putBoolean("pendingSeventhSeal", true);
        CompoundTag rewards = new CompoundTag();
        pendingTitles.forEach((id, titles) -> rewards.putString(id.toString(), String.join(",", titles)));
        tag.put("pendingTitles", rewards);
        return tag;
    }

    private CompoundTag encode(CompoundTag tag) {
        tag.putInt("cycleNumber", cycleNumber);
        tag.putString("currentAct", currentAct.name());
        tag.putInt("roundIndex", roundIndex);
        tag.putInt("actAwakeningCount", actAwakeningCount);
        tag.putBoolean("pendingActTransition", pendingActTransition);
        tag.putBoolean("pendingSeventhSeal", pendingSeventhSeal);
        tag.put("inscribedSeals", writeSeals(inscribedSeals));
        ListTag list = new ListTag();
        for (var cycle : history) {
            CompoundTag entry = new CompoundTag();
            entry.putInt("cycle", cycle.cycle());
            entry.putString("era", cycle.era().name());
            entry.put("seals", writeSeals(cycle.seals()));
            entry.putLong("finishedAt", cycle.finishedAt());
            list.add(entry);
        }
        tag.put("history", list);
        return tag;
    }

    public static ApocalypseChronicleSavedData decode(CompoundTag tag) {
        var data = new ApocalypseChronicleSavedData();
        var rewards = tag.getCompound("pendingTitles");
        for (var id : rewards.getAllKeys()) {
            data.pendingTitles.put(UUID.fromString(id), new HashSet<>(Arrays.asList(rewards.getString(id).split(","))));
        }
        data.cycleNumber = Math.max(1, tag.getInt("cycleNumber"));
        data.currentAct = Act.valueOf(tag.getString("currentAct"));
        data.roundIndex = tag.getInt("roundIndex");
        data.actAwakeningCount = tag.getInt("actAwakeningCount");
        data.pendingActTransition = tag.getBoolean("pendingActTransition");
        data.pendingSeventhSeal = tag.getBoolean("pendingSeventhSeal");
        data.inscribedSeals.putAll(readSeals(tag.getCompound("inscribedSeals")));
        var list = tag.getList("history", Tag.TAG_COMPOUND);
        for (int i = 0; i < Math.min(20, list.size()); i++) {
            var entry = list.getCompound(i);
            data.history.add(new CycleRecord(entry.getInt("cycle"), Era.valueOf(entry.getString("era")),
                    Map.copyOf(readSeals(entry.getCompound("seals"))), entry.getLong("finishedAt")));
        }
        return data;
    }
}
