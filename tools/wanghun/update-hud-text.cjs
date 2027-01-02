// 同步亡魂 HUD、组合键说明与镰刃标题的三语言文本。
const fs = require('node:fs');
const translations = {
  zh_cn: ['技能已就绪', '冷却剩余 %s 秒', '当前阶段不可用', 'Shift + %s 切换技能', '嗜血镰刃'],
  zh_tw: ['技能已就緒', '冷卻剩餘 %s 秒', '目前階段不可用', 'Shift + %s 切換技能', '嗜血鐮刃'],
  en_us: ['Skill ready', 'Cooldown %s s', 'Unavailable in this phase', 'Shift + %s to switch skills', 'Blood Scythe']
};
for (const [locale, text] of Object.entries(translations)) {
  const file = 'src/main/resources/assets/noellesroles/lang/' + locale + '.json';
  const json = JSON.parse(fs.readFileSync(file, 'utf8'));
  ['skill_ready', 'cooldown_remaining', 'unavailable', 'switch_hint'].forEach((key, i) => json['hud.noellesroles.wanghun.' + key] = text[i]);
  json['skill.noellesroles.wanghun.scythe'] = text[4];
  fs.writeFileSync(file, JSON.stringify(json, null, 2) + String.fromCharCode(10));
  const introFile = 'src/main/resources/assets/role_modifier_intro/lang/' + locale + '.json';
  const intro = JSON.parse(fs.readFileSync(introFile, 'utf8'));
  const help = locale === 'en_us'
    ? 'Hold Shift and press your ability key to cycle available skills. The marked player has a blood-red outline visible only to you, including through walls. Casting the mark plays a private red-particle effect.'
    : locale === 'zh_tw'
      ? '按住 Shift 再按技能鍵，可循環切換目前階段的技能。亡魂本人可透視帶有惡魔之印的目標，顯示血紅輪廓。成功施印的紅色粒子特效僅亡魂本人可見。'
      : '按住 Shift 再按技能键，可循环切换当前阶段的技能。亡魂本人可透视带有恶魔之印的目标，显示血红轮廓。成功施印的红色粒子特效仅亡魂本人可见。';
  for (const suffix of ['', '.simple']) {
    const key = 'info.screen.roleid.wanghun' + suffix;
    if (intro[key] && !intro[key].includes(help)) intro[key] += String.fromCharCode(10, 10) + help;
  }
  fs.writeFileSync(introFile, JSON.stringify(intro, null, 2) + String.fromCharCode(10));
}
