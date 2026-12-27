package org.agmas.noellesroles.game.apocalypse.client;

import io.wifi.starrailexpress.client.SREClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FastColor;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSavedData;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSavedData.*;
import org.agmas.noellesroles.game.apocalypse.ApocalypseManager.Knight;
import org.agmas.noellesroles.game.apocalypse.ApocalypseChronicleSyncPayload.Event;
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
    private static final int W = 620, H = 360, CX = 174, CY = 190, PANEL = 484;
    private static final int CARD = 82, VIEW = 246, ARCHIVE_TOP = 60;
    private static final int[] NEIGHBORS = {1,2,3,5,0,6,4};
    private static final double[] ANGLES = {3.07, 2.09, 1.052, .072, 3.86, 5.565, -PI/2};
    private final Screen parent;
    private final double[] hover = new double[7], nodeX = new double[7], nodeY = new double[7];
    private long openAtMs, lastFrame;
    private double t, open, parallaxX, parallaxY, panelX, panelY, scroll, dragStart, dragScroll;
    private double focusAt = -10, panelAt, spinAt = -10, rewindAt = -10, spin, recoil;
    private float scale, left, top;
    private int selectedSlot = -1, hovered = -1, replayingCycleIndex = -1, atmosphere = GOLD;
    private double tintAt;
    private int tintFrom = GOLD, tintTarget = GOLD;
    private boolean history, dragging, moved, draggingThumb;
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
    private int radius(int slot) { return slot < 4 ? 16 : slot == 6 ? 22 : 20; }
    private double nodeRadius(int slot) {
        double pulse=slot==selectedSlot ? .07+.34*spring(t-focusAt) : 0;
        return radius(slot)*(1+.11*hover[slot]+pulse);
    }
    private String id(int i) { return i == 6 ? "seventh" : SEALS[i].id(); }
    private static String date(long stamp) { return DATE.format(Instant.ofEpochMilli(stamp)); }

    private boolean lit(int slot) { return slot == 6 ? act() == 3 : entry(slot) != null; }

    private Event memory() {
        if (!ChronicleClient.canReplay()) return null;
        if (replay != null) return Event.CYCLE;
        return switch (data.currentAct()) {
            case ACT_1_HORSEMEN -> null;
            case ACT_2_DUALITY -> Event.TRANSITION;
            case ACT_3_SEVENTH_SEAL -> Event.SEVENTH_LOOSEN;
        };
    }

    private void inspect(int index) {
        if (selectedSlot >= 0 && index != replayingCycleIndex) {
            rewindAt = t;
            ApocalypseSounds.ui(SoundEvents.AMETHYST_BLOCK_RESONATE,.78f,.38f);
        }
        replayingCycleIndex = index;
        replay = index < 0 ? null : data.history().get(index);
        selectedSlot = 6;
        if (act() == 3) return;
        long newest = -1;
        for (int slot=0;slot<6;slot++) {
            var seal = entry(slot);
            if (seal != null && seal.timestamp() >= newest) {
                newest = seal.timestamp();
                selectedSlot = slot;
            }
        }
    }

    private int hit(double x, double y) {
        for (int slot=0;slot<7;slot++)
            if (hypot(x-nodeX[slot],y-nodeY[slot]) <= nodeRadius(slot)+4) return slot;
        return -1;
    }

    private void text(GuiGraphics g, Component value, double x, double y, float size, int width, int color) {
        drawLabel(g,font,value,(float)x,(float)y,size,width,fade(color,open));
    }

    private static double spring(double elapsed) { return exp(-6*elapsed)*sin(14*elapsed); }
    private static double revolution(double elapsed) {
        double progress = min(1,elapsed/1.36);
        return TAU*progress*progress*(3-2*progress);
    }

    private void update(double mx, double my, double elapsed) {
        double ease = 1-exp(-elapsed*6);
        parallaxX += ((mx/width*2-1)-parallaxX)*ease;
        parallaxY += ((my/height*2-1)-parallaxY)*ease;
        int target = replay != null ? accent() : color(selectedSlot);
        if (target != tintTarget) {
            tintFrom = atmosphere;
            tintTarget = target;
            tintAt = t;
        }
        atmosphere = FastColor.ARGB32.lerp((float)min(1,(t-tintAt)/.52),tintFrom,tintTarget);
        double age = t-panelAt;
        panelX = 6*parallaxX+23*exp(-7*age)*cos(11*age);
        panelY = 4*parallaxY+1.8*sin(t*1.42);
        recoil = .14*spring(t-focusAt);
        spin = revolution(t-spinAt)-revolution(t-rewindAt);
        for (int slot=0;slot<7;slot++) {
            double radius = slot<4 ? 135 : slot<6 ? 91 : 143;
            double angle = ANGLES[slot]+recoil+(slot==6?0:.055*sin(t*.29+slot*.32));
            double tilt = slot<4 || slot==6 ? .38 : .57;
            double distance = radius*(.86+.14*open)/(1-.22*sin(angle)*sin(tilt));
            nodeX[slot] = CX+distance*cos(angle);
            nodeY[slot] = CY+distance*sin(angle)*cos(tilt);
        }
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        long now = Util.getMillis();
        if (openAtMs == 0) openAtMs = lastFrame = now;
        t = (now-openAtMs)*.001;
        open = 1-pow(1-min(1,t/.48),3);
        double elapsed = (now-lastFrame)*.001;
        lastFrame = now;
        scale = min(width/(float)W,height/(float)H);
        left = (width-W*scale)/2;
        top = (height-H*scale)/2;
        if (data != ChronicleClient.snapshot) {
            data = ChronicleClient.snapshot;
            if (data != null) {
                if (selectedSlot < 0 || replay != null) inspect(replay == null ? -1 : data.history().indexOf(replay));
                scroll = min(scroll,limit());
            }
        }
        if (data != null) update(mx,my,elapsed);
        sky(g);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(left,top,0);
        pose.scale(scale,scale,1);
        double x = (mx-left)/scale, y = (my-top)/scale;
        if (data == null) {
            text(g,label("empty"),W/2,H/2,1,240,SILVER);
            button(g,559,7,52,Component.literal("ESC ×"),false,x,y);
        } else {
            int node = hit(x-3*parallaxX,y-3*parallaxY);
            if (node != hovered && node >= 0) ApocalypseSounds.ui(SoundEvents.UI_BUTTON_CLICK.value(),1.6f,.09f);
            hovered = node;
            for (int slot=0;slot<7;slot++) hover[slot] += ((slot==node?1:0)-hover[slot])*(1-exp(-elapsed*12));
            pose.pushPose();
            pose.translate(3*parallaxX,3*parallaxY,0);
            dial(g);
            pose.popPose();
            pose.pushPose();
            pose.translate(panelX,panelY,0);
            if (history) archive(g,x-panelX,y-panelY);
            else dossier(g);
            if (memory()!=null) button(g,415,320,138,label("replay_memory"),true,x-panelX,y-panelY);
            pose.popPose();
            header(g,x,y);
        }
        pose.popPose();
    }

    private void sky(GuiGraphics g) {
        g.fillGradient(0,0,width,height,0xd3060b21,0xdb1d102a);
        try (var view = ApocalypseVector2D.begin(g,true)) {
            view.radialGlow(width*(.28+.036*cos(t*.13)),height*.48,height*.79,fade(atmosphere,.24));
            view.radialGlow(width*.76,height*(.44+.13*sin(t*.19)),height*.64,0x3735519b);
            view.softLightVeil(-width*.12,height*.82,width*1.12,height*.13,height*.49,0x272160ae,fade(atmosphere,.18));
            for (int star=0;star<156;star++) {
                int layer=1+star%3;
                double px=((star*.618034+t*.0018*layer)%1)*width+parallaxX*layer*1.2;
                double py=((star*.754878+t*.0021*layer)%1)*height+parallaxY*layer;
                double size=(.46+.23*layer)*scale*(.88+.25*sin(t+star));
                int ink=fade(star%4==0?atmosphere:SILVER,.46+.24*cos(t*1.3+star));
                if (star%6==0) view.diamondStar(px,py,size*1.6,size*2.7,.13,ink,atmosphere);
                else view.quad(px-size,py,px,py-size,px+size,py,px,py+size,ink,fade(ink,.24));
            }
        }
        int preset = replay!=null || selectedSlot==6 ? (accent()==GOLD ? ApocalypseBorderParticles.SEVENTH_DAWN
                : ApocalypseBorderParticles.SEVENTH_ASHES) : selectedSlot<4 ? selectedSlot : selectedSlot+1;
        if (preset>=0) ApocalypseBorderParticles.renderTransition(g,minecraft,1<<preset,(float)open*.51f);
    }

    private void button(GuiGraphics g,int x,int y,int width,Component title,boolean active,double mx,double my) {
        boolean hot = mx>=x && mx<x+width && my>=y && my<y+24;
        int ink = hot ? 0xfffff2d1 : active ? GOLD : SILVER;
        try (var view=ApocalypseVector2D.begin(g,false)) {
            view.beveledPlate(x+width*.5,y+12,width*.5,11,9,hot||active?GOLD:0x906e718c,
                    hot?0xe8563526:active?0xdd382433:0xa0181933,0xc00e1020);
            if (active) view.diamondStar(x+10+(width-20)*(.5+.5*sin(t*1.75)),y+1,4,2,0,ink,GOLD);
        }
        text(g,title,x+width*.5,y+7,1,width-14,ink);
    }

    private Component era(CycleRecord record) {
        return label(record.era()==Era.DAWN ? "dawn" : "ashes",record.cycle());
    }

    private void header(GuiGraphics g,double x,double y) {
        text(g,label("observatory"),81,11,1.32f,149,GOLD);
        text(g,replay==null ? label("heading",data.cycleNumber(),act()) : label("replay_banner",era(replay)),
                214,14,1,112,replay==null?SILVER:accent());
        if (replay!=null) button(g,275,7,76,label("return_live"),true,x,y);
        button(g,357,7,95,label("tab_dossier"),!history,x,y);
        button(g,458,7,95,label("tab_history"),history,x,y);
        button(g,559,7,52,Component.literal("ESC ×"),false,x,y);
    }

    private void ripple(ApocalypseVector2D view,double x,double y,double age,double reach,int ink) {
        if (age>=1) return;
        view.glowRing(x,y,9+reach*(1-pow(1-age,2)),3.2-1.5*age,0,TAU,80,fade(ink,(1-age)*.82));
        view.radialGlow(x,y,reach*.46,fade(ink,.32*(1-age)));
    }

    private void dial(GuiGraphics g) {
        int count=0, total=act()==1?4:2;
        for (int slot=total==4?0:4;slot<(total==4?4:6);slot++) if (lit(slot)) count++;
        try (var view=ApocalypseVector2D.begin(g,false)) {
            view.disc(CX,CY,150,0xb211122a,0x000a0c20);
            view.radialGlow(CX,CY,158,fade(atmosphere,.18));
            for (int layer=0;layer<3;layer++) {
                double radius=(layer==0?135:layer==1?91:57)*(.86+.14*open);
                double tilt=layer==0?.38:layer==1?.57:.92;
                double direction=layer==1?-1:1;
                double roll=recoil+direction*(spin+.11*sin(t*.24+layer));
                double turn=direction*(t*(.075+layer*.048)+spin);
                int ink=layer==0?GOLD:layer==1?atmosphere:SILVER;
                view.tiltedRing(CX,CY,radius,tilt,roll,2,0,TAU,88,fade(ink,.59),false);
                view.tiltedRing(CX,CY,radius,tilt,roll,2.6,turn,1.74,30,fade(ink,.84),true);
                view.tiltedTicks(CX,CY,radius+6,tilt,roll,turn,48,6,6,1.4,fade(ink,.83));
            }
            for (int slot=0;slot<7;slot++) {
                double x=nodeX[slot], y=nodeY[slot];
                int ink=color(slot);
                view.curvedEnergyArc(CX,CY,(CX+x)*.5+(y-CY)*.24,(CY+y)*.5-(x-CX)*.24,x,y,
                        lit(slot)?2.5:1.6,fade(ink,(lit(slot)?.8:.15)+.27*hover[slot]),lit(slot)?t*.34+slot*.18:0);
                int next=NEIGHBORS[slot];
                boolean linked=lit(slot) && lit(next);
                view.curvedEnergyArc(x,y,(x+nodeX[next])*.62-CX*.24,(y+nodeY[next])*.62-CY*.24,
                        nodeX[next],nodeY[next],1.9,fade(ink,linked?.59:.12),linked?t*.22+slot*.29:0);
            }
            ripple(view,CX,CY,(t-rewindAt)/1.4,185,accent());
            ripple(view,CX,CY,(t-spinAt)/1.2,149,atmosphere);
            ripple(view,nodeX[selectedSlot],nodeY[selectedSlot],(t-focusAt)/.78,73,color(selectedSlot));
            for (int slot=0;slot<7;slot++) {
                double x=nodeX[slot], y=nodeY[slot];
                boolean active=slot==selectedSlot;
                double size=nodeRadius(slot);
                int ink=color(slot), rim=active?GOLD:lit(slot)?ink:0xff877d94;
                view.radialGlow(x,y,size*2,fade(ink,(lit(slot)?.54:.17)+.27*hover[slot]));
                view.beveledPlate(x,y,size*.89,size,size*.65,rim,0xfa323048,0xfa090b19);
                if (active) {
                    for (int side=0;side<2;side++) view.glowRing(x,y,size+4,2,t*.76+side*PI,1.45,22,ink);
                }
                if (slot==6) view.starPolygon(x,y,16,-PI/2,7,3,1.65,lit(slot)?accent():SILVER);
                else if (!lit(slot)) view.diamondStar(x,y,6,10,.1*sin(t),SILVER,ink);
            }
            view.radialGlow(CX,CY,53,fade(atmosphere,.43));
            view.disc(CX,CY,32,0xff342b40,0xff0d1023);
            view.ring(CX,CY,32,3,0,TAU,64,BRASS);
            if (count>0) view.glowRing(CX,CY,32,2.6,-PI/2,TAU*count/total,64,atmosphere);
            double turn=t*.33+spin;
            view.diamondStar(CX+32*cos(turn),CY+32*sin(turn),5,8,turn,GOLD,atmosphere);
        }
        for (int slot=0;slot<7;slot++) {
            if (slot<6 && lit(slot)) flag(g,slot,(int)round(nodeX[slot]),(int)round(nodeY[slot]),1);
            text(g,label(id(slot)),nodeX[slot],nodeY[slot]+nodeRadius(slot)+7,.97f,80,lit(slot)?GOLD:SILVER);
        }
        text(g,Component.literal("I".repeat(act())),CX,CY-17,1.85f,46,GOLD);
        text(g,Component.literal(count+" / "+total),CX,CY+7,1.05f,46,SILVER);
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

    private void crest(ApocalypseVector2D view,int slot,double x,double y,double stamp) {
        int ink=color(slot);
        view.radialGlow(x,y,55,fade(ink,.45));
        double radius=29+2*sin(t*1.9);
        switch (slot) {
            case 0 -> {
                view.tiltedRing(x,y,46,1.04,-.28,3,t*.48,TAU,64,ink,true);
                for (int star=0;star<5;star++) {
                    double angle=t*.52+TAU*star/5;
                    view.diamondStar(x+radius*1.53*cos(angle),y+radius*.68*sin(angle),3,5,angle,GOLD,ink);
                }
            }
            case 1 -> {
                for (int side=-1;side<=1;side+=2) {
                    view.shard(x+side*21,y,43+6*sin(t*2),side<0?PI+.32:-.32,ink);
                    view.softLightVeil(x+side*16,y+4,x+side*74,y-19,12,GOLD,fade(ink,0));
                }
            }
            case 2 -> {
                for (int arm=0;arm<3;arm++) view.tiltedRing(x,y,radius+arm*8,.91,t*.36+arm*PI/3,
                        4.3,t*.64,4.8,52,arm==1?GOLD:ink,true);
            }
            case 3 -> {
                view.disc(x-9,y,28,0xffb8fbff,ink);
                view.disc(x-2,y-6,27,0xff192343,0xff10142c);
                view.diamondStar(x+33,y-10+5*sin(t),5,10,.12,0xffefffff,ink);
            }
            case 4 -> {
                for (int side=-1;side<=1;side+=2) {
                    view.seraphWing(x+side*16,y-1,49,side,sin(t*1.8),fade(ink,.67),0xb2fff8df);
                    view.curvedEnergyArc(x,y+9,x+side*49,y+18,x+side*73,y-14,2.5,ink,t*.42);
                }
            }
            case 5 -> {
                view.eclipseOrb(x,y,24,t,0xff160715,ink,0xff4168e9);
                view.sawGear(x,y,34,t*.37,ink,0xff4579ff);
            }
            default -> {
                view.godRays(x,y,49,t*.19,14,fade(ink,.46));
                view.starPolygon(x,y,32,-PI/2,7,3,2,ink);
            }
        }
        view.waxSeal(x,y,21*stamp,.06*sin(t),0xff9a2736,GOLD,0xffffedb3);
        if (slot==6) view.starPolygon(x,y,12,-PI/2,7,3,1.4,GOLD);
        ripple(view,x,y,(t-panelAt)/.68,51,ink);
    }

    private void dossier(GuiGraphics g) {
        int slot=selectedSlot, ink=color(slot), sum=0;
        var record=entry(slot);
        double age=t-panelAt, stamp=1+.42*spring(age);
        var pose=g.pose();
        pose.pushPose();
        pose.translate(PANEL,179,0);
        pose.scale((float)(1-.15*exp(-7*age)*cos(10*age)),1,1);
        pose.translate(-PANEL,-179,0);
        try (var view=ApocalypseVector2D.begin(g,false)) {
            view.archWindow(PANEL,100,65,49,GOLD,0xdd362332,0xe0111023);
            view.beveledPlate(PANEL,188,121,120,18,GOLD,0xf1221e35,0xf00a1021);
            for (int side=-1;side<=1;side+=2) {
                view.diamondStar(PANEL+side*100,78,7,12,0,0xffffefc2,GOLD);
                view.diamondStar(PANEL+side*98,294,4,6,0,GOLD,ink);
            }
            crest(view,slot,PANEL,88,stamp);
            view.beveledPlate(PANEL,145,84,9,8,fade(ink,.67),0xd9342533,0xca171324);
            for (int gem=0;gem<7;gem++) {
                if (gem<6 && lit(gem)) sum++;
                double x=PANEL+(gem-3)*23;
                int glow=lit(gem)?color(gem):0xff555468;
                view.beveledPlate(x,258,6,7,5,gem==slot?GOLD:BRASS,0xff302638,0xff0c101d);
                view.diamondStar(x,258,5,7,0,lit(gem)?0xffffedd3:0xff777888,glow);
            }
        }
        if (slot<6) {
            if (!lit(slot)) g.setColor(.65f,.66f,.78f,.68f);
            flag(g,slot,PANEL,88,1);
            if (!lit(slot)) g.setColor(1,1,1,1);
        }
        text(g,Component.literal("I".repeat(slot<4?1:slot<6?2:3)+"  ·  ").append(label(id(slot))),PANEL,121,1.29f,206,GOLD);
        text(g,slot==6?seventhStatus():label(lit(slot)?"status_inscribed":"status_sealed"),PANEL,140,1,159,lit(slot)?GOLD:SILVER);
        if (record!=null) {
            text(g,Component.literal(record.carrierName()),PANEL,160,1.2f,207,0xfffff2de);
            text(g,label("round",record.roundIndex()),PANEL,175,.96f,200,SILVER);
            text(g,label("inscribed_at",date(record.timestamp())),PANEL,188,.94f,206,SILVER);
        } else if (slot==6 && replay!=null) {
            text(g,Component.literal(date(replay.finishedAt())),PANEL,169,1,208,SILVER);
        }
        var poem=font.split(label("lore."+id(slot)),206);
        int start=record!=null?204:slot==6 && replay!=null?188:165;
        float size=min(1f,(246-start)/(float)max(1,poem.size()*12));
        pose.pushPose();
        pose.translate(PANEL,(start+246-poem.size()*12*size)/2,0);
        pose.scale(size,size,1);
        if (open>.04) for (int row=0;row<poem.size();row++)
            g.drawCenteredString(font,poem.get(row),0,row*12,fade(0xffe1d5c1,open));
        pose.popPose();
        text(g,label("total",sum),replay==null?429:PANEL,273,.94f,106,GOLD);
        if (replay==null) text(g,label("count",data.actAwakeningCount()),539,273,.94f,105,SILVER);
        text(g,replay==null && data.pendingActTransition()?label("transition_wait"):seventhStatus(),PANEL,289,1,181,accent());
        pose.popPose();
    }

    private int limit() { return max(0,data.history().size()*CARD-VIEW); }
    private int thumbHeight() { return max(14,VIEW*VIEW/(limit()+VIEW)); }

    private void archive(GuiGraphics g,double mx,double my) {
        var records=data.history();
        text(g,label(records.isEmpty()?"empty":"click_replay_hint"),PANEL,40,1,238,GOLD);
        if (records.isEmpty()) return;
        var pose=g.pose();
        pose.pushPose();
        pose.setIdentity();
        g.enableScissor((int)round(left+(348+panelX)*scale),(int)round(top+(ARCHIVE_TOP+panelY)*scale),
                (int)round(left+(613+panelX)*scale),(int)round(top+(ARCHIVE_TOP+VIEW+panelY)*scale));
        pose.popPose();
        try {
            for (int index=(int)(scroll/CARD);index<records.size() && index*CARD-scroll<VIEW;index++) {
                var record=records.get(index);
                boolean dawn=record.era()==Era.DAWN;
                double y=ARCHIVE_TOP+index*CARD-scroll;
                int ink=dawn?GOLD:EMBER;
                boolean active=replayingCycleIndex==index || mx>=352 && mx<599 && my>=y && my<y+CARD-5;
                try (var view=ApocalypseVector2D.begin(g,false)) {
                    view.curvedEnergyArc(371,y-4,371+(index%2==0?21:-21),y+37,371,y+CARD-4,2.7,fade(ink,.65),t*.38);
                    double star=371+(index%2==0?10:-10);
                    view.radialGlow(star,y+37,24,fade(ink,.57));
                    if (dawn) {
                        view.godRays(star,y+37,19,t*.32,10,ink);
                        view.disc(star,y+37,8,0xfffffee0,GOLD);
                    } else {
                        view.disc(star,y+37,11,0xff210d1c,0xffa32134);
                        view.glowRing(star,y+37,11,2,-1.26,5.6,36,ink);
                        view.shard(star,y+36,14,-1.22,ink);
                        view.shard(star,y+37,13,1.99,ink);
                    }
                    view.beveledPlate(496,y+38,102,36,10,active?ink:fade(ink,.45),active?0xeb412938:0xe7212037,0xdc0c1023);
                    for (int slot=0;slot<6;slot++) {
                        int gem=record.seals().containsKey(SEALS[slot])?color(slot):BRASS;
                        view.diamondStar(406+slot%2*96,y+33+slot/2*14,3,4,0,gem,gem);
                    }
                }
                text(g,era(record),444,y+11,1,86,ink);
                text(g,Component.literal(date(record.finishedAt())),541,y+11,.88f,98,SILVER);
                for (int slot=0;slot<6;slot++) {
                    var seal=record.seals().get(SEALS[slot]);
                    text(g,Component.literal(seal==null?"—":seal.carrierName()),452+slot%2*96,y+28+slot/2*14,1,79,SILVER);
                }
            }
            if (limit()>0) try (var view=ApocalypseVector2D.begin(g,false)) {
                double height=thumbHeight();
                view.beveledPlate(605,ARCHIVE_TOP+height*.5+scroll*(VIEW-height)/limit(),2.5,height*.5,2,GOLD,GOLD,BRASS);
            }
        } finally {
            g.disableScissor();
        }
    }

    private void tab(boolean archive) {
        history=archive;
        panelAt=t;
        dragging=false;
    }

    private void select(int slot) {
        selectedSlot=floorMod(slot,7);
        focusAt=t;
        tab(false);
        ApocalypseSounds.ui(SoundEvents.BELL_RESONATE,1.42f,.14f);
    }

    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        if (data!=null) {
            if (key==GLFW.GLFW_KEY_TAB) {
                tab(!history);
                return true;
            }
            if (key==GLFW.GLFW_KEY_LEFT || key==GLFW.GLFW_KEY_RIGHT) {
                select(selectedSlot+(key==GLFW.GLFW_KEY_LEFT?-1:1));
                return true;
            }
            if (history && (key==GLFW.GLFW_KEY_UP || key==GLFW.GLFW_KEY_DOWN)) {
                scroll=clamp(scroll+(key==GLFW.GLFW_KEY_UP?-CARD:CARD),0,limit());
                return true;
            }
        }
        return super.keyPressed(key,scan,modifiers);
    }

    @Override public boolean mouseClicked(double mx,double my,int button) {
        if (button!=0 || scale==0) return false;
        double x=(mx-left)/scale, y=(my-top)/scale;
        if (y>=7 && y<31) {
            if (x>=559 && x<611) onClose();
            else if (data==null) return false;
            else if (x>=275 && x<351 && replay!=null) inspect(-1);
            else if (x>=357 && x<452) tab(false);
            else if (x>=458 && x<553) tab(true);
            else return false;
            return true;
        }
        if (data==null) return false;
        double dialX=x-3*parallaxX, dialY=y-3*parallaxY;
        int slot=hit(dialX,dialY);
        if (slot>=0) {
            select(slot);
            return true;
        }
        if (hypot(dialX-CX,dialY-CY)<=34) {
            spinAt=t;
            for (float pitch:new float[]{1,1.25f,1.5f}) ApocalypseSounds.ui(SoundEvents.AMETHYST_BLOCK_CHIME,pitch,.32f);
            return true;
        }
        x-=panelX;
        y-=panelY;
        Event target=memory();
        if (target!=null && x>=415 && x<553 && y>=320 && y<344) {
            ChronicleClient.replayMemory(target,replay==null?data.cycleNumber():replay.cycle(),replay==null?null:replay.era());
            return true;
        }
        if (!history || x<350 || x>=613 || y<ARCHIVE_TOP || y>=ARCHIVE_TOP+VIEW) return false;
        dragging=true;
        draggingThumb=x>=599 && limit()>0;
        dragStart=my;
        dragScroll=scroll;
        moved=false;
        if (draggingThumb) mouseDragged(mx,my,button,0,0);
        return true;
    }

    @Override public boolean mouseDragged(double mx,double my,int button,double dx,double dy) {
        if (!dragging || button!=0 || data==null) return false;
        double distance=(my-dragStart)/scale;
        if (draggingThumb) {
            double position=(my-top)/scale-panelY-ARCHIVE_TOP-thumbHeight()*.5;
            scroll=limit()*clamp(position/max(1,VIEW-thumbHeight()),0,1);
        } else if (moved || abs(distance)>3) {
            moved=true;
            scroll=clamp(dragScroll-distance,0,limit());
        }
        return true;
    }

    @Override public boolean mouseReleased(double mx,double my,int button) {
        if (!dragging || button!=0) return super.mouseReleased(mx,my,button);
        dragging=false;
        double x=(mx-left)/scale-panelX, y=(my-top)/scale-panelY-ARCHIVE_TOP;
        if (!draggingThumb && !moved && data!=null && x>=350 && x<599 && y>=0 && y<VIEW) {
            int index=(int)((y+scroll)/CARD);
            if ((y+scroll)%CARD<CARD-5 && index<data.history().size()) inspect(index==replayingCycleIndex?-1:index);
        }
        return true;
    }

    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        if (!history || data==null) return false;
        scroll=clamp(scroll-vertical*36,0,limit());
        return true;
    }
}
