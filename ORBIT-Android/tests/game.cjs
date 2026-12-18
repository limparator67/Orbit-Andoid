// Uses the shipped inline script. No npm dependencies.
const fs=require('node:fs'), vm=require('node:vm'), path=require('node:path')
const html=fs.readFileSync(path.join(__dirname,'../app/src/main/assets/index.html'),'utf8')
const game=html.split('<script>')[1].split('</script>')[0]
const assert=require('node:assert/strict')
function make(){
 const data={},elements={},packets=[]
 const env={assert,console,performance,TextDecoder,btoa,atob,innerWidth:900,innerHeight:600,devicePixelRatio:1,
 navigator:{},addEventListener(){},removeEventListener(){},setInterval(){},requestAnimationFrame(){},setTimeout(){},clearTimeout(){},
 localStorage:{getItem:k=>data[k]??null,setItem:(k,v)=>data[k]=v,removeItem:k=>delete data[k]},
 document:{querySelectorAll:()=>[],getElementById:id=>elements[id]??={style:{},classList:{toggle(){}},setAttribute(){},getContext:()=>({setTransform(){}}),close(){}}},
 AndroidNative:{command:(cmd,value)=>packets.push([cmd,JSON.parse(value)])}}
 env.window=env
 const run=src=>vm.runInNewContext(src,env)
 run(game)
 return {run,packets,data,packet:raw=>run('orbitNative(net.serial,'+JSON.stringify(raw)+')')}
}
const a=make(),b=make()
a.run(`
linkMode='lanHost';launch('TEST')
let tick=n=>{for(let j=0;j<n;j++)step(.016)}
targets=[sector(0,0)[1]];pin(0,true);tick(1500)
assert.equal(P.land,targets[0].id);assert.equal(P.cores,1);build()
assert.equal(world[P.land].type,'Outpost')
record({key:'demo',id:P.land,type:'Note',code,text:'Gökyüzü ✨'})
evaToggle();tick(10);P.rcs=true;save()
let rawCode=backupCode()
assert.throws(()=>decodeBackup('xxxx'))
assert.equal(decodeBackup(rawCode).world.demo.text,'Gökyüzü ✨')
`)
assert.equal(a.packets[0][0],'HOST')
b.run("linkMode='btJoin';launch('TEST')")
assert.equal(b.packets[0][0],'CONNECT_BT')
for(const client of [a,b])client.packet('{"event":"connected"}')
a.run('ping();ping()')
for(const [cmd,p] of a.packets)if(cmd==='SEND_PACKET')b.packet(p.raw)
b.run(`
let other=Object.values(players)[0]
assert.ok(other.rcs&&other.eva&&other.suitCode&&Number.isFinite(other.vx))
assert.equal(world['0,0:1'].type,'Outpost')
assert.equal(world.demo.text,'Gökyüzü ✨')
`)
a.run(`
let expected=P.land;P.cores=999;restoreData(decodeBackup(rawCode))
assert.equal(P.land,expected);assert.ok(P.eva);assert.equal(P.cores,0)
evaToggle();home();P.lv[2]=3;targets=[sector(0,0)[3]];pin(0,true);tick(1500);build()
assert.equal(world[targets[0].id].type,'Fuel sat')
P.target=sector(1,0)[1];P.warp=2;jump();tick(40)
assert.ok(decodeBackup(backupCode()).pilot.jump)
tick(300);assert.equal(P.lock,P.target.id)
`)
console.log('Passed flight, survey, EVA, co-op snapshot, backup, satellite and warp checks')
