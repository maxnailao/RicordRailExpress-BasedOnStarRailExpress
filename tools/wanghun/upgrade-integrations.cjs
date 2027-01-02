const fs=require('fs');
const root='src/main/resources/assets/noellesroles/';
const labels={
 zh_cn:['一阶段永久献祭','二阶段链锁暂存','二阶段链锁冲击暂存','二阶段镰刃暂存','二阶段其他直接暂存','审判失败回归人数','审判超时暴毙','审判破盾','最终清场胜利','链锁救援'],
 zh_tw:['一階段永久獻祭','二階段鏈鎖暫存','二階段鏈鎖衝擊暫存','二階段鐮刃暫存','二階段其他直接暫存','審判失敗回歸人數','審判超時暴斃','審判破盾','最終清場勝利','鏈鎖救援'],
 en_us:['Phase-one sacrifices','Phase-two chain stashes','Phase-two thrust stashes','Phase-two scythe stashes','Other direct stashes','Players released after failure','Trial timeout deaths','Trial shield breaks','Final clear victories','Chain rescues']
};
const kinds=['permanent','stash_chain','stash_thrust','stash_scythe','stash_direct','release','timeout','shield_break','victory','rescue'];
for(const locale of Object.keys(labels)){
 const file=root+'lang/'+locale+'.json',json=JSON.parse(fs.readFileSync(file,'utf8'));
 const text=locale==='en_us'?{
 title:'Wanghun statistics',round:'Wanghun trial record',columns:'Category                    Round / Career',loading:'Loading...',offline:'This player must be online to view details.',
 summary:'Sacrifices %s · Chain %s · Thrust %s · Scythe %s · Released %s · Timeouts %s · Shield %s · Wins %s',music:'The Judgment of Hell'
 }:locale==='zh_tw'?{
 title:'亡魂分類統計',round:'亡魂審判紀錄',columns:'分類                    本局 / 累計',loading:'正在讀取……',offline:'請在目標玩家在線時查看明細。',
 summary:'獻祭%s · 鏈鎖%s · 衝擊%s · 鐮刃%s · 回歸%s · 暴斃%s · 破盾%s · 勝利%s',music:'來自地獄的審判'
 }:{title:'亡魂分类统计',round:'亡魂审判记录',columns:'分类                    本局 / 累计',loading:'正在读取……',offline:'请在目标玩家在线时查看明细。',
 summary:'献祭%s · 链锁%s · 冲击%s · 镰刃%s · 回归%s · 暴毙%s · 破盾%s · 胜利%s',music:'来自地狱的审判'};
 for(const [key,value] of Object.entries(text))if(key!=='music')json['stats.noellesroles.wanghun.'+key]=value;
 json['subtitles.noellesroles.wanghun.trial']=text.music;
 json['entity.noellesroles.wanghun_chain_target']=locale==='en_us'?'Hell chain':locale==='zh_tw'?'地獄鏈鎖':'地狱链锁';
 kinds.forEach((kind,index)=>json['stat.noellesroles.wanghun_'+kind]=labels[locale][index]);
 fs.writeFileSync(file,JSON.stringify(json,null,2)+'\n');
}
const soundFile=root+'sounds.json',sounds=JSON.parse(fs.readFileSync(soundFile,'utf8'));
sounds['wanghun.trial']={subtitle:'subtitles.noellesroles.wanghun.trial',sounds:[{name:'noellesroles:wanghun/music/trial',stream:true}]};
fs.writeFileSync(soundFile,JSON.stringify(sounds,null,2)+'\n');
