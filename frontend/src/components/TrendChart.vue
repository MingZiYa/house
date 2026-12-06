<template>
  <div class="trend" ref="wrap">
    <svg v-if="points.length > 1" class="trend-svg" :viewBox="`0 0 ${W} ${H}`"
         :aria-label="ariaText" @mouseleave="onLeaveSvg">
      <g class="trend-grid">
        <line v-for="(g, i) in gridLines" :key="'g' + i"
              :x1="PAD.l" :x2="W - PAD.r" :y1="g.y" :y2="g.y" />
        <text v-for="(g, i) in gridLines" :key="'t' + i"
              :x="PAD.l - 7" :y="g.y + 4" text-anchor="end">{{ g.label }}</text>
      </g>

      <line v-if="shown !== null" :class="shown === selectedIndex ? 'trend-cursor on' : 'trend-cursor'"
            :x1="xAt(shown)" :x2="xAt(shown)" :y1="PAD.t" :y2="H - PAD.b" />

      <g v-for="s in drawn" :key="s.key">
        <polyline :points="s.line" fill="none" :stroke="s.color" stroke-width="2"
                  stroke-linejoin="round" stroke-linecap="round" />
        <circle v-for="(p, i) in s.nodes" :key="'c' + i"
                :cx="p.x" :cy="p.y" :r="p.noRecord ? 3.2 : (i === shown ? 5.6 : 4.2)"
                :fill="p.noRecord ? '#ffffff' : s.color" :stroke="s.color" stroke-width="1.8" />
      </g>

      <g class="trend-x">
        <text v-for="(p, i) in xLabels" :key="'x' + i"
              :x="p.x" :y="H - 7" text-anchor="middle">{{ p.text }}</text>
      </g>

      <g class="trend-bands">
        <rect v-for="(p, i) in points" :key="'b' + i"
              :x="band(i).x" :y="PAD.t" :width="band(i).w" :height="innerH()"
              @mouseenter="onEnter($event, i)" @mousemove="onEnter($event, i)" @click="onClick($event, i)" />
      </g>
    </svg>
    <div v-else class="trend-empty">{{ emptyText }}</div>

    <div v-if="tip.show" class="trend-tip" :style="{ left: tip.x + 'px', top: tip.y + 'px' }">
      <div class="trend-tip-hd"><b>{{ tip.title }}</b></div>
      <div v-for="s in series" :key="s.key" class="trend-tip-row">
        <i>{{ s.label }}</i><b>{{ fmt(tip.vals[s.key]) }} {{ unit }}</b>
      </div>
      <div v-if="selectable" class="trend-tip-sub">{{ tip.days ? '点击展开本月每日曲线' : '本月无缴费记录' }}</div>
    </div>
  </div>
</template>

<script setup>
import { computed, reactive, ref, watch } from 'vue'

const props = defineProps({
  // [{ label:'11月', personCount:120, activeCount:110, noRecord:false, days:[...] }]
  points: { type: Array, default: () => [] },
  // [{ key:'personCount', label:'参保个数', color:'#0f766e' }]
  series: { type: Array, default: () => [] },
  unit:       { type: String, default: '人' },
  selectable: { type: Boolean, default: false },   // 月度图：点击某一列向父级抛 select
  selectedIndex: { type: Number, default: null },  // 已下钻的那一列，常亮显示
  emptyText:  { type: String, default: '数据不足，暂无可绘制的统计点。' }
})
const emit = defineEmits(['select'])

const W = 720, H = 250
const PAD = { l: 52, r: 18, t: 18, b: 30 }

const wrap = ref()
const active = ref(null)
const tipXY = reactive({ x: 0, y: 0 })

/** 有下钻选中项时常亮那一列，否则跟随鼠标 */
const shown = computed(() => (active.value !== null ? active.value : props.selectedIndex))

const niceMax = computed(() => {
  let peak = 0
  props.points.forEach((p) => props.series.forEach((s) => {
    const v = Number(p[s.key] || 0)
    if (v > peak) peak = v
  }))
  if (peak <= 0) return 10
  const exp = Math.pow(10, Math.floor(Math.log10(peak)))
  return [1, 2, 2.5, 5, 10].map((m) => m * exp).find((c) => c >= peak) || peak
})

const innerW = () => W - PAD.l - PAD.r
const innerH = () => H - PAD.t - PAD.b
const xAt = (i) => PAD.l + (props.points.length <= 1 ? innerW() / 2 : (innerW() * i) / (props.points.length - 1))
const yAt = (v) => PAD.t + innerH() - (innerH() * Math.max(0, v)) / niceMax.value

const gridLines = computed(() => {
  const out = []
  for (let i = 0; i <= 4; i++) {
    const v = (niceMax.value * i) / 4
    out.push({ y: yAt(v), label: fmt(v) })
  }
  return out
})

const drawn = computed(() => props.series.map((s) => {
  const nodes = props.points.map((p, i) => ({
    x: xAt(i),
    y: yAt(Number(p[s.key] || 0)),
    noRecord: !!p.noRecord
  }))
  return { key: s.key, color: s.color, nodes, line: nodes.map((n) => `${n.x.toFixed(1)},${n.y.toFixed(1)}`).join(' ') }
}))

const xLabels = computed(() => {
  const len = props.points.length
  const every = Math.max(1, Math.ceil(len / 12))
  return props.points
    .map((p, i) => ({ i, x: xAt(i), text: p.label || p.year }))
    .filter((t) => t.i % every === 0 || t.i === len - 1)
})

const tip = computed(() => {
  const i = shown.value
  if (i === null || i === undefined || !props.points[i]) return { show: false }
  const p = props.points[i]
  const vals = {}
  props.series.forEach((s) => { vals[s.key] = p[s.key] })
  return { show: true, x: tipXY.x, y: tipXY.y, title: p.label || p.year, vals, days: p.days }
})

/** 一整列作为热区，鼠标不必命中圆点；两端收窄避免溢出绘图区 */
function band(i) {
  const len = props.points.length
  const step = len <= 1 ? innerW() : innerW() / (len - 1)
  let x = xAt(i) - step / 2
  if (x < PAD.l - 6) x = PAD.l - 6
  let w = step
  const right = W - PAD.r + 6
  if (x + w > right) w = right - x
  return { x, w: Math.max(6, w) }
}

function locate(ev) {
  const el = wrap.value
  if (!el) return
  const r = el.getBoundingClientRect()
  tipXY.x = Math.min(Math.max(ev.clientX - r.left, 10), Math.max(20, r.width - 10))
  tipXY.y = Math.max(ev.clientY - r.top, 24)
}
function onEnter(ev, i) { active.value = i; locate(ev) }
function onLeaveSvg() { active.value = null }
function onClick(ev, i) {
  locate(ev)
  if (props.selectable) emit('select', i)
}

watch(() => [props.points, props.series], () => { active.value = null })

const ariaText = computed(() => `${props.series.map((s) => s.label).join('、')}趋势，${props.points.length} 个时段`)

function fmt(v) {
  const n = Number(v || 0)
  if (n >= 10000) return (n / 10000).toFixed(n >= 100000 ? 0 : 1) + '万'
  return Number.isInteger(n) ? String(n) : n.toFixed(1)
}
</script>

<style scoped>
.trend { position: relative; width: 100%; }
.trend-svg { display: block; width: 100%; height: auto; }
.trend-grid line { stroke: #e2e8f0; stroke-width: 1; }
.trend-grid text { fill: #94a3b8; font-size: 11px; }
.trend-x text { fill: #64748b; font-size: 12px; }
.trend-empty { color: #94a3b8; font-size: 13px; padding: 20px 0; text-align: center; }
.trend-bands rect { fill: transparent; cursor: pointer; }
.trend-cursor { stroke: #cbd5e1; stroke-width: 1; stroke-dasharray: 3 3; }
.trend-cursor.on { stroke: #0d9488; stroke-width: 1.5; stroke-dasharray: none; }
.trend-tip {
  position: absolute; z-index: 5; pointer-events: none;
  transform: translate(-50%, calc(-100% - 12px));
  min-width: 124px; max-width: 240px; padding: 7px 9px;
  background: rgba(15, 23, 42, .94); color: #f8fafc;
  border-radius: 6px; font-size: 12px; line-height: 1.55;
  box-shadow: 0 6px 18px rgba(15, 23, 42, .22);
}
.trend-tip-hd { font-size: 13px; margin-bottom: 3px; }
.trend-tip-row { display: flex; justify-content: space-between; gap: 16px; }
.trend-tip-row i { font-style: normal; color: #cbd5e1; }
.trend-tip-sub { color: #5eead4; font-size: 11px; margin-top: 3px; }
</style>
