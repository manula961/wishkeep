const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const http = require('node:http');
const { chromium } = require('playwright-core');

(async () => {
  const assets = path.resolve(__dirname, '../app/src/main/assets');
  const out = path.resolve(process.env.WISHKEEP_TEST_OUTPUT || path.join(__dirname, '../app/build/ui-tests'));
  fs.mkdirSync(out, { recursive: true });
  const checks = [], failures = [], browserErrors = [], externalRequests = [];
  const server = http.createServer((req, res) => {
    const name = req.url === '/' ? 'index.html' : req.url.slice(1);
    if (!/^(?:[a-z-]+\.(?:html|css|js)|art\/(?:characters|weapons)\/[a-z0-9_-]+\.(?:png|webp))$/.test(name) || !fs.existsSync(path.join(assets, name))) { res.writeHead(404); res.end(); return; }
    res.setHeader('Content-Type', name.endsWith('.js') ? 'application/javascript' : name.endsWith('.css') ? 'text/css' : name.endsWith('.png') ? 'image/png' : name.endsWith('.webp') ? 'image/webp' : 'text/html');
    res.end(fs.readFileSync(path.join(assets, name)));
  });
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
  let browser;
  async function fixture(legacy = false) {
    const page = await browser.newPage({ viewport: { width: 393, height: 852 }, isMobile: true, hasTouch: true });
    page.on('pageerror', error => browserErrors.push(error.message));
    await page.route('**/*', route => { if (!route.request().url().startsWith('http://127.0.0.1:' + server.address().port)) { externalRequests.push(route.request().url()); route.abort(); } else route.continue(); });
    await page.addInitScript(({ legacy }) => {
      window.calls = [];
      const clone = value => JSON.parse(JSON.stringify(value));
      window.mockHistory = { uid: '', total: 0, wishes: [], hasConnection: false, connectionStatus: 'disconnected', autoSync: true, lastSync: 0, busy: false };
      window.mockAccount = { configured: false, loaded: true, busy: false, status: 'disconnected', autoSync: true, error: '', roles: [], characters: [], sections: {}, wishImport: { status: 'sign_in_required', message: 'Authorize wish-history access on the official sign-in page.', source: 'none', automatic: true, canRenew: false, lastSync: 0, nextCheckAt: 0, needsSignIn: true, busy: false } };
      window.pushFixture = () => { window.onNativeState(clone(window.mockHistory)); if (window.onNativeAccountState && !legacy) window.onNativeAccountState(clone(window.mockAccount)); };
      window.setImportState = (wish, options = {}) => {
        window.mockAccount = { ...window.mockAccount, configured: options.configured !== false, status: 'ready', role: { uid: '800000001', region: 'os_asia', nickname: 'Synthetic Traveler', level: 58 }, ...options, wishImport: { ...window.mockAccount.wishImport, ...wish } };
        window.pushFixture();
      };
      window.WishKeep = {
        getState: () => JSON.stringify(window.mockHistory),
        sync: () => window.calls.push(['sync']),
        setAutoSync: enabled => { window.calls.push(['setAutoSync', enabled]); window.mockHistory.autoSync = enabled; window.mockAccount.wishImport.automatic = enabled; window.mockAccount.wishImport.status = enabled ? 'waiting' : 'paused'; window.mockAccount.wishImport.message = enabled ? 'Waiting for the next eligible automatic import.' : 'Automatic wish import is paused.'; setTimeout(window.pushFixture, 0); },
        connect: url => window.calls.push(['connect', url]),
        importFile: () => window.calls.push(['importFile']), exportFile: () => window.calls.push(['exportFile']),
        disconnect: () => window.calls.push(['disconnect']), clearData: () => window.calls.push(['clearData']),
        openGuide: () => window.calls.push(['openGuide'])
      };
      if (!legacy) Object.assign(window.WishKeep, {
        getAccountState: () => JSON.stringify(window.mockAccount),
        connectAccount: () => window.calls.push(['connectAccount']),
        connectWishAccount: () => window.calls.push(['connectWishAccount']),
        refreshWishHistory: () => window.calls.push(['refreshWishHistory']),
        refreshAccount: () => window.calls.push(['refreshAccount'])
      });
    }, { legacy });
    await page.goto('http://127.0.0.1:' + server.address().port);
    await page.locator('[data-page=sync]').click();
    return page;
  }
  async function scenario(name, action, legacy) {
    const page = await fixture(legacy);
    try { await action(page); checks.push(name); }
    catch (error) { failures.push({ check: name, message: error.message }); await page.screenshot({ path: path.join(out, 'auto-wish-failure-' + (failures.length) + '.png'), fullPage: true }); }
    finally { await page.close(); }
  }
  try {
    browser = await chromium.launch({ executablePath: process.env.WISHKEEP_BROWSER || undefined, headless: true, args: ['--no-sandbox'] });
    await scenario('Account-first setup calls the dedicated wish authorization flow and keeps manual links optional', async page => {
      assert.equal(await page.locator('#history-link-fallback').getAttribute('open'), null);
      assert(await page.locator('#auto-wish-authorize').isVisible());
      assert(await page.locator('#auto-sync-toggle').isChecked());
      assert(!(await page.locator('#auto-sync-toggle').isDisabled()), 'Automatic preference can be set before the first history token exists');
      assert(await page.evaluate(() => document.querySelector('#automatic-wish-card').compareDocumentPosition(document.querySelector('#account-sync-mount')) & Node.DOCUMENT_POSITION_FOLLOWING));
      assert.equal(await page.locator('#last-sync').innerText(), 'Not yet');
      for (const width of [320, 360, 393, 430]) {
        await page.setViewportSize({ width, height: 852 });
        assert(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1), 'Account setup overflows at ' + width);
        const authorize = await page.locator('#auto-wish-authorize').boundingBox();
        assert(authorize && authorize.height >= 44 && authorize.x >= 0 && authorize.x + authorize.width <= width, 'Authorization button must remain a reachable touch target at ' + width);
      }
      await page.setViewportSize({ width: 393, height: 852 });
      await page.locator('#auto-wish-authorize').click();
      assert.deepEqual(await page.evaluate(() => window.calls), [['connectWishAccount']]);
      await page.screenshot({ path: path.join(out, 'wishkeep-auto-wish-setup.png'), fullPage: true });
    });
    await scenario('Linked accounts can refresh wishes before a token exists and show verified source, last success and earliest eligibility', async page => {
      await page.evaluate(() => window.setImportState({ status: 'ready', source: 'account', canRenew: true, needsSignIn: false, lastSync: 1796587200000, nextCheckAt: 1796590800000, message: 'Available published records are up to date.' }));
      assert((await page.locator('#connection-title').innerText()).includes('update automatically'));
      assert.equal(await page.locator('#auto-wish-source').innerText(), 'Source: linked account authorization');
      assert((await page.locator('#auto-wish-next').innerText()).includes('Eligible for another check'));
      assert((await page.locator('#auto-wish-next').innerText()).includes('Android may run it later'));
      assert.notEqual(await page.locator('#last-sync').innerText(), 'Not yet');
      assert(!(await page.locator('#sync-now').isDisabled()));
      await page.locator('#sync-now').click(); await page.locator('#header-sync').click();
      assert.deepEqual(await page.evaluate(() => window.calls), [['refreshWishHistory'], ['refreshWishHistory']]);
      await page.evaluate(() => { window.mockHistory.hasConnection = true; window.setImportState({ source: 'history_link', canRenew: false }); });
      assert.equal(await page.locator('#auto-wish-source').innerText(), 'Source: saved game-history link');
      assert(!(await page.locator('#auto-wish-explanation').innerText()).includes('can renew'));
      await page.screenshot({ path: path.join(out, 'wishkeep-auto-wish-ready.png'), fullPage: true });
    });
    await scenario('Importing, paused, waiting and authorization-required states remain distinct and preserve explicit pause', async page => {
      await page.evaluate(() => window.setImportState({ status: 'importing', busy: true, message: 'Importing the game-published archive…', needsSignIn: false }));
      assert((await page.locator('#connection-title').innerText()).includes('Importing'));
      assert(await page.locator('#sync-now').isDisabled()); assert(await page.locator('#header-sync').isDisabled());
      assert(!(await page.locator('#auto-sync-toggle').isDisabled()), 'The player can pause automatic import while it is running');
      await page.locator('#auto-sync-toggle').uncheck();
      await page.waitForFunction(() => document.querySelector('#connection-title').textContent.includes('paused'));
      assert(await page.locator('#auto-sync-toggle').isDisabled(), 'Enabling remains blocked until the active operation stops');
      assert(await page.locator('#auto-wish-enable').isVisible());
      assert(await page.locator('#auto-wish-enable').isDisabled());
      await page.evaluate(() => document.getElementById('auto-wish-enable').dispatchEvent(new MouseEvent('click', { bubbles: true })));
      assert.deepEqual(await page.evaluate(() => window.calls), [['setAutoSync', false]], 'Only pausing may reach the native bridge while busy');
      assert.equal(await page.evaluate(() => window.calls.filter(c => c[0] === 'refreshWishHistory').length), 0);
      await page.evaluate(() => window.setImportState({ status: 'paused', busy: false, source: 'account', canRenew: true, message: 'Automatic wish import is paused.' }));
      assert(!(await page.locator('#auto-sync-toggle').isDisabled()));
      await page.locator('#auto-wish-enable').click();
      await page.waitForFunction(() => document.querySelector('#connection-title').textContent.includes('Waiting'));
      assert.deepEqual(await page.evaluate(() => window.calls), [['setAutoSync', false], ['setAutoSync', true]]);
      await page.evaluate(() => window.setImportState({ status: 'sign_in_required', needsSignIn: true, canRenew: false, message: 'The official session needs another sign-in.' }));
      assert(await page.locator('#auto-wish-authorize').isVisible());
      assert((await page.locator('#connection-message').innerText()).includes('needs another sign-in'));
    });
    await scenario('Unsafe text remains text and missing or incorrectly typed timestamps never claim an import or schedule', async page => {
      await page.evaluate(() => window.setImportState({ status: 'error', source: '<img onerror="window.__xss=true">', message: '<img src=x onerror="window.__xss=true">', lastSync: null, nextCheckAt: '1796590800000' }));
      assert.equal(await page.locator('#last-sync').innerText(), 'Not yet');
      assert(await page.locator('#auto-wish-next').isHidden());
      assert(await page.locator('#auto-wish-source').isHidden());
      assert((await page.locator('#connection-message').innerText()).includes('<img'));
      assert.equal(await page.locator('#connection-message img').count(), 0);
      assert.equal(await page.evaluate(() => Boolean(window.__xss)), false);
      assert.equal(await page.evaluate(() => window.calls.length), 0);
    });
    await scenario('Explicitly shared fallback links open the form but are not submitted without the player choosing to connect', async page => {
      await page.evaluate(() => window.onSharedUrl('https://public-operation-hk4e-sg.hoyoverse.com/gacha_info/api/getGachaLog?authkey=SYNTHETIC'));
      assert(await page.locator('#history-url').isVisible());
      assert((await page.locator('#history-url').inputValue()).includes('SYNTHETIC'));
      assert.equal(await page.evaluate(() => window.calls.length), 0);
      await page.locator('#connect-submit').click();
      assert.equal(await page.evaluate(() => window.calls[0][0]), 'connect');
    });
    await scenario('Demo hides wish account status and late errors, blocks native actions, and restores the latest status on exit', async page => {
      await page.evaluate(() => window.setImportState({ status: 'error', source: 'account', message: 'PRIVATE_WISH_STATUS', lastSync: 1796587200000, needsSignIn: true }));
      await page.locator('[data-page=overview]').click(); await page.locator('#try-demo').click();
      await page.evaluate(() => { window.mockAccount.wishImport.message = 'PRIVATE_LATE_WISH_STATUS'; window.onNativeAccountState(window.mockAccount); window.onNativeError('PRIVATE_LATE_WISH_ERROR'); });
      await page.locator('[data-page=sync]').click();
      const body = await page.locator('body').innerText();
      for (const secret of ['PRIVATE_WISH_STATUS', 'PRIVATE_LATE_WISH_STATUS', 'PRIVATE_LATE_WISH_ERROR']) assert(!body.includes(secret), secret + ' must be hidden');
      assert(await page.locator('#auto-wish-authorize').isHidden()); assert(await page.locator('#auto-sync-toggle').isDisabled()); assert(await page.locator('#sync-now').isDisabled());
      await page.evaluate(() => { for (const id of ['auto-wish-authorize', 'auto-wish-enable', 'sync-now']) document.getElementById(id).dispatchEvent(new MouseEvent('click', { bubbles: true })); document.getElementById('auto-sync-toggle').dispatchEvent(new Event('change', { bubbles: true })); });
      assert.equal(await page.evaluate(() => window.calls.length), 0);
      await page.locator('#exit-demo').click(); await page.locator('[data-page=sync]').click();
      assert((await page.locator('#connection-message').innerText()).includes('PRIVATE_LATE_WISH_STATUS'));
      assert(await page.locator('#auto-wish-authorize').isVisible());
    });
    await scenario('Legacy history bridges keep the fallback usable and the updated Sync screen fits small phones', async page => {
      assert(await page.locator('#history-url').isVisible());
      assert(await page.locator('#auto-wish-authorize').isHidden());
      await page.evaluate(() => { window.mockHistory.hasConnection = true; window.mockHistory.connectionStatus = 'ready'; window.pushFixture(); });
      await page.locator('#header-sync').click();
      assert.deepEqual(await page.evaluate(() => window.calls), [['sync']]);
      for (const width of [320, 360, 393, 430]) {
        await page.setViewportSize({ width, height: 852 });
        assert(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1), 'Page overflows at ' + width);
      }
    }, true);
    assert.equal(browserErrors.length, 0, browserErrors.join('\n')); assert.equal(externalRequests.length, 0);
  } catch (error) { failures.push({ check: 'Suite setup or final assertions', message: error.message }); }
  finally { if (browser) await browser.close(); await new Promise(resolve => server.close(resolve)); }
  const result = { result: failures.length ? 'FAIL' : 'PASS', checks, failures, browserErrors, externalRequests, evidenceNote: 'Synthetic bridge in desktop Chromium. This does not prove a real account login, scheduled Android work or a game-service import.' };
  fs.writeFileSync(path.join(out, 'auto-wish-ui-results.json'), JSON.stringify(result, null, 2)); console.log(JSON.stringify(result, null, 2));
  if (failures.length) process.exitCode = 1;
})();
