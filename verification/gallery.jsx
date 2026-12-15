import {createContext, useContext, useState, Fragment} from 'react'
import {createRoot} from 'react-dom/client'
import {GlassButton, GlassActionButton, GlassButtonGroup, GlassButtonGroupItem, GlassButtonGroupSeparator, GlassTabs,
  GlassSlideToConfirm, GlassBadge, GlassCounter, GlassCard, GlassLayer, GlassReveal} from 'kit'
import {GlassSelect} from 'kit/glass-select'
import {GlassInput} from 'kit/glass-input'
import {GlassSearch} from 'kit/glass-search'
import {GlassDateReel} from 'kit/glass-date-reel'
import {GlassToaster, toast} from 'kit/glass-toast'
import {GlassMenu, GlassMenuTrigger, GlassMenuContent, GlassMenuItem} from 'kit/glass-menu'
import {GlassDropdownMenu, GlassDropdownMenuTrigger, GlassDropdownMenuContent, GlassDropdownMenuItem} from 'kit/glass-dropdown-menu'
import {GlassPopover, GlassPopoverTrigger, GlassPopoverContent, GlassPopoverTitle, GlassPopoverClose} from 'kit/glass-popover'
import {GlassDialog, GlassDialogTrigger, GlassDialogContent, GlassDialogTitle, GlassDialogFooter, GlassDialogClose} from 'kit/glass-dialog'
import {GlassAccordion, GlassAccordionList, GlassAccordionItem, GlassAccordionTrigger, GlassAccordionContent} from 'kit/glass-accordion'
import {GlassCarousel, GlassCarouselSlides, GlassCarouselItem} from 'kit/glass-carousel'
import RangeSlider from 'kit/controls/RangeSlider'
import Switch from 'kit/controls/Switch'
import Checkbox from 'kit/controls/Checkbox'

const options = labels => labels.map(label=>({label,value:label}))
const layers = [{value:'items',label:'アイテム',icon:'◆',items:options(['Amethyst','Apple','Bamboo','Birch','Copper','Diamond','Emerald','Gold','Iron'])}]
const items = ['Forest','Ocean','Desert','Snow']
let failAction=false
const run = () => new Promise((resolve,reject)=>{
  const fail=failAction
  failAction=false
  setTimeout(()=>fail?reject(new Error('Test failure')):resolve(),900)
})
function Dropdown({label, choices}) {
  return <GlassDropdownMenu>
    <GlassDropdownMenuTrigger className="w-full">{label}</GlassDropdownMenuTrigger>
    <GlassDropdownMenuContent>{choices.map(x=><GlassDropdownMenuItem key={x}>{x}</GlassDropdownMenuItem>)}</GlassDropdownMenuContent>
  </GlassDropdownMenu>
}

// GlassButton wraps its label in GlassSwap. Changing child props remounts the
// counter/reveal, so pass their state through context as GlassToast does.
const Faces = createContext(null)
function CounterFace(){return <GlassCounter value={useContext(Faces).count}/>}
function RevealFace(){return <GlassReveal shown={useContext(Faces).shown} word="お気に入り">★</GlassReveal>}
function Gallery(){
  const [count,setCount] = useState(0)
  const [value,setValue] = useState(50)
  const [on,toggle] = useState(true)
  const [check,setCheck] = useState(false)
  const [tab,setTab] = useState('朝')
  const [lens,setLens] = useState('II')
  const [playing,play] = useState(false)
  const [shown,show] = useState(false)
  const cells = [
    ['Button', <GlassButton tint={0.15} className="w-full">押す</GlassButton>],
    ['Action button', <GlassActionButton className="w-full justify-center" errorLabel="再試行" pendingLabel="実行中" successLabel="完了" resetAfter={1800} onAction={run}>実行</GlassActionButton>],
    ['Button group', <GlassButtonGroup aria-label="カウント" className="w-full">{['−','0','+'].map((x,i)=>
      <Fragment key={x}>{i>0 && <GlassButtonGroupSeparator/>}<GlassButtonGroupItem className="flex-1" onClick={()=>setCount(i===1?0:count+i-1)}>{x}</GlassButtonGroupItem></Fragment>)}</GlassButtonGroup>],
    ['Tabs', <GlassTabs aria-label="時間帯" options={options(['朝','昼','夜'])} value={tab} onValueChange={setTab} className="w-full [&_button]:flex-1"/>],
    ['Range slider', <RangeSlider theme="light" label="音量" min={0} max={100} step={1} size="sm" value={value} onChange={v=>{setValue(v);setCount(v)}}/>],
    ['Switch', <Switch label="通知" labelSide="left" theme="light" checked={on} onChange={toggle}/>],
    ['Checkbox', <Checkbox label="選択" theme="light" checked={check} onChange={setCheck}/>],
    ['Slide to confirm', <GlassSlideToConfirm size="sm" resetAfter={1800} successLabel="確定" onConfirm={()=>{}}>スライドで確定</GlassSlideToConfirm>],
    ['Input', <GlassInput placeholder="入力…" aria-label="入力" clearLabel="消去" className="w-full!"/>],
    ['Search', <GlassSearch label="検索" placeholder="検索…" layers={layers} onAction={()=>{}} className="w-full!"/>],
    ['Select', <GlassSelect label={<span className="sr-only">色</span>} placeholder="色を選択" options={options(['Cyan','Amber','Violet'])} className="w-full! gap-0!"/>],
    ['Date reel', <div className="reel" data-theme="light"><GlassDateReel intro={false} aria-label="日時" locale="ja-JP" hourCycle={24}/></div>],
    ['Menu', <GlassMenu><GlassMenuTrigger className="w-full">メニュー</GlassMenuTrigger><GlassMenuContent>
      {['開く','複製','共有'].map(x=><GlassMenuItem key={x}>{x}</GlassMenuItem>)}
    </GlassMenuContent></GlassMenu>],
    ['Dropdown menu', <Dropdown label="並べ替え ▾" choices={['名前順','更新順','サイズ順']}/>],
    ['Popover', <GlassPopover><GlassPopoverTrigger className="w-full">詳細</GlassPopoverTrigger><GlassPopoverContent>
      <GlassPopoverTitle>詳細</GlassPopoverTitle>{['Light','Clear'].map(x=><GlassPopoverClose key={x}>{x}</GlassPopoverClose>)}
    </GlassPopoverContent></GlassPopover>],
    ['Dialog', <GlassDialog><GlassDialogTrigger className="w-full">ダイアログ</GlassDialogTrigger><GlassDialogContent>
      <GlassDialogTitle>ダイアログ</GlassDialogTitle><GlassDialogFooter><GlassDialogClose>キャンセル</GlassDialogClose><GlassDialogClose variant="solid">OK</GlassDialogClose></GlassDialogFooter>
    </GlassDialogContent></GlassDialog>],
    ['Carousel', <GlassCarousel aria-label="風景" slideSize="210px" className="w-full"><GlassCarouselSlides>
      {items.map(x=><GlassCarouselItem key={x} aria-label={x}><GlassCard className="flex h-10 w-full items-center justify-center">{x}</GlassCard></GlassCarouselItem>)}
    </GlassCarouselSlides></GlassCarousel>],
    ['Accordion', <GlassPopover><GlassPopoverTrigger className="w-full">バイオーム</GlassPopoverTrigger><GlassPopoverContent>
      <GlassPopoverTitle>バイオーム</GlassPopoverTitle><GlassAccordion><GlassAccordionList>
      {['Forest','Ocean','Snow'].map((x,i)=><GlassAccordionItem key={x} value={x}><GlassAccordionTrigger>{x}</GlassAccordionTrigger><GlassAccordionContent>{['森','海','雪原'][i]}</GlassAccordionContent></GlassAccordionItem>)}
      </GlassAccordionList></GlassAccordion></GlassPopoverContent></GlassPopover>],
    ['Badge', <GlassBadge className="w-full! h-10!">LIQUID  •  GLASS  •</GlassBadge>],
    ['Counter', <GlassButton className="w-full" onClick={()=>setCount(count+1)}><CounterFace/></GlassButton>],
    ['Card', <GlassCard className="w-full"><button className="h-10 w-full">◆　Crystal</button></GlassCard>],
    ['Lens', <GlassTabs aria-label="レンズ" options={options(['I','II','III','IV'])} value={lens} onValueChange={setLens} className="w-full [&_button]:flex-1"/>],
    ['Toast', <GlassButton className="w-full" onClick={()=>toast('Liquid Glass')}>通知を表示</GlassButton>],
    ['Cohesion', <div className="pair">{['A','B'].map(x=><GlassButton key={x} tint={0.15}>{x}</GlassButton>)}</div>],
    ['Swap', <GlassButton className="w-full" onClick={()=>play(!playing)}>{playing?'一時停止':'再生'}</GlassButton>],
    ['Reveal', <GlassButton onClick={()=>show(!shown)}><RevealFace/></GlassButton>],
    ['Layer', <button data-glass-host="" className="h-10 w-full rounded-full"><GlassLayer material="clear"/>◇　◇　◇</button>],
    ['Popup', <Dropdown label="表示" choices={['A','B','C']}/>]
  ]
  return <Faces.Provider value={{count,shown}}><h1>Liquid Glass</h1><main>{cells.map(([name,control])=><section key={name} data-cell={name} onClickCapture={name==="Action button"?e=>{failAction=e.shiftKey}:undefined}><h2>{name}</h2>{control}</section>)}</main>
    <GlassToaster aria-label="通知"/></Faces.Provider>
}
createRoot(document.getElementById('app')).render(<Gallery/>)
