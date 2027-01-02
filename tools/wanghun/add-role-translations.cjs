const fs = require('fs');
const zh = {
 'announcement.star.role.wanghun':'亡魂',
 'announcement.star.goals.wanghun':'来自地狱的咆哮...',
 'message.noellesroles.wanghun.enter':'来自地狱的枷锁正在松动...',
 'message.noellesroles.wanghun.marked':'你已被刻上烙印...',
 'message.noellesroles.wanghun.summoning':'恶魔之子即将降临...',
 'message.noellesroles.wanghun.calm':'重归平静...',
 'message.noellesroles.wanghun.sacrifice':'亡魂将 %s 献祭给了「恶魔」',
 'message.noellesroles.wanghun.victory':'地狱已降临...',
 'skill.noellesroles.wanghun.mark':'恶魔之印',
 'skill.noellesroles.wanghun.chain':'地狱链锁',
 'skill.noellesroles.wanghun.summon':'地狱在召唤',
 'skill.noellesroles.wanghun.thrust':'链锁冲击',
 'hud.noellesroles.wanghun.progress':'献祭 %s / 8',
 'hud.noellesroles.wanghun.summoning':'地狱在召唤  %s',
 'hud.noellesroles.wanghun.trial':'来自地狱的审判  %s',
 'hud.noellesroles.wanghun.phase.phase_one':'亡魂',
 'hud.noellesroles.wanghun.phase.summoning':'地狱在召唤',
 'hud.noellesroles.wanghun.phase.trial':'恶魔之子',
 'hud.noellesroles.wanghun.ready':'献祭已满，请在技能选择中主动开启地狱在召唤',
 'hud.noellesroles.wanghun.holes':'剩余红洞 %s / 6',
 'hud.noellesroles.wanghun.scythe':'镰刃收割 %s  攻击距离 +%s 格',
 'hud.noellesroles.wanghun.cooldown':'%s  %s 秒',
 'death_reason.noellesroles.wanghun_sacrifice':'被亡魂献祭',
 'death_reason.noellesroles.wanghun_backlash':'审判超时，被地狱反噬',
 'announcement.star.winners.wanghun':'亡魂胜利',
 'announcement.star.win.wanghun':'地狱已降临...',
 'replay.noellesroles.wanghun.permanent':'%s 完成了一阶段献祭，%s 真正死亡',
 'replay.noellesroles.wanghun.stash_chain':'%s 用地狱链锁暂存了 %s',
 'replay.noellesroles.wanghun.stash_thrust':'%s 用链锁冲击暂存了 %s',
 'replay.noellesroles.wanghun.stash_scythe':'%s 用嗜血镰刃暂存了 %s',
 'replay.noellesroles.wanghun.stash_direct':'%s 的直接击杀使 %s 进入二阶段暂存',
 'replay.noellesroles.wanghun.release':'%s 的地狱消散，%s 回归',
 'replay.noellesroles.wanghun.rescue':'%s 的链锁被打断，%s 获救',
 'replay.noellesroles.wanghun.summon':'%s 主动开启地狱召唤',
 'replay.noellesroles.wanghun.trial':'%s 开启九十秒审判',
 'replay.noellesroles.wanghun.shield_break':'%s 的护盾破碎，获得嗜血镰刃',
 'replay.noellesroles.wanghun.timeout':'%s 审判失败，遭到地狱反噬',
 'replay.noellesroles.wanghun.victory':'%s 让地狱降临成功降临'
};
const enValues = [
 'Wanghun','Complete eight sacrifices, begin the summoning, then eliminate every other player within the 90-second trial.',
 'The shackles of hell are loosening...','You have been branded...','The child of the devil approaches...',
 'Peace returns...','Wanghun sacrificed %s to the Devil','Hell has descended...',
 'Devil\'s Mark','Hell Chains','Hell Is Calling','Chain Thrust',
 'Sacrifices %s / 8','Hell Is Calling  %s','Trial from Hell  %s','Wanghun','Hell Is Calling','Child of the Devil',
 'Eight sacrifices complete. Select Hell Is Calling to begin.','Portals remaining %s / 6','Scythe harvests %s  Reach +%s blocks','%s  %s seconds',
 'Sacrificed by Wanghun','Trial expired, consumed by hell','Wanghun wins','Hell has descended...',
 '%s completed a phase-one sacrifice. %s truly died','%s stashed %s with Hell Chains','%s stashed %s with Chain Thrust',
 '%s stashed %s with the Blood Scythe','%s directly defeated %s into phase-two stasis','%s\'s hell faded. %s returned',
 '%s\'s chains were broken. %s was rescued','%s began the summoning','%s began the 90-second trial',
 '%s\'s shield broke, granting the Blood Scythe','%s failed the trial and was consumed by hell','%s cleared the field. Hell descended'
];
const en=Object.fromEntries(Object.keys(zh).map((k,i)=>[k,enValues[i]]));
if(enValues.length!==Object.keys(zh).length)throw Error('Translation count mismatch');
const twMap={'魂':'魂','恶':'惡','链':'鏈','锁':'鎖','镰':'鐮','刃':'刃','狱':'獄','审':'審','判':'判','时':'時','归':'歸','暂':'暫','进':'進','阶':'階','个':'個','请':'請','选':'選','择':'擇','启':'啟','动':'動','满':'滿','够':'夠','击':'擊','杀':'殺','获':'獲','盾':'盾','碎':'碎','场':'場','来':'來','将':'將','献':'獻','给':'給','换':'換','间':'間','会':'會','复':'復','见':'見','显':'顯','对':'對','与':'與','为':'為','尸':'屍','体':'體','枪':'槍','后':'後','败':'敗','红':'紅','剩':'剩','数':'數','标':'標','记':'記','围':'圍','围':'圍','围':'圍','则':'則','无':'無','战':'戰','离':'離','钟':'鐘','发':'發','护':'護'};
const traditional=s=>s.replace(/./gu,c=>twMap[c]||c);
function append(path, entries){
 const old=fs.readFileSync(path,'utf8'); const parsed=JSON.parse(old);
 const fresh=Object.fromEntries(Object.entries(entries).filter(([k])=>!(k in parsed)));
 if(!Object.keys(fresh).length)return;
 fs.writeFileSync(path,old.trimEnd().replace(/\}\s*$/,',\n'+JSON.stringify(fresh,null,2).slice(2))+'\n');
 JSON.parse(fs.readFileSync(path,'utf8'));
}
const intro='独立中立阵营，18 人及以上才会自然刷新。\n复用技能选择界面切换恶魔之印、地狱链锁和地狱在召唤。\n恶魔之印冷却 15 秒，20 格内单目标。链锁冷却 5 秒，只能作用于 4 格内的中印目标。链锁 0.2–2.6 秒可被其他玩家用刀枪打断，目标不能自救。\n一阶段链锁完成会真正杀死目标，8 次后主动开启 30 秒召唤。二阶段由亡魂造成的击杀改为临时暂存，失败时回归，一阶段死者不回归。\n召唤结束进入 90 秒审判，获得一层护盾、移速 +0.01 和六次可命中的链锁冲击，冷却 2 秒。破盾后再增加 0.01 移速，改持嗜血镰刃。按住使用键旋转举刀，蓄力完成后松手斜劈，落空直接旋转回位。镰刃攻击间隔 3 秒，每次收割增加 0.2 格距离，最多增加 1 格。\n审判内清光所有其他玩家立即独立胜利。超时亡魂强制出局，二阶段暂存者全部回归。召唤和审判暂停总计时。';
for(const lang of ['zh_cn','zh_tw','en_us']){
 append('src/main/resources/assets/noellesroles/lang/'+lang+'.json',lang==='en_us'?en:lang==='zh_tw'?Object.fromEntries(Object.entries(zh).map(([k,v])=>[k,traditional(v)])):zh);
 const text=lang==='en_us'?'Independent neutral, naturally available with at least 18 players. Select skills through the existing skill UI. Mark (15s cooldown, 20 blocks), then chain (5s cooldown, 4 blocks). Other players can rescue with a knife or gun during 0.2–2.6 seconds. Phase-one sacrifices are real deaths. After eight sacrifices, manually summon for 30 seconds. The 90-second trial grants one shield and six chain thrust portals (2s cooldown). Breaking the shield grants the bound Blood Scythe and more speed. Hold use to charge, release to slash. Each scythe harvest adds 0.2 blocks of reach, capped at 1.0. All phase-two victims are temporarily stashed. Clear everyone to win immediately. Timeout forces Wanghun out and returns only phase-two victims. The match timer pauses during summoning and trial.':lang==='zh_tw'?traditional(intro):intro;
 append('src/main/resources/assets/role_modifier_intro/lang/'+lang+'.json',{'info.screen.roleid.wanghun':text,'info.screen.roleid.wanghun.simple':text});
}
