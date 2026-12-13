// lib/program.js —— 功能室：推导计划（plan）与自检
// 原则：不背固定清单，要求把"语境 → 需求 → 布局"的推导写下来，再核对落地。
// 用法：
//   plan({ climate:'寒带河谷', culture:'中世纪修道院', users:'修士12人', scale:'中型',
//          needs: [{kind:'hall', count:1, why:'迎客与集会'}, ...],
//          place: [{kind:'kitchen', floor:0, zone:'北侧服务区', why:'靠侧门与地窖'}] })
//   declareRoom('宴会厅', 'banquet', box)

var PROG_TYPES = {
  house: { label: '住宅', req: { hall: 1, living: 1, dining: 1, kitchen: 1, toilet: 1, bath: 1, bedroom: 2, study: 1, storage: 1 } },
  castle: { label: '城堡', req: { hall: 1, throne: 1, banquet: 1, kitchen: 1, toilet: 1, bath: 1, bedroom: 2, study: 1, armory: 1, storage: 1, guard: 1 } },
  palace: { label: '宫殿', req: { hall: 1, throne: 1, council: 1, banquet: 1, office: 1, archive: 1, guard: 1, kitchen: 1, storage: 1, bedroom: 2, bath: 1, toilet: 1 } },
  academy: { label: '学院', req: { hall: 1, library: 1, classroom: 1, lab: 1, office: 1, toilet: 1, storage: 1, dorm: 2 } },
  public: { label: '公共建筑', req: { hall: 1, main: 1, locker: 1, shower: 1, toilet_m: 1, toilet_f: 1, storage: 1, plant: 1, lounge: 1 } },
  arcane: { label: '魔法炼金', req: { hall: 1, alchemy: 1, ritual: 1, library: 1, storage: 1, bedroom: 2, study: 1, lab: 1 } },
  workshop: { label: '科技工坊', req: { hall: 1, assembly: 1, research: 1, power: 1, storage: 1, control: 1, dorm: 1 } },
  garden: { label: '赏景亭榭', req: { hall: 1, view: 2, tea: 1 } },
  demo: { label: '库演示', req: { living: 1, study: 1 } }
};

var PROG_MIN = {
  hall: [10, 10], throne: [9, 12], banquet: [10, 10], council: [9, 9],
  living: [7, 7], dining: [7, 7], kitchen: [6, 5], toilet: [3, 4], toilet_m: [3, 4], toilet_f: [3, 4],
  bath: [5, 5], shower: [4, 4], locker: [5, 5], bedroom: [6, 6], study: [5, 5],
  library: [8, 8], classroom: [7, 7], lab: [6, 6], alchemy: [5, 5], ritual: [8, 8],
  armory: [5, 5], storage: [4, 4], guard: [4, 4], office: [5, 5], archive: [5, 5],
  main: [12, 12], plant: [4, 4], lounge: [6, 6], dorm: [5, 5],
  assembly: [8, 8], research: [6, 6], power: [6, 6], control: [5, 5],
  view: [5, 5], tea: [4, 4], chapel: [6, 8], stable: [6, 8], cellar: [5, 5]
};

var PROGRAM = { type: null, plan: null, rooms: [] };

function programType(t) {
  if (!PROG_TYPES[t]) throw new Error('未知建筑类型：' + t);
  PROGRAM.type = t;
  return t;
}

// 推导计划：语境 + 需求（每项带理由）+ 布局（每项带理由）
function plan(p) {
  if (!p || !p.needs || !p.needs.length) throw new Error('plan() 至少要给出 needs（每项带 why）');
  for (var i = 0; i < p.needs.length; i++) {
    if (!p.needs[i].why) throw new Error('needs[' + i + '] (' + p.needs[i].kind + ') 缺少 why —— 写不出理由的房间就是不需要的');
  }
  PROGRAM.plan = p;
  return p;
}

function declareRoom(name, kind, box) {
  var w = Math.abs(box.x1 - box.x0) + 1, d = Math.abs(box.z1 - box.z0) + 1;
  var r = { n: name, kind: kind, w: w, d: d, y: box.y };
  PROGRAM.rooms.push(r);
  return r;
}

function auditProgram() {
  var out = { missing: [], undersized: [], unplanned: [], counts: {}, type: PROGRAM.type, planned: !!PROGRAM.plan };
  for (var i = 0; i < PROGRAM.rooms.length; i++) {
    var r = PROGRAM.rooms[i];
    out.counts[r.kind] = (out.counts[r.kind] || 0) + 1;
    var m = PROG_MIN[r.kind];
    if (m && Math.min(r.w, r.d) < Math.min(m[0], m[1])) {
      out.undersized.push(r.n + '(' + r.kind + ') ' + r.w + '×' + r.d + ' 小于 ' + m[0] + '×' + m[1]);
    }
  }

  if (PROGRAM.plan) {
    var need = {};
    for (var k = 0; k < PROGRAM.plan.needs.length; k++) {
      var nd = PROGRAM.plan.needs[k];
      need[nd.kind] = (need[nd.kind] || 0) + nd.count;
      if ((out.counts[nd.kind] || 0) < need[nd.kind]) {
        out.missing.push(nd.kind + '：计划 ' + need[nd.kind] + '，实有 ' + (out.counts[nd.kind] || 0) + '（理由：' + nd.why + '）');
      }
    }
    for (var kk in out.counts) {
      if (!need[kk]) out.unplanned.push(kk + '×' + out.counts[kk] + '（没有出现在 needs 里，等于没有理由支撑）');
    }
  } else if (PROGRAM.type && PROG_TYPES[PROGRAM.type]) {
    out.fallback = true;
    var req = PROG_TYPES[PROGRAM.type].req;
    for (var t in req) {
      if ((out.counts[t] || 0) < req[t]) out.missing.push(t + ' 需 ' + req[t] + '，实有 ' + (out.counts[t] || 0));
    }
  } else {
    out.missing.push('既没有 plan()，也没有 programType()');
  }
  return out;
}
