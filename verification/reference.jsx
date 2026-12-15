import { createRoot } from 'react-dom/client'
import { GlassButton } from '../reference/src/components/liquid-glass/glass-button'
import { RangeSlider } from '../reference/src/components/liquid-glass/controls/RangeSlider'

const controls = window.quads.map(([x, y, w, h, value, opacity], i) => {
  const style = { position: 'absolute', left: 2*x, top: 2*y, width: 2*w, height: 2*h, opacity }
  if (value < 0) return <GlassButton key={i} style={style} tint={window.buttonTint} disabled={opacity < 1} />
  // RangeSlider sm has a 25px layout box, centered under the native label.
  style.top += 1.5*h - 12.5
  return <div className="slider" key={i} style={style} data-glass-skip="">
    <RangeSlider theme="light" value={value} min={0} max={1} step={0.000001}
      size="sm" label="" showValue={false}/>
  </div>
})
createRoot(document.getElementById('controls')).render(controls)
