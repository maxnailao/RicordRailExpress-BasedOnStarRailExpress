package org.agmas.noellesroles.smoke;

import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.api.time.*;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.neutral.wanghun.*;
import org.agmas.noellesroles.game.roles.neutral.thousand_faces.ThousandFacesPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.neutral.AmonRoleData;
import org.agmas.noellesroles.utils.RoleUtils;
import java.util.List;

/** 刀枪包、指令赋职、特殊免死与控制回溯的专项集成测试，不进入发布包。 */
public final class InteropSmoke {
    private static int tick;
    private static ItemStack knifeBefore;
    private static TimeRewindSnapshot controlled, ownerControlled;
    private static boolean sawChat, sawTitle;
    private static boolean oldPunishment;
    private static boolean continuousImpale;
    private static long previousImpaleTick=-1;
    private static double previousImpaleAge=-1;
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);System.out.println("WANGHUN_INTEROP_ASSERT_PASS "+name);}
    private static void at(ServerPlayer p,double x,double z){p.teleportTo(x,-60,z);p.setYRot(0);p.setXRot(0);}
    private static void aim(ServerPlayer p,ServerPlayer target){Vec3 d=target.getBoundingBox().getCenter().subtract(p.getEyePosition());p.setYRot((float)Math.toDegrees(Math.atan2(-d.x,d.z)));p.setXRot((float)-Math.toDegrees(Math.atan2(d.y,Math.hypot(d.x,d.z))));}
    private static net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.Context context(ServerPlayer p){
        return (net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.Context)java.lang.reflect.Proxy.newProxyInstance(InteropSmoke.class.getClassLoader(),new Class[]{net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.Context.class},
                (proxy,method,args)->method.getName().equals("player")?p:method.getName().equals("server")?p.server:null);
    }
    private static void fire(ServerPlayer p,net.minecraft.world.entity.Entity target){new io.wifi.starrailexpress.network.original.GunShootPayload.Receiver().receive(new io.wifi.starrailexpress.network.original.GunShootPayload(target.getId()),context(p));}
    private static void prepareChain(ServerPlayer owner,ServerPlayer target){var data=WanghunRole.data(owner);data.markReady=0;data.clearMark();check(data.mark(target),"prepare rescue mark");data.chainReady=0;aim(owner,target);check(data.startChain(),"prepare aimed chain");}
    private static void client(Minecraft mc,Runnable task){mc.execute(()->{try{task.run();}catch(Throwable e){e.printStackTrace();System.out.println("WANGHUN_SMOKE_FAIL");mc.stop();}});}
    public static void tick(Minecraft mc,ServerPlayer owner,List<ServerPlayer> bots){
        tick++;var level=owner.serverLevel();var game=SREGameWorldComponent.KEY.get(level);var data=WanghunRole.data(owner);var victim=bots.get(0);var rescuer=bots.get(1);
        if(tick==1){
            net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.AFTER_TRANSLUCENT.register(context->{
                double age=org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunImpaleEffects.age(victim.getUUID());long now=context.world().getGameTime();
                if(age>1&&age<39&&previousImpaleTick==now&&age>previousImpaleAge+.0001)continuousImpale=true;previousImpaleTick=now;previousImpaleAge=age;
            });
            for(int i=0;i<bots.size();i++){var p=bots.get(i);p.setGameMode(GameType.SURVIVAL);p.setHealth(p.getMaxHealth());RoleUtils.removeAllEffects(p);at(p,15+i,8);}
            owner.setGameMode(GameType.SURVIVAL);at(owner,0,0);
            game.setGameStatus(SREGameWorldComponent.GameStatus.STARTING);
            RoleUtils.reassignRole(owner,TMMRoles.CIVILIAN,false,false,false);
            owner.server.getCommands().performPrefixedCommand(owner.server.createCommandSourceStack(),"changeRole "+owner.getScoreboardName()+" noellesroles:wanghun false false");
            check(game.isRole(owner,ModRoles.WANGHUN),"real changeRole command assigns wanghun");
            check(ModRoles.WANGHUN.getOpposingRoles().contains(ModRoles.PELICAN)&&ModRoles.PELICAN.getOpposingRoles().contains(ModRoles.WANGHUN),"pelican and wanghun mutually excluded");
        }
        if(tick==8){
            check(data!=null&&data.phase==WanghunRules.Phase.PHASE_ONE,"starting assignment survives world ticks");
            game.setGameStatus(SREGameWorldComponent.GameStatus.ACTIVE);game.isSkillAvailable=true;
            at(victim,0,2.5);at(rescuer,-2,2.5);prepareChain(owner,victim);
        }
        if(tick==15){
            check(data.chain.bound,"chain bound before real rescue packet");
            rescuer.getInventory().selected=0;rescuer.getInventory().setItem(0,TMMItems.REVOLVER.getDefaultInstance());rescuer.getCooldowns().removeCooldown(TMMItems.REVOLVER);SREPlayerMoodComponent.KEY.get(rescuer).setMood(1);aim(rescuer,victim);fire(rescuer,victim);
            check(data.chain==null&&WanghunRole.rawAlive(victim),"gun aimed at bound player rescues without killing");
            check(rescuer.getCooldowns().isOnCooldown(TMMItems.REVOLVER),"rescue gun retains normal cooldown");
        }
        if(tick==18){
            check(WanghunRole.rawAlive(rescuer)&&rescuer.getMainHandItem().is(TMMItems.REVOLVER)&&SREPlayerMoodComponent.KEY.get(rescuer).getMood()>.99,"gun rescue causes no drop mood loss or xiaonao");prepareChain(owner,victim);
        }
        if(tick==25){
            var knife=TMMItems.KNIFE.getDefaultInstance();knife.set(DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Rescue durability sentinel"));rescuer.getInventory().setItem(0,knife);knifeBefore=knife.copy();rescuer.getCooldowns().removeCooldown(knife.getItem());aim(rescuer,victim);
            new io.wifi.starrailexpress.network.original.KnifeStabPayload.Receiver().receive(new io.wifi.starrailexpress.network.original.KnifeStabPayload(victim.getId()),context(rescuer));
            check(data.chain==null&&WanghunRole.rawAlive(victim),"real knife packet hitting victim rescues");
            check(ItemStack.matches(rescuer.getMainHandItem(),knifeBefore),"knife rescue preserves count durability and components");
            check(Math.abs(rescuer.getCooldowns().getCooldownPercent(knife.getItem(),0)-1)<.001,"knife rescue begins full cooldown");
            prepareChain(owner,victim);
        }
        if(tick==33){
            aim(rescuer,victim);new io.wifi.starrailexpress.network.original.KnifeStabPayload.Receiver().receive(new io.wifi.starrailexpress.network.original.KnifeStabPayload(victim.getId()),context(rescuer));
            check(data.chain!=null,"knife cooldown rejects another rescue");data.cancelChain();
            data.chainReady=0;owner.setYRot(180);check(!data.startChain()&&data.chainReady==0,"chain requires aimed character and consumes no cooldown on miss");
            data.markReady=0;RoleUtils.changeRoleSilently(bots.get(2),ModRoles.CHARA);at(bots.get(2),1,3);
            check(data.mark(bots.get(2)) && bots.get(2).getUUID().equals(data.mark)
                    && data.chainReady == owner.level().getGameTime() + WanghunRules.CHAIN_CD, "Frisk takes a normal mark and chain cooldown");
            data.sacrificeCount=8;check(data.summon(),"summoning begins");data.markReady=data.chainReady=0;
            check(!data.mark(victim)&&!data.startChain()&&!data.thrust()&&data.selectableSlots().isEmpty(),"all skills blocked in summoning");
            data.resetRound();RoleUtils.changeRoleSilently(bots.get(2),TMMRoles.CIVILIAN);at(bots.get(2),17,8);
            RoleUtils.changeRoleSilently(victim,TMMRoles.LOOSE_END);SREArmorPlayerComponent.KEY.get(victim).setArmor(3,false);prepareChain(owner,victim);
            check(data.chain==null&&WanghunRole.locked(victim)&&WanghunRole.rawAlive(victim),"loose end chain starts nonlethal control immediately");
            at(owner,0,-3);owner.setXRot(8);
            controlled=TimeRewind.capture(victim);ownerControlled=TimeRewind.capture(owner);
        }
        if(tick==63)client(mc,()->mc.options.hideGui=true);
        if(tick==67)client(mc,()->mc.options.hideGui=false);
        if(tick==65)check(WanghunRole.locked(victim)&&SREArmorPlayerComponent.KEY.get(victim).getArmor()==3&&!WraithStashManager.isStashed(victim),"loose end stays controlled and alive before two seconds");
        if(tick==65)client(mc,()->{
            check(org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunImpaleEffects.count()==1
                    &&org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunImpaleEffects.lastDrawn()==6,"real impale event renders six portals on observer client");
            check(continuousImpale,"impale advances across frames within one long-world server tick");
            net.minecraft.client.Screenshot.grab(mc.gameDirectory,"33-wanghun-spiral-impale.png",mc.getMainRenderTarget(),message->{});
        });
        if(tick==75)client(mc,()->check(org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunImpaleEffects.hit(victim.getUUID()),"server shield hit reaches client shatter animation"));
        if(tick==74){
            check(!WanghunRole.locked(victim)&&WanghunRole.rawAlive(victim)&&SREArmorPlayerComponent.KEY.get(victim).getArmor()==2&&data.sacrificeCount==0,"two seconds removes exactly one shield without death or sacrifice");
            check(TimeRewind.restore(victim,controlled).isSuccess(),"individual control snapshot restores");
            check(!victim.hasEffect(ModEffects.MOVE_BANED)&&!victim.hasEffect(ModEffects.SKILL_BANED),"expired individual snapshot cannot leave permanent control");
        }
        if(tick==76){
            check(TimeRewind.restore(owner,ownerControlled).isSuccess(),"owner rewind restores pending impale");
            check(WanghunRole.locked(victim)&&SREArmorPlayerComponent.KEY.get(victim).getArmor()==3,"owner rewind restores related shield and restriction together");
        }
        if(tick==116){
            check(!WanghunRole.locked(victim)&&WanghunRole.rawAlive(victim)&&SREArmorPlayerComponent.KEY.get(victim).getArmor()==2,"rewound impale completes once");
            SREArmorPlayerComponent.KEY.get(victim).setArmor(0,false);data.sacrificeCount=8;data.summon();data.startTrial();data.breakShield();
            check(data.onBloodScytheHit(owner,victim),"real scythe entry controls zero shield loose end");
        }
        if(tick==158){
            check(WanghunRole.rawAlive(victim)&&!WanghunRole.locked(victim)&&!WraithStashManager.isStashed(victim),"zero shield loose end survives and never stashes");
            data.submitKill(victim,WanghunRules.Cause.CHAIN,victim.position());data.resetRound();
            check(!WanghunRole.locked(victim)&&!victim.hasEffect(ModEffects.MOVE_BANED),"round reset releases active impale");
            RoleUtils.changeRoleSilently(victim,ModRoles.RAVEN);var raven=ModComponents.RAVEN.get(victim);raven.charges=1;check(raven.useAbility(),"raven enters real hunt");
            check(data.submitKill(victim,WanghunRules.Cause.CHAIN,victim.position()),"projection hit handled");
            check(!raven.isHunting()&&WanghunRole.rawAlive(victim)&&data.sacrificeCount==0,"raven projection returns living body without sacrifice");
            RoleUtils.changeRoleSilently(victim,ModRoles.AMON);
            var amon=RoleData.getNullable(AmonRoleData.class,victim);var state=new CompoundTag();amon.writeToRewindNbt(state,level.registryAccess());var hosts=new ListTag();hosts.add(StringTag.valueOf(bots.get(3).getUUID().toString()));state.put("MaturedHosts",hosts);amon.readFromRewindNbt(state,level.registryAccess());
            check(amon.canEscapeDeath(),"Amon has valid mature host");
            check(data.submitKill(victim,WanghunRules.Cause.CHAIN,victim.position()),"Amon sacrifice consumes host escape");
            check(WanghunRole.rawAlive(victim)&&!WanghunRole.rawAlive(bots.get(3))&&data.sacrificeCount==0,"Amon survives sacrifice through host");
            data.sacrificeCount=8;data.summon();data.startTrial();
            state=new CompoundTag();amon.writeToRewindNbt(state,level.registryAccess());hosts=new ListTag();hosts.add(StringTag.valueOf(bots.get(4).getUUID().toString()));state.put("MaturedHosts",hosts);amon.readFromRewindNbt(state,level.registryAccess());
            check(data.submitKill(victim,WanghunRules.Cause.CHAIN,victim.position()),"phase two Amon hit handled");
            check(WanghunRole.rawAlive(victim)&&!WanghunRole.rawAlive(bots.get(4))&&!WraithStashManager.isStashed(victim),"phase two sacrifice preserves Amon host escape");data.resetRound();
        }
        if(tick==165){
            oldPunishment=org.agmas.noellesroles.config.NoellesRolesConfig.HANDLER.instance().accidentalKillPunishment;
            org.agmas.noellesroles.config.NoellesRolesConfig.HANDLER.instance().accidentalKillPunishment=true;
            RoleUtils.changeRoleSilently(victim,ModRoles.AMON);check(data.submitKill(victim,WanghunRules.Cause.CHAIN,victim.position()),"hostless Amon hit accepted");
            check(!WanghunRole.rawAlive(victim)&&data.sacrificeCount==1,"hostless Amon dies normally");
            victim.setGameMode(GameType.SURVIVAL);victim.setHealth(victim.getMaxHealth());RoleUtils.changeRoleSilently(victim,ModRoles.THOUSAND_FACES);
            var faces=ThousandFacesPlayerComponent.KEY.get(victim);faces.disguised=true;RoleUtils.changeRole(victim,TMMRoles.CIVILIAN,false,false,false,false);faces.active=true;faces.disguised=true;faces.uses=2;faces.sync();at(victim,0,2.5);
            rescuer.getInventory().setItem(0,TMMItems.REVOLVER.getDefaultInstance());rescuer.getCooldowns().removeCooldown(TMMItems.REVOLVER);SREPlayerMoodComponent.KEY.get(rescuer).setMood(1);aim(rescuer,victim);fire(rescuer,victim);
        }
        if(tick==170){
            check(WanghunRole.rawAlive(rescuer)&&rescuer.getMainHandItem().is(TMMItems.REVOLVER)&&SREPlayerMoodComponent.KEY.get(rescuer).getMood()>.99,"shooting disguised thousand faces has no xiaonao gun drop or mood penalty");
            data.resetRound();RoleUtils.reassignRole(owner,TMMRoles.CIVILIAN,false,false,false);RoleUtils.changeRoleSilently(bots.get(5),ModRoles.WANGHUN);at(bots.get(5),0,3);at(owner,0,0);
            client(mc,()->net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.GAME.register((message,overlay)->{if(message.getString().contains("刻上烙印")||message.getString().contains("branded"))sawChat=true;}));
        }
        if(tick==175){check(WanghunRole.data(bots.get(5)).mark(owner),"client player receives mark title");}
        if(tick==180)client(mc,()->{try{var field=net.minecraft.client.gui.Gui.class.getDeclaredField("title");field.setAccessible(true);var title=(net.minecraft.network.chat.Component)field.get(mc.gui);check(title!=null&&title.getString().equals(net.minecraft.network.chat.Component.translatable("message.noellesroles.wanghun.marked").getString()),"mark arrives as vanilla title");check(!sawChat,"mark message never arrives in chat");sawTitle=true;}catch(ReflectiveOperationException e){throw new RuntimeException(e);}});
        if(tick==185)client(mc,()->ImpaleSmoke.run(mc));
        if(tick==195){
            var ordinary=bots.get(6);RoleUtils.changeRoleSilently(ordinary,TMMRoles.CIVILIAN);at(ordinary,0,2.5);
            rescuer.getInventory().setItem(0,TMMItems.REVOLVER.getDefaultInstance());rescuer.getCooldowns().removeCooldown(TMMItems.REVOLVER);aim(rescuer,ordinary);fire(rescuer,ordinary);
        }
        if(tick==200){
            check(!WanghunRole.rawAlive(rescuer),"ordinary friendly fire still triggers configured xiaonao penalty");
            org.agmas.noellesroles.config.NoellesRolesConfig.HANDLER.instance().accidentalKillPunishment=oldPunishment;
        }
        if(tick==224)check(rescuer.getCooldowns().isOnCooldown(TMMItems.KNIFE),"knife rescue still cooling at 199 ticks");
        if(tick==225)check(!rescuer.getCooldowns().isOnCooldown(TMMItems.KNIFE),"knife rescue cooldown ends at exactly 200 ticks");
        if(tick==230){check(sawTitle,"title verified on actual client");System.out.println("WANGHUN_INTEROP_SMOKE_PASS");}
        if(tick>=230)CharaImpaleSmoke.tick(mc,owner,bots);
    }
}
