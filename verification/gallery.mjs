import {build} from 'esbuild'
import {execFileSync} from 'node:child_process'
import fs from 'node:fs'
import path from 'node:path'
import {pathToFileURL} from 'node:url'
import {chromium} from 'playwright-core'
import {PNG} from 'pngjs'
const dir = import.meta.dirname
const root = path.resolve(dir,'..')
const ref = path.join(root,'reference')
const out = path.join(root,'comparison')
const file = path.join(out,'original.html')
const rev = execFileSync('git',['-C',ref,'rev-parse','HEAD'],{encoding:'utf8'}).trim()
if(rev!=='ce60ac1563d41a28db965233eeb793e6608b7774') throw Error('Check reference commit')
const css = execFileSync(process.execPath,['node_modules/@tailwindcss/cli/dist/index.mjs','-i','gallery.css','--minify'],{cwd:dir,encoding:'utf8'})
const [{text:js}] = (await build({entryPoints:[path.join(dir,'gallery.jsx')],bundle:true,write:false,minify:true,
  alias:{kit:path.join(ref,'src/components/liquid-glass')},nodePaths:[path.join(dir,'node_modules')],jsx:'automatic',
  define:{'process.env.NODE_ENV':'"production"'}})).outputFiles
const png = fs.readFileSync(path.join(out,'gallery-background.png')).toString('base64')
const license = fs.readFileSync(path.join(ref,'LICENSE'),'utf8')
fs.writeFileSync(file,`<!doctype html><html lang="ja" data-theme="light"><meta charset="utf-8">
<title>Liquid Glass · Original</title><!-- ${rev}
${license} --><style>${css}</style>
<body><div id="stage"><img id="scene" alt="" src="data:image/png;base64,${png}"><div id="app"></div></div>
<script>${js.replaceAll('</script','<\\/script')}</script></body></html>`)
const browser=await chromium.launch({channel:'chrome',headless:true})
try{
  const page=await browser.newPage({viewport:{width:1280,height:720}})
  const errors=[]
  page.on('pageerror',e=>{errors.push(e);console.error(e.message)})
  page.on('console',msg=>{if(msg.type()==='error') console.error(msg.text().slice(0,300))})
  await page.goto(pathToFileURL(file).href)
  await page.waitForTimeout(3000)
  const stats=await page.evaluate(()=>[document.querySelectorAll('[data-cell]').length,document.querySelectorAll('[data-glass-ready]').length])
  console.log('Cells, WebGL surfaces',stats)
  await page.screenshot({path:path.join(out,'gallery-original.png')})
  if(stats[0]!==28 || stats[1]<10) throw Error('Incomplete gallery')
  const shot = name=>page.screenshot({path:path.join(out,name+'-original.png')})
  const motion = {}, differences = {}
  const captures = path.join(root,'run/verify/screenshots')
  async function backdrop(name) {
    const data = fs.readFileSync(path.join(out,name+'-background.png')).toString('base64')
    await page.evaluate(async src=>{
      const image=document.getElementById('scene')
      image.src=src
      await image.decode()
      window.dispatchEvent(new Event('resize'))
    },'data:image/png;base64,'+data)
    await page.waitForTimeout(200)
  }
  const drags={
    buttonDrag:[80,124,184,0,12,84],rangeDrag:[172,226,102,0,12,176],
    carouselDrag:[232,492,-134,0,12,452],dateDrag:[1108,308,0,-62,948,268]
  }
  async function record(name,x,y,width,height,action,duration=700){
    const prefix = name+'-motion-'
    const files = fs.readdirSync(captures).filter(f=>f.startsWith(prefix))
    const latest = files.map(f=>f.split('-')[2]).sort((a,b)=>Number(b)-Number(a))[0]
    const game = files.filter(f=>f.startsWith(prefix+latest+'-')).map(f=>({
      t:parseInt(f.split('-')[3]), image:PNG.sync.read(fs.readFileSync(path.join(captures,f)))
    })).sort((a,b)=>a.t-b.t)
    const original = []
    const start = performance.now()
    await action()
    let releasing
    if(drags[name]){
      const [sx,sy,dx,dy]=drags[name]
      // Drive the pointer at Minecraft tick intervals, independently of screenshot encoding.
      releasing=(async()=>{
        for(let i=1;i<=10;i++){
          await page.waitForTimeout(Math.max(0,50*i-(performance.now()-start)))
          await page.mouse.move(2*Math.round((sx+dx*i/10)/2),2*Math.round((sy+dy*i/10)/2))
        }
      })()
    }
    if(name==='action' || name==='actionFail') releasing=page.waitForTimeout(150).then(()=>page.mouse.up())
    if(name==='switchOn' || name==='checkOff') releasing=page.waitForTimeout(150).then(()=>page.mouse.up())
    if(name==='biomeSwitch'){
      // Match the actual spacing of the two Minecraft input events (ticks can bunch).
      const interval=Number(fs.readFileSync(path.join(captures,'biomeSwitch-ms.txt'),'utf8'))
      if(!(interval>=200 && interval<450)) throw Error('Biome switch timing '+interval)
      releasing=page.waitForTimeout(Math.max(0,interval-(performance.now()-start))).then(()=>page.mouse.click(392,509))
    }
    if(name==='badge') releasing=page.waitForTimeout(600).then(()=>page.mouse.up())
    while(performance.now()-start<duration){
      const t = Math.round(performance.now()-start)
      const image=PNG.sync.read(await page.screenshot({clip:{x,y,width,height}}))
      if(name==='gather' && t>=600 && original.at(-1)?.t<600) await shot(name)
      if(name==='action' || name==='actionFail'){
        const state=await page.locator('[data-cell="Action button"] button').getAttribute('data-state')
        if(state==='pending') pendingSeen=true
        if(t>=1500 && original.at(-1)?.t<1500){
          if(!pendingSeen || state!==(name==='action'?'success':'idle')) throw Error(name+' state '+state)
          await shot(name)
        }
      }
      original.push({t,image})
    }
    if(releasing) await releasing
    motion[name]={width,height,duration}
    if (!game.length || !original.length) throw Error('No frames captured for '+name)
    if(name==='confirmDrag'){
      // At rest the track begins at row 14. While held its edge rises around the disc alone.
      if(!game.some(({image,t})=>t>=300 && image.data[4*(13*width+184)]<248 &&
          image.data[4*(13*width+245)]>250)) throw Error('Missing slide track bulge')
    }
    if(['menuClose','dropdownClose','selectClose'].includes(name)){
      // The returning pill briefly extends past its resting left edge. Ignore the panel itself.
      const menu=name==='menuClose', y=menu?64:40, left=menu?28:17
      if(!game.some(({image,t})=>t>=(menu?480:390) &&
          [2,3,4,5].some(dx=>image.data[4*(y*width+left-dx)]<235)))
        throw Error('Missing return swell in '+name)
    }
    if(name==='buttonDrag'){
      // Measure both ends away from the label and bevel, on the rendered pixels.
      function contrast({image}){
        let sum=0
        for(let y=28;y<43;y++) for(let x=56;x<80;x++){
          const p=4*(y*width+x)
          sum+=image.data[p+1]-image.data[p+4*184+1]
        }
        return sum/(15*24)
      }
      if(!game.some(f=>f.t<180 && contrast(f)>4) || !game.some(f=>f.t>=500 && contrast(f)<-4))
        throw Error('Button drag light did not cross the label')
    }
    if(name==='dropdown'){
      // In the settled 12 px gap only a smooth shadow should remain across the centre.
      const {image}=game.at(-1)
      for(let y=63;y<=67;y++){
        const row=Array.from({length:91},(_,i)=>image.data[4*(y*width+116+i)])
        if(Math.max(...row)-Math.min(...row)>10) throw Error('Dropdown bridge still visible at '+y)
      }
    }
    if(name==='badge'){
      // Above the moving text, compare the centre during the hold and after release.
      const red=({image})=>image.data[4*(28*width+161)]
      const held=game.filter(f=>f.t>=300 && f.t<600)
      if(!held.length || Math.max(...held.map(red))<red(game.at(-1))+15) throw Error('Badge press light')
    }
    // Match time, never appearance. Ignore unchanged white margins when measuring motion.
    const pairs=original.map(({t,image})=>{
      const nearest=game.reduce((a,b)=>Math.abs(b.t-t)<Math.abs(a.t-t)?b:a)
      const a=image.data, b=nearest.image.data
      let sum=0, count=0
      for(let i=0;i<a.length;i+=4){
        if(Math.min(a[i],a[i+1],a[i+2],b[i],b[i+1],b[i+2])>=248) continue
        sum+=Math.abs(a[i]-b[i])+Math.abs(a[i+1]-b[i+1])+Math.abs(a[i+2]-b[i+2])
        count++
      }
      return {webMs:t,gameMs:nearest.t,pixels:count,mae:count?sum/(count*3):0}
    })
    differences[name]={meanRGB:pairs.reduce((s,p)=>s+p.mae,0)/pairs.length,
      maxTimeOffsetMs:Math.max(...pairs.map(p=>Math.abs(p.webMs-p.gameMs))),pairs}
    for(const [source,frames] of Object.entries({game,original})){
      console.log(name,source,frames.length)
      if(frames.length<3) throw Error('Incomplete animation '+name)
      const strip = new PNG({width,height:height*frames.length})
      frames.forEach(({image},i)=>PNG.bitblt(image,strip,0,0,width,height,0,i*height))
      fs.writeFileSync(path.join(out,name+'-'+source+'-strip.png'),PNG.sync.write(strip))
      motion[name][source]=frames.map(f=>f.t)
    }
    if(!['gather','action','actionFail'].includes(name)) await shot(name)
  }
  let pendingSeen=false
  for(const fail of [false,true]){
    pendingSeen=false
    await page.mouse.move(480,124)
    if(fail) await page.keyboard.down('Shift')
    await record(fail?'actionFail':'action',320,82,328,84,()=>page.mouse.down(),fail?2000:3900)
    if(fail) await page.keyboard.up('Shift')
    const button=page.locator('[data-cell="Action button"] button')
    if(await button.getAttribute('data-state')!=='idle' || !(await button.innerText()).includes(fail?'再試行':'実行'))
      throw Error('Action return')
  }
  await page.mouse.move(172,400)
  await record('menuOpen',0,336,350,310,()=>page.mouse.click(172,400),1100)
  const menu=page.getByRole('menu')
  if(!await menu.isVisible()) throw Error('Menu did not open')
  console.log('Menu bounds',await menu.boundingBox())
  await record('menuClose',0,336,350,310,()=>page.mouse.click(600,60),850)
  if(await menu.isVisible()) throw Error('Menu did not close')
  await page.reload()
  await page.waitForTimeout(1500)
  for(const [name,x,y] of [['counter',1108,492],['swap',172,676],['reveal',484,676],['badge',796,492],['dropdown',484,400]]){
    await record(name,x-161,y-40,322,name==='dropdown'?237:80,async()=>{
      if(name!=='badge') return page.mouse.click(x,y)
      await page.mouse.move(x,y)
      await page.mouse.down()
    },1000)
  }
  await page.keyboard.press('Escape')
  await page.waitForTimeout(600)
  await backdrop('gather')
  await page.mouse.move(796,584)
  await page.mouse.down()
  await record('gather',800,0,480,300,()=>page.mouse.up(),1550)
  await page.waitForTimeout(4200)
  await backdrop('selectedHold')
  await page.mouse.move(1012,124)
  await record('selectedHold',946,90,324,68,()=>page.mouse.down())
  await page.mouse.up()
  await page.waitForTimeout(900)
  await backdrop('tabHold')
  await page.mouse.move(1200,124)
  await page.waitForTimeout(300)
  await record('tabHold',946,90,324,68,()=>page.mouse.down())
  await backdrop('tabDrag')
  await record('tabDrag',946,90,324,68,()=>page.mouse.move(1150,124))
  await backdrop('tabRelease')
  await record('tabRelease',946,90,324,68,()=>page.mouse.up())
  await backdrop('confirmDrag')
  await page.mouse.move(984,216)
  await page.mouse.down()
  await page.waitForTimeout(550)
  await record('confirmDrag',946,182,324,68,()=>page.mouse.move(1130,216))
  await page.mouse.up()
  await backdrop('search')
  const search=page.locator('[data-cell="Search"] input')
  await search.focus()
  await record('search',324,274,320,126,()=>search.fill('dia'))
  await page.keyboard.press('Escape')
  await page.waitForTimeout(500)
  await backdrop('dialog')
  await page.mouse.move(1108,400)
  await page.mouse.down()
  await record('dialog',396,274,488,172,()=>page.mouse.up())
  await page.keyboard.press('Escape')
  await page.waitForTimeout(350)
  await backdrop('confirmDone')
  await page.mouse.move(984,216)
  await page.mouse.down()
  await page.mouse.move(1218,216)
  await page.waitForTimeout(550)
  await record('confirmDone',946,182,324,68,()=>page.mouse.up())
  // The game has already clicked each of the 28 cells once before these captures.
  await page.reload()
  await page.waitForTimeout(1500)
  await page.mouse.click(604,216)
  await page.mouse.click(916,216)
  await page.waitForTimeout(700)
  for(const [name,cx,x] of [['switchOn',484,604],['checkOff',796,916]]){
    await page.mouse.move(x,216)
    await record(name,cx-160,176,320,80,()=>page.mouse.down())
  }
  await page.locator('[data-cell="Select"] button').click({timeout:4000})
  await page.getByRole('option',{name:'Cyan'}).click({timeout:4000})
  await page.waitForTimeout(700)
  await page.mouse.click(834,584)
  await page.waitForTimeout(600)
  for(const [name,cx,cy] of [['popover',796,400],['accordion',484,492]]){
    await record(name,cx-160,cy-180,320,340,()=>page.mouse.click(cx,cy))
    if(name==='accordion'){
      for(const [title,answer] of [['Forest','森'],['Ocean','海'],['Snow','雪原']]){
        const pill=page.getByRole('button',{name:title,exact:true})
        const bounds=await pill.boundingBox({timeout:3000})
        await record(title.toLowerCase(),324,312,320,340,()=>page.mouse.click(bounds.x+36,bounds.y+28))
        await page.getByText(answer,{exact:true}).first().waitFor({timeout:3000})
      }
      await record('biomeSwitch',324,312,320,340,()=>page.mouse.click(392,428))
      await page.getByText('海',{exact:true}).first().waitFor({timeout:3000})
    }
    await page.keyboard.press('Escape')
    await page.waitForTimeout(600)
  }
  await page.reload()
  await page.waitForTimeout(1500)
  for(const [name,[x,y,,,left,top]] of Object.entries(drags)){
    await page.mouse.move(x,y)
    await record(name,left,top,320,80,()=>page.mouse.down())
    await page.mouse.up()
    await page.waitForTimeout(500)
  }
  const input=page.locator('[data-cell="Input"] input')
  await input.focus()
  await record('inputType',12,268,320,80,()=>input.fill('abc'))
  await page.waitForTimeout(500)
  await record('inputClear',12,268,320,80,()=>input.fill(''))
  for(const [name,x,y,left,top,w,h] of [
    ['dropdownClose',484,400,323,360,322,237],['selectClose',796,308,635,268,322,237],
    ['popoverClose',796,400,636,220,320,340]
  ]){
    await page.mouse.click(x,y)
    await page.waitForTimeout(1000)
    await record(name,left,top,w,h,()=>page.mouse.click(600,60),1000)
  }
  // On white the track is 242. Only the refracted lens spans more than a label below that level.
  function lensBounds(image) {
    const columns=[], rows=[]
    for(let y=98;y<150;y++) for(let x=946;x<1270;x++){
      if(image.data[4*(y*image.width+x)]>=238) continue
      columns[x]=(columns[x]||0)+1
      rows[y]=(rows[y]||0)+1
    }
    const xs=columns.flatMap((n,i)=>n>=16?[i]:[])
    const ys=rows.flatMap((n,i)=>n>=48?[i]:[])
    if(!xs.length || !ys.length) throw Error('No visible lens in captured frame')
    return [xs[0],ys[0],xs.at(-1),ys.at(-1)]
  }
  const measurements={}
  for(const scene of ['selectedHold','tabHold','tabDrag']){
    const [game,original]=['game','original'].map(source=>PNG.sync.read(fs.readFileSync(path.join(out,scene+'-'+source+'.png'))))
    const a=lensBounds(game), b=lensBounds(original)
    const maxOffset=Math.max(...a.map((n,i)=>Math.abs(n-b[i])))
    let error=0, count=0
    for(let y=b[1];y<=b[3];y++) for(let x=b[0];x<=b[2];x++) for(let c=0;c<3;c++){
      const p=4*(y*game.width+x)+c
      error+=Math.abs(game.data[p]-original.data[p])
      count++
    }
    measurements[scene]={game:a,original:b,maxOffset,meanAbsoluteRGB:error/count}
    if(maxOffset>3) throw Error('Lens geometry '+scene+' '+JSON.stringify(measurements[scene]))
  }
  fs.writeFileSync(path.join(out,'lens-metrics.json'),JSON.stringify(measurements,null,2)+'\n')
  fs.writeFileSync(path.join(out,'motion-metrics.json'),JSON.stringify(differences,null,2)+'\n')
  fs.writeFileSync(path.join(out,'motion.js'),'const clips = '+JSON.stringify(motion,null,2)+'\n')
  await page.reload()
  await page.waitForTimeout(1500)
  await backdrop('select')
  const trigger=page.locator('[data-cell="Select"] button')
  await trigger.click({timeout:4000})
  const option=page.getByRole('option',{name:'Amber'})
  await option.hover({timeout:4000})
  await page.waitForTimeout(1200)
  await page.screenshot({path:path.join(out,'select-original.png')})
  await option.click({timeout:4000})
  await page.waitForTimeout(800)
  if(!(await trigger.innerText()).includes('Amber')) throw Error('Selection failed')
  page.setDefaultTimeout(4000)
  await page.locator('[data-cell="Swap"] button').click()
  await page.locator('[data-cell="Swap"]').getByText('一時停止').first().waitFor()
  await page.locator('[data-cell="Search"] input').fill('dia')
  await page.getByText('Diamond',{exact:true}).first().waitFor()
  await page.keyboard.press('Escape')
  // Load the patterned scene before the WebGL surfaces take their first backdrop snapshot.
  // The blue stripe must survive the lens, including on the two moving controls
  // that intentionally retain the world behind the track instead of a flat theme colour.
  for(const [scene,x,y] of [['gridTabs',1003,115],['gridRange',163,219],['grid',83,579],
                            ['grid',83,485],['grid',83,303],['grid',723,670]]){
    const image=PNG.sync.read(fs.readFileSync(path.join(out,scene+'-game.png')))
    const p=4*(y*image.width+x)
    if(image.data[p+2]-image.data[p]<12) throw Error('Missing blue grid through '+scene+' at '+x+','+y)
  }
  const grid=fs.readFileSync(path.join(out,'grid-background.png')).toString('base64')
  await page.goto('about:blank')
  await page.mouse.move(600,60)
  await page.setContent(fs.readFileSync(file,'utf8').replace(png,grid))
  await page.waitForTimeout(1800)
  await shot('grid')
  for(const [name,x,y] of [['gridTabs',1012,124],['gridRange',172,226]]){
    await page.mouse.move(x,y)
    await page.mouse.down()
    await page.waitForTimeout(700)
    await shot(name)
    await page.mouse.up()
    await page.waitForTimeout(650)
  }
  for(const [name,x,y] of [['gridDialog',1108,400],['gridAccordion',484,492]]){
    await page.mouse.click(x,y)
    await page.waitForTimeout(1000)
    await shot(name)
    await page.keyboard.press('Escape')
    await page.waitForTimeout(450)
  }
  await page.goto(pathToFileURL(path.join(out,'index.html')).href)
  for(const scene of ['gallery','select','grid','gridTabs','gridRange','gridDialog','gridAccordion',...Object.keys(motion)]){
    await page.selectOption('#scene',scene)
    await page.click('[data-view="glass"]')
    await page.evaluate(()=>Promise.all([...document.images].filter(img=>img.src).map(img=>img.decode())))
    if(!await page.locator('#web').isVisible()) throw Error('Missing comparison')
    if(motion[scene]){
      await page.locator('#play').click()
      await page.waitForTimeout(180)
      if(Number(await page.locator('#time').inputValue())<=0) throw Error('Playback failed')
    }
  }
  if(errors.length) throw errors[0]
}finally{await browser.close()}
