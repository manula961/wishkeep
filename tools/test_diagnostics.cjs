const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const http = require('node:http');
const { chromium } = require('playwright-core');

(async () => {
  const assets = path.resolve(__dirname, '../app/src/main/assets');
  const indexHtml = fs.readFileSync(path.join(assets, 'index.html'), 'utf8');
  const versionTags = Array.from(indexHtml.matchAll(/<meta\b[^>]*\bname\s*=\s*["']wishkeep-version["'][^>]*>/gi));
  assert.equal(versionTags.length, 1, 'The packaged page must declare exactly one release version');
  const versionContent = versionTags[0][0].match(/\bcontent\s*=\s*(["'])(.*?)\1/i);
  const releaseVersion = versionContent && versionContent[2];
  assert.match(releaseVersion || '', /^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)$/, 'The packaged release version must use canonical major.minor.patch numbers');
  const wrongVersion = releaseVersion === '0.0.0' ? '0.0.1' : '0.0.0';
  const out = path.resolve(process.env.WISHKEEP_TEST_OUTPUT || path.join(__dirname, '../app/build/ui-tests'));
  fs.mkdirSync(out, { recursive: true });
  const allowed = new Set(['index.html', 'companion.js', 'companion-logic.js', 'companion.css', 'app.css', 'app.js', 'features.css', 'features.js', 'planner-data.js', 'planner.js', 'journey.js', 'journey.css', 'diagnostics.js', 'diagnostics.css', 'art-data.js', 'art-ui.js', 'art-ui.css', 'journal.css', 'journal.js', 'account.css', 'account.js']);
  const server = http.createServer((req, res) => {
    const name = req.url === '/' ? 'index.html' : req.url.slice(1);
    if (!allowed.has(name) && !/^art\/(characters|weapons)\/[A-Za-z0-9_-]+\.(png|webp)$/.test(name)) { res.writeHead(404); res.end(); return; }
    if (name === 'art/characters/diagnostic_slow.png') {
      const timer = setTimeout(() => { res.setHeader('Content-Type', 'image/png'); res.end(fs.readFileSync(path.join(assets, 'art/characters/venti.png'))); }, 1200);
      res.on('close', () => clearTimeout(timer)); return;
    }
    if (!fs.existsSync(path.join(assets, name))) { res.writeHead(404); res.end(); return; }
    res.setHeader('Content-Type', name.endsWith('.webp') ? 'image/webp' : name.endsWith('.png') ? 'image/png' : name.endsWith('.js') ? 'application/javascript' : name.endsWith('.css') ? 'text/css' : 'text/html');
    res.end(fs.readFileSync(path.join(assets, name)));
  });
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
  let browser;
  try {
    browser = await chromium.launch({ executablePath: process.env.WISHKEEP_BROWSER || undefined, headless: true, args: ['--no-sandbox'] });
    const page = await browser.newPage({ viewport: { width: 393, height: 852 }, isMobile: true, hasTouch: true });
    const errors = [], checks = [], overflow = [];
    page.on('pageerror', error => errors.push(error.message));
    page.on('console', message => { if (message.type() === 'error' && !message.text().includes('404')) errors.push(message.text()); });
    await page.addInitScript(releaseVersion => {
      window.diagCalls = []; window.accountReads = 0;
      window.mockDiagnostic = { schemaVersion: 1, appVersion: releaseVersion, generatedAt: 0, finishedAt: 0, hasRun: false, busy: false, error: '', device: { manufacturer: 'Example', model: 'Test phone', androidRelease: '15', api: 35, webViewVersion: '135.0.0.0' }, checks: [], notification: { postedAt: 0, confirmedAt: 0, openedAt: 0, confirmationMethod: 'none' } };
      window.finishDiagnostics = () => {
        const payload = window.diagCalls.filter(call => call[0] === 'run').at(-1)[1];
        window.mockDiagnostic = { ...window.mockDiagnostic, hasRun: true, busy: false, finishedAt: Date.now(), checks: payload.checks.map(check => ({ ...check, label: check.id.replace('frontend.', ''), detail: 'Fixed sample check.' })).concat([{ id: 'device.battery_optimization', label: 'Battery settings', status: 'info', detail: 'Android scheduling can vary.' }, { id: 'network.game', label: 'Live game service', status: 'not_tested', detail: 'No game account or network request was used.' }, { id: 'network.ai', label: 'AI provider', status: 'not_tested', detail: 'No AI request was sent.' }]) };
        window.onNativeDiagnosticsState(window.mockDiagnostic);
      };
      window.WishKeep = {
        getState: () => { window.accountReads++; return JSON.stringify({ uid: 'SENSITIVE_UID', total: 0, wishes: [] }); },
        connect: () => {}, sync: () => {}, setAutoSync: () => {}, importFile: () => {}, exportFile: () => {}, disconnect: () => {}, clearData: () => {}, openGuide: () => {},
        getDiagnosticsState: () => JSON.stringify(window.mockDiagnostic),
        runDiagnostics: raw => { const payload = JSON.parse(raw); window.diagCalls.push(['run', payload]); window.mockDiagnostic = { ...window.mockDiagnostic, generatedAt: Date.now(), hasRun: true, busy: true, error: '' }; setTimeout(() => window.onNativeDiagnosticsState(window.mockDiagnostic), 0); },
        sendTestNotification: () => { window.diagCalls.push(['notify']); window.mockDiagnostic.notification = { postedAt: Date.now(), confirmedAt: 0, openedAt: 0, confirmationMethod: 'none' }; setTimeout(() => window.onNativeDiagnosticsState(window.mockDiagnostic), 0); },
        confirmTestNotification: () => { window.diagCalls.push(['confirm']); window.mockDiagnostic.notification.confirmedAt = Date.now(); window.mockDiagnostic.notification.confirmationMethod = 'manual'; setTimeout(() => window.onNativeDiagnosticsState(window.mockDiagnostic), 0); },
        copyDiagnosticsReport: () => window.diagCalls.push(['copy']), exportDiagnosticsReport: () => window.diagCalls.push(['export']), requestReminderPermission: () => window.diagCalls.push(['permission'])
      };
    }, releaseVersion);
    const url = 'http://127.0.0.1:' + server.address().port;
    await page.goto(url);
    await page.locator('[data-page=sync]').click(); await page.locator('#open-diagnostics').click();
    assert(await page.locator('#page-diagnostics').isVisible());
    assert.equal(await page.locator('.bottom-nav .nav-item').count(), 5);
    assert.equal(await page.locator('[data-page=sync]').getAttribute('aria-current'), 'page');
    assert.equal(await page.evaluate(() => window.diagCalls.length), 0);
    assert(await page.locator('#diagnostics-copy').isDisabled()); assert(await page.locator('#diagnostics-send-notification').isDisabled());
    await page.screenshot({ path: path.join(out, 'wishkeep-phone-diagnostics-unrun.png'), fullPage: true, animations: 'disabled' });
    checks.push('Phone checks are opt-in and reachable from Sync without a sixth tab');
    await page.evaluate(() => { document.getElementById('history-url').value = 'https://example.invalid/?authkey=SENSITIVE_HISTORY'; document.getElementById('ai-access-token').value = 'SENSITIVE_TOKEN'; });
    const reads = await page.evaluate(() => window.accountReads);
    await page.locator('#diagnostics-run').click(); await page.waitForFunction(() => window.diagCalls.some(call => call[0] === 'run'));
    let payload = await page.evaluate(() => window.diagCalls.find(call => call[0] === 'run')[1]);
    assert.equal(payload.schemaVersion, 1); assert.equal(payload.checks.length, 10);
    assert(payload.checks.every(check => check.status === 'pass'));
    assert(payload.checks.every(check => Object.keys(check).sort().join() === 'id,status'));
    assert(!JSON.stringify(payload).includes('SENSITIVE')); assert.equal(await page.evaluate(() => window.accountReads), reads);
    assert(await page.locator('#diagnostics-run').isDisabled()); assert(await page.locator('#diagnostics-copy').isDisabled());
    await page.evaluate(() => window.finishDiagnostics());
    assert.equal(await page.locator('#diagnostics-checks .diagnostics-badge.pass').count(), 10);
    assert.equal(await page.locator('#diagnostics-checks .diagnostics-badge.info').count(), 1);
    assert.equal(await page.locator('#diagnostics-checks .diagnostics-badge.not_tested').count(), 2);
    checks.push('Ten actual local assertions run without player data and preserve untested network statuses');
    await page.locator('#diagnostics-send-notification').click(); await page.waitForFunction(() => document.getElementById('diagnostics-notification-badge').textContent.includes('not confirmed'));
    assert((await page.locator('#diagnostics-notification-badge').getAttribute('class')).includes('info'));
    assert(!await page.locator('#diagnostics-confirm-notification').isDisabled());
    await page.locator('#diagnostics-confirm-notification').click(); await page.waitForFunction(() => document.getElementById('diagnostics-notification-badge').textContent === 'You confirmed it');
    assert(await page.locator('#diagnostics-confirm-notification').isDisabled());
    await page.locator('#diagnostics-send-notification').click(); await page.waitForFunction(() => !document.getElementById('diagnostics-confirm-notification').disabled);
    await page.evaluate(() => { window.mockDiagnostic.notification.openedAt = Date.now(); window.onNativeDiagnosticsState(window.mockDiagnostic); });
    assert.equal(await page.locator('#diagnostics-notification-badge').innerText(), 'Opened from notification');
    assert((await page.locator('#diagnostics-notification-badge').getAttribute('class')).includes('info'));
    await page.locator('#diagnostics-copy').click(); await page.locator('#diagnostics-export').click(); await page.locator('#diagnostics-permission').click();
    for (const action of ['copy', 'export', 'permission']) assert((await page.evaluate(() => window.diagCalls)).some(call => call[0] === action));
    checks.push('Posted, opened and manually confirmed notifications stay distinct; export and permission actions are explicit');
    await page.evaluate(wrongVersion => { window.realCalculate = WishPlanner.calculate; WishPlanner.calculate = () => ({ exp: 0, mora: 0, remainingExp: 0 }); window.realJourney = WishJourney; window.WishJourney = undefined; window.mockDiagnostic.appVersion = wrongVersion; }, wrongVersion);
    let runs = await page.evaluate(() => window.diagCalls.filter(call => call[0] === 'run').length);
    await page.locator('#diagnostics-run').click(); await page.waitForFunction(count => window.diagCalls.filter(call => call[0] === 'run').length > count, runs);
    payload = await page.evaluate(() => window.diagCalls.filter(call => call[0] === 'run').at(-1)[1]);
    const byId = Object.fromEntries(payload.checks.map(check => [check.id, check.status]));
    assert.equal(byId['frontend.modules'], 'fail'); assert.equal(byId['frontend.planner_character'], 'fail'); assert.equal(byId['frontend.planner_artifact'], 'fail');
    assert.equal(byId['frontend.journey_budget'], 'not_tested'); assert.equal(byId['frontend.journey_resin'], 'not_tested'); assert.equal(byId['frontend.bridge_roundtrip'], 'fail');
    await page.evaluate(releaseVersion => { WishPlanner.calculate = window.realCalculate; window.WishJourney = window.realJourney; window.mockDiagnostic.appVersion = releaseVersion; window.finishDiagnostics(); }, releaseVersion);
    assert((await page.locator('#diagnostics-summary').innerText()).includes('need attention'));
    checks.push('Wrong calculations, missing modules and mismatched native versions cannot produce passing reports');
    for (const metadata of [null, '', 'not-a-version', '1.2', '01.2.3']) {
      await page.evaluate(({ metadata, releaseVersion }) => {
        let tag = document.querySelector('meta[name="wishkeep-version"]');
        if (metadata === null) tag.remove();
        else {
          if (!tag) { tag = document.createElement('meta'); tag.name = 'wishkeep-version'; document.head.appendChild(tag); }
          tag.content = metadata;
        }
        window.mockDiagnostic.appVersion = metadata === null ? releaseVersion : metadata;
      }, { metadata, releaseVersion });
      runs = await page.evaluate(() => window.diagCalls.filter(call => call[0] === 'run').length);
      await page.locator('#diagnostics-run').click(); await page.waitForFunction(count => window.diagCalls.filter(call => call[0] === 'run').length > count, runs);
      payload = await page.evaluate(() => window.diagCalls.filter(call => call[0] === 'run').at(-1)[1]);
      assert.equal(payload.checks.find(check => check.id === 'frontend.bridge_roundtrip').status, 'fail', 'Missing or malformed release metadata must fail even when native reports the same value');
      await page.evaluate(() => window.finishDiagnostics());
    }
    await page.evaluate(releaseVersion => { document.querySelector('meta[name="wishkeep-version"]').content = releaseVersion; window.mockDiagnostic.appVersion = releaseVersion; }, releaseVersion);
    runs = await page.evaluate(() => window.diagCalls.filter(call => call[0] === 'run').length);
    await page.locator('#diagnostics-run').click(); await page.waitForFunction(count => window.diagCalls.filter(call => call[0] === 'run').length > count, runs);
    payload = await page.evaluate(() => window.diagCalls.filter(call => call[0] === 'run').at(-1)[1]);
    assert(payload.checks.every(check => check.status === 'pass'), 'Restoring the packaged version must restore the complete passing local probe');
    await page.evaluate(() => window.finishDiagnostics());
    checks.push('Packaged release metadata drives native version checks; missing or malformed metadata cannot pass');
    const venti = await page.evaluate(() => WishPlanner.meta.characters.find(item => item.name === 'Venti').id);
    await page.evaluate(id => { window.realCharacterSrc = WishkeepArt.characters[id].src; WishkeepArt.characters[id].src = 'art/characters/not_present.png'; }, venti);
    runs = await page.evaluate(() => window.diagCalls.filter(call => call[0] === 'run').length);
    await page.locator('#diagnostics-run').click(); await page.waitForFunction(count => window.diagCalls.filter(call => call[0] === 'run').length > count, runs);
    assert.equal(await page.evaluate(() => window.diagCalls.filter(call => call[0] === 'run').at(-1)[1].checks.find(check => check.id === 'frontend.character_image').status), 'fail');
    await page.evaluate(id => { WishkeepArt.characters[id].src = 'art/characters/diagnostic_slow.png'; window.finishDiagnostics(); }, venti);
    runs = await page.evaluate(() => window.diagCalls.filter(call => call[0] === 'run').length);
    await page.locator('#diagnostics-run').click(); await page.locator('#diagnostics-back').click(); await page.waitForTimeout(1500);
    assert.equal(await page.evaluate(() => window.diagCalls.filter(call => call[0] === 'run').length), runs);
    await page.evaluate(id => { WishkeepArt.characters[id].src = window.realCharacterSrc; }, venti);
    await page.locator('#open-diagnostics').click(); assert(!await page.locator('#diagnostics-run').isDisabled());
    checks.push('Missing bundled pictures fail and abandoned image probes cannot start a stale native test');
    await page.evaluate(() => { window.realRunDiagnostics = WishKeep.runDiagnostics; WishKeep.runDiagnostics = () => { throw new Error('SENSITIVE_NATIVE_FAILURE'); }; });
    await page.locator('#diagnostics-run').click(); await page.locator('#diagnostics-error').waitFor({ state: 'visible' });
    assert(!(await page.locator('#diagnostics-error').innerText()).includes('SENSITIVE'));
    await page.evaluate(() => { WishKeep.runDiagnostics = window.realRunDiagnostics; window.mockDiagnostic.checks.push({ id: 'safe.text', label: '<img src=x onerror=alert(1)>', status: 'info', detail: '<script>alert(1)</script>' }); window.onNativeDiagnosticsState(window.mockDiagnostic); });
    assert.equal(await page.locator('#diagnostics-checks img').count(), 0);
    checks.push('Bridge exceptions use safe messages and report content renders as plain text');
    await page.locator('[data-page=planner]').click(); await page.locator('#planner-entity').selectOption(venti);
    await page.waitForFunction(() => document.querySelector('#planner-art-visual img')?.naturalWidth > 0);
    assert.equal(await page.locator('#planner-art-name').innerText(), 'Venti');
    await page.screenshot({ path: path.join(out, 'wishkeep-character-art.png'), fullPage: true, animations: 'disabled' });
    const webpIds = await page.evaluate(() => Object.keys(WishkeepArt.characters).filter(id => WishkeepArt.characters[id].src.endsWith('.webp')));
    assert.equal(webpIds.length, 2);
    for (const id of webpIds) { await page.locator('#planner-entity').selectOption(id); await page.waitForFunction(() => document.querySelector('#planner-art-visual img')?.naturalWidth > 0); }
    checks.push('Both bundled WebP character images decode in the same local image flow');
    await page.locator('[data-kind=weapon]').click(); const weapon = await page.evaluate(() => WishPlanner.meta.weapons.find(item => WishkeepImages.normalizeName(item.name) === "wolf's gravestone").id);
    await page.locator('#planner-entity').selectOption(weapon); await page.waitForFunction(() => document.querySelector('#planner-art-visual img')?.naturalWidth > 0);
    assert.equal(await page.locator('#planner-art-name').innerText(), "Wolf's Gravestone");
    await page.screenshot({ path: path.join(out, 'wishkeep-weapon-art.png'), fullPage: true, animations: 'disabled' });
    await page.evaluate(() => window.onNativeState({ total: 3, wishes: [{ id:'3', name: 'Venti', rank: 5, itemType: 'Character', banner:'301', time:'2026-12-06 12:00:00' }, { id:'2', name: "Wolf's Gravestone", rank: 5, itemType: 'Weapon', banner:'302', time:'2026-12-06 11:00:00' }, { id:'1', name: 'Unknown localized name', rank: 3, itemType: 'Weapon', banner:'200', time:'2026-12-06 10:00:00' }] }));
    await page.locator('[data-page=overview]').click(); await page.waitForFunction(() => document.querySelectorAll('#recent-list .wish-avatar.has-art').length === 2);
    assert.equal(await page.locator('#recent-list .wish-row:last-child img').count(), 0);
    await page.locator('[data-page=history]').click(); await page.screenshot({ path: path.join(out, 'wishkeep-history-art.png'), fullPage: true, animations: 'disabled' });
    await page.locator('[data-page=overview]').click();
    await page.emulateMedia({ reducedMotion: 'reduce' });
    assert.equal(await page.locator('#recent-list .wish-art').first().evaluate(element => getComputedStyle(element).transitionDuration), '0s');
    await page.emulateMedia({ reducedMotion: 'no-preference' });
    checks.push('Character and weapon pictures load locally, unknown names keep icons, and reduced motion disables image transitions');
    await page.locator('[data-page=sync]').click(); await page.locator('#open-diagnostics').click();
    runs = await page.evaluate(() => window.diagCalls.filter(call => call[0] === 'run').length);
    await page.locator('#diagnostics-run').click(); await page.waitForFunction(count => window.diagCalls.filter(call => call[0] === 'run').length > count, runs); await page.evaluate(() => window.finishDiagnostics());
    await page.screenshot({ path: path.join(out, 'wishkeep-phone-diagnostics-mocked.png'), fullPage: true, animations: 'disabled' });
    for (const width of [320, 360, 393, 480, 900]) { await page.setViewportSize({ width, height: 852 }); if (await page.evaluate(() => document.documentElement.scrollWidth > innerWidth)) overflow.push(width); }
    await page.evaluate(() => window.onNativeState({ total: 0, wishes: [] })); await page.locator('[data-page=overview]').click(); await page.locator('#try-demo').click(); await page.locator('[data-page=sync]').click(); await page.locator('#open-diagnostics').click();
    const before = await page.evaluate(() => window.diagCalls.length);
    for (const id of ['diagnostics-run', 'diagnostics-send-notification', 'diagnostics-confirm-notification', 'diagnostics-copy', 'diagnostics-export', 'diagnostics-permission']) { assert(await page.locator('#' + id).isDisabled()); await page.evaluate(id => document.getElementById(id).click(), id); }
    assert.equal(await page.evaluate(() => window.diagCalls.length), before);
    assert.equal(await page.locator('#diagnostics-checks .diagnostics-check').count(), 0);
    checks.push('Diagnostics stay within mobile viewports and demo cannot run, notify, copy or export');
    const report = { result: errors.length || overflow.length ? 'FAIL' : 'PASS', checks, errors, overflow, screenshots: ['wishkeep-phone-diagnostics-unrun.png', 'wishkeep-phone-diagnostics-mocked.png', 'wishkeep-character-art.png', 'wishkeep-weapon-art.png', 'wishkeep-history-art.png'].map(file => path.join(out, file)) };
    fs.writeFileSync(path.join(out, 'diagnostics-ui-results.json'), JSON.stringify(report, null, 2)); console.log(JSON.stringify(report, null, 2));
    assert.equal(errors.length, 0); assert.equal(overflow.length, 0);
  } finally { if (browser) await browser.close(); await new Promise(resolve => server.close(resolve)); }
})().catch(error => { console.error(error); process.exitCode = 1; });
