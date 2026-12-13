// lib/windowfix.js —— 收尾统一处理洞口：先给窗装玻璃，再把所有门重新挖通
// 铁律：玻璃只能填窗，绝不能填门；处理完门必须再清一遍，防止窗的填充波及门洞。

var WINDOW_GLASS = 'glass_pane';

function fixWindows() {
  var nWin = 0, nDoor = 0;
  // 1) 窗：装玻璃
  for (var i = 0; i < OPENS.length; i++) {
    var o = OPENS[i];
    if (o.kind !== 'window') continue;
    for (var y = o.y0; y <= o.y1; y++)
      for (var z = o.z0; z <= o.z1; z++)
        for (var x = o.x0; x <= o.x1; x++)
          set(x, y, z, WINDOW_GLASS);
    nWin++;
  }
  // 2) 门：重新挖通（窗的处理可能覆盖到门洞）
  for (var j = 0; j < OPENS.length; j++) {
    var d = OPENS[j];
    if (d.kind !== 'door') continue;
    for (var y2 = d.y0 + 1; y2 <= d.y0 + 2; y2++)
      for (var z2 = d.z0; z2 <= d.z1; z2++)
        for (var x2 = d.x0; x2 <= d.x1; x2++)
          clear(x2, y2, z2, x2, y2, z2);
    nDoor++;
  }
  return { windows: nWin, doors: nDoor };
}
