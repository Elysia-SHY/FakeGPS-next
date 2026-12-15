#!/usr/bin/env node
// Android QA only: restrict every input to the separate .uitest preview on a single device.
// Usage: FG_ADB=/path/to/adb node tools/qa/measure-preview.cjs OUTPUT_DIR [ROUNDS] [SCENARIO...]
'use strict';
const fs = require('node:fs');
const cp = require('node:child_process');
const path = require('node:path');

const app = 'com.mockrun.app.uitest';
const main = app + '/com.mockrun.app.MainActivity';
const adb = process.env.FG_ADB || 'adb';
const [directory, roundsArg = '3', ...requested] = process.argv.slice(2);
const rounds = Number(roundsArg);
const patterns = {
  mixed: [1,2,3,2,1,0,1,2,3,2,1,0],
  map:   [1,0,1,0,1,0,1,0,1,0,1,0],
  tools: [3,2,3,2,3,2,3,2,3,2,3,2],
  swipe: [1,0,1,0,1,0,1,0],
  reverse: [1,0,1,0,1,0,1,0,1,0,1,0]
};
const cold = requested.length === 1 && requested[0] === 'cold';
const scenarios = requested.length ? requested : ['mixed','map','tools','swipe'];
if (!directory || !Number.isInteger(rounds) || rounds < 1 || rounds > 100 ||
    (!cold && !scenarios.every(s => Object.hasOwn(patterns, s))) ||
    new Set(scenarios).size !== scenarios.length) {
  throw Error('Usage: node measure-preview.cjs NEW_OUTPUT_DIR [1..100] [mixed map tools swipe reverse | cold]');
}
const out = path.resolve(directory);
if (fs.existsSync(out)) throw Error('Choose an unused output directory. Existing runs are preserved.');

function call(...args) {
  return cp.execFileSync(adb, args, {
    encoding: 'utf8', timeout: 20000, windowsHide: true, maxBuffer: 12 * 1024 * 1024
  }).replace(/\r/g, '');
}
const sh = command => call('shell', command).trim();
const sleep = ms => Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, ms);
const save = (name, obj) => fs.writeFileSync(path.join(out, name + '.json'), JSON.stringify(obj,null,2));
const num = (s,re) => {
  const m = s.match(re);
  return m ? Number(m[1]) : null;
};
const round2 = n => Math.round(n * 100) / 100;

function focused() {
  if (sh('dumpsys window | grep mCurrentFocus | grep -Fc ' + main) !== '1') {
    throw Error('Preview MainActivity not focused. No input sent.');
  }
}
// Match only four known bottom navigation labels. Never persist the UI tree, locations or device IDs.
const x = [176,418,661,904];
function dock() {
  focused();
  const xml = call('exec-out','uiautomator','dump','/dev/tty');
  const nodes = (xml.match(/<node [^>]+/g) || []).filter(n => n.includes('package="'+app+'"'));
  const tabs = nodes.filter(n => /text="(定位|路线|功能|设置)"/.test(n) &&
    /bounds="\[\d+,2\d{3}\]/.test(n));
  const matches = tabs.map(n => n.match(/text="([^"]+)"/)[1]).join(',') === '定位,路线,功能,设置';
  const safe = matches && tabs.every((n,i) => {
    const m = n.match(/bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]/);
    return m && Math.abs((+m[1]+ +m[3])/2 - x[i]) < 55 && Math.abs((+m[2]+ +m[4])/2 - 2254) < 45;
  });
  if (!safe) throw Error('Expected Chinese preview dock not found. Confirm test build and screen size.');
  const selected = nodes.find(n => n.includes('selected="true"') && /bounds="\[\d+,2\d{3}\]/.test(n));
  return selected ? num(selected, /bounds="\[(\d+),/) : null;
}
function issue(command) {
  const result = sh('if dumpsys window | grep mCurrentFocus | grep -Fq ' + main +
    '; then ' + command + ' && echo qa_ok; else echo qa_no; fi');
  if (!result.endsWith('qa_ok')) throw Error('Focus changed or input failed; stopping.');
}
const tap = i => issue('input tap '+x[i]+' 2220');
function pid() {
  const id = sh('pidof ' + app);
  if (!/^\d+$/.test(id)) throw Error('Expected a single preview main process.');
  return id;
}
function cpu(id) {
  const parts = sh('cat /proc/'+id+'/stat | cut -d" " -f14-15; cut -d" " -f1 /proc/uptime')
    .split(/\s+/).map(Number);
  if (parts.length !== 3 || !parts.every(Number.isFinite)) return null;
  return { cpu: (parts[0]+parts[1])/100, wall: parts[2] };
}
function memory() {
  const data = sh('dumpsys meminfo '+app);
  const mib = re => {
    const n = num(data,re);
    return n == null ? null : Math.round(n/102.4)/10;
  };
  return {pssMiB:mib(/TOTAL PSS:\s*(\d+)/), rssMiB:mib(/TOTAL RSS:\s*(\d+)/),
    nativeMiB:mib(/Native Heap:\s*(\d+)/)};
}
// Use process-wide statistics only. The window section repeats the same counts.
// gfxinfo framestats retains a ring of the most recent frames, not the full measured window.
function metrics(raw) {
  const data = raw.split(/^Window: /m)[0];
  const frames = num(data, /^Total frames rendered: (\d+)/m);
  const jank = num(data, /^Janky frames: (\d+)/m);
  if (!(frames > 0) || jank == null) throw Error('No usable process frame counters.');
  const histogram = data.match(/^HISTOGRAM: (.+)$/m)?.[1] || '';
  let ms = 0, total = 0;
  for (const m of histogram.matchAll(/(\d+)ms=(\d+)/g)) {
    total += +m[2];
    ms += +m[1]*m[2];
  }
  const quantile = (n, type='') => num(data, new RegExp('^'+n+'th '+type+'percentile: (\\d+)ms','m'));
  const rawFrames = raw.split('---PROFILEDATA---')[1]?.trim().split('\n') || [];
  const columns = (rawFrames.shift()||'').split(',');
  const recent = rawFrames.map(s => s.split(',')).filter(v => v[0] === '0')
    .map(v => (Number(v[columns.indexOf('FrameCompleted')]) -
      Number(v[columns.indexOf('IntendedVsync')]))/1e6)
    .filter(t => t > 0 && t < 5000);
  return {
    frames, jank, jankPct:round2(100*jank/frames), meanHistogramMs:total ? round2(ms/total) : null,
    p50:quantile(50), p90:quantile(90), p95:quantile(95), p99:quantile(99),
    gpuP95:quantile(95,'gpu '), rawRecentFrames:recent.length,
    rawRecentMeanMs:recent.length ? round2(recent.reduce((a,b)=>a+b,0)/recent.length) : null
  };
}
function measure(scenario,repeat) {
  dock();
  const first = scenario === 'tools' ? 2 : 0;
  tap(first);
  sleep(750);
  const id = pid();
  const thermal = num(sh('dumpsys thermalservice | grep "Thermal Status:"'),/Thermal Status: (\d+)/);
  const hz = num(sh('dumpsys display | grep mActiveSfDisplayMode='), /peakRefreshRate=([\d.]+)/);
  sh('dumpsys gfxinfo '+app+' reset > /dev/null');
  const before = cpu(id);
  for (const i of patterns[scenario]) {
    if (scenario === 'swipe' || scenario === 'reverse') {
      issue('input swipe '+(i===1 ? '176 2220 904 2220' : '904 2220 176 2220')+
        (scenario==='reverse' ? ' 125' : ' 170'));
      sleep(scenario==='reverse' ? 0 : 110);
    } else {
      tap(i);
      sleep(365);
    }
  }
  sleep(640);
  const after = cpu(id);
  if (pid() !== id) throw Error('Preview process restarted during sample.');
  const gfx = sh('dumpsys gfxinfo '+app+' framestats');
  const values = metrics(gfx), ram = memory(), selectedX = dock();
  const elapsed = before && after ? after.wall - before.wall : null;
  const category = scenario+'-'+repeat;
  const summary = {
    scenario, repeat, hz, thermal, selectedX, ...values, ...ram,
    cpuPctOneCore:elapsed > 0 ? Math.round(1000*(after.cpu-before.cpu)/elapsed)/10 : null,
    elapsedS:elapsed == null ? null : round2(elapsed)
  };
  fs.writeFileSync(path.join(out,category+'.gfx.txt'), gfx.split('\n')
    .filter(line => /^(Total frames rendered:|Janky frames:|[0-9]+th (gpu )?percentile:|HISTOGRAM:|GPU HISTOGRAM:|Flags,|[0-9]+,|---PROFILEDATA---|Number )/.test(line)).join('\n'));
  save(category,summary);
  if (selectedX != null && Math.abs(selectedX - (first === 0 ? 55 : 539)) > 55) {
    throw Error('Unexpected final tab, inspect '+category+'.json before comparing.');
  }
  return summary;
}
function start() {
  const s = sh('am start -W -n '+main);
  if (!s.includes('Status: ok')) throw Error('Preview activity did not launch.');
  return {status:'ok', launch:s.match(/LaunchState:\s*(\w+)/)?.[1] || null,
    ms:num(s,/TotalTime:\s*(\d+)/), waitMs:num(s,/WaitTime:\s*(\d+)/)};
}
function startup(i) {
  dock();
  // Do not stop a test session that is actively running a service.
  if (sh("dumpsys activity services "+app+" | grep -F 'ServiceRecord{' | wc -l") !== '0') {
    throw Error('Preview has an active service; startup test cancelled.');
  }
  sh('am force-stop '+app);
  sleep(350);
  const cold = start();
  sleep(2300);
  focused();
  const ram = memory();
  issue('input keyevent KEYCODE_HOME');
  sleep(550);
  const hot = start();
  sleep(1100);
  focused();
  const result = {i,cold,hot,...ram};
  save('startup-'+i,result);
  return result;
}
if (call('devices').split('\n').filter(x=>x.includes('\tdevice')).length !== 1) {
  throw Error('Require one authorized Android test device.');
}
if (sh('getconf CLK_TCK') !== '100') throw Error('Unexpected CPU clock tick rate.');
if (!sh('wm size').includes('1080x2400')) throw Error('Expected 1080x2400 in portrait.');
dock();
fs.mkdirSync(out,{recursive:true});
const rows = [];
if (!cold) for (const i of [1,2,3,0]) { tap(i); sleep(470); }
for (let i=1; i<=rounds; i++) {
  for (const scenario of scenarios) {
    const row = cold ? startup(i) : measure(scenario,i);
    console.log(JSON.stringify(row));
    rows.push(row);
  }
}
save('report',rows);

