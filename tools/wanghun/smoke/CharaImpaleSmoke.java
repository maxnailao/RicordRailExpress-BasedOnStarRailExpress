package org.agmas.noellesroles.smoke;

import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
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

/** 验证亡魂与 Chara 的分级链锁、二阶段六洞旋涡绞刺、镰刃重击与 Frisk 献祭流程。 */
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
            for(int i=0;i<bots.size();i++)bots.get(i).teleportTo(30+i,-60,8);
            WanghunRole.data(bots.get(5)).resetRound();RoleUtils.reassignRole(bots.get(5),TMMRoles.CIVILIAN,false,false,false);
            owner.setGameMode(GameType.SURVIVAL);owner.setHealth(owner.getMaxHealth());RoleUtils.removeAllEffects(owner);
            RoleUtils.reassignRole(owner,ModRoles.WANGHUN,false,false,false);owner.teleportTo(0,-60,0);
            target.setGameMode(GameType.SURVIVAL);target.setHealth(target.getMaxHealth());RoleUtils.removeAllEffects(target);
            RoleUtils.reassignRole(target,ModRoles.CHARA,false,false,false);target.teleportTo(0,-60,2.5);state(target,2,80);
            SREArmorPlayerComponent.KEY.get(target).setArmor(3,false);
            startChain(owner,target);var data=WanghunRole.data(owner);
            check(data.chain!=null&&CharaRole.combatHealth(target)==80,"LV2 Chara enters ordinary 62t chain with rescue window");
        }
        var data=WanghunRole.data(owner);
        if(ticks==66){
            check(data.chain==null&&WanghunRole.rawAlive(target)&&CharaRole.combatHealth(target)==20&&data.sacrificeCount==0,
                    "LV2 full-HP Chara survives phase-one chain with 75 percent damage");
            state(target,2,60);target.teleportTo(0,-60,2.5);
            data.sacrificeCount=8;check(data.summon(),"prepare trial");data.startTrial();aim(owner,target);
            check(data.thrust(),"trial thrust accepts fallen Chara");
            check(WanghunRole.locked(target)&&!WanghunRole.pulling(target),"thrust substitutes 40t six-portal impale");
            check(data.publicState().getList("visualImpales",10).size()==1,"Chara uses six-portal impale public state");
        }
        if(ticks==90)mc.execute(()->{try{
            check(org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunImpaleEffects.age(target.getUUID())>0
                    &&org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunImpaleEffects.lastDrawn()==6,
                    "Chara thrust impale reaches client and draws six staggered portals");
        }catch(Throwable error){error.printStackTrace();System.out.println("WANGHUN_SMOKE_FAIL");mc.stop();}});
        if(ticks==108){
            check(!WanghunRole.locked(target)&&WanghunRole.rawAlive(target)&&CharaRole.combatHealth(target)==20&&!WraithStashManager.isStashed(target),
                    "40t thrust impale deals 50 percent max HP without stashing surviving Chara");
            check(SREArmorPlayerComponent.KEY.get(target).getArmor()==3,"thrust impale leaves Chara armor intact");
            data.thrustReady=0;target.teleportTo(0,-60,2.5);aim(owner,target);
            check(data.thrust(),"second thrust impale starts on low-HP Chara");
        }
        if(ticks==150){
            check(WraithStashManager.isStashed(target)&&CharaRole.combatHealth(target)==1,
                    "lethal thrust impale stashes LV2 Chara with 1 HP retained");
            data.resetRound();
            check(!WraithStashManager.isStashed(target)&&WanghunRole.rawAlive(target),"reset releases stashed Chara");
            target.teleportTo(0,-60,2.5);state(target,2,60);SREArmorPlayerComponent.KEY.get(target).setArmor(0,false);
            data.sacrificeCount=8;data.summon();data.startTrial();data.breakShield();
            check(data.onBloodScytheHit(owner,target),"blood scythe deals heavy weapon damage to LV2 Chara");
            check(WanghunRole.rawAlive(target)&&!WraithStashManager.isStashed(target)&&CharaRole.combatHealth(target)==16,
                    "non-lethal blood scythe deals 18 plus 32 percent max HP");
        }
        if(ticks==180){
            target.teleportTo(0,-60,2.5);
            check(data.onBloodScytheHit(owner,target),"lethal blood scythe hit stashes LV2 Chara");
            check(WraithStashManager.isStashed(target)&&CharaRole.combatHealth(target)==1,
                    "lethal blood scythe stashes LV2 Chara with 1 HP");
            data.resetRound();target.teleportTo(0,-60,2.5);state(target,1,20);
            startChain(owner,target);
            check(data.chain!=null&&!WanghunRole.locked(target),"Frisk without Save Star enters normal chain");
        }
        if(ticks==250){
            check(!WanghunRole.rawAlive(target)&&data.sacrificeCount==1,"Frisk without Save Star dies to normal chain sacrifice");
            data.resetRound();System.out.println("WANGHUN_CHARA_IMPALE_SMOKE_PASS");mc.execute(mc::stop);
        }
    }
}
