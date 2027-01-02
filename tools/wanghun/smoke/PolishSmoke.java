package org.agmas.noellesroles.smoke;

import io.wifi.starrailexpress.cca.*;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.GameType;
import org.agmas.noellesroles.game.roles.neutral.wanghun.*;
import org.agmas.noellesroles.game.roles.neutral.wanghun.client.*;
import org.agmas.noellesroles.utils.RoleUtils;
import java.util.List;

/** 本次流畅度、必定捕获、主动赐福、倒地吞尸和真正播放音频的独立实机回归。 */
public final class PolishSmoke {
    private static int tick;
    private static boolean failed;
    private static volatile java.util.UUID observed;
    private static volatile boolean interpolated;
    private static volatile String pendingScreenshot;
    private static float oldMaster,oldMusic;
    private static long sequenceStarts;
    private static boolean oldRaining;
    private static float rainHealth;
    private static net.minecraft.client.ParticleStatus oldParticles;
    private static int summoningEyes;
    private static final java.util.List<net.minecraft.client.resources.sounds.SoundInstance> audioProbes=new java.util.ArrayList<>();
    private static void check(boolean ok,String text){if(!ok)throw new AssertionError(text);System.out.println("WANGHUN_POLISH_ASSERT_PASS "+text);}
    private static void client(Minecraft mc,Runnable action){mc.execute(()->{try{action.run();}catch(Throwable error){failed=true;error.printStackTrace();System.out.println("WANGHUN_SMOKE_FAIL");mc.stop();}});}
    private static void at(ServerPlayer p,double x,double z){p.teleportTo(x,-60,z);p.setYRot(0);p.setXRot(0);}
    public static void tick(Minecraft mc,ServerPlayer owner,List<ServerPlayer> bots){
        if(failed)return;tick++;
        var data=WanghunRole.data(owner);var game=SREGameWorldComponent.KEY.get(owner.level());
        if(tick==1){
            game.setGameStatus(SREGameWorldComponent.GameStatus.ACTIVE);game.isSkillAvailable=true;
            SREGameRoundEndComponent.KEY.get(owner.level()).CustomWinnerID="";
            data.resetRound();owner.setGameMode(GameType.SURVIVAL);owner.setHealth(20);RoleUtils.removeAllEffects(owner);
            org.agmas.noellesroles.component.DeathPenaltyComponent.KEY.get(owner).init();
            at(owner,0,0);
            for(int i=0;i<bots.size();i++){
                var bot=bots.get(i);bot.setGameMode(GameType.SURVIVAL);bot.setHealth(20);RoleUtils.removeAllEffects(bot);
                org.agmas.noellesroles.component.DeathPenaltyComponent.KEY.get(bot).init();at(bot,16+i,5);
            }
            client(mc,()->{mc.setScreen(null);oldMaster=mc.options.getSoundSourceVolume(SoundSource.MASTER);oldMusic=mc.options.getSoundSourceVolume(SoundSource.MUSIC);
                mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0D);
                mc.options.getSoundSourceOptionInstance(SoundSource.MUSIC).set(0D);
                mc.player.setYRot(0);mc.player.setXRot(0);
                net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.AFTER_ENTITIES.register(context->{
                    if(observed==null)return;
                    var a=WanghunWorldEffects.pullPose(observed,0);var b=WanghunWorldEffects.pullPose(observed,.8F);
                    if(a!=null&&b!=null&&a.feet().distanceToSqr(b.feet())>0)interpolated=true;
                });
                net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register((graphics,timer)->{
                    if(pendingScreenshot==null)return;
                    graphics.flush();
                    net.minecraft.client.Screenshot.grab(mc.gameDirectory,pendingScreenshot,mc.getMainRenderTarget(),m->{});
                    pendingScreenshot=null;
                });
            });
            data.sacrificeCount=8;check(data.summon(),"summoning starts");
            check(!data.acceptBlessing(),"blessing unavailable during summoning");
        }
        if(tick==5)client(mc,()->{
            check(WanghunStageHud.active(),"summoning top bar receives authoritative phase");
            net.minecraft.client.Screenshot.grab(mc.gameDirectory,"19-wanghun-summon-bar.png",mc.getMainRenderTarget(),m->{});
        });
        if(tick==8){data.startTrial();check(!data.acceptBlessing(),"cannot spend shield before all chains exhausted");}
        if(tick==14)client(mc,()->{
            check(!WanghunMusic.active(),"master mute respected at trial start");
            mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(1D);
        });
        if(tick>=20&&tick<=95&&(tick-20)%15==0){
            int index=(tick-20)/15;var target=bots.get(index);
            at(owner,0,0);at(target,0,3);SREArmorPlayerComponent.KEY.get(target).setArmor(3,false);
            data.thrustReady=0;
            check(data.thrust(),"confirmed thrust accepted "+index);
            check(data.isPulling(target.getUUID()),"hit enters uninterruptible pull "+index);
            observed=target.getUUID();
            if(index==5)check(!data.acceptBlessing(),"last pull must finish before blessing");
        }
        if(tick==24)client(mc,()->{
            check(WanghunMusic.active(),"music channel active with vanilla music muted");
            for(var event:java.util.List.of(BloodScytheAssets.CHARGE,BloodScytheAssets.READY,BloodScytheAssets.SLASH,BloodScytheAssets.HIT,BloodScytheAssets.RETURN)){
                var definition=mc.getSoundManager().getSoundEvent(event.getLocation());
                check(definition!=null&&definition.getSound(net.minecraft.util.RandomSource.create()).getPath().toString().contains("wanghun/scythe/"),"client resolves scythe sound definition "+event.getLocation());
                var sound=net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(event,1F);
                audioProbes.add(sound);mc.getSoundManager().play(sound);
            }
            for(String name:java.util.List.of("summoning","trial"))
                check(mc.getSoundManager().getSoundEvent(org.agmas.noellesroles.Noellesroles.id("wanghun."+name))!=null,"client resolves music definition "+name);
            check(WanghunMusic.decodedBytes()>0,"trial PCM decoded into audio stream");
            net.minecraft.client.Screenshot.grab(mc.gameDirectory,"20-wanghun-thrust-pull.png",mc.getMainRenderTarget(),m->{});
        });
        if(tick==25)client(mc,()->{
            for(var sound:audioProbes)check(mc.getSoundManager().isActive(sound),"scythe sound reaches active audio source "+sound.getLocation());
            audioProbes.clear();
            mc.getSoundManager().stop();
        });
        if(tick==90)client(mc,()->{
            check(WanghunMusic.active()&&WanghunMusic.decodedBytes()>0,"stopped music automatically resumes at stage offset");
            check(WanghunMusic.offsetTicks()>0,"music retry seeks current server progress");
        });
        if(tick==108){
            client(mc,()->check(interpolated,"thrust interpolates between frames observed during rendered pulls"));
            for(int i=0;i<6;i++){
                check(WraithStashManager.isStashed(bots.get(i)),"shielded target captured "+i);
                check(SREArmorPlayerComponent.KEY.get(bots.get(i)).getPermanentArmor()==3,"capture preserves target shield "+i);
            }
            check(data.remainingHoles()==0&&data.selectableSlots().equals(List.of(4)),"exhaustion exposes blessing skill");
            check(WanghunRole.selectSkill(owner,4),"server accepts blessing selection");
            int savedArmor=SREArmorPlayerComponent.KEY.get(owner).getPermanentArmor();
            SREArmorPlayerComponent.KEY.get(owner).setArmor(0,false);
            check(!data.acceptBlessing()&&!data.shieldBroken,"blessing requires a shield to spend");
            SREArmorPlayerComponent.KEY.get(owner).setArmor(savedArmor,false);
            SREArmorPlayerComponent.KEY.get(owner).addArmor(2);
            int before=SREArmorPlayerComponent.KEY.get(owner).getPermanentArmor();
            check(data.acceptBlessing(),"voluntary blessing accepted");
            check(SREArmorPlayerComponent.KEY.get(owner).getPermanentArmor()==before-1,"blessing spends exactly one shield");
            check(data.shieldBroken&&BloodScytheItem.isScythe(owner.getMainHandItem()),"blessing grants bound scythe");
            check(!data.acceptBlessing(),"blessing cannot repeat");
        }
        if(tick==112){
            var scythe=(BloodScytheItem)owner.getMainHandItem().getItem();
            owner.getCooldowns().removeCooldown(scythe);
            scythe.onKnifeChargeReleased(owner.getMainHandItem(),owner.level(),owner,WanghunRules.SCYTHE_CHARGE);
            check(!owner.getCooldowns().isOnCooldown(scythe),"fully charged scythe miss has no attack cooldown");
            scythe.onKnifeChargeReleased(owner.getMainHandItem(),owner.level(),owner,2);
            check(!owner.getCooldowns().isOnCooldown(scythe),"cancelled short charge has no cooldown");
        }
        if(tick==118){at(bots.get(6),0,2.3);SREArmorPlayerComponent.KEY.get(bots.get(6)).setArmor(0,false);
            var scythe=(BloodScytheItem)owner.getMainHandItem().getItem();
            owner.setXRot(10);
            scythe.onKnifeChargeReleased(owner.getMainHandItem(),owner.level(),owner,WanghunRules.SCYTHE_CHARGE);
            check(owner.getCooldowns().isOnCooldown(scythe),"confirmed scythe hit retains three second cooldown");
            check(WraithStashManager.isStashed(bots.get(6)),"corpse visual retains temporary stash semantics");
        }
        if(tick==128)client(mc,()->{
            check(WanghunWorldEffects.corpseCount()==1,"local decorative corpse created");
            net.minecraft.client.Screenshot.grab(mc.gameDirectory,"21-wanghun-corpse-fall.png",mc.getMainRenderTarget(),m->{});
        });
        if(tick==140)client(mc,()->net.minecraft.client.Screenshot.grab(mc.gameDirectory,"22-wanghun-corpse-sink.png",mc.getMainRenderTarget(),m->{}));
        if(tick==155)client(mc,()->check(WanghunWorldEffects.corpseCount()==0,"corpse fully disappears after sinking"));
        if(tick==165){data.finish(false,false);for(int i=0;i<7;i++)check(!bots.get(i).isSpectator()&&!WraithStashManager.isStashed(bots.get(i)),"failed trial returns captured player "+i);}
        if(tick==167)client(mc,()->{
            check(WanghunStageHud.ending(),"failed trial keeps short rift closing animation");
            pendingScreenshot="23-wanghun-rift-close.png";
        });
        if(tick==178)client(mc,()->{
            check(!WanghunMusic.active()&&!WanghunMusic.requested(),"trial end stops actual music");
            check(!WanghunStageHud.active()&&WanghunWorldEffects.corpseCount()==0,"end animation clears top bar and corpse cache");
            check(WanghunStageHud.endingFrames()>0,"failed trial closing animation actually rendered");
        });
        if(tick==185){
            game.setGameStatus(SREGameWorldComponent.GameStatus.ACTIVE);
            SREGameRoundEndComponent.KEY.get(owner.level()).CustomWinnerID="";
            data.resetRound();owner.setGameMode(GameType.SURVIVAL);RoleUtils.removeAllEffects(owner);at(owner,0,0);
            for(var bot:bots)bot.setGameMode(GameType.SPECTATOR);
            var last=bots.getFirst();last.setGameMode(GameType.SURVIVAL);at(last,0,3);
            data.sacrificeCount=8;check(data.summon(),"prepare final-player trial");data.startTrial();
            check(data.thrust()&&data.isPulling(last.getUUID()),"last living player enters pull");
        }
        if(tick==187)check(data.phase==WanghunRules.Phase.TRIAL&&!data.won&&data.isPulling(bots.getFirst().getUUID()),"last-player pull cannot end trial before capture");
        if(tick==196){check(data.won,"final capture resolves victory after pull completes");}
        if(tick==197)client(mc,()->{
            check(WanghunStageHud.ending(),"round settlement preserves victory rift animation");
            pendingScreenshot="25-wanghun-rift-victory-final.png";
        });
        if(tick==210)client(mc,()->{
            check(!WanghunStageHud.active()&&!WanghunMusic.requested(),"settled round clears rift and music");
            check(WanghunStageHud.endingFrames()>0,"victory rift actually rendered after round settlement");
            check(pendingScreenshot==null,"ending screenshots captured after actual HUD rendering");
            mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set((double)oldMaster);
            mc.options.getSoundSourceOptionInstance(SoundSource.MUSIC).set((double)oldMusic);
        });
        if(tick==213){
            game.setGameStatus(SREGameWorldComponent.GameStatus.ACTIVE);
            SREGameRoundEndComponent.KEY.get(owner.level()).CustomWinnerID="";
            data.resetRound();owner.setGameMode(GameType.SURVIVAL);owner.setHealth(20);RoleUtils.removeAllEffects(owner);at(owner,0,0);
            for(int i=0;i<bots.size();i++){var bot=bots.get(i);bot.setGameMode(GameType.SURVIVAL);bot.setHealth(20);RoleUtils.removeAllEffects(bot);at(bot,20+i,5);}
            // 封闭房间：真正的方块屋顶与四面墙，用于验证血雨无需露天条件。
            for(int x=-4;x<=4;x++)for(int z=-4;z<=6;z++)for(int y=-60;y<=-56;y++)
                if(y==-56||x==-4||x==4||z==-4||z==6)owner.serverLevel().setBlockAndUpdate(new net.minecraft.core.BlockPos(x,y,z),
                        net.minecraft.world.level.block.Blocks.QUARTZ_BLOCK.defaultBlockState());
            owner.serverLevel().setBlockAndUpdate(new net.minecraft.core.BlockPos(0,-56,1),net.minecraft.world.level.block.Blocks.GLOWSTONE.defaultBlockState());
            for(int z=-8;z<=8;z++)for(int y=-60;y<=-56;y++)owner.serverLevel().setBlockAndUpdate(new net.minecraft.core.BlockPos(48,y,z),net.minecraft.world.level.block.Blocks.QUARTZ_BLOCK.defaultBlockState());
            oldRaining=owner.level().isRaining();rainHealth=owner.getHealth();
            client(mc,()->{oldParticles=mc.options.particles().get();mc.options.particles().set(net.minecraft.client.ParticleStatus.ALL);
                mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(1D);
                mc.options.getSoundSourceOptionInstance(SoundSource.MUSIC).set(0D);mc.player.setYRot(0);mc.player.setXRot(0);});
            data.sacrificeCount=8;check(data.summon(),"prepare approved countdown and indoor rain");
            data.summonEnd=owner.level().getGameTime()+80;data.publish();
        }
        if(tick==230)client(mc,()->{
            check(WanghunMusic.active()&&WanghunMusic.SEQUENCE_FILE.equals(WanghunMusic.requestedFile()),"approved countdown actually plays in summoning");
            check(WanghunMusic.offsetTicks()>=520&&WanghunMusic.decodedBytes()>0,"late countdown seeks and decodes approved sequence");
            check(WanghunBloodRain.lastStreaks()==0,"countdown has no premature trial rain");
            sequenceStarts=WanghunMusic.starts();
        });
        if(tick==270)client(mc,()->{
            try {
                var field=WanghunWallEyes.class.getDeclaredField("eyes");field.setAccessible(true);
                boolean far=false;
                for(Object face:((java.util.Map<?,?>)field.get(null)).keySet()){
                    var block=face.getClass().getDeclaredMethod("block");block.setAccessible(true);
                    if(((net.minecraft.core.BlockPos)block.invoke(face)).getX()>=40)far=true;
                }
                check(far,"global eyes populate loaded wall forty-eight blocks away without owner approaching");
                long seed=WanghunWallEyes.layoutSeed(owner.getUUID(),76);
                check(seed==WanghunWallEyes.layoutSeed(owner.getUUID(),76)&&seed!=WanghunWallEyes.layoutSeed(owner.getUUID(),77),"eye layout shared by observers and randomized each round");
                var remote=WanghunWallEyes.candidate(seed,2500,-10,-2500,2);
                check(remote.getX()>=10000&&remote.getZ()<=-9997,"global layout defines distant map positions without a spawn-radius gate");
            }catch(ReflectiveOperationException e){throw new RuntimeException(e);}
        });
        if(tick==275)client(mc,()->{
            check(WanghunWallEyes.count()>0&&WanghunWallEyes.count()<=512,"countdown populates bounded decorative slit eyes on solid walls");
            check(WanghunWallEyes.lastDrawn()>0&&WanghunWallEyes.lastProbes()<=768,"wall eyes actually render with bounded scan work");
            summoningEyes=WanghunWallEyes.count();
            pendingScreenshot="28-wanghun-countdown-wall-eyes.png";
        });
        if(tick==305){
            check(data.phase==WanghunRules.Phase.TRIAL,"natural countdown deadline starts trial");
            check(owner.level().isRaining()==oldRaining&&owner.getHealth()==rainHealth,"decorative rain leaves weather and health unchanged");
            client(mc,()->{
                check(WanghunMusic.active()&&WanghunMusic.SEQUENCE_FILE.equals(WanghunMusic.requestedFile())
                        &&WanghunMusic.starts()==sequenceStarts,"natural trial transition keeps same continuous audio source");
                check(!mc.level.canSeeSky(mc.player.blockPosition()),"rain observer is inside solid roof room");
                check(WanghunBloodRain.frames()>0&&WanghunBloodRain.lastStreaks()>0&&WanghunBloodRain.lastStreaks()<=768,"blood rain actually renders beneath roof with bounded geometry");
                check(WanghunWallEyes.count()>=summoningEyes&&WanghunWallEyes.lastDrawn()>0,"countdown eyes persist into trial without resetting wall placement");
                mc.options.hideGui=true;
                pendingScreenshot="27-wanghun-indoor-blood-rain.png";
            });
        }
        if(tick==310)client(mc,()->mc.options.hideGui=false);
        if(tick==318)client(mc,()->mc.options.particles().set(net.minecraft.client.ParticleStatus.MINIMAL));
        if(tick==326)client(mc,()->check(WanghunBloodRain.lastStreaks()>0&&WanghunBloodRain.lastStreaks()<=256,"minimal particles keeps lower density decorative rain"));
        if(tick==330)client(mc,()->mc.getSoundManager().stop());
        if(tick==380)client(mc,()->{
            check(WanghunMusic.active()&&WanghunMusic.SEQUENCE_FILE.equals(WanghunMusic.requestedFile())
                    &&WanghunMusic.offsetTicks()>=WanghunRules.SUMMON_TICKS&&WanghunMusic.decodedBytes()>0,"continuous sequence retries inside trial section");
            WanghunMusic.clear();
        });
        if(tick==395)client(mc,()->check(WanghunMusic.active()&&WanghunMusic.FILE.equals(WanghunMusic.requestedFile())
                &&WanghunMusic.offsetTicks()>0&&WanghunMusic.decodedBytes()>0,"late trial observer starts original trial at current progress"));
        if(tick==400)data.finish(false,false);
        if(tick==410)client(mc,()->{
            check(WanghunBloodRain.lastStreaks()==0&&!WanghunMusic.requested(),"trial end removes blood rain and both music paths");
            check(WanghunWallEyes.count()==0&&WanghunWallEyes.lastDrawn()==0,"trial end clears wall eyes immediately");
            mc.options.particles().set(oldParticles);
            mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set((double)oldMaster);
            mc.options.getSoundSourceOptionInstance(SoundSource.MUSIC).set((double)oldMusic);
        });
        if(tick==413){System.out.println("WANGHUN_POLISH_SMOKE_PASS");client(mc,mc::stop);}
    }
}
