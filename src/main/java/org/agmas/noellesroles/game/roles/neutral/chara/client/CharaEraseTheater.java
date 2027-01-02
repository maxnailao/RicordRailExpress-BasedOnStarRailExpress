package org.agmas.noellesroles.game.roles.neutral.chara.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.exmo.sre.loading.CinemaUiBridge;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import io.wifi.starrailexpress.index.TMMSounds;
import static net.exmo.sre.loading.CinemaUiBridge.*;
import static org.agmas.noellesroles.game.roles.neutral.chara.client.CharaEndingInk.*;
import org.agmas.noellesroles.game.roles.neutral.chara.CharaSounds;

import static org.agmas.noellesroles.game.roles.neutral.chara.client.CharaSprite.*;

/** 抉择屏交给案卷的单次演出。所有时间均相对首帧，重排窗口不重置。 */
public final class CharaEraseTheater {
    public static final float REVEAL = 2.50F, DESK = 6.60F;
    private final String name;
    private final boolean victim, refused;
    public final boolean owner;
    private float time;
    private boolean fast;
    private int cue;
    private Burst burst;

    public CharaEraseTheater() {
        var mc = Minecraft.getInstance();
        var choice = mc.screen instanceof CharaEraseChoiceScreen s ? s : null;
        victim = choice != null && choice.victim();
        owner = choice != null && choice.deciding();
        refused = owner && choice.refused();
        name = mc.player == null ? "" : mc.player.getScoreboardName();
    }

    public static boolean full() { return CinemaUiBridge.motionEnabled() && CharaClientConfig.full(); }
    public float time() { return time; }
    public boolean ready() { return time >= DESK; }
    public void skip() { if (time >= REVEAL) fast = true; }

    public void advance(float dt) {
        time = Math.min(9, time + dt * (fast && !ready() ? 5 : 1));
        if (cue == 0 && time >= .22F) { cue++; CharaClientArchive.sound(CharaSounds.ERASE_SLASH); }
        if (cue == 1 && time >= .62F) {
            cue++;
            burst = new Burst();
            Minecraft.getInstance().getSoundManager().play(burst);
        }
        if (burst != null) burst.fade(time);
        if (cue == 2 && time >= 2.15F) {
            cue++;
            close();
            CharaGenocideHud.sound(CharaSounds.CUT_BUTTON, .38F, .58F);
        }
        if (cue == 3 && time >= 3.25F) {
            cue++;
            piano=SimpleSoundInstance.forUI(TMMSounds.UI_PIANO_LOSE,.87F,.48F);
            Minecraft.getInstance().getSoundManager().play(piano);
        }
        if(cue==4 && time>=3.75F){
            cue++;
            close();
            CharaGenocideHud.sound(CharaSounds.GLITCH_NOISE,.44F,.94F);
            CharaGenocideHud.sound(CharaSounds.CUT_BUTTON,.62F,.84F);
        }
        if(cue==5 && time>=4.5F){
            cue++;
            CharaGenocideHud.sound(CharaSounds.CUT_BUTTON,.36F,.52F);
        }
    }

    public void close() {
        if(piano!=null) Minecraft.getInstance().getSoundManager().stop(piano);
        piano=null;
        if (burst != null) burst.finish();
        burst = null;
    }

    private static final class Burst extends net.minecraft.client.resources.sounds.AbstractTickableSoundInstance {
        Burst() {
            super(CharaSounds.ERASE_BURST, net.minecraft.sounds.SoundSource.MASTER,
                    net.minecraft.client.resources.sounds.SoundInstance.createUnseededRandom());
            relative = true;
            attenuation = Attenuation.NONE;
        }
        void fade(float t) {
            volume = Math.clamp((2.15F - t) / 1.0F, 0, 1) * (full() ? 1 : .34F);
            if (full() && t > 1.35F && (int)(t * 18) % 4 == 0) volume *= .24F;
        }
        void finish() { stop(); }
        @Override public void tick() {}
    }

    public float fraction(float from, float to) {
        float x = Math.clamp((time - from) / (to - from), 0, 1);
        return x*x*(3-2*x);
    }

    public static String label(String key) { return CharaClientArchive.text("finale." + key).getString(); }

    private void center(GuiGraphics g, String message, int y, int color) {
        g.drawCenteredString(Minecraft.getInstance().font, CharaFont.text(message), g.guiWidth()/2, y, color);
    }

    private final CharaEndingInk ink=new CharaEndingInk();
    private SimpleSoundInstance piano;

    private void splitName(GuiGraphics g,int x,int y) {
        var font=Minecraft.getInstance().font;
        int left=x-font.width(CharaFont.text(name))/2;
        for(int i=0;i<name.length();i++){
            var letter=CharaFont.text(name.substring(i,i+1));
            float p=(time-.24F-.14F*(1-i/(float)name.length()))/.22F;
            if(p<.36F) g.drawString(font,letter,left,y-4+Math.round(Math.max(0,p)*9*(i%2*2-1)), -1,false);
            else g.drawString(font,CharaFont.text("_"),left,y-4,-1,false);
            shards(g,left+2,y,p,i);
            left+=font.width(letter);
        }
    }

    public void erase(GuiGraphics g) {
        int w=g.guiWidth(), h=g.guiHeight(), x=w/2,y=h/2;
        g.fill(0,0,w,h,0xff000000);
        if(time<.62F){
            if(victim) splitName(g,x,y);
            float wind=fraction(0,.23F);
            float power=1-fraction(.22F,.46F);
            if(refused) shock(g,x,y,77+70*wind,power);
            else blade(g,60+22*wind,power*(owner?1:wind));
            float sweep=fraction(.22F,.46F);
            for(int i=0;i<36*sweep;i++){
                float u=i/36F-.5F,v=(i+1)/36F-.5F;
                beam(g,x-u*w,y+u*u*h*.24F,x-v*w,y+v*v*h*.24F,2,1-fraction(.45F,.62F));
            }
        }
        if(time>=.62F && time<2.16F){
            if(full()) matrix(g);
            else center(g,"999999",y-4,0xffae1f32);
            if(victim){
                float a=fraction(.81F,1.02F)*(1-fraction(1.85F,2.12F));
                g.fill(0,y-13,w,y+13,tint(0x070002,a*.94F));
                ink.type(g,net.minecraft.network.chat.Component.translatable("hud.noellesroles.chara.afterlife.erased").getString(),
                        (time-.9F)*1000,590,a,x,y-4,0,true);
            }
        }
        if(time>.39F && time<.82F){
            float flash=fraction(.39F,.46F)*(float)Math.exp(-14*Math.max(0,time-.46F));
            glow(g,x,y,w,h,flash*.6F);
            g.fill(0,0,w,h,tint(0xffefef,flash*(full()?1:.09F)));
        }
        if(time>1.6F) trace(g,x,y);
    }

    private void trace(GuiGraphics g,int x,int y){
        float a=fraction(1.6F,2.15F)*(1-fraction(3.18F,3.49F));
        float scan=fraction(2.5F,3.19F);
        float r=x*(1-.33F*fraction(2.15F,2.52F));
        glow(g,x,y,x,50,a*.32F);
        float last=0;
        for(int i=1;i<=96;i++){
            float f=i/96F;
            float dy=0;
            if(f<=scan){
                dy=(float)(-5*peak(f,.29,.046)+6*peak(f,.411,.018)-34*peak(f,.453,.021)
                        +14*peak(f,.491,.021)-8*peak(f,.63,.062))*(1-fraction(2.96F,3.19F));
            }
            float px=x-r+2*r*f;
            beam(g,px-r/48,y+last,px,y+dy,1.15F,a*(.49F+.48F*(1-fraction(2.2F,2.5F))));
            if(f<=scan && scan-f<.18F) glow(g,px,y+dy,8,6,a*(1-(scan-f)/.18F)*.65F);
            last=dy;
        }
        float text=fraction(2.79F,3.02F)*(1-fraction(3.23F,3.5F));
        if(text>.025F) center(g,net.minecraft.network.chat.Component.translatable("gui.sre.settlement.chara.flatline").getString(),
                y+23,tint(0xffdddb,text));
    }

    private static double peak(float x,double at,double width) {
        double t=(x-at)/width;
        return Math.exp(-t*t);
    }

    public void backdrop(GuiGraphics g,float clock,float desk,float alpha){
        int w=g.guiWidth(),h=g.guiHeight(),x=w/2,y=h/2;
        float rise=fraction(3.23F,3.54F);
        float split=fraction(3.75F,4.06F);
        float warm=rise*(1-split);
        if(rise<1) g.fill(0,0,w,h,0xff000000);
        g.fillGradient(0,0,w,h,tint(0x080509,alpha*rise),tint(0x210a10,alpha*rise));
        if(time<3.5F) trace(g,x,y);
        if(warm>.01F){
            fillRadialGlow(g,x,y,x,y,tint(0xf4ac42,.42F*warm),0x00ffae00,true);
            drawHeadline(g,"THE MIDNIGHT EXPRESS",x,y+36,9,w-48,tint(0xffdc92,warm),true);
            for(int i=-1;i<=1;i+=2){
                int dx=Math.round(i*split*54),dy=Math.round(i*split*13);
                g.enableScissor(0,i<0?0:y,w,i<0?y:h);
                drawSpinningSprite(g,SpriteId.OUTER_DIAL,x+dx,y+dy,h-32,clock*4,tint(0xffc667,.48F*warm));
                drawHeadline(g,label("report"),x+dx,y-19+dy,31,w-42,tint(0xffe2aa,warm),true);
                g.disableScissor();
            }
        }
        if(time>=3.75F && time<4.29F){
            float p=fraction(3.75F,3.92F),a=1-fraction(3.89F,4.29F);
            float tip=(w+80)*p-40;
            beam(g,-40,y+(.25F+20F/w)*h,tip,y+(.25F-.5F*tip/w)*h,full()?4:2,a);
            for(int i=0;i<15;i++) shards(g,i*w/14F,y+(.25F-i/28F)*h,(time-3.75F-i*.009F)*2.6F,i);
        }
        float moon=split*alpha*(1-.76F*desk);
        glow(g,x,y,x*.88F,y*1.22F,moon*.45F);
        drawSpinningSprite(g,SpriteId.OUTER_DIAL,x,y,h-22,full()?clock*3:0,tint(0xff3343,moon*.32F));
        dust(g,clock,moon);
    }

    public void caption(GuiGraphics g,int y){
        if(owner) ink.type(g,label("remember"),(time-5.52F)*1000,465,1-fraction(6.31F,6.6F),g.guiWidth()/2,y,0,false);
    }

    private static final float[] RADII={0,.56F,.68F,.71F,.74F,.8F,.87F,.94F,.99F,1.03F};
    private static final int[] WAX={0x8a1627,0x590714,0x410713,0xd4504b,0x610d1a,0x39000a,0x951527,0xc53738,0x610917,0x200008};

    public void stamp(GuiGraphics g,float x,float y,float r,String label,float a){
        float land=fraction(4.29F,4.52F);
        a*=land;
        if(a<.025F) return;
        float wave=fraction(4.48F,4.99F);
        if(full()){
            r*=1+.55F*(1-land)-.08F*(float)Math.sin(wave*Math.PI*2)*(1-wave);
            shock(g,x,y,r*(1+wave*1.6F),a*(1-wave));
        }
        var b=quads(g,false);
        var m=g.pose().last().pose();
        float px=1,py=0;
        for(int i=1;i<=96;i++){
            double angle=i*Math.PI/48;
            float wobble=1+.025F*(float)Math.sin(angle*7)+.015F*(float)Math.sin(angle*13);
            float ux=(float)Math.cos(angle)*wobble,uy=(float)Math.sin(angle)*wobble;
            float light=.86F-.14F*uy;
            for(int k=1;k<RADII.length;k++){
                float ri=RADII[k-1]*r,ro=RADII[k]*r;
                int inner=tint(WAX[k-1],a*light),outer=tint(WAX[k],k==WAX.length-1?0:a*light);
                putQuad(b,m,x+px*ri,y+py*ri,inner,x+ux*ri,y+uy*ri,inner,
                        x+ux*ro,y+uy*ro,outer,x+px*ro,y+py*ro,outer);
            }
            px=ux;py=uy;
        }
        for(int side:new int[]{-1,1}){
            float dx=r*side;
            putStrokeSegment(b,m,x+.54F*dx,y-.88F*dx,x+.21F*dx,y-.58F*dx,1.7F,tint(0x190408,a));
            putStrokeSegment(b,m,x+.21F*dx,y-.58F*dx,x+.34F*dx,y-.36F*dx,1,tint(0x270610,a));
            putStrokeSegment(b,m,x+.23F*dx,y-.55F*dx,x+.07F*dx,y-.5F*dx,.7F,tint(0xff7e70,a));
        }
        drawHeadline(g,label,Math.round(x),Math.round(y-r*.31F),Math.round(r*.51F),Math.round(1.22F*r),tint(0xffd9cb,a),false);
    }

    private void matrix(GuiGraphics graphics) {
        int width = graphics.guiWidth(), height = graphics.guiHeight(), elapsed = (int)(time*1000);
        float slam = Math.max(0, (805 - elapsed) / 110F);
        float scale = 1 + .18F * slam * slam;
        float squeeze = 1-fraction(1.35F,2.16F);
        graphics.pose().pushPose();
        graphics.pose().translate(width / 2F, height / 2F, 0);
        graphics.pose().scale(scale, scale * squeeze, 1);
        graphics.pose().translate(-width / 2F, -height / 2F, 0);
        boolean shake = time < 1.35F && CharaClientConfig.full() && !io.wifi.starrailexpress.SREClientConfig.instance().disableScreenShake;
        var random = ThreadLocalRandom.current();
        int cellW = Math.max(18, width / 18);
        int cellH = Math.max(20, Math.round(cellW * ((float) DMG_NUM.height / DMG_NUM.width)));
        int jitterX = shake ? random.nextInt(-cellW / 2, cellW / 2 + 1) : 0;
        int jitterY = shake ? random.nextInt(-cellH / 2, cellH / 2 + 1) : 0;
        int cols = width / cellW + 4;
        int rows = height / cellH + 4;
        int originX = -cellW * 2 + jitterX;
        int originY = -cellH * 2 + jitterY;
        graphics.flush();
        if (DMG_NUM.ensureReady()) {
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            RenderSystem.enableBlend();
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, DMG_NUM.texture);
            var matrix = graphics.pose().last().pose();
            var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            int color = 0xFF000019 | (int)(255 - 176 * fraction(1.35F,2.15F)) << 16;
            float missing = fraction(1.35F, 2.42F);
            int stride = Math.max(1, (rows - 4) / 3);
            int glitch = random.nextInt(stride);
            for (int row = 0; row < rows; row++) {
                int tear = shake && (row + glitch) % stride == 0 ? random.nextInt(-cellW, cellW + 1) : 0;
                if (time > 1.35F) tear += (int)(missing * cellW * (row % 5 - 2));
                int top = originY + row * cellH;
                int bottom = top + cellH - 2;
                for (int col = 0; col < cols; col++) {
                    if (missing > 0 && ((row * 157 + col * 47 + row * col * 11) % 101) < missing * 98) continue;
                    int left = originX + tear + col * cellW;
                    int right = left + cellW - 2;
                    buffer.addVertex(matrix, left, top, 0).setUv(.9F, 0).setColor(color);
                    buffer.addVertex(matrix, left, bottom, 0).setUv(.9F, 1).setColor(color);
                    buffer.addVertex(matrix, right, bottom, 0).setUv(1, 1).setColor(color);
                    buffer.addVertex(matrix, right, top, 0).setUv(1, 0).setColor(color);
                }
            }
            var mesh = buffer.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
            RenderSystem.disableBlend();
        }
        graphics.pose().popPose();
    }
}
