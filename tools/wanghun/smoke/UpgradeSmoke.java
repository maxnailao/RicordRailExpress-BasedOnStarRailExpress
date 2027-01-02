package org.agmas.noellesroles.smoke;

import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.api.time.*;
import org.agmas.noellesroles.game.roles.neutral.wanghun.*;
import org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunMusic;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import java.util.List;

/** 四项补完的隔离客户端和服务端集成回归，不进入发布文件。 */
public final class UpgradeSmoke {
    private static int tick;
    private static TimeRewindSnapshot baseline,bound,trial,pull,stashedPlayer;
    private static long chainAge,remaining;
    private static ItemStack gun,knife;
    private static boolean smoothCompleted;
    private static void check(boolean pass,String name){if(!pass)throw new AssertionError(name);System.out.println("WANGHUN_UPGRADE_ASSERT_PASS "+name);}
    private static void at(ServerPlayer p,double x,double z){p.teleportTo(x,-60,z);p.setYRot(0);p.setXRot(0);}
    private static void restore(ServerPlayer owner,TimeRewindSnapshot snapshot){var result=TimeRewind.restore(owner,snapshot);check(result.isSuccess(),"rewind result "+result.failures());}
    private static void aim(ServerPlayer p,Vec3 target){Vec3 d=target.subtract(p.getEyePosition());p.setYRot((float)Math.toDegrees(Math.atan2(-d.x,d.z)));p.setXRot((float)-Math.toDegrees(Math.atan2(d.y,Math.sqrt(d.x*d.x+d.z*d.z))));}
    private static net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.Context context(ServerPlayer player){
        return (net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.Context)java.lang.reflect.Proxy.newProxyInstance(UpgradeSmoke.class.getClassLoader(),new Class[]{net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.Context.class},
                (proxy,method,args)->method.getName().equals("player")?player:method.getName().equals("server")?player.server:null);
    }
    private static boolean chain(ServerPlayer owner,WanghunRoleData data) { if(data.mark!=null){var target=owner.server.getPlayerList().getPlayer(data.mark);if(target!=null){var d=target.getBoundingBox().getCenter().subtract(owner.getEyePosition());owner.setYRot((float)Math.toDegrees(Math.atan2(-d.x,d.z)));owner.setXRot((float)-Math.toDegrees(Math.atan2(d.y,Math.sqrt(d.x*d.x+d.z*d.z))));}} return data.startChain(); }
    public static void tick(Minecraft client,ServerPlayer owner,List<ServerPlayer> bots){
        if(tick>=210){UiSmoke.tick(client,owner,bots);return;}
        tick++;var data=WanghunRole.data(owner);var level=owner.serverLevel();var game=SREGameWorldComponent.KEY.get(level);
        if(tick==1){
            game.setGameStatus(SREGameWorldComponent.GameStatus.ACTIVE);game.isSkillAvailable=true;SREGameRoundEndComponent.KEY.get(level).CustomWinnerID="";
            data.resetRound();owner.setGameMode(GameType.SURVIVAL);owner.setHealth(owner.getMaxHealth());RoleUtils.removeAllEffects(owner);org.agmas.noellesroles.component.DeathPenaltyComponent.KEY.get(owner).init();at(owner,0,0);
            for(int i=0;i<bots.size();i++){var p=bots.get(i);p.setGameMode(GameType.SURVIVAL);p.setHealth(p.getMaxHealth());at(p,12+i,5);RoleUtils.removeAllEffects(p);org.agmas.noellesroles.component.DeathPenaltyComponent.KEY.get(p).init();}
            knife=BuiltInRegistries.ITEM.stream().filter(i->i instanceof io.wifi.starrailexpress.content.item.KnifeItem&&!(i instanceof org.agmas.noellesroles.content.item.FakeKnifeItem)).map(ItemStack::new).findFirst().orElseThrow();
            gun=BuiltInRegistries.ITEM.stream().map(ItemStack::new).filter(WanghunRole::realGun).findFirst().orElseThrow();gun.set(DataComponents.CUSTOM_NAME,Component.literal("Rewind provenance test"));
            for(var entity:level.getAllEntities())if(entity instanceof ItemEntity)entity.discard();
            at(bots.get(0),0,2.5);check(data.mark(bots.get(0)),"upgrade initial mark");data.chainReady=0;check(chain(owner,data),"upgrade initial chain");
        }
        if(tick==10){
            bound=TimeRewind.capture(owner);chainAge=level.getGameTime()-data.chain.start;check(data.chain.bound,"capture bound chain");
            data.cancelChain();
        }
        if(tick==15){restore(owner,bound);check(data.chain!=null&&data.chain.bound,"rewind restores bound chain");check(level.getGameTime()-data.chain.start==chainAge,"chain elapsed rebased");check(bots.get(0).hasEffect(ModEffects.MOVE_BANED),"rewind restores victim controls");}
        if(tick==18){
            var targets=level.getEntitiesOfClass(WanghunChainTarget.class,owner.getBoundingBox().inflate(8));check(targets.size()==2,"two chain hit areas restored");
            check(!targets.getFirst().hit(owner,false),"owner cannot hit own chains");
            bots.get(0).getInventory().setItem(0,knife.copy());check(!targets.getFirst().hit(bots.get(0),false),"victim cannot self rescue via hit area");
            var rescuer=bots.get(1);at(rescuer,-2,2.5);rescuer.getInventory().setItem(0,knife.copy());rescuer.getInventory().selected=0;aim(rescuer,targets.getFirst().getBoundingBox().getCenter());
            new io.wifi.starrailexpress.network.original.KnifeStabPayload.Receiver().receive(new io.wifi.starrailexpress.network.original.KnifeStabPayload(targets.getFirst().getId()),context(rescuer));
            check(data.chain==null&&WanghunRole.rawAlive(bots.get(0)),"real knife packet rescues by chain hit area without damage");
        }
        if(tick==19){data.chainReady=0;check(chain(owner,data),"prepare gun chain rescue");}
        if(tick==24){
            var targets=level.getEntitiesOfClass(WanghunChainTarget.class,owner.getBoundingBox().inflate(8));
            var rescuer=bots.get(1);rescuer.getCooldowns().removeCooldown(knife.getItem());rescuer.getInventory().setItem(0,gun.copy());aim(rescuer,targets.getFirst().getBoundingBox().getCenter());
            new io.wifi.starrailexpress.network.original.GunShootPayload.Receiver().receive(new io.wifi.starrailexpress.network.original.GunShootPayload(targets.getFirst().getId()),context(rescuer));
            check(data.chain==null&&WanghunRole.rawAlive(bots.get(0)),"real gun packet rescues by chain hit area");
        }
        if(tick==27){
            bots.get(2).getInventory().setItem(0,gun.copy());baseline=TimeRewind.capture(owner);
            check(data.submitKill(bots.get(2),WanghunRules.Cause.CHAIN,bots.get(2).position()),"permanent sacrifice accepted");
            check(data.statistics.get("permanent")==1,"permanent classified separately");
            var sacrifice=io.wifi.starrailexpress.SRE.REPLAY_MANAGER.getTimelineEvents(true).getLast();
            check(sacrifice.hidden(),"phase-one sacrifice replay is hidden from public messages");
            check(io.wifi.starrailexpress.SRE.REPLAY_MANAGER.getTimelineEvents(false).stream().noneMatch(e->e.id().equals(sacrifice.id())),
                    "phase-one sacrifice remains internal while statistics survive");
        }
        if(tick==61){
            var items=level.getEntitiesOfClass(ItemEntity.class,owner.getBoundingBox().inflate(50));var drop=items.stream().filter(i->ItemStack.isSameItemSameComponents(WanghunRewind.unstamp(i.getItem()),gun)).findFirst().orElseThrow();
            bots.get(3).getInventory().setItem(0,drop.getItem().copy());drop.discard();restore(owner,baseline);
            check(WanghunRole.rawAlive(bots.get(2)),"rewind revives phase-one victim to captured life");
            check(ItemStack.isSameItemSameComponents(bots.get(2).getInventory().getItem(0),gun),"rewind restores original gun components");
            check(bots.get(3).getInventory().getItem(0).isEmpty(),"rewind removes picked-up future gun");
            check(data.statistics.get("permanent")==0,"rewind rolls back counters");
        }
        if(tick==65){
            data.sacrificeCount=8;data.summon();data.startTrial();
            bots.get(4).getInventory().setItem(0,gun.copy());data.submitKill(bots.get(4),WanghunRules.Cause.CHAIN,bots.get(4).position());
        }
        if(tick==69){trial=TimeRewind.capture(owner);remaining=data.trialEnd-level.getGameTime();check(data.stashed.containsKey(bots.get(4).getUUID()),"capture stashed player and pending gun");}
        if(tick==71){
            // 确定性复现镜头惩罚的周期刷新，原版合并会修改无限限制的粒子标志。
            var target=bots.get(4);
            for(var effect:List.of(ModEffects.MOVE_BANED,ModEffects.USED_BANED))
                target.addEffect(new net.minecraft.world.effect.MobEffectInstance(effect,40,0,false,true,false));
            check(target.getEffect(ModEffects.MOVE_BANED).isInfiniteDuration()&&target.getEffect(ModEffects.MOVE_BANED).isVisible(),"camera penalty refresh changes stash marker visibility");
            stashedPlayer=TimeRewind.capture(target);restore(target,stashedPlayer);
            check(target.isSpectator()&&target.getCamera()==owner&&WraithStashManager.isStashed(target),"individual rewind preserves current stash camera");
        }
        if(tick==83)client.execute(()->{check(WanghunMusic.requested(),"trial requests original music");check(WanghunMusic.offsetTicks()>=0,"music has server tick offset");});
        if(tick==100){
            data.breakShield();data.onBloodScytheHit(owner,bots.get(6));restore(owner,trial);
            check(data.phase==WanghunRules.Phase.TRIAL&&!data.shieldBroken,"rewind restores trial before shield break");
            check(data.trialEnd-level.getGameTime()==remaining,"trial remaining time rebased");
            check(SREArmorPlayerComponent.KEY.get(owner).getPermanentArmor()==1,"rewind restores trial shield");
            check(WraithStashManager.isStashed(bots.get(4))&&bots.get(4).getCamera()==owner,"rewind restores stash and camera");
            check(WanghunRole.rawAlive(bots.get(6))&&!WraithStashManager.isStashed(bots.get(6)),"future scythe victim released to captured state");
            check(level.getEntitiesOfClass(ItemEntity.class,owner.getBoundingBox().inflate(50)).stream().noneMatch(i->ItemStack.isSameItemSameComponents(WanghunRewind.unstamp(i.getItem()),gun)),"rewind removes future spat ground gun");
            check(data.statistics.get("stash_chain")==1&&data.statistics.get("stash_scythe")==0,"stash categories rewind independently");
        }
        if(tick==130){
            check(level.getEntitiesOfClass(ItemEntity.class,owner.getBoundingBox().inflate(50)).stream().filter(i->ItemStack.isSameItemSameComponents(WanghunRewind.unstamp(i.getItem()),gun)).count()==1,"restored gun timer spits exactly once");
            for(int i=0;i<bots.size();i++)if(WanghunRole.activeTarget(bots.get(i)))at(bots.get(i),12+i,5);
            at(owner,0,0);at(bots.get(7),0,2.5);check(WanghunRole.aim(owner,20)==bots.get(7),"thrust rewind target selected");check(data.thrust(),"prepare active thrust rewind");
        }
        if(tick==133)pull=TimeRewind.capture(owner);
        if(tick==150){restore(owner,pull);check(data.isPulling(bots.get(7).getUUID()),"rewind restores active thrust pull");}
        if(tick==165){
            check(WraithStashManager.isStashed(bots.get(7)),"restored thrust completes into stash");
            check(TimeRewind.smoothRewind(owner,trial).duration(8).onComplete(result->{check(result.isSuccess(),"smooth rewind completes");smoothCompleted=true;}).start(),"smooth rewind starts");
        }
        if(tick==179){check(smoothCompleted&&data.phase==WanghunRules.Phase.TRIAL,"smooth playback preserves trial");data.trialEnd=level.getGameTime();data.resolve();check(data.timeoutDefeated,"prepare terminal timeout");}
        if(tick==187){
            var result=TimeRewind.restore(owner,trial);check(!result.isSuccess()&&owner.isSpectator()&&!data.won,"timeout cannot be bypassed by full rewind API");
            check(!SREGameTimeComponent.KEY.get(level).isTimeFrozen()&&data.stashed.isEmpty(),"failed trial leaves no freeze or stash");
            client.execute(()->check(!WanghunMusic.requested(),"trial failure stops music"));
            check(data.statistics.get("timeout")==1&&data.statistics.get("release")>=1,"timeout and releases have distinct counters");
        }
        if(tick==190){restore(bots.get(4),stashedPlayer);check(!bots.get(4).isSpectator()&&bots.get(4).getCamera()==bots.get(4)&&!bots.get(4).hasEffect(ModEffects.MOVE_BANED)&&!bots.get(4).hasEffect(ModEffects.USED_BANED)&&!bots.get(4).hasEffect(ModEffects.SKILL_BANED)&&!bots.get(4).hasEffect(ModEffects.CHAT_BAN),"expired stash snapshot cannot leave ghost spectator or controls [mode="+bots.get(4).gameMode.getGameModeForPlayer()+",camera="+bots.get(4).getCamera().getUUID()+",effects="+bots.get(4).getActiveEffects()+"]");}
        if(tick==198){
            var restricted=bots.get(8);var restrictions=new WanghunRestrictions();
            restrictions.apply(restricted,false);
            restricted.addEffect(new net.minecraft.world.effect.MobEffectInstance(ModEffects.MOVE_BANED,200,1,false,true,true));
            restrictions.restore(restricted,false);
            check(restricted.hasEffect(ModEffects.MOVE_BANED)&&restricted.getEffect(ModEffects.MOVE_BANED).getAmplifier()==1,"stash cleanup preserves stronger external control");
            restricted.removeEffect(ModEffects.MOVE_BANED);
            var statistics=data.statistics;
            check(statistics.mvpContribution()==0,"failed temporary kills give no MVP kill contribution");
            statistics.add("victory");check(statistics.mvpContribution()>0,"successful clear counts confirmed temporary victims for MVP");
            var snapshot=statistics.snapshot();statistics.restore(snapshot);check(statistics.snapshot().equals(snapshot),"statistics snapshot roundtrip");
            var entries=List.of(new io.wifi.starrailexpress.network.original.RoundSettlementSnapshotPayload.PlayerEntry(owner.getUUID(),"test",WanghunRole.ID.toString(),3,true,false,false,0,0));
            var packet=new io.wifi.starrailexpress.network.original.RoundSettlementSnapshotPayload("","",10,0,"wanghun",0,"",java.util.Optional.of(owner.getUUID()),entries,List.of(),List.of());
            var decorated=WanghunStatistics.decorate(owner,packet);check(decorated.awards().size()==1&&!decorated.timeline().isEmpty(),"settlement includes classified award and timeline");
            var candidate=new io.wifi.starrailexpress.stats.MvpRecorder.Candidate(owner.getUUID(),WanghunRole.ID.toString(),true,false,0,0);
            check(candidate.score()==statistics.mvpContribution(),"existing MVP candidate uses classified contribution");
            game.setGameMode(new SREMurderGameMode(io.wifi.starrailexpress.api.SREGameModes.MURDER_ID){
                @Override public boolean enforcesPlayAreaElimination(){return false;}
                @Override public void tickServerGameLoop(net.minecraft.server.level.ServerLevel l,SREGameWorldComponent c){}
                @Override public boolean shouldRecordPlayerStats(){return true;}
            });
            int before=WanghunStatistics.lifetime(owner).getInt("timeout");statistics.commit(owner);statistics.commit(owner);
            check(WanghunStatistics.lifetime(owner).getInt("timeout")==before+1,"career custom statistics commit exactly once");
            client.execute(()->client.setScreen(new org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunStatsScreen(null,owner.getUUID())));
        }
        if(tick==205){client.execute(()->net.minecraft.client.Screenshot.grab(client.gameDirectory,"15-wanghun-statistics.png",client.getMainRenderTarget(),message->{}));}
        if(tick==210){System.out.println("WANGHUN_UPGRADE_SMOKE_PASS");}
    }
}
