package org.agmas.noellesroles.api.time;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import java.util.ArrayList;
import java.util.LinkedHashMap;

/** 把已有不可变回溯节点编码到职业内部快照，便于保存跨玩家的关联状态。 */
public final class TimeRewindSnapshotCodec {
    private TimeRewindSnapshotCodec(){}
    public static CompoundTag encode(TimeRewindSnapshot snapshot){
        var tag=new CompoundTag();tag.putUUID("player",snapshot.playerId());tag.putString("dimension",snapshot.dimension().location().toString());
        tag.putLong("tick",snapshot.capturedAtGameTime());tag.put("vanilla",snapshot.vanillaState());
        var components=new ListTag();
        snapshot.rawComponentStates().forEach((id,state)->{var c=new CompoundTag();c.putString("id",id.toString());c.putString("format",state.format().name());c.put("data",state.data());components.add(c);});
        tag.put("components",components);var warnings=new ListTag();
        for(var warning:snapshot.warnings()){var w=new CompoundTag();w.putString("id",warning.componentId().toString());w.putString("message",warning.message());warnings.add(w);}tag.put("warnings",warnings);return tag;
    }
    public static TimeRewindSnapshot decode(CompoundTag tag){
        var components=new LinkedHashMap<ResourceLocation,TimeRewindSnapshot.ComponentState>();
        var list=tag.getList("components",10);
        for(int i=0;i<list.size();i++){var c=list.getCompound(i);components.put(ResourceLocation.parse(c.getString("id")),
                new TimeRewindSnapshot.ComponentState(TimeRewindSnapshot.ComponentFormat.valueOf(c.getString("format")),c.getCompound("data")));}
        var warnings=new ArrayList<TimeRewindSnapshot.Warning>();var saved=tag.getList("warnings",10);
        for(int i=0;i<saved.size();i++){var w=saved.getCompound(i);warnings.add(new TimeRewindSnapshot.Warning(ResourceLocation.parse(w.getString("id")),w.getString("message")));}
        return new TimeRewindSnapshot(tag.getUUID("player"),ResourceKey.create(Registries.DIMENSION,ResourceLocation.parse(tag.getString("dimension"))),
                tag.getLong("tick"),tag.getCompound("vanilla"),components,warnings);
    }
}
