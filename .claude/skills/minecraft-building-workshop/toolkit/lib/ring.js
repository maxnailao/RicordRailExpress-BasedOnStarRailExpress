// lib/ring.js —— 环形扇区：先砌实心环带，再把每间房从里面"挖"出来
// 为什么要挖而不是画：画墙一定会在房间交界处留缝；挖出来的墙是同一块实体，天然连续。

// 遍历某个扇区（楔形 ∩ 圆环）落在每一列 x 上的 z 区间
function sectorCells(cx, cz, rIn, rOut, a0, a1, fn) {
  var full = (a1 - a0) >= 2 * Math.PI - 1e-6;   // 整环（单扇区试验用），不加楔形约束
  var d0x = Math.cos(a0), d0z = Math.sin(a0);
  var d1x = Math.cos(a1), d1z = Math.sin(a1);
  for (var x = -Math.ceil(rOut); x <= Math.ceil(rOut); x++) {
    var o2 = rOut * rOut - x * x;
    if (o2 < 0) continue;
    var zo = Math.sqrt(o2), segs = [];
    if (Math.abs(x) < rIn) {
      var zi = Math.sqrt(Math.max(0, rIn * rIn - x * x));
      if (zi < zo) { segs.push([zi, zo]); segs.push([-zo, -zi]); }
    } else {
      segs.push([-zo, zo]);
    }
    for (var i = 0; i < segs.length; i++) {
      var lo = segs[i][0], hi = segs[i][1], ok = true;
      if (!full) {
        // cross(d0, p) >= 0  →  d0x*z >= d0z*x
        if (d0x > 1e-9) lo = Math.max(lo, d0z * x / d0x);
        else if (d0x < -1e-9) hi = Math.min(hi, d0z * x / d0x);
        else if (-d0z * x < 0) ok = false;
        // cross(d1, p) <= 0  →  d1x*z <= d1z*x
        if (d1x > 1e-9) hi = Math.min(hi, d1z * x / d1x);
        else if (d1x < -1e-9) lo = Math.max(lo, d1z * x / d1x);
        else if (d1z * x < 0) ok = false;
      }
      if (!ok) continue;
      var l = Math.ceil(lo), r = Math.floor(hi);
      if (l <= r) fn(x, l, r);
    }
  }
}

// 一层环形台地：实心环 → 挖 12 间楔形房 → 铺地/天花 → 开窗 → 开径向门
function ringLevel(cx, cz, rIn, rOut, y, h, nSect, opt) {
  opt = opt || {};
  var body = opt.body || 'stone_bricks';
  var floor = opt.floor || 'polished_andesite';
  var ceil = opt.ceil || 'smooth_quartz';
  var seam = opt.seam == null ? 1 : opt.seam;

  // 1) 实心环带（一层一层填，保证上下一致）
  for (var x = -rOut; x <= rOut; x++) {
    var o2 = rOut * rOut - x * x;
    if (o2 < 0) continue;
    var zo = Math.sqrt(o2);
    if (Math.abs(x) < rIn) {
      var zi = Math.sqrt(Math.max(0, rIn * rIn - x * x));
      if (zi >= zo) continue;
      solid(cx + x, y, cz - Math.floor(zo), cx + x, y + h - 1, cz - Math.ceil(zi), body);
      solid(cx + x, y, cz + Math.ceil(zi), cx + x, y + h - 1, cz + Math.floor(zo), body);
    } else {
      solid(cx + x, y, cz - Math.floor(zo), cx + x, y + h - 1, cz + Math.floor(zo), body);
    }
  }

  // 2) 逐扇区挖房间
  var rooms = [], da = 2 * Math.PI / nSect;
  for (var s = 0; s < nSect; s++) {
    var a0 = s * da, a1 = (s + 1) * da;
    // 收缩：内弧留 1、外弧留 1、两侧径向各留 seam；单扇区整环试验时不收缩角度
    var padA = (seam + 0.6) / ((rIn + rOut) / 2);
    var aa0 = (nSect === 1) ? 0 : a0 + padA;
    var aa1 = (nSect === 1) ? 2 * Math.PI : a1 - padA;
    sectorCells(cx, cz, rIn + 1, rOut - 1, aa0, aa1, function (x, lo, hi) {
      clear(cx + x, y + 1, cz + lo, cx + x, y + (opt.open ? h - 1 : h - 2), cz + hi);
      fill(cx + x, y, cz + lo, cx + x, y, cz + hi, floor);
      if (!opt.open) fill(cx + x, y + h - 1, cz + lo, cx + x, y + h - 1, cz + hi, ceil);
    });

    // 3) 外弧开窗（沿弧每 7 格一扇，2 宽 3 高）
    var wy0 = y + 4, wy1 = wy0 + 2;
    sectorCells(cx, cz, rOut - 1, rOut, a0 + padA, a1 - padA, function (x, lo, hi) {
      if (((x + 1000) % 7) > 1) return;
      clear(cx + x, wy0, cz + lo, cx + x, wy1, cz + hi);
    });

    // 4) 内弧开窗（朝中庭）
    sectorCells(cx, cz, rIn, rIn + 1, a0 + padA, a1 - padA, function (x, lo, hi) {
      if (((x + 1000) % 9) > 1) return;
      clear(cx + x, wy0, cz + lo, cx + x, wy1, cz + hi);
    });

    rooms.push({
      n: '扇' + s + '@' + y, cx: cx, cz: cz, rIn: rIn, rOut: rOut,
      a0: a0, a1: a1, y: y, h: h, poly: true, open: !!opt.open
    });
    ROOMS.push(rooms[rooms.length - 1]);
  }

  // 5) 径向门：相邻两扇之间挖一个 2×3 的洞
  for (var t = 0; t < nSect; t++) {
    var a = t * da, rm = (rIn + rOut) / 2;
    var px = Math.round(cx + rm * Math.cos(a)), pz = Math.round(cz + rm * Math.sin(a));
    clear(px - 1, y + 1, pz - 1, px + 1, y + 3, pz + 1);
    set(px, y + 4, pz, 'quartz_stairs[facing=north,half=top]');
    OPENS.push({ kind: 'door', x0: px - 1, z0: pz - 1, x1: px + 1, z1: pz + 1, y0: y, y1: y + 3 });
  }
  return rooms;
}

// 极坐标 → 世界坐标
function pol(cx, cz, r, a) { return { x: Math.round(cx + r * Math.cos(a)), z: Math.round(cz + r * Math.sin(a)) }; }
// 朝向圆心（把家具正面朝内摆）
function dirToCenter(a) {
  var dx = -Math.cos(a), dz = -Math.sin(a);
  if (Math.abs(dx) > Math.abs(dz)) return dx > 0 ? 'e' : 'w';
  return dz > 0 ? 's' : 'n';
}
