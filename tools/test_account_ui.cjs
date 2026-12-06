const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const http = require('node:http');
const { chromium } = require('playwright-core');

(async () => {
  const assets = path.resolve(__dirname, '../app/src/main/assets');
  const out = path.resolve(process.env.WISHKEEP_TEST_OUTPUT || path.join(__dirname, '../app/build/ui-tests'));
  fs.mkdirSync(out, { recursive: true });
  fs.writeFileSync(path.join(out, 'account-ui-results.json'), JSON.stringify({ result: 'RUNNING', evidenceNote: 'Synthetic native fixtures; not a live Android or account test.' }, null, 2));
  const allowed = new Set(['index.html', 'companion.js', 'companion-logic.js', 'companion.css', 'app.css', 'app.js', 'features.css', 'features.js', 'planner.js', 'planner-data.js', 'journey.js', 'journey.css', 'diagnostics.js', 'diagnostics.css', 'art-data.js', 'art-ui.js', 'art-ui.css', 'journal.js', 'journal.css', 'account.js', 'account.css']);
  const server = http.createServer((req, res) => {
    const name = req.url === '/' ? 'index.html' : req.url.slice(1);
    if ((!allowed.has(name) && !/^art\/(characters|weapons)\/[a-z0-9_-]{1,100}\.(png|webp)$/.test(name)) || !fs.existsSync(path.join(assets, name))) { res.writeHead(404); res.end(); return; }
    res.setHeader('Content-Type', name.endsWith('.webp') ? 'image/webp' : name.endsWith('.png') ? 'image/png' : name.endsWith('.js') ? 'application/javascript' : name.endsWith('.css') ? 'text/css' : 'text/html');
    res.end(fs.readFileSync(path.join(assets, name)));
  });
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
  let browser;
  const checks = [], errors = [], overflow = [];
  try {
    browser = await chromium.launch({ executablePath: process.env.WISHKEEP_BROWSER || undefined, headless: true, args: ['--no-sandbox'] });
    const page = await browser.newPage({ viewport: { width: 393, height: 852 }, isMobile: true, hasTouch: true });
    page.on('pageerror', error => errors.push(error.message));
    page.on('console', message => { if (message.type() === 'error' && !message.text().includes('404')) errors.push(message.text()); });
    let confirmDisconnect = false;
    page.on('dialog', async dialog => { assert.equal(dialog.type(), 'confirm'); if (confirmDisconnect) await dialog.accept(); else await dialog.dismiss(); });
    await page.addInitScript(() => {
      window.calls = []; window.planRequestTimes = []; window.__xss = false;
      const clone = value => JSON.parse(JSON.stringify(value));
      const now = Date.now();
      window.unlinkedFixture = { configured: false, loaded: true, busy: false, autoSync: true, status: 'disconnected', roles: [], characters: [], sections: {}, error: '', lastSync: 0 };
      window.connectedFixture = {
        configured: true, loaded: true, busy: false, autoSync: true, status: 'ready', error: '', lastSync: now - 120000,
        role: { uid: '800000001', region: 'os_asia', nickname: 'Fixture Traveler', level: 58 }, roles: [],
        sections: {
          notes: { status: 'available', updatedAt: now - 120000, message: 'Fixture daily-note reading.' },
          characters: { status: 'available', updatedAt: now - 120000, message: 'Fixture owned roster.' },
          calculator: { status: 'available', updatedAt: now - 120000, message: 'Fixture account calculator.' },
          wishes: { status: 'unavailable', updatedAt: 0, message: 'Additional wish authorization is not present.' },
          inventory: { status: 'unavailable', updatedAt: 0, message: 'No complete backpack or current Primogem/Fate balance is returned.' }
        },
        notes: { commissions: { completed: 3, total: 4, rewardClaimed: false }, expeditions: [{ status: 'Finished', remainingSeconds: 0 }, { status: 'Ongoing', remainingSeconds: 600 }], realmCurrency: { current: 1800, capacity: 2400 } },
        characters: [
          { id: '10000022', name: 'Venti', level: 80, ascension: 6, talents: [{ id: '22002', name: 'Skyward Sonnet', level: 9 }], weapon: { id: '15402', name: 'The Stringless', level: 70, ascension: 4 } },
          { id: '10000016', name: 'Diluc', level: 60, ascension: 4, weapon: { id: '12502', name: "Wolf's Gravestone", level: 70, ascension: 5 } },
          { id: '10000020', name: 'Razor', level: 50, ascension: 3, weapon: { id: '12502', name: "Wolf's Gravestone", level: 40, ascension: 2 } }
        ]
      };
      window.mockAccount = clone(window.unlinkedFixture);
      window.mockReminders = { server: 'asia', serverSource: 'manual', serverDay: 7, serverResetAt: now + 3600000, farmingEnabled: false, notificationPermission: true, materials: [], error: '', resin: { source: 'manual', current: 0, recordedAt: 0, estimated: 0, threshold: 180, enabled: false, capacity: 200, minutesPerResin: 8, fullAt: 0, thresholdAt: 0 } };
      window.setAccountFixture = value => { window.mockAccount = clone(value); window.onNativeAccountState(window.mockAccount); };
      window.showConnected = () => window.setAccountFixture(window.connectedFixture);
      window.finishAccountPlan = (request, materials, error = '') => {
        window.mockAccount = { ...window.mockAccount, error: '', accountPlan: { requestKey: request.requestKey, kind: request.kind, busy: false, status: error ? 'error' : 'available', updatedAt: Date.now(), source: 'HoYoLAB calculator fixture', materials, error } };
        window.onNativeAccountState(window.mockAccount);
      };
      window.WishKeep = {
        getState: () => JSON.stringify({ uid: '800000001', total: 0, wishes: [], hasConnection: false, connectionStatus: 'disconnected', historyMayHaveGaps: false }),
        connect: () => {}, sync: () => {}, setAutoSync: () => {}, importFile: () => {}, exportFile: () => {}, disconnect: () => {}, clearData: () => {}, openGuide: () => {},
        getAccountState: () => JSON.stringify(window.mockAccount),
        connectAccount: () => window.calls.push(['connectAccount']),
        refreshAccount: () => window.calls.push(['refreshAccount']),
        selectAccountRole: (uid, region) => window.calls.push(['selectAccountRole', uid, region]),
        setAccountAutoSync: enabled => window.calls.push(['setAccountAutoSync', enabled]),
        disconnectAccount: () => { window.calls.push(['disconnectAccount']); window.setAccountFixture(window.unlinkedFixture); },
        cancelAccountSync: () => window.calls.push(['cancelAccountSync']),
        openAccountTools: () => window.calls.push(['openAccountTools']),
        loadAccountCharacter: id => {
          window.calls.push(['loadAccountCharacter', id]);
          window.mockAccount = { ...window.mockAccount, characterDetail: { avatarId: id, busy: true, status: 'loading' } };
          setTimeout(() => window.onNativeAccountState(window.mockAccount), 0);
        },
        calculateAccountPlan: raw => {
          const request = JSON.parse(raw); window.calls.push(['calculateAccountPlan', request]);
          window.planRequestTimes.push(Date.now());
          window.mockAccount = { ...window.mockAccount, accountPlan: { requestKey: request.requestKey, busy: true, status: 'loading' } };
          setTimeout(() => window.onNativeAccountState(window.mockAccount), 0);
        },
        getPlannerState: () => JSON.stringify({ version: 1, plans: [], activeId: '', error: '' }),
        savePlannerState: raw => window.calls.push(['savePlannerState', JSON.parse(raw)]),
        getJourneyState: () => JSON.stringify({ wallet: { primogems: 0, intertwined: 0, acquaint: 0, banner: '301' }, updatedAt: 0, error: '' }),
        saveJourneyState: raw => window.calls.push(['saveJourneyState', JSON.parse(raw)]),
        getAiState: () => JSON.stringify({ configured: false, messages: [], error: '', busy: false }),
        getReminderState: () => JSON.stringify(window.mockReminders),
        updateReminders: raw => {
          const action = JSON.parse(raw); window.calls.push(['updateReminders', action]);
          if (action.action === 'resinPreferences') window.mockReminders.resin = { ...window.mockReminders.resin, threshold: action.threshold, enabled: action.enabled };
          if (action.action === 'resin') window.mockReminders.resin = { ...window.mockReminders.resin, ...action, source: 'manual', recordedAt: Date.now() };
          setTimeout(() => window.onNativeReminderState(window.mockReminders), 0);
        },
        requestReminderPermission: () => window.calls.push(['requestReminderPermission'])
      };
    });
    await page.goto('http://127.0.0.1:' + server.address().port);
    const planCalls = () => page.evaluate(() => window.calls.filter(call => call[0] === 'calculateAccountPlan'));
    const lastRequest = async () => (await planCalls()).at(-1)[1];
    const waitPlanCount = async count => page.waitForFunction(expected => window.calls.filter(call => call[0] === 'calculateAccountPlan').length === expected, count);
    assert.equal(await page.locator('.bottom-nav .nav-item').count(), 5);
    assert.equal(await page.locator('#account-overview-mount .account-fact').count(), 0);
    assert.equal(await page.locator('#journey-saved').innerText(), 'Balance not available');
    assert.equal(await page.locator('#journey-wallet-label').innerText(), 'WISH CURRENCY');
    await page.evaluate(() => window.onNativeJourneyState({ wallet: { primogems: 0, intertwined: 0, acquaint: 0, banner: '301' }, updatedAt: Date.now(), error: '' }));
    assert.match(await page.locator('#journey-saved').innerText(), /^0 wishes/);
    assert.equal(await page.locator('#journey-wallet-label').innerText(), 'MANUAL WALLET');
    await page.evaluate(() => window.onNativeJourneyState({ wallet: { primogems: 0, intertwined: 0, acquaint: 0, banner: '301' }, updatedAt: 0, error: '' }));
    assert.equal(await page.locator('#journey-saved').innerText(), 'Balance not available');
    assert.equal(await page.locator('#journey-resin').innerText(), 'Not set');
    await page.locator('[data-page=sync]').click(); await page.locator('#account-connect').click();
    assert((await page.evaluate(() => window.calls)).some(call => call[0] === 'connectAccount'));
    checks.push('Unlinked account shows no invented readings or currency balance, distinguishes a saved zero manual wallet, and opens the native connection flow');

    await page.evaluate(() => window.setAccountFixture({ ...window.connectedFixture, status: 'choosing_role', role: null, roles: [window.connectedFixture.role, { uid: '700000002', region: 'os_euro', nickname: 'Second fixture', level: 30 }] }));
    assert.equal(await page.locator('#account-sync-mount .account-role').count(), 2);
    await page.locator('#account-sync-mount .account-role').first().click();
    assert.deepEqual(await page.evaluate(() => window.calls.find(call => call[0] === 'selectAccountRole')), ['selectAccountRole', '800000001', 'os_asia']);
    await page.evaluate(() => window.showConnected());
    await page.locator('#account-refresh').click(); await page.locator('#account-auto-sync').uncheck();
    assert.notEqual(await page.locator('#account-auto-sync').evaluate(element => getComputedStyle(element).appearance), 'none', 'Account checkbox must remain visible with the global form reset');
    await page.getByRole('button', { name: 'Open HoYoLAB tools', exact: true }).click();
    assert((await page.evaluate(() => window.calls)).some(call => call[0] === 'refreshAccount'));
    assert((await page.evaluate(() => window.calls)).some(call => call[0] === 'setAccountAutoSync' && call[1] === false));
    assert((await page.evaluate(() => window.calls)).some(call => call[0] === 'openAccountTools'));
    await page.evaluate(() => window.setAccountFixture({ ...window.mockAccount, busy: true }));
    assert(await page.locator('#account-connect').isDisabled()); assert(await page.locator('#account-refresh').isDisabled()); assert(await page.locator('#account-auto-sync').isDisabled());
    await page.getByRole('button', { name: 'Cancel this account check', exact: true }).click();
    assert((await page.evaluate(() => window.calls)).some(call => call[0] === 'cancelAccountSync'));
    await page.evaluate(() => window.showConnected());
    checks.push('Role, refresh, automatic-refresh, official-tools and cancellation controls use the corresponding native methods');

    await page.locator('[data-page=overview]').click();
    const factValues = () => page.locator('#account-overview-mount .account-fact>strong').allTextContents();
    assert.deepEqual(await factValues(), ['3 / 4', '1', '1,800', '3']);
    await page.locator('#account-overview-mount').evaluate(element => element.scrollIntoView({ block: 'start' }));
    await page.screenshot({ path: path.join(out, 'wishkeep-account-connected-mocked.png'), animations: 'disabled' });
    await page.setViewportSize({ width: 320, height: 852 });
    await page.evaluate(() => window.setAccountFixture({ ...window.connectedFixture, role: { ...window.connectedFixture.role, nickname: 'WWWWWWWWWWWWWW' } }));
    assert.equal(await page.evaluate(() => document.documentElement.scrollWidth > innerWidth), false, 'Long account names must wrap within a narrow phone viewport');
    await page.setViewportSize({ width: 393, height: 852 });
    await page.evaluate(() => window.setAccountFixture({ ...window.connectedFixture, status: 'partial', characters: [], notes: { commissions: { completed: null, total: 4 }, realmCurrency: { current: '1800' } }, sections: { ...window.connectedFixture.sections, notes: { status: 'blocked', updatedAt: 0, message: 'Permission is required.' }, characters: { status: 'unavailable', updatedAt: 0 } } }));
    assert.deepEqual(await factValues(), ['—', '—', '—', '—']);
    assert((await page.locator('#account-overview-mount').innerText()).includes('Some readings may be cached'));
    await page.locator('[data-page=sync]').click();
    assert((await page.locator('#account-sync-mount').innerText()).includes('Needs permission'));
    assert((await page.locator('#account-sync-mount').innerText()).includes('Not shared'));
    await page.evaluate(() => window.showConnected());
    await page.locator('#account-sync-mount .account-owned summary').click();
    assert.equal(await page.locator('#account-sync-mount .account-character').count(), 3);
    assert((await page.locator('#account-sync-mount .account-owned').innerText()).includes("Wolf's Gravestone"));
    await page.locator('#account-sync-mount').screenshot({ path: path.join(out, 'wishkeep-account-sync-mocked.png'), animations: 'disabled' });
    checks.push('Account facts and owned equipment render from fixtures; absent or wrongly typed values stay unknown rather than becoming zero');

    const malicious = '<img src=x onerror="window.__xss=true">';
    await page.evaluate(value => window.setAccountFixture({ ...window.connectedFixture, error: value, role: { ...window.connectedFixture.role, nickname: value }, sections: { ...window.connectedFixture.sections, notes: { status: 'error', updatedAt: 0, message: value } } }), malicious);
    assert.equal(await page.locator('#account-sync-mount .account-profile img').count(), 0);
    assert.equal(await page.locator('#account-sync-mount .account-error img').count(), 0);
    assert((await page.locator('#account-sync-mount').innerText()).includes(malicious));
    assert.equal(await page.evaluate(() => window.__xss), false);
    await page.evaluate(() => window.showConnected());
    checks.push('Account names, errors and source messages are rendered as plain text');

    await page.locator('[data-page=planner]').click();
    const ids = await page.evaluate(() => ({ venti: WishPlanner.meta.characters.find(c => c.name === 'Venti').id, wolf: WishPlanner.meta.weapons.find(w => WishkeepImages.normalizeName(w.name) === "wolf's gravestone").id }));
    await page.locator('#inventory-panel summary').click();
    await page.locator('#owned-mora').fill('12345'); await page.locator('#owned-heroWit').fill('7');
    await page.locator('#planner-progress').fill('123');
    const beforeCharacter = (await planCalls()).length;
    await page.locator('#planner-entity').selectOption(ids.venti);
    assert.equal(await page.locator('#planner-from').inputValue(), '80'); assert(await page.locator('#planner-from').isDisabled());
    assert(await page.locator('#planner-current-ascended').isChecked()); assert(await page.locator('#planner-current-ascended').isDisabled());
    assert.equal(await page.locator('#planner-progress').inputValue(), '0'); assert(await page.locator('#planner-progress').isDisabled());
    assert((await page.locator('#planner-account-exp-note').innerText()).includes('Not shared by HoYoLAB'));
    assert.equal(await page.locator('#owned-mora').inputValue(), '12345'); assert.equal(await page.locator('#owned-heroWit').inputValue(), '7');
    assert.equal(await page.evaluate(() => WishkeepFeatures.applyAccountCurrent({ kind: 'character', entityId: 'wrong', fromLevel: 1 })), false);
    assert.equal(await page.evaluate(id => WishkeepFeatures.applyAccountCurrent({ kind: 'character', entityId: id, fromLevel: 999 }), ids.venti), false);
    await waitPlanCount(beforeCharacter + 1);
    const characterRequest = await lastRequest();
    assert.equal(characterRequest.kind, 'character'); assert.equal(characterRequest.avatarId, '10000022'); assert.equal(characterRequest.toLevel, 90);
    assert.deepEqual(Object.keys(characterRequest).sort(), ['avatarId', 'kind', 'requestKey', 'toLevel']);
    checks.push('Owned character level and ascension prefill safely; unknown within-level EXP is labeled and local inventory remains unchanged');

    const materials = [{ id: 'mora', name: 'Mora', required: 500000, missing: 0 }, { id: 'cecilia', name: 'Cecilia', required: 60, missing: 12 }, { id: 'ballad', name: 'Teachings of Ballad', required: 5, missing: 2 }, { id: 'invalid', name: 'Invalid missing count', required: 2, missing: 3 }, { id: 'unknown', name: 'Unknown missing count', required: 2, missing: null }];
    await page.evaluate(({ request, materials }) => window.finishAccountPlan(request, materials), { request: characterRequest, materials });
    assert.equal(await page.locator('#account-plan-mount .account-material-row').count(), 3);
    const moraRow = page.locator('#account-plan-mount .account-material-row').filter({ hasText: 'Mora' });
    assert.equal(await moraRow.locator('span').innerText(), 'Enough');
    assert((await moraRow.innerText()).includes('full stack size not returned'));
    assert.equal(await page.locator('#owned-mora').inputValue(), '12345');
    assert.equal(await page.locator('#account-plan-mount .account-material-row').filter({ hasText: 'Cecilia' }).locator('span').innerText(), '12');
    await page.locator('#account-plan-mount .account-material-row').filter({ hasText: 'Teachings of Ballad' }).getByRole('button', { name: 'Remind me to farm' }).click();
    assert((await page.evaluate(() => window.calls)).some(call => call[0] === 'updateReminders' && call[1].action === 'farm'));
    await page.locator('[data-page=planner]').click();
    await page.locator('#account-plan-mount').screenshot({ path: path.join(out, 'wishkeep-account-plan-mocked.png'), animations: 'disabled' });
    checks.push('Account shortages distinguish enough from exact stack size, reject malformed counts, and can add a verified material reminder');

    const beforeTargets = (await planCalls()).length;
    await page.locator('#planner-to').selectOption('81'); await page.locator('#planner-to').selectOption('82'); await page.locator('#planner-to').selectOption('83');
    await waitPlanCount(beforeTargets + 1);
    const newest = await lastRequest(); assert.equal(newest.toLevel, 83);
    await page.waitForTimeout(550); assert.equal((await planCalls()).length, beforeTargets + 1);
    await page.evaluate(request => window.finishAccountPlan(request, [{ name: 'STALE RESULT', required: 999, missing: 999 }]), characterRequest);
    assert(!(await page.locator('#account-plan-mount').innerText()).includes('STALE RESULT'));
    await page.evaluate(request => window.finishAccountPlan(request, [{ name: 'Cecilia', required: 4, missing: 1 }]), newest);
    assert.equal(await page.locator('#account-plan-mount .account-material-row span').innerText(), '1');
    await page.evaluate(() => window.onNativeAccountState(window.mockAccount)); await page.waitForTimeout(550);
    assert.equal((await planCalls()).length, beforeTargets + 1);
    checks.push('Automatic material checks debounce target edits, stay scoped to the selected upgrade, ignore late results and do not loop on repeated snapshots');

    const beforeLeave = (await planCalls()).length;
    await page.locator('#planner-to').selectOption('84'); await page.locator('[data-page=history]').click(); await page.waitForTimeout(5300);
    assert.equal((await planCalls()).length, beforeLeave);
    await page.locator('[data-page=planner]').click(); await waitPlanCount(beforeLeave + 1);
    checks.push('Leaving Enhance cancels its pending automatic account check');

    await page.locator('[data-kind=weapon]').click(); await page.locator('#planner-entity').selectOption(ids.wolf);
    assert.equal(await page.locator('#account-equipped-copy option').count(), 3);
    assert.equal(await page.locator('#account-equipped-copy').inputValue(), '');
    assert(!await page.locator('#planner-from').isDisabled());
    const beforeCopy = (await planCalls()).length; await page.waitForTimeout(550); assert.equal((await planCalls()).length, beforeCopy);
    await page.locator('#account-equipped-copy').selectOption('10000020');
    assert.equal(await page.locator('#planner-from').inputValue(), '40'); assert(await page.locator('#planner-from').isDisabled());
    assert((await page.locator('#account-plan-mount').innerText()).includes('Equipped by Razor'));
    await waitPlanCount(beforeCopy + 1);
    const weaponRequest = await lastRequest(); assert.equal(weaponRequest.kind, 'weapon'); assert.equal(weaponRequest.avatarId, '10000020'); assert.equal(weaponRequest.weaponId, '12502');
    await page.locator('#account-equipped-copy').selectOption('10000016');
    assert.equal(await page.locator('#planner-from').inputValue(), '70');
    await waitPlanCount(beforeCopy + 2);
    const secondWeaponRequest = await lastRequest(); assert.equal(secondWeaponRequest.avatarId, '10000016');
    checks.push('Duplicate equipped weapons require an explicit owned-copy choice and use that character and weapon in the request');

    await page.evaluate(({ request, message }) => window.finishAccountPlan(request, [], message), { request: secondWeaponRequest, message: malicious });
    assert.equal(await page.locator('#account-plan-mount .account-error').innerText(), malicious); assert.equal(await page.locator('#account-plan-mount .account-error img').count(), 0);
    const beforeRetry = (await planCalls()).length;
    await page.getByRole('button', { name: 'Retry account check', exact: true }).click(); await waitPlanCount(beforeRetry + 1);
    await page.evaluate(request => window.finishAccountPlan(request, [{ name: 'Mora', required: 200000, missing: 40000 }]), await lastRequest());
    await page.locator('#planner-to').selectOption('81');
    await waitPlanCount(beforeRetry + 2);
    await page.evaluate(message => window.setAccountFixture({ ...window.mockAccount, error: message, accountPlan: null, busy: false }), malicious);
    assert.equal(await page.locator('#account-plan-mount .account-error').innerText(), malicious);
    assert.equal(await page.locator('#account-plan-mount .account-error img').count(), 0);
    await page.getByRole('button', { name: 'Retry account check', exact: true }).click();
    await waitPlanCount(beforeRetry + 3);
    await page.evaluate(request => window.finishAccountPlan(request, [{ name: 'Mora', required: 200000, missing: 40000 }]), await lastRequest());
    checks.push('Account-plan and preflight errors stay plain text and explicit retries start fresh checks');

    const beforeTalent = (await planCalls()).length;
    const detailCalls = () => page.evaluate(() => window.calls.filter(call => call[0] === 'loadAccountCharacter'));
    await page.locator('[data-kind=talent]').click(); await page.locator('#planner-entity').selectOption(ids.venti);
    await page.waitForFunction(() => window.calls.some(call => call[0] === 'loadAccountCharacter'));
    assert.deepEqual((await detailCalls()).at(-1), ['loadAccountCharacter', '10000022']);
    assert(!await page.locator('#planner-from').isDisabled());
    assert.notEqual(await page.locator('#planner-from').inputValue(), '9');
    assert((await page.locator('#account-plan-mount').innerText()).includes('constellation bonuses'));
    await page.evaluate(message => window.setAccountFixture({ ...window.mockAccount, characterDetail: { avatarId: '10000022', status: 'error', busy: false, error: message } }), malicious);
    assert((await page.locator('#account-plan-mount').innerText()).includes(malicious));
    assert.equal(await page.locator('#account-plan-mount .account-note img').count(), 0);
    await page.getByRole('button', { name: 'Retry talent details', exact: true }).click();
    await page.waitForFunction(() => window.calls.filter(call => call[0] === 'loadAccountCharacter').length === 2);
    await page.evaluate(() => window.setAccountFixture({ ...window.mockAccount, characterDetail: { avatarId: '10000022', status: 'available', busy: false, updatedAt: Date.now(), talents: [{ id: '22002', level: 6, maxLevel: 10, baseLevelKnown: true }] } }));
    assert.equal(await page.locator('#account-talent').count(), 0);
    assert((await page.locator('#account-plan-mount').innerText()).includes('did not provide named'));
    assert(!await page.locator('#planner-from').isDisabled());
    await page.evaluate(() => window.setAccountFixture({ ...window.mockAccount, characterDetail: { avatarId: '10000022', status: 'available', busy: false, updatedAt: Date.now(), talents: [
      { id: '22002', name: 'Skyward Sonnet', level: 6, maxLevel: 10, baseLevelKnown: true },
      { id: '22003', name: "Wind's Grand Ode", level: 8, maxLevel: 10, baseLevelKnown: true },
      { id: 'bonus-only', name: 'Unverified display-level fixture', level: 9, maxLevel: 10, baseLevelKnown: false }
    ] } }));
    assert.equal(await page.locator('#account-talent option').count(), 3);
    assert.equal(await page.locator('#account-talent').inputValue(), '');
    assert(!(await page.locator('#account-talent').innerText()).includes('Unverified display'));
    await page.locator('#planner-talent-count').selectOption('2');
    await page.locator('#account-talent').selectOption('22002');
    assert(!await page.locator('#planner-from').isDisabled());
    assert((await page.locator('#account-plan-mount').innerText()).includes('talent count of 1'));
    assert.equal((await planCalls()).length, beforeTalent);
    await page.locator('#planner-talent-count').selectOption('1');
    assert.equal(await page.locator('#planner-from').inputValue(), '6');
    assert(await page.locator('#planner-from').isDisabled());
    assert(await page.locator('#planner-account-exp-note').isHidden());
    assert(!(await page.locator('#plan-notes').innerText()).includes('EXP already filled'));
    assert.equal(await page.locator('#owned-mora').inputValue(), '12345');
    await waitPlanCount(beforeTalent + 1);
    const talentRequest = await lastRequest();
    assert.equal(talentRequest.kind, 'talent'); assert.equal(talentRequest.avatarId, '10000022'); assert.equal(talentRequest.talentId, '22002'); assert.equal(talentRequest.toLevel, 10);
    assert.deepEqual(Object.keys(talentRequest).sort(), ['avatarId', 'kind', 'requestKey', 'talentId', 'toLevel']);
    await page.evaluate(request => window.finishAccountPlan(request, [{ name: 'Philosophies of Ballad', required: 20, missing: 3 }]), talentRequest);
    assert.equal(await page.locator('#account-plan-mount .account-material-row span').innerText(), '3');
    await page.locator('#account-plan-mount').screenshot({ path: path.join(out, 'wishkeep-account-talent-mocked.png'), animations: 'disabled' });
    checks.push('Talent details load and retry safely; unnamed or unverified bonus levels remain local, while the selected named talent uses its invested level and exact account ID');

    const requestTimes = await page.evaluate(() => window.planRequestTimes);
    assert(requestTimes.length >= 9);
    for (let index = 1; index < requestTimes.length; index++) assert(requestTimes[index] - requestTimes[index - 1] >= 5150, 'Automatic account checks must respect the native cooldown');
    checks.push('Automatic account checks respect the 5.2-second service cooldown under rapid target, copy and talent changes');

    await page.evaluate(() => {
      const now = Date.now();
      window.mockReminders = { ...window.mockReminders, server: 'europe', serverSource: 'hoyolab', resin: { source: 'hoyolab', sourceStatus: 'fresh', current: 50, recordedAt: now, estimated: 50, threshold: 180, enabled: false, thresholdAt: now + 130 * 480000 - 240000, fullAt: now + 150 * 480000 - 240000, capacity: 200, minutesPerResin: 8 } };
      window.onNativeReminderState(window.mockReminders);
    });
    await page.locator('#header-reminders').click();
    assert.equal(await page.locator('#resin-estimated').innerText(), '50'); assert(await page.locator('#resin-current').isDisabled()); assert(await page.locator('#reminder-server').isDisabled());
    assert.equal(await page.locator('#reminder-server').inputValue(), 'europe'); assert(!await page.locator('#resin-threshold').isDisabled());
    assert.equal(await page.locator('#resin-save').innerText(), 'Save alert settings');
    const phase = await page.evaluate(() => { const r = window.mockReminders; return [WishJourney.today(r, r.resin.recordedAt + 239999).estimated, WishJourney.today(r, r.resin.recordedAt + 240000).estimated]; });
    assert.deepEqual(phase, [50, 51]);
    const recordedAt = await page.evaluate(() => window.mockReminders.resin.recordedAt);
    await page.locator('#resin-threshold').fill('175'); await page.locator('#resin-enabled').check(); await page.locator('#resin-save').click();
    const preferences = await page.evaluate(() => window.calls.filter(call => call[0] === 'updateReminders').at(-1)[1]);
    assert.deepEqual(preferences, { action: 'resinPreferences', threshold: 175, enabled: true });
    assert.equal(await page.evaluate(() => window.mockReminders.resin.recordedAt), recordedAt);
    assert.equal(await page.evaluate(() => window.mockReminders.resin.current), 50);
    checks.push('Account resin preserves the precise recovery phase, locks its reading/server and saves alert preferences without replacing the reading');

    await page.evaluate(() => { window.mockReminders.resin = { ...window.mockReminders.resin, current: 235, estimated: 235, fullAt: Date.now() }; window.onNativeReminderState(window.mockReminders); });
    assert.equal(await page.locator('#resin-estimated').innerText(), '235'); assert.equal(await page.locator('#resin-progress').evaluate(e => e.style.width), '100%');
    await page.locator('[data-page=overview]').click(); assert.equal(await page.locator('#journey-resin').innerText(), '235 / 200');
    await page.evaluate(() => { window.mockReminders.serverSource = 'manual'; window.mockReminders.resin.source = 'hoyolab_disconnected'; window.onNativeReminderState(window.mockReminders); });
    await page.locator('#header-reminders').click(); assert((await page.locator('#resin-source-note').innerText()).includes('Account disconnected')); assert(!await page.locator('#resin-current').isDisabled());
    await page.evaluate(() => { window.mockReminders.resin = { ...window.mockReminders.resin, source: 'hoyolab', sourceStatus: 'stale', current: null }; window.onNativeReminderState(window.mockReminders); });
    assert.equal(await page.locator('#resin-estimated').innerText(), '—'); assert.equal(await page.locator('#resin-current').inputValue(), '');
    assert((await page.locator('#resin-source-badge').innerText()).includes('REFRESH NEEDED'));
    checks.push('Real over-capacity values are retained, disconnected readings are cached, stale sources are labeled and invalid resin is not invented as zero');

    await page.locator('[data-page=sync]').click();
    await page.evaluate(() => {
      window.detachedRefresh = document.getElementById('account-refresh');
      window.lastAccountEvent = null; window.lastWishEvent = null; window.lastReminderEvent = null;
      document.addEventListener('wishkeep:account-state', event => window.lastAccountEvent = event.detail);
      document.addEventListener('wishkeep:state', event => window.lastWishEvent = event.detail);
      document.addEventListener('wishkeep:reminder-state', event => window.lastReminderEvent = event.detail);
    });
    await page.locator('[data-page=overview]').click(); await page.locator('#try-demo').click();
    const beforeDemo = await page.evaluate(() => window.calls.length);
    await page.evaluate(() => { window.detachedRefresh.click(); window.onNativeAccountState(window.mockAccount); window.onNativeState({ uid: '800000001', total: 0, wishes: [] }); window.onNativeReminderState(window.mockReminders); });
    assert.equal(await page.locator('#account-overview-mount').innerText(), '');
    assert.equal(await page.evaluate(() => WishAccount.snapshot().demo), true);
    assert.equal(await page.evaluate(() => window.lastAccountEvent.demo), true);
    assert(!JSON.stringify(await page.evaluate(() => window.lastWishEvent)).includes('800000001'));
    assert.deepEqual(await page.evaluate(() => window.lastReminderEvent.resin), {});
    await page.locator('[data-page=sync]').click(); assert((await page.locator('#account-sync-mount').innerText()).includes('Hidden in demo'));
    assert(!(await page.locator('#account-sync-mount').innerText()).includes('Fixture Traveler'));
    assert.equal(await page.locator('#account-connect').count(), 0);
    await page.locator('[data-page=planner]').click(); assert.equal(await page.locator('#account-plan-mount').innerText(), '');
    assert.equal(await page.evaluate(id => WishkeepFeatures.applyAccountCurrent({ kind: 'character', entityId: id, fromLevel: 80 }), ids.venti), false);
    await page.locator('#header-reminders').click(); assert.equal(await page.locator('#resin-estimated').innerText(), '—'); assert(await page.locator('#resin-form').isHidden());
    await page.waitForTimeout(550); assert.equal(await page.evaluate(() => window.calls.length), beforeDemo);
    await page.locator('#exit-demo').click(); await page.locator('[data-page=sync]').click();
    checks.push('Demo hides actual account data and source readings, removes actual UID from UI events and blocks stale controls or pending account writes');

    const beforeDisconnect = await page.evaluate(() => window.calls.filter(call => call[0] === 'disconnectAccount').length);
    await page.locator('#account-disconnect').click();
    assert.equal(await page.evaluate(() => window.calls.filter(call => call[0] === 'disconnectAccount').length), beforeDisconnect);
    confirmDisconnect = true; await page.locator('#account-disconnect').click();
    assert.equal(await page.evaluate(() => window.calls.filter(call => call[0] === 'disconnectAccount').length), beforeDisconnect + 1);
    assert.equal(await page.locator('#account-sync-mount .account-profile').count(), 0);
    checks.push('Disconnect requires the explicit confirmation and removes cached profile from the interface');

    await page.evaluate(() => window.showConnected());
    for (const width of [320, 360, 393, 480, 900]) {
      await page.setViewportSize({ width, height: 852 });
      for (const tab of ['overview', 'sync', 'planner']) {
        await page.locator('[data-page=' + tab + ']').click();
        if (await page.evaluate(() => document.documentElement.scrollWidth > innerWidth)) overflow.push({ width, tab });
      }
      await page.locator('#header-reminders').click();
      if (await page.evaluate(() => document.documentElement.scrollWidth > innerWidth)) overflow.push({ width, tab: 'reminders' });
    }
    await page.setViewportSize({ width: 393, height: 852 }); await page.emulateMedia({ reducedMotion: 'reduce' });
    await page.evaluate(() => window.setAccountFixture({ ...window.connectedFixture, busy: true })); await page.locator('[data-page=sync]').click();
    assert.equal(await page.locator('#account-sync-mount .account-badge.busy').evaluate(e => getComputedStyle(e).animationName), 'none');
    assert.equal(await page.locator('.app-shell').evaluate(e => getComputedStyle(e).backgroundColor), 'rgb(248, 245, 237)');
    checks.push('Integrated Journal account screens fit all tested mobile widths and honor reduced motion');

    const report = { result: errors.length || overflow.length ? 'FAIL' : 'PASS', checks, errors, overflow, evidenceNote: 'Desktop Chrome headless-shell; native account data and callbacks are synthetic fixtures. Actual bundled UI, catalog, images and calculation modules were exercised. No live account, game service, Android phone or model provider was contacted.', screenshots: ['wishkeep-account-connected-mocked.png', 'wishkeep-account-sync-mocked.png', 'wishkeep-account-plan-mocked.png', 'wishkeep-account-talent-mocked.png'].map(file => path.join(out, file)) };
    fs.writeFileSync(path.join(out, 'account-ui-results.json'), JSON.stringify(report, null, 2));
    console.log(JSON.stringify(report, null, 2));
    assert.equal(errors.length, 0); assert.equal(overflow.length, 0);
  } catch (error) {
    fs.writeFileSync(path.join(out, 'account-ui-results.json'), JSON.stringify({ result: 'FAIL', checks, errors: errors.concat(error.message), overflow, evidenceNote: 'Synthetic native fixtures; not a live Android or account test.' }, null, 2));
    throw error;
  } finally { if (browser) await browser.close(); await new Promise(resolve => server.close(resolve)); }
})().catch(error => { console.error(error); process.exitCode = 1; });
