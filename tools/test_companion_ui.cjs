const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const http = require('node:http');
const { chromium } = require('playwright-core');

// This tests the shipped interface against the native bridge's normalized contracts.
// It neither connects an account nor opens external services or an Android calendar.
const evidenceNote = 'Synthetic native bridge in desktop Chromium with phone-sized viewports. No live account, Android device, reward claim, external page, or calendar insertion was tested.';
const tabs = ['records', 'teams', 'catalog', 'schedule', 'tasks', 'guides', 'official'];
const privateDrafts = {
  '#companion-team-name': 'PRIVATE_UNSAVED_TEAM',
  '#companion-team-notes': 'PRIVATE_UNSAVED_ROTATION',
  '#companion-task-title': 'PRIVATE_UNSAVED_TASK',
  '#companion-task-notes': 'PRIVATE_UNSAVED_TASK_NOTES',
  '#companion-event-title': 'PRIVATE_UNSAVED_EVENT',
  '#companion-event-notes': 'PRIVATE_UNSAVED_EVENT_NOTES',
  '#companion-event-start': '2026-12-08T18:30',
  '#companion-event-end': '2026-12-08T19:30',
  '#companion-bookmark-title': 'PRIVATE_UNSAVED_BOOKMARK',
  '#companion-bookmark-notes': 'PRIVATE_UNSAVED_ROUTE_NOTES',
  '#companion-bookmark-url': 'https://example.com/PRIVATE_UNSAVED_ROUTE'
};

(async () => {
  const assets = path.resolve(__dirname, '../app/src/main/assets');
  const out = path.resolve(process.env.WISHKEEP_TEST_OUTPUT || path.join(__dirname, '../app/build/ui-tests'));
  fs.mkdirSync(out, { recursive: true });
  const reportPath = path.join(out, 'companion-ui-results.json');
  const checks = [], failures = [], browserErrors = [], blockedRequests = [];
  const scenarioFilter = process.env.WISHKEEP_COMPANION_FILTER ? new RegExp(process.env.WISHKEEP_COMPANION_FILTER, 'i') : null;
  const accessibility = { status: 'not_run', screens: [], note: 'Optional targeted automated scan; this is not a physical-device or TalkBack review.' };
  fs.writeFileSync(reportPath, JSON.stringify({ result: 'RUNNING', evidenceNote }, null, 2));
  const server = http.createServer((req, res) => {
    const pathname = new URL(req.url, 'http://127.0.0.1').pathname;
    const name = pathname === '/' ? 'index.html' : pathname.slice(1);
    if (!/^(?:[a-z-]+\.(?:html|css|js)|art\/(?:characters|weapons)\/[a-z0-9_-]+\.(?:png|webp))$/.test(name) || !fs.existsSync(path.join(assets, name))) {
      res.writeHead(404); res.end(); return;
    }
    res.setHeader('Content-Type', name.endsWith('.js') ? 'application/javascript' : name.endsWith('.css') ? 'text/css' : name.endsWith('.png') ? 'image/png' : name.endsWith('.webp') ? 'image/webp' : 'text/html');
    res.end(fs.readFileSync(path.join(assets, name)));
  });
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
  const origin = 'http://127.0.0.1:' + server.address().port;
  let browser;

  async function fixturePage() {
    const context = await browser.newContext({ viewport: { width: 393, height: 852 }, isMobile: true, hasTouch: true, timezoneId: 'Asia/Colombo', reducedMotion: 'reduce' });
    await context.route('**/*', route => {
      if (new URL(route.request().url()).origin === origin) return route.continue();
      blockedRequests.push(route.request().url());
      return route.abort();
    });
    const page = await context.newPage();
    page.setDefaultTimeout(5000);
    page.on('pageerror', error => browserErrors.push(error.message));
    await page.addInitScript(() => {
      const clone = value => JSON.parse(JSON.stringify(value));
      window.calls = [];
      window.__companionXss = false;
      window.mockNow = Date.parse('2026-12-06T19:59:59Z');
      Date.now = () => window.mockNow;
      const now = Date.now();
      const source = data => ({ status: 'available', updatedAt: now - 120000, message: 'Synthetic native source fixture.', busy: false, data });
      window.emptyWorkspace = { version: 1, revision: 7, updatedAt: now - 300000, teams: [], checklist: [], bookmarks: [], events: [], error: '' };
      window.mockWorkspace = clone(window.emptyWorkspace);
      window.mockAccount = {
        configured: true, loaded: true, autoSync: true, busy: false, status: 'ready', error: '', lastSync: now - 120000,
        role: { uid: '800000001', region: 'os_asia', nickname: 'PRIVATE_ACCOUNT_FIXTURE', level: 58 }, roles: [],
        sections: { characters: { status: 'available', updatedAt: now - 120000 }, notes: { status: 'available', updatedAt: now - 120000 }, calculator: { status: 'unavailable', updatedAt: 0 } },
        characters: [
          { id: '10000022', name: 'Venti', level: 80, ascension: 6, weapon: { id: '15402', name: 'The Stringless', level: 80 } },
          { id: '10000016', name: 'Diluc', level: 80, ascension: 6 },
          { id: '10000032', name: 'Bennett', level: 70, ascension: 5 }
        ],
        notes: { commissions: { completed: 0, total: 4, rewardClaimed: false }, expeditions: [{ status: 'Finished', remainingSeconds: 0 }], realmCurrency: { current: 0, capacity: 2400 } },
        chronicle: {
          overview: source({ stats: { achievements: 0, daysActive: 412, characters: 3, waypoints: 128, commonChests: 240, oculi: { anemo: 0, electro: 38 } }, exploration: [{ id: '1', name: 'Mondstadt', exploredPercent: 100 }, { id: '2', name: 'Liyue', exploredPercent: 65.4 }], teapot: { level: 10, comfort: 20000, items: 432, comfortName: 'Fit for a King' } }),
          abyss: source({ unlocked: true, season: '202612', startAt: now - 86400000, endAt: now + 86400000, battles: 17, wins: 8, stars: 9, bestFloor: '12-1', floors: [{ floor: 12, stars: 6, maxStars: 9, chambers: [{ chamber: 1, stars: 3, maxStars: 3, battles: [{ half: 1, at: now - 3600000, characters: [{ id: '10000016', name: 'Diluc', level: 80 }] }] }] }] }),
          abyssPrevious: source({ unlocked: false }),
          theater: source({ unlocked: true, periods: [{ scheduleId: '13', startAt: now - 86400000, endAt: now + 86400000, hasData: true, hasDetails: true, stats: { difficulty: 4, maxAct: 10, medals: 8, assists: 1 }, acts: [{ round: 1, medal: true, characters: [{ id: '10000022', name: 'Venti', level: 80 }] }] }] }),
          onslaught: source({ periods: [{ scheduleId: '7', name: 'Fixture Stygian season', startAt: now - 86400000, endAt: now + 86400000, single: { hasData: true, bestDifficulty: 5, bestSeconds: 67, challenges: [{ name: 'Fixture boss', seconds: 22, characters: [{ id: '10000016', name: 'Diluc' }] }] }, coop: { hasData: false } }] }),
          tcg: source({ characterCards: 42, actionCards: 0, totalCharacterCards: 58, totalActionCards: 190, level: 10, nickname: 'PRIVATE_CARD_NICKNAME', covers: [] }),
          diary: source({ month: 12, scope: 'Income recorded by Traveler\'s Diary; these amounts are not your current wallet balance.', income: { primogems: 1280, mora: 987654, previousPrimogems: 900, previousMora: 1000000 }, dailyIncome: { primogems: 0, mora: 0 }, categories: [{ id: '1', name: 'Commissions', amount: 1280, percent: 100 }], availableMonths: [10, 11, 12] }),
          calendar: source({ banners: [{ id: '100', name: 'Fixture character banner', kind: 'character', version: 'fixture', startAt: now - 86400000, endAt: now + 86400000, characters: [{ id: '10000022', name: 'Venti', rarity: 5 }] }], events: [{ id: '101', name: 'Fixture active event', description: 'A synthetic official event.', startAt: now - 3600000, endAt: now + 3600000, finished: false, rewards: [{ name: 'Primogem', count: 60 }] }, { id: '102', name: 'Fixture ended event', startAt: now - 7200000, endAt: now - 3600000, finished: true }] }),
          news: source({ items: [{ id: '201', title: 'Fixture maintenance notice', summary: 'Synthetic announcement summary.', category: 'Notices', startText: '2026-12-06 08:00:00' }], truncated: false }),
          webEvents: source({ items: [{ id: '301', title: 'Fixture web event', summary: 'Synthetic community event.', startText: '2026-12-06', endText: '2026-12-15', url: 'https://www.hoyolab.com/article/1680746' }], firstPageOnly: true, limit: 15 }),
          checkIn: source({ signedToday: false, daysClaimed: 0, scope: 'HoYoLAB account check-in status. Claim rewards on the official page.', rewards: [{ name: 'Mora', count: 20000 }, { name: 'Primogem', count: 20 }] })
        }
      };
      window.baseAccountFixture = clone(window.mockAccount);
      window.mockReminders = { server: 'asia', serverSource: 'account', serverDay: 7, serverResetAt: now + 1000, notificationPermission: true, farmingEnabled: false, materials: [], error: '', resin: { source: 'account', current: 0, recordedAt: now, estimated: 0, threshold: 180, enabled: false, capacity: 200, minutesPerResin: 8, fullAt: now + 96000000, thresholdAt: now + 86400000 } };
      window.setWorkspaceFixture = value => { window.mockWorkspace = clone(value); window.onNativeCompanionState(clone(value)); };
      window.setAccountFixture = value => { window.mockAccount = clone(value); window.onNativeAccountState(clone(value)); };
      window.setReminderFixture = value => { window.mockReminders = clone(value); window.onNativeReminderState(clone(value)); };
      window.open = (url, target, features) => { window.calls.push(['openExternal', String(url), target, features]); return null; };
      const record = name => (...args) => window.calls.push([name, ...args]);
      window.WishKeep = {
        getState: () => JSON.stringify({ uid: '', total: 0, wishes: [], banners: [], hasConnection: false, connectionStatus: 'disconnected', autoSync: false }),
        getAccountState: () => JSON.stringify(window.mockAccount),
        getCompanionState: () => JSON.stringify(window.mockWorkspace),
        getReminderState: () => JSON.stringify(window.mockReminders),
        getPlannerState: () => JSON.stringify({ version: 1, plans: [], activeId: '', error: '' }),
        getJourneyState: () => JSON.stringify({ wallet: { primogems: 0, intertwined: 0, acquaint: 0, banner: '301' }, updatedAt: 0, error: '' }),
        getAiState: () => JSON.stringify({ configured: false, messages: [], error: '', busy: false }),
        saveCompanionState: raw => {
          const next = JSON.parse(raw); window.calls.push(['saveCompanionState', clone(next)]);
          if (next.revision !== window.mockWorkspace.revision) {
            setTimeout(() => window.onNativeCompanionState({ ...clone(window.mockWorkspace), error: 'Synthetic stale revision rejected.' }), 0); return;
          }
          window.mockWorkspace = { ...clone(next), revision: next.revision + 1, updatedAt: Date.now(), error: '' };
          const result = clone(window.mockWorkspace);
          setTimeout(() => window.onNativeCompanionState(result), 0);
        },
        refreshChronicle: record('refreshChronicle'),
        openSource: record('openSource'),
        sendAiMessage: record('sendAiMessage'),
        refreshAccount: record('refreshAccount'), connectAccount: record('connectAccount'),
        importCompanionFile: record('importCompanionFile'), exportCompanionFile: record('exportCompanionFile'),
        requestCompanionWidget: record('requestCompanionWidget'), addCompanionCalendarEvent: record('addCompanionCalendarEvent'),
        savePlannerState: record('savePlannerState'), saveJourneyState: record('saveJourneyState'), updateReminders: record('updateReminders'),
        setAccountAutoSync: record('setAccountAutoSync'), selectAccountRole: record('selectAccountRole'),
        openAccountTools: record('openAccountTools'), requestReminderPermission: record('requestReminderPermission'),
        connect: record('connect'), sync: record('sync'), setAutoSync: record('setAutoSync'),
        importFile: record('importFile'), exportFile: record('exportFile'), disconnect: record('disconnect'), clearData: record('clearData')
      };
    });
    await page.goto(origin);
    await page.waitForFunction(() => Boolean(window.WishkeepCompanion && window.onNativeCompanionState));
    await page.locator('#open-toolbox').click();
    assert(await page.locator('#page-toolbox').isVisible());
    return { page, context };
  }
  async function tab(page, name) {
    if (await page.locator('#page-toolbox').isHidden()) { await page.locator('.bottom-nav [data-page=overview]').click(); await page.locator('#open-toolbox').click(); }
    await page.locator('#companion-tab-' + name).click(); assert(await page.locator('#companion-panel-' + name).isVisible());
  }
  async function calls(page, method) { return page.evaluate(name => window.calls.filter(call => call[0] === name), method); }
  async function savedCount(page) { return (await calls(page, 'saveCompanionState')).length; }
  async function waitSave(page, before) { await page.waitForFunction(count => window.calls.filter(call => call[0] === 'saveCompanionState').length > count, before); await page.waitForFunction(() => !window.mockWorkspace.error && WishkeepCompanion.snapshot().revision === window.mockWorkspace.revision); }
  async function workspace(page) { return page.evaluate(() => window.mockWorkspace); }
  async function emptyWorkspace(page) { await page.evaluate(() => window.setWorkspaceFixture(window.emptyWorkspace)); }
  async function catalogIds(page, names) { return page.evaluate(values => Object.fromEntries(values.map(name => [name, WishCompanion.catalog('character').find(row => row.name === name).id])), names); }
  async function assertPrivateNotVisible(page) {
    assert(!/PRIVATE_/.test(await page.locator('#page-toolbox').innerText()), 'Demo must not display saved private records or callback errors');
    const values = await page.locator('#page-toolbox input:visible, #page-toolbox textarea:visible').evaluateAll(nodes => nodes.map(node => node.value));
    assert(values.every(value => !/PRIVATE_/.test(value)), 'Demo must hide unsaved private form values as well as saved cards');
  }
  async function scenario(name, run) {
    if (scenarioFilter && !scenarioFilter.test(name)) return;
    let current;
    try { current = await fixturePage(); await run(current.page); checks.push(name); }
    catch (error) {
      const file = 'companion-failure-' + (failures.length + 1) + '.png';
      if (current) await current.page.screenshot({ path: path.join(out, file), fullPage: true, animations: 'disabled' }).catch(() => {});
      failures.push({ check: name, message: error.message, screenshot: current ? file : undefined });
    } finally { if (current) await current.context.close(); }
  }
  try {
    assert(fs.existsSync(path.join(assets, 'companion.js')), 'The companion UI must exist before this suite can run.');
    browser = await chromium.launch({ executablePath: process.env.WISHKEEP_BROWSER || undefined, headless: true, args: ['--no-sandbox'] });

    await scenario('All seven toolbox tabs support selection, linked panels, keyboard navigation and narrow-phone layouts', async page => {
      assert.equal(await page.locator('#companion-nav [role=tab]').count(), 7);
      for (const name of tabs) {
        await tab(page, name);
        assert.equal(await page.locator('#companion-nav [aria-selected="true"]').count(), 1);
        assert.equal(await page.locator('#companion-nav [tabindex="0"]').count(), 1);
        assert.equal(await page.locator('#companion-tab-' + name).getAttribute('aria-selected'), 'true');
        assert.equal(await page.locator('#companion-panel-' + name).getAttribute('aria-labelledby'), 'companion-tab-' + name);
        assert.equal(await page.locator('.companion-panel:not([hidden])').count(), 1);
        await page.setViewportSize({ width: 320, height: 852 });
        assert.equal(await page.evaluate(() => document.documentElement.scrollWidth > innerWidth), false, name + ' must not overflow the phone viewport');
      }
      await page.locator('#companion-tab-records').focus();
      await page.keyboard.press('ArrowRight');
      assert.equal(await page.evaluate(() => document.activeElement.id), 'companion-tab-teams');
      assert(await page.locator('#companion-panel-teams').isVisible());
      await page.keyboard.press('End'); assert.equal(await page.evaluate(() => document.activeElement.id), 'companion-tab-official');
      await page.keyboard.press('ArrowRight'); assert.equal(await page.evaluate(() => document.activeElement.id), 'companion-tab-records');
      await page.keyboard.press('ArrowLeft'); assert.equal(await page.evaluate(() => document.activeElement.id), 'companion-tab-official');
      await page.keyboard.press('Home'); assert.equal(await page.evaluate(() => document.activeElement.id), 'companion-tab-records');
      await page.screenshot({ path: path.join(out, 'wishkeep-companion-records-mocked.png'), animations: 'disabled' });
      await page.locator('#toolbox-back').click(); assert(await page.locator('#page-overview').isVisible());
    });

    await scenario('Account records render native values, preserve unknown versus zero, and refresh the chosen source/month', async page => {
      const body = page.locator('#companion-record-body');
      assert((await body.innerText()).includes('Mondstadt')); assert((await body.innerText()).includes('65.4'));
      const achievement = body.locator('.companion-stat').filter({ has: page.locator('span', { hasText: /^Achievements$/ }) });
      assert.equal(await achievement.locator('strong').innerText(), '0', 'An observed zero is a real reading');
      const domain = body.locator('.companion-stat').filter({ has: page.locator('span', { hasText: /^Domains$/ }) });
      assert.match(await domain.locator('strong').innerText(), /^(—|Not shared|Unknown)$/);
      await page.locator('#companion-refresh-record').click();
      assert.equal((await calls(page, 'refreshChronicle')).at(-1)[1], 'overview');
      const sources = [
        ['abyss', /12-1/], ['abyssPrevious', /locked|not unlocked/i], ['theater', /10/],
        ['onslaught', /Fixture Stygian season/], ['tcg', /42/], ['diary', /1,280/],
        ['news', /Fixture maintenance notice/], ['webEvents', /Fixture web event/], ['checkIn', /Not claimed/]
      ];
      for (const [source, expected] of sources) {
        await page.locator('#companion-record-source').selectOption(source);
        assert.match(await body.innerText(), expected, source + ' must render its normalized native data');
      }
      await page.locator('#companion-record-source').selectOption('diary');
      assert.match(await body.innerText(), /income|earned/i);
      assert.match(await body.innerText(), /not.*(?:wallet|balance)|not your current/i);
      await page.locator('#companion-diary-month').selectOption('11');
      await page.locator('#companion-refresh-record').click();
      assert.deepEqual((await calls(page, 'refreshChronicle')).at(-1), ['refreshChronicle', 'diary', 11]);
      await page.evaluate(() => {
        window.mockAccount.chronicle.overview = { status: 'blocked', updatedAt: 0, message: 'Fixture permission required.', busy: false, data: null };
        window.setAccountFixture(window.mockAccount);
      });
      await page.locator('#companion-record-source').selectOption('overview');
      assert.equal(await body.locator('.companion-stat').count(), 0, 'Missing account data must not become invented zero statistics');
      assert.match(await page.locator('#companion-record-status').innerText(), /permission|blocked/i);
      await page.evaluate(() => { window.mockAccount.chronicle.overview.busy = true; window.setAccountFixture(window.mockAccount); });
      assert(await page.locator('#companion-refresh-record').isDisabled(), 'A busy source must not offer a second identical refresh');
    });

    await scenario('Hostile account titles and saved notes stay text, and unsafe links cannot launch', async page => {
      const hostile = '<img src=x onerror="window.__companionXss=true">';
      await page.evaluate(value => {
        window.mockAccount.chronicle.news.data.items[0].title = value;
        window.mockAccount.chronicle.news.data.items[0].summary = '<svg onload="window.__companionXss=true">';
        window.mockAccount.chronicle.webEvents.data.items = [
          { id: 'bad1', title: 'Hostile event URL', summary: value, url: 'javascript:window.__companionXss=true' },
          { id: 'bad2', title: 'Credential event URL', url: 'https://www.hoyolab.com/?authkey=PRIVATE_SECRET' }
        ];
        window.setAccountFixture(window.mockAccount);
      }, hostile);
      await page.locator('#companion-record-source').selectOption('news');
      assert((await page.locator('#companion-record-body').innerText()).includes(hostile));
      assert.equal(await page.locator('#companion-record-body img, #companion-record-body svg').count(), 0);
      await page.locator('#companion-record-source').selectOption('webEvents');
      for (const button of await page.locator('#companion-record-body button').all()) if (await button.isEnabled()) await button.click();
      assert.equal(await page.evaluate(() => window.__companionXss), false);
      const opened = await calls(page, 'openSource');
      assert(opened.every(call => !/javascript:|authkey|PRIVATE_SECRET/i.test(call[1])));
      await tab(page, 'guides');
      await page.locator('#companion-bookmark-title').fill(hostile);
      await page.locator('#companion-bookmark-notes').fill(hostile);
      const unsafe = ['javascript:alert(1)', 'http://example.com/guide', 'https://user:secret@example.com/guide', 'https://example.com/?access_token=PRIVATE_SECRET', 'https://example.com/?authkey=PRIVATE_SECRET'];
      for (const url of unsafe) {
        const before = await savedCount(page);
        await page.locator('#companion-bookmark-url').fill(url);
        await page.locator('#companion-bookmark-form button[type=submit]').click();
        assert.equal(await savedCount(page), before, 'Unsafe bookmark must not be passed to native storage: ' + url);
      }
      const before = await savedCount(page);
      await page.locator('#companion-bookmark-url').fill('https://example.com/public-guide');
      await page.locator('#companion-bookmark-form button[type=submit]').click(); await waitSave(page, before);
      assert((await page.locator('#companion-bookmark-list').innerText()).includes(hostile));
      assert.equal(await page.locator('#companion-bookmark-list img, #companion-bookmark-list svg').count(), 0);
      assert.equal(await page.evaluate(() => window.__companionXss), false);
    });

    await scenario('Teams save and edit without duplication, show composition, and filter matched owned characters', async page => {
      await emptyWorkspace(page); await tab(page, 'teams');
      const ids = await catalogIds(page, ['Venti', 'Diluc', 'Bennett', 'Xingqiu']);
      await page.locator('#companion-team-owned').check();
      const owned = await page.locator('#companion-team-slot-0 option').allTextContents();
      assert(owned.some(name => name.includes('Venti'))); assert(owned.some(name => name.includes('Diluc')));
      assert(!owned.some(name => name.includes('Xingqiu')), 'Owned-only filter must not invent ownership from the bundled catalog');
      await page.locator('#companion-team-owned').uncheck();
      await page.locator('#companion-team-name').fill('Fixture vaporize team');
      await page.locator('#companion-team-notes').fill('Bennett first, then the remaining rotation.');
      for (const [index, name] of ['Diluc', 'Bennett', 'Xingqiu', 'Venti'].entries()) await page.locator('#companion-team-slot-' + index).selectOption(ids[name]);
      assert.match(await page.locator('#companion-team-composition').innerText(), /pyro/i);
      assert.match(await page.locator('#companion-team-composition').innerText(), /2/);
      const before = await savedCount(page);
      await page.locator('#companion-team-save').click(); await waitSave(page, before);
      let saved = await workspace(page); assert.equal(saved.teams.length, 1);
      assert.deepEqual(saved.teams[0].characters, [ids.Diluc, ids.Bennett, ids.Xingqiu, ids.Venti]);
      assert.equal(saved.teams[0].notes, 'Bennett first, then the remaining rotation.');
      const teamId = saved.teams[0].id;
      const card = page.locator('#companion-team-list .companion-card').filter({ hasText: 'Fixture vaporize team' });
      assert.equal(await card.locator('.companion-member').count(), 4);
      await card.getByRole('button', { name: /edit/i }).click();
      assert.equal(await page.locator('#companion-team-name').inputValue(), 'Fixture vaporize team');
      await page.locator('#companion-team-name').fill('Fixture revised team');
      const editBefore = await savedCount(page); await page.locator('#companion-team-save').click(); await waitSave(page, editBefore);
      saved = await workspace(page); assert.equal(saved.teams.length, 1); assert.equal(saved.teams[0].id, teamId); assert.equal(saved.teams[0].name, 'Fixture revised team');
      await page.locator('#companion-team-name').fill('Duplicate member should fail');
      await page.locator('#companion-team-slot-0').selectOption(ids.Venti);
      const duplicate = page.locator('#companion-team-slot-1 option').filter({ hasText: /^Venti$/ });
      if (await duplicate.count() && !(await duplicate.isDisabled())) {
        await page.locator('#companion-team-slot-1').selectOption(ids.Venti);
        const duplicateBefore = await savedCount(page); await page.locator('#companion-team-save').click();
        assert.equal(await savedCount(page), duplicateBefore, 'A duplicate member must not be stored');
        assert.match(await page.locator('#companion-error').innerText(), /once|different|duplicate/i);
      }
      await page.locator('#companion-team-list').screenshot({ path: path.join(out, 'wishkeep-companion-teams-mocked.png'), animations: 'disabled' });
    });

    await scenario('Catalog search, element, rarity and weapon category filters select real bundled entries', async page => {
      await tab(page, 'catalog');
      await page.locator('#companion-catalog-search').fill('dIlUc');
      await page.locator('#companion-catalog-rarity').selectOption('5');
      await page.locator('#companion-catalog-element').selectOption('pyro');
      assert.deepEqual(await page.locator('#companion-catalog-list .companion-catalog-item strong').allTextContents(), ['Diluc']);
      await page.locator('#companion-catalog-element').selectOption('anemo');
      assert.equal(await page.locator('#companion-catalog-list .companion-catalog-item').count(), 0);
      await page.locator('#companion-catalog-element').selectOption('pyro');
      await page.locator('#companion-catalog-list .companion-catalog-item').click();
      assert.match(await page.locator('#companion-catalog-detail').innerText(), /Diluc/);
      assert.match(await page.locator('#companion-catalog-detail').innerText(), /material|ascension|talent/i);
      await page.locator('#companion-catalog-kind').selectOption('weapon');
      await page.locator('#companion-catalog-search').fill('Gravestone');
      assert(await page.locator('#companion-element-wrap').isHidden());
      const weapons = await page.locator('#companion-catalog-list .companion-catalog-item strong').allTextContents();
      assert.equal(weapons.length, 1); assert.match(weapons[0], /Wolf.*Gravestone/);
      await page.locator('#companion-catalog-rarity').selectOption('4');
      assert.equal(await page.locator('#companion-catalog-list .companion-catalog-item').count(), 0);
      assert.equal(await savedCount(page), 0, 'Catalog browsing must not rewrite a personal workspace');
    });

    await scenario('Checklist completion follows the selected server 04:00 day/week reset and preserves one-time tasks', async page => {
      await page.evaluate(() => window.setWorkspaceFixture({ ...window.emptyWorkspace, checklist: [
        { id: 'daily-fixture', title: 'Daily fixture task', recurrence: 'daily', doneKey: '2026-12-06', notes: '' },
        { id: 'weekly-fixture', title: 'Weekly fixture task', recurrence: 'weekly', doneKey: '2026-11-30', notes: '' },
        { id: 'once-fixture', title: 'One-time fixture task', recurrence: 'once', doneKey: 'once', notes: '' }
      ] }));
      await tab(page, 'tasks');
      const row = title => page.locator('#companion-task-list .companion-task').filter({ hasText: title });
      assert.notEqual(await row('Daily fixture task').locator('input[type=checkbox]').evaluate(input => getComputedStyle(input).appearance), 'none', 'Checklist boxes must remain visibly drawn despite the global input reset');
      for (const title of ['Daily fixture task', 'Weekly fixture task', 'One-time fixture task']) assert(await row(title).locator('input[type=checkbox]').isChecked());
      assert.match(await page.locator('#companion-task-clock').innerText(), /04:00|4:00|reset/i);
      const beforeReset = await savedCount(page);
      await page.evaluate(() => { window.mockNow += 1000; window.onNativeCompanionState(window.mockWorkspace); });
      await tab(page, 'records'); await tab(page, 'tasks');
      assert.equal(await row('Daily fixture task').locator('input[type=checkbox]').isChecked(), false);
      assert.equal(await row('Weekly fixture task').locator('input[type=checkbox]').isChecked(), false);
      assert(await row('One-time fixture task').locator('input[type=checkbox]').isChecked());
      assert.equal(await savedCount(page), beforeReset, 'Crossing a reset should not rewrite completion history by itself');
      // The UI keeps the old checkbox value while the native vault acknowledges
      // the write, then replaces the row. Wait for that acknowledgment explicitly.
      await row('Daily fixture task').locator('input[type=checkbox]').click(); await waitSave(page, beforeReset);
      assert(await row('Daily fixture task').locator('input[type=checkbox]').isChecked());
      assert.equal((await workspace(page)).checklist.find(task => task.id === 'daily-fixture').doneKey, '2026-12-07');
      const weeklyBefore = await savedCount(page);
      await row('Weekly fixture task').locator('input[type=checkbox]').click(); await waitSave(page, weeklyBefore);
      assert(await row('Weekly fixture task').locator('input[type=checkbox]').isChecked());
      assert.equal((await workspace(page)).checklist.find(task => task.id === 'weekly-fixture').doneKey, '2026-12-07');
      await page.locator('#companion-task-title').fill('New one-time task');
      await page.locator('#companion-task-repeat').selectOption('once');
      const addedBefore = await savedCount(page); await page.locator('#companion-task-form button[type=submit]').click(); await waitSave(page, addedBefore);
      assert.equal((await workspace(page)).checklist.at(-1).recurrence, 'once');
      await page.locator('#companion-pin-widget').click(); assert.equal((await calls(page, 'requestCompanionWidget')).length, 1);
      for (const width of [393, 320]) {
        await page.setViewportSize({ width, height: 852 });
        await page.locator('#companion-task-list').screenshot({ path: path.join(out, 'companion-checklist-controls-' + width + '.png'), animations: 'disabled' });
      }
      const unknownServerBefore = await savedCount(page);
      await page.evaluate(() => {
        window.mockAccount.role.region = 'invalid-server'; window.setAccountFixture(window.mockAccount);
        window.setReminderFixture({ ...window.mockReminders, server: 'invalid-server' });
        window.WishkeepCompanion.refresh();
      });
      assert(await row('Daily fixture task').locator('input[type=checkbox]').isDisabled());
      assert(await row('Weekly fixture task').locator('input[type=checkbox]').isDisabled());
      assert(await row('One-time fixture task').locator('input[type=checkbox]').isEnabled());
      assert.equal(await savedCount(page), unknownServerBefore, 'An unknown server must disable recurring tasks without writing any completion');
    });

    await scenario('Personal dates validate ranges, remain separate from game dates, and open the phone-calendar review action', async page => {
      await tab(page, 'schedule');
      assert((await page.locator('#companion-calendar-list').innerText()).includes('Fixture active event'));
      assert(!(await page.locator('#companion-calendar-list').innerText()).includes('Fixture ended event'));
      await page.locator('#companion-calendar-filter').selectOption('all');
      assert((await page.locator('#companion-calendar-list').innerText()).includes('Fixture ended event'));
      await page.locator('#companion-event-form').evaluate(form => { form.closest('details').open = true; });
      await page.locator('#companion-event-title').fill('Fixture co-op evening');
      await page.locator('#companion-event-start').fill('2026-12-07T18:30');
      await page.locator('#companion-event-end').fill('2026-12-07T17:30');
      await page.locator('#companion-event-notes').fill('Bring the saved exploration team.');
      const before = await savedCount(page); await page.locator('#companion-event-form button[type=submit]').click();
      assert.equal(await savedCount(page), before, 'An end before the start must not be stored');
      await page.locator('#companion-event-end').fill('2026-12-07T19:30');
      await page.locator('#companion-event-form button[type=submit]').click(); await waitSave(page, before);
      const event = (await workspace(page)).events.at(-1);
      assert.equal(event.title, 'Fixture co-op evening'); assert.equal(event.source, 'manual');
      assert.equal(event.startAt, Date.parse('2026-12-07T13:00:00Z')); assert.equal(event.endAt, Date.parse('2026-12-07T14:00:00Z'));
      await page.locator('#companion-calendar-filter').selectOption('personal');
      const list = page.locator('#companion-calendar-list');
      assert(!(await list.innerText()).includes('Fixture active event'));
      const card = list.locator('.companion-card').filter({ hasText: 'Fixture co-op evening' });
      assert.match(await card.innerText(), /personal|manual/i);
      await card.getByRole('button', { name: /add to phone calendar/i }).click();
      const phoneRequest = (await calls(page, 'addCompanionCalendarEvent')).at(-1);
      assert.deepEqual(phoneRequest.slice(0, 4), ['addCompanionCalendarEvent', event.title, event.startAt, event.endAt]);
      assert(phoneRequest[4].includes(event.notes)); assert.match(phoneRequest[4], /Wishkeep.*Personal date/);
      await page.locator('#companion-calendar-refresh').click();
      assert.equal((await calls(page, 'refreshChronicle')).at(-1)[1], 'calendar');
    });

    await scenario('Guide bookmarks persist notes, official tools open HTTPS destinations, and backup actions require review', async page => {
      await tab(page, 'guides');
      await page.locator('#companion-bookmark-title').fill('Fixture mountain route');
      await page.locator('#companion-bookmark-kind').selectOption('route');
      await page.locator('#companion-bookmark-url').fill('https://example.com/public-route');
      await page.locator('#companion-bookmark-notes').fill('Start at the north waypoint.');
      const before = await savedCount(page); await page.locator('#companion-bookmark-form button[type=submit]').click(); await waitSave(page, before);
      const saved = (await workspace(page)).bookmarks[0];
      assert.equal(saved.kind, 'route'); assert.equal(saved.url, 'https://example.com/public-route'); assert.equal(saved.notes, 'Start at the north waypoint.');
      await page.locator('#companion-bookmark-list').getByRole('button', { name: /open/i }).click();
      assert((await calls(page, 'openSource')).some(call => call[1] === saved.url));
      await tab(page, 'official');
      const tools = page.locator('#companion-official-list .companion-tool'); assert((await tools.count()) >= 10);
      await tools.filter({ hasText: 'Teyvat interactive map' }).click();
      assert((await calls(page, 'openSource')).some(call => call[1] === 'https://act.hoyolab.com/ys/app/interactive-map/index.html?lang=en-us'));
      await page.locator('#companion-export').click();
      assert.equal((await calls(page, 'exportCompanionFile')).length, 1, 'An explicit export opens the native save-file review flow');
      for (const [id, method] of [['import', 'importCompanionFile']]) {
        const initial = (await calls(page, method)).length;
        await page.locator('#companion-' + id).click();
        assert(await page.locator('#dialog-backdrop').isVisible());
        assert.equal((await calls(page, method)).length, initial, 'The file picker must wait for explicit review');
        assert.match(await page.locator('#dialog-backdrop').innerText(), /replace|overwrite|saved/i);
        await page.locator('#dialog-cancel').click(); assert.equal((await calls(page, method)).length, initial);
        await page.locator('#companion-' + id).click(); await page.locator('#dialog-confirm').click();
        assert.equal((await calls(page, method)).length, initial + 1);
      }
    });

    await scenario('Team and catalog handoffs preserve unsaved plans and AI drafts, route farming reminders, and remain inactive in Demo', async page => {
      const ids = await catalogIds(page, ['Venti', 'Diluc']);
      await page.evaluate(ids => {
        window.setWorkspaceFixture({ ...window.emptyWorkspace, teams: [{ id: 'handoff-team', name: 'PRIVATE_TEAM_NAME', notes: 'PRIVATE_TEAM_ROTATION', characters: [ids.Venti, ids.Diluc], updatedAt: Date.now() }] });
        window.onNativeAiState({ configured: true, endpoint: 'https://example.com/synthetic-relay', hasAccessToken: true, busy: false, messages: [], error: '' });
      }, ids);
      await page.locator('.bottom-nav [data-page=planner]').click();
      await page.locator('#planner-progress').fill('123');
      const originalEntity = await page.locator('#planner-entity').inputValue();
      assert.match(await page.locator('#saved-plan-status').textContent(), /unsaved/i);
      await tab(page, 'teams');
      const team = page.locator('#companion-team-list .companion-card').filter({ hasText: 'PRIVATE_TEAM_NAME' });
      await team.locator('details').evaluate(details => { details.open = true; });
      await team.getByRole('button', { name: 'Venti · enhancement plan', exact: true }).click();
      assert(await page.locator('#dialog-backdrop').isVisible());
      assert.match(await page.locator('#dialog-backdrop').innerText(), /unsaved.*replaced/i);
      await page.locator('#dialog-cancel').click();
      assert.equal(await page.locator('#planner-entity').inputValue(), originalEntity);
      assert.equal(await page.locator('#planner-progress').inputValue(), '123');
      assert(await page.locator('#page-toolbox').isVisible());
      await team.getByRole('button', { name: 'Venti · enhancement plan', exact: true }).click();
      await page.locator('#dialog-confirm').click();
      assert(await page.locator('#page-planner').isVisible());
      assert.equal(await page.locator('#planner-entity').inputValue(), ids.Venti);
      assert.equal(await page.locator('#planner-kind-character').getAttribute('aria-selected'), 'true');

      await page.locator('#planner-to').selectOption('89');
      await tab(page, 'catalog');
      await page.locator('#companion-catalog-search').fill('Diluc');
      await page.locator('#companion-catalog-list .companion-catalog-item').click();
      await page.locator('#companion-catalog-detail').getByRole('button', { name: 'Plan upgrade', exact: true }).click();
      assert(await page.locator('#dialog-backdrop').isVisible()); await page.locator('#dialog-cancel').click();
      assert.equal(await page.locator('#planner-entity').inputValue(), ids.Venti);
      assert.equal(await page.locator('#planner-to').inputValue(), '89');
      await page.locator('#companion-catalog-detail').getByRole('button', { name: 'Plan upgrade', exact: true }).click();
      await page.locator('#dialog-confirm').click();
      assert(await page.locator('#page-planner').isVisible()); assert.equal(await page.locator('#planner-entity').inputValue(), ids.Diluc);

      await tab(page, 'catalog'); await page.locator('#companion-catalog-search').fill('Venti');
      await page.locator('#companion-catalog-list .companion-catalog-item').click();
      await page.locator('#companion-catalog-detail details').evaluate(details => { details.open = true; });
      const material = page.locator('#companion-catalog-detail .companion-card').filter({ has: page.getByRole('heading', { name: 'Teachings of Ballad', exact: true }) }).last();
      await material.getByRole('button', { name: 'Add farming reminder', exact: true }).click();
      assert(await page.locator('#page-reminders').isVisible());
      const farm = JSON.parse((await calls(page, 'updateReminders')).at(-1)[1]);
      assert.equal(farm.action, 'farm'); assert.equal(farm.enabled, true); assert.equal(farm.material.name, 'Teachings of Ballad');
      assert.deepEqual(farm.material.days, [3, 6, 7]);

      // An existing attached plan is also private draft context. A team question
      // must ask before replacing it, and must clear it after confirmation.
      await page.locator('.bottom-nav [data-page=planner]').click();
      await page.locator('#plan-ask').click(); await page.locator('#dialog-confirm').click();
      assert(await page.locator('#ai-plan-attachment').isVisible());
      await page.locator('#ai-question').fill('PRIVATE_EXISTING_AI_DRAFT');
      await tab(page, 'teams'); await team.getByRole('button', { name: 'Ask the assistant', exact: true }).click();
      assert(await page.locator('#dialog-backdrop').isVisible());
      assert.match(await page.locator('#dialog-backdrop').innerText(), /unsent|nothing is sent/i);
      await page.locator('#dialog-cancel').click();
      assert.equal(await page.locator('#ai-question').inputValue(), 'PRIVATE_EXISTING_AI_DRAFT');
      assert.equal(await page.locator('#ai-plan-attachment').getAttribute('hidden'), null);
      await team.getByRole('button', { name: 'Ask the assistant', exact: true }).click(); await page.locator('#dialog-confirm').click();
      assert(await page.locator('#page-assistant').isVisible());
      const prepared = await page.locator('#ai-question').inputValue();
      assert(prepared.includes('Venti') && prepared.includes('Diluc'));
      assert(!/PRIVATE_|800000001|os_asia|Lv\.?\s*80/i.test(prepared), 'Prepared team questions must include character names, not private team notes or account details');
      assert(await page.locator('#ai-plan-attachment').isHidden());
      assert.equal((await calls(page, 'sendAiMessage')).length, 0, 'Preparing a team question must never send it automatically');

      await page.locator('.bottom-nav [data-page=overview]').click(); await page.locator('#try-demo').click();
      await page.locator('#open-toolbox').click(); await tab(page, 'catalog');
      await page.evaluate(() => { window.calls = []; });
      await page.locator('#companion-catalog-search').fill('Venti'); await page.locator('#companion-catalog-list .companion-catalog-item').click();
      const demoEntity = await page.locator('#planner-entity').inputValue();
      await page.locator('#companion-catalog-detail').getByRole('button', { name: 'Plan upgrade', exact: true }).click();
      assert(await page.locator('#page-toolbox').isVisible()); assert(await page.locator('#dialog-backdrop').isHidden());
      assert.equal(await page.locator('#planner-entity').inputValue(), demoEntity);
      await page.locator('#companion-catalog-detail details').evaluate(details => { details.open = true; });
      await material.getByRole('button', { name: 'Add farming reminder', exact: true }).click();
      assert(await page.locator('#page-toolbox').isVisible());
      await tab(page, 'teams'); await page.locator('#companion-team-name').fill('DEMO_HANDOFF_TEAM');
      await page.locator('#companion-team-slot-0').selectOption(ids.Venti); await page.locator('#companion-team-save').click();
      const demoTeam = page.locator('#companion-team-list .companion-card').filter({ hasText: 'DEMO_HANDOFF_TEAM' });
      await demoTeam.getByRole('button', { name: 'Ask the assistant', exact: true }).click();
      assert(await page.locator('#page-toolbox').isVisible()); assert(await page.locator('#dialog-backdrop').isHidden());
      assert.deepEqual(await page.evaluate(() => window.calls), [], 'Demo handoffs must not start native writes, refreshes, calendar actions, or AI sends');
      await page.locator('#exit-demo').click(); await page.locator('.bottom-nav [data-page=assistant]').click();
      assert.equal(await page.locator('#ai-question').inputValue(), prepared, 'The prepared private question must survive Demo unchanged');
    });

    await scenario('Demo hides saved records and unsaved drafts, blocks native actions, and restores private drafts after late callbacks', async page => {
      const ids = await catalogIds(page, ['Venti']);
      await page.evaluate(venti => window.setWorkspaceFixture({ ...window.emptyWorkspace,
        teams: [{ id: 'private-team', name: 'PRIVATE_SAVED_TEAM', notes: 'PRIVATE_SAVED_ROTATION', characters: [venti], updatedAt: Date.now() }],
        checklist: [{ id: 'private-task', title: 'PRIVATE_SAVED_TASK', recurrence: 'daily', doneKey: '', notes: 'PRIVATE_SAVED_TASK_NOTES' }],
        bookmarks: [{ id: 'private-guide', title: 'PRIVATE_SAVED_GUIDE', kind: 'guide', url: 'https://example.com/PRIVATE_SAVED_URL', notes: 'PRIVATE_SAVED_GUIDE_NOTES' }],
        events: [{ id: 'private-event', title: 'PRIVATE_SAVED_EVENT', source: 'manual', startAt: Date.now() + 3600000, endAt: Date.now() + 7200000, notes: 'PRIVATE_SAVED_EVENT_NOTES' }]
      }), ids.Venti);
      for (const [name, prefix] of [['teams', 'team'], ['tasks', 'task'], ['schedule', 'event'], ['guides', 'bookmark']]) {
        await tab(page, name);
        if (name === 'schedule') await page.locator('#companion-event-form').evaluate(form => { form.closest('details').open = true; });
        for (const [selector, value] of Object.entries(privateDrafts).filter(([selector]) => selector.startsWith('#companion-' + prefix + '-'))) await page.locator(selector).fill(value);
      }
      const realBefore = await workspace(page);
      await page.locator('#toolbox-back').click(); await page.locator('#try-demo').click(); await page.locator('#open-toolbox').click();
      assert(await page.locator('#companion-demo').isVisible());
      await page.evaluate(() => { window.calls = []; });
      for (const name of tabs) { await tab(page, name); await assertPrivateNotVisible(page); }
      await page.evaluate(() => {
        window.mockWorkspace = { ...window.mockWorkspace, revision: window.mockWorkspace.revision + 1, error: 'PRIVATE_LATE_CALLBACK_ERROR' };
        window.mockWorkspace.teams[0].name = 'PRIVATE_UPDATED_SAVED_TEAM';
        window.onNativeCompanionState(window.mockWorkspace);
        window.mockAccount.chronicle.news.data.items[0].title = 'PRIVATE_LATE_NEWS';
        window.onNativeAccountState(window.mockAccount);
      });
      for (const name of tabs) { await tab(page, name); await assertPrivateNotVisible(page); }
      await tab(page, 'teams');
      await page.locator('#companion-team-name').fill('DEMO_ONLY_TEAM');
      await page.locator('#companion-team-slot-0').selectOption(ids.Venti);
      await page.locator('#companion-team-save').click();
      assert((await page.locator('#companion-team-list').innerText()).includes('DEMO_ONLY_TEAM'));
      await tab(page, 'tasks');
      await page.locator('#companion-task-title').fill('DEMO_ONLY_TASK');
      await page.locator('#companion-task-form button[type=submit]').click();
      assert((await page.locator('#companion-task-list').innerText()).includes('DEMO_ONLY_TASK'));
      for (const [name, idsToClick] of [['records', ['companion-refresh-record', 'companion-connect']], ['tasks', ['companion-pin-widget']], ['schedule', ['companion-calendar-refresh']], ['official', ['companion-export', 'companion-import']]]) {
        await tab(page, name);
        for (const id of idsToClick) if (await page.locator('#' + id).isEnabled()) {
          await page.locator('#' + id).click();
          if (await page.locator('#dialog-backdrop').isVisible()) await page.locator('#dialog-confirm').click();
        }
      }
      const demoCalls = await page.evaluate(() => window.calls.filter(call => call[0] !== 'openExternal'));
      assert.deepEqual(demoCalls, [], 'Demo actions must not write, refresh private sources, import, export, or launch native phone actions');
      assert.equal((await workspace(page)).checklist.length, realBefore.checklist.length);
      assert.equal((await workspace(page)).teams.length, realBefore.teams.length);
      await page.locator('#exit-demo').click();
      await page.locator('#open-toolbox').click();
      for (const [name, prefix] of [['teams', 'team'], ['tasks', 'task'], ['schedule', 'event'], ['guides', 'bookmark']]) {
        await tab(page, name);
        for (const [selector, value] of Object.entries(privateDrafts).filter(([selector]) => selector.startsWith('#companion-' + prefix + '-'))) assert.equal(await page.locator(selector).inputValue(), value, 'Restore unsaved private draft ' + selector);
      }
      await tab(page, 'teams');
      assert((await page.locator('#companion-team-list').innerText()).includes('PRIVATE_UPDATED_SAVED_TEAM'));
      assert(!(await page.locator('#companion-team-list').innerText()).includes('DEMO_ONLY_TEAM'));
      await tab(page, 'tasks'); assert(!(await page.locator('#companion-task-list').innerText()).includes('DEMO_ONLY_TASK'));
      assert.equal((await calls(page, 'saveCompanionState')).length, 0);
    });

    // Optional focused scan. Keep axe external to the Android app and normal
    // package dependencies: WISHKEEP_AXE_PATH=/path/to/axe.min.js.
    if (process.env.WISHKEEP_AXE_PATH) {
      assert(fs.existsSync(process.env.WISHKEEP_AXE_PATH), 'WISHKEEP_AXE_PATH must point to the existing local axe script.');
      const { page, context } = await fixturePage();
      try {
        await page.evaluate(fs.readFileSync(process.env.WISHKEEP_AXE_PATH, 'utf8'));
        accessibility.scanner = await page.evaluate(() => axe.version);
        const ids = await catalogIds(page, ['Venti', 'Diluc']);
        await page.evaluate(ids => window.setWorkspaceFixture({ ...window.emptyWorkspace,
          teams: [{ id: 'a11y-team', name: 'Exploration team', notes: 'Use the route saved in Map & guides.', characters: [ids.Venti, ids.Diluc], updatedAt: Date.now() }],
          checklist: [{ id: 'a11y-task', title: 'Check expedition rewards', recurrence: 'daily', doneKey: '', notes: 'A personal checklist item.' }],
          bookmarks: [{ id: 'a11y-bookmark', title: 'Mountain farming route', kind: 'route', url: 'https://example.com/public-route', notes: 'Start at the northern waypoint.' }],
          events: [{ id: 'a11y-date', title: 'Co-op farming session', source: 'manual', startAt: Date.now() + 3600000, endAt: Date.now() + 7200000, notes: 'A personal date.' }]
        }), ids);
        for (const width of [393, 320]) {
          await page.setViewportSize({ width, height: 852 });
          for (const panel of tabs) {
            await tab(page, panel);
            await page.locator('#companion-panel-' + panel + ' details').evaluateAll(nodes => nodes.forEach(node => { node.open = true; }));
            await page.locator('#companion-panel-' + panel).scrollIntoViewIfNeeded();
            const data = await page.evaluate(async () => {
              const result = await axe.run(document, { runOnly: { type: 'tag', values: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa', 'best-practice'] }, resultTypes: ['violations', 'incomplete'] });
              const compact = values => values.map(value => ({ id: value.id, impact: value.impact, help: value.help, helpUrl: value.helpUrl, nodes: value.nodes.map(node => ({ target: node.target, html: node.html, failureSummary: node.failureSummary })) }));
              return { violations: compact(result.violations), incomplete: compact(result.incomplete) };
            });
            accessibility.screens.push({ width, panel, ...data });
            await page.screenshot({ path: path.join(out, 'companion-' + panel + '-' + width + '.png'), animations: 'disabled' });
          }
        }
        accessibility.status = accessibility.screens.some(screen => screen.violations.length) ? 'FAIL' : 'PASS';
        if (accessibility.status === 'FAIL') failures.push({ check: 'Targeted Toolbox accessibility scan', message: 'Confirmed axe violations are recorded in companion-accessibility-results.json.' });
        else checks.push('Targeted axe scan finds no violations across all seven Toolbox panels at 393px and 320px');
      } finally {
        await context.close();
        fs.writeFileSync(path.join(out, 'companion-accessibility-results.json'), JSON.stringify(accessibility, null, 2));
      }
    }
  } catch (error) {
    failures.push({ check: 'Suite setup or execution', message: error.message });
  } finally {
    if (browser) await browser.close();
    await new Promise(resolve => server.close(resolve));
    const report = { result: failures.length || browserErrors.length ? 'FAIL' : 'PASS', checks, failures, browserErrors, blockedRequests, accessibility: { status: accessibility.status, scanner: accessibility.scanner, screens: accessibility.screens.length }, evidenceNote };
    fs.writeFileSync(reportPath, JSON.stringify(report, null, 2));
    console.log(JSON.stringify(report, null, 2));
    if (report.result !== 'PASS') process.exitCode = 1;
  }
})().catch(error => { console.error(error); process.exitCode = 1; });
