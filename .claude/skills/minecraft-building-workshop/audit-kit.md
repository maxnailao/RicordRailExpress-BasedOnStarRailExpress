# 施工自检套件（整图模式专用）

放在程序**最前面**，一次贴完。它只做一件事：把你自己盖的东西登记成「盒子 / 门洞 / 节点」，
最后跑一遍 `audit()` 告诉你哪里重叠、哪里路断、哪里走不进去。

**为什么便宜**：数组条目是几十到几百（地块数 + 门数 + 节点数），跟百万个方块无关；
运行时只多一次 O(n²) 的合并（n 最大几百），比一条 `fill` 大平面便宜得多。
**它不读世界**——沙箱里没有回读接口，所以一切判定都靠你自己登记的坐标，不靠体素表。

## 代码

```js
// ===== bp-kit v1 · 整图模式专用；单栋小件不必贴 =====
// 只登记「盒子 / 门洞 / 节点」，不维护体素表。
var BX = {lot:[], road:[], door:[], node:[], res:[], fail:[], warn:[]};

// 1) 用地红线：每栋建筑/每块地先声明一次；y 带必须写，楼叠楼就靠它区分
function lot(name, x0, z0, x1, z1, yFrom, yTo) {
  var o = {n:name,
    x0:Math.min(x0,x1), x1:Math.max(x0,x1),
    z0:Math.min(z0,z1), z1:Math.max(z0,z1),
    y0:(yFrom==null?G:yFrom), y1:(yTo==null?G+40:yTo)};
  for (var i=0;i<BX.lot.length;i++) {
    var b=BX.lot[i];
    // 共墙不算重叠（深 0~1 格），真插进去（两轴都 ≥2 格）才报
    var ox = Math.min(o.x1,b.x1) - Math.max(o.x0,b.x0);
    var oz = Math.min(o.z1,b.z1) - Math.max(o.z0,b.z0);
    if (ox >= 2 && oz >= 2 && o.y0 < b.y1 && b.y0 < o.y1) {
      BX.fail.push('重叠 '+name+'×'+b.n+' y'+Math.max(o.y0,b.y0)+'~'+Math.min(o.y1,b.y1));
    }
  }
  BX.lot.push(o); return o;
}

// 2) 道路：只走横平竖直，一段一个 fill；拐点必须落在 pts 里
function road(name, pts, w, block, y) {
  var hw=((w||5)-1)>>1, blk=block||'smooth_stone', ay=(y==null?G:y);
  for (var i=0;i<pts.length-1;i++) {
    var a=pts[i], b=pts[i+1];
    if (a[0]!==b[0] && a[1]!==b[1]) { BX.warn.push('路非正交 '+name+'#'+(i+1)); continue; }
    fill(Math.min(a[0],b[0])-hw, ay, Math.min(a[1],b[1])-hw,
         Math.max(a[0],b[0])+hw, ay, Math.max(a[1],b[1])+hw, blk);
  }
  BX.road.push(name);
  for (var k=0;k<pts.length;k++) BX.node.push({id:name, x:pts[k][0], y:ay, z:pts[k][1]});
}

// 3) 门洞：整栋砌完之后统一挖；同时登记两侧通行点 + 门后保留区
function door(name, x0,y0,z0, x1,y1,z1, dir) {
  clear(x0,y0,z0, x1,y1,z1);
  dir = dir || (Math.abs(x1-x0) > Math.abs(z1-z0) ? 'ew' : 'ns');
  var cx=(x0+x1)>>1, cz=(z0+z1)>>1, cy=y0+1, a, b;
  if (dir==='ns') { a={x:cx,y:cy,z:Math.min(z0,z1)-1}; b={x:cx,y:cy,z:Math.max(z0,z1)+1}; }
  else            { a={x:Math.min(x0,x1)-1,y:cy,z:cz}; b={x:Math.max(x0,x1)+1,y:cy,z:cz}; }
  BX.door.push({n:name, dir:dir});
  BX.node.push({id:'@'+name, x:a.x, y:a.y, z:a.z});
  BX.node.push({id:'@'+name, x:b.x, y:b.y, z:b.z});
  BX.res.push({x0:a.x-1,x1:a.x+1,z0:a.z-1,z1:a.z+1});
  BX.res.push({x0:b.x-1,x1:b.x+1,z0:b.z-1,z1:b.z+1});
  if (y1-y0+1 < 2) BX.fail.push('门净高<2 '+name);
}

// 4) 楼层口：楼梯/电梯每一层都要登记，上下层才不会判成不通
function port(name, x, y, z) { BX.node.push({id:'@'+name, x:x, y:y, z:z, port:true}); }

// 5) 家具避让：摆家具前问一句，门后 1 格内不许放
function reserved(x, z) {
  for (var i=0;i<BX.res.length;i++) { var r=BX.res[i];
    if (x>=r.x0 && x<=r.x1 && z>=r.z0 && z<=r.z1) return true; }
  return false;
}

// 6) 最后调一次：返回一段文字，直接 note(audit())
function audit() {
  var N=BX.node, n=N.length, par=[], i, j;
  for (i=0;i<n;i++) par[i]=i;
  function find(x){ while(par[x]!==x){ par[x]=par[par[x]]; x=par[x]; } return x; }
  function uni(p,q){ p=find(p); q=find(q); if (p!==q) par[p]=q; }
  for (i=0;i<n;i++) for (j=i+1;j<n;j++) {
    var A=N[i], B=N[j];
    var dx=Math.abs(A.x-B.x), dz=Math.abs(A.z-B.z), dy=Math.abs(A.y-B.y);
    var near = Math.max(dx,dz) <= 3;
    if (A.id===B.id) uni(i,j);
    else if (near && dy<=1) uni(i,j);                      // 同层 3 格内算接上
    else if (near && dy<=6 && A.port && B.port) uni(i,j);  // 上下层：两端口都登记才算通
  }
  var start=-1, lowN=-1, lowY=1e9;
  for (i=0;i<n;i++) {
    if (N[i].id==='@主入口') start=i;
    if (N[i].y<lowY) { lowY=N[i].y; lowN=i; }
  }
  if (start<0) { start=lowN; if (n) BX.warn.push('未登记 @主入口'); }
  var roots={};
  for (i=0;i<n;i++) { var r=find(i); (roots[r]=roots[r]||[]).push(i); }
  var sr = start>=0 ? find(start) : -1, dead=[];
  for (var k in roots) {
    if (+k===sr) continue;
    var seen={};
    for (var t=0;t<roots[k].length;t++) {
      var id=N[roots[k][t]].id;
      if (!seen[id] && dead.length<8) { seen[id]=1; dead.push(id); }
    }
  }
  var out='[AUDIT] 地块'+BX.lot.length+' 路'+BX.road.length+' 门'+BX.door.length+' 节点'+n;
  if (BX.fail.length) out+='\n[AUDIT] FAIL '+BX.fail.join(' / ');
  if (dead.length)    out+='\n[AUDIT] 不通 '+dead.join(' / ');
  if (BX.warn.length) out+='\n[AUDIT] WARN '+BX.warn.join(' / ');
  if (!BX.fail.length && !dead.length) out+='\n[AUDIT] PASS';
  return out;
}
```

## 用法（顺序不能改）

```js
// ---- P0 场地：先路，后地 ----
road('主路', [[0,G,0],[200,G,0]], 7);
road('环路', [[0,0],[0,120],[120,120],[120,0],[0,0]], 5);   // 每条路在路口断开、共用同一个坐标
port('主入口', 0, G+1, 0);

// ---- P1 地块：y 带写清楚，楼叠楼就靠 y 带分开 ----
lot('西塔', -60,-60, -10,-10, G, G+120);
lot('裙楼',  10,-60,  80, 40, G, G+20);     // 塔楼从 G+20 起，就不会跟裙楼判重叠

// ---- P2..Pn 正常 fill / set 建造，家具摆之前问 reserved() ----
// ---- Pn+1 最后统一挖门洞：y0 写该层楼板面，通行点自动落在 y0+1，正好跟路面/楼板对齐 ----
door('西塔南门', -50, G, -61, -46, G+2, -60);      // ns，2 格净高
door('裙楼东门',  81, G,  10,  82, G+2,  14, 'ew');

// ---- 收尾 ----
note(audit());
if (BX.fail.length) throw new Error(BX.fail.join('; '));   // 可选：硬失败，逼自己改
```

## 规则

1. 共墙（重叠深度 0~1 格）不算重叠，两个轴都插进去 ≥2 格才报——放宽是为了不误报，真穿模一定抓住。
2. `road()` 一段只发 1 次 `fill`，所以比手写铺装更省；但只能横平竖直，斜路另算。
3. `door()` 必须在**全部墙体和家具之后**调用，这是"门窗必通"最省的一招：挖在最后，没有东西能挡住它。
4. `port()` 不写就永远判"上下层不通"；上下两层要**两个端口都登记**才连得上，单边登记不算。
5. `audit()` 里的 3 格/6 格是容差，不是精度保证：它抓的是"完全没接"，不是"接得丑"。
6. 有 `FAIL` 或 `不通` 就不许交；`WARN` 可以带着交，但要在 `note()` 里说明为什么留着。
