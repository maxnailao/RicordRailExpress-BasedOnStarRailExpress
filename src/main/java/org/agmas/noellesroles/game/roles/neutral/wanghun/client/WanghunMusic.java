package org.agmas.noellesroles.game.roles.neutral.wanghun.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.neutral.wanghun.WanghunRules;
import java.io.IOException;
import java.util.UUID;

/** 原创召唤与审判配乐。自然切阶段保留同一音频流，晚加入与回溯按服务端进度定位。 */
public final class WanghunMusic {
    public static final ResourceLocation FILE=Noellesroles.id("sounds/wanghun/music/trial.ogg");
    public static final ResourceLocation SEQUENCE_FILE=Noellesroles.id("sounds/wanghun/music/summoning_trial.ogg");
    private static Track playing;
    private static UUID owner;
    private static long timelineStart;
    private static volatile int offset;
    private static long attemptedAt;
    private static volatile long generation;
    private static long starts;
    private static volatile long decodedBytes;
    private WanghunMusic(){}
    public static int offsetTicks(){return offset;}
    public static boolean requested(){return playing!=null;}
    public static boolean active(){return playing!=null&&Minecraft.getInstance().getSoundManager().isActive(playing);}
    public static long decodedBytes(){return decodedBytes;}
    public static ResourceLocation requestedFile(){return playing==null?null:playing.file;}
    public static long generation(){return generation;}
    public static long starts(){return starts;}
    public static void clear(){
        if(playing!=null){playing.finish();Minecraft.getInstance().getSoundManager().stop(playing);}
        playing=null;owner=null;timelineStart=0;offset=0;attemptedAt=0;decodedBytes=0;generation++;
    }
    static void tick(Minecraft client){
        if(client.level==null){clear();return;}
        var state=WanghunClient.states.values().stream().filter(t->"SUMMONING".equals(t.getString("phase"))
                ||"TRIAL".equals(t.getString("phase"))).findFirst().orElse(null);
        if(state==null){clear();return;}
        UUID id=state.getUUID("owner");long deadline=state.getLong("end");
        long now=client.level.getGameTime();
        boolean summoning="SUMMONING".equals(state.getString("phase"));
        // 给阶段同步包留下极短到达窗口，避免客户端在截止刻抢先截断连续曲目。
        if(now>=deadline+(summoning?10:0)){clear();return;}
        int duration=summoning?WanghunRules.SUMMON_TICKS:WanghunRules.TRIAL_TICKS;
        long stageStart=deadline-duration;
        boolean continueSequence=!summoning&&playing!=null&&id.equals(owner)&&SEQUENCE_FILE.equals(playing.file)
                &&timelineStart==stageStart-WanghunRules.SUMMON_TICKS;
        var file=summoning||continueSequence?SEQUENCE_FILE:FILE;
        long requestedStart=stageStart-(continueSequence?WanghunRules.SUMMON_TICKS:0);
        if(playing!=null&&id.equals(owner)&&file.equals(playing.file)&&timelineStart==requestedStart
                &&(active()||now-attemptedAt<WanghunRules.MUSIC_RETRY_TICKS))return;
        clear();owner=id;timelineStart=requestedStart;
        // 与项目其他全局职业配乐一致使用主音量，关闭原版随机音乐不会误关审判曲。
        // 尊重主音量静音，不改用户设置，恢复音量后下一刻可重新发起播放。
        if(client.options.getSoundSourceVolume(SoundSource.MASTER)<=0)return;
        int length=SEQUENCE_FILE.equals(file)?WanghunRules.SUMMON_TICKS+WanghunRules.TRIAL_TICKS:WanghunRules.TRIAL_TICKS;
        offset=(int)Math.clamp(now-timelineStart,0,length);
        attemptedAt=now;
        playing=new Track(file);starts++;client.getSoundManager().play(playing);
    }
    /** 在音频工作线程丢弃前段 PCM，保持原版流式播放和主音量控制。 */
    public static AudioStream seek(AudioStream stream,int ticks){
        long remaining=(long)(stream.getFormat().getFrameRate()*stream.getFormat().getFrameSize()*ticks/20D);
        try{
            while(remaining>0){var data=stream.read((int)Math.min(65536,remaining));int count=data.remaining();if(count==0)break;remaining-=count;}
            return stream;
        }catch(IOException error){try{stream.close();}catch(IOException ignored){}throw new java.util.concurrent.CompletionException(error);}
    }
    /** 记录真正送到声源的 PCM 数据，测试可区分请求与实际解码播放。 */
    public static AudioStream monitor(AudioStream stream,int ticks,long expectedGeneration) {
        var positioned=seek(stream,ticks);
        return new AudioStream(){
            public javax.sound.sampled.AudioFormat getFormat(){return positioned.getFormat();}
            public java.nio.ByteBuffer read(int count)throws IOException{
                var bytes=positioned.read(count);if(generation==expectedGeneration)decodedBytes+=bytes.remaining();return bytes;
            }
            public void close()throws IOException{positioned.close();}
        };
    }
    private static final class Track extends AbstractTickableSoundInstance {
        final ResourceLocation file;
        Track(ResourceLocation file){super(SoundEvent.createVariableRangeEvent(Noellesroles.id(
                SEQUENCE_FILE.equals(file)?"wanghun.summoning":"wanghun.trial")),SoundSource.MASTER,RandomSource.create());
            this.file=file;
            relative=true;attenuation=Attenuation.NONE;looping=false;volume=.65F;}
        @Override public void tick(){}
        void finish(){stop();}
    }
}
