package org.agmas.noellesroles.smoke;

import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.game.roles.neutral.wanghun.*;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import java.util.ArrayList;
import java.util.List;

/** 仅测试模组使用的十八人自动联机测试，不打入发布 JAR。 */
public final class RoleSmoke {
    private static int ticks, setupWait;
    private static long lastServerStep=Long.MIN_VALUE;
    private static boolean requested, ready, failed, listening;
    private static volatile java.util.UUID observedTarget;
    private static volatile double seenSink;
    private static volatile boolean continuousChainFrames;
    private static long previousFrameTick=-1;
    private static double previousRitualAge=-1;
    private static ServerPlayer owner;
    private static final List<ServerPlayer> bots = new ArrayList<>();
    private static ItemStack gun;
    private static int kills;
    private static int frozenTime;
    private static WanghunRoleData data;
    private static void check(boolean pass, String name) {
        if (!pass) throw new AssertionError(name);
        System.out.println("WANGHUN_ASSERT_PASS " + name);
    }
    private static ServerPlayer bot(int index) { return bots.get(index); }
    private static void at(ServerPlayer player, double x, double z) {
        player.teleportTo(x,-60,z); player.setYRot(0); player.setXRot(0);
    }
    private static void screenshot(Minecraft client, String name) {
        client.execute(() -> Screenshot.grab(client.gameDirectory,name,client.getMainRenderTarget(),
                text -> System.out.println("WANGHUN_SCREENSHOT " + name)));
    }

    private static boolean chain(ServerPlayer owner,WanghunRoleData data) { if(data.mark!=null){var target=owner.server.getPlayerList().getPlayer(data.mark);if(target!=null){var d=target.getBoundingBox().getCenter().subtract(owner.getEyePosition());owner.setYRot((float)Math.toDegrees(Math.atan2(-d.x,d.z)));owner.setXRot((float)-Math.toDegrees(Math.atan2(d.y,Math.sqrt(d.x*d.x+d.z*d.z))));}} return data.startChain(); }
    public static void tick(Minecraft client) {
        if (failed) return;
        if(ticks<480)client.setScreen(null);
        client.options.pauseOnLostFocus=false;
        if(observedTarget!=null)seenSink=Math.max(seenSink,
                org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunWorldEffects.sink(observedTarget,0));
        if(!listening){
            listening=true;
            net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.AFTER_TRANSLUCENT.register(context->{
                if(observedTarget==null)return;
                double age=org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunWorldEffects.ritualAge(observedTarget);
                long worldTick=context.world().getGameTime();
                if(age>=4&&age<60&&previousFrameTick==worldTick&&age>previousRitualAge+.001)continuousChainFrames=true;
                previousFrameTick=worldTick;previousRitualAge=age;
            });
            net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server->{
                if(failed||server!=client.getSingleplayerServer())return;
                try {step(client);}
                catch(Throwable error){failed=true;error.printStackTrace();System.out.println("WANGHUN_SMOKE_FAIL");client.execute(client::stop);}
            });
        }
    }

    private static void step(Minecraft client) throws Exception {
        var server = client.getSingleplayerServer();
        if (server == null) return;
        if(ticks>=480){UpgradeSmoke.tick(client,owner,bots);return;}
        long serverTime=server.overworld().getGameTime();
        if(lastServerStep==serverTime)return;
        lastServerStep=serverTime;
        if (!requested) {
            requested=true;
            owner=server.getPlayerList().getPlayer(client.player.getUUID());
            var fake=Class.forName("carpet.patches.EntityPlayerMPFake");
            var create=fake.getMethod("createFake",String.class,net.minecraft.server.MinecraftServer.class,Vec3.class,
                    double.class,double.class,net.minecraft.resources.ResourceKey.class,GameType.class,boolean.class);
            for(int i=0;i<(Boolean.getBoolean("wanghun.assignmentSmoke")?18:17);i++) create.invoke(null,"WGTest"+i,server,new Vec3(12+i,-60,5),0D,0D,Level.OVERWORLD,GameType.SURVIVAL,false);
            return;
        }
        if (!ready) {
            setupWait++;
            bots.clear();
            int expectedBots=Boolean.getBoolean("wanghun.assignmentSmoke")?18:17;
            for(int i=0;i<expectedBots;i++){var p=server.getPlayerList().getPlayerByName("WGTest"+i);if(p!=null)bots.add(p);}
            if(bots.size()!=expectedBots){if(setupWait>1200)throw new AssertionError("Bots failed to join "+bots.size());return;}
            ready=true;
            // 正式地图可能已经运行数百万刻，禁止只在低时间的新世界里验收帧间插值。
            owner.server.getWorldData().overworldData().setGameTime(12_000_000L);
            owner.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTimePacket(
                    owner.level().getGameTime(),owner.level().getDayTime(),true));
            observedTarget=bot(0).getUUID();
            var game=SREGameWorldComponent.KEY.get(owner.level());
            game.bound=false;
            game.setGameMode(new SREMurderGameMode(io.wifi.starrailexpress.api.SREGameModes.MURDER_ID) {
                @Override public boolean enforcesPlayAreaElimination(){return false;}
                @Override public boolean shouldRecordPlayerStats(){return false;}
                @Override public void tickServerGameLoop(ServerLevel level,SREGameWorldComponent component){}
            });
            game.setGameStatus(SREGameWorldComponent.GameStatus.ACTIVE);
            game.isSkillAvailable=true;
            SREGameTimeComponent.KEY.get(owner.level()).setResetTime(18000);
            SREGameTimeComponent.KEY.get(owner.level()).setTime(18000);
            for(var p:bots){RoleUtils.changeRoleSilently(p,TMMRoles.CIVILIAN);p.setGameMode(GameType.SURVIVAL);}
            RoleUtils.changeRoleSilently(bot(16),TMMRoles.KILLER);
            RoleUtils.changeRoleSilently(owner,ModRoles.WANGHUN);
            owner.setGameMode(GameType.SURVIVAL);at(owner,0,0);
            SRERoleDataPlayerComponent.KEY.get(owner).serverInit();
            data=WanghunRole.data(owner);data.resetRound();
            gun=BuiltInRegistries.ITEM.stream().map(ItemStack::new).filter(WanghunRole::realGun).findFirst().orElseThrow();
            gun.set(DataComponents.CUSTOM_NAME,Component.literal("Wanghun NBT test"));
            bot(0).getInventory().setItem(0,gun.copy());
            bot(0).getInventory().setItem(1,new ItemStack(ModItems.FAKE_REVOLVER));
            bot(0).getInventory().setItem(2,new ItemStack(Items.APPLE,3));
            for(int x=-8;x<=8;x++)for(int y=-60;y<-56;y++)owner.serverLevel().setBlockAndUpdate(new BlockPos(x,y,7),Blocks.STONE_BRICKS.defaultBlockState());
            check(server.getPlayerList().getPlayerCount()==expectedBots+1,"all participants joined");
            check(!ModRoles.WANGHUN.isInnocent()&&!ModRoles.WANGHUN.canUseKiller()&&ModRoles.WANGHUN.isNeutrals(),"independent neutral");
            check(!WanghunRole.realGun(new ItemStack(ModItems.FAKE_REVOLVER)),"fake gun excluded");
            check(WanghunRules.TRIAL_TICKS==1800&&WanghunRules.SUMMON_TICKS==600,"90 and 30 second constants");
            check(WanghunRules.outcome(WanghunRules.Phase.TRIAL,true,1800,1800,false)==WanghunRules.Outcome.WIN,"completed clear wins at deadline");
            System.out.println("WANGHUN_SMOKE_READY");
        }
        if(Boolean.getBoolean("wanghun.assignmentSmoke")){AssignmentSmoke.tick(client,owner,bots);return;}
        if(Boolean.getBoolean("wanghun.interopSmoke")){InteropSmoke.tick(client,owner,bots);return;}
        if(Boolean.getBoolean("wanghun.visionSmoke")){VisionSmoke.tick(client,owner,bots);return;}
        if(Boolean.getBoolean("wanghun.uiSmokeOnly")){UiSmoke.tick(client,owner,bots);return;}
        if(Boolean.getBoolean("wanghun.polishSmokeOnly")){PolishSmoke.tick(client,owner,bots);return;}
        ticks++;
        if(ticks==2)io.wifi.starrailexpress.event.OnGameTrueStarted.EVENT.invoker().onGameTrueStarted(owner.serverLevel());
        if(ticks==10){
            client.execute(()->{
                check(org.agmas.noellesroles.client.NoellesrolesClient.currentBroadcastMessage.stream().anyMatch(info->
                        info.message().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents text
                                && text.getKey().equals("message.noellesroles.wanghun.enter")),
                        "true round start delivers wanghun entry through shared top broadcast");
                Screenshot.grab(client.gameDirectory,"26-wanghun-entry-top.png",client.getMainRenderTarget(),m->{});
            });
            at(owner,0,0);at(bot(15),30,0);
            check(!data.mark(bot(15)),"mark rejects out of range");
            SREGameTimeComponent.KEY.get(owner.level()).setTime(9600);
            check(!WanghunRole.visibleTo(owner,bot(16)),"killer cannot see at exactly eight minutes");
            SREGameTimeComponent.KEY.get(owner.level()).setTime(9599);
            check(WanghunRole.visibleTo(owner,bot(16)),"killer sees strictly below eight minutes");
            SREGameTimeComponent.KEY.get(owner.level()).setTime(18000);
            SREPlayerMoodComponent.KEY.get(bot(15)).setMood(.8F);
            check(!WanghunRole.visibleTo(owner,bot(15)),"innocent cannot see at exactly eighty percent SAN");
            SREPlayerMoodComponent.KEY.get(bot(15)).setMood(.79F);
            check(WanghunRole.visibleTo(owner,bot(15)),"innocent sees below eighty percent SAN");
            SREPlayerMoodComponent.KEY.get(bot(15)).setMood(1);
            at(bot(15),0,3);
            check(WanghunRole.visibleTo(owner,bot(15)),"three block visibility boundary");
            at(bot(15),27,5);
            at(bot(0),0,2.5);
            check(!chain(owner,data),"chain requires mark");
            check(data.mark(bot(0)),"mark success");
            check(!data.mark(bot(1)),"mark cooldown prevents immediate transfer");
            check(!chain(owner,data),"mark forces five second chain cooldown");
            check(data.markReady-owner.level().getGameTime()==300,"mark success cooldown");
        }
        if(ticks==112){
            SREArmorPlayerComponent.KEY.get(bot(0)).setArmor(3,false);
            io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller.EVENT.register((victim,killer,reason)->
                    victim!=bot(0)||!WanghunRole.SACRIFICE.equals(reason));
            check(chain(owner,data),"chain cast after cooldown against shield and death veto");
        }
        if(ticks==114)client.execute(()->{client.player.setXRot(18);client.player.setYRot(0);});
        if(ticks==125){owner.setXRot(18);screenshot(client,"10-wanghun-bone-chain.png");}
        if(ticks==146)screenshot(client,"11-wanghun-merging-altars.png");
        if(ticks==169)screenshot(client,"12-wanghun-pull-clipping.png");
        if(ticks==175)screenshot(client,"13-wanghun-sacrifice-close.png");
        if(ticks==119){
            check(WanghunRole.locked(bot(0)),"chain target rooted");
            var knife=BuiltInRegistries.ITEM.stream().filter(i->i instanceof KnifeItem&&!(i instanceof org.agmas.noellesroles.content.item.FakeKnifeItem)).findFirst().orElseThrow();
            bot(0).getInventory().setItem(4,new ItemStack(knife));bot(0).getInventory().selected=4;
            check(WanghunRole.interceptDeath(bot(0),bot(0),GameConstants.DeathReasons.KNIFE,false),"bound victim cannot self rescue");
            check(data.chain!=null,"self rescue leaves chain intact");
        }
        if(ticks==180){
            check(owner.level().getGameTime()>=12_000_000L,"real phase-one regression runs in long-lived world time range");
            check(continuousChainFrames,"phase-one animation advances across rendered frames within one world tick");
            check(seenSink>0,"client observed timed pull animation");
            client.execute(EffectSmoke::run);
            owner.setXRot(0);
            client.execute(()->client.player.setXRot(0));
            check(bot(0).isSpectator()&&!WraithStashManager.isStashed(bot(0)),"phase one is true elimination");
            check(data.sacrificeCount==1,"phase one sacrifice counted once");
            check(!bot(0).hasEffect(ModEffects.MOVE_BANED),"chain restraints cleaned");
        }
        if(ticks==214){
            var drops=owner.serverLevel().getEntitiesOfClass(ItemEntity.class,owner.getBoundingBox().inflate(12));
            check(drops.stream().filter(e->ItemStack.isSameItemSameComponents(WanghunRewind.unstamp(e.getItem()),gun)).count()==1,"gun spat once with components preserved");
            check(GameUtils.shouldDropOnDeath(new ItemStack(ModItems.FAKE_REVOLVER))
                    ? drops.stream().anyMatch(e->e.getItem().is(ModItems.FAKE_REVOLVER))
                    : bot(0).getInventory().contains(new ItemStack(ModItems.FAKE_REVOLVER)),"fake gun follows ordinary death rule");
            at(bot(1),0,2.5);data.markReady=0;data.chainReady=0;
            check(data.mark(bot(1)),"mark next target");data.chainReady=0;
            check(chain(owner,data),"rescue chain started");
        }
        if(ticks==221){
            var knife=BuiltInRegistries.ITEM.stream().filter(i->i instanceof KnifeItem&&!(i instanceof org.agmas.noellesroles.content.item.FakeKnifeItem)).findFirst().orElseThrow();
            bot(2).getInventory().setItem(0,new ItemStack(knife));bot(2).getInventory().selected=0;
            GameUtils.killPlayer(bot(1),true,bot(2),GameConstants.DeathReasons.KNIFE);
            check(data.chain==null&&data.mark.equals(bot(1).getUUID())&&WanghunRole.rawAlive(bot(1)),"third party knife rescues without damage and retains mark");
            check(!bot(1).hasEffect(ModEffects.MOVE_BANED),"rescued target unrestricted");
        }
        if(ticks==224)screenshot(client,"14-wanghun-rescue-close.png");
        if(ticks==230){
            data.sacrificeCount=8;check(data.phase==WanghunRules.Phase.PHASE_ONE,"eight sacrifices need manual summon");
            check(data.summon(),"manual summon");
            check(SREGameTimeComponent.KEY.get(owner.level()).timeFrozen,"match time paused");
            frozenTime=SREGameTimeComponent.KEY.get(owner.level()).getTime();
            kills=SREGameWorldComponent.KEY.get(owner.level()).getPlayerKills(owner.getUUID());
            GameUtils.killPlayer(bot(1),true,owner,GameConstants.DeathReasons.KNIFE);
            check(WraithStashManager.isStashed(bot(1))&&bot(1).getCamera()==owner,"summoning kill stashed with owner camera");
            check(GameUtils.isPlayerAliveAndSurvival(bot(1))&&!GameUtils.isPlayerEliminated(bot(1))&&PelicanManager.isStashedAlive(bot(1)),"stash remains alive to ordinary outcomes");
            check(SREGameWorldComponent.KEY.get(owner.level()).getPlayerKills(owner.getUUID())==kills,"stash grants no ordinary kill");
            check(!data.mark(bot(1)),"stashed target cannot be marked");
            data.summonEnd=owner.level().getGameTime()+20;
        }
        if(ticks==260){
            check(data.phase==WanghunRules.Phase.TRIAL,"trial entered");
            check(data.mark==null,"trial mark cleared");
            check(SREArmorPlayerComponent.KEY.get(owner).getPermanentArmor()==1,"trial grants one shield");
            check(Math.abs(owner.getAttributeValue(Attributes.MOVEMENT_SPEED)-.11)<.0001,"trial speed plus .01");
            at(owner,0,0);at(bot(3),0,2.5);owner.setYRot(0);owner.setXRot(0);
            System.out.println("WANGHUN_THRUST_RAY owner="+owner.position()+" target="+bot(3).position()+" aim="+WanghunRole.aim(owner,20));
            check(data.thrust(),"chain thrust cast");
            check(data.remainingHoles()==5,"hit consumes one portal");
        }
        if(ticks==278){
            check(WraithStashManager.isStashed(bot(3)),"thrust stashes after pull");
            check(!bot(3).hasEffect(ModEffects.MOVE_BANED)||WraithStashManager.isStashed(bot(3)),"pull hands off to stash");
            check(SREGameTimeComponent.KEY.get(owner.level()).getTime()==frozenTime,"main timer stays paused");
            GameUtils.killPlayer(owner,true,bot(2),GameConstants.DeathReasons.KNIFE);
            check(data.shieldBroken&&WanghunRole.rawAlive(owner),"shield break preserves owner");
            check(Math.abs(owner.getAttributeValue(Attributes.MOVEMENT_SPEED)-.12)<.0001,"broken shield total speed plus .02");
            check(BloodScytheItem.isScythe(owner.getMainHandItem()),"bound scythe granted and selected");
            check(!data.thrust(),"thrust disabled after break");
            check(data.onBloodScytheHit(owner,bot(4)),"scythe attack accepted");
            check(WraithStashManager.isStashed(bot(4))&&data.scytheKills==1,"scythe stashes and grows");
            check(Math.abs(data.bloodScytheReachBonus()-.2)<.0001,"scythe reach grows .2");
        }
        if(ticks==330){
            int count=0;for(int i=0;i<owner.getInventory().getContainerSize();i++)if(BloodScytheItem.isScythe(owner.getInventory().getItem(i)))count++;
            check(count==1,"bound weapon maintenance never duplicates");
            screenshot(client,"08-wanghun-trial.png");
        }
        if(ticks==390){
            check(!data.cleared(),"living opponents prevent victory");
            SREArmorPlayerComponent.KEY.get(owner).addArmor(10);
            data.trialEnd=owner.level().getGameTime();data.resolve();
            check(data.timeoutDefeated&&!data.won&&owner.isSpectator(),"timeout force eliminates owner through shields");
            check(data.stashed.isEmpty(),"timeout releases all temporary victims");
            check(WanghunRole.rawAlive(bot(1))&&WanghunRole.rawAlive(bot(3))&&WanghunRole.rawAlive(bot(4)),"phase two victims return");
            check(bot(0).isSpectator(),"phase one victim never returns");
            check(bot(1).getCamera()==bot(1)&&!bot(1).isInvisible()&&!bot(1).hasEffect(ModEffects.MOVE_BANED),"return clears camera invisibility restrictions");
            check(!SREGameTimeComponent.KEY.get(owner.level()).timeFrozen,"normal match timer restored");
            check(Math.abs(owner.getAttributeValue(Attributes.MOVEMENT_SPEED)-.1)<.0001,"speed modifier removed");
            check(!owner.getInventory().contains(new ItemStack(BloodScytheAssets.ITEM)),"bound scythe removed");
            check(!owner.setGameMode(GameType.SURVIVAL),"timeout cannot revive owner");
            data.resolve();check(!data.won,"timeout cannot later win");
        }
        if(ticks==415){
            screenshot(client,"09-wanghun-timeout-cleanup.png");
            data.resetRound();owner.setGameMode(GameType.SURVIVAL);at(owner,0,0);
            data.sacrificeCount=8;check(data.summon(),"second test summoning");
            bot(6).getInventory().setItem(1,gun.copy());
            GameUtils.killPlayer(bot(6),true,owner,GameConstants.DeathReasons.KNIFE);
            check(WraithStashManager.isStashed(bot(6))&&bot(6).getInventory().getItem(1).isEmpty(),"pending gun extracted");
            GameUtils.killPlayer(owner,true,bot(2),GameConstants.DeathReasons.KNIFE);
            check(owner.isSpectator()&&WanghunRole.rawAlive(bot(6)),"summoning death releases victim");
            check(ItemStack.isSameItemSameComponents(bot(6).getInventory().getItem(1),gun),"unspat gun returned on owner death");
            check(bot(0).isSpectator()&&!SREGameTimeComponent.KEY.get(owner.level()).timeFrozen,"summoning cancellation keeps permanent death and restores timer");
        }
        if(ticks==435){
            data.resetRound();owner.setGameMode(GameType.SURVIVAL);at(owner,0,0);
            data.sacrificeCount=8;data.summon();data.startTrial();
            GameUtils.killPlayer(bot(7),true,owner,GameConstants.DeathReasons.KNIFE);
            GameUtils.killPlayer(owner,true,bot(2),GameConstants.DeathReasons.KNIFE);
            GameUtils.killPlayer(owner,true,bot(2),GameConstants.DeathReasons.KNIFE);
            check(owner.isSpectator()&&WanghunRole.rawAlive(bot(7))&&!data.won,"trial combat death releases victims without victory");
        }
        if(ticks==455){
            data.resetRound();owner.setGameMode(GameType.SURVIVAL);at(owner,0,0);
            data.sacrificeCount=8;data.summon();data.startTrial();
            for(var target:bots)if(WanghunRole.activeTarget(target))GameUtils.killPlayer(target,true,owner,GameConstants.DeathReasons.KNIFE);
            check(data.cleared(),"all remaining participants stashed or permanently out");
            data.trialEnd=owner.level().getGameTime();data.resolve();
            check(data.won&&!data.timeoutDefeated,"completed final clear wins at timeout boundary");
            check("wanghun".equals(SREGameRoundEndComponent.KEY.get(owner.level()).CustomWinnerID),"custom winner registered");
            io.wifi.starrailexpress.event.OnGameEnd.EVENT.invoker().onGameEnd(owner.serverLevel(),SREGameWorldComponent.KEY.get(owner.level()));
            check(bot(1).isSpectator()&&!bot(1).isInvisible()&&bot(1).getCamera()==bot(1)&&!bot(1).hasEffect(ModEffects.MOVE_BANED),"winning victims remain out with camera and effects cleaned");
        }
        if(ticks==480){
            SREGameWorldComponent.KEY.get(owner.level()).setGameStatus(SREGameWorldComponent.GameStatus.INACTIVE);
            System.out.println("WANGHUN_SMOKE_PASS");
        }
    }
}
