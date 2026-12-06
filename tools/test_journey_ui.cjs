const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const http=require('node:http');
const {chromium}=require('playwright-core');
const Journey=require('../app/src/main/assets/journey.js');

const arithmetic=require('./test_journey.cjs');

(async()=>{
  const checks=[arithmetic()],errors=[];
  const assets=path.resolve(__dirname,'../app/src/main/assets');
  const out=path.resolve(process.env.WISHKEEP_TEST_OUTPUT||path.join(__dirname,'../app/build/journey-tests'));
  fs.mkdirSync(out,{recursive:true});
  const allowed=new Set(['index.html', 'companion.js', 'companion-logic.js', 'companion.css','app.css','app.js','features.css','features.js','planner.js','planner-data.js','journey.js','journey.css','diagnostics.js','diagnostics.css','art-data.js','art-ui.js','art-ui.css', 'journal.css', 'journal.js', 'account.css', 'account.js']);
  const server=http.createServer((req,res)=>{
    const name=req.url==='/'?'index.html':req.url.slice(1);
    if(!allowed.has(name)&&!/^art\/(characters|weapons)\/[A-Za-z0-9_-]+\.(png|webp)$/.test(name)){res.writeHead(404);res.end();return;}
    if (!fs.existsSync(path.join(assets,name))) { res.writeHead(404); res.end(); return; }
    res.setHeader('Content-Type',name.endsWith('.webp')?'image/webp':name.endsWith('.png')?'image/png':name.endsWith('.js')?'application/javascript':name.endsWith('.css')?'text/css':'text/html');
    let data=fs.readFileSync(path.join(assets,name),/\.(png|webp)$/.test(name)?undefined:'utf8');
    if(name==='index.html'){
      if(!data.includes('href="journey.css"'))data=data.replace('</head>','<link rel="stylesheet" href="journey.css"></head>');
      if(!data.includes('src="journey.js"'))data=data.replace('</body>','<script src="journey.js"></script></body>');
    }
    res.end(data);
  });
  await new Promise(resolve=>server.listen(0,'127.0.0.1',resolve));
  let browser;
  try{
    browser=await chromium.launch({executablePath:process.env.WISHKEEP_BROWSER||undefined,headless:true,args:['--no-sandbox']});
    const page=await browser.newPage({viewport:{width:393,height:852},isMobile:true,hasTouch:true});
    page.on('pageerror',error=>errors.push(error.message));
    await page.addInitScript(()=>{
      window.journeyWrites=[];window.mockJourney={wallet:{primogems:159,intertwined:2,acquaint:7,banner:'301'},updatedAt:Date.now(),error:''};
      window.mockReminder={server:'asia',serverDay:1,serverResetAt:Date.now()+3600000,farmingEnabled:true,notificationPermission:true,materials:[{id:'ballad',name:'Ballad',enabled:true,days:[1,2,3,4,5,6,7]}],resin:{current:40,recordedAt:Date.now()-80*60000,capacity:200,minutesPerResin:8,threshold:180}};
      window.WishKeep={
        getState:()=>JSON.stringify({uid:'secret-uid',total:88,hasConnection:true,connectionStatus:'ready',historyMayHaveGaps:false,banners:[{key:'301',title:'Character Event',known5:true,known4:true,pity5:87,pity4:2,cap5:90,total:88}],wishes:[]}),
        getJourneyState:()=>JSON.stringify(window.mockJourney),
        saveJourneyState:raw=>{window.journeyWrites.push(JSON.parse(raw));setTimeout(()=>{window.mockJourney={wallet:JSON.parse(raw),updatedAt:Date.now(),error:''};window.onNativeJourneyState(window.mockJourney)},0)},
        getReminderState:()=>JSON.stringify(window.mockReminder),getAiState:()=>JSON.stringify({configured:false,messages:[]}),openSource:()=>{},
        sync:()=>{},setAutoSync:()=>{},connect:()=>{},disconnect:()=>{},clearData:()=>{},importFile:()=>{},exportFile:()=>{},openGuide:()=>{}
      };
    });
    const url='http://127.0.0.1:'+server.address().port;
    await page.goto(url);await page.waitForSelector('#journey-dashboard');
    assert.equal(await page.locator('#journey-dashboard').count(),1);
    assert.equal(await page.locator('#journey-resin').innerText(),'50 / 200');
    assert.equal(await page.locator('#journey-farm-count').innerText(),'1 material');
    assert.match(await page.locator('#journey-saved').innerText(),/^2 wishes/);
    assert.equal(await page.locator('#journey-wallet-label').innerText(),'MANUAL WALLET');
    await page.locator('.journey-wallet-summary').click();
    assert.match(await page.locator('#journey-gap').innerText(),/1 more wish/);
    await page.locator('#journey-primogems').fill('160');
    assert.match(await page.locator('#journey-saved').innerText(),/^3 wishes/);
    assert.equal(await page.locator('#journey-wallet-label').innerText(),'MANUAL WALLET');
    assert.match(await page.locator('#journey-wallet-status').innerText(),/Unsaved/);
    await page.locator('#journey-save').click();await page.waitForFunction(()=>window.journeyWrites.length===1&&!document.getElementById('journey-wallet-status').textContent.includes('Saving'));
    assert.deepEqual(await page.evaluate(()=>window.journeyWrites[0]),{banner:'301',primogems:160,intertwined:2,acquaint:7});
    checks.push('Initial native readings and manual wallet save only after explicit submit');
    await page.locator('#journey-banner').selectOption('200');assert.match(await page.locator('#journey-saved').innerText(),/^8 wishes/);assert.match(await page.locator('#journey-gap').innerText(),/unavailable/);
    await page.locator('#journey-primogems').fill('oops');assert(await page.locator('#journey-save').isDisabled());assert(await page.locator('#journey-wallet-error').isVisible());
    await page.locator('#journey-primogems').fill('320');
    await page.evaluate(()=>document.dispatchEvent(new CustomEvent('wishkeep:reminder-state',{detail:{...window.mockReminder,resin:{current:180,recordedAt:Date.now()},materials:[{id:'safe',name:'<img src=x onerror=alert(1)>',days:[1,2,3,4,5,6,7],enabled:true}]}})));
    assert.equal(await page.locator('#journey-resin').innerText(),'180 / 200');assert.equal(await page.locator('#journey-dashboard img').count(),0);
    await page.evaluate(()=>document.dispatchEvent(new CustomEvent('wishkeep:reminder-state',{detail:window.mockReminder})));
    checks.push('Pool separation, invalid input feedback, reminder events, and safe text rendering');
    await page.evaluate(()=>{window.onNativeJourneyState({...window.mockJourney,error:'Synthetic save failure'});});
    assert.match(await page.locator('#journey-wallet-error').innerText(),/save failure/);
    await page.evaluate(()=>{window.onNativeJourneyState(window.mockJourney);});
    for(const width of [320,360,393,480,900]){await page.setViewportSize({width,height:852});assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false,'Overflow at '+width);}
    await page.setViewportSize({width:393,height:852});await page.screenshot({path:path.join(out,'wishkeep-today-wallet.png'),fullPage:true,animations:'disabled'});
    await page.locator('.journey-wallet-summary').click();await page.screenshot({path:path.join(out,'wishkeep-today.png'),fullPage:true,animations:'disabled'});
    // The overview hides its demo invitation once real wishes exist; invoke the existing handler for isolation coverage.
    await page.evaluate(()=>document.getElementById('try-demo').click());assert(await page.locator('#journey-save').isDisabled());assert.equal(await page.locator('#journey-resin').innerText(),'Not set');assert.match(await page.locator('#journey-saved').innerText(),/^13 wishes/);
    await page.locator('#exit-demo').click();assert.equal(await page.locator('#journey-resin').innerText(),'50 / 200');assert.equal(await page.evaluate(()=>window.journeyWrites.length),1);
    checks.push('Native errors, five responsive widths, and demo isolation without persistence');
    const preview=await browser.newPage({viewport:{width:360,height:800}});await preview.goto(url);await preview.locator('.journey-wallet-summary').click();await preview.locator('#journey-primogems').fill('320');assert(await preview.locator('#journey-save').isDisabled());assert.match(await preview.locator('#journey-wallet-status').innerText(),/Preview/);await preview.close();
    checks.push('Browser preview supports arithmetic while native saving stays disabled');
    assert.equal(errors.length,0,JSON.stringify(errors));
    const report={result:'PASS',checks,errors,screenshots:[path.join(out,'wishkeep-today.png'),path.join(out,'wishkeep-today-wallet.png')]};fs.writeFileSync(path.join(out,'journey-results.json'),JSON.stringify(report,null,2));console.log(JSON.stringify(report,null,2));
    await page.close();
  }finally{if(browser)await browser.close();await new Promise(resolve=>server.close(resolve));}
})().catch(error=>{console.error(error);process.exitCode=1;});
