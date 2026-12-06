const assert=require('node:assert/strict');
const Journey=require('../app/src/main/assets/journey.js');

function arithmetic(){
  const wallet={primogems:159,intertwined:2,acquaint:7,banner:'301'};
  const known={historyMayHaveGaps:false,banners:[{key:'301',known5:true,pity5:87,cap5:90},{key:'302',known5:true,pity5:78,cap5:80},{key:'200',known5:true,pity5:86,cap5:90}]};
  let result=Journey.budget(wallet,known);
  assert.equal(result.saved,2);assert.equal(result.remainder,159);assert.equal(result.shortfall,1);assert.equal(result.primogemGap,1);
  result=Journey.budget({...wallet,primogems:160},known);assert.equal(result.saved,3);assert.equal(result.shortfall,0);assert.equal(result.primogemGap,0);
  result=Journey.budget({...wallet,primogems:320,banner:'200'},known);assert.equal(result.saved,9);assert.equal(result.fate,'acquaint');
  result=Journey.budget({...wallet,banner:'302'},known);assert.equal(result.untilLimit,2);assert.equal(result.shortfall,0);
  for(const history of [{},{...known,historyMayHaveGaps:true},{banners:known.banners},{historyMayHaveGaps:false,banners:[{key:'301',known5:false,pity5:87,cap5:90}]},{historyMayHaveGaps:false,banners:[{key:'301',known5:true,pity5:90,cap5:90}]}])assert.equal(Journey.budget(wallet,history).shortfall,null);
  for(const bad of [{...wallet,banner:301},{...wallet,banner:'100'},{...wallet,primogems:-1},{...wallet,primogems:1.5},{...wallet,intertwined:1000000},{...wallet,acquaint:'3'}])assert.throws(()=>Journey.validWallet(bad));
  const now=Date.parse('2026-12-06T19:59:00Z');
  const reminders={server:'asia',materials:[{name:'Ballad',enabled:true,days:[3,6,7]},{name:'Freedom',enabled:true,days:[1,4,7]},{name:'Hidden',enabled:false,days:[7]}],resin:{current:199,recordedAt:now-480000}};
  result=Journey.today(reminders,now);assert.equal(result.estimated,200);assert.equal(result.gameDay,7);assert.equal(result.available.length,2);assert.equal(result.resetAt,Date.parse('2026-12-06T20:00:00Z'));
  result=Journey.today(reminders,now+60000);assert.equal(result.gameDay,1);assert.equal(result.available.length,1);
  assert.equal(Journey.today({},now).estimated,null);
  assert.equal(Journey.today({...reminders,resin:{current:40,recordedAt:now+1000}},now).clockChanged,true);
  assert.equal(Journey.today({...reminders,resin:{current:0,recordedAt:now-479999}},now).estimated,0);
  const synced={source:'hoyolab',sourceStatus:'fresh',current:50,capacity:200,recordedAt:now,fullAt:now+150*480000-240000};
  result=Journey.today({...reminders,resin:synced},now);assert.equal(result.estimated,50);assert.equal(result.fullAt,synced.fullAt);assert.equal(result.accountSource,true);
  assert.equal(Journey.today({...reminders,resin:synced},now+239999).estimated,50);
  assert.equal(Journey.today({...reminders,resin:synced},now+240000).estimated,51);
  assert.equal(Journey.today({...reminders,resin:synced},synced.fullAt).estimated,200);
  result=Journey.today({...reminders,resin:{...synced,current:235}},now+86400000);assert.equal(result.estimated,235);
  result=Journey.today({...reminders,resin:{...synced,source:'hoyolab_disconnected'}},now);assert.equal(result.disconnected,true);assert.equal(result.estimated,50);
  result=Journey.today({...reminders,resin:{...synced,fullAt:0,estimated:51}},now);assert.equal(result.estimated,51);assert.equal(result.fullAt,null);
  result=Journey.today({...reminders,resin:{...synced,current:0,fullAt:0,estimated:null}},now);assert.equal(result.estimated,0);
  result=Journey.today({...reminders,resin:{...synced,current:null}},now);assert.equal(result.estimated,null);
  assert.equal(Journey.today({...reminders,resin:{...synced,recordedAt:now+1000}},now).estimated,50);
  assert.equal(Journey.today({...reminders,resin:{current:235,recordedAt:now}},now).estimated,null);
  return 'Wallet conversion, separate Fate pools, gaps, input bounds, manual resin, account recovery phase, overcap, cached source, clock skew, and Sunday reset';
}

module.exports=arithmetic;
if(require.main===module)console.log('PASS: '+arithmetic());
