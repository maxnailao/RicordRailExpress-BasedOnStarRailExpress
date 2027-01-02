package org.agmas.noellesroles.smoke;

import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.event.AllowGameEnd;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import io.wifi.starrailexpress.game.ShopContent;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import org.agmas.noellesroles.game.roles.neutral.wanghun.*;
import org.agmas.noellesroles.game.roles.neutral.wanghun.client.*;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import java.util.List;

/** 真客户端验证私有透视、阵营提示、网络购物与存活阻止常规胜利，不打入正式包。 */
public final class VisionSmoke {
    private static int tick,originalLockpicks,originalCrowbars,balanceAfterPurchase;
    private static boolean failed;
    private static ServerPlayer demon;
    private static void check(boolean ok,String text){if(!ok)throw new AssertionError(text);System.out.println("WANGHUN_VISION_ASSERT_PASS "+text);}
    private static void client(Minecraft mc,Runnable action){mc.execute(()->{try{action.run();}catch(Throwable e){failed=true;e.printStackTrace();System.out.println("WANGHUN_SMOKE_FAIL");mc.stop();}});}
    private static void at(ServerPlayer p,double x,double z){p.teleportTo(x,-60,z);p.setYRot(0);p.setXRot(0);}
    private static void winRules(ServerPlayer actor){
        var level=actor.serverLevel();
        for(var role:List.of(ModRoles.WANGHUN,ModRoles.kidnapper)){
            RoleUtils.changeRoleSilently(actor,role);actor.setGameMode(GameType.SURVIVAL);
            if(WanghunRole.data(actor)!=null)WanghunRole.data(actor).resetRound();
            for(var ending:List.of(WinStatus.KILLERS,WinStatus.PASSENGERS,WinStatus.TIME))
                check(AllowGameEnd.EVENT.invoker().allowGameEnd(level,ending,false)==WinStatus.NONE,"living "+role.identifier().getPath()+" blocks "+ending);
            check(AllowGameEnd.EVENT.invoker().allowGameEnd(level,WinStatus.CUSTOM,false)==WinStatus.NOT_MODIFY,"living neutral preserves independent custom ending "+role.identifier());
            check(AllowGameEnd.EVENT.invoker().allowGameEnd(level,WinStatus.KILLERS,true)==WinStatus.NOT_MODIFY,"neutral faction guard leaves loose-ends mode unchanged "+role.identifier());
            actor.setGameMode(GameType.SPECTATOR);
            for(var ending:List.of(WinStatus.KILLERS,WinStatus.PASSENGERS,WinStatus.TIME))
                check(AllowGameEnd.EVENT.invoker().allowGameEnd(level,ending,false)==WinStatus.NOT_MODIFY,"eliminated "+role.identifier().getPath()+" releases "+ending);
            actor.setGameMode(GameType.CREATIVE);
            check(AllowGameEnd.EVENT.invoker().allowGameEnd(level,WinStatus.PASSENGERS,false)==WinStatus.NOT_MODIFY,"creative neutral does not block ending "+role.identifier());
        }
        actor.setGameMode(GameType.SURVIVAL);RoleUtils.changeRoleSilently(actor,TMMRoles.CIVILIAN);
        check(AllowGameEnd.EVENT.invoker().allowGameEnd(level,WinStatus.KILLERS,false)==WinStatus.NOT_MODIFY,"removed neutral role does not leave victory block");
        RoleUtils.changeRoleSilently(actor,ModRoles.WANGHUN);WanghunRole.data(actor).resetRound();
        var peer=level.players().stream().filter(p->p!=actor).findFirst().orElseThrow();
        RoleUtils.changeRoleSilently(peer,ModRoles.kidnapper);peer.setGameMode(GameType.SURVIVAL);
        check(AllowGameEnd.EVENT.invoker().allowGameEnd(level,WinStatus.KILLERS,false)==WinStatus.NONE,"both living neutrals block faction victory");
        actor.setGameMode(GameType.SPECTATOR);
        check(AllowGameEnd.EVENT.invoker().allowGameEnd(level,WinStatus.KILLERS,false)==WinStatus.NONE,"surviving kidnapper keeps blocking after wanghun eliminated");
        peer.setGameMode(GameType.SPECTATOR);
        check(AllowGameEnd.EVENT.invoker().allowGameEnd(level,WinStatus.KILLERS,false)==WinStatus.NOT_MODIFY,"both eliminated restore faction victory");
        RoleUtils.changeRoleSilently(peer,TMMRoles.CIVILIAN);peer.setGameMode(GameType.SURVIVAL);actor.setGameMode(GameType.SURVIVAL);
    }
    public static void tick(Minecraft mc,ServerPlayer owner,List<ServerPlayer> bots){
        if(failed)return;tick++;var game=SREGameWorldComponent.KEY.get(owner.level());var data=WanghunRole.data(owner);
        if(tick==1){
            game.setGameStatus(SREGameWorldComponent.GameStatus.ACTIVE);game.isSkillAvailable=true;
            SREGameRoundEndComponent.KEY.get(owner.level()).CustomWinnerID="";
            winRules(owner);data=WanghunRole.data(owner);
            owner.setHealth(20);RoleUtils.removeAllEffects(owner);at(owner,0,0);owner.getInventory().clearContent();
            for(int i=0;i<bots.size();i++){var bot=bots.get(i);bot.setGameMode(GameType.SURVIVAL);bot.setHealth(20);RoleUtils.removeAllEffects(bot);RoleUtils.changeRoleSilently(bot,TMMRoles.CIVILIAN);at(bot,15+i,6);}
            RoleUtils.changeRoleSilently(bots.get(1),TMMRoles.KILLER);RoleUtils.changeRoleSilently(bots.get(2),ModRoles.JESTER);
            at(bots.get(0),0,5);at(bots.get(1),2,5);at(bots.get(2),-2,5);
            for(int x=-4;x<=4;x++)for(int y=-60;y<=-57;y++)owner.serverLevel().setBlockAndUpdate(new BlockPos(x,y,2),Blocks.STONE.defaultBlockState());
            var shop=ShopContent.getShopEntries(ModRoles.WANGHUN,owner);
            check(shop.size()==2&&shop.get(0).stack().is(TMMItems.LOCKPICK)&&shop.get(1).stack().is(TMMItems.CROWBAR),"real role shop contains lockpick and crowbar");
            check(shop.get(0).price()==SREConfig.instance().lockpickPrice&&shop.get(1).price()==SREConfig.instance().crowbarPrice,"shop prices use existing server configuration");
            originalLockpicks=owner.getInventory().countItem(TMMItems.LOCKPICK);originalCrowbars=owner.getInventory().countItem(TMMItems.CROWBAR);
            var coins=SREPlayerShopComponent.KEY.get(owner);coins.balance=100000;coins.sync();
            balanceAfterPurchase=coins.balance-SREConfig.instance().lockpickPrice-SREConfig.instance().crowbarPrice;
        }
        if(tick==6)client(mc,()->{
            check(!WanghunClient.secondPhaseTarget(mc.level.getPlayerByUUID(bots.getFirst().getUUID())),"phase one has no unmarked all-player vision");
            check(WanghunStageHud.counterplayHint()==null,"phase one has no countdown counterplay hint");
            io.wifi.starrailexpress.event.OnGetInstinctHighlight.EVENT.register((entity,enabled)->
                    entity.getUUID().equals(bots.get(1).getUUID())?0x3366FF:-1);
            net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new io.wifi.starrailexpress.network.original.StoreBuyPayload(0));
            net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new io.wifi.starrailexpress.network.original.StoreBuyPayload(1));
        });
        if(tick==12){
            check(owner.getInventory().countItem(TMMItems.LOCKPICK)==originalLockpicks+1&&owner.getInventory().countItem(TMMItems.CROWBAR)==originalCrowbars+1,"normal client purchase packets deliver both tools");
            check(SREPlayerShopComponent.KEY.get(owner).balance==balanceAfterPurchase,"both purchases deduct configured prices");
            data.sacrificeCount=8;check(data.summon(),"start summoning for private all-player vision");
        }
        if(tick==20)client(mc,()->{
            check(!SREClient.isInstinctEnabled(),"summoning xray needs no killer instinct toggle");
            for(int i=0;i<3;i++){var target=mc.level.getPlayerByUUID(bots.get(i).getUUID());
                check(WanghunClient.secondPhaseTarget(target)&&SREClient.getInstinctHighlight(target)==WanghunClient.VISION_COLOR,"summoning red vision covers faction "+i);
                check(SREClient.getCachedInstinctHighlight(target)==WanghunClient.VISION_COLOR,"render color cache uses uniform red for faction "+i);
                check(mc.shouldEntityAppearGlowing(target),"actual outline pipeline enabled for faction "+i);
                check(!target.isCurrentlyGlowing(),"private vision never gives target global glowing "+i);
            }
            check(!mc.player.hasLineOfSight(mc.level.getPlayerByUUID(bots.getFirst().getUUID())),"private red target is behind solid wall");
            check(!WanghunClient.secondPhaseTarget(mc.player),"private vision excludes self");
            check(WanghunStageHud.counterplayHint()==null,"demon owner never sees instruction to kill self");
            Screenshot.grab(mc.gameDirectory,"29-wanghun-summoning-red-vision.png",mc.getMainRenderTarget(),m->{});
        });
        if(tick==24){
            check(WraithStashManager.stash(data,bots.getFirst(),WanghunRules.Cause.THRUST,bots.getFirst().position(),false),"prepare stored target exclusion");data.publish();
            bots.get(3).setGameMode(GameType.SPECTATOR);bots.get(4).setGameMode(GameType.CREATIVE);
        }
        if(tick==30)client(mc,()->{for(int i:new int[]{0,3,4})check(!WanghunClient.secondPhaseTarget(mc.level.getPlayerByUUID(bots.get(i).getUUID())),"private vision excludes stashed or noncombat target "+i);});
        if(tick==32)data.startTrial();
        if(tick==38)client(mc,()->{
            for(int i:new int[]{1,2})check(WanghunClient.secondPhaseTarget(mc.level.getPlayerByUUID(bots.get(i).getUUID()))&&SREClient.getInstinctHighlight(mc.level.getPlayerByUUID(bots.get(i).getUUID()))==WanghunClient.VISION_COLOR,"trial retains all-player red vision "+i);
            check(WanghunStageHud.counterplayHint()==null,"trial hides countdown-only hint");
        });
        if(tick==42)data.finish(false,false);
        if(tick==48)client(mc,()->check(!WanghunClient.secondPhaseTarget(mc.level.getPlayerByUUID(bots.get(1).getUUID())),"phase finish removes private all-player vision"));
        if(tick==50){
            RoleUtils.changeRoleSilently(owner,TMMRoles.CIVILIAN);demon=bots.get(15);RoleUtils.changeRoleSilently(demon,ModRoles.WANGHUN);
            var remote=WanghunRole.data(demon);remote.resetRound();remote.sacrificeCount=8;check(remote.summon(),"remote demon starts observer counterplay countdown");
        }
        if(tick==58)client(mc,()->{hint(mc,"civilian");Screenshot.grab(mc.gameDirectory,"30-wanghun-counterplay-red-hint.png",mc.getMainRenderTarget(),m->{});});
        if(tick==60)RoleUtils.changeRoleSilently(owner,TMMRoles.KILLER);
        if(tick==68)client(mc,()->hint(mc,"killer"));
        if(tick==70)RoleUtils.changeRoleSilently(owner,ModRoles.JESTER);
        if(tick==78)client(mc,()->hint(mc,"neutral"));
        if(tick==80)owner.setGameMode(GameType.SPECTATOR);
        if(tick==86)client(mc,()->check(WanghunStageHud.counterplayHint()==null,"spectator does not receive counterplay instruction"));
        if(tick==88){owner.setGameMode(GameType.SURVIVAL);RoleUtils.changeRoleSilently(owner,TMMRoles.CIVILIAN);WanghunRole.data(demon).startTrial();}
        if(tick==96)client(mc,()->check(WanghunStageHud.counterplayHint()==null,"observer instruction disappears when trial begins"));
        if(tick==98)WanghunRole.data(demon).finish(false,false);
        if(tick==104)client(mc,()->{check(WanghunStageHud.counterplayHint()==null,"ending animation has no stale counterplay instruction");System.out.println("WANGHUN_VISION_SMOKE_PASS");mc.stop();});
    }
    private static void hint(Minecraft mc,String faction){
        var hint=WanghunStageHud.counterplayHint();
        check(hint!=null&&hint.getStyle().getColor().getValue()==ChatFormatting.RED.getColor(),"red counterplay instruction visible to "+faction);
        check(hint.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents text&&text.getKey().equals("hud.noellesroles.wanghun.counterplay"),"localized counterplay line for "+faction);
        check(!WanghunClient.secondPhaseTarget(mc.level.getPlayerByUUID(demon.getUUID())),"all-player xray stays private from "+faction);
    }
}
