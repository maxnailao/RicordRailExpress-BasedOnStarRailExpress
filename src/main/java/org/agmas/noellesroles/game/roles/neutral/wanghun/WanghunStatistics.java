package org.agmas.noellesroles.game.roles.neutral.wanghun;

import io.wifi.starrailexpress.network.original.RoundSettlementSnapshotPayload;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import org.agmas.noellesroles.Noellesroles;
import java.util.ArrayList;
import java.util.List;

/** 局内分类计数保存在 RoleData，结算时提交到原版持久统计，暂存不给普通击杀奖励。 */
public final class WanghunStatistics {
    public static final List<String> KINDS=List.of("permanent","stash_chain","stash_thrust","stash_scythe","stash_direct","release","timeout","shield_break","victory","rescue");
    private final CompoundTag counters=new CompoundTag();
    private boolean committed;
    public static void init(){for(var kind:KINDS){var id=id(kind);Registry.register(BuiltInRegistries.CUSTOM_STAT,id,id);Stats.CUSTOM.get(id);}}
    public static ResourceLocation id(String kind){return Noellesroles.id("wanghun_"+kind);}
    /** 原版注册表按对象身份查找统计值，使用已注册实例避免同名新对象缺少注册键。 */
    private static ResourceLocation registeredId(String kind){return java.util.Objects.requireNonNull(BuiltInRegistries.CUSTOM_STAT.get(id(kind)));}
    public void add(String kind){if(KINDS.contains(kind))counters.putInt(kind,counters.getInt(kind)+1);}
    public void start(long tick){counters.putLong("start",tick);}
    public void rebase(long shift){counters.putLong("start",counters.getLong("start")+shift);}
    public void event(ServerPlayer owner,String kind,Component target){
        add(kind);var list=counters.getList("events",10);var e=new CompoundTag();
        e.putInt("seconds",(int)Math.max(0,(owner.level().getGameTime()-counters.getLong("start"))/20));
        e.putString("kind",kind);e.putString("summary",Component.translatable("replay.noellesroles.wanghun."+kind,owner.getDisplayName(),target).getString());
        if(list.size()>=96)list.remove(0);list.add(e);counters.put("events",list);
    }
    public int get(String kind){return counters.getInt(kind);}
    public int mvpContribution(){return get("permanent")+get("victory")*(get("stash_chain")+get("stash_thrust")+get("stash_scythe")+get("stash_direct"));}
    public CompoundTag snapshot(){return counters.copy();}
    public void restore(CompoundTag tag){counters.getAllKeys().stream().toList().forEach(counters::remove);counters.merge(tag.copy());}
    public void reset(){restore(new CompoundTag());committed=false;}
    public void commit(ServerPlayer player){
        if(committed)return;
        if(!io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(player.level()).getGameMode().shouldRecordPlayerStats())return;
        for(var kind:KINDS)if(get(kind)>0)player.awardStat(registeredId(kind),get(kind));
        committed=true;
    }
    public static CompoundTag lifetime(ServerPlayer target){
        var result=new CompoundTag();for(var kind:KINDS)result.putInt(kind,target.getStats().getValue(Stats.CUSTOM.get(registeredId(kind))));return result;
    }
    public static Component summary(CompoundTag c){
        return Component.translatable("stats.noellesroles.wanghun.summary",c.getInt("permanent"),c.getInt("stash_chain"),
                c.getInt("stash_thrust"),c.getInt("stash_scythe"),c.getInt("release"),c.getInt("timeout"),c.getInt("shield_break"),c.getInt("victory"));
    }
    public static RoundSettlementSnapshotPayload decorate(ServerPlayer viewer,RoundSettlementSnapshotPayload p){
        var awards=new ArrayList<>(p.awards());
        var timeline=new ArrayList<>(p.timeline());
        for(var entry:p.players()){
            var player=viewer.server.getPlayerList().getPlayer(entry.uuid());var data=WanghunRole.data(player);
            if(data==null)continue;
            if(awards.size()>=RoundSettlementSnapshotPayload.MAX_AWARDS)awards.removeLast();
            awards.add(new RoundSettlementSnapshotPayload.HighlightAward("stats.noellesroles.wanghun.round",entry.uuid(),entry.name(),WanghunRole.ID.toString(),summary(data.statistics.snapshot()).getString()));
            var events=data.statistics.snapshot().getList("events",10);
            for(int i=0;i<events.size();i++){var event=events.getCompound(i);timeline.add(new RoundSettlementSnapshotPayload.TimelineEntry(event.getInt("seconds"),"wanghun_"+event.getString("kind"),WanghunRole.ID.toString(),"",event.getString("summary")));}
        }
        timeline.sort(java.util.Comparator.comparingInt(RoundSettlementSnapshotPayload.TimelineEntry::relativeSeconds));
        if(timeline.size()>RoundSettlementSnapshotPayload.MAX_TIMELINE)timeline.subList(1,timeline.size()-RoundSettlementSnapshotPayload.MAX_TIMELINE+1).clear();
        return new RoundSettlementSnapshotPayload(p.mapId(),p.modeId(),p.durationSeconds(),p.winStatusOrdinal(),p.customWinnerId(),p.customWinnerColor(),
                p.looseEndWinnerName(),p.mvpUuid(),p.players(),awards,timeline);
    }
}
