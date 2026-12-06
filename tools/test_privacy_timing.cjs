const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const http = require('node:http');
const { chromium } = require('playwright-core');

(async () => {
  const assets = path.resolve(__dirname, '../app/src/main/assets');
  const out = path.resolve(process.env.WISHKEEP_TEST_OUTPUT || path.join(__dirname, '../app/build/ui-tests'));
  fs.mkdirSync(out, { recursive: true });
  const server = http.createServer((req, res) => {
    const name = req.url === '/' ? 'index.html' : req.url.slice(1);
    if (!/^(?:[a-z-]+\.(?:html|css|js)|art\/(?:characters|weapons)\/[a-z0-9_-]+\.(?:png|webp))$/.test(name) || !fs.existsSync(path.join(assets, name))) { res.writeHead(404); res.end(); return; }
    res.setHeader('Content-Type', name.endsWith('.js') ? 'application/javascript' : name.endsWith('.css') ? 'text/css' : name.endsWith('.png') ? 'image/png' : name.endsWith('.webp') ? 'image/webp' : 'text/html');
    res.end(fs.readFileSync(path.join(assets, name)));
  });
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
  let browser;
  const checks = [], failures = [], browserErrors = [];
  try {
    browser = await chromium.launch({ executablePath: process.env.WISHKEEP_BROWSER || undefined, headless: true, args: ['--no-sandbox'] });
    async function pageWithFixture() {
      const page = await browser.newPage({ viewport: { width: 393, height: 852 }, isMobile: true, hasTouch: true });
      page.on('pageerror', error => browserErrors.push(error.message));
      await page.addInitScript(() => {
        window.calls = [];
        window.realDateNow = Date.now;
        window.mockAi = { configured: true, endpoint: 'https://private-relay.example/chat', hasAccessToken: true, busy: false, error: '', messages: [{ role: 'user', text: 'PRIVATE_CHAT_FIXTURE' }, { role: 'assistant', text: 'PRIVATE_REPLY_FIXTURE' }] };
        window.mockAccount = { configured: true, loaded: true, busy: false, autoSync: true, status: 'ready', error: '', role: { uid: '800000001', region: 'os_asia', nickname: 'Synthetic Traveler', level: 58 }, roles: [], sections: { characters: { status: 'available', updatedAt: Date.now() }, calculator: { status: 'available', updatedAt: Date.now() } }, characters: [{ id: '10000022', name: 'Venti', level: 80, ascension: 6 }] };
        window.WishKeep = {
          getState: () => JSON.stringify({ total: 0, wishes: [], banners: [], hasConnection: false }),
          getAiState: () => JSON.stringify(window.mockAi),
          getAccountState: () => JSON.stringify(window.mockAccount),
          sendAiMessage: (...args) => window.calls.push(['sendAiMessage', args]),
          loadAccountCharacter: id => {
            window.calls.push(['loadAccountCharacter', performance.now()]);
            window.mockAccount.characterDetail = { avatarId: id, status: 'error', busy: false, error: 'Synthetic retryable failure.' };
            setTimeout(() => window.onNativeAccountState(window.mockAccount), 0);
          },
          calculateAccountPlan: raw => {
            const request = JSON.parse(raw);
            window.calls.push(['calculateAccountPlan', performance.now()]);
            window.mockAccount.accountPlan = { requestKey: request.requestKey, kind: request.kind, busy: false, status: 'available', updatedAt: Date.now(), materials: [{ name: 'Mora', required: 100, missing: 10 }] };
            setTimeout(() => window.onNativeAccountState(window.mockAccount), 0);
          }
        };
      });
      await page.goto('http://127.0.0.1:' + server.address().port);
      return page;
    }
    async function scenario(name, run) {
      const page = await pageWithFixture();
      try { await run(page); checks.push(name); }
      catch (error) { failures.push({ check: name, message: error.message }); }
      finally { await page.close(); }
    }
    await scenario('Demo hides private AI chat, draft, attachment and connection settings, then restores them without sending', async page => {
      await page.locator('[data-page=planner]').click();
      await page.locator('#plan-ask').click();
      await page.locator('#dialog-confirm').click();
      assert(await page.locator('#ai-plan-attachment').isVisible());
      assert((await page.locator('#ai-messages').innerText()).includes('PRIVATE_CHAT_FIXTURE'));
      await page.locator('#ai-question').fill('PRIVATE_DRAFT_FIXTURE');
      await page.locator('#ai-settings-toggle').click();
      await page.locator('#ai-access-token').fill('PRIVATE_TOKEN_FIXTURE_12345678');
      await page.locator('[data-page=overview]').click();
      await page.locator('#try-demo').click();
      await page.locator('[data-page=assistant]').click();
      assert(await page.locator('#ai-messages').isHidden(), 'Saved AI conversation must be hidden in demo');
      assert(await page.locator('#ai-chat-form').isHidden(), 'Unsent AI question and attachment must be hidden in demo');
      assert(await page.locator('#ai-settings').isHidden(), 'Private relay settings must be hidden in demo');
      assert(await page.locator('#ai-settings-toggle').isDisabled());
      await page.evaluate(() => { window.mockAi.error = 'PRIVATE_ERROR_FIXTURE'; window.onNativeAiState(window.mockAi); });
      const visible = await page.locator('body').innerText();
      for (const value of ['PRIVATE_CHAT_FIXTURE', 'PRIVATE_REPLY_FIXTURE', 'PRIVATE_DRAFT_FIXTURE', 'PRIVATE_ERROR_FIXTURE', 'private-relay.example']) assert(!visible.includes(value));
      await page.locator('#exit-demo').click();
      await page.locator('[data-page=assistant]').click();
      assert((await page.locator('#ai-messages').innerText()).includes('PRIVATE_CHAT_FIXTURE'));
      assert.equal(await page.locator('#ai-question').inputValue(), 'PRIVATE_DRAFT_FIXTURE');
      assert(await page.locator('#ai-plan-attachment').isVisible());
      assert(await page.locator('#ai-error').isVisible());
      await page.locator('#ai-settings-toggle').click();
      assert.equal(await page.locator('#ai-access-token').inputValue(), 'PRIVATE_TOKEN_FIXTURE_12345678');
      assert.equal(await page.evaluate(() => window.calls.filter(call => call[0] === 'sendAiMessage').length), 0);
    });
    await scenario('Material checks keep their real cooldown and resume after a one-day wall-clock rollback', async page => {
      await page.evaluate(() => { Date.now = () => window.realDateNow() + 86400000; });
      await page.locator('[data-page=planner]').click();
      const venti = await page.evaluate(() => String(WishPlanner.meta.characters.find(row => row.name === 'Venti').id));
      await page.locator('#planner-entity').selectOption(venti);
      await page.waitForFunction(() => window.calls.filter(call => call[0] === 'calculateAccountPlan').length === 1, null, { timeout: 8000 });
      await page.waitForFunction(() => document.querySelector('#account-plan-mount .account-material-row'));
      await page.evaluate(() => { Date.now = window.realDateNow; });
      await page.locator('#planner-to').selectOption('81');
      await page.waitForFunction(() => window.calls.filter(call => call[0] === 'calculateAccountPlan').length === 2, null, { timeout: 8500 });
      const times = await page.evaluate(() => window.calls.filter(call => call[0] === 'calculateAccountPlan').map(call => call[1]));
      assert(times[1] - times[0] >= 5150, 'A clock change must not bypass the material request cooldown');
    });
    await scenario('Talent-detail retries keep their real cooldown after a one-day wall-clock rollback', async page => {
      await page.evaluate(() => { Date.now = () => window.realDateNow() + 86400000; });
      await page.locator('[data-page=planner]').click();
      await page.locator('[data-kind=talent]').click();
      const venti = await page.evaluate(() => String(WishPlanner.meta.characters.find(row => row.name === 'Venti').id));
      await page.locator('#planner-entity').selectOption(venti);
      await page.waitForFunction(() => window.calls.filter(call => call[0] === 'loadAccountCharacter').length === 1, null, { timeout: 8000 });
      await page.evaluate(() => { Date.now = window.realDateNow; });
      await page.getByRole('button', { name: 'Retry talent details', exact: true }).click();
      await page.waitForFunction(() => window.calls.filter(call => call[0] === 'loadAccountCharacter').length === 2, null, { timeout: 5500 });
      const times = await page.evaluate(() => window.calls.filter(call => call[0] === 'loadAccountCharacter').map(call => call[1]));
      assert(times[1] - times[0] >= 2150, 'A clock change must not bypass the talent detail cooldown');
    });
    await scenario('Both upstream license notices are readable offline in Sync at mobile width', async page => {
      await page.setViewportSize({ width: 320, height: 852 });
      await page.locator('[data-page=sync]').click();
      await page.locator('#credits-panel > summary').click();
      const names = ['PAIMON-MOE-LICENSE.txt', 'GENSHIN-PY-LICENSE.txt'];
      for (let index = 0; index < names.length; index++) {
        await page.locator('#credits-panel .license-notice > summary').nth(index).click();
        assert.equal(await page.locator('#credits-panel pre').nth(index).textContent(), fs.readFileSync(path.join(__dirname, '../third-party', names[index]), 'utf8'));
        assert(await page.locator('#credits-panel pre').nth(index).isVisible());
      }
      assert.equal(await page.evaluate(() => document.documentElement.scrollWidth > innerWidth), false);
    });
    await scenario('Banner and enhancement tabs support keyboard focus, selection, wrapping and linked panels', async page => {
      await page.locator('#banner-tabs [role=tab]').first().focus();
      await page.keyboard.press('ArrowRight');
      assert.equal(await page.locator('#pity-banner-title').innerText(), 'Weapon Event');
      assert.equal(await page.locator('#banner-tabs [tabindex="0"]').count(), 1);
      assert.equal(await page.evaluate(() => document.activeElement.getAttribute('aria-selected')), 'true');
      await page.keyboard.press('End');
      assert.equal(await page.locator('#pity-banner-title').innerText(), 'Beginners’ Wish');
      await page.keyboard.press('ArrowRight');
      assert.equal(await page.locator('#pity-banner-title').innerText(), 'Character Event');
      await page.keyboard.press('ArrowLeft');
      assert.equal(await page.locator('#pity-banner-title').innerText(), 'Beginners’ Wish');
      await page.keyboard.press('Home');
      assert.equal(await page.locator('#pity-banner-title').innerText(), 'Character Event');
      assert.equal(await page.locator('#pity-card').getAttribute('aria-labelledby'), await page.evaluate(() => document.activeElement.id));
      await page.locator('[data-page=planner]').click();
      await page.locator('#planner-kind-character').focus();
      await page.keyboard.press('ArrowRight');
      assert.equal(await page.locator('#planner-entity-label').innerText(), 'Weapon');
      assert.equal(await page.locator('.kind-tabs [tabindex="0"]').count(), 1);
      await page.keyboard.press('End');
      assert.equal(await page.locator('#planner-talent-count-wrap').isVisible(), true);
      assert.equal(await page.locator('#planner-panel').getAttribute('aria-labelledby'), 'planner-kind-talent');
      await page.keyboard.press('Home');
      assert.equal(await page.locator('#planner-talent-count-wrap').isHidden(), true);
      assert.equal(await page.evaluate(() => document.activeElement.id), 'planner-kind-character');
      assert.equal(await page.getByRole('button', { name: /Wishkeep.*TRAVELER.S JOURNAL/i }).count(), 1);
    });
    const report = { result: failures.length || browserErrors.length ? 'FAIL' : 'PASS', checks, failures, browserErrors, evidenceNote: 'Bundled frontend with synthetic native bridge; no Android device, live account or model call.' };
    fs.writeFileSync(path.join(out, 'privacy-timing-results.json'), JSON.stringify(report, null, 2));
    console.log(JSON.stringify(report, null, 2));
    assert.equal(failures.length, 0); assert.equal(browserErrors.length, 0);
  } finally { if (browser) await browser.close(); await new Promise(resolve => server.close(resolve)); }
})().catch(error => { console.error(error); process.exitCode = 1; });
