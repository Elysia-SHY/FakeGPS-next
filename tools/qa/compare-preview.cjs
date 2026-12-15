#!/usr/bin/env node
'use strict';
const fs = require('node:fs');

const args = process.argv.slice(2);
if (args.length !== 2 && args.length !== 4) {
  throw Error('Usage: node compare-preview.cjs BEFORE_UI_JSON AFTER_UI_JSON [BEFORE_START_JSON AFTER_START_JSON]');
}
function rows(file, kind) {
  const data = JSON.parse(fs.readFileSync(file,'utf8').replace(/^\uFEFF/, ''));
  if (!Array.isArray(data) || !data.length || !data.every(x => x && typeof x === 'object' &&
      (kind === 'ui' ? (typeof x.scenario === 'string' && Number.isInteger(x.repeat) &&
        Number.isInteger(x.frames) && x.frames > 0 && Number.isInteger(x.jank) && x.jank >= 0 &&
        x.jank <= x.frames) : (Number.isInteger(x.i) && x.cold && x.hot)))) {
    throw Error('Invalid '+kind+' report '+file);
  }
  return data;
}
function median(values) {
  const a = values.filter(Number.isFinite).sort((x,y) => x-y);
  if (a.length !== values.length || a.length === 0) return null;
  const middle = Math.floor(a.length/2);
  return a.length%2 ? a[middle] : (a[middle-1]+a[middle])/2;
}
const range = values => [...new Set(values.map(v => typeof v === 'string' && /^\d+$/.test(v) ? Number(v) : v)
  .filter(Number.isFinite))].sort((x,y)=>x-y);
const f = (v,n=2) => Number.isFinite(v) ? v.toFixed(n) : 'n/a';
const ui1 = rows(args[0],'ui'), ui2 = rows(args[1],'ui');
const scenarios = [...new Set(ui1.map(x=>x.scenario))];
if (scenarios.length !== new Set(ui2.map(x=>x.scenario)).size) throw Error('Different scenario sets');
function summary(a) {
  const frames = a.reduce((s,r)=>s+r.frames,0), jank = a.reduce((s,r)=>s+r.jank,0);
  const med = field => median(a.map(s=>s[field]));
  const avg = a.every(s=>Number.isFinite(s.meanHistogramMs)) ?
    a.reduce((n,r)=>n+r.meanHistogramMs*r.frames,0)/frames : null;
  return {
    frames, jank, jankPct:100*jank/frames, avg, p50:med('p50'), p95:med('p95'), p99:med('p99'),
    gpu:med('gpuP95'), cpu:med('cpuPctOneCore'), pss:med('pssMiB'),
    hz:range(a.map(x=>x.hz).filter(Number.isFinite).map(Math.round)), thermal:range(a.map(x=>x.thermal))
  };
}
console.log('|场景|轮数|卡顿帧 / 总帧|卡顿率|平均帧时间* ms|P50 / P95 / P99 ms|GPU P95 ms|CPU（单核 %）|PSS MiB|');
console.log('|---|---:|---|---|---|---|---|---|---|');
const pair = (x,y,digits) => f(x,digits)+' → '+f(y,digits);
const repeats = a => a.map(r=>r.repeat ?? r.i).sort((x,y)=>x-y).join(',');
const qualityWarnings = [];
for (const scenario of scenarios) {
  const a=ui1.filter(x=>x.scenario===scenario), b=ui2.filter(x=>x.scenario===scenario);
  if (!a.length || repeats(a)!==repeats(b) || new Set(a.map(r=>r.repeat)).size!==a.length) {
    throw Error('Repeat indices differ or are duplicated for '+scenario);
  }
  const x=summary(a), y=summary(b), q = r => [r.p50,r.p95,r.p99].map(v=>f(v,1)).join(' / ');
  const dim = (key,n) => pair(x[key],y[key],n);
  console.log('|'+[scenario,a.length,x.jank+'/'+x.frames+' → '+y.jank+'/'+y.frames,
    f(x.jankPct)+'% → '+f(y.jankPct)+'%', dim('avg'), q(x)+' → '+q(y), dim('gpu',1),
    dim('cpu',1), dim('pss',1)].join('|')+'|');
  if (!x.hz.length || !y.hz.length || !x.thermal.length || !y.thermal.length ||
      x.hz.join()!==y.hz.join() || x.thermal.join()!==y.thermal.join()) {
    qualityWarnings.push(scenario+': baseline='+x.hz+'Hz/thermal '+x.thermal+' vs candidate='+y.hz+'Hz/thermal '+y.thermal);
  }
}
console.log('\n* 平均帧时间由 Android gfxinfo 直方图的档位估算，按帧数加权；百分位、CPU 与 PSS 取各轮中位数。卡顿率使用 Android 自适应 deadline 而非固定 16.7ms。');
if (qualityWarnings.length) console.log('\n对比条件不同：'+qualityWarnings.join('; '));
if (args.length===4) {
  const a=rows(args[2],'start'), b=rows(args[3],'start');
  if (repeats(a)!==repeats(b) || new Set(a.map(r=>r.i)).size!==a.length ||
      [a,b].some(s=>s.some(x=>x.cold.launch!=='COLD' || x.hot.launch!=='HOT' ||
        !Number.isFinite(x.cold.ms) || !Number.isFinite(x.hot.ms)))) {
    throw Error('Startup reports require matching repeat indices with completed COLD and HOT launches');
  }
  for (const type of ['cold','hot']) {
    const ms = r => r.map(x=>x[type].ms);
    console.log('\n'+(type==='cold'?'冷':'热')+'启动 TotalTime：'+
      ms(a).join(' / ')+' → '+ms(b).join(' / ')+' ms；中位数 '+pair(median(ms(a)),median(ms(b)),1)+' ms。');
  }
}

