(function () {
  'use strict';
  var $ = function (id) { return document.getElementById(id); };
  var ui = window.WishkeepUI;
  var native = typeof window.WishKeep !== 'undefined';
  var kind = 'character';
  var kindDefaults = { character: [1, 90], weapon: [1, 90], artifact: [0, 20], talent: [1, 10] };
  var selectedEntities = { character: '', weapon: '', talent: '' };
  var materialsOwned = Object.create(null);
  var resourceNodes = Object.create(null);
  var lastPlan = null;
  var accountCurrentLock = null;
  var savedPlanner = { version: 1, activeId: '', plans: [], error: '' };
  var selectedPlanId = '';
  var plannerStateLoaded = false;
  var planDirty = false;
  var planRevision = 0;
  var loadingPlan = false;
  var pendingPlanSave = null;
  var renderedSavedPlans = '';
  var renderedCombinedGoals = '';
  var combinedGoalSelection = Object.create(null);
  var plannerDemo = false;
  var realPlanDraft = null;
  var attachedPlan = null;
  var ai = { configured: false, endpoint: '', hasAccessToken: false, busy: false, messages: [], error: '' };
  var renderedMessages = '';
  var settingsDirty = false;
  var savingSettings = false;
  var pendingQuestion = '';
  var pendingPlanContext = null;
  var sendingQuestion = false;
  var reminder = { server: 'asia', serverDay: 1, serverResetAt: 0, farmingEnabled: false, notificationPermission: false, materials: [], resin: { current: 0, recordedAt: 0, estimated: 0, threshold: 180, enabled: false, thresholdAt: 0, fullAt: 0, capacity: 200, minutesPerResin: 8 }, error: '' };
  var resinDirty = false;
  var resinSaving = false;
  var pendingFarm = null;
  var dayNames = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'];
  var shortDays = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];

  function node(tag, cls, value) { var n = document.createElement(tag); if (cls) n.className = cls; if (value !== undefined) n.textContent = String(value); return n; }
  function clear(el) { while (el.firstChild) el.removeChild(el.firstChild); }
  function text(id, value) { $(id).textContent = String(value); }
  function format(value) { var n = Number(value); return Number.isFinite(n) ? Math.max(0, Math.round(n)).toLocaleString('en-US') : '—'; }
  function isDemo() { return ui && ui.isDemo(); }
  function toast(message) { if (ui) ui.toast(message); }
  function numberInput(id) {
    if ($(id).validity && ($(id).validity.badInput || $(id).validity.customError)) throw new Error('Enter a complete, whole, non-negative number.');
    var value = $(id).value.trim();
    if (value === '') return 0;
    var number = Number(value);
    if (!Number.isFinite(number) || number < 0 || !Number.isInteger(number) || number > 999999999) throw new Error('Use whole, non-negative numbers for EXP and inventory.');
    return number;
  }
  function sourceUrl(value) {
    try { var url = new URL(String(value)); return url.protocol === 'https:' && !url.username && !url.password ? url.href : null; }
    catch (_) { return null; }
  }
  function sourceLink(source) {
    var href = sourceUrl(source && source.url);
    if (!href) return null;
    var link = node('a', 'source-link', String(source.title || new URL(href).hostname).slice(0, 160));
    link.href = href; link.target = '_blank'; link.rel = 'noopener noreferrer';
    link.addEventListener('click', function (event) {
      if (native && typeof window.WishKeep.openSource === 'function') { event.preventDefault(); window.WishKeep.openSource(href); }
    });
    return link;
  }
  function planner() { return window.WishPlanner; }
  function catalog() {
    var meta = planner() && planner().meta || {};
    var entries = kind === 'weapon' ? meta.weapons : meta.characters;
    if (!Array.isArray(entries)) return [];
    return entries.filter(function (entry) { return entry && entry.id != null && (kind !== 'weapon' || Number(entry.rarity) >= 3 && Number(entry.rarity) <= 5); });
  }
  function selectedEntity() { var id = $('planner-entity').value; return catalog().find(function (entry) { return String(entry.id) === id; }); }
  function availableLevels() {
    var meta = planner() && planner().meta || {};
    var caps = meta.caps || {};
    if (kind === 'character') return Array.isArray(caps.character) ? caps.character : Array.from({ length: 90 }, function (_, i) { return i + 1; });
    var rarity = Number($('planner-rarity').value);
    var min = kind === 'artifact' ? 0 : 1;
    var cap = kind === 'talent' ? Number(caps.talent || 10) : kind === 'artifact' ? Number(caps.artifact && caps.artifact[rarity] || ({ 3: 12, 4: 16, 5: 20 })[rarity]) : Number(caps.weapon && caps.weapon[rarity] || 90);
    return Array.from({ length: cap - min + 1 }, function (_, i) { return i + min; });
  }
  function setLevels(reset) {
    var levels = availableLevels();
    ['planner-from', 'planner-to'].forEach(function (id, index) {
      var old = reset ? kindDefaults[kind][index] : Number($(id).value);
      clear($(id));
      levels.forEach(function (level) { var option = node('option', '', level); option.value = String(level); $(id).appendChild(option); });
      if (levels.indexOf(old) < 0) old = index ? levels[levels.length - 1] : levels[0];
      $(id).value = String(old);
    });
    updateCapChoices();
  }
  function updateCapChoices() {
    var ascension = kind === 'character' || kind === 'weapon';
    var milestones = [20, 40, 50, 60, 70, 80];
    var currentCap = ascension && milestones.indexOf(Number($('planner-from').value)) >= 0;
    var targetCap = ascension && milestones.indexOf(Number($('planner-to').value)) >= 0;
    $('planner-current-ascension-wrap').hidden = !currentCap;
    $('planner-target-ascension-wrap').hidden = !targetCap;
    if (!currentCap) $('planner-current-ascended').checked = false;
    if (!targetCap) $('planner-target-ascended').checked = false;
    $('planner-progress-wrap').hidden = kind === 'talent' || kind === 'character' && Number($('planner-from').value) >= 90;
  }
  function chooseKind(next) {
    if (!Object.prototype.hasOwnProperty.call(kindDefaults, next)) return;
    clearAccountCurrent();
    if (kind !== 'artifact') selectedEntities[kind] = $('planner-entity').value;
    kind = next;
    document.querySelectorAll('.kind-tab').forEach(function (button) { var active = button.dataset.kind === kind; button.classList.toggle('active', active); button.setAttribute('aria-selected', String(active)); button.tabIndex = active ? 0 : -1; });
    $('planner-panel').setAttribute('aria-labelledby', 'planner-kind-' + kind);
    $('planner-entity-wrap').hidden = kind === 'artifact';
    $('planner-entity-label').textContent = kind === 'weapon' ? 'Weapon' : 'Character';
    $('planner-entity').setAttribute('aria-label', kind === 'weapon' ? 'Weapon' : 'Character');
    $('planner-rarity-wrap').hidden = kind === 'character' || kind === 'talent';
    $('planner-talent-count-wrap').hidden = kind !== 'talent';
    $('planner-progress').value = '0';
    $('planner-current-ascended').checked = false; $('planner-target-ascended').checked = false;
    var entity = $('planner-entity'); clear(entity);
    var blank = node('option', '', kind === 'weapon' ? 'General weapon costs' : kind === 'talent' ? 'General talent costs' : 'General character costs'); blank.value = ''; entity.appendChild(blank);
    catalog().slice().sort(function (a, b) { return String(a.name).localeCompare(String(b.name)); }).forEach(function (entry) {
      var option = node('option', '', entry.name + (kind === 'talent' && entry.talentSupported === false ? ' · talents unavailable' : '')); option.value = String(entry.id); entity.appendChild(option);
    });
    entity.value = selectedEntities[kind] || '';
    if (!entity.value) entity.value = '';
    updateEntityRarity(); setLevels(true);
    ['character', 'weapon', 'artifact'].forEach(function (category) { document.querySelectorAll('.owned-' + category).forEach(function (el) { el.hidden = category !== kind; }); });
    calculate(false);
  }
  function updateEntityRarity() {
    var entry = selectedEntity();
    if (entry && [3, 4, 5].indexOf(Number(entry.rarity)) >= 0) $('planner-rarity').value = String(entry.rarity);
    $('planner-rarity').disabled = kind === 'weapon' && Boolean(entry);
  }
  function resourceInputError() {
    var invalid = Object.keys(resourceNodes).find(function (key) { return !resourceNodes[key].input.validity.valid; });
    return invalid ? 'Enter a whole owned amount from 0 to 999999 for ' + resourceNodes[invalid].name.textContent + '.' : '';
  }
  function readPlanInput(allowInvalidResources, preserveDraft) {
    var materialError = !allowInvalidResources && resourceInputError();
    if (materialError) throw new Error(materialError);
    var owned = { materials: Object.assign({}, materialsOwned) };
    ['mora', 'heroWit', 'adventurerExp', 'wandererAdvice', 'mysticOre', 'fineOre', 'ore', 'artifactExp'].forEach(function (key) { owned[key] = preserveDraft ? $('owned-' + key).value : numberInput('owned-' + key); });
    return { kind: kind, entityId: $('planner-entity').value, rarity: Number($('planner-rarity').value), fromLevel: Number($('planner-from').value), toLevel: Number($('planner-to').value), currentExp: accountCurrentLock || $('planner-progress-wrap').hidden ? 0 : preserveDraft ? $('planner-progress').value : numberInput('planner-progress'), currentAscended: $('planner-current-ascended').checked, targetAscended: $('planner-target-ascended').checked, owned: owned, talentCount: Number($('planner-talent-count').value) };
  }
  function clearAccountCurrent() {
    accountCurrentLock = null;
    $('planner-from').disabled = false;
    $('planner-current-ascended').disabled = false;
    $('planner-progress').disabled = false;
    $('planner-current-source').hidden = true;
    $('planner-current-source').textContent = '';
    $('planner-account-exp-note').hidden = true;
  }
  function applyAccountCurrent(details) {
    if (isDemo() || !details || typeof details !== 'object' || details.kind !== kind || String(details.entityId || '') !== $('planner-entity').value || !$('planner-entity').value) return false;
    var level = Number(details.fromLevel);
    if (!Number.isInteger(level) || availableLevels().indexOf(level) < 0) return false;
    var ascended = typeof details.currentAscended === 'boolean' ? details.currentAscended : null;
    var source = typeof details.sourceLabel === 'string' ? details.sourceLabel.trim().slice(0, 120) : 'HoYoLAB account';
    var changed = Number($('planner-from').value) !== level || $('planner-progress').value !== '0';
    $('planner-from').value = String(level);
    if (Number($('planner-to').value) < level) { $('planner-to').value = String(level); changed = true; }
    $('planner-progress').value = '0';
    updateCapChoices();
    if (ascended !== null && !$('planner-current-ascension-wrap').hidden) {
      if ($('planner-current-ascended').checked !== ascended) changed = true;
      $('planner-current-ascended').checked = ascended;
    }
    accountCurrentLock = { kind: kind, entityId: $('planner-entity').value, fromLevel: level, currentAscended: ascended };
    $('planner-from').disabled = true;
    $('planner-current-ascended').disabled = ascended !== null;
    $('planner-progress').disabled = true;
    $('planner-current-source').textContent = (source || 'HoYoLAB account') + ' · current level supplied by your linked account.' + (ascended === null && !$('planner-current-ascension-wrap').hidden ? ' Ascension status is not supplied; check the cap setting below.' : '');
    $('planner-current-source').hidden = false;
    $('planner-account-exp-note').hidden = kind === 'talent';
    if (changed) { markPlanDirty(); calculate(false); }
    return true;
  }
  window.WishkeepFeatures = Object.assign(window.WishkeepFeatures || {}, {
    currentInput: function () { return copy(readPlanInput()); },
    applyAccountCurrent: applyAccountCurrent,
    clearAccountCurrent: clearAccountCurrent
  });
  function calculate(scroll) {
    if (!planner() || typeof planner().calculate !== 'function') {
      lastPlan = null; $('plan-ask').disabled = true;
      $('planner-result').hidden = true; $('planner-error').hidden = false; text('planner-error', 'The enhancement data is not available in this build. Reopen the app or install the complete package.'); return;
    }
    var materialError = '';
    try {
      var result = planner().calculate(readPlanInput(true));
      renderResources(Array.isArray(result.resources) ? result.resources : []);
      materialError = resourceInputError();
      if (materialError) throw new Error(materialError);
      if (accountCurrentLock) {
        result.notes = Array.isArray(result.notes) ? result.notes.slice() : [];
        if (Number(result.exp) > 0) result.notes.push('Current level comes from HoYoLAB. EXP already filled in this level is not shared, so this budget starts at the level boundary.');
        if (accountCurrentLock.currentAscended === null && !$('planner-current-ascension-wrap').hidden) result.notes.push('HoYoLAB did not supply the current ascension state. The selected cap checkbox is a manual assumption.');
      }
      lastPlan = result; $('plan-ask').disabled = false;
      $('planner-error').hidden = true; $('planner-result').hidden = false;
      text('planner-range', 'LV. ' + result.fromLevel + ' → ' + result.toLevel);
      text('plan-exp', format(result.remainingExp)); text('plan-mora', format(result.remainingMora));
      text('plan-exp-total', format(result.exp) + ' EXP for this upgrade'); text('plan-mora-total', format(result.mora) + ' Mora total');
      clear($('plan-notes'));
      (Array.isArray(result.notes) ? result.notes : []).forEach(function (note) { $('plan-notes').appendChild(node('li', '', note)); });
      if (result.expItems && result.expItems.name && result.expItems.amount != null) $('plan-notes').insertBefore(node('li', '', format(result.expItems.amount) + ' ' + result.expItems.name + (result.expItems.equivalent ? ' equivalent. Smaller EXP items can be mixed in.' : '.')), $('plan-notes').firstChild);
      document.dispatchEvent(new CustomEvent('wishkeep:plan', { detail: { kind: result.kind, entityId: result.entityId, fromLevel: result.fromLevel, toLevel: result.toLevel, input: readPlanInput() } }));
      if (scroll) ui.scrollIntoView($('planner-result'), { block: 'start' });
    } catch (error) {
      lastPlan = null; $('plan-ask').disabled = true; $('planner-result').hidden = !materialError; $('planner-error').hidden = false;
      if (materialError) {
        text('planner-range', 'Check owned amounts'); text('plan-exp', '—'); text('plan-mora', '—');
        text('plan-exp-total', 'Correct the owned amount to calculate'); text('plan-mora-total', 'A valid inventory is needed'); clear($('plan-notes'));
        Object.keys(resourceNodes).forEach(function (key) { resourceNodes[key].needed.textContent = '—'; resourceNodes[key].row.classList.remove('complete'); });
      }
      text('planner-error', error && error.message || 'Check your selected levels and inventory.');
    }
  }
  function renderResources(resources) {
    var activeKeys = Object.create(null);
    resources.forEach(function (resource, index) {
      var key = String(resource.key); activeKeys[key] = true;
      var parts = resourceNodes[key];
      if (!parts) {
        var row = node('div', 'resource-row'); var name = node('div', 'resource-name'); var needed = node('div', 'resource-needed'); var total = node('span', 'resource-total');
        var label = node('label', 'resource-owned'); label.appendChild(document.createTextNode('Have'));
        var input = node('input'); input.type = 'number'; input.min = '0'; input.max = '999999'; input.step = '1'; input.inputMode = 'numeric'; input.value = String(materialsOwned[key] || 0);
        input.addEventListener('input', function () {
          var value = input.value === '' ? 0 : Number(input.value);
          var invalid = input.validity.badInput || !Number.isInteger(value) || value < 0 || value > 999999;
          input.setCustomValidity(invalid ? 'Enter a whole number from 0 to 999999.' : '');
          if (invalid) input.setAttribute('aria-invalid', 'true'); else input.removeAttribute('aria-invalid');
          if (!invalid) { materialsOwned[key] = value; if ($('owned-' + key)) $('owned-' + key).value = String(value); }
          calculate(false);
        });
        label.appendChild(input); row.appendChild(name); row.appendChild(needed); row.appendChild(total); row.appendChild(label);
        parts = { row: row, name: name, needed: needed, total: total, input: input, farm: null }; resourceNodes[key] = parts;
      }
      parts.name.textContent = resource.name; parts.needed.textContent = format(resource.remaining); parts.total.textContent = format(resource.needed) + ' required';
      parts.input.setAttribute('aria-label', 'Owned ' + resource.name);
      if (document.activeElement !== parts.input && parts.input.validity.valid) parts.input.value = String(Number(resource.owned) || 0);
      parts.row.classList.toggle('complete', Number(resource.remaining) === 0);
      var farmMaterial = farmCatalog().find(function (material) { return String(material.id) === key; });
      if (!farmMaterial && Array.isArray(resource.days) && resource.days.length) farmMaterial = { id: key, name: resource.name, days: resource.days };
      if (farmMaterial && !parts.farm) {
        parts.farm = node('button', 'resource-farm', 'Remind me to farm'); parts.farm.type = 'button';
        parts.farm.addEventListener('click', function () { addFarm(farmMaterial); }); parts.row.appendChild(parts.farm);
      }
      if (parts.farm) parts.farm.hidden = !farmMaterial;
      var position = $('plan-resources').children[index];
      if (position !== parts.row) $('plan-resources').insertBefore(parts.row, position || null);
    });
    Object.keys(resourceNodes).forEach(function (key) { if (!activeKeys[key]) { resourceNodes[key].row.remove(); delete resourceNodes[key]; } });
    var empty = $('plan-resources').querySelector('.resource-empty');
    if (!resources.length && !empty) $('plan-resources').appendChild(node('p', 'resource-empty', 'No additional ascension or talent materials for this range.'));
    if (resources.length && empty) empty.remove();
  }
  function renderPlannerSources() {
    var meta = planner() && planner().meta || {};
    clear($('planner-sources'));
    (Array.isArray(meta.sources) ? meta.sources : []).forEach(function (source) { var link = sourceLink(source); if (link) $('planner-sources').appendChild(link); });
    if (meta.version) text('planner-data-note', (meta.dataDate ? 'Catalog snapshot: ' + meta.dataDate + ' · calculator ' : 'Bundled data: ') + meta.version + '. Covers the listed characters and 3–5★ weapons, artifacts and talent upgrades. Results use the selected inputs; account sources and calculation exceptions are shown with the plan.');
  }

  function canSavePlans() { return native && typeof window.WishKeep.savePlannerState === 'function'; }
  function copy(value) { return JSON.parse(JSON.stringify(value)); }
  function markPlanDirty() {
    if (loadingPlan) return;
    planDirty = true; planRevision += 1; renderSavedPlans();
  }
  function setPlanError(message) { $('saved-plan-error').hidden = !message; text('saved-plan-error', message || ''); }
  function renderSavedPlans() {
    var demo = isDemo();
    var plans = demo ? [] : savedPlanner.plans;
    var signature = JSON.stringify(plans.map(function (plan) { return [plan.id, plan.name]; })) + ':' + demo;
    if (signature !== renderedSavedPlans) {
      renderedSavedPlans = signature; clear($('saved-plan-select'));
      var blank = node('option', '', 'New draft'); blank.value = ''; $('saved-plan-select').appendChild(blank);
      plans.forEach(function (plan) { var option = node('option', '', plan.name); option.value = plan.id; $('saved-plan-select').appendChild(option); });
    }
    var saved = plans.some(function (plan) { return plan.id === selectedPlanId; });
    $('saved-plan-select').value = saved ? selectedPlanId : '';
    var disabled = demo || !canSavePlans() || Boolean(pendingPlanSave);
    ['saved-plan-save', 'saved-plan-new', 'saved-plan-delete', 'saved-plan-select'].forEach(function (id) { $(id).disabled = disabled; });
    $('saved-plan-name').disabled = demo || !canSavePlans();
    $('saved-plan-new').hidden = !saved; $('saved-plan-delete').hidden = !saved;
    text('saved-plans-count', plans.length + ' / 20');
    var journalGoal = plans.find(function (plan) { return plan.id === (savedPlanner.activeId || selectedPlanId); }) || plans[0] || null;
    document.dispatchEvent(new CustomEvent('wishkeep:goals', { detail: { demo: demo, goal: journalGoal ? { name: journalGoal.name, input: copy(journalGoal.input) } : null } }));
    text('saved-plan-save', pendingPlanSave ? 'Saving…' : saved ? 'Save changes' : 'Save plan');
    text('saved-plan-status', demo ? 'Exit demo to save personal enhancement plans.' : !canSavePlans() ? 'Save personal plans in the Android app.' : pendingPlanSave ? 'Saving on this device…' : planDirty ? 'Unsaved changes · save to keep this version.' : saved ? 'Saved on this device · ready whenever you return.' : 'Save your levels, inventory, and material counts on this device.');
    renderCombinedGoals();
  }
  function renderCombinedGoals() {
    var plans = isDemo() ? [] : savedPlanner.plans;
    $('combined-goals-panel').hidden = plans.length < 2;
    var signature = JSON.stringify(plans);
    if (signature === renderedCombinedGoals) return;
    renderedCombinedGoals = signature; clear($('combined-goal-choices'));
    plans.forEach(function (plan) {
      if (combinedGoalSelection[plan.id] === undefined) combinedGoalSelection[plan.id] = true;
      var label = node('label', 'check-line'); var input = node('input'); input.type = 'checkbox'; input.checked = combinedGoalSelection[plan.id]; input.dataset.planId = plan.id;
      input.addEventListener('change', function () { combinedGoalSelection[plan.id] = this.checked; renderCombinedTotals(); });
      label.appendChild(input); label.appendChild(node('span', '', plan.name)); $('combined-goal-choices').appendChild(label);
    });
    renderCombinedTotals();
  }
  function renderCombinedTotals() {
    var plans = isDemo() ? [] : savedPlanner.plans.filter(function (plan) { return combinedGoalSelection[plan.id] !== false; });
    var resources = new Map(); var mora = 0; var errors = [];
    plans.forEach(function (plan) {
      try {
        var input = copy(plan.input); input.owned = { materials: {} };
        var result = planner().calculate(input); mora += Number(result.mora) || 0;
        (result.resources || []).forEach(function (resource) { var key = String(resource.key); var total = resources.get(key) || { name: resource.name, amount: 0 }; total.amount += Number(resource.needed) || 0; resources.set(key, total); });
      } catch (_) { errors.push(plan.name); }
    });
    text('combined-goals-count', plans.length + (plans.length === 1 ? ' saved goal selected' : ' saved goals selected'));
    text('combined-goals-mora', format(mora)); clear($('combined-goals-materials'));
    Array.from(resources.values()).sort(function (a, b) { return String(a.name).localeCompare(String(b.name)); }).forEach(function (resource) { var row = node('div', 'combined-resource'); row.appendChild(node('span', '', resource.name)); row.appendChild(node('strong', '', format(resource.amount))); $('combined-goals-materials').appendChild(row); });
    if (!plans.length) $('combined-goals-materials').appendChild(node('p', 'feature-note', 'Select a saved goal to see its material requirements.'));
    $('combined-goals-error').hidden = !errors.length;
    text('combined-goals-error', errors.length ? 'These plans could not be included: ' + errors.join(', ') + '. Load each one and check its levels before using the total.' : '');
  }
  function capturePlanInput() {
    var input = readPlanInput();
    var own = Object.create(null);
    (lastPlan && lastPlan.resources || []).forEach(function (resource) { if (Object.prototype.hasOwnProperty.call(input.owned.materials, resource.key)) own[resource.key] = input.owned.materials[resource.key]; });
    input.owned.materials = own;
    return input;
  }
  function restorePlanInput(input, preserveDraft) {
    if (!input || !Object.prototype.hasOwnProperty.call(kindDefaults, input.kind)) throw new Error('This saved plan has an unsupported enhancement category.');
    loadingPlan = true;
    try {
      clear($('plan-resources')); resourceNodes = Object.create(null);
      $('planner-progress').setCustomValidity(''); $('planner-progress').removeAttribute('aria-invalid');
      materialsOwned = Object.create(null);
      Object.keys(input.owned && input.owned.materials || {}).forEach(function (key) { materialsOwned[key] = Number(input.owned.materials[key]) || 0; });
      ['mora', 'heroWit', 'adventurerExp', 'wandererAdvice', 'mysticOre', 'fineOre', 'ore', 'artifactExp'].forEach(function (key) { $('owned-' + key).value = String(Number(input.owned && input.owned[key]) || 0); $('owned-' + key).setCustomValidity(''); $('owned-' + key).removeAttribute('aria-invalid'); });
      chooseKind(input.kind);
      $('planner-entity').value = String(input.entityId || '');
      if (input.entityId && !$('planner-entity').value) throw new Error('This plan’s character or weapon is unavailable in the bundled catalog. Choose a supported entry before saving it again.');
      selectedEntities[kind] = $('planner-entity').value;
      $('planner-rarity').value = String(input.rarity || 5); updateEntityRarity(); setLevels(true);
      if (availableLevels().indexOf(Number(input.fromLevel)) < 0 || availableLevels().indexOf(Number(input.toLevel)) < 0) throw new Error('This plan has a level outside the supported range. Choose valid current and target levels.');
      $('planner-from').value = String(input.fromLevel); $('planner-to').value = String(input.toLevel); updateCapChoices();
      $('planner-progress').value = String(Number(input.currentExp) || 0);
      $('planner-current-ascended').checked = Boolean(input.currentAscended) && !$('planner-current-ascension-wrap').hidden;
      $('planner-target-ascended').checked = Boolean(input.targetAscended) && !$('planner-target-ascension-wrap').hidden;
      $('planner-talent-count').value = String(input.talentCount || 1);
      calculate(false);
      if (!lastPlan && !preserveDraft) throw new Error($('planner-error').textContent || 'This saved plan could not be calculated.');
    } finally { loadingPlan = false; }
  }
  function newPlanDraft() {
    selectedPlanId = ''; $('saved-plan-name').value = '';
    restorePlanInput({ kind: 'character', entityId: '', rarity: 5, fromLevel: 1, toLevel: 90, currentExp: 0, currentAscended: false, targetAscended: false, talentCount: 1, owned: {} });
    planDirty = false; setPlanError(''); renderSavedPlans();
  }
  function writePlannerState(next, action) {
    if (isDemo() || !canSavePlans() || pendingPlanSave) return false;
    pendingPlanSave = Object.assign({ revision: planRevision }, action);
    setPlanError(''); renderSavedPlans();
    try { window.WishKeep.savePlannerState(JSON.stringify(next)); return true; }
    catch (_) { pendingPlanSave = null; setPlanError('Could not save this plan. Please try again.'); renderSavedPlans(); return false; }
  }
  function saveCurrentPlan(asNew) {
    if (isDemo() || pendingPlanSave) return;
    try {
      calculate(false);
      if (!lastPlan) throw new Error('Finish a valid enhancement plan before saving it.');
      var name = $('saved-plan-name').value.trim() || String(lastPlan.title || 'Enhancement') + ' · ' + lastPlan.fromLevel + ' → ' + lastPlan.toLevel;
      if (name.length > 60) throw new Error('Use a plan name with no more than 60 characters.');
      var existing = !asNew && savedPlanner.plans.find(function (plan) { return plan.id === selectedPlanId; });
      if (!existing && savedPlanner.plans.length >= 20) throw new Error('You have 20 saved plans. Delete one or update an existing plan to make room.');
      var id = existing ? existing.id : 'plan-' + Date.now().toString(36) + '-' + Math.random().toString(36).slice(2, 10);
      var entry = { id: id, name: name, updatedAt: Date.now(), input: capturePlanInput() };
      var plans = savedPlanner.plans.filter(function (plan) { return plan.id !== id; }); plans.push(entry);
      writePlannerState({ version: 1, activeId: id, plans: plans }, { type: 'save', id: id, name: name });
    } catch (error) { setPlanError(error.message || 'Could not save this enhancement plan.'); }
  }
  function loadSavedPlan(id, persist) {
    if (isDemo()) return;
    var entry = savedPlanner.plans.find(function (plan) { return plan.id === id; });
    if (!entry) { newPlanDraft(); return; }
    try {
      restorePlanInput(copy(entry.input)); selectedPlanId = entry.id; $('saved-plan-name').value = entry.name;
      planDirty = false; planRevision += 1; setPlanError(''); renderSavedPlans();
      if (persist && savedPlanner.activeId !== id) writePlannerState({ version: 1, activeId: id, plans: copy(savedPlanner.plans) }, { type: 'select', id: id });
    } catch (error) { setPlanError(error.message); planDirty = true; renderSavedPlans(); }
  }
  function handlePlannerDemo() {
    var demo = Boolean(isDemo());
    if (demo !== plannerDemo) {
      if (demo) {
        try { realPlanDraft = { input: readPlanInput(true, true), selectedId: selectedPlanId, name: $('saved-plan-name').value, dirty: planDirty, revision: planRevision, invalidInputs: Array.from($('planner-form').querySelectorAll('input')).filter(function (input) { return input.validity.badInput || input.validity.customError; }).map(function (input) { return { id: input.id, value: input.value }; }), invalidMaterials: Object.keys(resourceNodes).filter(function (key) { return !resourceNodes[key].input.validity.valid; }).map(function (key) { return { key: key, value: resourceNodes[key].input.value }; }) }; } catch (_) { realPlanDraft = null; }
        newPlanDraft();
      } else if (realPlanDraft) {
        try {
          restorePlanInput(realPlanDraft.input, true); selectedPlanId = realPlanDraft.selectedId; $('saved-plan-name').value = realPlanDraft.name; planDirty = realPlanDraft.dirty;
          (realPlanDraft.invalidInputs || []).forEach(function (draft) { var input = $(draft.id); if (input) { input.value = draft.value; input.setCustomValidity('Enter a complete, whole, non-negative number.'); input.setAttribute('aria-invalid', 'true'); } });
          (realPlanDraft.invalidMaterials || []).forEach(function (draft) { var parts = resourceNodes[draft.key]; if (parts) { parts.input.value = draft.value; parts.input.setCustomValidity('Enter a whole number from 0 to 999999.'); parts.input.setAttribute('aria-invalid', 'true'); } });
          if (realPlanDraft.invalidMaterials.length || realPlanDraft.invalidInputs.length) calculate(false);
        }
        catch (error) { setPlanError(error.message); }
        realPlanDraft = null;
      } else if (savedPlanner.plans.length) loadSavedPlan(savedPlanner.activeId || savedPlanner.plans[0].id, false);
      else newPlanDraft();
      plannerDemo = demo;
    }
    renderSavedPlans();
  }
  window.onNativePlannerState = function (input) {
    try {
      var value = typeof input === 'string' ? JSON.parse(input) : input;
      if (!value || !Array.isArray(value.plans)) return;
      savedPlanner = { version: 1, activeId: String(value.activeId || ''), plans: value.plans.filter(function (plan) { return plan && typeof plan.id === 'string' && typeof plan.name === 'string' && plan.input; }).slice(0, 20), error: String(value.error || '') };
      var pending = pendingPlanSave; pendingPlanSave = null;
      if (!isDemo()) {
        setPlanError(savedPlanner.error);
        if (!savedPlanner.error && pending) {
          if (pending.type === 'save') { selectedPlanId = pending.id; if (pending.revision === planRevision) { $('saved-plan-name').value = pending.name; planDirty = false; } toast('Enhancement plan saved on this device.'); }
          if (pending.type === 'delete') { selectedPlanId = ''; planDirty = true; toast('Saved plan deleted. Your current inputs remain a draft.'); }
        }
        if (!plannerStateLoaded && savedPlanner.plans.length) loadSavedPlan(savedPlanner.activeId || savedPlanner.plans[0].id, false);
      } else if (!savedPlanner.error && pending && realPlanDraft) {
        if (pending.type === 'save') {
          realPlanDraft.selectedId = pending.id;
          if (pending.revision === realPlanDraft.revision) { realPlanDraft.name = pending.name; realPlanDraft.dirty = false; }
        }
        if (pending.type === 'delete') { realPlanDraft.selectedId = ''; realPlanDraft.dirty = true; }
      }
      plannerStateLoaded = true; renderSavedPlans();
    } catch (_) { setPlanError('Could not read your saved enhancement plans.'); }
  };
  $('planner-save-form').addEventListener('submit', function (event) { event.preventDefault(); saveCurrentPlan(false); });
  $('saved-plan-new').addEventListener('click', function () { saveCurrentPlan(true); });
  $('saved-plan-name').addEventListener('input', markPlanDirty);
  $('saved-plan-select').addEventListener('change', function () {
    var id = this.value;
    var load = function () { if (id) loadSavedPlan(id, true); else newPlanDraft(); };
    if (planDirty) { this.value = selectedPlanId; ui.confirm('Load another enhancement plan?', 'Your current draft has unsaved changes. Save them first if you want to keep this version.', 'Load plan', load, false); }
    else load();
  });
  $('saved-plan-delete').addEventListener('click', function () {
    var entry = savedPlanner.plans.find(function (plan) { return plan.id === selectedPlanId; });
    if (!entry || isDemo()) return;
    ui.confirm('Delete this saved plan?', '“' + entry.name + '” will be removed from this device. The current inputs will remain as a draft.', 'Delete plan', function () { writePlannerState({ version: 1, activeId: '', plans: savedPlanner.plans.filter(function (plan) { return plan.id !== entry.id; }) }, { type: 'delete', id: entry.id }); }, true);
  });
  $('planner-form').addEventListener('input', markPlanDirty);
  $('planner-form').addEventListener('change', markPlanDirty);
  $('plan-resources').addEventListener('input', markPlanDirty);
  document.querySelector('.kind-tabs').addEventListener('click', markPlanDirty);

  function invokeAi(method, args) {
    if (isDemo()) { toast('Exit demo before using your AI connection.'); return false; }
    if (!native || typeof window.WishKeep[method] !== 'function') { toast('Open the Android app to connect and use an AI service.'); return false; }
    try { window.WishKeep[method].apply(window.WishKeep, args || []); return true; }
    catch (_) { toast('Could not start that AI action. Please try again.'); return false; }
  }
  function settingsVisible(show) {
    if (show && isDemo()) return;
    $('ai-settings').hidden = !show;
    $('ai-settings-toggle').setAttribute('aria-expanded', String(show));
    if (show) { ui.scrollIntoView($('ai-settings'), { block: 'start' }); }
  }
  function renderAi() {
    var demo = isDemo(); var busy = !demo && (Boolean(ai.busy) || sendingQuestion);
    $('ai-demo-notice').hidden = !demo;
    $('ai-settings-toggle').disabled = demo;
    $('ai-messages').hidden = demo;
    $('ai-chat-form').hidden = demo;
    if (demo) settingsVisible(false);
    var status = demo ? 'disconnected' : busy ? 'busy' : ai.error ? 'error' : ai.configured ? 'ready' : 'disconnected';
    $('ai-status').className = 'status-pill ' + status;
    clear($('ai-status')); $('ai-status').appendChild(node('i'));
    $('ai-status').appendChild(document.createTextNode(demo ? 'Personal AI data hidden' : busy ? 'Answer in progress' : ai.configured ? 'AI service configured' : 'AI not connected'));
    $('ai-setup-invite').hidden = demo || Boolean(ai.configured);
    $('ai-disconnect').hidden = demo || !ai.configured;
    $('ai-thinking').hidden = !busy;
    $('ai-error').hidden = demo || !ai.error; text('ai-error', ai.error || '');
    $('ai-save-settings').disabled = demo || busy;
    $('ai-endpoint').disabled = demo || busy; $('ai-access-token').disabled = demo || busy;
    $('ai-question').disabled = demo || busy;
    $('ai-share-wishes').disabled = demo || busy;
    $('ai-send').disabled = demo || busy || !ai.configured || !$('ai-question').value.trim();
    $('ai-clear-chat').hidden = demo || !ai.messages.length;
    $('ai-clear-chat').disabled = demo;
    $('ai-disconnect').disabled = demo;
    text('ai-token-hint', ai.hasAccessToken ? 'A token is stored securely. Leave this field blank to keep it for the same service URL.' : 'Use your relay’s app token here. Do not enter a game password or a provider API key.');
    if (!settingsDirty && document.activeElement !== $('ai-endpoint')) $('ai-endpoint').value = ai.endpoint || '';
    $('ai-access-token').placeholder = ai.hasAccessToken ? 'Stored securely · leave blank to keep' : 'Private access token for your service';
    var signature = JSON.stringify(ai.messages);
    if (signature !== renderedMessages) { renderedMessages = signature; renderMessages(); }
    $('ai-starters').hidden = demo || ai.messages.length > 0;
    $('ai-plan-attachment').hidden = !attachedPlan;
    if (attachedPlan) text('ai-plan-label', String(attachedPlan.title || 'Enhancement plan') + ' · ' + attachedPlan.fromLevel + ' → ' + attachedPlan.toLevel);
    text('ai-question-count', $('ai-question').value.length.toLocaleString('en-US') + ' / 4,000');
  }
  function renderMessages() {
    clear($('ai-messages'));
    ai.messages.forEach(function (message) {
      if (!message || ['user', 'assistant'].indexOf(message.role) < 0) return;
      var article = node('article', 'ai-message ' + message.role);
      article.appendChild(node('div', 'ai-message-role', message.role === 'user' ? 'YOU' : 'WISHKEEP ASSISTANT'));
      var messageText = node('div', 'ai-message-text');
      appendCitedText(messageText, String(message.text || ''), Array.isArray(message.sources) ? message.sources : []);
      article.appendChild(messageText);
      var sources = node('div', 'source-links');
      (Array.isArray(message.sources) ? message.sources : []).slice(0, 12).forEach(function (source) { var link = sourceLink(source); if (link) sources.appendChild(link); });
      if (sources.childNodes.length) article.appendChild(sources);
      $('ai-messages').appendChild(article);
    });
  }
  function appendCitedText(container, value, sources) {
    var cursor = 0;
    var citations = sources.slice(0, 12).map(function (source, index) { return { source: source, index: index }; }).filter(function (entry) {
      var source = entry.source;
      return source && sourceUrl(source.url) && Number.isInteger(source.start) && Number.isInteger(source.end) && source.start >= 0 && source.end > source.start && source.end <= value.length;
    }).sort(function (a, b) { return a.source.start - b.source.start || a.source.end - b.source.end; });
    citations.forEach(function (entry) {
      var source = entry.source;
      if (source.start < cursor) return;
      container.appendChild(document.createTextNode(value.slice(cursor, source.start)));
      var link = sourceLink(source);
      var citedText = value.slice(source.start, source.end);
      link.className = 'citation-link';
      link.textContent = /^\uE200.*\uE201$/.test(citedText) ? '[' + (entry.index + 1) + ']' : citedText;
      link.setAttribute('aria-label', String(source.title || 'Source ' + (entry.index + 1)));
      container.appendChild(link);
      cursor = source.end;
    });
    container.appendChild(document.createTextNode(value.slice(cursor)));
  }
  function contextForMessage() {
    var context = {};
    if ($('ai-share-wishes').checked && ui && !isDemo()) {
      var snapshot = ui.snapshot() || {};
      context.wishSummary = {
        total: Number(snapshot.total) || 0, fiveStars: Number(snapshot.fiveStars) || 0, fourStars: Number(snapshot.fourStars) || 0,
        historyMayHaveGaps: Boolean(snapshot.historyMayHaveGaps),
        banners: (Array.isArray(snapshot.banners) ? snapshot.banners : []).map(function (banner) { return { key: String(banner.key), title: String(banner.title || ''), total: Number(banner.total) || 0, pity5: Number(banner.pity5) || 0, pity4: Number(banner.pity4) || 0, known5: Boolean(banner.known5), known4: Boolean(banner.known4), cap5: Number(banner.cap5) || 0 }; })
      };
    }
    if (attachedPlan) context.enhancementPlan = attachedPlan;
    return context;
  }
  function planContext(result) {
    return { kind: String(result.kind), title: String(result.title || ''), fromLevel: Number(result.fromLevel), toLevel: Number(result.toLevel), exp: Number(result.exp) || 0, mora: Number(result.mora) || 0, remainingExp: Number(result.remainingExp) || 0, remainingMora: Number(result.remainingMora) || 0, resources: (result.resources || []).map(function (r) { return { name: String(r.name), needed: Number(r.needed) || 0, owned: Number(r.owned) || 0, remaining: Number(r.remaining) || 0 }; }), notes: (result.notes || []).map(String), summary: String(result.summary || '') };
  }

  document.querySelectorAll('.kind-tab').forEach(function (button) { button.addEventListener('click', function () { chooseKind(button.dataset.kind); }); });
  $('planner-form').addEventListener('submit', function (event) { event.preventDefault(); calculate(true); });
  $('planner-entity').addEventListener('change', function () { clearAccountCurrent(); selectedEntities[kind] = this.value; updateEntityRarity(); setLevels(false); calculate(false); });
  $('planner-rarity').addEventListener('change', function () { setLevels(false); calculate(false); });
  ['planner-from', 'planner-to'].forEach(function (id) { $(id).addEventListener('change', function () { updateCapChoices(); calculate(false); }); });
  ['planner-current-ascended', 'planner-target-ascended', 'planner-talent-count'].forEach(function (id) { $(id).addEventListener('change', function () { calculate(false); }); });
  ['planner-progress', 'owned-mora', 'owned-heroWit', 'owned-adventurerExp', 'owned-wandererAdvice', 'owned-mysticOre', 'owned-fineOre', 'owned-ore', 'owned-artifactExp'].forEach(function (id) { $(id).addEventListener('input', function () { $(id).setCustomValidity(''); $(id).removeAttribute('aria-invalid'); calculate(false); }); });
  $('plan-ask').addEventListener('click', function () {
    if (!lastPlan) return;
    if (isDemo()) { toast('Exit demo to attach this plan to an AI conversation.'); return; }
    ui.confirm('Send this plan with your question?', 'The selected upgrade, required materials, and the inventory amounts you entered will be included with your next AI question. Your wish history and connection link are not attached.', 'Attach plan', function () {
      attachedPlan = planContext(lastPlan);
      $('ai-question').value = 'Help me turn this enhancement plan into a sensible farming schedule. What should I prioritize?';
      renderAi(); ui.go('assistant');
    });
  });
  $('ai-remove-plan').addEventListener('click', function () { attachedPlan = null; renderAi(); });
  $('ai-settings-toggle').addEventListener('click', function () { settingsVisible($('ai-settings').hidden); });
  $('ai-open-setup').addEventListener('click', function () { settingsVisible(true); });
  ['ai-endpoint', 'ai-access-token'].forEach(function (id) { $(id).addEventListener('input', function () { settingsDirty = true; }); });
  $('ai-settings').addEventListener('submit', function (event) {
    event.preventDefault();
    var endpoint = $('ai-endpoint').value.trim(); var token = $('ai-access-token').value.trim();
    if (!sourceUrl(endpoint)) { toast('Enter a complete HTTPS AI service URL.'); return; }
    if (!token && !(ai.hasAccessToken && endpoint === ai.endpoint)) { toast('Enter the app access token for this service.'); return; }
    if (/^sk-/.test(token)) { toast('Use your relay’s app access token, not an OpenAI provider key.'); return; }
    savingSettings = invokeAi('saveAiSettings', [endpoint, token]);
  });
  $('ai-question').addEventListener('input', renderAi);
  $('ai-chat-form').addEventListener('submit', function (event) {
    event.preventDefault();
    var question = $('ai-question').value.trim();
    if (!question || question.length > 4000 || ai.busy || sendingQuestion) return;
    if (!ai.configured) { settingsVisible(true); toast('Connect an AI service before sending a question.'); return; }
    if (/[?&]authkey=|\bsk-[A-Za-z0-9_-]{16,}/i.test(question)) { toast('Remove any private history link or API key before asking your question.'); return; }
    pendingQuestion = question;
    pendingPlanContext = attachedPlan;
    sendingQuestion = true;
    if (invokeAi('sendAiMessage', [question, JSON.stringify(contextForMessage())])) { $('ai-question').value = ''; attachedPlan = null; renderAi(); }
    else { sendingQuestion = false; renderAi(); }
  });
  document.querySelectorAll('[data-question]').forEach(function (button) { button.addEventListener('click', function () { $('ai-question').value = button.dataset.question; renderAi(); ui.scrollIntoView($('ai-chat-form'), { block: 'center' }); if (!isDemo()) $('ai-question').focus(); }); });
  $('ai-clear-chat').addEventListener('click', function () { ui.confirm('Clear this conversation?', 'This removes the saved conversation from this device and discards a pending reply. Your wishes and enhancement inputs stay here.', 'Clear chat', function () { pendingQuestion = ''; pendingPlanContext = null; invokeAi('clearAiChat'); }, true); });
  $('ai-disconnect').addEventListener('click', function () { ui.confirm('Disconnect the AI service?', 'The app will forget its AI connection and private access token. Your wish history is unaffected.', 'Disconnect AI', function () { pendingQuestion = ''; pendingPlanContext = null; invokeAi('disconnectAi'); }, false); });
  window.onNativeAiState = function (input) {
    try {
      var value = typeof input === 'string' ? JSON.parse(input) : input;
      if (!value || typeof value !== 'object') return;
      sendingQuestion = false;
      ai = { configured: Boolean(value.configured), endpoint: String(value.endpoint || ''), hasAccessToken: Boolean(value.hasAccessToken), busy: Boolean(value.busy), messages: Array.isArray(value.messages) ? value.messages : [], error: String(value.error || '') };
      if (savingSettings && !ai.busy) {
        savingSettings = false;
        if (ai.configured && !ai.error) { settingsDirty = false; $('ai-access-token').value = ''; settingsVisible(false); toast('AI connection saved. Send a question when you’re ready.'); }
      }
      if (!ai.busy && ai.error && pendingQuestion && !$('ai-question').value) { $('ai-question').value = pendingQuestion; if (pendingPlanContext) attachedPlan = pendingPlanContext; }
      if (!ai.busy && !ai.error) { pendingQuestion = ''; pendingPlanContext = null; }
      renderAi();
    } catch (_) { toast('Could not display the AI conversation.'); }
  };
  document.addEventListener('wishkeep:state', function () { renderAi(); renderReminders(); handlePlannerDemo(); });
  document.addEventListener('wishkeep:navigate', function (event) { if (event.detail.page === 'assistant') renderAi(); if (event.detail.page === 'reminders') renderReminders(); });
  function farmCatalog() {
    var entries = planner() && planner().meta && planner().meta.farmMaterials;
    return Array.isArray(entries) ? entries.filter(function (entry) { return entry && entry.id != null && Array.isArray(entry.days) && entry.days.length; }) : [];
  }
  function daysText(days) { return (days || []).map(function (day) { return shortDays[Number(day) - 1]; }).filter(Boolean).join(' · '); }
  function rebuildFarmPicker() {
    var previous = $('farm-material').value;
    var query = $('farm-search').value.trim().toLowerCase();
    clear($('farm-material'));
    var entries = farmCatalog().filter(function (entry) { return String(entry.name).toLowerCase().indexOf(query) >= 0; }).sort(function (a, b) { return String(a.name).localeCompare(String(b.name)); });
    var placeholder = node('option', '', entries.length ? 'Select a material' : 'No matching domain materials'); placeholder.value = ''; $('farm-material').appendChild(placeholder);
    entries.forEach(function (entry) { var option = node('option', '', entry.name); option.value = String(entry.id); $('farm-material').appendChild(option); });
    if (entries.some(function (entry) { return String(entry.id) === previous; })) $('farm-material').value = previous;
    updateFarmPicker();
  }
  function updateFarmPicker() {
    var selected = farmCatalog().find(function (entry) { return String(entry.id) === $('farm-material').value; });
    text('farm-selected-days', selected ? 'Available ' + daysText(selected.days) : 'Choose a material to see its farming days.');
    $('farm-add').disabled = isDemo() || !selected;
  }
  function invokeReminder(action) {
    if (isDemo()) { toast('Exit demo to save reminders on this device.'); return false; }
    if (!native || typeof window.WishKeep.updateReminders !== 'function') { toast('Open Wishkeep on Android to save a reminder.'); return false; }
    try { window.WishKeep.updateReminders(JSON.stringify(action)); return true; }
    catch (_) { toast('Could not update the reminder. Please try again.'); return false; }
  }
  function addFarm(material) {
    if (!material) return;
    pendingFarm = String(material.id);
    var accepted = invokeReminder({ action: 'farm', material: { id: String(material.id), name: String(material.name), days: material.days.map(Number) }, enabled: true });
    if (!accepted) pendingFarm = null;
    else { ui.go('reminders'); }
  }
  function localTime(timestamp) {
    var date = new Date(Number(timestamp));
    if (!Number(timestamp) || !Number.isFinite(date.getTime())) return 'Not set';
    return date.toLocaleString([], { weekday: 'short', hour: 'numeric', minute: '2-digit' });
  }
  function renderResinEstimate() {
    if (isDemo()) {
      text('resin-estimated', '—'); text('resin-capacity', '/ 200');
      text('resin-recorded', 'Hidden in demo'); text('resin-source-badge', 'DEMO · NO ACCOUNT DATA');
      text('resin-estimate-label', 'ACCOUNT READING HIDDEN');
      text('resin-threshold-time', 'Not tested'); text('resin-full-time', 'Not tested');
      $('resin-progress').style.width = '0%'; return;
    }
    var resin = reminder.resin || {};
    var recorded = Number(resin.recordedAt) || 0;
    var capacity = Number(resin.capacity) || 200;
    var minutes = Number(resin.minutesPerResin) || 8;
    var accountSource = resin.source === 'hoyolab' || resin.source === 'hoyolab_disconnected';
    var disconnected = resin.source === 'hoyolab_disconnected';
    var estimated = recorded ? Math.min(capacity, Math.max(0, Number(resin.current) || 0) + Math.floor(Math.max(0, Date.now() - recorded) / (minutes * 60000))) : null;
    if (accountSource && recorded) {
      var current = resin.current;
      if (!Number.isSafeInteger(current) || current < 0) estimated = null;
      else if (current >= capacity || Date.now() < recorded) estimated = current;
      else if (Number(resin.fullAt) > 0) estimated = Math.max(current, Math.min(capacity, capacity - Math.ceil(Math.max(0, Number(resin.fullAt) - Date.now()) / (minutes * 60000))));
      else estimated = Number.isInteger(resin.estimated) && resin.estimated >= current && resin.estimated <= capacity ? resin.estimated : current;
    }
    text('resin-estimated', estimated === null ? '—' : estimated);
    text('resin-capacity', '/ ' + capacity);
    $('resin-progress').style.width = (estimated === null ? 0 : Math.min(100, Math.max(0, estimated / capacity * 100))) + '%';
    text('resin-recorded', recorded ? (disconnected ? 'Cached reading ' : accountSource ? 'HoYoLAB reading ' : 'Reading saved ') + localTime(recorded) : 'No reading saved');
    text('resin-source-badge', disconnected ? 'CACHED ACCOUNT' : accountSource ? ['stale', 'expired', 'error'].indexOf(String(resin.sourceStatus || '')) >= 0 ? 'ACCOUNT · REFRESH NEEDED' : 'ACCOUNT ESTIMATE' : 'MANUAL ESTIMATE');
    text('resin-estimate-label', disconnected ? 'LAST ACCOUNT ESTIMATE' : accountSource ? 'HOYOLAB · ESTIMATED NOW' : 'ESTIMATED NOW');
    text('resin-threshold-time', !recorded ? 'Not set' : estimated !== null && estimated >= Number(resin.threshold) ? 'Threshold reached' : localTime(resin.thresholdAt));
    text('resin-full-time', !recorded ? 'Not set' : estimated !== null && estimated >= capacity ? (estimated > capacity ? 'Above natural capacity' : 'Full now') : localTime(resin.fullAt));
  }
  function renderReminders() {
    var demo = isDemo();
    $('reminder-demo-notice').hidden = !demo;
    $('resin-form').hidden = demo;
    document.querySelector('#page-reminders .server-panel').hidden = demo;
    $('reminder-permission').hidden = demo || Boolean(reminder.notificationPermission);
    $('reminder-error').hidden = demo || !reminder.error; text('reminder-error', demo ? '' : reminder.error || '');
    if (document.activeElement !== $('reminder-server')) $('reminder-server').value = reminder.server || 'asia';
    $('reminder-server').disabled = demo || reminder.serverSource === 'hoyolab';
    text('reminder-server-note', reminder.serverSource === 'hoyolab' ? 'Server supplied by your linked Genshin account. Domain availability follows its 04:00 reset; times below use your phone’s local time.' : 'Domain availability follows the selected server’s 04:00 reset. Times below are shown in your phone’s local time.');
    text('reminder-server-day', (dayNames[Number(reminder.serverDay) - 1] || 'Game day') + ' on this server');
    text('reminder-next-reset', reminder.serverResetAt ? 'Next reset ' + localTime(reminder.serverResetAt) : '');
    ['resin-current', 'resin-threshold', 'resin-enabled', 'resin-save', 'farming-enabled', 'reminder-allow'].forEach(function (id) { $(id).disabled = demo; });
    var syncedResin = reminder.resin.source === 'hoyolab', cachedResin = reminder.resin.source === 'hoyolab_disconnected';
    $('resin-current').disabled = demo || syncedResin;
    $('resin-current').max = String(syncedResin ? Math.max(200, Number(reminder.resin.current) || 0) : 200);
    if (syncedResin || !resinDirty) $('resin-current').value = Number.isSafeInteger(reminder.resin.current) && reminder.resin.current >= 0 ? String(reminder.resin.current) : '';
    if (!resinDirty) { $('resin-threshold').value = String(reminder.resin.threshold || 180); $('resin-enabled').checked = Boolean(reminder.resin.enabled); }
    text('resin-current-label', syncedResin ? 'Latest HoYoLAB reading' : cachedResin ? 'Replace cached reading manually' : 'Resin shown in game now');
    text('resin-save', syncedResin ? 'Save alert settings' : cachedResin ? 'Save manual reading' : 'Save current resin');
    text('resin-source-note', syncedResin ? 'HoYoLAB reading · estimate between refreshes. Saving changes only your alert threshold and notification choice; it does not overwrite the account reading. Refresh your account after spending or refilling resin.' : cachedResin ? 'Account disconnected. The displayed estimate uses the last HoYoLAB reading and cannot detect spending. Reconnect your account, or save a new manual reading from 0 to 200.' : 'One resin regenerates every 8 minutes, up to 200. Update this reading after spending resin or refilling it. This estimate is not read from the game.');
    $('farming-enabled').checked = !demo && Boolean(reminder.farmingEnabled);
    renderResinEstimate(); updateFarmPicker();
    clear($('farming-materials'));
    if (demo) { $('farming-materials').appendChild(node('p', 'farm-empty', 'Your account readings and saved farming reminders are hidden in demo.')); return; }
    if (!reminder.materials.length) $('farming-materials').appendChild(node('p', 'farm-empty', 'No farming reminders yet. Pick a domain material above, or add one from an enhancement plan.'));
    reminder.materials.forEach(function (material) {
      var row = node('article', 'farm-row');
      row.appendChild(node('h3', '', material.name));
      var remove = node('button', 'farm-remove'); remove.setAttribute('aria-label', 'Remove ' + material.name + ' reminder'); remove.disabled = demo;
      var svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg'); svg.setAttribute('class', 'icon'); var use = document.createElementNS('http://www.w3.org/2000/svg', 'use'); use.setAttribute('href', '#i-close'); svg.appendChild(use); remove.appendChild(svg);
      remove.addEventListener('click', function () { invokeReminder({ action: 'removeFarm', id: String(material.id) }); }); row.appendChild(remove);
      var days = node('div', 'farm-days');
      (material.days || []).forEach(function (day) { var index = Number(day) - 1; if (shortDays[index]) days.appendChild(node('span', 'farm-day' + (Number(day) === Number(reminder.serverDay) ? ' today' : ''), shortDays[index])); }); row.appendChild(days);
      row.appendChild(node('p', 'farm-next', !reminder.farmingEnabled ? 'Farming notifications paused' : material.availableToday ? 'Available today · next reminder ' + localTime(material.nextAt) : 'Next reminder ' + localTime(material.nextAt)));
      $('farming-materials').appendChild(row);
    });
  }
  window.onNativeReminderState = function (input) {
    try {
      var value = typeof input === 'string' ? JSON.parse(input) : input;
      if (!value || typeof value !== 'object') return;
      reminder = Object.assign({}, reminder, value, { materials: Array.isArray(value.materials) ? value.materials : [], resin: Object.assign({}, reminder.resin, value.resin || {}) });
      if (resinSaving) { resinSaving = false; if (!reminder.error) { resinDirty = false; toast(reminder.resin.source === 'hoyolab' ? 'Resin alert settings saved. Your account reading is unchanged.' : 'Resin reading saved. The timer now uses this amount.'); } }
      if (pendingFarm) {
        var added = reminder.materials.some(function (material) { return String(material.id) === pendingFarm && material.enabled !== false; });
        if (added) { pendingFarm = null; toast('Farming reminder added.'); if (!reminder.farmingEnabled) invokeReminder({ action: 'farmingEnabled', enabled: true }); }
        else if (reminder.error) pendingFarm = null;
      }
      renderReminders();
      document.dispatchEvent(new CustomEvent('wishkeep:reminder-state', { detail: isDemo() ? { demo: true, server: '', materials: [], resin: {} } : reminder }));
    } catch (_) { toast('Could not display reminder settings.'); }
  };
  $('header-reminders').addEventListener('click', function () { ui.go('reminders'); });
  $('planner-open-reminders').addEventListener('click', function () { ui.go('reminders'); });
  $('reminder-server').addEventListener('change', function () { invokeReminder({ action: 'server', server: this.value }); });
  ['resin-current', 'resin-threshold'].forEach(function (id) { $(id).addEventListener('input', function () { resinDirty = true; }); });
  $('resin-enabled').addEventListener('change', function () { resinDirty = true; });
  $('resin-form').addEventListener('submit', function (event) {
    event.preventDefault();
    try {
      var threshold = numberInput('resin-threshold');
      if (threshold < 1 || threshold > 200) throw new Error('The reminder threshold must be 1–200.');
      var action;
      if (reminder.resin.source === 'hoyolab') action = { action: 'resinPreferences', threshold: threshold, enabled: $('resin-enabled').checked };
      else {
        var current = numberInput('resin-current');
        if (current > 200) throw new Error('A manual current resin reading must be 0–200.');
        action = { action: 'resin', current: current, threshold: threshold, enabled: $('resin-enabled').checked };
      }
      resinSaving = true;
      if (!invokeReminder(action)) resinSaving = false;
    } catch (error) { toast(error.message); }
  });
  $('farming-enabled').addEventListener('change', function () { if (!invokeReminder({ action: 'farmingEnabled', enabled: this.checked })) this.checked = Boolean(reminder.farmingEnabled); });
  $('farm-search').addEventListener('input', rebuildFarmPicker);
  $('farm-material').addEventListener('change', updateFarmPicker);
  $('farming-add-form').addEventListener('submit', function (event) { event.preventDefault(); addFarm(farmCatalog().find(function (entry) { return String(entry.id) === $('farm-material').value; })); });
  $('reminder-allow').addEventListener('click', function () { if (isDemo()) return; if (native && typeof window.WishKeep.requestReminderPermission === 'function') window.WishKeep.requestReminderPermission(); else toast('Notification permission is managed in the Android app.'); });
  if (native && typeof window.WishKeep.getReminderState === 'function') { try { window.onNativeReminderState(window.WishKeep.getReminderState()); } catch (_) { } }
  rebuildFarmPicker(); renderReminders();
  setInterval(renderResinEstimate, 60000);
  if (native && typeof window.WishKeep.getAiState === 'function') { try { window.onNativeAiState(window.WishKeep.getAiState()); } catch (_) { } }
  chooseKind('character'); renderPlannerSources(); renderAi();
  plannerDemo = Boolean(isDemo());
  if (native && typeof window.WishKeep.getPlannerState === 'function') { try { window.onNativePlannerState(window.WishKeep.getPlannerState()); } catch (_) { setPlanError('Could not read your saved enhancement plans.'); } }
  renderSavedPlans();
  window.WishkeepPlanner = {
    openEntity: function (nextKind, entityId) {
      if (isDemo()) { toast('Exit Demo before starting a personal upgrade plan.'); return; }
      var entries = nextKind === 'weapon' ? planner().meta.weapons : nextKind === 'character' ? planner().meta.characters : [];
      if (!entries.some(function (entry) { return String(entry.id) === String(entityId); })) { toast('This entry is not available in the enhancement catalog.'); return; }
      function open() {
        newPlanDraft(); chooseKind(nextKind); $('planner-entity').value = String(entityId);
        $('planner-entity').dispatchEvent(new Event('change', { bubbles: true })); ui.go('planner');
      }
      if (planDirty) ui.confirm('Start a new upgrade plan?', 'Your current unsaved plan will be replaced. Save it first if you want to keep these changes.', 'Start new plan', open);
      else open();
    },
    addFarmMaterial: function (materialId) {
      var material = farmCatalog().find(function (entry) { return String(entry.id) === String(materialId); });
      if (material) addFarm(material); else toast('This material has no supported rotating domain reminder.');
    }
  };
  window.WishkeepAssistant = {
    prepareQuestion: function (question) {
      if (isDemo()) { toast('Exit Demo before preparing a personal AI question.'); return; }
      if (ai.busy || sendingQuestion) { toast('Wait for the current reply before preparing another question.'); return; }
      if (typeof question !== 'string' || !question.trim() || question.length > 4000) return;
      function prepare() { $('ai-question').value = question; attachedPlan = null; renderAi(); ui.go('assistant'); $('ai-question').focus(); }
      if ($('ai-question').value.trim() || attachedPlan) ui.confirm('Replace your unsent question?', 'A team question will be prepared for you to review. Nothing is sent until you choose Send.', 'Prepare team question', prepare);
      else prepare();
    }
  };
})();
