(function () {
  'use strict';
  var $ = function (id) { return document.getElementById(id); };
  var native = typeof window.WishKeep !== 'undefined';
  var actual = emptyState();
  var linkedAccount = {};
  var sample = null;
  var demo = !native;
  var selectedBanner = '301';
  var activePage = 'overview';
  var historyLimit = 50;
  var toastTimer = null;
  var confirmAction = null;
  var dialogReturnFocus = null;
  var lastTotal = null;
  var bannerLabels = { '301': 'Character Event', '302': 'Weapon Event', '200': 'Standard', '500': 'Chronicled', '100': 'Beginners’ Wish' };
  var shortLabels = { '301': 'Character', '302': 'Weapon', '200': 'Standard', '500': 'Chronicled', '100': 'Beginner' };
  var bannerIcons = { '301': 'person', '302': 'sword', '200': 'star', '500': 'book', '100': 'sparkles' };
  var integer = function (value) { var n = Number(value); return Number.isFinite(n) ? Math.max(0, Math.floor(n)) : 0; };
  var formatNumber = function (value) { return integer(value).toLocaleString('en-US'); };
  function emptyState() {
    return { uid: '', total: 0, fiveStars: 0, fourStars: 0, lastSync: 0, hasConnection: false, autoSync: true, connectionStatus: 'disconnected', statusMessage: '', busy: false, progress: '', banners: [
      { key: '301', title: 'Character Event', cap5: 90 }, { key: '302', title: 'Weapon Event', cap5: 80 }, { key: '200', title: 'Standard', cap5: 90 }, { key: '500', title: 'Chronicled', cap5: 90 }, { key: '100', title: 'Beginners’ Wish', cap5: 0 }
    ].map(function (b) { return Object.assign({ total: 0, fiveStars: 0, fourStars: 0, pity5: 0, pity4: 0, known5: false, known4: false }, b); }), wishes: [], historyTruncated: false, historyMayHaveGaps: false };
  }
  function state() { return demo ? getSample() : actual; }
  function wishImport() {
    if (demo) return null;
    var value = linkedAccount && linkedAccount.wishImport;
    if (!value || typeof value !== 'object' || Array.isArray(value) || ['paused', 'waiting', 'importing', 'ready', 'sign_in_required', 'error'].indexOf(value.status) < 0) return null;
    return {
      status: value.status, source: ['account', 'history_link', 'none'].indexOf(value.source) >= 0 ? value.source : 'none',
      automatic: value.automatic === true, canRenew: value.canRenew === true, needsSignIn: value.needsSignIn === true, busy: value.busy === true,
      lastSync: Number.isSafeInteger(value.lastSync) && value.lastSync > 0 && value.lastSync < 4102444800000 ? value.lastSync : 0,
      nextCheckAt: Number.isSafeInteger(value.nextCheckAt) && value.nextCheckAt > 0 && value.nextCheckAt < 4102444800000 ? value.nextCheckAt : 0,
      message: typeof value.message === 'string' ? value.message.slice(0, 1500) : ''
    };
  }
  function accountBridge() { return native && typeof window.WishKeep.getAccountState === 'function'; }
  function checkWishes() {
    if (demo) { showToast('Exit demo to refresh your own wishes.'); return; }
    if (!state().hasConnection && !linkedAccount.configured) { go('sync'); return; }
    invoke(native && typeof window.WishKeep.refreshWishHistory === 'function' ? 'refreshWishHistory' : 'sync');
  }
  function authorizeWishes() {
    if (demo) { showToast('Exit demo to authorize your own wish history.'); return; }
    invoke(native && typeof window.WishKeep.connectWishAccount === 'function' ? 'connectWishAccount' : 'connectAccount');
  }
  function cleanState(input) {
    var base = emptyState();
    if (!input || typeof input !== 'object') return base;
    Object.keys(base).forEach(function (key) { if (input[key] !== undefined && key !== 'banners' && key !== 'wishes') base[key] = input[key]; });
    if (Array.isArray(input.banners) && input.banners.length) base.banners = input.banners.filter(function (b) { return b && b.key !== undefined; }).map(function (b) { return Object.assign({}, b, { key: String(b.key) }); });
    if (Array.isArray(input.wishes)) base.wishes = input.wishes.filter(function (w) { return w && typeof w === 'object'; });
    return base;
  }
  function icon(name) {
    var svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
    svg.setAttribute('class', 'icon'); svg.setAttribute('aria-hidden', 'true');
    var use = document.createElementNS('http://www.w3.org/2000/svg', 'use'); use.setAttribute('href', '#i-' + name); svg.appendChild(use); return svg;
  }
  function element(tag, cls, text) { var node = document.createElement(tag); if (cls) node.className = cls; if (text !== undefined) node.textContent = text; return node; }
  function replace(node, children) { while (node.firstChild) node.removeChild(node.firstChild); children.forEach(function (child) { node.appendChild(child); }); }
  function text(id, value) { $(id).textContent = value; }
  function normalizedBanner(value) { return String(value) === '400' ? '301' : String(value); }
  function bannerName(value) { var key = normalizedBanner(value); return bannerLabels[key] || 'Banner ' + key; }
  function showToast(message, duration) { text('toast', String(message || 'Something went wrong. Please try again.')); $('toast').hidden = false; clearTimeout(toastTimer); toastTimer = setTimeout(function () { $('toast').hidden = true; }, duration || 5500); }
  function scrollIntoView(target, options) {
    if (!target || typeof target.scrollIntoView !== 'function') return;
    var settings = Object.assign({ behavior: 'smooth' }, options || {});
    if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) settings.behavior = 'auto';
    target.scrollIntoView(settings);
  }
  function invoke(method, arg) {
    if (demo) { showToast('Exit demo to connect and manage your own history.'); return; }
    if (!native || typeof window.WishKeep[method] !== 'function') { showToast('Open Wishkeep on Android to use this feature.'); return; }
    if ((actual.busy || wishImport() && wishImport().busy) && method !== 'openGuide' && !(method === 'setAutoSync' && arg === false)) { showToast('Please wait for the current operation to finish.'); return; }
    try { if (arg === undefined) window.WishKeep[method](); else window.WishKeep[method](arg); }
    catch (error) { showToast('Could not start that action. Please try again.'); }
  }
  function go(page) {
    if (['overview', 'history', 'planner', 'assistant', 'reminders', 'sync', 'diagnostics', 'toolbox'].indexOf(page) < 0) return;
    var changed = activePage !== page;
    activePage = page;
    ['overview', 'history', 'planner', 'assistant', 'reminders', 'sync', 'diagnostics', 'toolbox'].forEach(function (name) { $('page-' + name).hidden = name !== page; });
    document.querySelectorAll('.nav-item').forEach(function (button) { var active = button.dataset.page === page || page === 'reminders' && button.dataset.page === 'planner' || page === 'diagnostics' && button.dataset.page === 'sync' || page === 'toolbox' && button.dataset.page === 'overview'; button.classList.toggle('active', active); if (active) button.setAttribute('aria-current', 'page'); else button.removeAttribute('aria-current'); });
    if (page === 'history') renderHistory();
    if (changed) window.scrollTo(0, 0);
    document.dispatchEvent(new CustomEvent('wishkeep:navigate', { detail: { page: page } }));
  }
  function setDemo(value) {
    demo = value;
    selectedBanner = '301'; historyLimit = 50; lastTotal = null;
    $('history-url').value = ''; $('history-search').value = ''; $('history-rarity').value = 'all';
    render(); go('overview');
    if (value) showToast('Demo preview. These sample wishes are separate from your account.', 4500);
  }
  function render() {
    if (!demo && window.WishAccount && typeof window.WishAccount.snapshot === 'function') {
      var latestAccount = window.WishAccount.snapshot();
      if (latestAccount && typeof latestAccount === 'object' && !latestAccount.demo) linkedAccount = latestAccount;
    }
    var s = state();
    var automatic = wishImport();
    var busy = !demo && Boolean(s.busy || automatic && automatic.busy);
    $('demo-bar').hidden = !demo; $('sync-demo-notice').hidden = !demo; $('busy-bar').hidden = !busy;
    text('busy-message', s.progress || 'Refreshing wishes…');
    $('header-sync').classList.toggle('is-syncing', busy);
    $('header-sync').disabled = busy;
    var status = busy ? 'busy' : automatic ? automatic.status === 'sign_in_required' ? 'expired' : automatic.status === 'paused' ? 'disconnected' : automatic.status : String(s.connectionStatus || 'disconnected');
    var statusText = demo ? 'Sample account' : busy ? 'Importing wishes' : automatic ? ({ paused: 'Wish import paused', waiting: 'Waiting to import', importing: 'Importing wishes', ready: 'Automatic wish import', sign_in_required: 'Wish authorization needed', error: 'Wish import needs attention' })[automatic.status] : status === 'ready' ? 'History connected' : status === 'expired' ? 'Wish access needs renewal' : status === 'error' ? 'Refresh needs attention' : 'Not connected';
    $('overview-status').className = 'status-pill ' + (demo ? 'ready' : status);
    replace($('overview-status'), [element('i'), document.createTextNode(statusText)]);
    text('overview-uid', s.uid ? (demo ? 'DEMO UID ' : 'UID ') + String(s.uid) : 'GENSHIN IMPACT');
    text('total-wishes', formatNumber(s.total)); text('total-five', formatNumber(s.fiveStars)); text('total-four', formatNumber(s.fourStars));
    $('connect-invite').hidden = demo || Boolean(s.hasConnection) || linkedAccount.configured === true;
    $('try-demo').hidden = demo || integer(s.total) > 0;
    $('nav-attention').hidden = demo || ['expired', 'error'].indexOf(status) < 0;
    renderBanners(s); renderPity(s); renderRecent(s); renderConnection(s);
    renderHistoryOptions(s);
    if (activePage === 'history') renderHistory();
    var locked = demo || busy;
    ['sync-now', 'connect-submit', 'auto-sync-toggle', 'import-file', 'export-file', 'disconnect', 'clear-data'].forEach(function (id) { $(id).disabled = locked; });
    $('history-url').disabled = locked;
    $('sync-now').disabled = locked || !s.hasConnection && linkedAccount.configured !== true;
    $('disconnect').disabled = locked || !s.hasConnection;
    $('export-file').disabled = locked || !integer(s.total);
    $('clear-data').disabled = locked || (!integer(s.total) && !s.hasConnection);
    $('auto-sync-toggle').checked = Boolean(s.autoSync);
    $('auto-sync-toggle').disabled = demo || busy && !s.autoSync;
    renderAutomaticControls(s, locked);
    if (lastTotal !== null && !demo && integer(s.total) > lastTotal && !busy) showToast((integer(s.total) - lastTotal) + ' new wishes saved.');
    if (!busy) lastTotal = integer(s.total);
    document.dispatchEvent(new CustomEvent('wishkeep:state', { detail: { state: demo ? getSample() : actual, demo: demo } }));
  }
  function renderBanners(s) {
    if (!s.banners.some(function (b) { return b.key === selectedBanner; })) selectedBanner = s.banners.length ? s.banners[0].key : '301';
    replace($('banner-tabs'), s.banners.map(function (b, index) {
      var button = element('button', 'banner-tab' + (b.key === selectedBanner ? ' active' : ''));
      button.setAttribute('role', 'tab'); button.setAttribute('aria-selected', String(b.key === selectedBanner));
      button.id = 'wish-banner-tab-' + index;
      button.tabIndex = b.key === selectedBanner ? 0 : -1;
      button.setAttribute('aria-controls', 'pity-card');
      if (b.key === selectedBanner) $('pity-card').setAttribute('aria-labelledby', button.id);
      var visibleLabel = shortLabels[b.key] || b.title || bannerName(b.key);
      var fullLabel = b.title || bannerName(b.key);
      button.setAttribute('aria-label', visibleLabel === fullLabel ? fullLabel : visibleLabel + ' · ' + fullLabel);
      button.appendChild(icon(bannerIcons[b.key] || 'star')); button.appendChild(document.createTextNode(visibleLabel));
      button.addEventListener('click', function () { selectedBanner = b.key; renderBanners(state()); renderPity(state()); var selected = $('banner-tabs').querySelector('.active'); if (selected) { selected.focus({ preventScroll: true }); if (selected.scrollIntoView) selected.scrollIntoView({ behavior: window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth', block: 'nearest', inline: 'nearest' }); } });
      return button;
    }));
  }
  function renderPity(s) {
    var b = s.banners.find(function (item) { return item.key === selectedBanner; }) || emptyState().banners[0];
    var hasWishes = integer(b.total) > 0;
    var cap = integer(b.cap5);
    var count = integer(b.pity5);
    var known = Boolean(b.known5);
    var gaps = Boolean(s.historyMayHaveGaps);
    text('pity-banner-title', b.title || bannerName(b.key));
    text('pity-tag', b.key === '301' ? 'SHARED PITY' : b.key === '500' ? 'SEPARATE PITY' : b.key === '100' ? 'NOVICE BANNER' : 'WISH HISTORY');
    var numberParts = [];
    if (hasWishes && (gaps || !known)) numberParts.push(element('span', 'lower-bound', gaps ? '≈' : '≥'));
    numberParts.push(document.createTextNode(hasWishes ? String(count) : '—'));
    replace($('pity-number'), numberParts);
    text('pity-label', gaps && hasWishes ? 'PITY FROM SAVED RECORDS' : 'CURRENT 5★ PITY');
    text('pity-denominator', !hasWishes ? 'Your story starts here' : gaps ? 'history may be incomplete' : cap ? 'of ' + cap + ' maximum pity' : 'wishes since last 5★');
    var fill = hasWishes && cap ? Math.min(count / cap, 1) : 0;
    $('ring-fill').style.strokeDashoffset = String(559.203 * (1 - fill));
    if (!hasWishes) text('pity-caption', 'Import this banner’s history to see progress');
    else if (gaps) text('pity-caption', 'Check game history for exact pity');
    else if (!known) text('pity-caption', 'At least ' + count + ' wishes · older history unknown');
    else if (cap && count <= cap) text('pity-caption', 'At most ' + (cap - count) + ' more wishes to a 5★');
    else text('pity-caption', 'Your saved wishes since the last 5★');
    text('four-pity', !hasWishes ? '—' : (gaps ? '≈' : b.known4 ? '' : '≥') + integer(b.pity4));
    text('banner-total', formatNumber(b.total));
    var note = !hasWishes ? 'Pity is based on imported history. Missing older wishes can make it a lower bound.' : !known ? '≥ means “at least.” No earlier 5★ appears in your saved history, so your actual pity may be higher.' : b.key === '301' ? 'Character Event and Character Event-2 share this counter. Featured guarantees are not inferred.' : b.key === '500' ? 'Chronicled pity is separate. This counter does not track a selected path or Fate Points.' : b.key === '302' ? 'Weapon pity is separate. This counter does not track Epitomized Path or Fate Points.' : 'Calculated from saved wish records. “4★+” includes both 4★ and 5★ pulls.';
    if (gaps && hasWishes) note = 'Your saved history may contain gaps. These counts use recorded wishes; actual in-game pity may differ.';
    else if (hasWishes && cap && count >= cap) note = 'This count reaches the expected limit. Missing records or changes to banner rules may affect it; check your game history.';
    text('pity-confidence', note);
  }
  function dateLabel(value, includeTime) {
    var raw = String(value || '');
    var match = /^(\d{4})-(\d{2})-(\d{2})(?:[ T](\d{2}):(\d{2}))?/.exec(raw);
    if (!match) return raw.slice(0, 25) || 'Date unknown';
    var months = ['Jan','Feb','Mar','Apr','May','Jun','Jul','Aug','Sep','Oct','Nov','Dec'];
    var month = months[integer(match[2]) - 1] || match[2];
    return Number(match[3]) + ' ' + month + (includeTime ? ' ' + match[1] : '');
  }
  function wishRow(w, archive) {
    var rank = Math.min(5, Math.max(3, integer(w.rank)));
    var row = element('article', 'wish-row');
    var avatar = element('div', 'wish-avatar rank-' + rank);
    var weapon = String(w.itemType || '').toLowerCase().indexOf('weapon') >= 0 || rank === 3;
    avatar.appendChild(icon(weapon ? 'sword' : 'person')); avatar.setAttribute('aria-hidden', 'true');
    if (window.WishkeepImages) window.WishkeepImages.decorateWish(avatar, w.name);
    var info = element('div', 'wish-info');
    info.appendChild(element('div', 'wish-name', String(w.name || 'Unknown item')));
    var detail = element('div', 'wish-detail'); detail.appendChild(element('span', '', bannerName(w.banner)));
    if (!archive) { detail.appendChild(element('span', 'dot', '·')); detail.appendChild(element('span', '', weapon ? 'Weapon' : String(w.itemType || 'Character'))); }
    info.appendChild(detail);
    var meta = element('div', 'wish-meta');
    var stars = element('div', 'wish-rarity rank-' + rank, '★'.repeat(rank)); stars.setAttribute('role', 'img'); stars.setAttribute('aria-label', rank + ' stars'); meta.appendChild(stars);
    meta.appendChild(element('div', 'wish-date', dateLabel(w.time, archive)));
    row.appendChild(avatar); row.appendChild(info); row.appendChild(meta); return row;
  }
  function emptyBlock(title, description, heading) { var node = element('div', 'empty-state'); node.appendChild(icon('sparkles')); node.appendChild(element(heading || 'h3', '', title)); node.appendChild(element('p', '', description)); return node; }
  function renderRecent(s) { replace($('recent-list'), s.wishes.length ? s.wishes.slice(0, 4).map(function (w) { return wishRow(w, false); }) : [emptyBlock('A new page awaits', 'Connect your wish-history link or import a backup to start your journal.')]); }
  function renderHistoryOptions(s) {
    var previous = $('history-banner').value;
    var options = [element('option', '', 'All banners')]; options[0].value = 'all';
    s.banners.forEach(function (b) { var option = element('option', '', b.title || bannerName(b.key)); option.value = b.key; options.push(option); });
    replace($('history-banner'), options);
    $('history-banner').value = options.some(function (o) { return o.value === previous; }) ? previous : 'all';
  }
  function renderHistory() {
    var s = state();
    var query = $('history-search').value.trim().toLowerCase(); var banner = $('history-banner').value; var rarity = $('history-rarity').value;
    var matches = s.wishes.filter(function (w) { return (banner === 'all' || normalizedBanner(w.banner) === banner) && (rarity === 'all' || String(w.rank) === rarity) && (!query || String(w.name || '').toLowerCase().indexOf(query) >= 0); });
    text('history-count', formatNumber(matches.length) + (matches.length === 1 ? ' wish' : ' wishes') + ((query || banner !== 'all' || rarity !== 'all') ? ' found' : ' in view'));
    replace($('history-list'), matches.length ? matches.slice(0, historyLimit).map(function (w) { return wishRow(w, true); }) : [emptyBlock(s.wishes.length ? 'No wishes match' : 'Your archive starts here', s.wishes.length ? 'Try another name, rarity, or banner.' : 'Imported wishes will appear here, ready to search and filter.', 'h2')]);
    $('history-more').hidden = matches.length <= historyLimit;
    text('history-more', 'Show ' + Math.min(50, matches.length - historyLimit) + ' more wishes');
    $('history-limit').hidden = !s.historyTruncated;
  }
  function formatSyncTime(value) {
    var ms = Number(value); if (!Number.isFinite(ms) || ms <= 0) return 'Not yet';
    var d = new Date(ms); if (isNaN(d.getTime())) return 'Not yet';
    return d.toLocaleDateString(undefined, { month: 'short', day: 'numeric' }) + ' · ' + d.toLocaleTimeString(undefined, { hour: '2-digit', minute: '2-digit' });
  }
  function renderConnection(s) {
    var status = String(s.connectionStatus || 'disconnected');
    var automatic = wishImport();
    var titles = { paused: 'Automatic import is paused', waiting: 'Waiting for the next import', importing: 'Importing your wishes…', ready: 'Your wishes update automatically', sign_in_required: linkedAccount.configured ? 'Authorize wish-history access' : 'Connect once. Keep your wishes.', error: 'Wish import needs attention' };
    text('connection-title', demo ? 'Sample connection' : automatic ? titles[automatic.status] : !s.autoSync ? 'Automatic import is paused' : status === 'expired' ? 'Wish access needs renewal' : status === 'error' ? 'Import needs attention' : s.hasConnection ? 'Automatic wish import is ready' : 'Connect once. Keep your wishes.');
    text('connection-account', s.uid ? (demo ? 'Demo UID ' : 'Genshin UID ') + String(s.uid) : s.hasConnection ? 'Wish access saved on this phone' : 'Your archive stays on this phone');
    $('connection-dot').className = 'connection-dot ' + (automatic ? automatic.status === 'ready' ? 'ready' : automatic.status === 'sign_in_required' ? 'expired' : automatic.status === 'importing' ? 'busy' : automatic.status : status);
    var message = demo ? 'This is a preview of a connected account. Your own data will stay separate from these sample wishes.' : automatic && automatic.message || s.statusMessage || (s.hasConnection ? 'Wishkeep checks for new published wishes automatically while access remains valid.' : 'Authorize wish-history access on the official sign-in page. Available records import automatically after authorization; no repeated manual import is needed while access remains valid.');
    text('connection-message', message);
    text('last-sync', formatSyncTime(automatic ? automatic.lastSync : s.lastSync));
    var source = automatic && automatic.source === 'account' ? 'Source: linked account authorization' : automatic && automatic.source === 'history_link' || !automatic && s.hasConnection ? 'Source: saved game-history link' : '';
    text('auto-wish-source', demo ? '' : source); $('auto-wish-source').hidden = demo || !source;
    text('auto-wish-next', automatic && automatic.nextCheckAt && automatic.automatic && automatic.status !== 'paused' ? 'Eligible for another check from ' + formatSyncTime(automatic.nextCheckAt) + '. Android may run it later.' : '');
    $('auto-wish-next').hidden = demo || !$('auto-wish-next').textContent;
    text('auto-wish-explanation', automatic && automatic.canRenew ? 'Wishkeep can renew temporary wish access using this linked session. It checks when the app opens and in the background when due. Android and the game’s history-publication delay affect timing.' : 'After wish access is available, Wishkeep imports automatically when due. A saved history link can be reused until it expires. Session verification or a fresh authorization may still be required.');
    text('link-heading', s.hasConnection ? 'Replace the fallback link' : 'History-link fallback');
    $('connect-submit').querySelector('span').textContent = s.hasConnection ? 'Update link & import' : 'Connect & import wishes';
  }
  function renderAutomaticControls(s, locked) {
    var automatic = wishImport(), authorization = accountBridge() && (!linkedAccount.configured && !s.hasConnection || automatic && (automatic.needsSignIn || automatic.status === 'sign_in_required'));
    $('auto-wish-authorize').hidden = demo || !authorization;
    $('auto-wish-authorize').disabled = locked || linkedAccount.busy === true;
    text('auto-wish-authorize', linkedAccount.configured ? 'Authorize wish access' : 'Connect account for automatic import');
    $('auto-wish-enable').hidden = demo || !(automatic ? automatic.status === 'paused' : s.autoSync === false);
    $('auto-wish-enable').disabled = locked;
    if (demo) $('auto-wish-explanation').textContent = 'Demo does not import wishes, authorize an account, or change your saved automatic-import preference.';
    $('auto-wish-boundary').hidden = demo;
    if (!accountBridge()) $('history-link-fallback').open = true;
  }
  function openDialog(title, message, actionLabel, action, destructive) {
    dialogReturnFocus = document.activeElement;
    text('dialog-title', title); text('dialog-message', message); text('dialog-confirm', actionLabel || 'Got it');
    $('dialog-confirm').classList.toggle('danger', Boolean(destructive));
    $('dialog-cancel').hidden = !action;
    confirmAction = action || null;
    $('dialog-backdrop').hidden = false; document.body.classList.add('modal-open');
    (action ? $('dialog-cancel') : $('dialog-confirm')).focus();
  }
  function closeDialog() { $('dialog-backdrop').hidden = true; document.body.classList.remove('modal-open'); confirmAction = null; if (dialogReturnFocus && dialogReturnFocus.focus) dialogReturnFocus.focus(); }
  function guide() {
    if (native && !demo) { invoke('openGuide'); return; }
    openDialog('Automatic wish import', 'Connect your account and authorize wish-history access on the official sign-in page. Wishkeep imports published records and checks again when due. A UID alone or a basic HoYoLAB session does not always provide wish access.\n\nA game-generated history URL is an optional fallback. Connect it once and leave automatic import enabled; a fresh authorization is needed when that access expires.\n\nAndroid controls background timing. New wishes may take time to appear in the game history.', 'Got it');
  }
  function getSample() {
    if (sample) return sample;
    sample = emptyState();
    sample.uid = '800123456'; sample.hasConnection = true; sample.connectionStatus = 'ready'; sample.lastSync = Date.now() - 360000;
    var configs = [{ key: '301', total: 688, pity: 58, interval: 72, cap: 90 }, { key: '302', total: 220, pity: 22, interval: 64, cap: 80 }, { key: '200', total: 240, pity: 19, interval: 76, cap: 90 }, { key: '500', total: 80, pity: 8, interval: 68, cap: 90 }, { key: '100', total: 20, pity: 20, interval: 90, cap: 0 }];
    var fiveNames = ['Kaedehara Kazuha', 'Furina', 'Nahida', 'Kamisato Ayato', 'Raiden Shogun', 'Diluc'];
    var fourNames = ['Fischl', 'Xingqiu', 'The Stringless', 'Bennett', 'Sacrificial Sword', 'Sucrose', 'Favonius Lance'];
    var threeNames = ['Cool Steel', 'Slingshot', 'Harbinger of Dawn', 'Debate Club', 'Magic Guide'];
    var newest = Date.UTC(2026, 11, 5, 15, 36, 0);
    var wishes = []; var uidCounter = 0;
    sample.banners = configs.map(function (config, ci) {
      var list = [];
      for (var i = 0; i < config.total; i++) {
        var rank = i >= config.pity && (i - config.pity) % config.interval === 0 ? 5 : i % 8 === 6 ? 4 : 3;
        var name = rank === 5 ? (config.key === '302' ? 'Skyward Harp' : fiveNames[(Math.floor(i / config.interval) + ci) % fiveNames.length]) : rank === 4 ? fourNames[(Math.floor(i / 8) + ci) % fourNames.length] : threeNames[(i + ci) % threeNames.length];
        var character = rank === 5 && config.key !== '302' || rank === 4 && ['Fischl', 'Xingqiu', 'Bennett', 'Sucrose'].indexOf(name) >= 0;
        var stamp = new Date(newest - ((i * 5 + ci * 17) * 3600000));
        var w = { id: 'demo-' + (++uidCounter), name: name, rank: rank, time: stamp.toISOString().slice(0, 19).replace('T', ' '), banner: config.key, itemType: character ? 'Character' : 'Weapon' };
        wishes.push(w); list.push(w);
      }
      var last5 = list.findIndex(function (w) { return w.rank === 5; }); var last4 = list.findIndex(function (w) { return w.rank >= 4; });
      return { key: config.key, title: bannerLabels[config.key], total: list.length, fiveStars: list.filter(function (w) { return w.rank === 5; }).length, fourStars: list.filter(function (w) { return w.rank === 4; }).length, pity5: last5 < 0 ? list.length : last5, pity4: last4 < 0 ? list.length : last4, known5: last5 >= 0, known4: last4 >= 0, cap5: config.cap };
    });
    wishes.sort(function (a, b) { return b.time.localeCompare(a.time); });
    sample.total = wishes.length; sample.fiveStars = wishes.filter(function (w) { return w.rank === 5; }).length; sample.fourStars = wishes.filter(function (w) { return w.rank === 4; }).length;
    sample.wishes = wishes.slice(0, 1000); sample.historyTruncated = wishes.length > 1000;
    return sample;
  }

  document.querySelectorAll('[role="tablist"]').forEach(function (list) {
    list.addEventListener('keydown', function (event) {
      if (event.altKey || event.ctrlKey || event.metaKey || ['ArrowLeft', 'ArrowRight', 'Home', 'End'].indexOf(event.key) < 0) return;
      var tabs = Array.from(list.querySelectorAll('[role="tab"]'));
      var index = tabs.indexOf(event.target);
      if (index < 0 || !tabs.length) return;
      event.preventDefault();
      var next = event.key === 'Home' ? 0 : event.key === 'End' ? tabs.length - 1 : (index + (event.key === 'ArrowRight' ? 1 : -1) + tabs.length) % tabs.length;
      tabs[next].click();
      var active = list.querySelector('[role="tab"][aria-selected="true"]');
      if (active) active.focus({ preventScroll: true });
    });
  });
  document.querySelectorAll('.nav-item').forEach(function (button) { button.addEventListener('click', function () { go(button.dataset.page); }); });
  $('brand-home').addEventListener('click', function () { go('overview'); });
  $('invite-connect').addEventListener('click', function () { go('sync'); });
  $('view-all').addEventListener('click', function () { go('history'); });
  $('try-demo').addEventListener('click', function () { setDemo(true); });
  $('exit-demo').addEventListener('click', function () { setDemo(false); });
  $('header-sync').addEventListener('click', checkWishes);
  $('sync-now').addEventListener('click', checkWishes);
  $('auto-wish-authorize').addEventListener('click', authorizeWishes);
  $('auto-wish-enable').addEventListener('click', function () { invoke('setAutoSync', true); });
  $('auto-sync-toggle').addEventListener('change', function () { var next = $('auto-sync-toggle').checked; invoke('setAutoSync', next); if (!native || demo) $('auto-sync-toggle').checked = Boolean(state().autoSync); });
  $('connect-form').addEventListener('submit', function (event) {
    event.preventDefault();
    var value = $('history-url').value.trim();
    if (!value) { showToast('Paste a fresh Genshin wish-history link first.'); $('history-url').focus(); return; }
    if (value.length > 32768 || !/^https:\/\//i.test(value) || !/[?&]authkey=/.test(value)) { showToast('Use the complete HTTPS wish-history URL containing authkey.'); return; }
    invoke('connect', value);
    if (native && !demo && !actual.busy) $('history-url').value = '';
  });
  $('get-link-help').addEventListener('click', guide);
  $('import-file').addEventListener('click', function () { invoke('importFile'); });
  $('export-file').addEventListener('click', function () { invoke('exportFile'); });
  $('disconnect').addEventListener('click', function () { openDialog('Disconnect wish access?', 'This removes the saved history authorization and pauses automatic wish import. Your archived wishes stay on this phone. Resume automatic import deliberately when you want to reconnect.', 'Disconnect', function () { invoke('disconnect'); }, false); });
  $('clear-data').addEventListener('click', function () { openDialog('Erase wish history?', 'This permanently deletes the wish archive and saved history link from this device. Export a backup first to keep your wishes. AI conversations and reminders have separate controls.', 'Erase wish history', function () { invoke('clearData'); }, true); });
  $('privacy-note').addEventListener('click', function () { openDialog('Your history, on your device', 'Wishkeep stores imported wishes locally and protects the history link with Android’s encrypted key storage. The app connects directly to the supported wish-history service.\n\nBackup files contain your wish history and UID, but never your connection link. Keep those backups somewhere private.\n\nYour history link is sensitive. Do not post or share it publicly.', 'Got it'); });
  ['history-banner', 'history-rarity'].forEach(function (id) { $(id).addEventListener('change', function () { historyLimit = 50; renderHistory(); }); });
  $('history-search').addEventListener('input', function () { historyLimit = 50; renderHistory(); });
  $('history-more').addEventListener('click', function () { historyLimit += 50; renderHistory(); });
  $('dialog-cancel').addEventListener('click', closeDialog);
  $('dialog-confirm').addEventListener('click', function () { var action = confirmAction; closeDialog(); if (action) action(); });
  $('dialog-backdrop').addEventListener('click', function (event) { if (event.target === $('dialog-backdrop')) closeDialog(); });
  document.addEventListener('keydown', function (event) {
    if ($('dialog-backdrop').hidden) return;
    if (event.key === 'Escape') { event.preventDefault(); closeDialog(); }
    if (event.key === 'Tab') { var first = $('dialog-cancel').hidden ? $('dialog-confirm') : $('dialog-cancel'); var last = $('dialog-confirm'); if (event.shiftKey && document.activeElement === first) { event.preventDefault(); last.focus(); } else if (!event.shiftKey && document.activeElement === last) { event.preventDefault(); first.focus(); } }
  });
  window.onNativeState = function (input) { try { actual = cleanState(typeof input === 'string' ? JSON.parse(input) : input); if (!demo) render(); else document.dispatchEvent(new CustomEvent('wishkeep:state', { detail: { state: demo ? getSample() : actual, demo: demo } })); } catch (error) { showToast('Could not display the latest account state.'); } };
  window.onNativeError = function (message) { actual.busy = false; if (!demo) { render(); showToast(String(message), 8000); } };
  window.onSharedUrl = function (url) { if (demo) setDemo(false); go('sync'); $('history-link-fallback').open = true; $('history-url').value = String(url || ''); showToast('History link received. Tap Connect & import wishes to continue.'); };
  window.onNativeBack = function () { if (!$('dialog-backdrop').hidden) { closeDialog(); return true; } if (activePage !== 'overview') { go('overview'); return true; } if (demo && native) { setDemo(false); return true; } return false; };
  window.WishkeepUI = { go: go, toast: showToast, isDemo: function () { return demo; }, snapshot: function () { return actual; }, confirm: openDialog, scrollIntoView: scrollIntoView };
  document.addEventListener('wishkeep:account-state', function (event) { linkedAccount = event.detail && typeof event.detail === 'object' && !Array.isArray(event.detail) && !event.detail.demo ? event.detail : {}; render(); });
  if (native) { try { actual = cleanState(JSON.parse(window.WishKeep.getState())); } catch (error) { actual = emptyState(); } }
  render();
})();
