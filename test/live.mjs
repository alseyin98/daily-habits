// Reminder test on an Android emulator. Run by .github/workflows/test-live.yml (push to live-update-test).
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

const ok=m=>console.log('PASS',m),click=s=>ev(`document.querySelector('${s}').click();1`);
const notes=()=>sh('adb shell dumpsys notification --noredact').split('NotificationRecord(').slice(1).filter(r=>r.startsWith('0x')&&r.includes('pkg='+ID)).map(r=>({tag:(r.match(/tag=(\S+)/)||[])[1],t:(r.match(/android\.title=\w+ \((.*)\)/)||[])[1],b:(r.match(/android\.text=\w+ \((.*)\)/)||[])[1]}));
async function wait(f,what,s=60){for(let i=0;i<s;i++){const n=notes().find(f);if(n)return n;await zz(1000)}throw Error('no notification: '+what+' '+JSON.stringify(notes()))}
const ui=()=>{sh('adb shell uiautomator dump /sdcard/u.xml');return sh('adb shell cat /sdcard/u.xml')};
async function tapText(re,s=15){for(let i=0;i<s;i++){let x='';try{x=ui()}catch{}const m=[...x.matchAll(/<node [^>]*>/g)].map(a=>a[0]).find(n=>re.test((n.match(/ text="([^"]*)"/)||[])[1]||''));if(m){const b=m.match(/bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"/).slice(1).map(Number);sh(`adb shell input tap ${(b[0]+b[2])>>1} ${(b[1]+b[3])>>1}`);return}await zz(1000)}let x='';try{x=ui()}catch(e){x=e.message}console.log('ON SCREEN',[...x.matchAll(/ text="([^"]+)"/g)].map(a=>a[1]).join(' | ').slice(0,900));throw Error('not on screen: '+re)}
const away=async()=>{sh('adb shell input keyevent HOME');await zz(2500);sh(`adb shell am kill ${ID}`);await zz(800);console.log('app process after closing:',sh(`adb shell pidof ${ID} || true`)||'none')};
const clear=async()=>{sh('adb shell cmd statusbar expand-notifications');await zz(1500)};
const day=`(()=>{const d=new Date();return d.getFullYear()+'-'+String(d.getMonth()+1).padStart(2,'0')+'-'+String(d.getDate()).padStart(2,'0')})()`;
try{
sh('adb logcat -c');sh('adb root || true');await zz(3000);sh('adb wait-for-device');sh('adb shell settings put global auto_time 0');sh('adb shell setprop persist.sys.timezone Europe/Istanbul || true');
/* midday, so "in 2 minutes" never crosses midnight */
const noon=new Date();noon.setUTCHours(9,0,0,0);sh(`adb shell date @${Math.floor(noon/1000)}`);
sh('adb install app.apk');for(const p of ['COARSE','FINE'])sh(`adb shell pm grant ${ID} android.permission.ACCESS_${p}_LOCATION`);await zz(50000);start();await until("!!document.querySelector('.tabs [data-v=today]')",true);await zz(3000);
/* 1. the first question and the test notification */
await click('#accBtn');await zz(800);shot('1-options');console.log('plugin',await ev(`(async()=>{const n=window.Capacitor?.Plugins?.DailyNative;return JSON.stringify([!!n,!!(n&&n.setReminders),n?await n.notifyState():0])})()`));await click('[data-rem=test]');await zz(1500);shot('2-question');await tapText(/^Allow$/);await zz(700);
console.log('state shown:',await ev(`document.querySelector('.remst')?.textContent`));await away();
let n=await wait(x=>x.tag.includes('test'),'test');console.log(JSON.stringify(n));ok('test notification arrives with the app closed');await clear();shot('3-test');sh('adb shell cmd statusbar collapse');
/* 2. a habit reminder, and Done on it */
start();await until("!!document.querySelector('.tabs [data-v=today]')",true);
const at=await ev(`(()=>{const d=new Date(Date.now()+130000);return String(d.getHours()).padStart(2,'0')+':'+String(d.getMinutes()).padStart(2,'0')})()`);
await ev(`(()=>{const j=JSON.parse(localStorage.getItem('habits-proto.v2')||'{}'),k=${day};j.lists={a:{name:'A',color:'#3d7bff',order:1}};j.items={h1:{kind:'habit',title:'Walk',list:'a',start:k,repeat:{unit:'day',every:1,days:[],per:3,end:'never',until:'',count:13},target:1,missed:'let',forgive:true,order:1,time:'',remind:'none'}};j.days={};j.cats=j.cats||{};j.challenges={};localStorage.setItem('habits-proto.v2',JSON.stringify(j));localStorage.setItem('habits-lang','ar');location.reload();return 1})()`).catch(()=>{});
await until("!!document.querySelector('#main [data-act=menu]')||(document.querySelector('.tabs [data-v=today]').click(),false)",true);await click('#main [data-act=menu]');await click('#menu [data-act=m-rem]');
await ev(`(()=>{const t=document.querySelector('#mRT');t.value='${at}';t.dispatchEvent(new Event('change',{bubbles:true}));return 1})()`);shot('4-menu');await click('#menu [data-act=m-remgo]');await zz(2500);await away();
n=await wait(x=>x.t==='Walk','habit',200);console.log('due',at,'phone time',sh('adb shell date +%H:%M:%S'),JSON.stringify(n));ok('habit reminder arrives with the app closed');await clear();shot('5-habit');
await tapText(/تم$/);await zz(2500);if(notes().some(x=>x.t==='Walk'))throw Error('still there after Done');sh('adb shell cmd statusbar collapse');start();await until(`(JSON.parse(localStorage.getItem('habits-proto.v2')).days[${day}]?.h||{}).h1`,1);ok('Done on the notification ticks the habit');
/* 3. prayer times */
await click('#accBtn');await click('[data-rem=five]');await zz(2500);shot('6-prayers');
const list=()=>{const f=sh(`adb shell "grep -l reminders /data/data/${ID}/shared_prefs/*.xml"`).split('\n')[0].trim();const x=sh(`adb shell cat ${f}`).match(/name="reminders">([\s\S]*?)<\/string>/)[1].replace(/&quot;/g,'"').replace(/&amp;/g,'&');return JSON.parse(x).list};
const pr=list().filter(x=>x.id==='prayer');console.log('prayers stored',pr.length,JSON.stringify(pr.slice(0,5).map(x=>x.t)));await away();
sh(`adb shell date @${Math.floor(pr[0].at/1000)-15}`);n=await wait(x=>x.tag.includes('prayer'),'prayer');console.log(JSON.stringify(n));ok('prayer notification arrives with the app closed');await clear();shot('7-prayer');sh('adb shell cmd statusbar collapse');
sh(`adb shell date @${Math.floor(pr[1].at/1000)-15}`);await wait(x=>x.t===pr[1].t,'second prayer');const c=notes().filter(x=>x.tag.includes('prayer')).length;if(c!==1)throw Error('prayer notifications pile up: '+c);ok('the next prayer replaces the one before');
/* 4. a restart */
sh('adb reboot');await zz(15000);sh('adb wait-for-device');for(let i=0;i<120&&sh('adb shell getprop sys.boot_completed || true')!=='1';i++)await zz(2000);await zz(40000);
let al='';for(let i=0;i<40&&!al;i++){al=sh(`adb shell dumpsys alarm | grep -c "${ID}.REMIND" || true`);if(al==='0')al='';await zz(2000)}if(!al)throw Error('no alarm after the restart');ok('reminders are set again after a restart');
console.log('ALL PASSED')}
catch(e){console.log('FAIL',e.message);try{console.log('notes',JSON.stringify(notes()))}catch{}try{shot('fail')}catch{};try{console.log('REM',await ev(`document.querySelector('#remSec').innerText.slice(0,300)`))}catch(x){console.log('ev',x.message)};process.exitCode=1}
finally{try{fs.writeFileSync('shots/logcat.txt',sh('adb logcat -d'));console.log(sh(`grep -E "AndroidRuntime|FATAL" shots/logcat.txt | grep -A3 -i dailyhabits | head -8 || true`)||'no crash in the log')}catch{}}
