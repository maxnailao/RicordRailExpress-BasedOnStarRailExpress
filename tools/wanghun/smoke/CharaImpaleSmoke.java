package org.agmas.noellesroles.smoke;

import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaRole;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaRoleData;
import org.agmas.noellesroles.game.roles.neutral.wanghun.*;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import java.util.List;

/** 验证仅有虚拟生命的 Chara 使用虫洞扣血，其余形态继续原击杀流程。 */
public final class CharaImpaleSmoke {
    private static int ticks;
    private static void check(boolean ok,String text){if(!ok)throw new AssertionError(text);System.out.println("WANGHUN_CHARA_IMPALE_ASSERT_PASS "+text);}
    private static void state(ServerPlayer target,int level,int hp){
        var data=RoleData.getNullable(CharaRoleData.class,target);var tag=new CompoundTag();
        data.writeToSyncNbt(tag,target.registryAccess());tag.putInt("lv",level);tag.putInt("hp",hp);tag.putInt("maxHp",80);
        data.readFromSyncNbt(tag,target.registryAccess());
    }
    private static void aim(ServerPlayer owner,ServerPlayer target){
        var d=target.getBoundingBox().getCenter().subtract(owner.getEyePosition());
        owner.setYRot((float)Math.toDegrees(Math.atan2(-d.x,d.z)));owner.setXRot((float)-Math.toDegrees(Math.atan2(d.y,Math.hypot(d.x,d.z))));
    }
    private static void startChain(ServerPlayer owner,ServerPlayer target){
        var data=WanghunRole.data(owner);data.markReady=0;
        check(data.mark(target),"Chara mark accepted");data.chainReady=0;aim(owner,target);check(data.startChain(),"aimed Chara chain accepted");
    }
    public static void tick(Minecraft mc,ServerPlayer owner,List<ServerPlayer> bots){
        ticks++;var target=bots.get(2);
        if(ticks==1){
            io.wifi.starrailexpress.event.OnPlayerDeathWithKiller.FINAL_EVENT.register((victim,killer,reason)->{
                if(victim==target&&killer==owner&&CharaRole.fallen(target)){
                    var current=WanghunRole.data(owner);
                    check(current.publicState().getList("visualImpales",10).isEmpty()&&!WraithStashManager.isStashed(target),
                            "lethal death callbacks never restart impale or create stash");
                }
            });
            for(int i=0;i<bots.size();i++)bots.get(i).teleportTo(30+i,-60,8);
            WanghunRole.data(bots.get(5)).resetRound();RoleUtils.reassignRole(bots.get(5),TMMRoles.CIVILIAN,false,false,false);
            owner.setGameMode(GameType.SURVIVAL);owner.setHealth(owner.getMaxHealth());RoleUtils.removeAllEffects(owner);
            RoleUtils.reassignRole(owner,ModRoles.WANGHUN,false,false,false);owner.teleportTo(0,-60,0);
            target.setGameMode(GameType.SURVIVAL);target.setHealth(target.getMaxHealth());RoleUtils.removeAllEffects(target);
            RoleUtils.reassignRole(target,ModRoles.CHARA,false,false,false);target.teleportTo(0,-60,2.5);state(target,2,50);
            SREArmorPlayerComponent.KEY.get(target).setArmor(3,false);
            startChain(owner,target);var data=WanghunRole.data(owner);
            check(data.chain==null&&WanghunRole.locked(target)&&CharaRole.combatHealth(target)==50,"virtual HP Chara starts impale without premature damage");
            check(data.publicState().getList("visualImpales",10).size()==1,"Chara uses existing six portal public animation state");
            data.submitKill(target,WanghunRules.Cause.CHAIN,target.position());
            check(data.publicState().getList("visualImpales",10).size()==1,"duplicate hit keeps one pending impale");
        }
        var data=WanghunRole.data(owner);
        if(ticks==25)mc.execute(()->{try{
            check(org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunImpaleEffects.age(target.getUUID())>0
                    &&org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunImpaleEffects.lastDrawn()==6,"Chara impale reaches client and draws six staggered portals");
        }catch(Throwable error){error.printStackTrace();System.out.println("WANGHUN_SMOKE_FAIL");mc.stop();}});
        if(ticks==35)check(WanghunRole.locked(target)&&CharaRole.combatHealth(target)==50,"damage waits for two second control");
        if(ticks==43){
            check(!WanghunRole.locked(target)&&WanghunRole.rawAlive(target)&&CharaRole.combatHealth(target)==40,"chain removes exactly ten virtual HP once");
            check(SREArmorPlayerComponent.KEY.get(target).getArmor()==3&&!WraithStashManager.isStashed(target)&&data.sacrificeCount==0,"Chara shields survive and living target is never sacrificed or stashed");
            data.sacrificeCount=8;check(data.summon(),"prepare trial");data.startTrial();aim(owner,target);check(data.thrust(),"trial thrust accepts virtual HP Chara");
            check(WanghunRole.locked(target)&&!WanghunRole.pulling(target),"thrust substitutes six portal control for underground pull");
        }
        if(ticks==85){
            check(CharaRole.combatHealth(target)==30&&WanghunRole.rawAlive(target)&&!WraithStashManager.isStashed(target),"thrust deducts ten virtual HP");
            data.breakShield();check(data.onBloodScytheHit(owner,target),"blood scythe accepts virtual HP Chara");
            check(WanghunRole.locked(target),"scythe starts same impale even with target shields");
        }
        if(ticks==127){
            check(CharaRole.combatHealth(target)==20&&SREArmorPlayerComponent.KEY.get(target).getArmor()==3,"scythe deducts ten HP without stripping armor");
            data.submitKill(target,WanghunRules.Cause.CHAIN,target.position());data.resetRound();
            check(!WanghunRole.locked(target)&&CharaRole.combatHealth(target)==20,"reset cancels control without HP damage");
            startChain(owner,target);state(target,1,20);
        }
        if(ticks==170){
            check(!WanghunRole.locked(target)&&WanghunRole.rawAlive(target),"losing virtual HP cancels pending special hit");
            check(data.publicState().getList("visualImpales",10).isEmpty(),"cancel clears impale state");
            startChain(owner,target);check(data.chain!=null&&!WanghunRole.locked(target),"Frisk without virtual HP follows ordinary chain rather than impale");
        }
        if(ticks==260){
            check(!WanghunRole.rawAlive(target)&&data.sacrificeCount==1,"Frisk without virtual HP dies through normal chain sacrifice");
            target.setGameMode(GameType.SURVIVAL);target.setHealth(target.getMaxHealth());RoleUtils.removeAllEffects(target);
            RoleUtils.reassignRole(target,ModRoles.CHARA,false,false,false);target.teleportTo(0,-60,2.5);state(target,2,10);
            data.resetRound();data.sacrificeCount=8;data.summon();data.startTrial();data.breakShield();
            check(data.onBloodScytheHit(owner,target),"lethal virtual HP hit starts delayed impale");
        }
        if(ticks==302){
            check(CharaRole.combatHealth(target)==0&&!WanghunRole.rawAlive(target),"ten remaining virtual HP reaches zero and really dies");
            check(!WraithStashManager.isStashed(target)&&!WanghunRole.locked(target)&&data.publicState().getList("visualImpales",10).isEmpty(),"lethal finish neither loops impale nor stashes target");
            data.resetRound();System.out.println("WANGHUN_CHARA_IMPALE_SMOKE_PASS");mc.execute(mc::stop);
        }
    }
}
