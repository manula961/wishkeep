const assert = require('node:assert/strict');
const planner = require('../app/src/main/assets/planner.js');
let checks = 0;
function eq(a,b,label) { assert.deepEqual(a,b,label);checks++; }
function throws(fn,pattern) { assert.throws(fn,pattern);checks++; }
function item(result,key) { return result.resources.find(row=>row.key===key) || {needed:0,remaining:0}; }

const venti=planner.calculate({kind:'character',entityId:'venti',fromLevel:1,toLevel:90});
eq(venti.exp,8362650,'Exact cumulative character EXP');
eq(venti.mora,2093400,'Mora for the selected mixed-book budget plus six ascensions');
eq(venti.ascensionMora,420000);
eq(item(venti,'cecilia').needed,168);
eq(item(venti,'hurricane_seed').needed,46);
eq(item(venti,'heroWit').needed,415);
eq(item(venti,'adventurerExp').needed,11);
eq(item(venti,'wandererAdvice').needed,12);
const owned=planner.calculate({kind:'character',entityId:'venti',fromLevel:1,toLevel:90,owned:{mora:1000000,materials:{cecilia:100,hurricane_seed:50}}});
eq(owned.remainingMora,1093400);
eq(item(owned,'cecilia').remaining,68);
eq(item(owned,'hurricane_seed').remaining,0);
const ownedExp=planner.calculate({kind:'character',entityId:'venti',fromLevel:1,toLevel:90,owned:{heroWit:1000}});
eq(ownedExp.remainingExp,0);
eq(ownedExp.resources.filter(r=>['heroWit','adventurerExp','wandererAdvice'].includes(r.key)).every(r=>r.remaining===0),true);

const beforeAscend=planner.calculate({kind:'character',entityId:'venti',fromLevel:20,toLevel:20});
const afterAscend=planner.calculate({kind:'character',entityId:'venti',fromLevel:20,toLevel:20,targetAscended:true});
eq(beforeAscend.mora,0);
eq(afterAscend.exp,0);
eq(afterAscend.mora,20000);
eq(item(afterAscend,'cecilia').needed,3);
eq(planner.calculate({kind:'character',entityId:'venti',fromLevel:20,toLevel:20,currentAscended:true}).mora,0);
const eighty=planner.calculate({kind:'character',entityId:'venti',fromLevel:80,toLevel:90});
const eightyAscended=planner.calculate({kind:'character',entityId:'venti',fromLevel:80,toLevel:90,currentAscended:true});
eq(eighty.mora-eightyAscended.mora,120000);
throws(()=>planner.calculate({kind:'character',fromLevel:20,toLevel:40,currentExp:10}),/ascended/);
const complete=planner.calculate({kind:'character',entityId:'venti',fromLevel:90,toLevel:100});
eq(complete.exp,0);eq(complete.mora,0);eq(item(complete,'masterless-stella-fortuna').needed,3);
eq(item(planner.calculate({kind:'character',fromLevel:95,toLevel:100}),'masterless-stella-fortuna').needed,2);
eq(item(planner.calculate({kind:'character',fromLevel:90,toLevel:95}),'masterless-stella-fortuna').needed,1);
throws(()=>planner.calculate({kind:'character',fromLevel:90,toLevel:96}),/95 or 100/);
throws(()=>planner.calculate({kind:'character',fromLevel:95,toLevel:90}),/at least/);
eq(planner.calculate({kind:'character',fromLevel:100,toLevel:100}).resources.length,0);

for(const [rarity,exp,maximum] of [[3,52275,12],[4,122675,16],[5,270475,20]]) {
 const result=planner.calculate({kind:'artifact',rarity,fromLevel:0,toLevel:maximum});
 eq(result.exp,exp);eq(result.mora,exp);
}
const artifact=planner.calculate({kind:'artifact',rarity:5,fromLevel:0,toLevel:20,currentExp:100,owned:{artifactExp:2000,mora:1000}});
eq(artifact.exp,270375);eq(artifact.remainingExp,268375);eq(artifact.remainingMora,269375);
throws(()=>planner.calculate({kind:'artifact',rarity:3,fromLevel:0,toLevel:20}),/12/);

const talent=planner.calculate({kind:'talent',entityId:'venti',fromLevel:1,toLevel:10});
eq(talent.mora,1652500);
eq(item(talent,'teachings_of_ballad').needed,3);
eq(item(talent,'guide_to_ballad').needed,21);
eq(item(talent,'philosophies_of_ballad').needed,38);
eq(item(talent,'tail_of_boreas').needed,6);
eq(item(talent,'crown_of_insight').needed,1);
eq(item(talent,'guide_to_ballad').days,[3,6,7]);
const triple=planner.calculate({kind:'talent',entityId:'venti',fromLevel:1,toLevel:10,talentCount:3});
eq(triple.mora,4957500);eq(item(triple,'crown_of_insight').needed,3);
throws(()=>planner.calculate({kind:'talent',entityId:'traveler_anemo',fromLevel:1,toLevel:10}),/special/);
throws(()=>planner.calculate({kind:'talent',fromLevel:1,toLevel:13}),/10/);

const wolf=planner.calculate({kind:'weapon',entityId:'wolfs_gravestone',fromLevel:1,toLevel:90});
eq(wolf.exp,9064450);eq(wolf.ascensionMora,225000);eq(wolf.mora,1131520);
eq(item(wolf,'chaos_device').needed,23);eq(item(wolf,'chaos_core').needed,41);
for(const [rarity,exp] of [[3,3988200],[4,6042650],[5,9064450]]) {
 eq(planner.calculate({kind:'weapon',rarity,fromLevel:1,toLevel:90}).exp,exp);
}
throws(()=>planner.calculate({kind:'unknown'}),/category/);
throws(()=>planner.calculate({kind:'character',entityId:'not-a-real-entity'}),/catalog/);
throws(()=>planner.calculate({kind:'character',fromLevel:-1,toLevel:90}),/whole number/);
throws(()=>planner.calculate({kind:'character',owned:{mora:-1}}),/Owned Mora/);
throws(()=>planner.calculate({kind:'character',currentExp:Infinity}),/whole number/);
eq(planner.meta.characters.length,128);eq(planner.meta.weapons.length,243);
eq(planner.meta.farmMaterials.every(row=>row.days.includes(7)&&row.days.every(day=>day>=1&&day<=7)),true);
// Structural checks resolve each named recipe using actual shipped data; no guessed families.
for(const character of planner.meta.characters) {
 const result=planner.calculate({kind:'character',entityId:character.id,fromLevel:1,toLevel:90});
 assert(result.resources.every(row=>Number.isInteger(row.needed)&&row.needed>0));
 if(character.talentSupported) planner.calculate({kind:'talent',entityId:character.id,fromLevel:1,toLevel:10});
}
checks++;
for(const weapon of planner.meta.weapons) planner.calculate({kind:'weapon',entityId:weapon.id,fromLevel:1,toLevel:90});
checks++;
console.log(`PASS: ${checks} planner assertions, plus all 128 character and 243 weapon recipes.`);
