(function (root, factory) {
  'use strict';
  if (typeof module === 'object' && module.exports) module.exports = factory(require('./planner-data.js'));
  else root.WishPlanner = factory(root.WISHKEEP_ENHANCEMENT_DATA);
})(typeof globalThis !== 'undefined' ? globalThis : this, function (data) {
  'use strict';
  if (!data) throw new Error('Enhancement tables are unavailable. Reopen the app.');
  var caps = [20, 40, 50, 60, 70, 80];
  var days = { monday: 1, tuesday: 2, wednesday: 3, thursday: 4, friday: 5, saturday: 6, sunday: 7 };
  var books = [{ key: 'heroWit', name: 'Hero’s Wit', exp: 20000 }, { key: 'adventurerExp', name: 'Adventurer’s Experience', exp: 5000 }, { key: 'wandererAdvice', name: 'Wanderer’s Advice', exp: 1000 }];
  var ores = [{ key: 'mysticOre', name: 'Mystic Enhancement Ore', exp: 10000 }, { key: 'fineOre', name: 'Fine Enhancement Ore', exp: 2000 }, { key: 'ore', name: 'Enhancement Ore', exp: 400 }];
  var characters = Object.create(null), weapons = Object.create(null);
  data.characters.forEach(function (item) { characters[item.id] = item; });
  data.weapons.forEach(function (item) { weapons[item.id] = item; });
  function farmDays(material) {
    var output = (material && material.days || []).map(function (day) { return days[day]; }).filter(Boolean);
    if (output.length && output.indexOf(7) < 0) output.push(7);
    return output.sort(function (a, b) { return a - b; });
  }
  var meta = {
    version: '1.1.0', dataDate: data.meta.catalogCommitted.slice(0, 10), retrievedAt: data.meta.retrieved, catalogCommit: data.meta.catalogCommit,
    sources: data.meta.sources.map(function (source) { return { title: source.name, url: source.url.replace('/paimon-moe/blob/main/', '/paimon-moe/blob/' + data.meta.catalogCommit + '/') }; }),
    caps: { character: Array.from({length: 90}, function (_, i) { return i + 1; }).concat([95, 100]), weapon: {3:90,4:90,5:90}, artifact: {3:12,4:16,5:20}, talent:10 },
    characters: data.characters.map(function (item) { return {id:item.id,name:item.name,rarity:item.rarity,talentSupported:!!item.talents}; }).sort(function (a,b) { return a.name.localeCompare(b.name); }),
    weapons: data.weapons.map(function (item) { return {id:item.id,name:item.name,rarity:item.rarity,type:item.type}; }).sort(function (a,b) { return a.name.localeCompare(b.name); }),
    farmMaterials: Object.keys(data.materials).filter(function (key) { return farmDays(data.materials[key]).length; }).map(function (key) { var item=data.materials[key]; return {id:key,name:item.name,days:farmDays(item)}; }).sort(function (a,b) { return a.name.localeCompare(b.name); })
  };
  function integer(value, label, minimum, maximum, fallback) {
    if (value === undefined || value === null || value === '') value = fallback;
    var result = Number(value);
    if (!Number.isFinite(result) || Math.floor(result) !== result || result < minimum || result > maximum)
      throw new Error(label + ' must be a whole number from ' + minimum + ' to ' + maximum + '.');
    return result;
  }
  function phase(level, ascended) {
    var count = caps.filter(function (cap) { return level > cap; }).length;
    if (ascended && caps.indexOf(level) >= 0) count++;
    return Math.min(6, count);
  }
  function calculate(raw) {
    var input = raw || {}, kind = input.kind || 'character';
    if (['character','weapon','artifact','talent'].indexOf(kind) < 0) throw new Error('Choose a supported enhancement category.');
    var entity = null;
    if (input.entityId) {
      entity = (kind === 'weapon' ? weapons : characters)[input.entityId];
      if (!entity || kind === 'artifact') throw new Error('This item is not in the bundled catalog. Choose a listed item or the generic planner.');
    }
    var rarity = entity ? entity.rarity : integer(input.rarity, 'Rarity', 3, 5, 5);
    var max = kind === 'character' ? 100 : kind === 'weapon' ? 90 : kind === 'artifact' ? meta.caps.artifact[rarity] : 10;
    var min = kind === 'artifact' ? 0 : 1;
    var from = integer(input.fromLevel, 'Current level', min, max, min);
    var to = integer(input.toLevel, 'Target level', min, max, max);
    if (kind === 'character' && (meta.caps.character.indexOf(from) < 0 || meta.caps.character.indexOf(to) < 0)) throw new Error('Beyond level 90, choose the breakthrough levels 95 or 100.');
    if (to < from) throw new Error('Target level must be at least your current level.');
    var owned = input.owned && typeof input.owned === 'object' ? input.owned : {};
    var materialInventory = owned.materials && typeof owned.materials === 'object' ? owned.materials : {};
    var ownedMora = integer(owned.mora, 'Owned Mora', 0, 2000000000, 0);
    var resources = Object.create(null), notes = [], exp = 0, mora = 0, remainingExp = 0, ascensionMora = 0, levelingMora = 0;
    function resource(key, name, amount, inventoryValue, dayList) {
      if (!amount) return;
      if (!resources[key]) {
        var held = integer(inventoryValue === undefined ? materialInventory[key] : inventoryValue, 'Owned ' + name, 0, 2000000000, 0);
        resources[key] = {key:key,name:name,needed:0,owned:held,remaining:0,days:dayList || []};
      }
      resources[key].needed += amount;
      resources[key].remaining = Math.max(0, resources[key].needed - resources[key].owned);
    }
    function item(key, amount) {
      var info = data.materials[key];
      resource(key, info ? info.name : key === 'crown_of_insight' ? 'Crown of Insight' : key.replace(/_/g,' '), amount, undefined, farmDays(info));
    }
    function genericCharacter(stage) {
      var gemKeys=['sliver','fragment','fragment','chunk','chunk','gemstone'];
      var gemCounts=[1,3,6,3,6,6], enemyKeys=['tier1','tier1','tier2','tier2','tier3','tier3'];
      resource('generic:gem:'+gemKeys[stage], 'Elemental gemstone · '+gemKeys[stage], gemCounts[stage]);
      resource('generic:boss', 'Normal boss ascension drop', [0,2,4,8,12,20][stage]);
      resource('generic:local', 'Local specialty', [3,10,20,30,45,60][stage]);
      resource('generic:enemy:'+enemyKeys[stage], 'Enemy material · '+enemyKeys[stage].replace('tier','tier '), [3,15,12,18,12,24][stage]);
      return [20000,40000,60000,80000,100000,120000][stage];
    }
    function genericWeapon(stage) {
      var template=data.weapons.find(function (weapon) { return weapon.rarity===rarity; }).ascensions[stage];
      var tiers=[2,3,3,4,4,5], enemyTiers=[1,1,2,2,3,3];
      var labels=['Weapon ascension material · '+tiers[stage]+'★','Elite enemy material · tier '+enemyTiers[stage],'Common enemy material · tier '+enemyTiers[stage]];
      template.items.forEach(function (part,i) { resource('generic:weapon:'+i+':'+(i===0?tiers[stage]:enemyTiers[stage]),labels[i],part.count); });
      return template.mora;
    }
    // Spend owned items first, then propose a mixed-item budget separately at each cap.
    // This accounts for EXP that is lost when a character hits an ascension boundary.
    function feed(segments, types, ratio) {
      var stock = {}, used = {}, buy = {};
      types.forEach(function (type) { stock[type.key]=integer(owned[type.key],'Owned '+type.name,0,10000000,0);used[type.key]=0;buy[type.key]=0; });
      var supplied=0;
      segments.forEach(function (required) {
        var need=required;
        types.forEach(function (type) {
          var count=Math.min(stock[type.key],Math.floor(need/type.exp));
          stock[type.key]-=count;used[type.key]+=count;need-=count*type.exp;supplied+=count*type.exp;
        });
        if (need>0) {
          for(var i=types.length-1;i>=0;i--) {
            var candidate=types[i];
            if(stock[candidate.key]>0 && candidate.exp>=need) {
              stock[candidate.key]--;used[candidate.key]++;supplied+=candidate.exp;need=0;break;
            }
          }
        }
        remainingExp+=need;
        // Round once to the smallest usable unit, then express it with larger items.
        var smallest=types[types.length-1].exp;
        var purchase=Math.ceil(need/smallest)*smallest;
        types.forEach(function (type) {
          var count=Math.floor(purchase/type.exp);purchase-=count*type.exp;buy[type.key]+=count;supplied+=count*type.exp;
        });
        if (purchase!==0) throw new Error('EXP item budget could not be calculated.');
      });
      types.forEach(function(type){resource(type.key,type.name,used[type.key]+buy[type.key],owned[type.key]);});
      return Math.ceil(supplied/ratio);
    }
    if (kind==='character' || kind==='weapon') {
      var table=kind==='character'?data.characterExp:data.weaponExp[String(rarity)];
      var normalFrom=Math.min(from,90), normalTo=Math.min(to,90);
      var progress=integer(input.currentExp,'Current EXP progress',0,100000000,0);
      if(progress>0 && caps.indexOf(normalFrom)>=0 && !input.currentAscended) throw new Error('At an ascension cap, mark the current level as ascended before entering EXP progress.');
      var next=normalFrom<90 ? table[normalFrom]-table[normalFrom-1] : 0;
      if ((next===0 && progress!==0) || (next>0 && progress>=next)) throw new Error('Current EXP must be less than the EXP needed for the next level.');
      var startPhase=phase(normalFrom,!!input.currentAscended), endPhase=phase(normalTo,!!input.targetAscended);
      // A same-level plan never removes an ascension that the player already owns.
      endPhase=Math.max(startPhase,endPhase);
      for(var s=startPhase;s<endPhase;s++) {
        if(entity) {
          var recipe=entity.ascensions[s];
          if(!recipe) throw new Error('This ascension recipe is unavailable in the bundled catalog.');
          ascensionMora+=recipe.mora;recipe.items.forEach(function(part){item(part.id,part.count);});
        } else ascensionMora+=kind==='character'?genericCharacter(s):genericWeapon(s);
      }
      exp=Math.max(0,table[normalTo-1]-table[normalFrom-1]-(normalTo>normalFrom?progress:0));
      var breaks=caps.concat([90]).filter(function(cap){return cap>normalFrom&&cap<normalTo;}).concat([normalTo]);
      var cursor=normalFrom,segments=[],first=true;
      breaks.forEach(function(end){var cost=Math.max(0,table[end-1]-table[cursor-1]-(first&&end>cursor?progress:0));if(cost)segments.push(cost);cursor=end;first=false;});
      levelingMora=feed(segments,kind==='character'?books:ores,kind==='character'?5:10);
      mora=levelingMora+ascensionMora;
      if(kind==='character') {
        var stella=0;if(from<95&&to>=95)stella++;if(from<100&&to>=100)stella+=2;
        resource('masterless-stella-fortuna','Masterless Stella Fortuna',stella);
        notes.push('EXP books are budgeted at each ascension cap. This is one usable mix; a different mix can change wasted EXP and Mora.');
        if(to>90) notes.push('Level 90→95 uses 1 Masterless Stella Fortuna; 95→100 uses 2 more. These breakthroughs need no additional EXP books or Mora.');
      } else notes.push('The ore budget uses mixed ores at each cap. Actual Mora can vary with returned excess ore, sacrificed weapons, or event discounts.');
      if(!entity)notes.push('Generic material families are shown. Select a named '+kind+' for its specific materials and farming days.');
    } else if(kind==='artifact') {
      var artifactTable=data.artifactExp[String(rarity)];
      var artifactProgress=integer(input.currentExp,'Current EXP progress',0,100000000,0);
      var nextArtifact=from<max?artifactTable[from+1]-artifactTable[from]:0;
      if((nextArtifact===0&&artifactProgress!==0)||(nextArtifact>0&&artifactProgress>=nextArtifact)) throw new Error('Current EXP must be below the next artifact level requirement.');
      exp=Math.max(0,artifactTable[to]-artifactTable[from]-(to>from?artifactProgress:0));
      var artifactOwned=integer(owned.artifactExp,'Owned artifact EXP',0,1000000000,0);
      remainingExp=Math.max(0,exp-artifactOwned);mora=exp;levelingMora=mora;
      resource('artifactExp','Artifact EXP',exp,artifactOwned);
      notes.push('Baseline without random 2×/5× enhancement bonuses. Feeding already-upgraded artifacts can reduce the Mora cost; this estimate uses fresh fodder EXP.');
      notes.push('Owned artifact EXP means unspent EXP available from fodder or enhancement items.');
    } else {
      if(entity&&!entity.talents)throw new Error('This character has special per-level talent materials. Its talent recipe is not supported; use the official enhancement calculator.');
      var count=integer(input.talentCount,'Number of talents',1,3,1), requiredAscension=0;
      for(var level=from;level<to;level++) {
        var cost=data.talentCosts[level-1];mora+=cost.mora*count;requiredAscension=Math.max(requiredAscension,cost.ascension);
        if(entity) {
          item(entity.talents.books[cost.book.rarity-2],cost.book.amount*count);
          item(entity.talents.enemy[cost.commonMaterial.rarity-1],cost.commonMaterial.amount*count);
          if(cost.bossMaterial)item(entity.talents.boss,cost.bossMaterial*count);
        } else {
          resource('generic:talentbook:'+cost.book.rarity,'Talent book · '+cost.book.rarity+'★',cost.book.amount*count);
          resource('generic:talentenemy:'+cost.commonMaterial.rarity,'Enemy material · tier '+cost.commonMaterial.rarity,cost.commonMaterial.amount*count);
          resource('generic:weeklyboss','Weekly boss talent material',cost.bossMaterial*count);
        }
        item('crown_of_insight',cost.eventMaterial*count);
      }
      notes.push('Base talent levels 1–10; constellation bonuses are not paid upgrades. '+count+' talent'+(count===1?' is':'s are')+' assumed to start and finish at the chosen levels.');
      if(requiredAscension)notes.push('The target talent level needs character ascension phase '+requiredAscension+'. Character ascension costs are a separate plan.');
      if(!entity)notes.push('Choose a named character for its talent book, enemy drop, and weekly boss material. Traveler talent recipes are not included.');
    }
    var title=(entity?entity.name:kind==='artifact'?rarity+'★ artifact':kind==='weapon'?rarity+'★ weapon':kind==='talent'?'Talent upgrade':'Character upgrade');
    var result={kind:kind,title:title,entityId:entity?entity.id:'',rarity:rarity,fromLevel:from,toLevel:to,exp:exp,mora:mora,levelingMora:levelingMora,ascensionMora:ascensionMora,remainingExp:remainingExp,remainingMora:Math.max(0,mora-ownedMora),resources:Object.keys(resources).map(function(key){return resources[key];}),notes:notes};
    result.summary=title+' '+from+' → '+to+': '+exp.toLocaleString('en-US')+' EXP, '+mora.toLocaleString('en-US')+' Mora planned. Still needed: '+result.remainingMora.toLocaleString('en-US')+' Mora; '+result.resources.filter(function(row){return row.remaining>0;}).map(function(row){return row.remaining+' '+row.name;}).join(', ')+'.';
    return result;
  }
  return {meta:meta,calculate:calculate};
});
