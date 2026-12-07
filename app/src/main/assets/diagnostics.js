(function () {
  'use strict';
  var $ = function (id) { return document.getElementById(id); };
  var ui = window.WishkeepUI;
  var bridge = window.WishKeep;
  var starting = false;
  var probing = false;
  var probeGeneration = 0;
  var activeImageCancels = [];
  var localError = '';
  var diagnostic = { schemaVersion: 1, appVersion: '', generatedAt: 0, finishedAt: 0, hasRun: false, busy: false, error: '', device: {}, checks: [], notification: { postedAt: 0, confirmedAt: 0, openedAt: 0, confirmationMethod: 'none' } };
  var renderedChecks = '';
  var renderedDevice = '';
  var statuses = ['pass', 'fail', 'info', 'not_tested'];
  var statusLabels = { pass: 'Passed', fail: 'Needs attention', info: 'Information', not_tested: 'Not tested' };
  var bridgeMethods = ['getDiagnosticsState', 'runDiagnostics', 'sendTestNotification', 'confirmTestNotification', 'copyDiagnosticsReport', 'exportDiagnosticsReport'];

  function node(tag, cls, value) { var element = document.createElement(tag); if (cls) element.className = cls; if (value !== undefined) element.textContent = String(value); return element; }
  function clear(element) { while (element.firstChild) element.removeChild(element.firstChild); }
  function text(id, value) { $(id).textContent = String(value); }
  function demo() { return !bridge || Boolean(ui && ui.isDemo()); }
  function available(method) { return bridge && typeof bridge[method] === 'function'; }
  function supported() { return bridgeMethods.every(available); }
  function bundledVersion() {
    var metadata = document.querySelectorAll('meta[name="wishkeep-version"]');
    var version = metadata.length === 1 ? metadata[0].getAttribute('content') : '';
    return /^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)$/.test(version || '') ? version : '';
  }
  function badge(id, status, label) { $(id).className = 'diagnostics-badge ' + status; text(id, label); }
  function timeLabel(value) { var date = new Date(Number(value)); return Number(value) > 0 && Number.isFinite(date.getTime()) ? date.toLocaleString([], { month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit' }) : ''; }
  function safeState(value) {
    if (!value || typeof value !== 'object') throw new Error('Unsupported diagnostic state.');
    return { schemaVersion: Number(value.schemaVersion), appVersion: String(value.appVersion || ''), generatedAt: Number(value.generatedAt) || 0, finishedAt: Number(value.finishedAt) || 0, hasRun: value.hasRun === true, busy: value.busy === true, error: String(value.error || ''), device: value.device && typeof value.device === 'object' ? value.device : {}, checks: Array.isArray(value.checks) ? value.checks.slice(0, 64).filter(function (check) { return check && typeof check.id === 'string'; }).map(function (check) { return { id: check.id, label: String(check.label || check.id), status: statuses.indexOf(check.status) >= 0 ? check.status : 'not_tested', detail: String(check.detail || '') }; }) : [], notification: Object.assign({ postedAt: 0, confirmedAt: 0, openedAt: 0, confirmationMethod: 'none' }, value.notification && typeof value.notification === 'object' ? value.notification : {}) };
  }
  function render() {
    var preview = demo();
    var busy = probing || starting || diagnostic.busy;
    var hasRun = !preview && diagnostic.hasRun;
    var checks = hasRun ? diagnostic.checks : [];
    var failed = checks.filter(function (check) { return check.status === 'fail'; }).length;
    var passed = checks.filter(function (check) { return check.status === 'pass'; }).length;
    $('diagnostics-demo-notice').hidden = !preview;
    $('diagnostics-unavailable').hidden = preview || supported();
    $('diagnostics-run').disabled = preview || busy || !supported();
    $('diagnostics-run').classList.toggle('diagnostics-run-active', busy);
    $('diagnostics-run').querySelector('span').textContent = busy ? 'Running phone checks…' : 'Run phone checks';
    badge('diagnostics-summary', busy ? 'busy' : !hasRun ? 'not_tested' : failed ? 'fail' : 'info', busy ? 'Running' : !hasRun ? 'Not run' : failed ? failed + ' need attention' : passed + ' passed');
    text('diagnostics-run-time', !hasRun ? 'No phone test has been run yet.' : busy ? 'Checking this installed copy. Keep the app open.' : 'Last run ' + (timeLabel(diagnostic.finishedAt || diagnostic.generatedAt) || 'time unavailable') + '. Information and untested items are listed separately.');
    var error = preview ? '' : localError || diagnostic.error;
    $('diagnostics-error').hidden = !error; text('diagnostics-error', error);
    $('diagnostics-empty').hidden = hasRun;
    $('diagnostics-checks').hidden = !checks.length;
    var signature = JSON.stringify(checks);
    if (signature !== renderedChecks) {
      renderedChecks = signature; clear($('diagnostics-checks'));
      checks.forEach(function (check) {
        var row = node('article', 'diagnostics-check'); row.setAttribute('role', 'listitem'); row.dataset.checkId = check.id;
        row.appendChild(node('h3', '', check.label)); row.appendChild(node('span', 'diagnostics-badge ' + check.status, statusLabels[check.status])); row.appendChild(node('p', '', check.detail)); $('diagnostics-checks').appendChild(row);
      });
    }
    var notification = hasRun ? diagnostic.notification : { postedAt: 0, confirmedAt: 0, openedAt: 0 };
    var posted = Number(notification.postedAt) > 0;
    var confirmed = Number(notification.confirmedAt) > 0;
    var opened = Number(notification.openedAt) > 0;
    if (confirmed) {
      var manual = notification.confirmationMethod === 'manual';
      badge('diagnostics-notification-badge', 'pass', manual ? 'You confirmed it' : 'Confirmed from notification');
      text('diagnostics-notification-detail', manual ? 'You marked the notification as seen. This is your confirmation, separate from the automatic checks.' : 'Android returned through this test notification. The report records the notification interaction separately from posting.');
    } else if (opened) {
      badge('diagnostics-notification-badge', 'info', 'Opened from notification'); text('diagnostics-notification-detail', 'The app opened from the test notification. You can also confirm below that you saw it.');
    } else if (posted) {
      badge('diagnostics-notification-badge', 'info', 'Posted · not confirmed'); text('diagnostics-notification-detail', 'The app requested a test notification. Open your notification shade and confirm below only if you can see it.');
    } else {
      badge('diagnostics-notification-badge', 'not_tested', 'Not tested'); text('diagnostics-notification-detail', hasRun ? 'Send a test notification to check whether it appears on this phone.' : 'Run the phone checks before sending a test notification.');
    }
    $('diagnostics-send-notification').disabled = preview || busy || !hasRun || !available('sendTestNotification');
    $('diagnostics-confirm-notification').disabled = preview || busy || !hasRun || !posted || confirmed || !available('confirmTestNotification');
    $('diagnostics-permission').disabled = preview || busy || !available('requestReminderPermission');
    $('diagnostics-copy').disabled = preview || busy || !hasRun || !available('copyDiagnosticsReport');
    $('diagnostics-export').disabled = preview || busy || !hasRun || !available('exportDiagnosticsReport');
    renderDevice(hasRun ? diagnostic.device : {}, hasRun);
  }
  function renderDevice(device, show) {
    $('diagnostics-device').hidden = !show;
    var fields = show ? [['App', diagnostic.appVersion || 'Unavailable'], ['Phone', [device.manufacturer, device.model].filter(Boolean).join(' ') || 'Unavailable'], ['Android', String(device.androidRelease || 'Unavailable') + (device.api ? ' · API ' + device.api : '')], ['WebView', device.webViewVersion || 'Unavailable']] : [];
    var signature = JSON.stringify(fields); if (signature === renderedDevice) return;
    renderedDevice = signature; clear($('diagnostics-device'));
    fields.forEach(function (field) { $('diagnostics-device').appendChild(node('dt', '', field[0])); $('diagnostics-device').appendChild(node('dd', '', field[1])); });
  }
  function refresh() {
    if (!available('getDiagnosticsState')) { render(); return; }
    try { window.onNativeDiagnosticsState(bridge.getDiagnosticsState()); }
    catch (_) { localError = 'Could not read the saved diagnostic report. Reopen Wishkeep and try again.'; render(); }
  }
  async function collectChecks() {
    var checks = [];
    function check(id, ready, assertion) {
      var status = 'not_tested';
      if (ready) { try { status = assertion() === true ? 'pass' : 'fail'; } catch (_) { status = 'fail'; } }
      checks.push({ id: id, status: status });
    }
    check('frontend.modules', true, function () { return Boolean(window.WishPlanner && typeof window.WishPlanner.calculate === 'function' && window.WishJourney && typeof window.WishJourney.budget === 'function' && typeof window.WishJourney.today === 'function' && ui && typeof ui.go === 'function' && ['onNativeState', 'onNativeAiState', 'onNativeReminderState', 'onNativePlannerState', 'onNativeJourneyState'].every(function (name) { return typeof window[name] === 'function'; })); });
    check('frontend.planner_character', Boolean(window.WishPlanner && typeof window.WishPlanner.calculate === 'function'), function () {
      var entry = window.WishPlanner.meta.characters.find(function (character) { return character.name === 'Venti'; });
      if (!entry) return false;
      var result = window.WishPlanner.calculate({ kind: 'character', entityId: entry.id, rarity: 5, fromLevel: 1, toLevel: 90, currentExp: 0, currentAscended: false, targetAscended: false, owned: {} });
      return result.exp === 8362650 && result.mora === 2093400 && result.remainingExp === 8362650;
    });
    check('frontend.planner_artifact', Boolean(window.WishPlanner && typeof window.WishPlanner.calculate === 'function'), function () { var result = window.WishPlanner.calculate({ kind: 'artifact', rarity: 5, fromLevel: 0, toLevel: 20, currentExp: 0, owned: {} }); return result.exp === 270475 && result.remainingExp === 270475; });
    check('frontend.journey_budget', Boolean(window.WishJourney && typeof window.WishJourney.budget === 'function'), function () { var result = window.WishJourney.budget({ banner: '301', primogems: 1601, intertwined: 3, acquaint: 97 }, { historyMayHaveGaps: false, banners: [{ key: '301', known5: true, pity5: 58, cap5: 90 }] }); return result.saved === 13 && result.remainder === 1 && result.reliable === true && result.untilLimit === 32 && result.shortfall === 19; });
    check('frontend.journey_resin', Boolean(window.WishJourney && typeof window.WishJourney.today === 'function'), function () { var now = 1700000000000; var result = window.WishJourney.today({ server: 'asia', materials: [], resin: { current: 40, recordedAt: now - 80 * 60000 } }, now); return result.estimated === 50 && result.fullAt === now + 1200 * 60000 && result.clockChanged === false; });
    check('frontend.dom', true, function () { var required = ['page-overview', 'page-history', 'page-planner', 'page-assistant', 'page-reminders', 'page-sync', 'page-diagnostics', 'pity-number', 'history-list', 'planner-form', 'ai-chat-form', 'resin-form', 'journey-dashboard', 'diagnostics-run', 'diagnostics-copy']; var all = Array.from(document.querySelectorAll('[id]')).map(function (element) { return element.id; }); return required.every(function (id) { return Boolean($(id)); }) && document.querySelectorAll('.bottom-nav .nav-item').length === 5 && new Set(all).size === all.length; });
    var width = Number(window.innerWidth), height = Number(window.innerHeight);
    var overflow = document.documentElement.scrollWidth > width + 1;
    check('frontend.viewport', width > 0 && height > 0, function () { return !overflow && $('page-diagnostics').hidden === false; });
    check('frontend.bridge_roundtrip', available('getDiagnosticsState'), function () { var version = bundledVersion(); var value = JSON.parse(bridge.getDiagnosticsState()); return Boolean(version) && value && value.schemaVersion === 1 && value.appVersion === version && supported(); });
    var imageChecks = await Promise.all([probeImage('frontend.character_image', 'characters', 'Venti'), probeImage('frontend.weapon_image', 'weapons', 'Aquila Favonia')]);
    return { schemaVersion: 1, checks: checks.concat(imageChecks), viewport: { width: Math.min(10000, Math.max(1, Math.round(width) || 1)), height: Math.min(10000, Math.max(1, Math.round(height) || 1)), overflow: overflow } };
  }
  function probeImage(id, category, name) {
    return new Promise(function (resolve) {
      var catalog = window.WishPlanner && window.WishPlanner.meta && window.WishPlanner.meta[category];
      var entry = Array.isArray(catalog) && catalog.find(function (item) { return item.name === name; });
      var art = entry && window.WishkeepArt && window.WishkeepArt[category] && window.WishkeepArt[category][entry.id];
      if (!art || typeof art.src !== 'string' || !/^art\/(characters|weapons)\/[A-Za-z0-9_-]+\.(png|webp)$/.test(art.src)) { resolve({ id: id, status: 'fail' }); return; }
      var picture = new Image(); var finished = false; var timeout;
      function done(status) {
        if (finished) return; finished = true; clearTimeout(timeout); picture.onload = null; picture.onerror = null; picture.removeAttribute('src');
        var index = activeImageCancels.indexOf(cancel); if (index >= 0) activeImageCancels.splice(index, 1);
        resolve({ id: id, status: status });
      }
      function cancel() { done('not_tested'); }
      activeImageCancels.push(cancel);
      picture.onload = function () { done(picture.naturalWidth > 0 && picture.naturalHeight > 0 ? 'pass' : 'fail'); };
      picture.onerror = function () { done('fail'); };
      timeout = setTimeout(function () { done('fail'); }, 3000);
      picture.src = art.src;
    });
  }
  function cancelPendingProbes() {
    if (!probing) return;
    probeGeneration += 1; probing = false;
    activeImageCancels.slice().forEach(function (cancel) { cancel(); });
    render();
  }
  function invoke(method) {
    if (demo() || diagnostic.busy || starting || probing || !available(method)) return;
    localError = '';
    try { bridge[method](); }
    catch (_) { localError = 'Could not complete that phone test action. Reopen Wishkeep and try again.'; }
    render();
  }
  $('open-diagnostics').addEventListener('click', function () { ui.go('diagnostics'); });
  $('diagnostics-back').addEventListener('click', function () { ui.go('sync'); });
  $('diagnostics-run').addEventListener('click', function () {
    if (demo() || diagnostic.busy || starting || probing || !supported()) return;
    probing = true; localError = ''; var generation = ++probeGeneration; render();
    collectChecks().then(function (payload) {
      if (generation !== probeGeneration || !probing || demo() || $('page-diagnostics').hidden) return;
      probing = false; starting = true; render();
      try { bridge.runDiagnostics(JSON.stringify(payload)); }
      catch (_) { starting = false; localError = 'Could not start the phone checks. Reopen Wishkeep and try again.'; render(); }
    }).catch(function () { if (generation !== probeGeneration) return; probing = false; starting = false; localError = 'Could not finish the local checks. Reopen Wishkeep and try again.'; render(); });
  });
  $('diagnostics-send-notification').addEventListener('click', function () { if (diagnostic.hasRun) invoke('sendTestNotification'); });
  $('diagnostics-confirm-notification').addEventListener('click', function () { if (diagnostic.hasRun && Number(diagnostic.notification.postedAt) > 0 && !Number(diagnostic.notification.confirmedAt)) invoke('confirmTestNotification'); });
  $('diagnostics-copy').addEventListener('click', function () { if (diagnostic.hasRun) invoke('copyDiagnosticsReport'); });
  $('diagnostics-export').addEventListener('click', function () { if (diagnostic.hasRun) invoke('exportDiagnosticsReport'); });
  $('diagnostics-permission').addEventListener('click', function () { invoke('requestReminderPermission'); });
  window.onNativeDiagnosticsState = function (input) {
    try { diagnostic = safeState(typeof input === 'string' ? JSON.parse(input) : input); starting = false; localError = ''; render(); }
    catch (_) { starting = false; localError = 'Could not display the phone test results. Reopen Wishkeep and try again.'; render(); }
  };
  document.addEventListener('wishkeep:state', function () { if (demo()) cancelPendingProbes(); render(); });
  document.addEventListener('wishkeep:navigate', function (event) { if (event.detail && event.detail.page === 'diagnostics') refresh(); else cancelPendingProbes(); });
  document.addEventListener('wishkeep:reminder-state', function () { if (!$('page-diagnostics').hidden) refresh(); });
  refresh();
})();
