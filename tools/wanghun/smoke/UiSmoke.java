package org.agmas.noellesroles.smoke;

import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.HudMoodRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import org.agmas.noellesroles.client.ClientAbilityHandler;
import org.agmas.noellesroles.game.roles.neutral.wanghun.*;
import org.agmas.noellesroles.game.roles.neutral.wanghun.client.*;
import org.agmas.noellesroles.utils.RoleUtils;
import java.util.List;

/** 真实输入入口、印记透视、头部图标与左下角面板的隔离客户端回归。 */
public final class UiSmoke {
    private static int tick;
    private static boolean failed;
    private static void check(boolean pass, String name) {
        if (!pass) throw new AssertionError(name);
        System.out.println("WANGHUN_UI_ASSERT_PASS " + name);
    }
    private static void client(Minecraft mc, Runnable task) {
        mc.execute(() -> {try {task.run();} catch(Throwable error) {failed=true;error.printStackTrace();System.out.println("WANGHUN_SMOKE_FAIL");mc.stop();}});
    }
    private static void screen(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), text -> {});
    }
    private static boolean chain(ServerPlayer owner,WanghunRoleData data) { if(data.mark!=null){var target=owner.server.getPlayerList().getPlayer(data.mark);if(target!=null){var d=target.getBoundingBox().getCenter().subtract(owner.getEyePosition());owner.setYRot((float)Math.toDegrees(Math.atan2(-d.x,d.z)));owner.setXRot((float)-Math.toDegrees(Math.atan2(d.y,Math.sqrt(d.x*d.x+d.z*d.z))));}} return data.startChain(); }
    public static void tick(Minecraft mc, ServerPlayer owner, List<ServerPlayer> bots) {
        if (failed) return;
        if(tick>=255){PolishSmoke.tick(mc,owner,bots);return;}
        tick++;
        var data = WanghunRole.data(owner); var level=owner.serverLevel(); var victim=bots.getFirst();
        if (tick==1) {
            SREGameWorldComponent.KEY.get(level).setGameStatus(SREGameWorldComponent.GameStatus.ACTIVE);
            SREGameRoundEndComponent.KEY.get(level).CustomWinnerID="";
            data.resetRound();
            owner.setGameMode(GameType.SURVIVAL);owner.setHealth(owner.getMaxHealth());RoleUtils.removeAllEffects(owner);
            org.agmas.noellesroles.component.DeathPenaltyComponent.KEY.get(owner).init();
            owner.teleportTo(0,-60,0);owner.setYRot(0);owner.setXRot(0);
            for(int i=0;i<bots.size();i++) {var p=bots.get(i);p.setGameMode(GameType.SURVIVAL);p.setHealth(p.getMaxHealth());RoleUtils.removeAllEffects(p);org.agmas.noellesroles.component.DeathPenaltyComponent.KEY.get(p).init();p.teleportTo(16+i,-60,5);}
            victim.teleportTo(0,-60,4);
            check(data.selectableSlots().equals(List.of(0,1)), "phase one only cycles mark and chain");
            check(!WanghunRole.selectSkill(owner,2), "server rejects locked summoning selection");
            check(!WanghunRole.selectSkill(owner,3), "server rejects trial skill in phase one");
            client(mc, () -> {mc.setScreen(null);mc.player.setYRot(0);mc.player.setXRot(0);});
        }
        if(tick==8) {
            check(data.mark(victim), "mark prepares private effect and tracking [act="+WanghunRole.canAct(owner)+",phase="+data.phase+",target="+WanghunRole.activeTarget(victim)+",distance="+owner.distanceTo(victim)+",LOS="+owner.hasLineOfSight(victim)+",ready="+data.markReady+"]");
            check(!victim.isCurrentlyGlowing(), "mark never enables global glow");
        }
        if(tick==15) client(mc, () -> {
            check(HudMoodRenderer.getMoodIconByTeam(SREClient.gameComponent.getRole(mc.player)).getPath().equals("hud/mood_wanghun"), "approved head icon resolves through existing HUD");
            check(HudMoodRenderer.getMoodTextureByTeam(SREClient.gameComponent.getRole(mc.player)).getPath().endsWith("mood_wanghun.png"), "encyclopedia resolves approved head texture");
            var target=mc.level.getPlayerByUUID(victim.getUUID());
            check(WanghunClient.markedTarget(target), "owner sees marked target without instinct");
            check(!WanghunClient.markedTarget(mc.level.getPlayerByUUID(bots.get(1).getUUID())), "unmarked player has no private tracking");
            check(SREClient.getInstinctHighlight(target)==0xCF2948, "existing outline pipeline uses blood red mark color");
            check(WanghunMarkEffects.active(), "successful mark received owner-only cast effect");
            screen(mc,"16-wanghun-private-mark.png");
        });
        if(tick==18) {
            for(int x=-1;x<=1;x++)for(int y=-60;y<=-57;y++)level.setBlockAndUpdate(new BlockPos(x,y,2),Blocks.STONE.defaultBlockState());
        }
        if(tick==25) client(mc, () -> {
            var target=mc.level.getPlayerByUUID(victim.getUUID());
            check(!mc.player.hasLineOfSight(target), "solid wall blocks direct target sight");
            check(mc.shouldEntityAppearGlowing(target), "marked player remains outlined through wall");
            mc.options.keyShift.setDown(true);
            try {ClientAbilityHandler.handler(mc);} finally {mc.options.keyShift.setDown(false);}
        });
        if(tick==34) {
            check(SREAbilityPlayerComponent.KEY.get(owner).getSelectedSkill()==1,"Shift plus ability key selects chain on server");
            check(data.chain==null&&data.mark.equals(victim.getUUID()),"switch input neither casts chain nor consumes mark");
            client(mc,()->screen(mc,"17-wanghun-hud-cooldown.png"));
        }
        if(tick==40) client(mc,()->{mc.options.keyShift.setDown(true);try {ClientAbilityHandler.handler(mc);}finally {mc.options.keyShift.setDown(false);}});
        if(tick==48) {
            check(SREAbilityPlayerComponent.KEY.get(owner).getSelectedSkill()==0,"Shift plus ability cycles back to mark");
            data.markReady=level.getGameTime();data.chainReady=level.getGameTime();data.publish();
        }
        if(tick==55) client(mc,()->{
            check(WanghunClient.cooldownText(0,true).getString().equals(net.minecraft.network.chat.Component.translatable("hud.noellesroles.wanghun.skill_ready").getString()),"zero cooldown displays skill ready");
            check(!WanghunClient.cooldownText(1,true).getString().equals(WanghunClient.cooldownText(0,true).getString()),"one remaining tick still shows cooldown");
            check(!WanghunMarkEffects.active(),"private mark animation ends on time");
            screen(mc,"18-wanghun-hud-ready.png");
        });
        if(tick==62) {
            data.clearMark();data.publish();
            for(int x=-1;x<=1;x++)for(int y=-60;y<=-57;y++)level.setBlockAndUpdate(new BlockPos(x,y,2),Blocks.AIR.defaultBlockState());
        }
        if(tick==69) client(mc,()->check(!WanghunClient.markedTarget(mc.level.getPlayerByUUID(victim.getUUID())),"cleared mark stops private tracking"));
        if(tick==72) {
            data.sacrificeCount=8;data.publish();
            check(data.selectableSlots().equals(List.of(0,1,2)),"eight sacrifices expose active summon selection");
            check(WanghunRole.selectSkill(owner,2),"server accepts unlocked summon selection");
        }
        if(tick==78) {
            check(data.summon(),"manual summoning remains playable");
            check(data.selectableSlots().isEmpty()&&!SREAbilityPlayerComponent.KEY.get(owner).canUseSkill(WanghunRole.MARK)
                    &&!SREAbilityPlayerComponent.KEY.get(owner).canUseSkill(WanghunRole.CHAIN),"summoning disables all skill slots");
            data.startTrial();check(data.selectableSlots().equals(List.of(3)),"trial only exposes chain thrust");
            check(!WanghunRole.selectSkill(owner,0),"trial cannot select mark");
            data.breakShield();check(data.selectableSlots().isEmpty(),"broken shield disables chain cycling");
        }
        if(tick==90) {data.finish(false,false);client(mc,()->{check(!WanghunClient.markedTarget(mc.level.getPlayerByUUID(victim.getUUID())),"finished role has no mark tracking");});}
        if(tick==104) {
            data.resetRound();owner.setGameMode(GameType.SURVIVAL);
            owner.teleportTo(0,-60,0);owner.setYRot(0);owner.setXRot(0);
            victim.teleportTo(4,-60,3);bots.get(1).teleportTo(0,-60,3);bots.get(2).teleportTo(2,-60,3);
            check(data.mark(victim),"initial mark for transfer regression");
        }
        if(tick==112) {
            long before=data.chainReady;
            check(!data.mark(bots.get(1))&&data.mark.equals(victim.getUUID())&&data.chainReady==before,"mark cooldown rejects transfer without changing old target or chain cooldown");
            client(mc,()->SREClient.cachedHighLightMap.put(victim.getUUID(),WanghunClient.VISION_COLOR));
        }
        if(tick==114) {
            data.markReady=level.getGameTime();SREAbilityPlayerComponent.KEY.get(owner).setSkillCooldown(WanghunRole.MARK,0);
            check(io.wifi.starrailexpress.api.RoleSkill.beginUse(owner,null,0,io.wifi.starrailexpress.api.RoleSkill.Phase.PRESS,false),"unified skill entry transfers mark to aimed player");
            check(data.mark.equals(bots.get(1).getUUID())&&!WanghunRole.marked(victim)&&WanghunRole.marked(bots.get(1)),"only new target retains demon mark");
            check(data.chainReady-level.getGameTime()==WanghunRules.CHAIN_CD&&!SREAbilityPlayerComponent.KEY.get(owner).canUseSkill(WanghunRole.CHAIN),"transfer restarts full chain cooldown in role data and skill component");
            check(!chain(owner,data),"transferred mark cannot bypass fresh chain cooldown");
        }
        if(tick==120) client(mc,()->{
            var old=mc.level.getPlayerByUUID(victim.getUUID());var next=mc.level.getPlayerByUUID(bots.get(1).getUUID());
            check(!WanghunClient.markedTarget(old)&&WanghunClient.markedTarget(next),"client tracking moves from old mark to new mark");
            check(SREClient.getCachedInstinctHighlight(old)!=WanghunClient.VISION_COLOR&&SREClient.getCachedInstinctHighlight(next)==WanghunClient.VISION_COLOR,"outline cache drops old red mark after transfer");
        });
        if(tick==122) {
            data.markReady=level.getGameTime();long before=data.chainReady;
            check(!data.mark(bots.get(1))&&data.chainReady==before,"same target does not consume another mark or reset chain cooldown");
            check(!data.mark(bots.get(16))&&data.mark.equals(bots.get(1).getUUID())&&data.chainReady==before,"invalid transfer preserves current mark and cooldown");
            data.chainReady=level.getGameTime();check(chain(owner,data),"new marked target starts chain after cooldown");
        }
        if(tick==130||tick==175) {
            data.markReady=level.getGameTime();long before=data.chainReady;var oldChain=data.chain;
            check(oldChain!=null&&oldChain.bound,"previous target remains bound during transfer rejection");
            check(!data.mark(bots.get(2))&&data.chain==oldChain&&data.mark.equals(bots.get(1).getUUID())&&data.chainReady==before,"chain in progress blocks transfer without resetting cooldown at tick "+tick);
        }
        if(tick==188) {
            check(data.chain==null&&bots.get(1).isSpectator(),"original chain completes despite rejected transfers");
            data.markReady=level.getGameTime();check(data.mark(bots.get(2)),"new mark allowed after chain finishes");
        }
        if(tick==190) {data.sacrificeCount=3;data.publish();owner.setGameMode(GameType.CREATIVE);}
        if(tick==198) {
            check(data.phase==WanghunRules.Phase.PHASE_ONE&&data.sacrificeCount==3&&bots.get(2).getUUID().equals(data.mark),"creative retains phase one progress and mark");
            check(WanghunRole.activeOwner(owner)&&!WanghunRole.canAct(owner),"creative retains role lifecycle while skills remain restricted");
            client(mc,()->{check(mc.player.isCreative()&&WanghunRole.data(mc.player).phase==WanghunRules.Phase.PHASE_ONE,"creative GUI receives live phase one state");screen(mc,"31-wanghun-creative-hud.png");});
        }
        if(tick==205) {owner.setGameMode(GameType.SURVIVAL);check(data.sacrificeCount==3&&data.phase==WanghunRules.Phase.PHASE_ONE&&WanghunRole.canAct(owner),"return to survival preserves progress and resumes skills");}
        if(tick==210) {data.sacrificeCount=8;check(data.summon(),"summoning starts before creative lifecycle test");data.markReady=level.getGameTime();check(!data.mark(victim),"summoning blocks mark transfer");}
        if(tick==211) {owner.setGameMode(GameType.CREATIVE);data.summonEnd=level.getGameTime()+12;data.publish();}
        if(tick==218) client(mc,()->check(mc.player.isCreative()&&WanghunRole.data(mc.player).phase==WanghunRules.Phase.SUMMONING&&WanghunStageHud.active(),"creative keeps summoning GUI and top progress bar"));
        if(tick==228) {
            check(data.phase==WanghunRules.Phase.TRIAL&&!data.timeoutDefeated,"summoning advances to trial while creative without ending role");
            client(mc,()->{check(WanghunRole.data(mc.player).phase==WanghunRules.Phase.TRIAL&&WanghunStageHud.active(),"creative trial GUI and top progress bar remain active");screen(mc,"32-wanghun-creative-trial-hud.png");});
        }
        if(tick==235) owner.setGameMode(GameType.SURVIVAL);
        if(tick==243) check(data.phase==WanghunRules.Phase.TRIAL&&WanghunRole.canAct(owner),"returning from creative keeps trial playable");
        if(tick==246) owner.setGameMode(GameType.SPECTATOR);
        if(tick==249) check(data.phase==WanghunRules.Phase.FINISHED,"spectator elimination still finishes role");
        if(tick==255) System.out.println("WANGHUN_UI_SMOKE_PASS");
    }
}
