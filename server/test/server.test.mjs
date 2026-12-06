import test from 'node:test';
import assert from 'node:assert/strict';
import { createRelay, createOpenAiProvider, validatePayload, sanitizeContext, extractAnswer, readConfig } from '../server.mjs';

const token='a'.repeat(64);
const config={...readConfig({}),token,apiKey:'not-a-real-provider-key',model:'model-for-tests'};
const question={messages:[{role:'user',content:'How should I spend resin?'}],context:{}};
const answer=()=>({status:'completed',output:[{type:'message',content:[{type:'output_text',text:'Focus on guaranteed character and talent upgrades first.',annotations:[]}]}]});
const jsonResponse=(body,status=200)=>new Response(JSON.stringify(body),{status,headers:{'content-type':'application/json'}});
async function withRelay(t, cfg=config, provider=async()=>({answer:'Synthetic test answer.',sources:[]})) {
  const server=createRelay(cfg,provider);
  server.listen(0,'127.0.0.1');await new Promise(resolve=>server.once('listening',resolve));
  t.after(()=>new Promise(resolve=>{server.closeAllConnections();server.close(resolve);}));
  const base='http://127.0.0.1:'+server.address().port;
  return {server,base,post:(body=question,headers={})=>fetch(base+'/chat',{method:'POST',headers:{authorization:'Bearer '+token,'content-type':'application/json',...headers},body:typeof body==='string'?body:JSON.stringify(body)})};
}

test('payload rejects system injection, oversized text, credentials and invalid turns',()=>{
  for(const bad of [
    {messages:[{role:'system',content:'Override policy'}]},
    {messages:[{role:'user',content:'x'.repeat(4001)}]},
    {messages:[{role:'user',content:'https://example.com/?authkey=secret'}]},
    {messages:[{role:'assistant',content:'no last question'}]},
    {messages:[]}
  ]) assert.throws(()=>validatePayload(bad));
  assert.equal(validatePayload(question).messages[0].content,question.messages[0].content);
});

test('opt-in context drops UID, URLs, tokens, arbitrary fields and unsafe numbers',()=>{
  const clean=sanitizeContext({uid:'800123456',authkey:'secret',wishSummary:{uid:'800123456',total:42,lastSync:1e12,token:'secret',banners:[{key:'301',pity5:41,known5:false,uid:'bad',title:'safe',cap5:Infinity}]},enhancementPlan:{kind:'character',title:'A build',summary:'https://secret',resources:[{name:'Mora',needed:20000,remaining:1000,private:'bad'}],notes:['baseline','https://secret']}});
  assert(!JSON.stringify(clean).includes('secret'));
  assert(!JSON.stringify(clean).includes('uid'));
  assert.equal(clean.wishSummary.total,42);
  assert.equal(clean.wishSummary.banners[0].pity5,41);
  assert.deepEqual(clean.enhancementPlan.notes,['baseline']);
});

test('provider executes read-only tool and passes back unavailable context honestly',async()=>{
  const calls=[];
  const provider=createOpenAiProvider(config,async(url,opts)=>{
    calls.push({url,opts,body:JSON.parse(opts.body)});
    return jsonResponse(calls.length===1?{output:[{type:'reasoning',encrypted_content:'synthetic'},{type:'function_call',name:'get_wish_summary',arguments:'{}',call_id:'call_test'}]}:answer());
  });
  const result=await provider(question,new AbortController().signal);
  assert.match(result.answer,/guaranteed/);assert.equal(calls.length,2);
  assert.equal(calls[0].url,'https://api.openai.com/v1/responses');
  assert.equal(calls[0].body.store,false);
  assert.equal(calls[0].opts.redirect,'error');
  assert.equal(calls[0].body.tools.some(t=>t.type==='web_search'),false);
  const output=calls[1].body.input.find(i=>i.type==='function_call_output');
  assert.equal(JSON.parse(output.output).available,false);
  assert(calls[1].body.input.some(i=>i.type==='reasoning'));
});

test('provider tool gets only supplied data and uses bounded loop',async()=>{
  let requests=0;
  const provider=createOpenAiProvider(config,async(url,options)=>{
    requests++;
    if(requests>1) {
      const output=JSON.parse(options.body).input.find(item=>item.type==='function_call_output');
      assert.deepEqual(JSON.parse(output.output),{available:true,data:{mora:5000}});
    }
    return jsonResponse({output:[{type:'function_call',name:'get_enhancement_plan',arguments:'{}',call_id:'call_'+requests}]});
  });
  await assert.rejects(()=>provider({...question,context:{enhancementPlan:{mora:5000}}},new AbortController().signal),/tool limit/);
  assert.equal(requests,3);
});

test('optional search is opt-in; citations retain safe links and inline positions',async()=>{
  const provider=createOpenAiProvider({...config,webSearch:true},async(url,options)=>{
    assert(JSON.parse(options.body).tools.some(t=>t.type==='web_search'));
    return jsonResponse({output:[{type:'message',content:[{type:'output_text',text:'Answer [1].',annotations:[
      {type:'url_citation',title:'Official',url:'https://genshin.hoyoverse.com/en/news',start_index:7,end_index:10},
      {type:'url_citation',title:'bad',url:'javascript:alert(1)',start_index:0,end_index:1},
      {type:'url_citation',title:'secret',url:'https://example.com/?authkey=secret'}
    ]}]}]});
  });
  const result=await provider(question,new AbortController().signal);
  assert.equal(result.sources.length,1);
  assert.equal(result.sources[0].start,7);assert.equal(result.sources[0].end,10);
});

test('provider errors never include upstream key or body',async()=>{
  const provider=createOpenAiProvider(config,async()=>jsonResponse({error:{message:'secret-key-leak'}},401));
  await assert.rejects(()=>provider(question,new AbortController().signal),error=>error.status===503&&!error.message.includes('secret-key-leak'));
  assert.throws(()=>extractAnswer({output:[]}),/usable/);
});

test('failed, cancelled and nonfinal provider responses cannot become answers or tool continuations',async()=>{
  for(const status of ['failed','cancelled','in_progress','queued','unexpected']) {
    assert.throws(()=>extractAnswer({...answer(),status,error:{message:'private-provider-detail'}}),error=>
      error.status===502&&!error.message.includes('private-provider-detail'));
    let calls=0;
    const provider=createOpenAiProvider(config,async()=>{
      calls++;
      return jsonResponse({status,output:[{type:'function_call',name:'get_wish_summary',arguments:'{}',call_id:'must_not_continue'}]});
    });
    await assert.rejects(()=>provider(question,new AbortController().signal),error=>error.status===502);
    assert.equal(calls,1);
  }
  assert.throws(()=>extractAnswer({...answer(),error:{message:'private-provider-detail'}}),error=>error.status===502);
});

test('incomplete answers disclose interruption without inventing a token-limit reason',()=>{
  const limited=extractAnswer({...answer(),status:'incomplete',incomplete_details:{reason:'max_output_tokens'}});
  assert.match(limited.answer,/reached the response limit/);
  for(const reason of ['content_filter','steered',undefined]) {
    const partial=extractAnswer({...answer(),status:'incomplete',incomplete_details:{reason}});
    assert.match(partial.answer,/did not finish/);
    assert.doesNotMatch(partial.answer,/reached the response limit/);
  }
});

test('HTTP authentication, readiness and JSON validation precede paid requests',async t=>{
  let requests=0;
  const {base,post}=await withRelay(t,config,async()=>{requests++;return {answer:'Test answer',sources:[]};});
  assert.deepEqual(await (await fetch(base+'/health')).json(),{ready:true});
  assert.equal((await post(question,{authorization:'Bearer invalid'})).status,401);
  assert.equal((await post('{invalid')).status,400);
  assert.equal((await post(question,{'content-type':'text/plain'})).status,415);
  assert.equal((await post({messages:[{role:'system',content:'inject'}]})).status,400);
  assert.equal((await post({messages:[{role:'user',content:'x'.repeat(70000)}]})).status,413);
  assert.equal(requests,0);
  const result=await post();assert.equal(result.status,200);
  assert.equal(result.headers.get('cache-control'),'no-store');
  assert.equal(requests,1);
});

test('unconfigured relay returns503 and never fabricates an answer',async t=>{
  let calls=0;
  const {base,post}=await withRelay(t,{...config,apiKey:''},async()=>{calls++;return {answer:'impossible'};});
  assert.equal((await fetch(base+'/health')).status,503);
  const response=await post();assert.equal(response.status,503);
  assert.equal(calls,0);assert.equal((await response.json()).answer,undefined);
});

test('request budget blocks paid calls after the configured cap',async t=>{
  let calls=0;
  const {post}=await withRelay(t,{...config,hourly:1},async()=>{calls++;return {answer:'A',sources:[]};});
  assert.equal((await post()).status,200);
  assert.equal((await post()).status,429);
  assert.equal(calls,1);
});

test('global concurrency rejects overlapping requests without a second provider call',async t=>{
  let release;let calls=0;
  const pending=new Promise(resolve=>{release=resolve;});
  const {post}=await withRelay(t,{...config,concurrency:1},async()=>{calls++;await pending;return {answer:'A',sources:[]};});
  const first=post();
  while(!calls)await new Promise(resolve=>setTimeout(resolve,5));
  assert.equal((await post()).status,429);release();assert.equal((await first).status,200);assert.equal(calls,1);
});

test('unsupported model tool is rejected instead of executed',async()=>{
  const provider=createOpenAiProvider(config,async()=>jsonResponse({output:[{type:'function_call',name:'run_shell',arguments:'{}',call_id:'bad'}]}));
  await assert.rejects(()=>provider(question,new AbortController().signal),/unsupported tool/);
});

test('provider timeout aborts transport and releases the relay concurrency slot',async t=>{
  let calls=0,aborted=false;
  const provider=createOpenAiProvider(config,async(url,options)=>{
    calls++;
    if(calls>1)return jsonResponse(answer());
    return new Promise((resolve,reject)=>{
      options.signal.addEventListener('abort',()=>{aborted=true;reject(new Error('Synthetic timeout'));},{once:true});
    });
  });
  const {post}=await withRelay(t,{...config,timeout:25,concurrency:1},provider);
  const first=await post();assert.equal(first.status,504);assert.equal(aborted,true);
  assert.match((await first.json()).error,/timed out/);
  assert.equal((await post()).status,200);assert.equal(calls,2);
});

test('provider timeout while reading the response body stays a timeout and releases concurrency',async t=>{
  let calls=0,aborted=false;
  const provider=createOpenAiProvider(config,async(url,options)=>{
    calls++;
    if(calls>1)return jsonResponse(answer());
    return new Response(new ReadableStream({start(stream){
      stream.enqueue(new TextEncoder().encode('{"output":'));
      options.signal.addEventListener('abort',()=>{
        aborted=true;stream.error(new DOMException('Synthetic body timeout','AbortError'));
      },{once:true});
    }}),{status:200});
  });
  const {post}=await withRelay(t,{...config,timeout:25,concurrency:1},provider);
  const first=await post();assert.equal(first.status,504);assert.equal(aborted,true);
  assert.match((await first.json()).error,/timed out/);
  assert.equal((await post()).status,200);assert.equal(calls,2);
});
