const http = require('http');
const fs = require('fs');
const path = require('path');
const assert = require('assert');
const { chromium } = require('playwright-core');

(async () => {
  const root = path.resolve(__dirname, '../app/src/main/assets');
  const out = path.resolve(process.env.WISHKEEP_TEST_OUTPUT || path.join(__dirname, '../app/build/ui-tests'));
  fs.mkdirSync(out, { recursive: true });
  const server = http.createServer((req, res) => {
    const name = req.url === '/' ? 'index.html' : req.url.slice(1);
    if (!['index.html', 'companion.js', 'companion-logic.js', 'companion.css', 'app.css', 'app.js', 'features.css', 'features.js', 'planner.js', 'planner-data.js', 'journey.js', 'journey.css', 'diagnostics.js', 'diagnostics.css', 'art-data.js', 'art-ui.js', 'art-ui.css', 'journal.css', 'journal.js', 'account.css', 'account.js'].includes(name) && !/^art\/(characters|weapons)\/[A-Za-z0-9_-]+\.(png|webp)$/.test(name)) { res.writeHead(404); res.end(); return; }
    if (!fs.existsSync(path.join(root, name))) { res.writeHead(404); res.end(); return; }
    res.setHeader('Content-Type', name.endsWith('.webp') ? 'image/webp' : name.endsWith('.png') ? 'image/png' : name.endsWith('.css') ? 'text/css' : name.endsWith('.js') ? 'application/javascript' : 'text/html');
    res.end(fs.readFileSync(path.join(root, name)));
  }).listen(0, '127.0.0.1');
  await new Promise(resolve => server.once('listening', resolve));
  const url = 'http://127.0.0.1:' + server.address().port;
  const browser = await chromium.launch({ executablePath: process.env.WISHKEEP_BROWSER || undefined, headless: true, args: ['--no-sandbox'] });
  const page = await browser.newPage({ viewport: { width: 393, height: 852 }, deviceScaleFactor: 2, isMobile: true, hasTouch: true });
  const errors = [];
  page.on('pageerror', e => errors.push(e.message));
  page.on('console', m => { if (m.type() === 'error' && !m.text().includes('404')) errors.push(m.text()); });
  await page.goto(url);
  await page.screenshot({ animations: 'disabled', path: out + '/wishkeep-overview.png', fullPage: true });
  assert.equal(await page.locator('#pity-number').innerText(), '58');
  await page.getByRole('tab', { name: 'Weapon Event' }).click();
  assert.equal(await page.locator('#pity-number').innerText(), '22');
  await page.locator('[data-page=history]').click();
  await page.locator('#history-rarity').selectOption('5');
  assert((await page.locator('#history-list .wish-rarity').allTextContents()).every(x => x === '★★★★★'));
  await page.locator('#history-search').fill('Furina');
  assert((await page.locator('#history-list .wish-name').allTextContents()).every(x => x === 'Furina'));
  await page.screenshot({ animations: 'disabled', path: out + '/wishkeep-history.png', fullPage: true });
  await page.locator('[data-page=sync]').click();
  assert(await page.locator('#connect-submit').isDisabled());
  await page.locator('#exit-demo').click();
  assert.equal(await page.locator('#pity-number').innerText(), '—');
  await page.screenshot({ animations: 'disabled', path: out + '/wishkeep-empty.png', fullPage: true });
  await page.locator('[data-page=sync]').click();
  await page.screenshot({ animations: 'disabled', path: out + '/wishkeep-sync.png', fullPage: true });
  await page.locator('#privacy-note').click();
  assert(await page.locator('#dialog-backdrop').isVisible());
  await page.locator('#dialog-confirm').click();
  assert(await page.evaluate(() => window.onNativeBack()));
  assert(await page.locator('#page-overview').isVisible());
  const overflow = [];
  for (const width of [320, 360, 393, 480, 900]) {
    await page.setViewportSize({ width, height: 852 });
    for (const tab of ['overview', 'history', 'sync']) {
      await page.locator('[data-page=' + tab + ']').click();
      if (await page.evaluate(() => document.documentElement.scrollWidth > innerWidth)) overflow.push({ width, tab });
    }
  }
  await page.close();
  const mock = await browser.newPage({ viewport: { width: 393, height: 852 }, deviceScaleFactor: 1, isMobile: true, hasTouch: true });
  mock.on('pageerror', e => errors.push(e.message));
  await mock.addInitScript(() => {
    window.calls = [];
    window.WishKeep = {
      getState: () => JSON.stringify({ uid: '', total: 0, wishes: [] }),
      connect: u => window.calls.push(['connect', u]), sync: () => window.calls.push(['sync']),
      setAutoSync: e => window.calls.push(['auto', e]), disconnect: () => window.calls.push(['disconnect']),
      importFile: () => window.calls.push(['import']), exportFile: () => window.calls.push(['export']),
      clearData: () => window.calls.push(['clear']), openGuide: () => window.calls.push(['guide'])
    };
  });
  await mock.goto(url);
  assert(await mock.locator('#demo-bar').isHidden());
  assert.equal(await mock.locator('#total-wishes').innerText(), '0');
  await mock.locator('#invite-connect').click();
  assert(await mock.locator('#page-sync').isVisible());
  assert(await mock.locator('#history-url').isHidden());
  assert(await mock.locator('#history-link-fallback').isHidden());
  await mock.locator('#import-file').click();
  assert.equal((await mock.evaluate(() => window.calls))[0][0], 'import');
  await mock.evaluate(() => window.onNativeState({ uid: '800000001', total: 2, fiveStars: 1, fourStars: 0, hasConnection: true, connectionStatus: 'ready', autoSync: true, lastSync: Date.now(), historyMayHaveGaps: true, banners: [{ key: '301', title: 'Character Event', pity5: 1, pity4: 1, known5: true, known4: true, total: 2, cap5: 90 }], wishes: [{ id: '2', name: '<img src=x onerror=alert(1)>', rank: 3, time: '2026-12-05 12:00:00', banner: '301', itemType: 'Weapon' }, { id: '1', name: 'Furina', rank: 5, time: '2026-12-05 11:00:00', banner: '301', itemType: 'Character' }] }));
  await mock.locator('[data-page=overview]').click();
  assert.equal(await mock.locator('#pity-number').innerText(), '≈1');
  assert(!(await mock.locator('#pity-caption').innerText()).includes('At most'));
  assert.equal(await mock.locator('#recent-list .wish-row:first-child img').count(), 0);
  await mock.locator('[data-page=sync]').click();
  await mock.locator('#disconnect').click(); await mock.locator('#dialog-cancel').click();
  assert(!(await mock.evaluate(() => window.calls)).some(c => c[0] === 'disconnect'));
  await mock.locator('#clear-data').click(); await mock.locator('#dialog-confirm').click();
  assert((await mock.evaluate(() => window.calls)).some(c => c[0] === 'clear'));
  await mock.evaluate(() => window.onNativeState({ uid: '800000001', total: 2, hasConnection: true, busy: true, progress: 'Reading Character Event…' }));
  assert(await mock.locator('#connect-submit').isDisabled());
  assert(await mock.locator('#clear-data').isDisabled());
  await mock.evaluate(() => window.onSharedUrl('https://public-operation-hk4e-sg.hoyoverse.com/?authkey=SHARED'));
  assert(await mock.locator('#history-url').isHidden());
  assert(!(await mock.locator('#history-url').inputValue()).includes('SHARED'));
  await mock.close(); await browser.close(); server.close();
  const report = { result: 'PASS', checks: ['Demo isolated and labeled', 'Banner counter switching', 'Rarity and search filters', 'Empty native state', 'Backup import works without URL paste', 'Missing-history uncertainty', 'No HTML injection from wish names', 'Erase confirmation and disconnect cancellation', 'Busy controls locked', 'Shared-link handling', 'Back navigation', 'Responsive viewport checks'], overflow, errors, screenshots: ['wishkeep-overview.png', 'wishkeep-history.png', 'wishkeep-empty.png', 'wishkeep-sync.png'].map(n => out + '/' + n) };
  fs.writeFileSync(out + '/ui-results.json', JSON.stringify(report, null, 2));
  console.log(JSON.stringify(report, null, 2));
  assert.equal(overflow.length, 0); assert.equal(errors.length, 0);
})().catch(e => { console.error(e); process.exit(1); });
