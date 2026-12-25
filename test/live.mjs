// Quick-update test on an Android emulator. Run by .github/workflows/test-live.yml (push to live-update-test).
import {execSync} from 'node:child_process';import fs from 'node:fs';
const sh=c=>execSync(c,{encoding:'utf8',maxBuffer:1e8}).trim(),zz=ms=>new Promise(r=>setTimeout(r,ms)),ID='com.ali.dailyhabits';
fs.mkdirSync('shots',{recursive:true});
let gms=0;
async function ev(x){
  let pid=sh(`adb shell pidof ${ID} || true`);
  // A fresh emulator updates Google services and takes open apps down with them. Only that cause is forgiven.
  if(!pid){const n=+sh(`adb logcat -d | grep -c 'Killing.*${ID}.*in dying proc com.google.android.gms' || true`);if(n>gms){gms=n;console.log('NOTE Google services restarted and closed the app, opening it again');start();await zz(6000);pid=sh(`adb shell pidof ${ID} || true`)}}
  if(!pid)throw Error('not running');
  sh(`adb forward tcp:9333 localabstract:webview_devtools_remote_${pid}`);
  const l=await (await fetch('http://127.0.0.1:9333/json')).json(),t=l.find(p=>p.type==='page');
  const ws=new WebSocket(t.webSocketDebuggerUrl);await new Promise((r,j)=>{ws.onopen=r;ws.onerror=j});
  try{return await new Promise((r,j)=>{const k=setTimeout(()=>j(Error('timeout')),8000);ws.onmessage=m=>{const d=JSON.parse(m.data);if(d.id===1){clearTimeout(k);d.result?.exceptionDetails?j(Error(JSON.stringify(d.result.exceptionDetails).slice(0,400))):r(d.result?.result?.value)}};
    ws.send(JSON.stringify({id:1,method:'Runtime.evaluate',params:{expression:x,awaitPromise:true,returnByValue:true}}))})}finally{ws.close()}}
async function until(x,want,s=60){let v;for(let i=0;i<s;i++){try{v=await ev(x);if(want===undefined?v:v===want)return v}catch(e){v=e.message}await zz(1000)}throw Error(`waited for ${x} = ${want}, got ${v}`)}
const shot=n=>execSync(`adb exec-out screencap -p > shots/${n}.png`),stop=()=>sh(`adb shell am force-stop ${ID}`),start=()=>sh(`adb shell am start -n ${ID}/.MainActivity`);
const Q=s=>`document.querySelector('${s}')`;
const V=`(${Q('.note')}?.textContent.match(/ v([0-9.]+)/)||[])[1]`,vis=`!!${Q('#upd')}`,note=`${Q('#updNote')}?.textContent||''`,tap=id=>ev(`document.getElementById('${id}').click();1`);
const tasks=`Object.values(JSON.parse(localStorage.getItem('habits-proto.v2')||'{}').items||{}).map(x=>x.title).join()`;
const kept=async()=>{const t=await ev(tasks);if(!t.includes('Kept task')||await ev('localStorage.marker')!=='kept')throw Error('data lost: '+t)};
const next=t=>ev(`localStorage.tt='${t}';localStorage.setItem('habits-updskip','');location.reload();1`).catch(()=>{});
const backups=()=>sh(`adb shell ls /sdcard/Download/ | grep -c before-update || true`);
const ok=m=>console.log('PASS',m);
try{
sh('adb logcat -c');
/* today's app is a debug build: the new release build must install over it and keep the data */
sh('adb install -g debug.apk');await zz(60000);start();await until(V,'0.57.9');
await ev(`(document.querySelector('[data-v=today]')).click();1`);await until("!!document.getElementById('qIn')",true);
await ev("document.getElementById('qIn').value='Kept task';document.getElementById('quick').requestSubmit();localStorage.marker='kept';1");await until(`(${tasks}).includes('Kept task')`,true);await zz(3000);stop();
sh('adb install -r old.apk');start();await until(V,'0.58.0');await kept();ok('release build installs over the debug build, data kept');
await until(vis,true,90);if(!/no install/.test(await ev(note)))throw Error('not offered as quick: '+await ev(note));await zz(1500);shot('1-notice');ok('quick update offered');
/* damaged download is refused */
await ev("localStorage.badsum='1';location.reload();1").catch(()=>{});await until(vis,true);await tap('updBtn');await until(`/did not work/.test(${note})`,true);shot('2-refused');if(await ev(V)!=='0.58.0')throw Error('version changed');ok('wrong checksum refused');
await ev("localStorage.badsum='';location.reload();1").catch(()=>{});await until(vis,true);await zz(1500);
await tap('updBtn');await until(V,'0.58.8');await kept();if(+backups()<1)throw Error('no backup file');ok('updated in place, data kept, backup saved');
await zz(20000);if(await ev(V)!=='0.58.8')throw Error('rolled back wrongly');stop();start();await until(V,'0.58.8');await zz(18000);if(await ev(V)!=='0.58.8')throw Error('lost');await kept();ok('stays after restart');
/* manual way back, and forward again */
await until("!!document.getElementById('updBack')",true);shot('3-after');await tap('updBack');await until(V,'0.58.0');await zz(5000);await kept();if(await ev(vis))throw Error('nags after going back');ok('manual return to the previous version');
await ev("document.getElementById('accBtn').click();1");await tap('updCheck').catch(()=>{});await until("!!document.getElementById('updGet')",true);shot('4-options');await tap('updGet');await until(V,'0.58.8');ok('update again from Options');
/* broken version, offered through the second source */
await zz(3000);await ev("localStorage.noapi='1';1");await next('0.58.9');await until(vis,true);await tap('updBtn');await until(V,'0.58.9');console.log('broken version is showing, waiting for rollback');await until(V,'0.58.8',60);
await until(vis,true);await until(`/did not start/.test(${note})`,true);await zz(1000);shot('5-rolled-back');await kept();ok('second source works when the API is refused');ok('broken update rolled back by itself');
await next('0.58.10');await until(vis,true);await until(`/whole app/.test(${note})`,true);await zz(1000);shot('6-needs-apk');ok('older app is offered the APK');
sh('adb shell svc wifi disable');sh('adb shell svc data disable');stop();start();await until(V,'0.58.8');await zz(17000);if(await ev(V)!=='0.58.8')throw Error('offline problem');await kept();ok('works offline after a quick update');sh('adb shell svc wifi enable');sh('adb shell svc data enable');
stop();sh('adb install -r new.apk');start();await until(V,'0.58.11');await zz(5000);await kept();if(await ev("!!document.getElementById('updBack')"))throw Error('stale previous');ok('new APK replaces the quick update, data kept');
console.log('ALL PASSED')}
catch(e){console.log('FAIL',e.message);try{console.log(await ev(`document.body.innerText.slice(0,600)+JSON.stringify(Object.fromEntries(Object.entries(localStorage).filter(e=>e[0].startsWith('habits-upd'))))`))}catch(x){console.log(x.message)}try{shot('fail')}catch{};process.exitCode=1}
finally{fs.writeFileSync('shots/logcat.txt',sh('adb logcat -d'));console.log(sh(`grep -iE "plugin.capgo.app|capgo.app" shots/logcat.txt | head -5 || true`)||'no contact with capgo.app in the log')}
