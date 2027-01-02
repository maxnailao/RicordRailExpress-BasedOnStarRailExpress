package org.agmas.noellesroles.game.roles.neutral.wanghun.client;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 裂隙竖瞳：按整局种子在全地图定义随机位置，客户端仅缓存已加载墙面，不改变方块或玩法。 */
public final class WanghunWallEyes {
    private static final int LIMIT=512, SCAN_BUDGET=768, CELL=4, SAMPLES=4;
    private static final float SIZE_SCALE=1, GLOW=.7F;
    private static final Direction[] FACES={Direction.NORTH,Direction.SOUTH,Direction.WEST,Direction.EAST};
    private static final ArrayList<BlockPos> OFFSETS=new ArrayList<>();
    private static final RenderType LAYER=RenderType.create("wanghun_wall_eyes",DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,65536,false,false,RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setOutputState(RenderStateShard.WEATHER_TARGET)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setCullState(RenderStateShard.NO_CULL).createCompositeState(false));
    private static final MultiBufferSource.BufferSource BUFFER=MultiBufferSource.immediate(new ByteBufferBuilder(65536));
    private record Face(BlockPos block,Direction direction) {}
    private record Eye(Face face,long seed,long appearedAt) {}
    private static final Map<Face,Eye> eyes=new HashMap<>();
    private static BlockPos scanOrigin;
    private static UUID owner;
    private static long round,openedAt,lastMillis,layoutSeed;
    private static double time;
    private static int cursor,lastDrawn,lastProbes,scanRadius;
    private static boolean active;
    private WanghunWallEyes() {}
    public static int count(){return eyes.size();}
    public static int lastDrawn(){return lastDrawn;}
    public static int lastProbes(){return lastProbes;}
    public static void clear(){eyes.clear();scanOrigin=null;owner=null;round=layoutSeed=0;cursor=lastDrawn=lastProbes=0;active=false;openedAt=lastMillis=0;time=0;}

    /** 全局布局与相机、观察者及扫描顺序无关，同局各客户端一致，每局重新随机。 */
    public static long layoutSeed(UUID owner,long generation){return mix(owner.getMostSignificantBits()^owner.getLeastSignificantBits()^mix(generation));}
    public static BlockPos candidate(long layout,int cellX,int cellY,int cellZ,int sample){
        long n=mix(layout^((long)cellX*73428767)^((long)cellY*912931)^((long)cellZ*43828913)^((long)sample*17473631));
        return new BlockPos(cellX*CELL+(int)(n&3),cellY*CELL+(int)((n>>>8)&3),cellZ*CELL+(int)((n>>>16)&3));
    }

    static void tick(Minecraft client) {
        var state=WanghunClient.states.values().stream().filter(t->"SUMMONING".equals(t.getString("phase"))
                ||"TRIAL".equals(t.getString("phase"))).findFirst().orElse(null);
        if(client.level==null||client.player==null||state==null){clear();return;}
        UUID id=state.getUUID("owner");long generation=state.getLong("generation");
        long seedForRound=state.contains("eyeSeed")?state.getLong("eyeSeed"):layoutSeed(id,generation);
        if(!id.equals(owner)||round!=generation||layoutSeed!=seedForRound){clear();owner=id;round=generation;layoutSeed=seedForRound;openedAt=Util.getMillis();}
        active=true;clock();lastProbes=0;
        var camera=client.gameRenderer.getMainCamera().getPosition();
        // 生成覆盖整个已加载视距和世界高度；并非围绕亡魂或某个技能目标生成。
        int radius=Math.max(32,client.options.getEffectiveRenderDistance()*16);
        if(OFFSETS.isEmpty()||scanRadius!=radius){
            scanRadius=radius;OFFSETS.clear();int cells=(radius+CELL-1)/CELL;
            for(int x=-cells;x<=cells;x++)for(int z=-cells;z<=cells;z++)OFFSETS.add(new BlockPos(x,0,z));
            OFFSETS.sort(Comparator.comparingInt(p->p.getX()*p.getX()+p.getZ()*p.getZ()));cursor=0;
        }
        BlockPos origin=new BlockPos(Math.floorDiv((int)Math.floor(camera.x),CELL),Math.floorDiv((int)Math.floor(camera.y),CELL),Math.floorDiv((int)Math.floor(camera.z),CELL));
        if(!origin.equals(scanOrigin)){scanOrigin=origin;cursor=0;}
        eyes.values().removeIf(eye->eye.face.block.distToCenterSqr(camera.x,camera.y,camera.z)>(double)(radius+8)*(radius+8)
                ||!valid(client.level,eye.face));
        int minY=Math.floorDiv(client.level.getMinBuildHeight(),CELL),maxY=Math.floorDiv(client.level.getMaxBuildHeight()-1,CELL);
        int layers=Math.max(maxY-scanOrigin.getY(),scanOrigin.getY()-minY)*2+1;
        for(int checked=0;checked<SCAN_BUDGET;checked++){
            int n=cursor++,sample=n%SAMPLES,column=n/SAMPLES%OFFSETS.size(),layer=n/SAMPLES/OFFSETS.size();
            if(layer>=layers){cursor=0;continue;}
            int dy=layer==0?0:((layer+1)/2)*(layer%2==1?1:-1),y=scanOrigin.getY()+dy;
            if(y<minY||y>maxY)continue;
            var offset=OFFSETS.get(column);
            var pos=candidate(layoutSeed,scanOrigin.getX()+offset.getX(),y,scanOrigin.getZ()+offset.getZ(),sample);lastProbes++;
            long seed=mix(layoutSeed^pos.asLong());
            if(!client.level.hasChunkAt(pos))continue;
            var block=client.level.getBlockState(pos);if(!block.isSolidRender(client.level,pos))continue;
            for(var direction:FACES){
                var face=new Face(pos,direction);if(eyes.containsKey(face)||!valid(client.level,face))continue;
                if(eyes.size()<LIMIT)eyes.put(face,new Eye(face,mix(seed+direction.get3DDataValue()*173L),openedAt));
            }
        }
    }
    private static boolean valid(ClientLevel level,Face face){
        if(!level.hasChunkAt(face.block))return false;
        var block=level.getBlockState(face.block);
        if(!block.isSolidRender(level,face.block)||!block.isFaceSturdy(level,face.block,face.direction))return false;
        var adjacent=face.block.relative(face.direction);
        return level.hasChunkAt(adjacent)&&level.getBlockState(adjacent).getCollisionShape(level,adjacent).isEmpty();
    }
    private static double clock(){
        long now=Util.getMillis();if(lastMillis!=0&&!Minecraft.getInstance().isPaused())time+=Math.max(0,now-lastMillis)/1000D;
        lastMillis=now;return time;
    }
    static void render(WorldRenderContext context){
        lastDrawn=0;if(!active||context.world()==null||context.matrixStack()==null||eyes.isEmpty())return;
        double now=clock();var camera=context.camera().getPosition();var poses=context.matrixStack();
        poses.pushPose();poses.translate(-camera.x,-camera.y,-camera.z);
        var v=BUFFER.getBuffer(LAYER);
        for(var eye:eyes.values()){
            var block=eye.face.block;var direction=eye.face.direction;var normal=direction.getNormal();
            double x=block.getX()+.5+normal.getX()*.508,y=block.getY()+.5,z=block.getZ()+.5+normal.getZ()*.508;
            double distance=(x-camera.x)*(x-camera.x)+(y-camera.y)*(y-camera.y)+(z-camera.z)*(z-camera.z);
            if(distance>(double)scanRadius*scanRadius||(camera.x-x)*normal.getX()+(camera.z-z)*normal.getZ()<=0)continue;
            float fade=(float)Math.clamp((scanRadius-Math.sqrt(distance))/8,0,1);
            double age=(Util.getMillis()-Math.max(openedAt,eye.appearedAt))/1000D;
            fade*=smooth(age/.6);if(fade<.001)continue;
            double phase=(now+unit(eye.seed)*7)%6.5;
            float open=smooth(age/.9)*(1-.96F*(float)Math.max(0,1-Math.abs(phase-4.5)/.16));
            float size=(.34F+(float)unit(mix(eye.seed))*.16F)*SIZE_SCALE;
            float yaw=switch(direction){case NORTH->(float)Math.PI;case WEST->-(float)Math.PI/2;case EAST->(float)Math.PI/2;default->0;};
            poses.pushPose();poses.translate(x,y,z);poses.mulPose(new Quaternionf().rotationY(yaw));
            draw(v,poses.last().pose(),size,open,fade,now,eye.seed);
            poses.popPose();lastDrawn++;
        }
        poses.popPose();BUFFER.endBatch();
    }
    private static void draw(VertexConsumer v,Matrix4f m,float size,float open,float fade,double time,long seed){
        // 由细带构成的像素裂口与热边，面积随睁眼连续变化。
        for(int i=0;i<24;i++){
            float a=-1+i/12F,b=a+1/12F,mid=(a+b)*.5F;
            float shape=(float)Math.pow(Math.max(0,1-Math.abs(mid)),.7);
            float h=.31F*shape*open;
            rect(v,m,a*size,-h*size-.07F,b*size,h*size+.07F,0xBC2342,fade*GLOW*.08F);
            rect(v,m,a*size,-h*size-.04F,b*size,h*size+.04F,0xBC2342,fade*GLOW*.16F);
            rect(v,m,a*size,-h*size-.025F,b*size,h*size+.025F,0x150910,fade);
            rect(v,m,a*size,-h*size-.010F,b*size,h*size+.010F,0x76172D,fade);
            rect(v,m,a*size,-h*size,b*size,h*size,Math.abs(mid)<.45?0xDE3652:0xA71D39,fade);
        }
        float pupil=(float)Math.sin(time*.6+unit(seed)*6.28)*size*.1F;
        rect(v,m,pupil-size*.075F,-size*.29F*open,pupil+size*.075F,size*.29F*open,0x160711,fade);
        rect(v,m,pupil-size*.21F,-size*.14F*open,pupil-size*.13F,-size*.06F*open,0xF3A6A4,fade*.7F);
        for(int i=0;i<3;i++){
            float x=(-.55F+i*.47F)*size,len=size*(.6F+(float)unit(mix(seed+i+4))*.5F);
            rect(v,m,x,size*.14F,x+.014F,size*.14F+len,0x76172B,fade*open*.75F);
            float y=size*.25F+(float)((time*.35+unit(seed+i))%1)*len;
            rect(v,m,x-.004F,y,x+.013F,y+.026F,0xB8233C,fade*open*.7F);
        }
    }
    private static void rect(VertexConsumer v,Matrix4f m,float x1,float y1,float x2,float y2,int rgb,float alpha){
        int color=(Math.clamp(Math.round(alpha*255),0,255)<<24)|rgb;
        v.addVertex(m,x1,-y1,.001F).setColor(color);v.addVertex(m,x1,-y2,.001F).setColor(color);
        v.addVertex(m,x2,-y2,.001F).setColor(color);v.addVertex(m,x2,-y1,.001F).setColor(color);
    }
    private static float smooth(double t){t=Math.clamp(t,0,1);return(float)(t*t*(3-2*t));}
    private static long mix(long n){n^=n>>>30;n*=0xbf58476d1ce4e5b9L;n^=n>>>27;n*=0x94d049bb133111ebL;return n^(n>>>31);}
    private static double unit(long n){return(n&0xFFFFFF)/16777216D;}
}
