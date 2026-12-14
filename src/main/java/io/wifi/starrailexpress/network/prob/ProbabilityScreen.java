package io.wifi.starrailexpress.network.prob;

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
    private static final int TOP=92, ROW=32, GREEN=0xff67e6c4, GOLD=0xffffc572;
    private final Screen parent;
    private final Map<String,Value> original=new HashMap<>(), edits=new HashMap<>();
    private final Map<String,String> names=new HashMap<>();
    private final Map<String,Double> odds=new HashMap<>();
    private State state;
    private int tab, group, filter, scroll, limit, travel, mx, my;
    private boolean dragging, busy;
    private EditBox search, input;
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
        return !v.enabled() || r.tab()==0 && v.max()==0 ? 0:v.weight();
    }

    @Override protected void init() {
        String query=search==null?"":search.getValue();
        search=addWidget(new EditBox(font,9,29,width-98,15,Component.literal("搜索")));
        search.setHint(Component.literal("搜索名称或 ID"));
        search.setValue(query);
        search.setResponder(s->scroll=0);
        editing=null;
        dragging=false;
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g,int x,int y,float tick) {}
    @Override public void onClose() { minecraft.setScreen(parent); }

    private void button(GuiGraphics g,int x,int y,int w,String text,boolean active,Runnable action) {
        boolean over=mx>=x && mx<x+w-2 && my>=y && my<y+17;
        if (over) hover=action;
        g.fill(x,y,x+w-2,y+17,over?0xff375068:active?0xff175749:0xff243144);
        String label=font.plainSubstrByWidth(text,w-5);
        g.drawCenteredString(font,label,x+w/2-1,y+5,action==null?0xff8693a7:active?GREEN:0xffecf2fa);
        if (over && !label.equals(text)) tip=text;
    }

    private String weight(Value v) {
        return tab==0?new java.math.BigDecimal(Float.toString((float)v.weight())).stripTrailingZeros().toPlainString():number(v.weight());
    }

    private static String number(double d) {
        return java.math.BigDecimal.valueOf(d).stripTrailingZeros().toPlainString();
    }

    private static String percent(double d) { return String.format(Locale.ROOT,"%.1f%%",100*d); }

    private void edit(String key,int type) {
        editing=key;
        field=type;
        error="";
        search.setFocused(false);
        var v=value(key);
        input=new EditBox(font,width/2-103,height/2-23,206,17,Component.literal("数值"));
        input.setMaxLength(64);
        input.setValue(type==0?weight(v):type==1 && v.chance()>=0?number(v.chance()/100d):""+(type==1?-1:v.max()));
        input.setHighlightPos(0);
        input.setFocused(true);
    }

    private void accept(String text) {
        try {
            var d=new java.math.BigDecimal(text);
            Value v=value(editing);
            if (field==0) {
                double w=tab==2?d.intValueExact():tab==0?d.floatValue():d.doubleValue();
                if (w<0 || !(w<=Float.MAX_VALUE)) throw new ArithmeticException();
                change(editing,new Value(v.enabled(),w,v.chance(),v.max()));
            } else if (field==1) {
                int c=d.compareTo(java.math.BigDecimal.ONE.negate())==0?-1:d.movePointRight(2).intValueExact();
                if (c>10000 || c<0 && d.doubleValue()!=-1) throw new ArithmeticException();
                change(editing,new Value(v.enabled(),v.weight(),c,v.max()));
            } else {
                int m=d.intValueExact();
                if (tab==2?m< -1 || m==0:editing.equals("1")?m<0:m>99 || m<(tab==1?-2:-1))
                    throw new ArithmeticException();
                change(editing,new Value(v.enabled(),v.weight(),v.chance(),m));
            }
            editing=null;
            if (tab==2) estimate();
        } catch (NumberFormatException | ArithmeticException ex) { error="数值无效"; }
    }

    private void dialog(GuiGraphics g,float tick) {
        hover=null;
        tip=null;
        int x=width/2-105,y=height/2;
        g.fill(0,0,width,height,0xb0000000);
        g.fill(x-9,y-52,x+219,y+53,0xff192635);
        String title=field==0?(tab==1?"修饰符数量倍率":"权重 ≥ 0"):field==1?"每局启用概率 0~100%":
                tab==2?"候选数":editing.equals("1")?"单人上限":"单局上限 ≤ 99";
        g.drawString(font,title,x,y-43,GREEN);
        g.drawString(font,error,x+163,y-43,GOLD);
        input.render(g,mx,my,tick);
        String presets=field==0?(tab==2?"0 1 2 5 10":"0 0.5 1 2 5"):field==1?"-1 10 25 50 100":
                tab==2?"-1 3 5 8 10":editing.equals("1")?"0 1 2 3 4":tab==1?"-2 -1 0 1 2":"-1 0 1 2 3";
        int i=0;
        for (String p:presets.split(" ")) {
            String label=p.equals("-2")?"不限":p.equals("-1")?(field==1 || tab==0?"默认":tab==2?"全部":"不刷"):p+(field==1?"%":"");
            button(g,x+42*i++,y,42,label,false,()->accept(p));
        }
        button(g,x,y+25,105,"取消",false,()->editing=null);
        button(g,x+105,y+25,105,"确定",true,()->accept(input.getValue()));
    }

    @Override public void render(GuiGraphics g,int x,int y,float tick) {
        mx=x;
        my=y;
        hover=null;
        tip=null;
        g.fill(0,0,width,height,0xf5101722);
        if (busy || state==null) {
            g.drawCenteredString(font,"正在同步概率配置…",width/2,height/2,GREEN);
            return;
        }
        int w=(width-16)/3;
        for (int i=0;i<3;i++) {
            int page=i;
            button(g,8+w*i,6,w,TABS[i],tab==i,()->{
                tab=page;
                filter=scroll=0;
                search.setValue("");
            });
        }
        search.render(g,x,y,tick);
        String[] filters=tab==2?new String[]{"全部","已入池","未入池","已修改","未登记"}:
                new String[]{"全部","已启用","已禁用","已修改"};
        button(g,width-83,28,77,"状态 · "+filters[filter],filter!=0,()->{
            filter=(filter+1)%filters.length;
            scroll=0;
        });
        Value global=value(""+tab);
        if (tab==0) {
            int span=(width-132)/6;
            for (int i=0;i<6;i++) {
                int index=i;
                button(g,8+i*span,50,span,GROUPS[i],group==i,()->{group=index;scroll=0;});
            }
            button(g,width-124,50,118,global.enabled()?"自定义权重 开":"权重已关闭！",global.enabled(),()->toggle("0"));
        } else if (tab==1) {
            int half=(width-16)/2;
            button(g,8,50,half,"修饰符数量倍率 × "+number(global.weight()),edits.containsKey("1"),()->edit("1",0));
            button(g,8+half,50,half,"单人上限 "+global.max(),edits.containsKey("1"),()->edit("1",2));
        } else button(g,8,50,width-14,"每次投票随机候选数  "+(global.max()<0?"全部 (-1)":global.max()),edits.containsKey("2"),()->edit("2",2));

        int right=width-14, start=right-(tab==0?205:tab==1?141:100);
        g.drawString(font,tab==2?"地图 / 人数":"名称 / 限制",10,76,0xffadbcd1);
        g.drawString(font,tab==2?"入池     权重":tab==1?"启用     每局概率    上限":"启用    权重占比      每局概率   上限",start,76,0xffadbcd1);
        double[] sums=new double[6];
        List<Row> visible=new ArrayList<>();
        String q=search.getValue().strip().toLowerCase(Locale.ROOT);
        for (Row r:state.rows()) {
            if (r.tab()!=tab) continue;
            sums[r.group()]+=mass(r);
            if (tab==0 && group!=0 && r.group()!=group) continue;
            if (!q.isEmpty() && !(names.getOrDefault(r.key(),"")+" "+r.id()).toLowerCase(Locale.ROOT).contains(q)) continue;
            if (switch(filter) {
                case 1 -> value(r.key()).enabled();
                case 2 -> !value(r.key()).enabled();
                case 3 -> edits.containsKey(r.key());
                case 4 -> r.fresh();
                default -> true;
            }) visible.add(r);
        }
        int bottom=height-40, view=bottom-TOP;
        limit=Math.max(0,visible.size()*ROW-view);
        scroll=Math.clamp(scroll,0,limit);
        if (visible.isEmpty()) g.drawCenteredString(font,"没有匹配的条目",width/2,TOP+12,0xffadbcd1);
        g.enableScissor(6,TOP,right,bottom);
        int pointer=my;
        if (y<TOP || y>=bottom) my=-100;
        for (int i=scroll/ROW;i<visible.size();i++) {
            int line=TOP+ROW*i-scroll;
            if (line>=bottom) break;
            Row r=visible.get(i);
            String key=r.key();
            Value v=value(key);
            boolean over=my>=line && my<line+ROW;
            g.fill(7,line,right,line+ROW-1,over?0xff233449:i%2==0?0xff192434:0xff152030);
            if (r.color()!=0) g.fill(7,line,10,line+ROW-1,0xff000000|r.color());
            if (edits.containsKey(key)) g.fill(7,line,12,line+ROW-1,GOLD);
            String name=names.getOrDefault(key,r.id());
            String tags=(tab==0?GROUPS[r.group()]+" ":"")+r.tags()+(r.locked()?" 只读":"");
            double share=sums[r.group()]>0?mass(r)/sums[r.group()]:0;
            if (tab==2) {
                name+="  "+tags;
                double chance=odds.getOrDefault(key,0d);
                tags=v.weight()==0?"权重为零，不参与抽取":"单抽 "+percent(share)+" | 进池 "+(chance==1?"100%":chance==0?"0%":"~"+percent(chance));
            }
            g.drawString(font,font.plainSubstrByWidth(name,start-16),13,line+5,v.enabled()?0xffedf4fc:0xff8895a6);
            g.drawString(font,font.plainSubstrByWidth(tags,start-16),13,line+18,r.fresh() || r.locked()?GOLD:0xff97bacc);
            if (over) tip=name+"  "+r.id()+"\n"+tags
                    +(tags.contains("地图限定")?"\n实际刷新受地图规则影响":"")
                    +(tags.contains("绑定")?"\n与其他职业联动，可能无法独立刷新":"")
                    +(r.locked()?"\n职业不允许配置概率与上限":"");
            button(g,start,line+7,36,v.enabled()?"开":"关",v.enabled(),()->toggle(key));
            if (tab!=1) {
                button(g,start+36,line+(tab==0?1:7),64,weight(v),false,()->edit(key,0));
                if (tab==0) g.drawCenteredString(font,percent(share),start+67,line+20,GREEN);
            }
            if (tab!=2) {
                button(g,right-105,line+7,60,v.chance()<0?"默认":number(v.chance()/100d)+"%",false,r.locked()?null:()->edit(key,1));
                button(g,right-45,line+7,45,v.max()==-2?"不限":v.max()==-1?(tab==1?"不刷":"默认"):""+v.max(),false,r.locked()?null:()->edit(key,2));
            }
        }
        my=pointer;
        g.disableScissor();
        if (limit>0) {
            int thumb=Math.max(10,view*view/(limit+view));
            travel=view-thumb;
            int pos=TOP+(int)((double)scroll/limit*travel);
            g.fill(right+2,TOP,width-4,bottom,0xff233043);
            g.fill(right+2,pos,width-4,pos+thumb,GREEN);
        }
        g.drawString(font,"概率与池管理  /  "+visible.size()+" 项",9,bottom+4,0xffadbcd1);
        g.drawString(font,"已修改 "+edits.size()+" 项",width-86,bottom+4,edits.isEmpty()?GREEN:GOLD);
        int b=height-21;
        button(g,8,b,70,"保存并应用",!edits.isEmpty(),this::save);
        button(g,78,b,56,"撤销修改",false,()->{edits.clear();estimate();});
        button(g,134,b,90,"重置当前页默认",false,this::resetPage);
        button(g,width-88,b,41,"刷新",false,this::request);
        button(g,width-47,b,41,"关闭",false,this::onClose);
        if (editing!=null) dialog(g,tick);
        if (tip!=null) g.renderTooltip(font,font.split(Component.literal(tip),Math.min(220,width/2)),x,y);
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
        if (busy || button!=0) return false;
        if (editing!=null) {
            if (hover!=null) hover.run();
            else input.mouseClicked(x,y,button);
            return true;
        }
        if (search.isMouseOver(x,y)) return super.mouseClicked(x,y,button);
        setFocused(null);
        if (x>=width-14 && y>=TOP && y<height-40 && limit>0) {
            dragging=true;
            return mouseDragged(x,y,button,0,0);
        }
        if (hover!=null) hover.run();
        return true;
    }

    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        if (!dragging) return super.mouseDragged(x,y,button,dx,dy);
        scroll=Math.clamp((int)((y-TOP-(height-40-TOP-travel)/2d)*limit/travel),0,limit);
        return true;
    }

    @Override public boolean mouseReleased(double x,double y,int button) {
        dragging=false;
        return super.mouseReleased(x,y,button);
    }

    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        if (editing==null) scroll=Math.clamp(scroll-(int)(dy*ROW),0,limit);
        return true;
    }

    @Override public boolean keyPressed(int key,int scan,int mods) {
        if (editing==null) return super.keyPressed(key,scan,mods);
        if (key==256) editing=null;
        else if (key==257 || key==335) accept(input.getValue());
        else input.keyPressed(key,scan,mods);
        return true;
    }

    @Override public boolean charTyped(char ch,int mods) {
        return editing==null?super.charTyped(ch,mods):input.charTyped(ch,mods);
    }
}
