// 亡魂玩法修订与顶部阶段条的三语言文案。
const fs = require('node:fs');
const locales = {
  zh_cn: ['地狱赐福', '锁链已耗尽，按技能键消耗一层护盾，接受地狱赐福', '地狱赐福已降临，你获得了嗜血镰刃。',
    '链锁冲击确认命中后必定拉入暂存，护盾不阻挡捕获。六条锁链耗尽并结束拉入后，可用技能键主动消耗一层护盾进入地狱赐福形态，获得嗜血镰刃。镰刃击杀的倒地吞尸为装饰，不生成可交互尸体，审判失败仍按二阶段暂存规则回归。审判曲随主音量播放。'],
  zh_tw: ['地獄賜福', '鎖鏈已耗盡，按技能鍵消耗一層護盾，接受地獄賜福', '地獄賜福已降臨，你獲得了嗜血鐮刃。',
    '鏈鎖衝擊確認命中後必定拉入暫存，護盾不阻擋捕獲。六條鎖鏈耗盡並結束拉入後，可用技能鍵主動消耗一層護盾進入地獄賜福形態，獲得嗜血鐮刃。鐮刃擊殺的倒地吞屍為裝飾，不產生可互動屍體，審判失敗仍按二階段暫存規則回歸。審判曲隨主音量播放。'],
  en_us: ["Hell's Blessing", 'Chains exhausted. Press your ability key to spend one shield and accept the blessing.', "Hell's blessing grants you the Blood Scythe.",
    'A confirmed Chain Thrust captures its target even through a shield. After all six chains and their pulls finish, press the ability key to spend one shield and enter Hell\'s Blessing with the Blood Scythe. Scythe victims fall and sink as a visual effect. No interactive corpse is created, and temporary victims still return if the trial fails. Trial music follows master volume.']
};
for (const [lang, text] of Object.entries(locales)) {
  const file = 'src/main/resources/assets/noellesroles/lang/' + lang + '.json';
  const json = JSON.parse(fs.readFileSync(file,'utf8'));
  json['skill.noellesroles.wanghun.blessing']=text[0];
  json['hud.noellesroles.wanghun.blessing_ready']=text[1];
  json['message.noellesroles.wanghun.blessing']=text[2];
  json['hud.noellesroles.wanghun.blessing']=text[0];
  fs.writeFileSync(file,JSON.stringify(json,null,2)+'\n');
  const introFile='src/main/resources/assets/role_modifier_intro/lang/'+lang+'.json';
  const intro=JSON.parse(fs.readFileSync(introFile,'utf8'));
  for(const suffix of ['', '.simple']){
    const key='info.screen.roleid.wanghun'+suffix;
    if(intro[key]&&!intro[key].includes(text[3]))intro[key]+='\n\n'+text[3];
  }
  fs.writeFileSync(introFile,JSON.stringify(intro,null,2)+'\n');
}
