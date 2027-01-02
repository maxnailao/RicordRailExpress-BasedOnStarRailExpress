package org.agmas.noellesroles.game.roles.neutral.wanghun;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SRERoleDataPlayerComponent;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.api.time.*;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

/** 亡魂关联状态的事务式回溯。节点只恢复实际涉及的玩家，独立节点不复活无关死者。 */
public final class WanghunRewind {
    private static final String GUN="noellesroles:wanghun_gun";
    private static final String ROUND="noellesroles:wanghun_round";
    private static final String STASH="noellesroles:wanghun_stash";
    private WanghunRewind(){}
    public static void register(){
        TimeRewindEvents.CAPTURE.register((player,tag)->{
            WanghunInteractions.captureControl(player,tag);
            var data=WanghunRole.data(player);if(data!=null)tag.putLong(ROUND,data.roundGeneration);
            var captor=WraithStashManager.owner(player.getUUID());
            if(captor!=null){var saved=captor.stashed.get(player.getUUID()).snapshot();
                saved.putUUID("captor",captor.getPlayer().getUUID());saved.putLong("generation",captor.roundGeneration);tag.put(STASH,saved);}
        });
        TimeRewindEvents.BEFORE_RESTORE.register((player,tag)->{
            var data=WanghunRole.data(player);
            if(data!=null&&(data.timeoutDefeated||data.won||tag.contains(ROUND)&&(!SREGameWorldComponent.KEY.get(player.level()).isRunning()||tag.getLong(ROUND)!=data.roundGeneration)))
                throw new IllegalStateException("亡魂超时终态或跨局节点禁止恢复");
        });
        TimeRewindEvents.AFTER_RESTORE.register(WanghunRewind::reconcileStashedPlayer);
        TimeRewindEvents.AFTER_RESTORE.register(WanghunInteractions::reconcileControl);
    }
    /** 个体倒带仍遵守当前暂存生命周期，过期节点不会把已释放玩家重新锁在旁观镜头中。 */
    private static void reconcileStashedPlayer(ServerPlayer player,CompoundTag tag){
        var captor=WraithStashManager.owner(player.getUUID());
        if(captor!=null){
            if(captor.restoring)return;
            var entry=captor.stashed.get(player.getUUID());
            entry.restrictions.reassert(player,true);player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);player.setInvisible(true);
            DeathPenaltyComponent.KEY.get(player).setPenaltyWithCameraLimit(-1,captor.getPlayer(),true);player.setCamera(captor.getPlayer());
            return;
        }
        var saved=tag.getCompound(STASH);if(!saved.hasUUID("captor"))return;
        var owner=player.server.getPlayerList().getPlayer(saved.getUUID("captor"));var data=WanghunRole.data(owner);
        if(data!=null&&data.restoring)return;
        var entry=new WraithStashManager.Entry(saved,SREGameWorldComponent.KEY.get(player.level()).getRole(player),0);
        entry.restrictions.restore(player,true);player.setCamera(player);player.setInvisible(entry.invisible);
        DeathPenaltyComponent.KEY.get(player).readFromRewindNbt(entry.oldPenalty,player.registryAccess());DeathPenaltyComponent.KEY.get(player).sync();
        if(player.isAlive()&&!entry.dead&&SREGameWorldComponent.KEY.get(player.level()).isRunning()
                &&(data==null||!data.won&&data.roundGeneration==saved.getLong("generation")))player.setGameMode(entry.mode);
    }
    static Vec3 point(CompoundTag tag){return new Vec3(tag.getDouble("x"),tag.getDouble("y"),tag.getDouble("z"));}
    /** 为已经吐出的枪附加回溯来源标记，保留原有自定义数据和所有弹药组件。 */
    public static ItemStack stamp(ItemStack source,UUID owner){
        var stack=source.copy();var tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        var marker=new CompoundTag();marker.putUUID("owner",owner);marker.putUUID("id",UUID.randomUUID());
        tag.put(GUN,marker);stack.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));return stack;
    }
    public static ItemStack unstamp(ItemStack source){
        var stack=source.copy();var tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        tag.remove(GUN);if(tag.isEmpty())stack.remove(DataComponents.CUSTOM_DATA);else stack.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));return stack;
    }
    private static boolean owned(ItemStack stack,UUID owner){
        var tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getCompound(GUN);
        return tag.hasUUID("owner")&&tag.getUUID("owner").equals(owner);
    }
    /** 结束对局时去掉内部来源标记，保留这把枪后来发生的弹药、耐久和皮肤变化。 */
    static void cleanupMarkers(ServerPlayer owner){
        for(var player:owner.server.getPlayerList().getPlayers()){
            for(int slot=0;slot<player.getInventory().getContainerSize();slot++){
                var stack=player.getInventory().getItem(slot);if(owned(stack,owner.getUUID()))player.getInventory().setItem(slot,unstamp(stack));
            }
            if(owned(player.containerMenu.getCarried(),owner.getUUID()))player.containerMenu.setCarried(unstamp(player.containerMenu.getCarried()));
            player.containerMenu.broadcastChanges();
        }
        for(var level:owner.server.getAllLevels())for(var entity:level.getAllEntities())if(entity instanceof ItemEntity item&&owned(item.getItem(),owner.getUUID()))item.setItem(unstamp(item.getItem()));
    }
    static void capture(WanghunRoleData data,CompoundTag tag){
        var owner=(ServerPlayer)data.getPlayer();var players=new ListTag();
        tag.putInt("ordinaryKills",SREGameWorldComponent.KEY.get(owner.level()).getPlayerKills(owner.getUUID()));
        var options=TimeRewindOptions.builder().excludeComponent(SRERoleDataPlayerComponent.KEY.getId()).build();
        // 保存候选者，但恢复只取前后两份关联集合的并集，避免倒带无关玩家。
        for(var other:owner.server.getPlayerList().getPlayers())if(other!=owner){
            var state=TimeRewindSnapshotCodec.encode(TimeRewind.capture(other,WanghunRole.data(other)==null?TimeRewindOptions.DEFAULT:options));
            var role=SREGameWorldComponent.KEY.get(other.level()).getRole(other);
            state.putString("role",role==null?"":role.identifier().toString());players.add(state);
        }
        tag.put("relatedPlayers",players);var items=new ListTag();var held=new ListTag();
        for(var level:owner.server.getAllLevels())for(var entity:level.getAllEntities())
            if(entity instanceof ItemEntity item&&owned(item.getItem(),owner.getUUID())){
                var saved=new CompoundTag();item.saveWithoutId(saved);saved.putString("dimension",level.dimension().location().toString());items.add(saved);
            }
        for(var player:owner.server.getPlayerList().getPlayers())for(int slot=0;slot<player.getInventory().getContainerSize();slot++){
            var stack=player.getInventory().getItem(slot);if(!owned(stack,owner.getUUID()))continue;
            var entry=new CompoundTag();entry.putUUID("holder",player.getUUID());entry.putInt("slot",slot);entry.put("stack",stack.save(owner.registryAccess()));held.add(entry);
        }
        tag.put("spatItems",items);tag.put("spatHeld",held);
    }
    private static void related(CompoundTag lifecycle,java.util.Set<UUID> ids){
        for(String list:List.of("stash","guns","pulls","impales")){var entries=lifecycle.getList(list,10);for(int i=0;i<entries.size();i++)if(entries.getCompound(i).hasUUID("target"))ids.add(entries.getCompound(i).getUUID("target"));}
        var chain=lifecycle.getCompound("chain");if(chain.hasUUID("target"))ids.add(chain.getUUID("target"));
    }
    static void restore(WanghunRoleData data,CompoundTag tag,HolderLookup.Provider lookup){
        var owner=(ServerPlayer)data.getPlayer();
        if(data.timeoutDefeated||tag.getLong("generation")!=data.roundGeneration)return;
        long shift=owner.level().getGameTime()-tag.getLong("savedTick");
        var current=new CompoundTag();data.writeToSyncNbt(current,lookup);
        var affected=new HashSet<UUID>();related(current.getCompound("lifecycle"),affected);related(tag.getCompound("lifecycle"),affected);
        affected.addAll(data.permanentVictims);
        var victims=tag.getList("permanentVictims",8);for(int i=0;i<victims.size();i++)affected.add(UUID.fromString(victims.getString(i)));
        data.restoring=true;
        try{
            data.cancelChain();
            WanghunInteractions.clear(data);
            for(var pull:List.copyOf(data.pulls)){var target=owner.server.getPlayerList().getPlayer(pull.target());if(target!=null)pull.restrictions().restore(target,false);}
            data.pulls.clear();WraithStashManager.releaseAll(data,owner.position());
            data.guns.clear();removeStamped(owner);
            var restored=new HashSet<UUID>();var players=tag.getList("relatedPlayers",10);
            for(int i=0;i<players.size();i++){
                var state=players.getCompound(i);UUID id=state.getUUID("player");if(!affected.contains(id))continue;
                var target=owner.server.getPlayerList().getPlayer(id);if(target==null)continue;
                var role=SREGameWorldComponent.KEY.get(target.level()).getRole(target);
                if(role==null||!role.identifier().toString().equals(state.getString("role")))continue;
                var result=TimeRewind.restore(target,TimeRewindSnapshotCodec.decode(state));
                if(!result.isSuccess())throw new IllegalStateException("亡魂关联玩家回溯失败 "+target.getScoreboardName()+" "+result.failures());
                restored.add(id);
            }
            data.readFromSyncNbt(tag,lookup);data.permanentVictims.clear();for(int i=0;i<victims.size();i++)data.permanentVictims.add(UUID.fromString(victims.getString(i)));
            var lifecycle=tag.getCompound("lifecycle");var stash=lifecycle.getList("stash",10);
            for(int i=0;i<stash.size();i++){
                var saved=stash.getCompound(i);var target=owner.server.getPlayerList().getPlayer(saved.getUUID("target"));
                if(target==null||!restored.contains(target.getUUID()))continue;
                var entry=new WraithStashManager.Entry(saved,SREGameWorldComponent.KEY.get(target.level()).getRole(target),shift);
                data.stashed.put(entry.target,entry);entry.restrictions.reassert(target,true);
                DeathPenaltyComponent.KEY.get(target).setPenaltyWithCameraLimit(-1,owner,true);target.setCamera(owner);
            }
            var guns=lifecycle.getList("guns",10);
            for(int i=0;i<guns.size();i++){
                var gun=guns.getCompound(i);var target=owner.server.getPlayerList().getPlayer(gun.getUUID("target"));
                if(gun.getBoolean("temporary")&&!data.stashed.containsKey(gun.getUUID("target")))continue;
                if(target==null)continue;
                data.guns.add(new WanghunRoleData.Gun(gun.getUUID("target"),gun.getInt("slot"),ItemStack.parseOptional(lookup,gun.getCompound("stack")),point(gun),gun.getLong("due")+shift,gun.getBoolean("temporary")));
            }
            java.util.Arrays.fill(data.holePositions,null);var holes=lifecycle.getList("holes",10);
            for(int i=0;i<holes.size();i++){var h=holes.getCompound(i);int index=h.getInt("index");if(index>=0&&index<6)data.holePositions[index]=point(h);}
            var chain=lifecycle.getCompound("chain");
            if(chain.hasUUID("target")){var target=owner.server.getPlayerList().getPlayer(chain.getUUID("target"));
                if(target!=null&&restored.contains(target.getUUID())&&WanghunRole.activeTarget(target)){
                    data.chain=new WanghunRoleData.Chain(target,chain,shift);if(data.chain.bound)data.chain.restrictions.reassert(target,false);
                }}
            var pulls=lifecycle.getList("pulls",10);
            for(int i=0;i<pulls.size();i++){var p=pulls.getCompound(i);var target=owner.server.getPlayerList().getPlayer(p.getUUID("target"));
                if(target==null||!restored.contains(target.getUUID())||!WanghunRole.activeTarget(target))continue;
                var restriction=new WanghunRestrictions();restriction.readSnapshot(p.getCompound("restrictions"),shift);restriction.reassert(target,false);
                data.pulls.add(new WanghunRoleData.Pull(target.getUUID(),SREGameWorldComponent.KEY.get(target.level()).getRole(target),point(p.getCompound("origin")),point(p),p.getLong("end")+shift,restriction));
            }
            var impales=lifecycle.getList("impales",10);
            for(int i=0;i<impales.size();i++){var p=impales.getCompound(i);var target=owner.server.getPlayerList().getPlayer(p.getUUID("target"));
                if(target==null||!restored.contains(target.getUUID())||!WanghunRole.activeTarget(target))continue;
                var restriction=new WanghunRestrictions();restriction.readSnapshot(p.getCompound("restrictions"),shift);restriction.reassert(target,false);
                data.impales.add(new WanghunInteractions.Impale(target.getUUID(),SREGameWorldComponent.KEY.get(target.level()).getRole(target),point(p),p.getLong("end")+shift,restriction));
            }
            restoreStamped(owner,tag,restored,lookup);
            ((org.agmas.noellesroles.mixin.roles.wanghun.WanghunKillCountsAccessor)SREGameWorldComponent.KEY.get(owner.level()))
                    .wanghun$killCounts().put(owner.getUUID(),tag.getInt("ordinaryKills"));
            data.reapplyAfterRewind(tag,shift);WraithStashManager.tick(data);
        }catch(RuntimeException|LinkageError error){
            data.restoring=false;data.finish(false,true);throw error;
        }finally{data.restoring=false;}
    }
    private static void removeStamped(ServerPlayer owner){
        for(var player:owner.server.getPlayerList().getPlayers()){
            if(player==owner)continue;
            for(int slot=0;slot<player.getInventory().getContainerSize();slot++)if(owned(player.getInventory().getItem(slot),owner.getUUID()))player.getInventory().setItem(slot,ItemStack.EMPTY);
            if(owned(player.containerMenu.getCarried(),owner.getUUID()))player.containerMenu.setCarried(ItemStack.EMPTY);
            player.containerMenu.broadcastChanges();
        }
        for(var level:owner.server.getAllLevels())for(var entity:level.getAllEntities())if(entity instanceof ItemEntity item&&owned(item.getItem(),owner.getUUID()))item.discard();
    }
    private static void restoreStamped(ServerPlayer owner,CompoundTag tag,java.util.Set<UUID> restored,HolderLookup.Provider lookup){
        var held=tag.getList("spatHeld",10);
        for(int i=0;i<held.size();i++){
            var h=held.getCompound(i);UUID id=h.getUUID("holder");if(restored.contains(id)||id.equals(owner.getUUID()))continue;
            var player=owner.server.getPlayerList().getPlayer(id);if(player==null)continue;
            var stack=ItemStack.parseOptional(lookup,h.getCompound("stack"));int slot=h.getInt("slot");
            if(slot>=0&&slot<player.getInventory().getContainerSize()&&player.getInventory().getItem(slot).isEmpty())player.getInventory().setItem(slot,stack);
            else if(!player.getInventory().add(stack))player.drop(stack,false);
        }
        var items=tag.getList("spatItems",10);
        for(int i=0;i<items.size();i++){
            var saved=items.getCompound(i).copy();var level=owner.server.getLevel(ResourceKey.create(Registries.DIMENSION,ResourceLocation.parse(saved.getString("dimension"))));
            if(level==null)continue;saved.putString("id","minecraft:item");
            EntityType.loadEntityRecursive(saved,level,entity->{level.addFreshEntity(entity);return entity;});
        }
    }
}
