package org.agmas.noellesroles.game.apocalypse.client;

import io.wifi.starrailexpress.client.SREClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSavedData;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSavedData.*;
import org.agmas.noellesroles.game.apocalypse.ApocalypseManager.Knight;
import org.lwjgl.glfw.GLFW;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import static java.lang.Math.*;
import static org.agmas.noellesroles.game.apocalypse.client.ApocalypseCinematic.drawLabel;
import static org.agmas.noellesroles.game.apocalypse.client.ApocalypseVector2D.fade;
import static org.agmas.noellesroles.game.apocalypse.client.ChronicleClient.label;

@Environment(EnvType.CLIENT)
public final class ChronicleScreen extends Screen {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm").withZone(ZoneId.systemDefault());
    private static final Knight[] SEALS = Knight.values();
    private static final int GOLD = 0xffefc677, SILVER = 0xffbdc5d3, BRASS = 0xff89653c, EMBER = 0xffff7254;
    private static final int W = 600, H = 344, CX = 174, CY = 185, CARD = 83, VIEW = 266;
    private static final int[] X = {54,116,232,294,109,239,174};
    private static final int[] Y = {196,290,290,196,129,129,66};
    private final Screen parent;
    private final double[] hover = new double[7];
    private long openAtMs = 0L, lastFrame, replayAtMs;
    private double t, open;
    private float scale, left, top;
    private int selectedSlot = -1, hovered = -1, replayingCycleIndex = -1, scroll, slide;
    private boolean history, dragging;
    private ApocalypseChronicleSavedData data;
    private CycleRecord replay;

    public ChronicleScreen(Screen parent) {
        super(label("title"));
        this.parent = parent;
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public void renderBackground(GuiGraphics g, int mx, int my, float partial) {}

    private InscriptionRecord entry(int i) {
        if (i == 6) return null;
        return replay == null ? data.inscription(SEALS[i]) : replay.seals().get(SEALS[i]);
    }

    private int act() { return replay == null ? data.currentAct().ordinal()+1 : 3; }
    private int accent() { return replay != null && replay.era() != Era.DAWN ? EMBER : GOLD; }
    private int color(int i) { return i == 6 ? accent() : ApocalypseClient.SEAL_COLORS[i]; }
    private int radius(int i) { return i < 4 ? 16 : i == 6 ? 22 : 20; }
    private String id(int i) { return i == 6 ? "seventh" : SEALS[i].id(); }
    private static String date(long stamp) { return DATE.format(Instant.ofEpochMilli(stamp)); }

    private void inspect(int index) {
        if (index != replayingCycleIndex) replayAtMs = Util.getMillis();
        replayingCycleIndex = index;
        replay = index < 0 ? null : data.history().get(index);
        selectedSlot = 6;
        if (act() == 3) return;
        long newest = -1;
        for (int i=0;i<6;i++) {
            var seal = entry(i);
            if (seal != null && seal.timestamp() >= newest) {
                newest = seal.timestamp();
                selectedSlot = i;
            }
        }
    }

    private int hit(double x, double y) {
        for (int i=0;i<7;i++) if (hypot(x-X[i],y-Y[i]) <= radius(i)+4) return i;
        return -1;
    }

    private void text(GuiGraphics g, Component value, int x, int y, float size, int width, int color) {
        drawLabel(g,font,value,x,y,size,width,fade(color,open));
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        long now = Util.getMillis();
        if (openAtMs == 0) openAtMs = lastFrame = now;
        open = 1-pow(1-min(1,(now-openAtMs)/420.),3);
        t = (now-openAtMs)*.001;
        slide = (int)(28*(1-open));
        scale = min(width/(float)W,height/(float)H);
        left = (width-W*scale)/2;
        top = (height-H*scale)/2;
        g.fillGradient(0,0,width,height,0xef090b14,0xf71c1214);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(left,top,0);
        pose.scale(scale,scale,1);
        if (data != ChronicleClient.snapshot) {
            data = ChronicleClient.snapshot;
            if (data != null) {
                int index = replay == null ? -1 : data.history().indexOf(replay);
                if (selectedSlot < 0 || replay != null) inspect(index);
                scroll = min(scroll,limit());
            }
        }
        if (data == null) {
            text(g,label("empty"),300,165,1,240,SILVER);
        } else {
            double x = (mx-left)/scale, y = (my-top)/scale;
            int node = hit(x,y);
            if (node != hovered && node >= 0) ApocalypseSounds.ui(SoundEvents.UI_BUTTON_CLICK.value(),1.6f,.09f);
            hovered = node;
            for (int i=0;i<7;i++) hover[i] += ((i==node?1:0)-hover[i])*(1-exp((lastFrame-now)/85.));
            header(g,x,y);
            dial(g);
            pose.pushPose();
            pose.translate(slide,0,0);
            g.fillGradient(348,39,593,336,0xff241d20,0xff0d0e17);
            g.renderOutline(348,39,245,297,BRASS);
            g.renderOutline(352,43,237,289,0xff523f32);
            if (history) archive(g,x-slide,y);
            else dossier(g);
            pose.popPose();
        }
        lastFrame = now;
        pose.popPose();
    }

    private void button(GuiGraphics g, int x, int w, Component title, boolean active, double mx, double my) {
        boolean hot = mx>=x && mx<x+w && my>=6 && my<30;
        g.fill(x,6,x+w,30,hot ? 0xff584031 : active ? 0xff392a20 : 0xff19181f);
        g.fill(x,28,x+w,30,hot || active ? GOLD : BRASS);
        text(g,title,x+w/2,13,1,w-7,active || hot ? GOLD : SILVER);
    }

    private Component era(CycleRecord record) {
        return label(record.era()==Era.DAWN ? "dawn" : "ashes",record.cycle());
    }

    private void header(GuiGraphics g, double x, double y) {
        g.fill(0,0,W,34,0xff16141b);
        g.fill(0,33,W,34,BRASS);
        text(g,title,67,11,1.3f,121,GOLD);
        g.renderOutline(132,8,24,20,BRASS);
        text(g,Component.literal("I".repeat(act())),144,13,1,20,accent());
        int end = replay == null ? 342 : 277;
        g.fill(162,7,end,29,0xff332726);
        text(g,replay==null ? label("heading",data.cycleNumber(),act()) : label("replay_banner",era(replay)),
                (162+end)/2,13,1,end-169,replay==null ? SILVER : GOLD);
        if (replay!=null) button(g,279,64,label("return_live"),true,x,y);
        button(g,348,94,label("tab_dossier"),!history,x,y);
        button(g,445,94,label("tab_history"),history,x,y);
        button(g,542,51,Component.literal("ESC ×"),false,x,y);
    }

    private void dial(GuiGraphics g) {
        int count = 0, dual = 0, total = act()==1 ? 4 : 2;
        for (int i=0;i<6;i++) if (entry(i)!=null) {
            if (i>=4) dual++;
            else count++;
        }
        if (act()!=1) count = dual;
        try (var v = ApocalypseVector2D.begin(g,false)) {
            double ripple = sin(PI*min(1,(Util.getMillis()-replayAtMs)/420.));
            double r = 144*(.68+.32*open)-8*ripple;
            v.disc(CX,CY,r,0xff232130,0xff080913);
            v.radialGlow(CX,CY,r,fade(accent(),(act()==3?.25:.07)+ripple*.28));
            for (int k=0;k<3;k++) {
                double orbit = r*(k==0?1:k==1?.84:.60), turn = t*(k==1?-.065:.045);
                v.ring(CX,CY,orbit,.85,0,TAU,128,k==1?0xff675765:BRASS);
                for (int j=0;j<72;j++) {
                    double a = turn+j*PI/36;
                    v.glowLine(CX+orbit*cos(a),CY+orbit*sin(a),a+PI,j%6==0?6:2,.68,
                            fade(k==1?SILVER:GOLD,j%6==0?.8:.32));
                }
            }
            v.glowRing(CX,CY,86,1,-2.43,.86,32,GOLD);
            v.glowRing(CX,CY,86,1,-PI/2,.86,32,EMBER);
            if (act()==3) {
                v.godRays(CX,Y[6],39,t*.18,14,fade(accent(),.38));
                v.radialGlow(CX,Y[6],54,fade(accent(),.5+.12*sin(2*t)));
            }
            for (int i=0;i<7;i++) {
                boolean lit = i==6 ? act()==3 : entry(i)!=null;
                int c = color(i), x = X[i], y = Y[i], size = radius(i);
                double focus = hover[i], f = (t*.38+i*.23)%1;
                v.glowSegment(x,y,CX,CY,1+focus,fade(c,(lit?.55:.13)+.4*focus));
                if (lit) v.radialGlow(x+(CX-x)*f,y+(CY-y)*f,4,c);
                v.radialGlow(x,y,size*(1.7+focus*.55),fade(c,(lit?.65:.17)+focus*.32));
                v.disc(x,y,size,lit?0xff52302b:0xff252332,0xff100d15);
                v.ring(x,y,size,1,0,TAU,52,lit?c:BRASS);
                v.starPolygon(x,y,size-2,t*.08,8,2,.62,fade(c,.52));
                if (focus>.02) v.ring(x,y,size+2+focus,1,0,TAU,52,fade(SILVER,focus));
                if (selectedSlot==i) for (int j=0;j<4;j++)
                    v.glowRing(x,y,size+5,1.35,t*.56+j*PI/2,.72,12,GOLD);
                if (i==6) {
                    v.starPolygon(x,y,17,-PI/2,7,3,1.1,lit?accent():SILVER);
                    for (int j=0;j<dual;j++) {
                        int sign = j==0?1:-1;
                        int glow = fade(accent(),.75+.25*sin(t*3));
                        v.glowSegment(x,y,x+7*sign,y-4,1.3,glow);
                        v.glowSegment(x+7*sign,y-4,x+17*sign,y+12,1,glow);
                    }
                }
            }
            v.disc(CX,CY,39,0xff31242a,0xff110f18);
            v.ring(CX,CY,39,2,0,TAU,80,BRASS);
            if (count>0) v.glowRing(CX,CY,39,2,-PI/2,TAU*count/total,80,accent());
        }
        for (int i=0;i<6;i++) {
            if (entry(i)!=null) flag(g,i,X[i],Y[i],1);
            text(g,label(id(i)),X[i],Y[i]+radius(i)+7,.88f,87,entry(i)==null?SILVER:GOLD);
        }
        text(g,label("seventh"),CX,96,.9f,74,accent());
        text(g,Component.literal("I".repeat(act())),CX,CY-17,2,50,accent());
        text(g,Component.literal(count+" / "+total),CX,CY+9,1,52,SILVER);
    }

    private void flag(GuiGraphics g, int i, int x, int y, int size) {
        g.blitSprite(ApocalypseClient.knightFlagSprite(id(i)),x-7*size,y-17*size/2,14*size,17*size);
    }

    private Component seventhStatus() {
        if (replay!=null) return era(replay);
        if (act()==3) return label("finale");
        if (act()==2 && entry(4)!=null && entry(5)!=null) {
            boolean judge = SREClient.gameComponent!=null && SREClient.gameComponent.isRunning()
                    && (ApocalypseClient.revealedMask() & 32)!=0;
            return label(judge ? "suppressed" : "ready");
        }
        return label("status_pending");
    }

    private void dossier(GuiGraphics g) {
        int i = selectedSlot, x = 470;
        var record = entry(i);
        boolean lit = i==6 ? act()==3 : record!=null;
        int c = color(i);
        g.fill(364,144,577,145,BRASS);
        g.fill(364,257,577,258,BRASS);
        try (var v = ApocalypseVector2D.begin(g,false)) {
            v.radialGlow(x,84,46,fade(c,.42));
            v.disc(x,84,29,0xff903333,0xff3b121a);
            v.starPolygon(x,84,32,t*.035,16,3,.85,GOLD);
            v.ring(x,84,24,1.3,0,TAU,64,GOLD);
            if (i==6) v.starPolygon(x,84,20,-PI/2,7,3,1.3,accent());
        }
        if (i<6) {
            if (!lit) g.setColor(.58f,.58f,.66f,.42f);
            flag(g,i,x,84,2);
            if (!lit) g.setColor(1,1,1,1);
        }
        text(g,Component.literal("I".repeat(i<4?1:i<6?2:3)+"   ·   ").append(label(id(i))),x,123,1.26f,208,GOLD);
        g.fill(383,151,557,168,lit?0xff423121:0xff292932);
        text(g,i==6 ? seventhStatus() : label(lit?"status_inscribed":"status_sealed"),x,155,1,168,lit?GOLD:SILVER);
        if (record!=null) {
            text(g,Component.literal(record.carrierName()),x,175,1.18f,211,0xffffefd4);
            text(g,label("round",record.roundIndex()),404,192,.9f,77,SILVER);
            text(g,label("inscribed_at",date(record.timestamp())),510,192,.9f,131,SILVER);
        } else if (i==6 && replay!=null) {
            text(g,Component.literal(date(replay.finishedAt())),x,181,1,210,SILVER);
        }
        int y = 212;
        for (var line : font.split(label("lore."+id(i)),206)) {
            if (open>.03) g.drawCenteredString(font,line,x,y,fade(0xffdbc7a7,open));
            y += 12;
        }
        int sum = 0;
        for (int j=0;j<6;j++) {
            boolean marked = entry(j)!=null;
            if (marked) sum++;
            int dx = 370+j*13;
            g.fill(dx,272,dx+6,278,marked?color(j):0xff48444a);
        }
        text(g,label("total",sum),515,271,.95f,126,GOLD);
        if (replay==null) text(g,label("count",data.actAwakeningCount()),x,289,.95f,209,SILVER);
        text(g,replay==null && data.pendingActTransition() ? label("transition_wait") : seventhStatus(),
                x,309,1,214,accent());
    }

    private int limit() { return max(0,data.history().size()*CARD-VIEW); }

    private void archive(GuiGraphics g, double mx, double my) {
        var records = data.history();
        text(g,label(records.isEmpty() ? "empty" : "click_replay_hint"),470,49,.92f,215,GOLD);
        if (records.isEmpty()) return;
        g.pose().pushPose();
        g.pose().setIdentity();
        g.enableScissor(round(left+(355+slide)*scale),round(top+63*scale),
                round(left+(584+slide)*scale),round(top+(63+VIEW)*scale));
        g.pose().popPose();
        for (int i=scroll/CARD;i<records.size() && i*CARD-scroll<VIEW;i++) {
            var record = records.get(i);
            int y = 63+i*CARD-scroll, c = record.era()==Era.DAWN ? GOLD : EMBER;
            boolean active = replayingCycleIndex==i || mx>=357 && mx<578 && my>=y && my<y+CARD-4;
            g.fill(357,y,578,y+CARD-4,active?0xff392829:0xff13141e);
            g.renderOutline(357,y,221,CARD-4,active?c:0xff594536);
            try (var v = ApocalypseVector2D.begin(g,false)) {
                v.radialGlow(372,y+15,13,fade(c,.65));
                v.starPolygon(372,y+15,9,-PI/2,record.era()==Era.DAWN?8:7,3,.92,c);
            }
            text(g,era(record),425,y+10,1,83,c);
            text(g,Component.literal(date(record.finishedAt())),520,y+10,.85f,103,SILVER);
            for (int j=0;j<6;j++) {
                int x = 364+j%2*106, row = y+30+j/2*16;
                var seal = record.seals().get(SEALS[j]);
                g.fill(x,row+2,x+5,row+7,seal==null?BRASS:color(j));
                text(g,Component.literal(seal==null?"—":seal.carrierName()),x+55,row,1,93,SILVER);
            }
        }
        g.disableScissor();
        if (limit()>0) {
            int h = max(12,VIEW*VIEW/(limit()+VIEW)), y = 63+scroll*(VIEW-h)/limit();
            g.fill(580,63,584,63+VIEW,0xff392d27);
            g.fill(580,y,584,y+h,GOLD);
        }
    }

    private void select(int i) {
        selectedSlot = floorMod(i,7);
        history = dragging = false;
        ApocalypseSounds.ui(SoundEvents.BELL_RESONATE,1.42f,.14f);
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (data!=null) {
            if (key==GLFW.GLFW_KEY_TAB) {
                history = !history;
                dragging = false;
                return true;
            }
            if (key==GLFW.GLFW_KEY_LEFT || key==GLFW.GLFW_KEY_RIGHT) {
                select(selectedSlot+(key==GLFW.GLFW_KEY_LEFT?-1:1));
                return true;
            }
        }
        return super.keyPressed(key,scan,modifiers);
    }

    @Override public boolean mouseClicked(double mx, double my, int button) {
        if (button!=0 || scale==0) return false;
        double x = (mx-left)/scale, y = (my-top)/scale;
        if (y>=6 && y<30 && x>=542 && x<593) {
            onClose();
            return true;
        }
        if (data==null) return false;
        if (y>=6 && y<30) {
            if (x>=279 && x<343 && replay!=null) inspect(-1);
            else if (x>=348 && x<442) history = false;
            else if (x>=445 && x<539) history = true;
            else return false;
            return true;
        }
        int i = hit(x,y);
        if (i>=0) {
            select(i);
            return true;
        }
        x -= slide;
        if (!history || y<63 || y>=63+VIEW || x<357 || x>=587) return false;
        if (x>=578 && limit()>0) {
            dragging = true;
            return mouseDragged(mx,my,button,0,0);
        }
        int offset = (int)y-63+scroll, index = offset/CARD;
        if (offset%CARD>=CARD-4 || index>=data.history().size()) return false;
        inspect(index==replayingCycleIndex ? -1 : index);
        return true;
    }

    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (!dragging || data==null) return false;
        int h = max(12,VIEW*VIEW/(limit()+VIEW));
        scroll = (int)(limit()*clamp(((y-top)/scale-63-h*.5)/max(1,VIEW-h),0,1));
        return true;
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        dragging = false;
        return super.mouseReleased(x,y,button);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (!history || data==null) return false;
        scroll = clamp(scroll-(int)round(vertical*32),0,limit());
        return true;
    }
}
