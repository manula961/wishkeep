(function (root) {
  'use strict';
  var COST = 160;
  var DAY = 86400000;
  var POOLS = { '301': { name: 'Character Event', fate: 'intertwined', cap: 90 }, '302': { name: 'Weapon Event', fate: 'intertwined', cap: 80 }, '200': { name: 'Standard', fate: 'acquaint', cap: 90 }, '500': { name: 'Chronicled Wish', fate: 'intertwined', cap: 90 } };
  function validWallet(value) {
    if (!value || typeof value !== 'object' || typeof value.banner !== 'string' || !Object.prototype.hasOwnProperty.call(POOLS, value.banner)) throw new Error('Choose a supported wish banner.');
    var clean = { banner: value.banner };
    ['primogems', 'intertwined', 'acquaint'].forEach(function (key) {
      var maximum = key === 'primogems' ? 999999999 : 999999;
      if (!Number.isSafeInteger(value[key]) || value[key] < 0 || value[key] > maximum) throw new Error('Use whole balances: up to 999,999,999 Primogems and 999,999 of either Fate.');
      clean[key] = value[key];
    });
    return clean;
  }
  function budget(input, history) {
    var wallet = validWallet(input), pool = POOLS[wallet.banner];
    var converted = Math.floor(wallet.primogems / COST), remainder = wallet.primogems % COST;
    var saved = converted + wallet[pool.fate];
    var banners = history && Array.isArray(history.banners) ? history.banners : [];
    var banner = banners.find(function (row) { return row && String(row.key) === wallet.banner; });
    var reliable = Boolean(banner && banner.known5 === true && history.historyMayHaveGaps === false
      && Number.isSafeInteger(banner.pity5) && banner.pity5 >= 0 && banner.pity5 < pool.cap && banner.cap5 === pool.cap);
    var remaining = reliable ? pool.cap - banner.pity5 : null;
    return { pool: pool.name, fate: pool.fate, fates: wallet[pool.fate], converted: converted, remainder: remainder, saved: saved,
      reliable: reliable, pity: reliable ? banner.pity5 : null, cap: pool.cap, untilLimit: remaining,
      shortfall: reliable ? Math.max(0, remaining - saved) : null,
      primogemGap: reliable ? Math.max(0, (remaining - wallet[pool.fate]) * COST - wallet.primogems) : null };
  }
  function today(input, now) {
    var state = input && typeof input === 'object' ? input : {}, resin = state.resin || {};
    var accountSource = resin.source === 'hoyolab' || resin.source === 'hoyolab_disconnected';
    var capacity = accountSource && Number.isSafeInteger(resin.capacity) && resin.capacity > 0 && resin.capacity <= 10000 ? resin.capacity : 200;
    var recorded = Number.isSafeInteger(resin.recordedAt) && resin.recordedAt > 0 && Number.isSafeInteger(resin.current)
      && resin.current >= 0 && resin.current <= (accountSource ? 999999 : capacity);
    var interval = 480000;
    var fullAt = recorded ? accountSource ? Number.isSafeInteger(resin.fullAt) && resin.fullAt > 0 ? resin.fullAt : null : resin.recordedAt + (capacity - resin.current) * interval : null;
    var estimated = null;
    if (recorded) {
      if (!accountSource) estimated = Math.min(capacity, resin.current + Math.floor(Math.max(0, now - resin.recordedAt) / interval));
      else if (resin.current >= capacity || now < resin.recordedAt) estimated = resin.current;
      else if (fullAt !== null) estimated = Math.max(resin.current, Math.min(capacity, capacity - Math.ceil(Math.max(0, fullAt - now) / interval)));
      else estimated = Number.isSafeInteger(resin.estimated) && resin.estimated >= resin.current && resin.estimated <= capacity ? resin.estimated : resin.current;
    }
    var offsets = { asia: 8, europe: 1, america: -5, tw: 8 };
    var server = Object.prototype.hasOwnProperty.call(offsets, state.server) ? state.server : null;
    var gameDay = null, resetAt = null;
    if (server) {
      var shifted = now + (offsets[server] - 4) * 3600000;
      gameDay = new Date(shifted).getUTCDay() || 7;
      resetAt = (Math.floor(shifted / DAY) + 1) * DAY - (offsets[server] - 4) * 3600000;
    }
    var chosen = (Array.isArray(state.materials) ? state.materials : []).filter(function (material) { return material && material.enabled === true; });
    var available = chosen.filter(function (material) { return Array.isArray(material.days) && material.days.indexOf(gameDay) !== -1; });
    return { recorded: recorded, estimated: estimated, fullAt: fullAt, capacity: capacity, accountSource: accountSource, disconnected: resin.source === 'hoyolab_disconnected', sourceStatus: String(resin.sourceStatus || ''), clockChanged: recorded && now < resin.recordedAt,
      server: server, gameDay: gameDay, resetAt: resetAt, chosen: chosen, available: available };
  }
  var api = { budget: budget, today: today, validWallet: validWallet, primogemsPerWish: COST };
  if (typeof module === 'object' && module.exports) module.exports = api;
  if (!root || !root.document) return;
  root.WishJourney = api;
  var document = root.document, ui = root.WishkeepUI;
  var intro = document.querySelector('#page-overview .page-intro');
  if (!intro || document.getElementById('journey-dashboard')) return;
  var native = root.WishKeep;
  var stored = { wallet: { primogems: 0, intertwined: 0, acquaint: 0, banner: '301' }, updatedAt: 0, error: '' };
  var draft = Object.assign({}, stored.wallet), demoDraft = { primogems: 1600, intertwined: 3, acquaint: 2, banner: '301' };
  var dirty = false, saving = false, formError = '', reminder = {}, lastMode;
  function demo() { return !native || Boolean(ui && ui.isDemo()); }
  function n(tag, cls, value) { var element = document.createElement(tag); if (cls) element.className = cls; if (value !== undefined) element.textContent = value; return element; }
  function id(element, name) { element.id = name; return element; }
  function clear(element) { while (element.firstChild) element.removeChild(element.firstChild); }
  function fmt(value) { return Number(value).toLocaleString('en-US'); }
  function go(page) { if (ui) ui.go(page); }
  function toast(value) { if (ui) ui.toast(value); }
  function spanDuration(milliseconds) {
    var minutes = Math.max(0, Math.ceil(milliseconds / 60000)), hours = Math.floor(minutes / 60);
    return hours ? hours + 'h ' + (minutes % 60) + 'm' : minutes + 'm';
  }
  var dashboard = id(n('div', 'journey-dashboard'), 'journey-dashboard');
  var journalAnchor = document.getElementById('pity-confidence') || intro;
  journalAnchor.parentNode.insertBefore(dashboard, journalAnchor.nextSibling);
  var card = n('section', 'journey-today'); card.setAttribute('aria-labelledby', 'journey-today-title'); dashboard.appendChild(card);
  var head = n('div', 'journey-heading'); head.appendChild(id(n('h2', '', 'Today in Teyvat'), 'journey-today-title'));
  var dayLabel = id(n('span', 'journey-day'), 'journey-server-day'); head.appendChild(dayLabel); card.appendChild(head);
  var grid = n('div', 'journey-today-grid'); card.appendChild(grid);
  var resinCell = n('button', 'journey-tile'); resinCell.type = 'button'; resinCell.addEventListener('click', function () { go('reminders'); });
  resinCell.appendChild(id(n('span', 'journey-kicker', 'ESTIMATED RESIN'), 'journey-resin-label'));
  var resinNumber = id(n('strong', 'journey-resin-number'), 'journey-resin'); resinCell.appendChild(resinNumber);
  var resinNote = id(n('small'), 'journey-resin-note'); resinCell.appendChild(resinNote); grid.appendChild(resinCell);
  var farmingCell = n('button', 'journey-tile'); farmingCell.type = 'button'; farmingCell.addEventListener('click', function () { go('reminders'); });
  farmingCell.appendChild(n('span', 'journey-kicker', 'FARM TODAY'));
  var farmNumber = id(n('strong'), 'journey-farm-count'); farmingCell.appendChild(farmNumber);
  var farmNames = id(n('small'), 'journey-farm-names'); farmingCell.appendChild(farmNames); grid.appendChild(farmingCell);
  var footer = n('div', 'journey-today-footer'); var resetLabel = id(n('span'), 'journey-reset'); footer.appendChild(resetLabel);
  var manage = n('button', 'journey-link', 'Manage →'); manage.type = 'button'; manage.addEventListener('click', function () { go('reminders'); }); footer.appendChild(manage); card.appendChild(footer);
  var walletPanel = id(n('details', 'journey-wallet'), 'journey-wallet'); dashboard.appendChild(walletPanel);
  var summary = n('summary', 'journey-wallet-summary'); walletPanel.appendChild(summary);
  var summaryCopy = n('span'); summaryCopy.appendChild(id(n('span', 'journey-kicker', 'WISH CURRENCY'), 'journey-wallet-label'));
  var savedLabel = id(n('strong'), 'journey-saved'); summaryCopy.appendChild(savedLabel); summary.appendChild(summaryCopy);
  var editLabel = n('span', 'journey-edit', 'Edit wallet +'); summary.appendChild(editLabel);
  var form = id(n('form', 'journey-wallet-form'), 'journey-wallet-form'); walletPanel.appendChild(form);
  form.appendChild(n('p', 'journey-help', 'Enter your balances manually. This wallet does not sync from the game.'));
  var fields = n('div', 'journey-wallet-fields'), inputs = {}; form.appendChild(fields);
  [['primogems', 'Primogems'], ['intertwined', 'Intertwined Fates'], ['acquaint', 'Acquaint Fates']].forEach(function (pair) {
    var label = n('label', 'journey-field'); label.appendChild(n('span', '', pair[1]));
    var input = id(n('input'), 'journey-' + pair[0]); input.type = 'text'; input.inputMode = 'numeric'; input.pattern = '[0-9]*'; input.autocomplete = 'off'; input.maxLength = pair[0] === 'primogems' ? 9 : 6;
    inputs[pair[0]] = input; label.appendChild(input); fields.appendChild(label);
  });
  var poolLabel = n('label', 'journey-field journey-pool'); poolLabel.appendChild(n('span', '', 'Plan for this banner'));
  var poolSelect = id(n('select'), 'journey-banner'); Object.keys(POOLS).forEach(function (key) { var option = n('option', '', POOLS[key].name); option.value = key; poolSelect.appendChild(option); }); poolLabel.appendChild(poolSelect); form.appendChild(poolLabel);
  var breakdown = id(n('p', 'journey-breakdown'), 'journey-breakdown'); form.appendChild(breakdown);
  var gap = id(n('div', 'journey-gap'), 'journey-gap'); gap.setAttribute('aria-live', 'polite'); form.appendChild(gap);
  form.appendChild(n('p', 'journey-help', 'A 5★ limit does not guarantee the featured item. Primogems are a shared balance: changing banner does not create extra wishes.'));
  var status = id(n('p', 'journey-save-status'), 'journey-wallet-status'); status.setAttribute('role', 'status'); form.appendChild(status);
  var save = id(n('button', 'button secondary wide', 'Save wallet'), 'journey-save'); save.type = 'submit'; form.appendChild(save);
  var error = id(n('p', 'journey-error'), 'journey-wallet-error'); error.setAttribute('role', 'alert'); form.appendChild(error);
  var facts = n('details', 'journey-math'); var factsSummary = n('summary', '', 'How this is calculated'); facts.appendChild(factsSummary);
  facts.appendChild(n('p', '', 'Whole wishes = floor(Primogems ÷ 160) + the matching Fates. Character, weapon and Chronicled banners use Intertwined Fates; Standard uses Acquaint Fates. Leftover Primogems are retained. The gap uses your imported pity only when the counter is known and the archive has no detected gaps. Wishes after your last import are not included.'));
  var source = n('a', '', 'Currency conversion source'); source.href = 'https://www.ftc.gov/system/files/ftc_gov/pdf/cognosphere_complaint.pdf#page=16'; source.target = '_blank'; source.rel = 'noopener noreferrer';
  source.addEventListener('click', function (event) { if (native && typeof native.openSource === 'function') { event.preventDefault(); native.openSource(source.href); } }); facts.appendChild(source); form.appendChild(facts);
  function history() { return !demo() && ui ? ui.snapshot() || {} : {}; }
  function renderToday() {
    if (demo()) {
      document.getElementById('journey-resin-label').textContent = 'ESTIMATED RESIN';
      dayLabel.textContent = 'PREVIEW'; resinNumber.textContent = 'Not set'; resinNote.textContent = 'Add your reading in Reminders';
      farmNumber.textContent = 'Your route'; farmNames.textContent = 'Choose the materials you need'; resetLabel.textContent = 'Manual readings · local reminders'; return;
    }
    var value = today(reminder, Date.now()), serverNames = { asia: 'Asia', europe: 'Europe', america: 'America', tw: 'TW / HK / MO' };
    dayLabel.textContent = value.server ? serverNames[value.server] + ' · ' + ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'][value.gameDay - 1] : 'SET UP';
    resinNumber.textContent = value.recorded ? value.estimated + ' / ' + value.capacity : 'Not set';
    document.getElementById('journey-resin-label').textContent = value.disconnected ? 'CACHED HOYOLAB RESIN' : value.accountSource ? 'HOYOLAB RESIN ESTIMATE' : 'ESTIMATED RESIN';
    resinNote.textContent = !value.recorded ? 'Connect your account or add a reading' : value.disconnected ? 'Account disconnected · last reading only' : value.clockChanged ? 'Clock changed · refresh your reading' : value.accountSource && ['stale', 'expired', 'error'].indexOf(value.sourceStatus) >= 0 ? 'Account reading needs a refresh' : value.estimated > value.capacity ? 'Above natural capacity · refresh after spending' : value.estimated >= value.capacity ? value.accountSource ? 'Estimated full · refresh after spending' : 'At estimated capacity · update after spending' : value.fullAt ? 'Estimated full in ' + spanDuration(value.fullAt - Date.now()) : 'Last account reading · recovery time unavailable';
    farmNumber.textContent = value.available.length ? value.available.length + ' material' + (value.available.length === 1 ? '' : 's') : value.chosen.length ? 'Rest or explore' : 'Choose a goal';
    farmNames.textContent = value.available.length ? value.available.slice(0, 2).map(function (item) { return String(item.name || 'Material'); }).join(' · ') + (value.available.length > 2 ? ' +' + (value.available.length - 2) : '') : value.chosen.length ? 'Your selected domains reopen another day' : 'Add materials in Reminders';
    resetLabel.textContent = value.resetAt ? 'Server reset in ' + spanDuration(value.resetAt - Date.now()) : 'Choose your server in Reminders';
  }
  function fillInputs() { var value = demo() ? demoDraft : draft; Object.keys(inputs).forEach(function (key) { inputs[key].value = String(value[key]); }); poolSelect.value = value.banner; }
  function renderBudget() {
    var preview = demo(), value = preview ? demoDraft : draft, result = budget(value, history());
    var hasWallet = preview || dirty || stored.updatedAt > 0;
    document.getElementById('journey-wallet-label').textContent = preview ? 'DEMO WALLET' : hasWallet ? 'MANUAL WALLET' : 'WISH CURRENCY';
    savedLabel.textContent = hasWallet ? fmt(result.saved) + ' wishes · ' + result.pool : 'Balance not available';
    editLabel.textContent = walletPanel.open ? 'Close −' : 'Edit wallet +';
    breakdown.textContent = !hasWallet ? 'Current Primogem and Fate balances are not shared by this account connection.' : fmt(result.fates) + ' ' + (result.fate === 'acquaint' ? 'Acquaint' : 'Intertwined') + ' Fates + ' + fmt(result.converted) + ' from Primogems · ' + result.remainder + ' Primogems left over.';
    clear(gap);
    if (!hasWallet) {
      gap.appendChild(n('strong', '', 'Balance not available'));
      gap.appendChild(n('span', '', 'HoYoLAB does not share current Primogem and Fate balances through this connection. Enter a manual wallet to calculate a wish budget.'));
    } else if (result.reliable) {
      gap.appendChild(n('strong', '', result.shortfall === 0 ? 'Enough saved for the next 5★ limit' : fmt(result.shortfall) + ' more ' + (result.shortfall === 1 ? 'wish' : 'wishes') + ' to cover the 5★ limit'));
      gap.appendChild(n('span', '', result.untilLimit + ' wishes at most from imported pity ' + result.pity + ' / ' + result.cap + '.' + (result.primogemGap ? ' With no extra Fates, the remaining equivalent is ' + fmt(result.primogemGap) + ' Primogems.' : '')));
    } else {
      gap.appendChild(n('strong', '', '5★ gap unavailable'));
      gap.appendChild(n('span', '', preview ? 'Preview wallet only. Your saved account data is hidden here.' : 'A reliable imported pity counter is needed. Missing wishes or an unknown starting counter keep this estimate hidden.'));
    }
    status.textContent = preview ? 'Preview wallet · edits are not saved' : saving ? 'Saving…' : dirty ? 'Unsaved calculation' : stored.updatedAt ? 'Saved on this device · ' + new Date(stored.updatedAt).toLocaleDateString() : 'No wallet saved yet';
    save.disabled = preview || saving || Boolean(formError) || !native || typeof native.saveJourneyState !== 'function';
    error.textContent = formError || (!preview ? stored.error : '') || ''; error.hidden = !error.textContent;
  }
  function readForm() {
    var value = { banner: poolSelect.value };
    Object.keys(inputs).forEach(function (key) { var input = inputs[key].value.trim(); if (!/^\d*$/.test(input)) throw new Error('Enter whole, non-negative balances using digits only.'); value[key] = input === '' ? 0 : Number(input); });
    return validWallet(value);
  }
  function changed() {
    try { var value = readForm(); if (demo()) demoDraft = value; else { draft = value; dirty = true; } formError = ''; }
    catch (invalid) { formError = invalid.message; }
    renderBudget();
  }
  Object.keys(inputs).forEach(function (key) { inputs[key].addEventListener('input', changed); }); poolSelect.addEventListener('change', changed);
  walletPanel.addEventListener('toggle', function () { editLabel.textContent = walletPanel.open ? 'Close −' : 'Edit wallet +'; });
  form.addEventListener('submit', function (event) {
    event.preventDefault(); if (demo() || saving || !native || typeof native.saveJourneyState !== 'function') return;
    try { draft = readForm(); formError = ''; saving = true; renderBudget(); native.saveJourneyState(JSON.stringify(draft)); }
    catch (invalid) { saving = false; formError = 'The wallet could not be saved. Check the balances and try again.'; renderBudget(); }
  });
  root.onNativeJourneyState = function (input) {
    try {
      var value = typeof input === 'string' ? JSON.parse(input) : input, clean = validWallet(value.wallet);
      stored = { wallet: clean, updatedAt: Number(value.updatedAt) || 0, error: String(value.error || '') };
      if ((!dirty || saving) && !stored.error) { draft = Object.assign({}, clean); dirty = false; if (!demo()) fillInputs(); }
      saving = false; renderBudget();
    } catch (invalid) { saving = false; formError = 'The saved wallet could not be displayed. Reopen the app.'; renderBudget(); }
  };
  function refreshNative() {
    if (demo() || !native) return;
    try { if (typeof native.getReminderState === 'function') reminder = JSON.parse(native.getReminderState()); } catch (ignored) { }
    try { if (typeof native.getJourneyState === 'function') root.onNativeJourneyState(native.getJourneyState()); } catch (ignored) { }
  }
  function refresh() {
    var mode = demo(); if (mode !== lastMode) { lastMode = mode; formError = ''; refreshNative(); fillInputs(); }
    renderToday(); renderBudget();
  }
  document.addEventListener('wishkeep:state', refresh);
  document.addEventListener('wishkeep:reminder-state', function (event) { reminder = event.detail && event.detail.state || event.detail || {}; renderToday(); });
  document.addEventListener('wishkeep:navigate', function (event) { if (event.detail && event.detail.page === 'overview') { refreshNative(); refresh(); } });
  document.addEventListener('visibilitychange', function () { if (!document.hidden) { refreshNative(); refresh(); } });
  root.setInterval(function () { if (!document.hidden && !document.getElementById('page-overview').hidden) renderToday(); }, 60000);
  refresh();
})(typeof window === 'object' ? window : null);
