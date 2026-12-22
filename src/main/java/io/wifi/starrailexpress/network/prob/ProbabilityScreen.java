package io.wifi.starrailexpress.network.prob;

import io.wifi.starrailexpress.client.ui.RoleFlagRenderer;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.network.prob.Probability.*;
import io.wifi.starrailexpress.api.TMMRoles;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.*;

public final class ProbabilityScreen extends Screen {
    private static final String[] TABS={"职业概率","修饰符概率","地图投票池"};
    private static final String[] GROUPS={"全部","平民","杀手","中立","警长","其他"};
    private static final int TOP=88, ROW=46, GREEN=SRETheme.GREEN, GOLD=SRETheme.GILT;
    private final Screen parent;
    private final Map<String,Value> original=new HashMap<>(), edits=new HashMap<>();
    private final Map<String,String> names=new HashMap<>();
    private final Map<String,Double> odds=new HashMap<>();
    private State state;
    private int tab, group, filter, scroll, limit, travel, mx, my;
    private boolean dragging, busy;
    private EditBox search, input, minInput, maxInput;
    private String editing, tip, error="";
    private int field;
    private Runnable hover;

    private ProbabilityScreen(Screen parent,int tab) {
        super(Component.literal("概率与池管理"));
        this.parent=parent;
        this.tab=tab;
    }

    public static Screen create(Screen parent,int tab) {
        var player=Minecraft.getInstance().player;
        if (player==null || !player.hasPermissions(2)) {
            if (player!=null) player.displayClientMessage(Component.literal("需要管理员权限").withColor(0xff5555),false);
            return parent;
        }
        var screen=new ProbabilityScreen(parent,tab);
        screen.request();
        return screen;
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(Snapshot.ID,(p,c)->{
            var mc=c.client();
            if (p.flag()) mc.setScreen(new ProbabilityScreen(mc.screen instanceof ProbabilityScreen s?s.parent:mc.screen,p.tab()));
            if (mc.screen instanceof ProbabilityScreen s) s.load(p.data());
        });
        ClientPlayNetworking.registerGlobalReceiver(Result.ID,(p,c)->{
            toast(p.flag()?"已保存并应用":"保存失败，请刷新后重试");
            if (c.client().screen instanceof ProbabilityScreen s) {
                s.busy=false;
                if (p.flag()) s.load(p.data());
            }
        });
    }

    private static void toast(String text) {
        SystemToast.add(Minecraft.getInstance().getToasts(),SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
                Component.literal("概率与池管理"),Component.literal(text));
    }

    private void request() {
        busy=true;
        ClientPlayNetworking.send(new Request(tab,false,new byte[0]));
    }

    private void load(byte[] data) {
        state=Probability.unpack(data,State.class);
        busy=false;
        edits.clear();
        original.clear();
        original.putAll(state.globals());
        names.clear();
        for (Row r:state.rows()) {
            original.put(r.key(),r.value());
            if (r.tab()==2) names.put(r.key(),Component.translatable(r.name()).getString());
        }
        TMMRoles.ROLES.forEach((id,r)->names.put("0/"+id,r.getName().getString()));
        HMLModifiers.snapshot().forEach(m->names.put("1/"+m.identifier(),m.getName().getString()));
        estimate();
    }

    private Value value(String key) { return edits.getOrDefault(key,original.get(key)); }

    private void change(String key,Value v) {
        if (v.equals(original.get(key))) edits.remove(key);
        else edits.put(key,v);
    }

    private void toggle(String key) {
        var v=value(key);
        change(key,new Value(!v.enabled(),v.weight(),v.chance(),v.max()));
        if (tab==2) estimate();
    }

    private void resetPage() {
        for (Row r:state.rows()) if (r.tab()==tab) change(r.key(),r.defaults());
        change(""+tab,switch(tab) {
            case 0 -> new Value(true,1,0,1);
            case 1 -> new Value(true,0.5,0,4);
            default -> new Value(true,1,0,5);
        });
        estimate();
    }

    private void save() {
        if (edits.isEmpty()) return;
        byte[] data=Probability.pack(new Changes(edits));
        if (data.length>30000) { toast("改动过多，请分批保存"); return; }
        busy=true;
        ClientPlayNetworking.send(new Save(tab,false,data));
    }

    // Exponential race order is sequential weighted sampling without replacement.
    private void estimate() {
        odds.clear();
        var pool=state.rows().stream().filter(r->r.tab()==2 && mass(r)>0).toList();
        int k=value("2").max(), n=pool.size();
        if (k<0 || k>=n) {
            pool.forEach(r->odds.put(r.key(),1d));
            return;
        }
        double total=pool.stream().mapToDouble(this::mass).sum();
        if (k==1) {
            pool.forEach(r->odds.put(r.key(),mass(r)/total));
            return;
        }
        Random rng=new Random(1729);
        double[] weights=pool.stream().mapToDouble(this::mass).toArray(), times=new double[n], sorted=new double[n];
        int[] hits=new int[n];
        int trials=Math.clamp(500000/n,256,8192);
        for (int t=0;t<trials;t++) {
            for (int i=0;i<n;i++) sorted[i]=times[i]=rng.nextExponential()/weights[i];
            Arrays.sort(sorted);
            for (int i=0;i<n;i++) if (times[i]<=sorted[k-1]) hits[i]++;
        }
        for (int i=0;i<n;i++) odds.put(pool.get(i).key(),hits[i]/(double)trials);
    }

    private double mass(Row r) {
        Value v=value(r.key());
        if (r.tab()==0 && v.enabled() && v.max()!=0 && !value("0").enabled()) return 1;
        return !v.enabled() || r.tab()==0 && v.max()==0 ? 0:v.weight();
    }


    private static final int[] COLORS={GREEN,GREEN,0xffE06B65,GOLD,0xff5EB7D8,0xffB18AE6};
    private static final int WHITE=SRETheme.IVORY, MUTED=SRETheme.MUTED;
    private static final String[][] LEVELS={{"关闭","极少","少见","正常","常见","热门"},
            {"关闭","稀有","少见","一半","常出"},{"不出现","正常","偏高","常见","热门"}};
    private static final double[][] VALUES={{0,.25,.5,1,2,5},{0,10,25,50,100},{0,1,2,5,10}};
    private boolean advanced;
    private float scale;
    private int left,right,bottom,top;
    private enum Popup { HELP, EDIT, PLAYERS, CLOSE, REFRESH }
    private Popup popup;

    @Override protected void init() {
        scale=Math.min(1f,Math.min(width/560f,height/256f));
        int w=(int)(width/scale), h=(int)(height/scale);
        left=Math.max(16,(w-920)/2);
        right=w-left;
        top=Math.max(10,(h-620)/2);
        bottom=h-top-32;
        String query=search==null?"":search.getValue();
        search=new EditBox(font,left+2,top+64,right-left-392,16,Component.literal("搜索"));
        search.setHint(Component.literal("搜索名称或 ID"));
        search.setValue(query);
        search.setResponder(s->scroll=0);
        dragging=false;
        if (popup==Popup.EDIT) {
            input.setX(center()-82);
            input.setY(mid()-13);
        } else if (popup==Popup.PLAYERS) {
            positionPlayerInputs();
        }
    }

    private int center() { return (left+right)/2; }
    private int mid() { return (top+bottom+32)/2; }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g,int x,int y,float tick) {}
    @Override public void onClose() {
        if (popup!=null) popup=null;
        else if (!edits.isEmpty()) popup=Popup.CLOSE;
        else minecraft.setScreen(parent);
    }

    private boolean inside(int x,int y,int w,int h) {
        return mx>=x && mx<x+w && my>=y && my<y+h;
    }

    private void label(GuiGraphics g,int x,int y,int w,String text,int color) {
        String shown=font.plainSubstrByWidth(text,w);
        g.drawString(font,shown,x,y,color,false);
        if (!shown.equals(text) && inside(x,y,w,11)) tip=text;
    }

    private void button(GuiGraphics g,int x,int y,int w,String text,boolean active,Runnable action) {
        boolean over=inside(x,y,w-2,18);
        if (over) hover=action;
        UiSurface.controlCard(g,x,y,Math.max(4,w-2),18,over?0.95F:0.0F,active,action!=null,active?SRETheme.GILT:SRETheme.GOLD,1.0F);
        int size=Math.min(font.width(text),w-6);
        label(g,x+(w-2-size)/2,y+5,w-6,text,action==null?SRETheme.MUTED:active?SRETheme.GILT:over?SRETheme.IVORY:SRETheme.BODY);
        if (over && font.width(text)>w-6) tip=text;
    }

    private String weight(Value v) {
        return tab==0?new java.math.BigDecimal(Float.toString((float)v.weight())).stripTrailingZeros().toPlainString():number(v.weight());
    }

    private static String number(double d) {
        return java.math.BigDecimal.valueOf(d).stripTrailingZeros().toPlainString();
    }

    private static String percent(double d) { return String.format(Locale.ROOT,"%.1f%%",100*d); }


    private void apply(String key,int type,double n) {
        Value v=value(key);
        if (type==0 && tab==0 && !advanced && !value("0").enabled()) {
            toggle("0");
            toast("已自动启用自定义职业权重");
        }
        change(key,switch(type) {
            case 0 -> new Value(true,n,v.chance(),v.max());
            case 1 -> new Value(tab==1 || v.enabled(),v.weight(),n<0?-1:(int)Math.round(n*100),v.max());
            default -> new Value(v.enabled(),v.weight(),v.chance(),(int)n);
        });
        if (tab==2) estimate();
    }

    private void header(GuiGraphics g,float tick,int count,int enabled) {
        label(g,left,top+3,110,"概率与池管理",WHITE);
        label(g,left,top+16,110,TABS[tab],MUTED);
        for (int i=0;i<3;i++) {
            int page=i, x=center()-108+i*66;
            button(g,x,top+4,66,TABS[i],tab==i,()->{
                tab=page;
                filter=scroll=0;
                search.setValue("");
            });
            if (tab==i) g.fill(x+6,top+23,x+58,top+25,GREEN);
            if (edits.keySet().stream().anyMatch(k->k.startsWith(""+page)))
                g.fill(x+59,top+4,x+63,top+8,GOLD);
        }
        button(g,right-143,top+4,84,"高级设置: "+(advanced?"开":"关"),advanced,()->advanced=!advanced);
        button(g,right-59,top+4,60,"? 怎么调",false,()->popup=Popup.HELP);
        int y=top+34;
        Value v=value(""+tab);
        String summary;
        int controls=right;
        if (tab==0) {
            summary="已开启 "+enabled+" / "+count+" 个职业 · "+(v.enabled()?"档位越高，在同阵营里越容易抽到":"当前同阵营等权，调整档位可启用权重");
            if (advanced) button(g,controls-=130,y,130,"自定义权重总开关: "+(v.enabled()?"开":"关"),v.enabled(),()->toggle("0"));
        } else if (tab==1) {
            summary="按 10 人开局估算：全员约发 "+(int)Math.floor(10*v.weight())+" 个修饰符，每人最多 "+v.max()+" 个";
            button(g,controls-=88,y,88,"单人上限 "+v.max(),false,()->edit("1",2));
            if (advanced) button(g,controls-=106,y,106,"数量倍率 "+weight(v),false,()->edit("1",0));
            else {
                controls-=144;
                double[] rates={.25,.5,.8,1.2};
                String[] labels={"少发","标准","多发","狂欢"};
                for (int i=0;i<4;i++) {
                    double rate=rates[i];
                    button(g,controls+i*36,y,36,labels[i],v.weight()==rate,()->apply("1",0,rate));
                }
            }
        } else {
            summary=enabled+" 张地图参与投票池，每次投票"+(v.max()<0?"全部作为候选":"随机抽 "+v.max()+" 张作为候选");
            controls-=204;
            int[] sizes={3,5,8,-1};
            for (int i=0;i<4;i++) {
                int k=sizes[i];
                button(g,controls+i*37,y,37,k<0?"全部":k+"张",v.max()==k,()->apply("2",2,k));
            }
            button(g,right-56,y,56,"自定义",false,()->edit("2",2));
        }
        label(g,left,y+5,controls-left-5,summary,GREEN);
        y=top+63;
        search.setWidth(right-left-(tab==0?392:tab==1?194:242));
        search.render(g,mx,my,tick);
        if (tab==0) for (int i=0;i<6;i++) {
            int id=i,x=right-382+i*32;
            button(g,x,y,32,GROUPS[i],group==i,()->{group=id;scroll=0;});
            g.fill(x+6,y+17,x+24,y+18,COLORS[i]);
        }
        String[] states=tab==2?new String[]{"全部","已入池","未入池","新发现","已修改"}:
                new String[]{"全部","已开启","已关闭","已修改"};
        for (int i=0;i<states.length;i++) {
            int id=i;
            button(g,right-(states.length-i)*46,y,46,states[i],filter==i,()->{filter=id;scroll=0;});
        }
    }

    private String frequency(double p) {
        if (p>=.995) return "每次投票必进候选 (100%)";
        if (p==0) return "极少出现 · 估算低于采样精度";
        long n=p>=.4?2:Math.max(2,Math.round(1/p));
        return (p>=.75?"几乎每局都会出现":(n>50?"极少出现 · ":"")+"约每 "+n+" 局进 1 次")+" ("+percent(p)+")";
    }

    private void row(GuiGraphics g,Row r,int y,double sum,double max) {
        String key=r.key(), name=names.getOrDefault(key,r.id());
        Value v=value(key);
        int color=r.color()!=0?0xff000000|r.color():COLORS[r.group()];
        boolean changed=edits.containsKey(key), over=inside(left,y,right-left-8,ROW);
        int end=right-10, start=end-(tab==0?240:222), bar=left+(start-left)*43/100;
        UiSurface.controlCard(g,left,y,end+3-left,44,over?0.85F:0.0F,false,v.enabled(),color,1.0F);
        g.fill(left+1,y+3,left+3,y+41,color);
        int textLeft=left+10;
        if (tab==0) {
            RoleFlagRenderer.drawFramedFlag(g,RoleFlagRenderer.resolveRoleSpriteById(r.id()),left+8,y+11,1,color,v.enabled()?1.0F:0.45F,!v.enabled());
            textLeft=left+34;
        }
        if (changed) {
            g.fill(left+3,y+3,left+5,y+41,GOLD);
            label(g,bar-26,y+8,24,"已改",GOLD);
        }
        String tags=tab==2?playerRange(v):(tab==0?GROUPS[r.group()]+"  ":"")+r.tags();
        if (r.fresh()) tags="新发现地图 · "+tags;
        label(g,textLeft,y+8,Math.max(24,bar-textLeft-(changed?30:6)),name,v.enabled()?WHITE:MUTED);
        label(g,textLeft,y+26,Math.max(24,bar-textLeft-6),tags,r.fresh()?GOLD:color);
        double share=sum==0?0:mass(r)/sum;
        double chance=v.chance()<0?100:v.chance()/100d;
        double ratio=switch(tab) {
            case 0 -> max==0?0:mass(r)/max;
            case 1 -> v.enabled()?chance/100:0;
            default -> odds.getOrDefault(key,0d);
        };
        String caption=switch(tab) {
            case 0 -> share==0?"本阵营不会抽到":"同阵营占比 "+percent(share);
            case 1 -> !v.enabled()?"已关闭":v.chance()<0?"默认常出 (100%)":number(chance)+"%";
            default -> mass(r)==0?"不会出现在投票池":frequency(ratio);
        };
        String detail=advanced && tab==2?"单抽 "+percent(share)+" · 权重 "+weight(v):"";
        int length=start-bar-10;
        label(g,bar,y+6,length,caption,WHITE);
        UiSurface.progressRail(g,bar,y+20,length,6,(float)ratio,color);
        label(g,bar,y+30,length,detail,MUTED);
        if (over) tip=name+"  "+r.id()+"\n"+tags+"\n"+caption+" "+detail
                +(r.locked()?"\n职业自身规则固定，不能修改本局几率和单局上限":"");
        int line=y+(advanced || tab==2?3:13);
        double current=tab==1?chance:v.weight();
        boolean custom=v.enabled();
        int x=start;
        for (int i=0;i<LEVELS[tab].length;i++) {
            double preset=VALUES[tab][i];
            boolean selected=i==0?!v.enabled():v.enabled() && current==preset;
            if (selected) custom=false;
            int w=tab==0?31:tab==2 && i==0?42:32;
            button(g,x,line,w,LEVELS[tab][i],selected,i==0?()->{
                if (v.enabled()) toggle(key);
            }:()->apply(key,tab==1?1:0,preset));
            x+=w;
        }
        button(g,x,line,end-x,tab==1?number(chance)+"%":"×"+weight(v),custom,()->edit(key,tab==1?1:0));
        if (tab==2) {
            boolean hasLimit=v.chance()>=0 || v.max()>=0;
            button(g,start,y+23,end-start-44,"人数: "+playerRange(v),hasLimit,()->editPlayers(key));
            button(g,end-44,y+23,44,"不限",false,hasLimit?()->setMapPlayers(key,-1,-1):null);
            return;
        }
        if (!advanced) return;
        if (tab==0) button(g,start,y+23,120,"本局几率: "+(v.chance()<0?"不限":number(chance)+"%"),false,
                r.locked()?null:()->edit(key,1));
        String cap=v.max()==-2?"不限":v.max()==-1?(tab==0?"默认":"不刷"):v.max()+(tab==0?"人":"个");
        button(g,end-120,y+23,120,"单局上限: "+cap,false,r.locked()?null:()->edit(key,2));
    }

    private void page(GuiGraphics g,float tick) {
        double[] sums=new double[6], maxima=new double[6];
        List<Row> visible=new ArrayList<>();
        String q=search.getValue().strip().toLowerCase(Locale.ROOT);
        int count=0, enabled=0;
        for (Row r:state.rows()) {
            if (r.tab()!=tab || tab==0 && group!=0 && group!=r.group()) continue;
            count++;
            boolean on=tab==2?mass(r)>0:value(r.key()).enabled();
            if (on) enabled++;
            sums[r.group()]+=mass(r);
            maxima[r.group()]=Math.max(maxima[r.group()],mass(r));
            if (!(names.getOrDefault(r.key(),"")+" "+r.id()).toLowerCase(Locale.ROOT).contains(q)) continue;
            if (filter==0 || filter==1 && on || filter==2 && !on ||
                    filter==3 && tab==2 && r.fresh() || filter==(tab==2?4:3) && edits.containsKey(r.key())) visible.add(r);
        }
        header(g,tick,count,enabled);
        int first=top+TOP,view=bottom-first;
        limit=Math.max(0,ROW*visible.size()-view);
        scroll=Math.clamp(scroll,0,limit);
        int pointer=my;
        if (my<first || my>=bottom) my=-100;
        g.enableScissor((int)Math.floor(left*scale),(int)Math.floor(first*scale),
                (int)Math.ceil(right*scale),(int)Math.ceil(bottom*scale));
        if (visible.isEmpty()) g.drawCenteredString(font,"没有匹配的条目",center(),first+16,MUTED);
        for (int i=scroll/ROW;i<visible.size();i++) {
            int y=first+i*ROW-scroll;
            if (y>=bottom) break;
            Row r=visible.get(i);
            row(g,r,y,sums[r.group()],maxima[r.group()]);
        }
        g.disableScissor();
        my=pointer;
        if (limit>0) {
            travel=view-Math.max(12,view*view/(view+limit));
            int pos=first+(int)((double)scroll*travel/limit);
            UiSurface.scrollbar(g,right-6,first,view,pos,view-travel,dragging);
        }
        boolean dirty=!edits.isEmpty();
        int b=bottom+8;
        label(g,left,b+5,right-left-298,dirty?"有 "+edits.size()+" 处改动未保存（下局或下次投票生效）":"当前配置与服务器一致",dirty?GOLD:GREEN);
        button(g,right-292,b,74,"保存并应用",dirty,dirty?this::save:null);
        button(g,right-218,b,60,"撤销改动",false,dirty?()->{edits.clear();estimate();}:null);
        button(g,right-158,b,80,"恢复本页默认",false,this::resetPage);
        button(g,right-78,b,39,"刷新",false,()->{if (dirty) popup=Popup.REFRESH; else request();});
        button(g,right-39,b,40,"关闭",false,this::onClose);
    }

    @Override public void render(GuiGraphics g,int x,int y,float tick) {
        hover=null;
        tip=null;
        mx=(int)(x/scale);
        my=popup==null?(int)(y/scale):-100;
        UiSurface.backdrop(g,width,height);
        g.pose().pushPose();
        g.pose().scale(scale,scale,1);
        UiSurface.obsidianPanel(g,left-9,top-5,right-left+18,bottom-top+42,SRETheme.GOLD,1.0F);
        if (busy || state==null) g.drawCenteredString(font,"正在同步服务器配置...",center(),mid(),GOLD);
        else page(g,tick);
        if (popup!=null) {
            hover=null;
            tip=null;
            my=(int)(y/scale);
            g.flush();
            g.pose().pushPose();
            g.pose().translate(0,0,220);
            dialog(g,tick);
            g.flush();
            g.pose().popPose();
        }
        g.pose().popPose();
        if (tip!=null) g.renderTooltip(font,font.split(Component.literal(tip),Math.min(240,width/2)),x,y);
    }

    private String[] presets() {
        if (field==0) return tab==2?new String[]{"1","2","5","10"}:
                tab==1?new String[]{"0.25","0.5","0.8","1.2"}:new String[]{"0.5","1","2","5"};
        if (field==1) return new String[]{"默认","0","25","50","100"};
        if (editing.equals("1")) return new String[]{"1","2","3","4"};
        if (tab==2) return new String[]{"全部","3","5","8"};
        return tab==0?new String[]{"默认","0","1","2","3"}:new String[]{"不限","不刷","1","2","3"};
    }

    private void edit(String key,int type) {
        popup=Popup.EDIT;
        editing=key;
        field=type;
        error="";
        Value v=value(key);
        input=new EditBox(font,center()-82,mid()-13,164,18,Component.literal("数值"));
        input.setMaxLength(64);
        input.setFocused(true);
        input.setValue(type==0?weight(v):type==1?v.chance()<0?"默认":number(v.chance()/100d):
                v.max()==-2?"不限":v.max()<0?tab==2?"全部":tab==0?"默认":"不刷":""+v.max());
        input.setHighlightPos(0);
    }

    private double parse(String text) {
        if (Arrays.asList(presets()).contains(text) && !Character.isDigit(text.charAt(0)))
            return text.equals("不限")?-2:-1;
        if (!text.matches("[0-9]+([.][0-9]*)?")) throw new NumberFormatException();
        var d=new java.math.BigDecimal(text);
        if (field==1 && d.movePointRight(2).intValueExact()>10000) throw new ArithmeticException();
        if (field==2 || field==0 && tab==2) {
            int n=d.intValueExact();
            if (field==2 && (tab==2?n==0:!editing.equals("1") && n>99)) throw new ArithmeticException();
            return n;
        }
        double n=field==0 && tab==0?d.floatValue():d.doubleValue();
        if (n>Float.MAX_VALUE) throw new ArithmeticException();
        return n;
    }

    private void adjust(int direction) {
        try {
            double n=parse(input.getValue());
            if (direction==0) {
                apply(editing,field,n);
                popup=null;
                return;
            }
            double step=field==1?5:field==0 && tab!=2?.25:1;
            double max=field==1?100:field==2 && tab!=2 && !editing.equals("1")?99:
                    field==2 || tab==2?Integer.MAX_VALUE:Float.MAX_VALUE;
            if (n<0) n=field==1?100:0;
            input.setValue(number(Math.clamp(n+step*direction,field==2 && tab==2?1d:0d,max)));
            error="";
        } catch (ArithmeticException | NumberFormatException ex) {
            error=field==1?"请输入 0 到 100，最多两位小数":"请输入范围内的有效数值";
        }
    }

    private static String playerRange(Value v) {
        if (v.chance()<0 && v.max()<0) return "不限人数";
        if (v.chance()>=0 && v.max()>=0) return v.chance()+"~"+v.max()+" 人";
        return v.chance()>=0?"至少 "+v.chance()+" 人":"最多 "+v.max()+" 人";
    }

    private static String formatLimit(int n) { return n<0?"不限":""+n; }

    private void positionPlayerInputs() {
        int x=center()-185, m=mid();
        minInput.setX(x+86);
        minInput.setY(m-8);
        maxInput.setX(x+86);
        maxInput.setY(m+20);
    }

    private void setMapPlayers(String key,int min,int max) {
        Value v=value(key);
        change(key,new Value(v.enabled(),v.weight(),min,max));
    }

    private void editPlayers(String key) {
        popup=Popup.PLAYERS;
        editing=key;
        error="";
        Value v=value(key);
        minInput=new EditBox(font,0,0,58,18,Component.literal("最少人数"));
        maxInput=new EditBox(font,0,0,58,18,Component.literal("最多人数"));
        minInput.setMaxLength(16);
        maxInput.setMaxLength(16);
        minInput.setValue(formatLimit(v.chance()));
        maxInput.setValue(formatLimit(v.max()));
        minInput.setHighlightPos(0);
        maxInput.setHighlightPos(0);
        minInput.setFocused(true);
        maxInput.setFocused(false);
        positionPlayerInputs();
    }

    private int parsePlayerLimit(String raw) {
        String s=raw.strip();
        if (s.isEmpty() || s.equals("不限") || s.equals("-1")) return -1;
        if (!s.matches("[0-9]+")) throw new NumberFormatException();
        int n=Integer.parseInt(s);
        if (n<0 || n>999) throw new ArithmeticException();
        return n;
    }

    private void stepPlayerLimit(EditBox box,int delta) {
        try {
            int cur=parsePlayerLimit(box.getValue());
            int next=cur<0?(delta>0?1:-1):cur+delta;
            if (next<=0) next=-1;
            else if (next>99) next=99;
            box.setValue(formatLimit(next));
            box.setHighlightPos(0);
            error="";
        } catch (RuntimeException ex) {
            error="请输入「不限」或 1~99 的整数";
        }
    }

    private void savePlayerLimits() {
        try {
            int min=parsePlayerLimit(minInput.getValue());
            int max=parsePlayerLimit(maxInput.getValue());
            if (min>=0 && max>=0 && min>max) {
                error="最少人数不能大于最多人数";
                return;
            }
            setMapPlayers(editing,min,max);
            popup=null;
        } catch (RuntimeException ex) {
            error="请输入「不限」或 1~99 的整数";
        }
    }

    private void dialog(GuiGraphics g,float tick) {
        int c=center(), m=mid(), x=c-185;
        int halfH=popup==Popup.PLAYERS?94:68;
        g.fill(0,0,(int)(width/scale)+1,(int)(height/scale)+1,0xd608070d);
        UiSurface.obsidianPanel(g,x-12,m-halfH,394,halfH*2,SRETheme.GOLD,1.0F);
        if (popup==Popup.HELP) {
            String[] help={"直接点档位就能调出现频率。想少见某张地图，就把其他地图调成常见或热门。",
                    "进度条实时预览。地图行点「人数」可设置最少/最多人数，不符时不会进入投票。",
                    "金色标记表示还没保存。点底部「保存并应用」，下局或下次投票生效。",
                    "打开「高级设置」可以限制单局人数、调整数量倍率或每局开放几率。"};
            label(g,x,m-56,370,"怎么调",GREEN);
            for (int i=0;i<help.length;i++) label(g,x,m-34+i*18,370,help[i],WHITE);
            button(g,c-45,m+36,90,"我知道了",true,()->popup=null);
        } else if (popup==Popup.PLAYERS) {
            label(g,x,m-82,370,"调整【"+names.getOrDefault(editing,editing)+"】人数限制",WHITE);
            label(g,x,m-65,370,error.isEmpty()?"仅当服务器在线人数在范围内时，该地图才会进入投票池":error,error.isEmpty()?MUTED:GOLD);
            String[] sceneLabels={"不限人数","小图 ≤8人","中图 6~14人","大图 ≥10人"};
            int[][] sceneVals={{-1,-1},{-1,8},{6,14},{10,-1}};
            for (int i=0;i<4;i++) {
                int lo=sceneVals[i][0], hi=sceneVals[i][1];
                boolean on=minInput.getValue().equals(formatLimit(lo)) && maxInput.getValue().equals(formatLimit(hi));
                button(g,x+i*93,m-44,91,sceneLabels[i],on,()->{
                    minInput.setValue(formatLimit(lo));
                    maxInput.setValue(formatLimit(hi));
                    error="";
                });
            }
            label(g,x,m-3,54,"最少人数",WHITE);
            button(g,x+56,m-8,28,"-",false,()->stepPlayerLimit(minInput,-1));
            minInput.render(g,mx,my,tick);
            button(g,x+146,m-8,28,"+",false,()->stepPlayerLimit(minInput,1));
            String[] minPresets={"不限","4","6","8","10"};
            for (int i=0;i<minPresets.length;i++) {
                String p=minPresets[i];
                button(g,x+178+i*38,m-8,38,p,minInput.getValue().equals(p),()->{minInput.setValue(p);error="";});
            }
            label(g,x,m+25,54,"最多人数",WHITE);
            button(g,x+56,m+20,28,"-",false,()->stepPlayerLimit(maxInput,-1));
            maxInput.render(g,mx,my,tick);
            button(g,x+146,m+20,28,"+",false,()->stepPlayerLimit(maxInput,1));
            String[] maxPresets={"不限","8","12","16","24"};
            for (int i=0;i<maxPresets.length;i++) {
                String p=maxPresets[i];
                button(g,x+178+i*38,m+20,38,p,maxInput.getValue().equals(p),()->{maxInput.setValue(p);error="";});
            }
            button(g,c-88,m+58,84,"取消",false,()->popup=null);
            button(g,c+4,m+58,84,"确定",true,this::savePlayerLimits);
        } else if (popup!=Popup.EDIT) {
            boolean refresh=popup==Popup.REFRESH;
            g.drawCenteredString(font,"有 "+edits.size()+" 处未保存改动，确认丢弃吗？",c,m-24,GOLD);
            button(g,c-96,m+10,92,"继续编辑",true,()->popup=null);
            button(g,c+4,m+10,92,refresh?"丢弃并刷新":"丢弃关闭",false,()->{
                popup=null;
                if (refresh) request(); else minecraft.setScreen(parent);
            });
        } else {
            String title=field==1?"本局几率 (%)":field==0?tab==1?"数量倍率":"抽中权重":
                    tab==2?"候选地图数量":editing.equals("1")?"单人上限":"单局上限";
            String hint=field==1?"输入 0 到 100 的百分数，默认表示不限。":field==0?
                    tab==1?"开局人数乘以倍率，向下取整就是发放数量。":"数值越大越容易抽到，1 为正常基准。":
                    tab==2?"输入正整数，或选全部让所有入池地图参加投票。":
                    editing.equals("1")?"每名玩家最多获得几个修饰符。":"输入 0 到 99，限制本局最多出现的数量。";
            label(g,x,m-55,370,"调整【"+names.getOrDefault(editing,TABS[tab])+"】"+title,WHITE);
            label(g,x,m-36,370,error.isEmpty()?hint:error,error.isEmpty()?MUTED:GOLD);
            input.render(g,mx,my,tick);
            button(g,c-124,m-13,36,"-",false,()->adjust(-1));
            button(g,c+88,m-13,36,"+",false,()->adjust(1));
            String[] choices=presets();
            for (int i=0;i<choices.length;i++) {
                String s=choices[i];
                button(g,c-choices.length*26+i*52,m+12,52,s,input.getValue().equals(s),()->{
                    input.setValue(s);
                    input.setHighlightPos(0);
                    error="";
                });
            }
            button(g,c-88,m+39,84,"取消",false,()->popup=null);
            button(g,c+4,m+39,84,"确定",true,()->adjust(0));
        }
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
        if (busy || button!=0) return true;
        x/=scale;
        y/=scale;
        Runnable action=hover;
        hover=null;
        if (popup==null) {
            search.setFocused(search.isMouseOver(x,y));
            if (search.isFocused()) return search.mouseClicked(x,y,button);
            if (x>=right-7 && x<=right && y>=top+TOP && y<bottom && limit>0) {
                dragging=true;
                return mouseDragged(x*scale,y*scale,button,0,0);
            }
        } else if (popup==Popup.EDIT && input.isMouseOver(x,y)) return input.mouseClicked(x,y,button);
        else if (popup==Popup.PLAYERS) {
            boolean inMin=minInput.isMouseOver(x,y), inMax=maxInput.isMouseOver(x,y);
            minInput.setFocused(inMin);
            maxInput.setFocused(inMax);
            if (inMin) return minInput.mouseClicked(x,y,button);
            if (inMax) return maxInput.mouseClicked(x,y,button);
        } else if (popup==Popup.HELP && (Math.abs(x-center())>197 || Math.abs(y-mid())>68)) popup=null;
        if (action!=null) action.run();
        return true;
    }

    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        if (popup==null && dragging && travel>0)
            scroll=Math.clamp((int)((y/scale-top-TOP-(bottom-top-TOP-travel)/2d)*limit/travel),0,limit);
        return true;
    }

    @Override public boolean mouseReleased(double x,double y,int button) {
        dragging=false;
        return true;
    }

    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        if (popup==null) scroll=Math.clamp(scroll-(int)(dy*ROW),0,limit);
        return true;
    }

    @Override public boolean keyPressed(int key,int scan,int mods) {
        hover=null;
        if (key==256) onClose();
        else if (popup==Popup.EDIT) {
            if (key==257 || key==335) adjust(0);
            else input.keyPressed(key,scan,mods);
        } else if (popup==Popup.PLAYERS) {
            if (key==257 || key==335) savePlayerLimits();
            else if (key==258) {
                boolean toMax=minInput.isFocused();
                minInput.setFocused(!toMax);
                maxInput.setFocused(toMax);
            } else if (minInput.isFocused()) minInput.keyPressed(key,scan,mods);
            else if (maxInput.isFocused()) maxInput.keyPressed(key,scan,mods);
        } else if (popup==null) search.keyPressed(key,scan,mods);
        return true;
    }

    @Override public boolean charTyped(char ch,int mods) {
        if (popup==Popup.EDIT) return input.charTyped(ch,mods);
        if (popup==Popup.PLAYERS) return minInput.isFocused()?minInput.charTyped(ch,mods):maxInput.isFocused() && maxInput.charTyped(ch,mods);
        return popup==null && search.charTyped(ch,mods);
    }
}
