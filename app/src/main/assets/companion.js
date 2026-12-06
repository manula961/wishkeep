(function () {
  'use strict';
  var $ = function (id) { return document.getElementById(id); };
  var ui = window.WishkeepUI, logic = window.WishCompanion, native = window.WishKeep;
  if (!ui || !logic || !$('page-toolbox')) return;
  var personal = logic.empty(), demoWorkspace = logic.empty(), reminder = {}, pending = null;
  var wasDemo = Boolean(ui.isDemo()), privateDraft = null, editingTeam = '', catalogLimit = 24, catalogSelection = null;
  var tabs = ['records', 'teams', 'catalog', 'schedule', 'tasks', 'guides', 'official'];
  var characterList = logic.catalog('character'), weaponList = logic.catalog('weapon');
  var monthNames = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'];

  function node(tag, cls, value) { var el = document.createElement(tag); if (cls) el.className = cls; if (value !== undefined) el.textContent = String(value); return el; }
  function clear(el) { el.replaceChildren(); }
  function copy(value) { return JSON.parse(JSON.stringify(value)); }
  function list(value) { return Array.isArray(value) ? value : []; }
  function object(value) { return value && typeof value === 'object' && !Array.isArray(value) ? value : {}; }
  function demo() { return Boolean(ui.isDemo()); }
  function workspace() { return demo() ? demoWorkspace : personal; }
  function account() { return demo() ? {} : object(window.WishAccount && window.WishAccount.snapshot()); }
  function toast(message) { ui.toast(message); }
  function valueText(value) { return typeof value === 'number' && Number.isFinite(value) ? value.toLocaleString('en-US', { maximumFractionDigits: 1 }) : typeof value === 'string' && value.trim() ? value.slice(0, 300) : '—'; }
  function number(value) { return typeof value === 'number' && Number.isFinite(value) ? valueText(value) : '—'; }
  function titleCase(value) { return String(value || '').replace(/_/g, ' ').replace(/\b\w/g, function (c) { return c.toUpperCase(); }); }
  function date(value) { return logic.integer(value, 1, 4102444800000) ? new Date(value).toLocaleString([], { year: 'numeric', month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit' }) : 'Time unavailable'; }
  function id(prefix) { return prefix + '-' + (window.crypto && window.crypto.randomUUID ? window.crypto.randomUUID() : Date.now().toString(36) + '-' + Math.random().toString(36).slice(2, 12)); }
  function empty(parent, message) { parent.appendChild(node('p', 'companion-empty', message)); }
  function note(parent, message) { parent.appendChild(node('p', 'companion-note', message)); }
  function card(parent, title) { var box = node('article', 'companion-card'); if (title) box.appendChild(node('h3', '', title)); parent.appendChild(box); return box; }
  function actions(parent) { var box = node('div', 'companion-actions'); parent.appendChild(box); return box; }
  function button(parent, label, action, mutation) {
    var el = node('button', 'button secondary', label); el.type = 'button';
    if (mutation) { el.dataset.companionMutation = 'true'; el.disabled = Boolean(pending) && !demo(); }
    el.addEventListener('click', action); parent.appendChild(el); return el;
  }
  function stats(parent, values) {
    var box = node('div', 'companion-stats');
    values.forEach(function (entry) { var row = node('div', 'companion-stat'); row.appendChild(node('strong', '', entry[2] ? valueText(entry[1]) : number(entry[1]))); row.appendChild(node('span', '', entry[0])); box.appendChild(row); });
    parent.appendChild(box);
  }
  function progress(parent, label, value) {
    var box = node('div', 'companion-progress'), row = node('div', 'companion-row');
    var valid = typeof value === 'number' && Number.isFinite(value) && value >= 0;
    row.appendChild(node('span', '', label)); row.appendChild(node('strong', '', valid ? number(value) + '%' : 'Not shared')); box.appendChild(row);
    if (valid) { var bar = node('progress'); bar.max = 100; bar.value = Math.min(value, 100); bar.setAttribute('aria-label', label + ' · ' + number(value) + '% reported'); box.appendChild(bar); }
    parent.appendChild(box);
  }
  function details(parent, label) { var box = node('details', 'companion-details'); box.appendChild(node('summary', '', label)); parent.appendChild(box); return box; }
  function setError(message) { $('companion-error').textContent = message || ''; $('companion-error').hidden = !message; }
  function invoke(method, args) {
    if (demo()) { toast('Exit Demo to use your account or Android services.'); return false; }
    if (!native || typeof native[method] !== 'function') { toast('Open the latest Wishkeep Android app to use this feature.'); return false; }
    try { native[method].apply(native, args || []); return true; }
    catch (_) { toast('This action could not start. Please try again.'); return false; }
  }
  function openUrl(value) {
    var safe = logic.safeUrl(value);
    if (!safe) { toast('Only public HTTPS links without sign-in secrets can be opened here.'); return; }
    if (demo()) { toast('Exit Demo to open an external service.'); return; }
    if (native && typeof native.openSource === 'function') invoke('openSource', [safe]);
    else window.open(safe, '_blank', 'noopener,noreferrer');
  }
  function openTool(key) { var tool = logic.tools.find(function (item) { return item.id === key; }); if (tool) openUrl(tool.url); }
  function official(parent, key, label) { return button(actions(parent), label || 'Open official service', function () { openTool(key); }); }
  function source(key) { return object(object(account().chronicle)[key]); }
  function sourceStatus(section) {
    if (demo()) return 'Demo · account data is hidden.';
    if (!account().configured) return 'Connect your Genshin account to read this view.';
    var text = section.busy ? 'Refreshing…' : section.status === 'available' ? 'Account reading' : section.data ? 'Cached account reading' : 'No account reading available';
    if (section.updatedAt) text += ' · last successful update ' + date(section.updatedAt);
    if (section.message) text += ' · ' + String(section.message).slice(0, 600);
    if (account().error) text += ' · ' + String(account().error).slice(0, 600);
    return text;
  }
  function refreshSource(key) {
    if (!account().configured) { ui.go('sync'); return; }
    invoke('refreshChronicle', [key, key === 'diary' ? Number($('companion-diary-month').value) : 0]);
  }
  function getClock() {
    if (demo()) return logic.gameClock('asia', Date.now());
    return logic.gameClock(object(account().role).region || reminder.server, Date.now());
  }
  function art(kind, entry, parent) {
    var assets = window.WishkeepArt || {}, byKind = assets[kind === 'weapon' ? 'weapons' : 'characters'] || {};
    var image = byKind[entry.id] || (assets.byName || {})[logic.normalize(entry.name)];
    if (image && /^art\/(characters|weapons)\/[A-Za-z0-9_-]+\.(png|webp)$/.test(image.src)) {
      var img = node('img'); img.src = image.src; img.alt = ''; img.loading = 'lazy'; img.width = 96; img.height = 96; parent.appendChild(img);
    }
  }
  function ownedCharacter(entry) { return list(account().characters).find(function (item) { return logic.normalize(item.name) === logic.normalize(entry.name); }); }
  function knownCharacter(value) {
    var owned = list(account().characters).find(function (item) { return String(item.id) === String(value.id); });
    return characterList.find(function (item) { return item.id === value.id || logic.normalize(item.name) === logic.normalize(value.name || owned && owned.name); }) || { id: String(value.id || ''), name: value.name || owned && owned.name || 'Character ' + String(value.id || 'unknown') };
  }
  function lineup(parent, values) {
    if (!list(values).length) return;
    var row = node('div', 'companion-portraits');
    list(values).slice(0, 8).forEach(function (value) { var entry = knownCharacter(value), box = node('div', 'companion-member'); art('character', entry, box); box.appendChild(node('span', '', entry.name)); if (typeof value.level === 'number') box.appendChild(node('small', '', 'Lv. ' + number(value.level))); row.appendChild(box); });
    parent.appendChild(row);
  }

  function readWorkspace(value) {
    value = object(typeof value === 'string' ? JSON.parse(value) : value);
    return Object.assign(logic.empty(), { version: 1, revision: logic.integer(value.revision, 0, Number.MAX_SAFE_INTEGER) ? value.revision : 0, updatedAt: value.updatedAt || 0, teams: list(value.teams), checklist: list(value.checklist), bookmarks: list(value.bookmarks), events: list(value.events), error: typeof value.error === 'string' ? value.error : '' });
  }
  function formSignature(form) { return JSON.stringify(Array.from(form.querySelectorAll('input,select,textarea')).map(function (el) { return [el.id, el.value, el.checked]; })); }
  function save(next, message, form, after) {
    if (pending && !demo()) { toast('Your previous change is still saving.'); return; }
    next.error = '';
    if (demo()) { next.revision = demoWorkspace.revision + 1; next.updatedAt = Date.now(); demoWorkspace = next; if (form) form.reset(); if (after) after(); render(); toast('Demo change · not saved to your account.'); return; }
    var transaction = { message: message, form: form, signature: form && formSignature(form), after: after };
    pending = transaction; setError(''); updatePending();
    if (!invoke('saveCompanionState', [JSON.stringify(next)])) { pending = null; updatePending(); }
  }
  function mutate(action, message, form, after) { var next = copy(workspace()); try { action(next); save(next, message, form, after); } catch (error) { setError(error.message); } }
  function updatePending() {
    document.querySelectorAll('#page-toolbox [data-companion-mutation], #page-toolbox form button[type=submit]').forEach(function (el) { el.disabled = Boolean(pending) && !demo() || Boolean(el.dataset.companionRecurrence && el.dataset.companionRecurrence !== 'once' && !getClock()); });
    ['companion-export', 'companion-import', 'companion-pin-widget'].forEach(function (key) { $(key).disabled = demo() || Boolean(pending); });
  }
  window.onNativeCompanionState = function (input) {
    try {
      personal = readWorkspace(input);
      var completed = pending; pending = null;
      if (completed && !personal.error) {
        if (!demo() && completed.form && formSignature(completed.form) === completed.signature) { completed.form.reset(); if (completed.after) completed.after(); }
        if (!demo()) toast(completed.message);
      }
      render();
    } catch (_) { pending = null; if (!demo()) setError('The saved workspace could not be displayed. Your draft is still here.'); updatePending(); }
  };
  function captureDraft() {
    return { fields: Array.from(document.querySelectorAll('#page-toolbox input, #page-toolbox textarea, #page-toolbox select')).map(function (el) { return { id: el.id, value: el.value, checked: el.checked }; }), editingTeam: editingTeam, catalogSelection: catalogSelection, catalogLimit: catalogLimit };
  }
  function switchPrivacy() {
    var nextDemo = demo();
    if (nextDemo === wasDemo) return;
    wasDemo = nextDemo;
    if (nextDemo) {
      privateDraft = captureDraft(); editingTeam = ''; catalogSelection = null; catalogLimit = 24;
      document.querySelectorAll('#page-toolbox form').forEach(function (form) { form.reset(); });
      $('companion-catalog-search').value = ''; $('companion-catalog-kind').value = 'character'; $('companion-catalog-element').value = ''; $('companion-catalog-rarity').value = '';
      $('companion-calendar-filter').value = 'current'; $('companion-record-source').value = 'overview'; $('companion-diary-month').value = '0';
    } else if (privateDraft) {
      editingTeam = privateDraft.editingTeam; catalogSelection = privateDraft.catalogSelection; catalogLimit = privateDraft.catalogLimit;
      $('companion-team-owned').checked = false; populateTeamSlots();
      privateDraft.fields.forEach(function (field) { var el = $(field.id); if (el) { el.value = field.value; el.checked = field.checked; } });
      privateDraft = null;
    }
  }

  function renderRecords() {
    var key = $('companion-record-source').value, section = source(key), data = object(section.data), body = $('companion-record-body'); clear(body);
    var selectedView = $('companion-record-source').selectedOptions[0];
    body.appendChild(node('h2', '', selectedView ? selectedView.textContent : 'Account reading'));
    $('companion-month-wrap').hidden = key !== 'diary';
    var months = list(object(source('diary').data).availableMonths);
    Array.from($('companion-diary-month').options).forEach(function (option) { option.disabled = Number(option.value) !== 0 && months.length > 0 && !months.includes(Number(option.value)); });
    $('companion-diary-month').disabled = demo() || Boolean(account().busy) || Boolean(source('diary').busy);
    $('companion-record-status').textContent = sourceStatus(section);
    $('companion-refresh-record').disabled = demo() || Boolean(section.busy) || Boolean(account().busy);
    if (demo() || !section.data) { empty(body, demo() ? 'Connect a real account outside Demo to see your progress and game records.' : 'Refresh this view after connecting your account. Private or unavailable records remain unknown.'); return; }
    if (key === 'overview') {
      var s = object(data.stats);
      stats(body, [['Achievements', s.achievements], ['Active days', s.daysActive], ['Characters', s.characters], ['Waypoints', s.waypoints], ['Domains', s.domains], ['Max friendship', s.maxFriendshipCharacters]]);
      if (s.abyssBest) note(body, 'Best Abyss floor: ' + valueText(s.abyssBest));
      list(data.exploration).forEach(function (region) {
        var box = card(body, region.name || 'Exploration'); progress(box, 'Exploration reported by the game', region.exploredPercent);
        list(region.offerings).forEach(function (item) { note(box, (item.name || 'Offering') + ' · level ' + number(item.level)); });
        list(region.areas).forEach(function (area) { progress(box, area.name || 'Area', area.exploredPercent); });
      });
      var chests = details(body, 'Chests & oculi');
      stats(chests, [['Common chests', s.commonChests], ['Exquisite chests', s.exquisiteChests], ['Precious chests', s.preciousChests], ['Luxurious chests', s.luxuriousChests], ['Remarkable chests', s.remarkableChests]]);
      Object.keys(object(s.oculi)).forEach(function (element) { note(chests, titleCase(element) + ' oculi · ' + number(s.oculi[element])); });
      if (data.teapot) { var teapot = card(body, 'Serenitea Pot'), t = object(data.teapot); stats(teapot, [['Trust rank', t.level], ['Adeptal energy', t.comfort], ['Visitors', t.visitors], ['Furnishings', t.items]]); if (t.comfortName) note(teapot, t.comfortName); list(t.realms).forEach(function (realm) { note(teapot, realm.name); }); }
    } else if (key === 'abyss' || key === 'abyssPrevious') {
      if (data.unlocked === false) note(body, 'Spiral Abyss is reported as locked for this account.');
      note(body, date(data.startAt) + ' → ' + date(data.endAt));
      stats(body, [['Stars', data.stars], ['Battles', data.battles], ['Wins', data.wins], ['Best floor', data.bestFloor, true]]);
      list(data.floors).forEach(function (floor) {
        var box = details(card(body), 'Floor ' + number(floor.floor) + ' · ' + number(floor.stars) + '/' + number(floor.maxStars) + ' stars');
        list(floor.chambers).forEach(function (chamber) { var row = card(box, 'Chamber ' + number(chamber.chamber)); note(row, number(chamber.stars) + '/' + number(chamber.maxStars) + ' stars'); list(chamber.battles).forEach(function (battle) { note(row, 'Half ' + number(battle.half) + ' · ' + date(battle.at)); lineup(row, battle.characters); }); });
      });
      if (!list(data.floors).length) note(body, 'No floor details were shared for this period.');
    } else if (key === 'theater') {
      if (data.unlocked === false) note(body, 'Imaginarium Theater is reported as locked.');
      list(data.periods).forEach(function (period) {
        var box = card(body, 'Theater period ' + valueText(period.scheduleId)); note(box, date(period.startAt) + ' → ' + date(period.endAt));
        if (!period.hasData) { note(box, 'No performance record was shared for this period.'); return; }
        var t = object(period.stats); stats(box, [['Difficulty', t.difficulty, true], ['Highest act', t.maxAct], ['Medals', t.medals], ['Flowers used', t.flowersUsed], ['Audience support', t.audienceSupport], ['Assists', t.assists]]);
        if (period.hasDetails) list(period.acts).forEach(function (act) { var row = details(box, 'Act ' + number(act.round)); if (typeof act.medal === 'boolean') note(row, act.medal ? 'Medal earned' : 'Medal not earned'); note(row, date(act.finishedAt)); lineup(row, act.characters); });
        else note(box, 'Act details are not available.');
      });
      if (data.arcana) stats(body, [['Lunar Arcana unlocked', data.arcana.unlocked], ['Lunar Arcana total', data.arcana.total]]);
      if (!list(data.periods).length) empty(body, 'No Theater periods were shared.');
    } else if (key === 'onslaught') {
      list(data.periods).forEach(function (period) {
        var box = card(body, period.name || 'Stygian Onslaught'); note(box, date(period.startAt) + ' → ' + date(period.endAt));
        ['single', 'coop'].forEach(function (mode) { var record = object(period[mode]), row = details(box, mode === 'single' ? 'Solo record' : 'Co-op record'); if (!record.hasData) { note(row, 'No result was shared.'); return; } stats(row, [['Best difficulty', record.bestDifficulty, true], ['Best time · seconds', record.bestSeconds]]); list(record.challenges).forEach(function (challenge) { var fight = card(row, challenge.name || object(challenge.enemy).name || 'Challenge'); note(fight, number(challenge.seconds) + ' seconds'); if (challenge.enemy) note(fight, valueText(challenge.enemy.name) + ' · Lv. ' + number(challenge.enemy.level)); lineup(fight, challenge.characters); }); });
      });
      if (!list(data.periods).length) empty(body, 'No Stygian Onslaught periods were shared.');
    } else if (key === 'tcg') {
      stats(body, [['Player level', data.level], ['Character cards', data.characterCards], ['Action cards', data.actionCards], ['Available character cards', data.totalCharacterCards], ['Available action cards', data.totalActionCards]]);
      if (data.nickname) note(body, 'TCG player · ' + data.nickname);
      note(body, 'This is an account summary. Browse individual cards, deck codes and strategies in Card Plaza.'); official(body, 'tcg', 'Open TCG Card Plaza');
    } else if (key === 'diary') {
      var income = object(data.income), daily = object(data.dailyIncome);
      note(body, (logic.integer(data.month, 1, 12) ? monthNames[data.month - 1] : 'Selected month') + ' · income recorded by Traveler’s Diary. These totals are not your current wallet balance.');
      var requestedMonth = Number($('companion-diary-month').value);
      if (requestedMonth && data.month && requestedMonth !== data.month) note(body, 'You selected ' + monthNames[requestedMonth - 1] + '. The saved reading is still for ' + monthNames[data.month - 1] + '; refresh this view to request the selected month.');
      if (data.scope) note(body, data.scope);
      stats(body, [['Primogems earned', income.primogems], ['Mora earned', income.mora], ['Daily Primogem income in this reading', daily.primogems], ['Daily Mora income in this reading', daily.mora], ['Previous month Primogems', income.previousPrimogems], ['Previous month Mora', income.previousMora]]);
      if (typeof income.primogemChangePercent === 'number') note(body, 'Primogem income change · ' + number(income.primogemChangePercent) + '%');
      if (typeof income.moraChangePercent === 'number') note(body, 'Mora income change · ' + number(income.moraChangePercent) + '%');
      list(data.categories).forEach(function (category) { var row = node('div', 'companion-chart-row'); row.appendChild(node('span', '', category.name || 'Income source')); row.appendChild(node('strong', '', number(category.amount))); if (typeof category.percent === 'number' && category.percent >= 0 && category.percent <= 100) { var bar = node('progress'); bar.max = 100; bar.value = category.percent; bar.setAttribute('aria-label', (category.name || 'Income source') + ' · ' + number(category.percent) + '%'); row.appendChild(bar); } body.appendChild(row); });
    } else if (key === 'news' || key === 'webEvents') {
      if (key === 'webEvents') note(body, 'A snapshot of up to 15 official event listings. Open HoYoLAB for the complete event feed and participation.');
      if (data.truncated) note(body, 'This announcement snapshot is shortened. Open official news for the complete feed.');
      list(data.items).forEach(function (item) { var row = node('article', 'companion-article'); row.appendChild(node('h3', '', item.title || 'Official update')); if (item.category) note(row, item.category); if (item.summary) note(row, item.summary); if (item.startText || item.endText) row.appendChild(node('time', '', [item.startText, item.endText].filter(Boolean).join(' → ') + ' · publisher time text')); if (key === 'webEvents' && officialEventUrl(item.url)) button(actions(row), 'Open event', function () { openUrl(item.url); }); body.appendChild(row); });
      if (!list(data.items).length) empty(body, 'No listings were included in this reading.'); official(body, key === 'news' ? 'news' : 'events', key === 'news' ? 'Read official news' : 'Browse all official events');
    } else if (key === 'checkIn') {
      stats(body, [['Check-in at last update', data.signedToday === true ? 'Claimed' : data.signedToday === false ? 'Not claimed' : undefined, true], ['Claimed days in this reading', data.daysClaimed]]);
      if (data.scope) note(body, data.scope);
      note(body, 'Status is read from HoYoLAB. Claiming rewards happens on the official check-in page. Refresh after claiming to update this reading.');
      var rewards = details(body, 'Monthly reward calendar'); list(data.rewards).forEach(function (reward, index) { note(rewards, 'Day ' + (index + 1) + ' · ' + (reward.name || 'Reward') + ' × ' + number(reward.count)); }); official(body, 'checkin', 'Open daily check-in');
    }
  }
  function officialEventUrl(value) { var safe = logic.safeUrl(value); if (!safe) return false; var host = new URL(safe).hostname; return /(^|\.)(hoyolab\.com|hoyoverse\.com)$/.test(host); }

  function populateTeamSlots() {
    var selected = [0, 1, 2, 3].map(function (index) { return $('companion-team-slot-' + index).value; });
    var available = $('companion-team-owned').checked ? characterList.filter(ownedCharacter) : characterList;
    [0, 1, 2, 3].forEach(function (index) {
      var select = $('companion-team-slot-' + index); clear(select); var blank = node('option', '', index ? 'Empty slot' : 'Choose a character'); blank.value = ''; select.appendChild(blank);
      available.forEach(function (entry) { var option = node('option', '', entry.name); option.value = entry.id; select.appendChild(option); });
      if (selected[index] && !available.some(function (entry) { return entry.id === selected[index]; })) { var known = characterList.find(function (entry) { return entry.id === selected[index]; }); var option = node('option', '', (known ? known.name : selected[index]) + ' · saved selection'); option.value = selected[index]; select.appendChild(option); }
      select.value = selected[index];
    });
    renderComposition();
  }
  function selectedTeamIds() { return [0, 1, 2, 3].map(function (index) { return $('companion-team-slot-' + index).value; }).filter(Boolean); }
  function composition(ids) { var summary = logic.teamSummary(ids); return Object.keys(summary.elements).map(function (element) { return titleCase(element) + ' × ' + summary.elements[element]; }).join(' · ') + (summary.unknown.length ? ' · ' + summary.unknown.length + ' uncatalogued selection(s)' : ''); }
  function renderComposition() { try { $('companion-team-composition').textContent = composition(selectedTeamIds()) || 'Choose one to four unique characters. Element counts are a reference, not a damage calculation.'; } catch (error) { $('companion-team-composition').textContent = error.message; } }
  function resetTeam() { editingTeam = ''; $('companion-team-form').reset(); $('companion-team-editor-title').textContent = 'Create a team'; $('companion-team-cancel').hidden = true; populateTeamSlots(); }
  function planEntity(kind, id) { if (window.WishkeepPlanner) window.WishkeepPlanner.openEntity(kind, id); else toast('The enhancement planner is unavailable.'); }
  function renderTeams() {
    var parent = $('companion-team-list'); clear(parent);
    $('companion-team-editor-title').textContent = editingTeam ? 'Edit your team' : 'Create a team'; $('companion-team-cancel').hidden = !editingTeam;
    if (!workspace().teams.length) empty(parent, 'Save an exploration party, an Abyss side, or a team you want to build.');
    workspace().teams.forEach(function (team) {
      var box = card(parent, team.name), row = node('div', 'companion-portraits');
      list(team.characters).forEach(function (id) {
        var entry = characterList.find(function (item) { return item.id === id; }) || { id: id, name: id }, member = node('div', 'companion-member'); art('character', entry, member); member.appendChild(node('span', '', entry.name));
        var owned = ownedCharacter(entry); if (owned && typeof owned.level === 'number') member.appendChild(node('small', '', 'Account Lv. ' + number(owned.level)));
        row.appendChild(member);
      }); box.appendChild(row);
      try { note(box, composition(team.characters)); } catch (_) { note(box, 'This team contains duplicate selections. Edit it before using it.'); }
      if (team.notes) note(box, team.notes);
      var tools = actions(box);
      button(tools, 'Edit team', function () { editingTeam = team.id; $('companion-team-owned').checked = false; populateTeamSlots(); $('companion-team-name').value = team.name; $('companion-team-notes').value = team.notes || ''; [0, 1, 2, 3].forEach(function (index) { var select = $('companion-team-slot-' + index), value = team.characters[index] || ''; if (value && !Array.from(select.options).some(function (opt) { return opt.value === value; })) { var option = node('option', '', value); option.value = value; select.appendChild(option); } select.value = value; }); $('companion-team-editor').open = true; renderTeams(); renderComposition(); $('companion-team-name').focus(); }, true);
      button(tools, 'Ask the assistant', function () { if (demo()) { toast('Exit Demo before preparing an AI question.'); return; } if (window.WishkeepAssistant) window.WishkeepAssistant.prepareQuestion('Help me build a Genshin team with ' + list(team.characters).map(function (id) { var found = characterList.find(function (item) { return item.id === id; }); return found ? found.name : id; }).join(', ') + '. Explain roles, a practical rotation, useful builds, and any assumptions.'); });
      button(tools, 'Delete team', function () { ui.confirm('Delete this team?', 'Remove this saved lineup and its notes from your workspace?', 'Delete team', function () { mutate(function (next) { next.teams = next.teams.filter(function (item) { return item.id !== team.id; }); }, 'Team deleted.'); if (editingTeam === team.id) resetTeam(); }, true); }, true);
      var upgrades = details(box, 'Plan a member’s upgrade'); list(team.characters).forEach(function (id) { var found = characterList.find(function (item) { return item.id === id; }); if (found) button(actions(upgrades), found.name + ' · enhancement plan', function () { planEntity('character', id); }); });
    });
    var roster = object(object(account().sections).characters);
    if (!demo() && workspace().teams.length && roster.updatedAt) note(parent, 'Owned character levels use the last account roster reading: ' + date(roster.updatedAt) + '.');
  }
  $('companion-team-form').addEventListener('submit', function (event) {
    event.preventDefault(); var name = $('companion-team-name').value.trim(), ids = selectedTeamIds(), notes = $('companion-team-notes').value.trim(), existing = editingTeam;
    if (!name || !ids.length) { setError('Give your team a name and choose at least one character.'); return; }
    try { logic.teamSummary(ids); } catch (error) { setError(error.message); return; }
    mutate(function (next) { if (!existing && next.teams.length >= 20) throw new Error('You have 20 saved teams. Edit or remove one first.'); var team = { id: existing || id('team'), name: name, characters: ids, notes: notes, updatedAt: Date.now() }; if (existing && !next.teams.some(function (item) { return item.id === existing; })) throw new Error('That team was removed. Cancel editing and create a new team.'); next.teams = existing ? next.teams.map(function (item) { return item.id === existing ? team : item; }) : next.teams.concat(team); }, 'Team saved.', this, resetTeam);
  });

  function renderCatalog() {
    var kind = $('companion-catalog-kind').value, query = $('companion-catalog-search').value;
    $('companion-element-wrap').hidden = kind === 'weapon';
    var entries = logic.catalog(kind, query, { rarity: $('companion-catalog-rarity').value, element: kind === 'character' ? $('companion-catalog-element').value : '' });
    $('companion-catalog-source').textContent = 'Offline reference · ' + characterList.length + ' characters and ' + weaponList.length + ' weapons · catalog snapshot ' + logic.catalogDate + '. Future additions require a catalog update.';
    $('companion-catalog-count').textContent = entries.length + ' matching ' + (kind === 'weapon' ? 'weapons' : 'characters');
    var parent = $('companion-catalog-list'); clear(parent);
    entries.slice(0, catalogLimit).forEach(function (entry) { var tile = node('button', 'companion-catalog-item'); tile.type = 'button'; art(kind, entry, tile); tile.appendChild(node('strong', '', entry.name)); tile.appendChild(node('small', '', number(entry.rarity) + '★ · ' + titleCase(entry.element || entry.type) + (entry.weapon ? ' · ' + titleCase(entry.weapon) : ''))); tile.addEventListener('click', function () { catalogSelection = { kind: kind, id: entry.id }; renderCatalogDetail(); $('companion-catalog-detail').scrollIntoView({ behavior: 'smooth', block: 'start' }); }); parent.appendChild(tile); });
    $('companion-catalog-more').hidden = entries.length <= catalogLimit;
    if (!entries.length) empty(parent, 'No matching catalog entries. Try another name or filter.'); renderCatalogDetail();
  }
  function renderCatalogDetail() {
    var parent = $('companion-catalog-detail'); clear(parent); if (!catalogSelection) return;
    var kind = catalogSelection.kind, entry = (kind === 'weapon' ? weaponList : characterList).find(function (item) { return item.id === catalogSelection.id; }); if (!entry) return;
    var box = card(parent, entry.name); note(box, number(entry.rarity) + '★ · ' + titleCase(entry.element || entry.type));
    if (kind === 'character') { var owned = ownedCharacter(entry); if (owned) { note(box, 'Matched account character · Lv. ' + number(owned.level) + ' · last roster update ' + date(object(object(account().sections).characters).updatedAt)); if (owned.weapon && owned.weapon.name) note(box, 'Equipped weapon · ' + owned.weapon.name + ' · Lv. ' + number(owned.weapon.level)); } else note(box, demo() ? 'Owned character data is hidden in Demo.' : 'No owned character matched in the available account roster.'); }
    button(actions(box), 'Plan upgrade', function () { planEntity(kind, entry.id); });
    var materials = details(box, 'Ascension & talent material families');
    logic.materials(kind, entry.id).forEach(function (material) { var days = logic.farmDays(material); var row = card(materials, material.name); if (days.length) { note(row, days.map(function (day) { return logic.dayNames[day - 1]; }).join(' · ') + ' · game server days'); button(actions(row), 'Add farming reminder', function () { if (window.WishkeepPlanner) window.WishkeepPlanner.addFarmMaterial(material.id); }); } else note(row, 'No rotating domain schedule in the bundled catalog.'); });
    official(box, 'wiki', 'Open HoYoWiki'); button(actions(box), 'Close details', function () { catalogSelection = null; clear(parent); });
  }

  function calendarItems() {
    var data = object(source('calendar').data), official = [];
    ['banners', 'events'].forEach(function (kind) { list(data[kind]).forEach(function (entry) { official.push(Object.assign({}, entry, { title: entry.name || (kind === 'banners' ? 'Wish banner' : 'Game event'), source: kind === 'banners' ? 'Account · wish banner' : 'Account · game event', manual: false })); }); });
    return official.concat(workspace().events.map(function (entry) { return Object.assign({}, entry, { source: 'Personal date', manual: true }); })).sort(function (a, b) { return (a.startAt || Number.MAX_SAFE_INTEGER) - (b.startAt || Number.MAX_SAFE_INTEGER); });
  }
  function addToCalendar(entry) {
    var title = String(entry.title || 'Genshin date'), notes = [title.length > 80 ? title : '', entry.notes || entry.description || '', 'Saved from Wishkeep · ' + entry.source].filter(Boolean).join('\n').slice(0, 2000);
    invoke('addCompanionCalendarEvent', [title.slice(0, 80), entry.startAt, entry.endAt, notes]);
  }
  function renderCalendar() {
    var section = source('calendar'), filter = $('companion-calendar-filter').value, parent = $('companion-calendar-list'); clear(parent);
    $('companion-calendar-status').textContent = sourceStatus(section); $('companion-calendar-refresh').disabled = demo() || Boolean(account().busy) || Boolean(section.busy);
    var entries = calendarItems().filter(function (entry) { var status = logic.eventStatus(entry, Date.now()).status; return filter === 'all' || filter === 'personal' && entry.manual || filter === 'current' && (status === 'active' || status === 'upcoming' || status === 'unknown'); });
    entries.forEach(function (entry) {
      var timing = logic.eventStatus(entry, Date.now()), box = card(parent, entry.title), row = node('div', 'companion-row'); row.appendChild(node('span', 'companion-kicker', entry.source)); row.appendChild(node('span', 'companion-status' + (timing.status === 'unknown' ? ' warning' : ''), titleCase(timing.status))); box.appendChild(row);
      note(box, date(entry.startAt) + ' → ' + date(entry.endAt));
      if (timing.remaining && timing.status !== 'unknown') note(box, (timing.status === 'upcoming' ? 'Starts in ' : 'Ends in ') + Math.ceil(timing.remaining / 3600000) + ' hour(s) · based on the displayed dates');
      if (entry.notes || entry.description) note(box, entry.notes || entry.description);
      lineup(box, entry.characters);
      list(entry.weapons).forEach(function (weapon) { note(box, 'Featured weapon · ' + valueText(weapon.name)); });
      list(entry.rewards).forEach(function (reward) { note(box, (reward.name || 'Reward') + ' × ' + number(reward.count)); });
      var tools = actions(box);
      if (timing.status !== 'unknown') { var add = button(tools, 'Add to phone calendar', function () { addToCalendar(entry); }); add.disabled = demo(); }
      if (entry.manual) button(tools, 'Delete date', function () { ui.confirm('Delete this date?', 'Remove it from your Wishkeep calendar? Any copy in your phone calendar is separate.', 'Delete date', function () { mutate(function (next) { next.events = next.events.filter(function (item) { return item.id !== entry.id; }); }, 'Date deleted.'); }, true); }, true);
    });
    if (!entries.length) empty(parent, 'No dates match this view. Refresh the game calendar or save a personal date.');
  }
  $('companion-event-form').addEventListener('submit', function (event) {
    event.preventDefault(); var title = $('companion-event-title').value.trim(), startAt = new Date($('companion-event-start').value).getTime(), endAt = new Date($('companion-event-end').value).getTime(), notes = $('companion-event-notes').value.trim();
    if (!title || !logic.integer(startAt, 1, 4102444800000) || !logic.integer(endAt, 1, 4102444800000) || endAt <= startAt) { setError('Choose a title and valid dates, with the end after the start.'); return; }
    mutate(function (next) { if (next.events.length >= 40) throw new Error('You have 40 saved dates. Remove an old date first.'); next.events.push({ id: id('date'), title: title, startAt: startAt, endAt: endAt, notes: notes, source: 'manual' }); }, 'Personal date saved.', this);
  });

  function renderLiveTasks(parent) {
    clear(parent); if (demo()) return;
    var a = account(), notes = object(a.notes); if (!Object.keys(notes).length) return;
    var box = card(parent, 'Latest account reading'); note(box, 'Read-only game progress · ' + date(notes.observedAt) + '. Personal checkboxes below do not claim game rewards.');
    var c = object(notes.commissions), b = object(notes.weeklyBossDiscounts), t = object(notes.transformer);
    stats(box, [['Commissions completed', c.completed], ['Commission total', c.total], ['Boss discounts remaining', b.remaining], ['Expeditions', Array.isArray(notes.expeditions) ? notes.expeditions.length : undefined]]);
    if (typeof c.rewardClaimed === 'boolean') note(box, c.rewardClaimed ? 'Daily commission reward claimed.' : 'Daily commission reward not claimed in this reading.');
    if (typeof t.readyAt === 'number' && t.readyAt > 0) note(box, 'Transformer ready at ' + date(t.readyAt) + ' · estimate from this reading.');
    list(notes.expeditions).forEach(function (expedition, index) { note(box, 'Expedition ' + (index + 1) + ' · ' + valueText(expedition.status) + (expedition.finishedAt ? ' · expected finish ' + date(expedition.finishedAt) : '')); });
  }
  function renderTasks() {
    var clock = getClock(), parent = $('companion-task-list'); clear(parent);
    $('companion-task-clock').textContent = clock ? (demo() ? 'Demo clock · ' : '') + titleCase(clock.server) + ' server · ' + clock.dayName + ', ' + clock.dayKey + ' · next 04:00 reset ' + date(clock.resetAt) + '. Weekly tasks reset on Monday.' : 'Choose a server in Farming & resin alerts. Daily and weekly tasks follow that server’s 04:00 reset.';
    renderLiveTasks($('companion-live-tasks'));
    var done = 0;
    workspace().checklist.forEach(function (task, index) {
      var checked = logic.taskDone(task, clock); if (checked) done++;
      var row = node('div', 'companion-task' + (checked ? ' done' : '')), input = node('input'); input.type = 'checkbox'; input.id = 'companion-task-check-' + index; input.checked = checked; input.dataset.companionMutation = 'true'; input.dataset.companionRecurrence = task.recurrence; input.disabled = !logic.completionKey(task, clock) || Boolean(pending) && !demo();
      input.addEventListener('change', function () { mutate(function (next) { next.checklist = next.checklist.map(function (entry) { return entry.id === task.id ? logic.toggleTask(entry, getClock()) : entry; }); }, 'Checklist updated.'); if (pending) input.checked = checked; }); row.appendChild(input);
      var label = node('label'); label.htmlFor = input.id; label.appendChild(node('span', '', task.title)); label.appendChild(node('small', '', task.recurrence === 'once' ? 'One time · personal task' : task.recurrence === 'weekly' ? 'Every game week · personal task' : 'Every game day · personal task')); if (task.notes) label.appendChild(node('small', '', task.notes)); row.appendChild(label);
      var remove = button(row, '×', function () { ui.confirm('Remove this task?', 'Delete the task and its notes?', 'Remove task', function () { mutate(function (next) { next.checklist = next.checklist.filter(function (item) { return item.id !== task.id; }); }, 'Task removed.'); }, true); }, true); remove.className = 'icon-button'; remove.setAttribute('aria-label', 'Remove ' + task.title); parent.appendChild(row);
    });
    $('companion-task-count').textContent = done + ' of ' + workspace().checklist.length + ' personal tasks complete for the current game day/week';
    if (!workspace().checklist.length) empty(parent, 'Add a task, or start with a daily and weekly checklist.');
  }
  $('companion-task-form').addEventListener('submit', function (event) {
    event.preventDefault(); var title = $('companion-task-title').value.trim(), recurrence = $('companion-task-repeat').value, notes = $('companion-task-notes').value.trim(); if (!title) return;
    mutate(function (next) { if (next.checklist.length >= 60) throw new Error('You have 60 personal tasks. Remove one first.'); next.checklist.push({ id: id('task'), title: title, recurrence: recurrence, doneKey: '', notes: notes }); }, 'Task saved.', this);
  });
  $('companion-task-templates').addEventListener('click', function () {
    var templates = [['daily-resin', 'Plan today’s resin', 'daily'], ['daily-commissions', 'Check daily commissions & rewards', 'daily'], ['daily-expeditions', 'Collect and resend expeditions', 'daily'], ['daily-checkin', 'Visit official HoYoLAB check-in', 'daily'], ['weekly-bosses', 'Plan weekly boss discounts', 'weekly'], ['weekly-teapot', 'Check teapot shop & realm currency', 'weekly']];
    mutate(function (next) { var additions = templates.filter(function (row) { return !next.checklist.some(function (task) { return task.id === 'starter-' + row[0]; }); }); if (next.checklist.length + additions.length > 60) throw new Error('Remove some tasks before adding the starter checklist.'); additions.forEach(function (row) { next.checklist.push({ id: 'starter-' + row[0], title: row[1], recurrence: row[2], doneKey: '', notes: '' }); }); }, 'Starter checklist added.');
  });

  function renderBookmarks() {
    var parent = $('companion-bookmark-list'); clear(parent);
    workspace().bookmarks.forEach(function (bookmark) { var box = card(parent, bookmark.title); note(box, titleCase(bookmark.kind) + ' · saved by you'); if (bookmark.notes) note(box, bookmark.notes); var url = logic.safeUrl(bookmark.url); if (url) note(box, new URL(url).hostname); else note(box, 'This link is unavailable. Remove it and save a public HTTPS address.'); var tools = actions(box); var open = button(tools, bookmark.kind === 'route' ? 'Open route' : 'Open guide', function () { openUrl(bookmark.url); }); open.disabled = !url || demo(); button(tools, 'Remove bookmark', function () { ui.confirm('Remove this bookmark?', 'Delete the saved link and your notes?', 'Remove bookmark', function () { mutate(function (next) { next.bookmarks = next.bookmarks.filter(function (item) { return item.id !== bookmark.id; }); }, 'Bookmark removed.'); }, true); }, true); });
    if (!workspace().bookmarks.length) empty(parent, 'Keep useful farming routes and guides here, with notes you can read offline.');
  }
  $('companion-bookmark-form').addEventListener('submit', function (event) {
    event.preventDefault(); var title = $('companion-bookmark-title').value.trim(), kind = $('companion-bookmark-kind').value, url = logic.safeUrl($('companion-bookmark-url').value.trim()), notes = $('companion-bookmark-notes').value.trim();
    if (!title || !url) { setError('Use a title and a public HTTPS link without passwords, account tokens, or sign-in parameters.'); return; }
    mutate(function (next) { if (next.bookmarks.length >= 40) throw new Error('You have 40 bookmarks. Remove one first.'); next.bookmarks.push({ id: id('bookmark'), title: title, kind: kind, url: url, notes: notes }); }, 'Bookmark saved.', this);
  });
  function renderOfficial() {
    var parent = $('companion-official-list'); clear(parent);
    logic.tools.forEach(function (tool) { var item = node('button', 'companion-tool'); item.type = 'button'; item.appendChild(node('span', 'companion-kicker', tool.group + ' · official service')); item.appendChild(node('strong', '', tool.name + ' ↗')); item.appendChild(node('p', 'companion-note', tool.description)); item.addEventListener('click', function () { openTool(tool.id); }); item.disabled = demo(); parent.appendChild(item); });
  }
  function showTab(key) {
    if (!tabs.includes(key)) return;
    tabs.forEach(function (tab) { var active = key === tab; $('companion-tab-' + tab).setAttribute('aria-selected', String(active)); $('companion-tab-' + tab).tabIndex = active ? 0 : -1; $('companion-panel-' + tab).hidden = !active; });
    render();
  }
  function render() {
    switchPrivacy(); $('companion-demo').hidden = !demo(); setError(demo() ? demoWorkspace.error : personal.error);
    populateTeamSlots(); renderRecords(); renderTeams(); renderCatalog(); renderCalendar(); renderTasks(); renderBookmarks(); renderOfficial(); updatePending();
  }
  tabs.forEach(function (key) { $('companion-tab-' + key).addEventListener('click', function () { showTab(key); }); });
  $('open-toolbox').addEventListener('click', function () { ui.go('toolbox'); }); $('toolbox-back').addEventListener('click', function () { ui.go('overview'); });
  $('companion-connect').addEventListener('click', function () { ui.go('sync'); });
  $('companion-record-source').addEventListener('change', renderRecords); $('companion-refresh-record').addEventListener('click', function () { refreshSource($('companion-record-source').value); });
  monthNames.forEach(function (month, index) { var option = node('option', '', month); option.value = String(index + 1); $('companion-diary-month').appendChild(option); });
  $('companion-diary-month').addEventListener('change', function () { refreshSource('diary'); });
  $('companion-team-owned').addEventListener('change', populateTeamSlots); [0, 1, 2, 3].forEach(function (index) { $('companion-team-slot-' + index).addEventListener('change', renderComposition); }); $('companion-team-cancel').addEventListener('click', resetTeam);
  ['companion-catalog-search', 'companion-catalog-kind', 'companion-catalog-rarity', 'companion-catalog-element'].forEach(function (key) { $(key).addEventListener(key === 'companion-catalog-search' ? 'input' : 'change', function () { catalogLimit = 24; catalogSelection = null; renderCatalog(); }); });
  $('companion-catalog-more').addEventListener('click', function () { catalogLimit += 24; renderCatalog(); });
  $('companion-calendar-filter').addEventListener('change', renderCalendar); $('companion-calendar-refresh').addEventListener('click', function () { refreshSource('calendar'); }); $('companion-calendar-reminders').addEventListener('click', function () { ui.go('reminders'); });
  $('companion-pin-widget').addEventListener('click', function () { invoke('requestCompanionWidget'); }); $('companion-open-map').addEventListener('click', function () { openTool('map'); }); $('companion-open-wiki').addEventListener('click', function () { openTool('wiki'); });
  $('companion-export').addEventListener('click', function () { invoke('exportCompanionFile'); });
  $('companion-import').addEventListener('click', function () { if (demo()) return; ui.confirm('Replace your companion workspace?', 'Importing a Wishkeep companion backup replaces saved teams, personal tasks, dates, bookmarks and their notes. Export your current workspace first if you want to keep it. Wish history and account connections are separate.', 'Choose backup', function () { invoke('importCompanionFile'); }, true); });
  document.addEventListener('wishkeep:state', render); document.addEventListener('wishkeep:account-state', render);
  document.addEventListener('wishkeep:reminder-state', function (event) { if (!object(event.detail).demo) reminder = object(event.detail); renderTasks(); });
  document.addEventListener('wishkeep:navigate', function () { if (!$('page-toolbox').hidden) render(); });
  if (native && typeof native.getCompanionState === 'function') { try { personal = readWorkspace(native.getCompanionState()); } catch (_) { personal.error = 'The saved workspace could not be read.'; } }
  if (native && typeof native.getReminderState === 'function') { try { reminder = object(JSON.parse(native.getReminderState())); } catch (_) { } }
  window.WishkeepCompanion = { open: function (tab) { ui.go('toolbox'); showTab(tab || 'records'); }, refresh: render, snapshot: function () { return copy(workspace()); } };
  render();
  setInterval(function () { if (!$('page-toolbox').hidden && !document.hidden) { renderCalendar(); renderTasks(); } }, 60000);
})();
