import { build } from 'esbuild'
import { chromium } from 'playwright-core'
import { PNG } from 'pngjs'
import fs from 'node:fs'
import path from 'node:path'
import { execFileSync } from 'node:child_process'

const root = path.resolve(import.meta.dirname, '..')
const input = path.join(root, 'run/verify/screenshots')
const out = path.join(root, 'comparison')
fs.mkdirSync(out, { recursive: true })
const ref = execFileSync('git', ['-C', path.join(root,'reference'), 'rev-parse','HEAD'], { encoding: 'utf8' }).trim()
if (ref !== 'ce60ac1563d41a28db965233eeb793e6608b7774') throw Error('Check reference commit')
const script = (await build({
  entryPoints: [path.join(import.meta.dirname,'reference.jsx')], nodePaths: [path.join(import.meta.dirname,'node_modules')],
  // RangeSlider normally uses a flat surface under its rail. For a second pass,
  // supply the screenshot to the background canvas without changing the optics.
  plugins: [{name: 'slider-backdrop', setup(b) {
    b.onLoad({filter: /[\\/]glass[\\/]runtime\.ts$/}, ({path}) => {
      const source = fs.readFileSync(path, 'utf8')
      const draw = 'const lens = spec.draw(bg, fg, tokens, theme)'
      if (!source.includes(draw)) throw Error('Missing slider draw')
      return {loader: 'ts', contents: source.replace(draw, `
        if (window.sceneUnderTrack) {
          const {left, top, width} = v.canvas.getBoundingClientRect()
          bg.drawImage(document.querySelector('img'), left, top, width, 40, 0, 0, width, 40)
        }
        ${draw}`)}
    })
  }}],
  write: false, bundle: true, jsx: 'automatic', define: { 'process.env.NODE_ENV': '"production"' }
})).outputFiles[0].text

// Drive the original engine at the same frame times as MotionClock. Hold the
// last frame through readback so GPU speed cannot change the light being tested.
async function timedPress(page, fade) {
  await page.mouse.move(380, 202)
  await page.waitForTimeout(2300)
  await page.evaluate(() => {
    const queue = new Map()
    let id = 0, now = performance.now()
    window.requestAnimationFrame = cb => { queue.set(++id, cb); return id }
    window.cancelAnimationFrame = key => queue.delete(key)
    window.advanceFrames = count => {
      for (let i = 0; i < count; i++) {
        now += 16.666667
        const batch = [...queue.values()]
        queue.clear()
        for (const cb of batch) cb(now)
      }
    }
  })
  await page.mouse.down()
  await page.evaluate(() => window.advanceFrames(6))
  if (fade) {
    await page.mouse.move(380, 130)
    await page.mouse.up()
    await page.evaluate(() => window.advanceFrames(15))
  }
}

function measure(a, b, layout, probe) {
  const {width, height} = a
  if (width !== b.width || height !== b.height) throw Error('Dimensions differ')
  const delta = new PNG({width, height})
  const groups = {button: [], pressedButton: [], slider: [], thumb: []}
  const scale = layout.scale
  const brightness = [0,0]
  let count = 0
  for (let i = 0; i < a.data.length; i += 4) {
    const x = (i/4 % width + 0.5) / scale, y = (Math.floor(i/4 / width) + 0.5) / scale
    const quad = layout.quads.find(([l,t,w,h]) => x>=l && y>=t && x<l+w && y<t+h)
    let worst = 0
    for (let c=0; c<3; ++c) {
      const d = Math.abs(a.data[i+c] - b.data[i+c])
      worst = Math.max(worst,d)
      delta.data[i+c] = Math.min(255, d*5)
    }
    delta.data[i+3] = 255
    if (!quad) continue
    const [l,t,w,h,f] = quad
    if (f < 0) {
      groups.button.push(worst)
      if (quad[6]>0.5) groups.pressedButton.push(worst)
      // Same central band of the label-free button, away from the rim.
      if (quad === probe && Math.abs(x-l-w/2-quad[8]) < w/2-h/2 &&
          Math.abs(y-t-h/2-quad[9]) < h/8) {
        for (const [j, img] of [a,b].entries())
          brightness[j] += img.data[i]*0.2126 + img.data[i+1]*0.7152 + img.data[i+2]*0.0722
        count++
      }
    }
    else {
      groups.slider.push(worst)
      const held = quad[6] > 0.5
      const inset = held ? 8.575 : 8.25
      const cx = l + Math.min(w-inset, Math.max(inset, w*f - (held ? 2.75 : 0)))
      if (Math.abs(x-cx) <= (held ? 15.3125 : 8.25) && Math.abs(y-t-0.75*h) <= (held ? 7.5 : 4.25)) groups.thumb.push(worst)
    }
  }
  const stats = {}
  for (const [kind, xs] of Object.entries(groups)) {
    if (!xs.length) continue
    xs.sort((a,b)=>a-b)
    stats[kind] = {pixels: xs.length, mean: +(xs.reduce((a,b)=>a+b,0)/xs.length).toFixed(3),
      p95: xs[Math.floor(xs.length*0.95)], max: xs.at(-1)}
  }
  if (probe) {
    if (!count) throw Error('No button brightness samples')
    const [minecraft,web] = brightness.map(sum=>+(sum/count).toFixed(2))
    stats.luma = {minecraft,web}
    if (Math.abs(minecraft-web)>3) throw Error('Button brightness mismatch: '+JSON.stringify(stats.luma))
  }
  return {stats, delta}
}

const browser = await chromium.launch({channel: 'chrome', headless: true})
const report = { ref, theme: 'light', buttonTint: 0.15, sliderBackdrop: 'screenshot except stock', scenes: {} }
try {
  const gallery = process.argv.includes('--gallery')
  const scenes = gallery ? ['fusion','fusionPress'] :
    ['keyLight','keyUp','onset','fade','pressed','pull','released','hover','title','options','held','sound','stock']
  for (const name of scenes) {
    const file = suffix => path.join(input, (name==='stock' ? 'held' : name)+suffix)
    const layout = JSON.parse(fs.readFileSync(file('.json'), 'utf8'))
    if (layout.scale !== 2 || !layout.quads.length) throw Error('Expected a GUI scale of 2 and visible widgets')
    if (name === 'held' && !layout.quads.some(q=>q[4]>0.7 && q[6]>0.95)) throw Error('Missing slider drag')
    if (name === 'hover' && !layout.quads.some(q=>q[4]<0 && q[7]>0.95)) throw Error('Missing button hover')
    const png = fs.readFileSync(file('-background.png'))
    const actual = PNG.sync.read(fs.readFileSync(file('-glass.png')))
    const dpr = layout.scale / 2
    const page = await browser.newPage({viewport:{width:actual.width/dpr,height:actual.height/dpr},deviceScaleFactor:dpr})
    page.on('pageerror', e => console.error(e))
    page.on('console', m => {if (m.type()==='error' || m.type()==='warning') console.warn(m.text())})
    await page.setContent(`<!doctype html><html><style>
      *{box-sizing:border-box} html,body{width:100%;height:100%} body{margin:0;overflow:hidden;background:#dedfe2}
      img{position:absolute;inset:0;width:100%;height:100%}
      button{border:0;padding:0;border-radius:9999px;background:transparent}
      .flex{display:flex}.flex-col{flex-direction:column}.w-full{width:100%}.flex-1{flex:1}
      .relative{position:relative}.absolute{position:absolute}.items-center{align-items:center}
      .pointer-events-none{pointer-events:none}.size-px{width:1px;height:1px}
      </style><body><img src="data:image/png;base64,${png.toString('base64')}"><div id="controls"></div>`)
    await page.evaluate(async ({quads, tint, sceneUnderTrack}) => {
      window.sceneUnderTrack = sceneUnderTrack
      window.quads = quads.map(q => q[4]>=0 && q[6]>0.5 ? [...q.slice(0,4),0.5,...q.slice(5)] : q)
      window.buttonTint = tint
      await document.querySelector('img').decode()
    }, {quads: layout.quads, tint: report.buttonTint, sceneUnderTrack: name !== 'stock'})
    await page.addScriptTag({content:script})
    await page.waitForFunction(() => document.querySelectorAll('[data-glass-ready][data-glass-tone="light"]').length === window.quads.filter(q=>q[4]<0).length &&
      [...document.querySelectorAll('.slider canvas')].length === window.quads.filter(q=>q[4]>=0).length &&
      [...document.querySelectorAll('.slider canvas')].every(c=>c.width>300))
    await page.waitForTimeout(600)
    const held = layout.quads.find(q=>q[6]>0.5)
    const timed = name === 'onset' || name === 'fade'
    const checkButton = ['hover','pressed','pull','released'].includes(name)
    const keyboard = name === 'keyLight' || name === 'keyUp'
    const probe = keyboard ? layout.quads.find(q=>q[4]<0 && q[14]===1)
      : (timed || checkButton) && layout.quads.find(q=>q[0]===166 && q[1]===91)
    if (gallery) {
      if (name==='fusionPress') {
        await page.mouse.move(530,360)
        await page.mouse.down()
      } else await page.mouse.move(1100,584)
      await page.waitForTimeout(2300)
    } else if (keyboard) {
      if (!probe) throw Error('Missing focused button')
      await page.locator('button').nth(layout.quads.filter(q=>q[4]<0).indexOf(probe)).focus()
      await page.keyboard.down('Space')
      if (name === 'keyUp') await page.keyboard.up('Space')
      await page.waitForTimeout(2300)
    } else if (timed) {
      await timedPress(page, name === 'fade')
    } else if (checkButton) {
      await page.mouse.move(480, 202)
      if (name !== 'hover') await page.mouse.down()
      if (name === 'pull' || name === 'released') await page.mouse.move(480,130)
      if (name === 'released') await page.mouse.up()
      await page.waitForTimeout(2300)
      const q = probe
      const box = await page.locator('button').nth(layout.quads.filter(q=>q[4]<0).indexOf(q)).boundingBox()
      const shift = box.y + box.height / 2 - 202
      if (Math.abs(shift - 2*q[9]) > 0.1 || Math.abs(box.height - 40*q[11]*(1 + 0.04*(q[6] || q[7]))) > 0.1)
        throw Error('Button motion mismatch in ' + name + ': ' + JSON.stringify({box,q}))
      if (name === 'pull' && shift >= -5) throw Error('Missing pull')
    } else if (held) {
      const y = 2*(held[1]+held[3]/2+held[14])
      await page.mouse.move(2*(held[0]+80),y)
      await page.mouse.down()
      await page.waitForTimeout(550)
      await page.mouse.move(2*(held[0]+held[2]/2+held[13]),y)
      await page.waitForTimeout(2000)
    }
    const web = await page.screenshot({path:path.join(out,name+'-reference.png')})
    const {stats, delta} = measure(actual, PNG.sync.read(web), layout, probe)
    report.scenes[name] = stats
    console.log(name, stats)
    fs.writeFileSync(path.join(out,name+'-diff.png'), PNG.sync.write(delta))
    if (name !== 'stock') for (const suffix of ['-background.png','-game.png','-glass.png','.json'])
      fs.copyFileSync(file(suffix),path.join(out,name+suffix))
    await page.close()
  }
  for (const name of gallery ? ['gallery','merged','select','plain','action','actionFail','menuOpen','menuClose','counter','swap','reveal','badge','dropdown','gather','selectedHold','tabHold','tabDrag','tabRelease','confirmDrag','confirmDone','search','dialog','switchOn','checkOff','popover','accordion','forest','ocean','snow','biomeSwitch','buttonDrag','rangeDrag','carouselDrag','dateDrag','inputType','inputClear','dropdownClose','selectClose','popoverClose','grid','gridTabs','gridRange','gridDialog','gridAccordion'] : ['focus','swell','moving','rebound']) {
    const state = JSON.parse(fs.readFileSync(path.join(input, name+'.json'), 'utf8'))
    if (name === 'plain' && state.quads.length) throw Error('API changed vanilla UI without UI mod')
    if (name === 'gallery' && ![-3,-4,0.5].every(v=>state.quads.some(q=>q[4]===v))) throw Error('Missing toggle or slider')
    if (name === 'gather' && !state.quads.some(q=>q[4]===-9)) throw Error('Missing page wave')
    if (['selectedHold','tabHold','tabDrag'].includes(name) && !state.quads.some(q=>q[4]===-10 && q[6]>0.9))
      throw Error('Missing open tab lens in '+name)
    if (name === 'swell' && !state.quads.some(q=>q[4]>=0 && q[6]>1)) throw Error('Missing press bounce')
    if (name === 'moving' && !state.quads.some(q=>q[12]>0)) throw Error('Missing slider stretch')
    if (name === 'rebound' && !state.quads.some(q=>q[9]>0)) throw Error('Missing release bounce')
    fs.copyFileSync(path.join(input,name+'-game.png'), path.join(out,name+'-game.png'))
    if (gallery && !['plain','merged'].includes(name))
      fs.copyFileSync(path.join(input,name+'-background.png'),path.join(out,name+'-background.png'))
  }
  if(gallery){
    const frames={}
    for(const scene of ['themeClear','themeLight','themeDark','themeDialog','styleSamples']){
      const file=scene+'-game.png'
      fs.copyFileSync(path.join(input,file),path.join(out,file))
      frames[scene]=PNG.sync.read(fs.readFileSync(path.join(out,file)))
    }
    const red=(scene,x,y)=>frames[scene].data[4*(y*frames[scene].width+x)]
    const [clear,light,dark]=['themeClear','themeLight','themeDark'].map(s=>red(s,83,117))
    if(light<clear+30 || clear<dark+30) throw Error('Theme tint '+[clear,light,dark])
    if(red('themeDialog',466,351)>110) throw Error('Dark popup rendered light')
    const sample=(x,y=224)=>red('styleSamples',x,y)
    if(Math.abs(sample(100)-sample(708))>2 || sample(100)<sample(404)+60 ||
       sample(1012)<=sample(404) || sample(1012)>=sample(100) || sample(404,364)<sample(100,364)+65)
      throw Error('Style override or restoration failed')
  }
  fs.writeFileSync(path.join(out,gallery?'fusion-metrics.json':'metrics.json'),JSON.stringify(report,null,2)+'\n','utf8')
} finally {
  await browser.close()
}
