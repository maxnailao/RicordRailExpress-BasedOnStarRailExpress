package org.agmas.noellesroles.smoke;

import io.wifi.starrailexpress.api.*;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.events.GameInitializeEvent;
import org.agmas.harpymodloader.modded_murder.RoleAssignmentPool;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.game.roles.neutral.wanghun.*;
import org.agmas.noellesroles.game.roles.neutral.wanghun.client.WanghunClient;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import java.util.*;

/** 在真实开局建池路径及旁观者客户端验证，不随正式包发布。 */
public final class AssignmentSmoke {
    private static int tick;
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);System.out.println("WANGHUN_ASSIGN_ASSERT_PASS "+message);}
    public static void tick(Minecraft mc,ServerPlayer owner,List<ServerPlayer> bots){
        tick++;
        if(tick==1){
            var level=owner.serverLevel();var game=SREGameWorldComponent.KEY.get(level);
            var all=new ArrayList<ServerPlayer>();all.add(owner);all.addAll(bots);
            check(all.size()==19,"nineteen real connected candidates available for boundary tests");
            var role=ModRoles.WANGHUN;var config=NoellesRolesConfig.instance();
            var harpy=org.agmas.harpymodloader.config.HarpyModLoaderConfig.instance();
            int previousMin=harpy.neutralMinPlayerCount,previousForced=org.agmas.harpymodloader.commands.RoleCountManager.forcedNeutralCount;
            try {
                org.agmas.harpymodloader.commands.RoleCountManager.forcedNeutralCount=-1;
                for(int min:new int[]{0,1,10,18,24}){
                    harpy.neutralMinPlayerCount=min;
                    check(org.agmas.harpymodloader.commands.RoleCountManager.getNeutralCount(min)==(min==0?0:Math.max(1,min/6)),"inclusive neutral minimum "+min);
                    check(org.agmas.harpymodloader.commands.RoleCountManager.getNeutralCount(min-1)==0,"below neutral minimum "+min);
                    check(org.agmas.harpymodloader.commands.RoleCountManager.getNeutralCount(min+1)>0,"above neutral minimum "+min);
                }
                harpy.neutralMinPlayerCount=18;
                org.agmas.harpymodloader.commands.RoleCountManager.forcedNeutralCount=0;
                check(org.agmas.harpymodloader.commands.RoleCountManager.getNeutralCount(18)==0,"explicitly forced zero neutral slots preserved");
            } finally {harpy.neutralMinPlayerCount=previousMin;org.agmas.harpymodloader.commands.RoleCountManager.forcedNeutralCount=previousForced;}
            var original=config.roleDetails.getSpawnInfo(role);
            System.out.println("WANGHUN_ASSIGN_CONFIG default="+role.defaultEnableChance+" configured="+original.enableChance);
            var deterministic=new NoellesRolesConfig.SpawnInfo(18,-1,10000,1);
            config.roleDetails.maps.put(role.identifier(),deterministic);
            try {
                for(int count:new int[]{17,18,19,17,18}){
                    GameInitializeEvent.EVENT.invoker().initializeGame(level,game,new ArrayList<>(all.subList(0,count)));
                    check(Harpymodloader.ROLE_MAX.get(role.identifier())==(count>=18?1:0),"real initialize eligible at "+count);
                    var pool=RoleAssignmentPool.create("WanghunBoundary",r->r==role);
                    check(pool.selectRole()==(count>=18?role:null),"normal pool draws at "+count);
                    check(pool.selectRole()==null,"max one remains enforced at "+count);
                }
                int drawn=0;
                for(int i=0;i<64;i++){
                    GameInitializeEvent.EVENT.invoker().initializeGame(level,game,new ArrayList<>(all.subList(0,18)));
                    var roles=SREMurderGameMode.getAllRoles(3,3,3,18,0);
                    long n=roles.stream().filter(r->r.role()==role).count();
                    if(n>1)throw new AssertionError("full assignment duplicated wanghun");
                    if(n>0)drawn++;
                }
                check(drawn>0,"real full assignment draws wanghun in 18-player pool: "+drawn+"/64");
                deterministic.maxSpawn=0;
                GameInitializeEvent.EVENT.invoker().initializeGame(level,game,new ArrayList<>(all.subList(0,18)));
                check(RoleAssignmentPool.create("WanghunZeroMax",r->r==role).selectRole()==null,"configured max zero excludes natural draw");
                deterministic.maxSpawn=1;deterministic.enableChance=0;role.getRandom().setSeed(0);
                GameInitializeEvent.EVENT.invoker().initializeGame(level,game,new ArrayList<>(all.subList(0,18)));
                check(Harpymodloader.ROLE_MAX.get(role.identifier())==0,"configured zero chance respected in initialize");
                deterministic.enableChance=10000;
                GameInitializeEvent.EVENT.invoker().initializeGame(level,game,new ArrayList<>(all.subList(0,18)));
                Harpymodloader.setRoleWeight(role,0F);
                try {check(RoleAssignmentPool.create("WanghunZeroWeight",r->r==role).selectRole()==null,"zero role weight excluded from pool");}
                finally {Harpymodloader.clearRoleWeight(role.identifier());}
                check(!role.canBeRandomed()&&TMMRoles.isSelfSelectableRole(role),"self selection allowed while random transformations stay excluded");
            } finally {config.roleDetails.maps.put(role.identifier(),original);role.setSpawnInfo(original);}
            RoleUtils.changeRoleSilently(owner,TMMRoles.CIVILIAN);
            RoleUtils.changeRoleSilently(bots.getFirst(),role);
            WanghunRole.data(bots.getFirst()).resetRound();
            owner.teleportTo(0,-60,0);bots.getFirst().teleportTo(0,-60,8);
            SREPlayerMoodComponent.KEY.get(owner).setMood(1);
            SREGameTimeComponent.KEY.get(level).setTime(18000);
            game.setGameStatus(SREGameWorldComponent.GameStatus.ACTIVE);game.sync();
        }
        if(tick==25)mc.execute(()->{try{
            var observer=mc.player;var target=mc.level.getPlayerByUUID(bots.getFirst().getUUID());
            check(target!=null,"remote wanghun entity tracked on observer client");
            check(SREClient.gameComponent.isRunning(),"observer client in active match");
            System.out.println("WANGHUN_VIS role="+SREClient.gameComponent.getRole(target)+" mood="+SREPlayerMoodComponent.KEY.get(observer).getMood()+" distance="+observer.distanceTo(target));
            check(WanghunClient.hidden(target),"ordinary high SAN observer actually hides remote phase-one wanghun");
            check(target.isInvisibleTo(observer),"vanilla visibility query hides remote wanghun");
            check(!mc.shouldEntityAppearGlowing(target),"hidden wanghun has no outline");
            int[] vertices={0};
            var recorder=(com.mojang.blaze3d.vertex.VertexConsumer)java.lang.reflect.Proxy.newProxyInstance(AssignmentSmoke.class.getClassLoader(),new Class[]{com.mojang.blaze3d.vertex.VertexConsumer.class},(proxy,method,args)->{
                if(method.getName().equals("addVertex"))vertices[0]++;
                return method.getReturnType()==com.mojang.blaze3d.vertex.VertexConsumer.class?proxy:null;
            });
            net.minecraft.client.renderer.MultiBufferSource buffers=type->recorder;
            var poses=new com.mojang.blaze3d.vertex.PoseStack();
            mc.getEntityRenderDispatcher().render(target,0,0,0,0,0,poses,buffers,15728880);
            check(vertices[0]==0,"actual render dispatcher emits no hidden body equipment shadow or name vertices");
            var mood=SREPlayerMoodComponent.KEY.get(observer);mood.setMood(.79F);
            check(!WanghunClient.hidden(target)&&!target.isInvisibleTo(observer),"low SAN reveals remote wanghun on client");
            mc.getEntityRenderDispatcher().render(target,0,0,0,0,0,poses,buffers,15728880);
            check(vertices[0]>0,"visible comparison really emits player geometry");
            mood.setMood(.8F);
            check(WanghunClient.hidden(target),"client eighty percent boundary hides");
            var originalPosition=target.position();
            target.setPos(observer.position().add(0,0,3));
            check(!WanghunClient.hidden(target),"client exactly three blocks reveals");
            target.setPos(originalPosition);mood.setMood(1);
            var killer=mc.level.getPlayerByUUID(bots.get(16).getUUID());
            var time=SREGameTimeComponent.KEY.get(mc.level);int savedTime=time.getTime();time.time=9600;
            check(target.isInvisibleTo(killer),"actual query respects killer observer at eight minutes");
            time.time=9599;check(!target.isInvisibleTo(killer),"killer observer sees below eight minutes");time.time=savedTime;
            check(java.util.Set.of("亡魂胜利","亡魂勝利","Wanghun Victory").contains(net.minecraft.network.chat.Component.translatable("game.win.star.wanghun").getString()),"legacy settlement subtitle resolves translated victory");
            System.out.println("WANGHUN_ASSIGN_SMOKE_PASS");
        }catch(Throwable e){e.printStackTrace();System.out.println("WANGHUN_SMOKE_FAIL");}finally{mc.stop();}});
    }
}
