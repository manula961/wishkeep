(function (root) {
  'use strict';
  var document = root.document, ui = root.WishkeepUI, native = root.WishKeep;
  if (!document || !ui) return;
  var state = { configured: false, loaded: true, busy: false, status: 'disconnected', roles: [], characters: [], sections: {} };
  var selectedCopies = Object.create(null), expandedRoster = false, pendingTimer = null, requestedKey = '', renderingPlan = false;
  var selectedTalents = Object.create(null), requestedDetail = '', lastPlanSent = null, lastDetailSent = null;
  var serverNames = { os_asia: 'Asia', os_usa: 'America', os_euro: 'Europe', os_cht: 'TW / HK / MO' };
  var statusNames = { available: 'Synced', ready: 'Connected', partial: 'Some data unavailable', expired: 'Sign in again', error: 'Needs attention', blocked: 'Needs permission', unavailable: 'Not shared', not_synced: 'Not synced', disconnected: 'Not connected', choosing_role: 'Choose server' };
  function n(tag, cls, text) { var e = document.createElement(tag); if (cls) e.className = cls; if (text !== undefined) e.textContent = String(text); return e; }
  function clear(e) { while (e && e.firstChild) e.removeChild(e.firstChild); }
  function demo() { return Boolean(ui.isDemo && ui.isDemo()); }
  function availableBridge() { return native && typeof native.getAccountState === 'function'; }
  function number(v) { return Number.isSafeInteger(v) && v >= 0 && v <= 999999999; }
  function requestDelay(last, interval) { return Math.max(450, last === null ? 0 : interval - (root.performance.now() - last)); }
  function fmt(v) { return number(v) ? v.toLocaleString('en-US') : '—'; }
  function norm(v) { return String(v || '').normalize('NFKC').trim().toLowerCase().replace(/[’‘]/g, "'").replace(/\s+/g, ' '); }
  function section(key) { return state.sections && state.sections[key] || { status: 'not_synced', updatedAt: 0, message: '' }; }
  function when(time) {
    if (!Number.isSafeInteger(time) || time <= 0) return 'Not refreshed';
    var age = Date.now() - time;
    if (age < 0) return 'Saved reading · check device clock';
    if (age < 60000) return 'Read just now';
    if (age < 3600000) return 'Read ' + Math.floor(age / 60000) + ' min ago';
    if (age < 86400000) return 'Read ' + Math.floor(age / 3600000) + ' h ago';
    return 'Read ' + new Date(time).toLocaleDateString();
  }
  function badge(kind, label) { return n('span', 'account-badge ' + (/^[a-z_]+$/.test(kind || '') ? kind : 'error'), label || statusNames[kind] || 'Needs attention'); }
  function note(parent, text, small) { var e = n('p', 'account-note' + (small ? ' small' : ''), text); parent.appendChild(e); return e; }
  function invoke(method, args) {
    if (demo()) { ui.toast('Exit demo to use your linked account.'); return false; }
    if (!native || typeof native[method] !== 'function') { ui.toast('Open the latest Wishkeep Android app to connect an account.'); return false; }
    try { native[method].apply(native, args || []); return true; }
    catch (e) { ui.toast('The account action could not start. Reopen the app and try again.'); return false; }
  }
  function button(text, action, primary) { var b = n('button', 'button ' + (primary ? 'primary' : 'secondary'), text); b.type = 'button'; b.addEventListener('click', action); return b; }
  function heading(parent, title, kind, label) { var row = n('div', 'account-heading'); row.appendChild(n('h2', '', title)); if (kind) row.appendChild(badge(kind, label)); parent.appendChild(row); return row; }
  function connectionButton() { var b = button(state.configured ? 'Sign in again' : 'Connect HoYoLAB', function () { invoke('connectAccount'); }, true); b.id = 'account-connect'; b.disabled = !!state.busy || demo(); return b; }
  function readState() {
    if (!availableBridge()) return;
    try { accept(native.getAccountState()); } catch (e) { state.error = 'Account connection status could not be read.'; render(); }
  }
  function accept(value) {
    try {
      var next = typeof value === 'string' ? JSON.parse(value) : value;
      if (!next || typeof next !== 'object' || Array.isArray(next)) return;
      var before = state.role && state.role.uid;
      state = next;
      if (!Array.isArray(state.characters)) state.characters = [];
      if (!Array.isArray(state.roles)) state.roles = [];
      if (!state.sections || typeof state.sections !== 'object') state.sections = {};
      if (before !== (state.role && state.role.uid)) { selectedCopies = Object.create(null); selectedTalents = Object.create(null); requestedDetail = ''; requestedKey = ''; expandedRoster = false; }
      render();
      document.dispatchEvent(new CustomEvent('wishkeep:account-state', { detail: demo() ? { configured: false, demo: true } : state }));
    } catch (e) { ui.toast('The latest account data could not be displayed.'); }
  }
  function fact(parent, label, value, detail) { var f = n('div', 'account-fact'); f.appendChild(n('span', '', label)); f.appendChild(n('strong', '', value)); if (detail) f.appendChild(n('small', '', detail)); parent.appendChild(f); }
  function renderOverview() {
    var mount = document.getElementById('account-overview-mount'); if (!mount) return; clear(mount);
    if (demo()) return;
    var panel = n('section', 'account-section'); panel.setAttribute('aria-label', 'Linked game account'); mount.appendChild(panel);
    if (!state.configured) {
      heading(panel, 'Your game, connected', 'disconnected');
      note(panel, 'Connect your account for automatic wish import, supported readings, owned characters and upgrade-material checks. Wish access requires the appropriate official authorization.');
      var connect = button('Connect your account', function () { ui.go('sync'); var node = document.getElementById('account-sync-mount'); if (node) node.scrollIntoView({ block: 'start' }); }, true);
      panel.appendChild(connect); return;
    }
    heading(panel, state.role && state.role.nickname || 'Your account', state.busy ? 'busy' : state.status, state.busy ? 'Refreshing' : undefined);
    note(panel, (serverNames[state.role && state.role.region] || 'Game account') + ' · ' + when(state.lastSync), true);
    var notes = state.notes || {}, grid = n('div', 'account-facts'); panel.appendChild(grid);
    var c = notes.commissions;
    fact(grid, 'Daily commissions', c && number(c.completed) && number(c.total) ? fmt(c.completed) + ' / ' + fmt(c.total) : '—', c && c.rewardClaimed === true ? 'Reward claimed' : 'From the last account reading');
    var ex = notes.expeditions;
    fact(grid, 'Expeditions ready', Array.isArray(ex) ? fmt(ex.filter(function (e) { return e && (e.status === 'Finished' || number(e.remainingSeconds) && e.remainingSeconds === 0); }).length) : '—', Array.isArray(ex) ? ex.length + ' listed expeditions' : 'Not shared in this reading');
    var realm = notes.realmCurrency;
    fact(grid, 'Realm currency', realm && number(realm.current) ? fmt(realm.current) : '—', realm && number(realm.capacity) ? 'Capacity ' + fmt(realm.capacity) : 'Not shared in this reading');
    fact(grid, 'Characters', state.characters.length || section('characters').status === 'available' ? fmt(state.characters.length) : '—', 'Owned roster, not wish results');
    var actions = n('div', 'account-actions'); panel.appendChild(actions);
    var refresh = button('Refresh account', function () { invoke('refreshAccount'); }); refresh.disabled = !!state.busy; actions.appendChild(refresh);
    actions.appendChild(button('Account details', function () { ui.go('sync'); }));
    if (state.status === 'expired' || state.status === 'partial' || state.status === 'error') note(panel, 'Some readings may be cached. Open account details for each source and its timestamp.', true);
  }
  function imageFor(name) {
    var art = root.WishkeepArt, entry = art && art.byName && art.byName[norm(name)];
    return entry && /^art\/(characters|weapons)\/[a-z0-9_-]{1,100}\.(png|webp)$/.test(entry.src) ? entry.src : null;
  }
  function roster(parent) {
    if (!state.characters.length) return;
    var details = n('details', 'account-details'); var summary = n('summary', '', 'Your characters & equipped items · ' + state.characters.length); details.appendChild(summary);
    var grid = n('div', 'account-roster'); details.appendChild(grid);
    state.characters.slice(0, expandedRoster ? 400 : 12).forEach(function (row) {
      if (!row || typeof row.name !== 'string') return;
      var card = n('button', 'account-character'); card.type = 'button'; var src = imageFor(row.name);
      if (src) { var img = n('img'); img.src = src; img.alt = ''; img.loading = 'lazy'; img.addEventListener('error', function () { img.remove(); }); card.appendChild(img); }
      card.appendChild(n('strong', '', row.name)); card.appendChild(n('small', '', 'Lv. ' + fmt(row.level)));
      if (row.weapon && row.weapon.name) card.appendChild(n('small', '', row.weapon.name + (number(row.weapon.level) ? ' · Lv. ' + row.weapon.level : '')));
      card.addEventListener('click', function () { openCharacter(row.name); }); grid.appendChild(card);
    });
    if (!expandedRoster && state.characters.length > 12) {
      var more = button('Show all characters', function () { expandedRoster = true; renderSync(); var d = document.querySelector('#account-sync-mount .account-details.account-owned'); if (d) d.open = true; }); more.classList.add('account-roster-more'); details.appendChild(more);
    }
    details.classList.add('account-owned'); note(details, 'Equipment shown here is attached to these characters. A complete unequipped backpack is not available through this connection.', true); parent.appendChild(details);
  }
  function openCharacter(name) {
    var options = root.WishPlanner && root.WishPlanner.meta && root.WishPlanner.meta.characters || [];
    var selected = options.find(function (r) { return norm(r.name) === norm(name); });
    if (!selected) { ui.toast('This character is not in the bundled calculation catalog yet.'); return; }
    ui.go('planner'); var tab = document.querySelector('.kind-tab[data-kind="character"]'); if (tab) tab.click();
    var select = document.getElementById('planner-entity'); if (select) { select.value = String(selected.id); select.dispatchEvent(new Event('change', { bubbles: true })); }
    renderPlan();
  }
  function renderSync() {
    var mount = document.getElementById('account-sync-mount'); if (!mount) return; clear(mount);
    var panel = n('section', 'account-section'); panel.setAttribute('aria-label', 'HoYoLAB account connection'); mount.appendChild(panel);
    heading(panel, 'Your game account', demo() ? 'disconnected' : state.busy ? 'busy' : state.status || 'disconnected', demo() ? 'Hidden in demo' : state.busy ? 'Working…' : undefined);
    if (demo()) { note(panel, 'Your real account, resin readings and character data stay hidden in Demo. Exit Demo to connect or refresh.'); return; }
    if (!availableBridge()) { note(panel, 'Open the latest Wishkeep Android app to sign in on HoYoLAB’s official page and connect supported account data.'); return; }
    if (state.error) panel.appendChild(n('p', 'account-error', state.error));
    if (state.status === 'choosing_role') {
      note(panel, 'Choose the Genshin server to use with this installation. An existing wish archive must belong to the same UID.');
      state.roles.slice(0, 20).forEach(function (role) {
        var b = n('button', 'account-role'); b.type = 'button'; b.appendChild(n('strong', '', role.nickname || 'Genshin account'));
        b.appendChild(n('small', '', (serverNames[role.region] || role.region) + ' · UID ' + role.uid + ' · AR ' + fmt(role.level)));
        b.disabled = !!state.busy; b.addEventListener('click', function () { invoke('selectAccountRole', [String(role.uid), String(role.region)]); }); panel.appendChild(b);
      });
    } else if (state.configured && state.role) {
      var profile = n('div', 'account-profile'); profile.appendChild(n('strong', '', state.role.nickname || 'Genshin account'));
      profile.appendChild(n('small', '', (serverNames[state.role.region] || state.role.region) + ' · UID ' + state.role.uid + ' · Adventure Rank ' + fmt(state.role.level)));
      profile.appendChild(n('small', '', when(state.lastSync))); panel.appendChild(profile);
    } else note(panel, 'Sign in on HoYoLAB’s own page. Wishkeep reads the account data the service makes available and saves an encrypted session on this phone.');
    var actions = n('div', 'account-actions'); panel.appendChild(actions); actions.appendChild(connectionButton());
    if (state.configured) {
      var refresh = button('Refresh now', function () { invoke('refreshAccount'); }); refresh.id = 'account-refresh'; refresh.disabled = !!state.busy; actions.appendChild(refresh);
      var label = n('label', 'account-toggle'); label.appendChild(n('span', '', 'Auto-refresh HoYoLAB readings'));
      var toggle = n('input'); toggle.id = 'account-auto-sync'; toggle.type = 'checkbox'; toggle.checked = state.autoSync === true; toggle.disabled = !!state.busy;
      toggle.addEventListener('change', function () { invoke('setAccountAutoSync', [toggle.checked]); }); label.appendChild(toggle); panel.appendChild(label);
      note(panel, 'This switch controls account readings. The Automatic wish import switch above controls your wish archive separately. Android, network availability and the account session affect both schedules.', true);
    }
    if (state.busy) { var cancel = button('Cancel this account check', function () { invoke('cancelAccountSync'); }); actions.appendChild(cancel); }
    var sources = n('details', 'account-details'); sources.open = state.configured === true; sources.appendChild(n('summary', '', 'What is available from the account')); panel.appendChild(sources);
    [['notes','Resin & daily activity'],['characters','Characters & equipped gear'],['calculator','Upgrade material shortages'],['wishes','Wish history'],['inventory','Full inventory & wish currency']].forEach(function (item) {
      var data = section(item[0]), row = n('div', 'account-source-row'); row.appendChild(n('strong', '', item[1])); row.appendChild(badge(data.status || 'not_synced'));
      var message = data.message || (item[0] === 'inventory' ? 'No verified complete backpack or current Primogem/Fate balance is available through this connection.' : 'Connect and refresh to check availability.');
      if (data.updatedAt > 0) message += ' ' + when(data.updatedAt) + '.';
      row.appendChild(n('p', '', message)); sources.appendChild(row);
    });
    note(sources, 'Material checks return what is still needed for a selected upgrade. “Enough” does not reveal the full stack size. The wish-import card above shows whether automatic history access is ready or needs official authorization.', true);
    if (state.configured) {
      roster(panel);
      var manage = n('div', 'account-actions'); panel.appendChild(manage);
      manage.appendChild(button('Open HoYoLAB tools', function () { invoke('openAccountTools'); }));
      var disconnect = button('Disconnect account', function () {
        if (root.confirm('Disconnect HoYoLAB and remove its saved session and cached account data? Your archived wishes and saved upgrade goals stay on this phone.')) invoke('disconnectAccount');
      }); disconnect.id = 'account-disconnect'; manage.appendChild(disconnect);
    }
    panel.appendChild(n('p', 'account-privacy', 'The sign-in page has no Wishkeep JavaScript bridge. Account credentials stay out of wish exports, phone-test reports and AI messages.'));
  }
  function plannerInput() { try { return root.WishkeepFeatures && root.WishkeepFeatures.currentInput(); } catch (e) { return null; } }
  function matchPlan(input) {
    if (!input || !input.entityId || !root.WishPlanner) return { matches: [] };
    var catalog = input.kind === 'weapon' ? root.WishPlanner.meta.weapons : root.WishPlanner.meta.characters;
    var entity = (catalog || []).find(function (e) { return String(e.id) === String(input.entityId); });
    if (!entity) return { matches: [] };
    var matches = state.characters.filter(function (character) { return input.kind === 'weapon' ? character.weapon && norm(character.weapon.name) === norm(entity.name) : norm(character.name) === norm(entity.name); });
    var selected = matches.length === 1 ? matches[0] : matches.find(function (c) { return String(c.id) === selectedCopies[input.kind + ':' + input.entityId]; });
    return { entity: entity, matches: matches, selected: selected };
  }
  function unlock() { if (root.WishkeepFeatures && root.WishkeepFeatures.clearAccountCurrent) root.WishkeepFeatures.clearAccountCurrent(); }
  function renderPlan() {
    if (renderingPlan) return;
    renderingPlan = true;
    try { renderPlanBody(); } finally { renderingPlan = false; }
  }
  function renderPlanBody() {
    var mount = document.getElementById('account-plan-mount'); if (!mount) return;
    clearTimeout(pendingTimer); pendingTimer = null; clear(mount);
    if (demo()) { unlock(); requestedKey = ''; return; }
    var panel = n('section', 'account-plan'); panel.setAttribute('aria-label', 'Account upgrade data'); mount.appendChild(panel);
    panel.appendChild(n('span', 'account-kicker', 'From your game account')); panel.appendChild(n('h2', '', 'What you still need'));
    if (!state.configured || !state.role) { unlock(); note(panel, 'Connect HoYoLAB to fill supported current levels and check material shortages using your account.'); panel.appendChild(button('Connect account', function () { ui.go('sync'); })); return; }
    var input = plannerInput(), matched = matchPlan(input);
    if (!input || input.kind === 'artifact') { unlock(); note(panel, 'Equipped artifacts are available in account records. Account shortage checks here currently support character and equipped-weapon levels. The artifact calculator below uses its stated local inputs.'); return; }
    if (!matched.entity) { unlock(); note(panel, 'Choose a named character or weapon to match it with the owned account records.'); return; }
    if (!matched.matches.length) { unlock(); note(panel, 'No matching owned record is available in the latest account data. A weapon must be equipped to a character to be listed here.'); return; }
    if (matched.matches.length > 1) {
      var label = n('label', '', 'Choose the equipped copy'); var select = n('select'); select.id = 'account-equipped-copy'; var empty = n('option', '', 'Choose its character'); empty.value = ''; select.appendChild(empty);
      matched.matches.forEach(function (c) { var option = n('option', '', c.name + ' · Lv. ' + fmt(c.weapon && c.weapon.level)); option.value = String(c.id); select.appendChild(option); });
      select.value = matched.selected ? String(matched.selected.id) : '';
      select.addEventListener('change', function () { selectedCopies[input.kind + ':' + input.entityId] = select.value; requestedKey = ''; renderPlan(); }); label.appendChild(select); panel.appendChild(label);
    }
    if (!matched.selected) { unlock(); note(panel, 'Choose which owned copy to upgrade. Its current level will come from the account.'); return; }
    var character = matched.selected, item = input.kind === 'weapon' ? character.weapon : character;
    var detail = state.characterDetail && String(state.characterDetail.avatarId) === String(character.id) ? state.characterDetail : null;
    if (input.kind === 'talent') {
      if (!detail || detail.busy || detail.status !== 'available') {
        unlock();
        note(panel, detail && detail.error ? detail.error : 'Fetching invested talent levels from the account calculator. Chronicle levels may include constellation bonuses, so those are not used as base levels.');
        if (detail && detail.error) panel.appendChild(button('Retry talent details', function () { requestedDetail = ''; state.characterDetail = null; renderPlan(); }));
        var detailKey = [state.role.uid, character.id, section('calculator').updatedAt || 0].join(':');
        var plannerPage = document.getElementById('page-planner');
        if (!state.busy && !(detail && detail.busy) && !(detail && detail.error) && requestedDetail !== detailKey && plannerPage && !plannerPage.hidden) {
          pendingTimer = setTimeout(function () {
            if (demo() || state.busy || plannerPage.hidden) return;
            requestedDetail = detailKey; lastDetailSent = root.performance.now();
            if (!invoke('loadAccountCharacter', [String(character.id)])) requestedDetail = '';
          }, requestDelay(lastDetailSent, 2200));
        }
        return;
      }
      var talents = (Array.isArray(detail.talents) ? detail.talents : []).filter(function (talent) { return talent && talent.baseLevelKnown === true && talent.maxLevel === 10 && number(talent.level) && typeof talent.name === 'string' && talent.name.trim(); });
      if (!talents.length) { unlock(); note(panel, 'HoYoLAB did not provide named, upgradeable talents that this screen can identify safely. The local talent planner remains available with clearly stated inputs.'); return; }
      var talent = talents.length === 1 ? talents[0] : talents.find(function (row) { return String(row.id) === selectedTalents[String(character.id)]; });
      var talentLabel = n('label', '', 'Talent from your account'), talentSelect = n('select'); talentSelect.id = 'account-talent';
      var emptyTalent = n('option', '', 'Choose a talent'); emptyTalent.value = ''; talentSelect.appendChild(emptyTalent);
      talents.forEach(function (row) { var option = n('option', '', row.name + ' · invested Lv. ' + row.level); option.value = String(row.id); talentSelect.appendChild(option); });
      talentSelect.value = talent ? String(talent.id) : '';
      talentSelect.addEventListener('change', function () { selectedTalents[String(character.id)] = talentSelect.value; requestedKey = ''; renderPlan(); }); talentLabel.appendChild(talentSelect); panel.appendChild(talentLabel);
      if (!talent) { unlock(); note(panel, 'Choose the talent to upgrade. Its invested level is read from your account.'); return; }
      if (input.talentCount !== 1) { unlock(); note(panel, 'Choose a talent count of 1 for an account check of this specific talent. Different talents can have different current levels.'); return; }
      item = talent;
    }
    if (!item || !number(item.level)) { unlock(); note(panel, 'HoYoLAB did not share a current level for this item.'); return; }
    var capStage = { 20: 0, 40: 1, 50: 2, 60: 3, 70: 4, 80: 5 };
    var sourceAt = input.kind === 'talent' && detail ? detail.updatedAt : section('characters').updatedAt;
    var fill = { kind: input.kind, entityId: input.entityId, fromLevel: item.level, sourceLabel: 'HoYoLAB · ' + when(sourceAt) };
    if (input.kind !== 'talent' && number(item.ascension) && Object.prototype.hasOwnProperty.call(capStage, item.level)) fill.currentAscended = item.ascension > capStage[item.level];
    if (root.WishkeepFeatures && root.WishkeepFeatures.applyAccountCurrent) root.WishkeepFeatures.applyAccountCurrent(fill);
    input = plannerInput() || input;
    note(panel, (input.kind === 'weapon' ? 'Equipped by ' + character.name + '. ' : '') + (input.kind === 'talent' ? 'Invested talent level ' : 'Current level ') + item.level + ' came from HoYoLAB. ' + when(sourceAt) + '.', true);
    if (input.toLevel > 90) { note(panel, 'The account material route is verified through level 90. The local breakthrough plan below covers supported higher milestones.'); return; }
    if (input.toLevel <= item.level) { note(panel, 'This item already meets the selected level target. Choose a higher target to check its materials.'); return; }
    if (input.targetAscended && Object.prototype.hasOwnProperty.call(capStage, input.toLevel)) { note(panel, 'An additional ascension at the exact target cap is not verified by this account route. Choose a level above that cap, or use the local cap-aware plan below.'); return; }
    var stamp = section('calculator').updatedAt || section('characters').updatedAt || 0;
    var key = ['p', state.role.uid, state.role.region, input.kind, character.id, item.id, input.toLevel, stamp].join(':');
    var request = { requestKey: key, kind: input.kind, avatarId: String(character.id), toLevel: input.toLevel };
    if (input.kind === 'weapon') request.weaponId = String(item.id);
    if (input.kind === 'talent') request.talentId = String(item.id);
    var result = state.accountPlan && state.accountPlan.requestKey === key ? state.accountPlan : null;
    if (result && result.status === 'available' && !result.busy && Array.isArray(result.materials)) {
      panel.appendChild(badge('available', 'Account material check'));
      note(panel, when(result.updatedAt) + ' · ' + (result.source || 'HoYoLAB calculator') + '. Uses the account level and chosen target; local entered inventory below is separate.', true);
      result.materials.slice(0, 300).forEach(function (material) {
        if (!material || !number(material.required) || !number(material.missing) || material.missing > material.required) return;
        var row = n('div', 'account-material-row' + (material.missing === 0 ? ' enough' : '')); row.appendChild(n('strong', '', material.name));
        row.appendChild(n('span', '', material.missing === 0 ? 'Enough' : fmt(material.missing)));
        row.appendChild(n('small', '', fmt(material.required) + ' required · ' + (material.missing === 0 ? 'Enough for this plan; full stack size not returned.' : fmt(material.missing) + ' still needed after account inventory.')));
        var farm = (root.WishPlanner.meta.farmMaterials || []).find(function (f) { return norm(f.name) === norm(material.name); });
        if (farm && material.missing > 0) { var remind = n('button', 'text-button', 'Remind me to farm'); remind.type = 'button'; remind.addEventListener('click', function () { if (invoke('updateReminders', [JSON.stringify({ action: 'farm', material: farm, enabled: true })])) ui.go('reminders'); }); row.appendChild(remind); }
        panel.appendChild(row);
      });
      var again = button('Refresh material check', function () { requestedKey = ''; state.accountPlan = null; renderPlan(); }); panel.appendChild(again);
    } else if (result && result.error || requestedKey === key && !state.busy && state.error && !result) {
      panel.appendChild(n('p', 'account-error', result && result.error || state.error));
      panel.appendChild(button('Retry account check', function () { requestedKey = ''; state.accountPlan = null; renderPlan(); }));
    } else note(panel, state.busy || result && result.busy ? 'Checking the account… The result will appear here.' : 'The account material check will run automatically for this selected upgrade.');
    var page = document.getElementById('page-planner');
    if (!state.busy && !(result && result.busy) && !result && requestedKey !== key && page && !page.hidden) {
      pendingTimer = setTimeout(function () {
        pendingTimer = null;
        if (demo() || page.hidden || !state.configured || state.busy) return;
        requestedKey = key; lastPlanSent = root.performance.now();
        if (!invoke('calculateAccountPlan', [JSON.stringify(request)])) requestedKey = '';
      }, requestDelay(lastPlanSent, 5200));
    }
  }
  function render() { renderOverview(); renderSync(); renderPlan(); }
  root.onNativeAccountState = accept;
  root.WishAccount = { snapshot: function () { return demo() ? { configured: false, demo: true } : state; }, refresh: readState };
  document.addEventListener('wishkeep:plan', renderPlan);
  document.addEventListener('wishkeep:navigate', function () { renderPlan(); });
  document.addEventListener('wishkeep:state', function () { render(); });
  document.addEventListener('visibilitychange', function () { if (document.hidden) { clearTimeout(pendingTimer); pendingTimer = null; } });
  readState(); render();
}(window));
