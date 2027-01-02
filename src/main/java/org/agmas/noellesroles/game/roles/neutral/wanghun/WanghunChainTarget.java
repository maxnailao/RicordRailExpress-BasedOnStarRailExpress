package org.agmas.noellesroles.game.roles.neutral.wanghun;

import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.game.roles.neutral.chara.GunTarget;
import java.util.UUID;

/** 技能锁链的可攻击区域。无移动碰撞、无伤害，只接受经武器入口确认的刀枪命中。 */
public final class WanghunChainTarget extends Entity implements GunTarget {
    public static final EntityType<WanghunChainTarget> TYPE=Registry.register(BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("wanghun_chain_target"),EntityType.Builder.<WanghunChainTarget>of(WanghunChainTarget::new,MobCategory.MISC)
                    .sized(.24F,.78F).clientTrackingRange(64).updateInterval(10).noSave().noSummon().build("noellesroles:wanghun_chain_target"));
    private UUID owner;
    private long chainStart;
    public WanghunChainTarget(EntityType<?> type,Level level){super(type,level);noPhysics=true;setNoGravity(true);}
    public static void init(){}
    public static WanghunChainTarget create(WanghunRoleData data,int side){
        var entity=new WanghunChainTarget(TYPE,data.getPlayer().level());
        entity.owner=data.getPlayer().getUUID();entity.chainStart=data.chain.start;
        Vec3 at=data.chain.anchor.add(side*.38,.16,0);entity.setPos(at.x,at.y,at.z);
        ((net.minecraft.server.level.ServerLevel)entity.level()).addFreshEntity(entity);return entity;
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder){}
    @Override protected void readAdditionalSaveData(CompoundTag tag){}
    @Override protected void addAdditionalSaveData(CompoundTag tag){}
    @Override public boolean isPickable(){return !isRemoved();}
    @Override public boolean isPushable(){return false;}
    @Override public boolean canBeCollidedWith(){return false;}
    @Override public void tick(){
        super.tick();
        if(!level().isClientSide){var data=data();if(data==null||!WanghunRules.canInterrupt(level().getGameTime()-chainStart))discard();}
    }
    private WanghunRoleData data(){
        if(!(level() instanceof net.minecraft.server.level.ServerLevel level)||owner==null)return null;
        var data=WanghunRole.data(level.getServer().getPlayerList().getPlayer(owner));
        return data!=null&&data.chain!=null&&data.chain.start==chainStart?data:null;
    }
    public boolean hit(ServerPlayer attacker,boolean gun){
        var data=data();
        if(data==null||!WanghunRules.canInterrupt(level().getGameTime()-chainStart)||!WanghunRole.canAct(attacker)
                ||attacker.level()!=level()||attacker.getUUID().equals(owner)||attacker.getUUID().equals(data.chain.target)
                ||attacker.hasEffect(ModEffects.MOVE_BANED)||attacker.hasEffect(ModEffects.SKILL_BANED))return false;
        var stack=attacker.getMainHandItem();
        if(gun?!WanghunRole.realGun(stack):!(stack.getItem() instanceof KnifeItem)
                ||stack.getItem() instanceof org.agmas.noellesroles.content.item.FakeKnifeItem)return false;
        double range=gun?200:3;
        Vec3 eye=attacker.getEyePosition(),end=eye.add(attacker.getLookAngle().scale(range));
        var block=level().clip(new ClipContext(eye,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,attacker));
        var hit=getBoundingBox().inflate(.015).clip(eye,block.getLocation());
        if(hit.isEmpty())return false;
        double distance=hit.get().distanceToSqr(eye);
        for(var player:((net.minecraft.server.level.ServerLevel)level()).players())if(player!=attacker&&WanghunRole.activeTarget(player)){
            var nearer=player.getBoundingBox().clip(eye,hit.get());
            if(nearer.isPresent()&&nearer.get().distanceToSqr(eye)+.001<distance)return false;
        }
        var role=SREGameWorldComponent.KEY.get(level()).getRole(attacker);
        if(!gun&&(attacker.getCooldowns().isOnCooldown(stack.getItem())||role!=null&&!role.onUseKnife(attacker)))return false;
        data.cancelChain();WanghunRole.record((ServerPlayer)data.getPlayer(),"rescue",attacker.getDisplayName());
        return true;
    }
    @Override public boolean shotByGun(ServerPlayer shooter){
        var stack=shooter.getMainHandItem();
        if(org.agmas.noellesroles.content.item.DesperadoGunItem.isDerringerWeapon(stack)&&stack.getOrDefault(SREDataComponentTypes.USED,false))return false;
        boolean hit=hit(shooter,true);
        if(hit&&org.agmas.noellesroles.content.item.DesperadoGunItem.isDerringerWeapon(stack)&&!shooter.isCreative())stack.set(SREDataComponentTypes.USED,true);
        return hit;
    }
}
