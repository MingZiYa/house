<template>
  <div class="page">
    <el-card shadow="never" class="hdr">
      <div class="hdr-row">
        <div class="hdr-left">
          <span class="hdr-title">📈 就业分析</span>
          <span class="hdr-sub">
            地域基准 {{ baseline.label || '未设定' }}
            <em v-if="baseline.source === 'config'">（来自配置 house.local-region）</em>
            <em v-else-if="baseline.source === 'derived'">（按户籍区划众数自动推导，想固定请配 house.local-region）</em>
            <em v-else-if="baseline.source === 'builtin'">（系统内置默认基准）</em>
            <em v-else class="bad">（无基准，地域档位全部判为待规范）</em>
          </span>
        </div>
        <div class="hdr-tools">
          <el-select v-model="group" placeholder="全部组别" clearable size="small" style="width:132px" @change="load">
            <el-option v-for="g in groups" :key="g" :label="g" :value="g" />
          </el-select>
          <el-button size="small" :loading="exporting" @click="exportAnalysis">导出 Excel</el-button>
          <el-button :icon="Refresh" circle :loading="loading" @click="load" />
        </div>
      </div>
    </el-card>

    <el-alert v-if="gov.toFix || overview.toFix" type="warning" show-icon :closable="false" class="fixbar">
      <template #title>
        {{ gov.emptyRegion || 0 }} 人已就业但未填就业地点、{{ gov.unknownRegion || 0 }} 人填的是识别不了的自由文本；
        这两类不计入县内/市内县外/市外省内/省外，也不计入外出率。
        <el-button link type="primary" size="small" @click="goLedger">去就业台账补录</el-button>
      </template>
    </el-alert>

    <div v-loading="loading" class="body">
      <StatBar :items="statItems" />

      <el-card shadow="never" class="blk">
        <template #header>
          <div class="blk-hd">
            <span class="blk-h">地域分布</span>
            <span class="blk-tip">点击档位看名单 · 再点取消</span>
          </div>
        </template>
        <div class="bars">
          <div v-for="a in areaDist" :key="a.code"
               class="bar-row clickable" :class="{ on: isAreaOn(a.code), dim: a.needFix }"
               :title="topHint(a)" @click="pickArea(a.code)">
            <span class="b-name">{{ a.label }}</span>
            <span class="b-track"><i :style="{ width: widthOf(a.count) + '%', background: colorOf(a.code) }" /></span>
            <span class="b-val">{{ a.count }} 人 · {{ a.pct }}%</span>
            <span class="b-sub">均薪 {{ a.avgIncome || 0 }}</span>
          </div>
          <div v-if="!areaDist.length" class="empty">暂无就业地点数据可分级</div>
        </div>
      </el-card>

      <div class="grid3">
        <el-card v-for="f in flows" :key="f.key" shadow="never" class="blk">
          <template #header>
            <div class="blk-hd">
              <span class="blk-h">{{ f.title }}</span>
              <span class="blk-tip">{{ f.hint }}</span>
            </div>
          </template>
          <div class="bars">
            <div v-for="s in f.list" :key="s.name" class="bar-row clickable"
                 :class="{ on: filter.area === f.area && filter.sub === s.name }"
                 @click="pickFlow(f.area, s.name)">
              <span class="b-name">{{ s.name }}</span>
              <span class="b-track"><i :style="{ width: s.bar + '%', background: f.color }" /></span>
              <span class="b-val">{{ s.count }} 人</span>
            </div>
            <div v-if="!f.list.length" class="empty">暂无</div>
          </div>
        </el-card>
      </div>

      <el-card shadow="never" class="blk">
        <template #header>
          <div class="blk-hd">
            <span class="blk-h">就业方式 × 地域</span>
            <span class="blk-tip">外出率 =（市内县外 + 市外省内 + 省外）÷ 该方式已就业</span>
          </div>
        </template>
        <el-table :data="workTypeCross" border stripe size="small" max-height="340">
          <el-table-column prop="name" label="就业方式" min-width="120" />
          <el-table-column prop="total" label="合计" width="76" align="center" />
          <el-table-column prop="inCounty" label="县内" width="70" align="center" />
          <el-table-column prop="outCounty" label="市内县外" width="92" align="center" />
          <el-table-column prop="outCity" label="市外省内" width="92" align="center" />
          <el-table-column prop="outProvince" label="省外" width="70" align="center" />
          <el-table-column prop="pending" label="待补层级" width="92" align="center" />
          <el-table-column prop="unknown" label="待规范" width="84" align="center" />
          <el-table-column label="外出率" min-width="140">
            <template #default="{ row }">
              <div class="mini"><span><i :style="{ width: row.outRatio + '%' }" /></span><b>{{ row.outRatio }}%</b></div>
            </template>
          </el-table-column>
        </el-table>
      </el-card>

      <div class="grid2">
        <el-card shadow="never" class="blk">
          <template #header><div class="blk-hd"><span class="blk-h">行业 TOP{{ industryTop.length }}</span></div></template>
          <div class="bars">
            <div v-for="it in industryTop" :key="it.name" class="bar-row">
              <span class="b-name">{{ it.name }}</span>
              <span class="b-track"><i :style="{ width: relPct(it.count, industryTop) + '%' }" /></span>
              <span class="b-val">{{ it.count }} 人 · {{ it.pct }}%</span>
              <span class="b-sub">均薪 {{ it.avgIncome || 0 }}</span>
            </div>
            <div v-if="!industryTop.length" class="empty">暂无</div>
          </div>
        </el-card>

        <el-card shadow="never" class="blk">
          <template #header>
            <div class="blk-hd">
              <span class="blk-h">月收入区间</span>
              <span class="blk-tip">社保：缴 {{ overview.socialYes || 0 }} / 未缴 {{ overview.socialNo || 0 }}</span>
            </div>
          </template>
          <div class="bars">
            <div v-for="it in incomeBuckets" :key="it.name" class="bar-row">
              <span class="b-name">{{ it.name }}</span>
              <span class="b-track"><i :style="{ width: relPct(it.count, incomeBuckets) + '%' }" /></span>
              <span class="b-val">{{ it.count }} 人 · {{ it.pct }}%</span>
            </div>
            <div v-if="!incomeBuckets.length" class="empty">暂无</div>
          </div>
        </el-card>

        <el-card shadow="never" class="blk">
          <template #header>
            <div class="blk-hd"><span class="blk-h">年龄段与外出率</span>
              <span class="blk-tip">年龄由身份证推算</span></div>
          </template>
          <el-table :data="ageDist" border stripe size="small">
            <el-table-column prop="name" label="年龄段" min-width="96" />
            <el-table-column prop="count" label="已就业" width="76" align="center" />
            <el-table-column prop="outOfCounty" label="跨县外出" width="90" align="center" />
            <el-table-column label="外出率" min-width="120">
              <template #default="{ row }">
                <div class="mini"><span><i :style="{ width: row.outRatio + '%' }" /></span><b>{{ row.outRatio }}%</b></div>
              </template>
            </el-table-column>
          </el-table>
        </el-card>

        <el-card shadow="never" class="blk">
          <template #header><div class="blk-hd"><span class="blk-h">未就业原因</span></div></template>
          <div class="bars">
            <div v-for="it in unemployedReasons" :key="it.name" class="bar-row">
              <span class="b-name">{{ it.name }}</span>
              <span class="b-track"><i :style="{ width: relPct(it.count, unemployedReasons) + '%', background: '#f59e0b' }" /></span>
              <span class="b-val">{{ it.count }} 人 · {{ it.pct }}%</span>
            </div>
            <div v-if="!unemployedReasons.length" class="empty">暂无未就业登记</div>
          </div>
        </el-card>
      </div>

      <el-card shadow="never" class="blk">
        <template #header>
          <div class="blk-hd"><span class="blk-h">组别对比</span>
            <span class="blk-tip">登记率 = 该组已就业 ÷ 该组台账人数</span></div>
        </template>
        <el-table :data="groupDist" border stripe size="small" max-height="320">
          <el-table-column prop="name" label="组别" min-width="110" />
          <el-table-column prop="employed" label="已就业" width="86" align="center" />
          <el-table-column prop="outOfCounty" label="跨县外出" width="96" align="center" />
          <el-table-column label="外出率" min-width="140">
            <template #default="{ row }">
              <div class="mini"><span><i :style="{ width: row.outRatio + '%' }" /></span><b>{{ row.outRatio }}%</b></div>
            </template>
          </el-table-column>
          <el-table-column label="登记率" min-width="140">
            <template #default="{ row }">
              <div class="mini"><span><i class="alt" :style="{ width: row.pct + '%' }" /></span><b>{{ row.pct }}%</b></div>
            </template>
          </el-table-column>
        </el-table>
      </el-card>

      <el-card v-if="filter.area" shadow="never" class="blk">
        <template #header>
          <div class="blk-hd">
            <span class="blk-h">人员名单 · {{ filterLabel }}</span>
            <div class="blk-tools">
              <el-tag v-if="peopleTruncated" type="warning" size="small" effect="plain">共 {{ people.length }} 条，已达上限</el-tag>
              <el-button link type="primary" @click="clearFilter">清除筛选</el-button>
            </div>
          </div>
        </template>
        <el-table :data="people" v-loading="peopleLoading" border stripe size="small" max-height="460">
          <el-table-column prop="name" label="姓名" width="88" />
          <el-table-column label="身份证" width="166">
            <template #default="{ row }"><span class="mono" :title="row.idCard">{{ mask(row.idCard) }}</span></template>
          </el-table-column>
          <el-table-column prop="groupName" label="组别" width="86" />
          <el-table-column prop="workType" label="就业方式" width="100" />
          <el-table-column prop="industry" label="行业" min-width="110" show-overflow-tooltip />
          <el-table-column label="就业地点" min-width="168" show-overflow-tooltip>
            <template #default="{ row }">{{ row.region || '—' }}</template>
          </el-table-column>
          <el-table-column prop="areaLabel" label="分档" width="100" />
          <el-table-column label="年龄" width="66" align="center">
            <template #default="{ row }">{{ row.age ?? '—' }}</template>
          </el-table-column>
          <el-table-column label="月收入" width="86" align="right">
            <template #default="{ row }">{{ row.monthlyIncome ?? '—' }}</template>
          </el-table-column>
          <el-table-column label="操作" width="76" align="center" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" size="small" @click="goPerson(row)">修改</el-button>
            </template>
          </el-table-column>
          <template #empty><div class="empty">该档位下暂无人员</div></template>
        </el-table>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted, onActivated } from 'vue'
import { useRouter } from 'vue-router'
import { Refresh } from '@element-plus/icons-vue'
import StatBar from '../components/StatBar.vue'
import { analysisEmployment, analysisPeople, onAnalysisExport } from '../api/employment'
import { getOptions } from '../api/household'

const router = useRouter()
const loading = ref(false)
const exporting = ref(false)
const peopleLoading = ref(false)
const group = ref('')
const groups = ref([])
const data = ref({})
const people = ref([])
const peopleTruncated = ref(false)
const filter = reactive({ area: '', sub: '' })

// 由近及远：绿→蓝→橙→红，两类待治理档固定灰，避免被误读成「外出」
const AREA_COLORS = {
  IN_COUNTY: '#16a34a', OUT_COUNTY: '#0ea5e9', IN_CITY: '#94a3b8',
  OUT_CITY: '#f59e0b', IN_PROVINCE: '#a8a29e', OUT_PROVINCE: '#ef4444',
  UNKNOWN: '#cbd5e1', EMPTY: '#cbd5e1'
}
const colorOf = (code) => AREA_COLORS[code] || 'var(--primary, #667eea)'

const baseline = computed(() => data.value.baseline || {})
const overview = computed(() => data.value.overview || {})
const gov = computed(() => data.value.governance || {})
const areaDist = computed(() => data.value.areaDist || [])
const workTypeCross = computed(() => data.value.workTypeCross || [])
const industryTop = computed(() => data.value.industryTop || [])
const incomeBuckets = computed(() => data.value.incomeBuckets || [])
const ageDist = computed(() => data.value.ageDist || [])
const groupDist = computed(() => data.value.groupDist || [])
const unemployedReasons = computed(() => data.value.unemployedReasons || [])

/** 条形以最大档为满格：县内通常占大头，按总数归一会让小档位糊成一条线 */
function widthOf(n) {
  const max = Math.max(1, ...areaDist.value.map((a) => a.count || 0))
  return Math.max(2, Math.round(((n || 0) / max) * 100))
}
function relPct(n, list) {
  const max = Math.max(1, ...(list || []).map((x) => x.count || 0))
  return Math.max(2, Math.round(((n || 0) / max) * 100))
}
const isAreaOn = (code) => filter.area === code && !filter.sub
function topHint(a) {
  if (!a.top || !a.top.length) return a.label
  return `${a.label}｜主要${a.topKind}：` + a.top.map((t) => `${t.name} ${t.count}`).join('、')
}

/** 三张流向卡：省外看省份，市外省内看省内其他市，市内县外看本市其他区县 */
const flows = computed(() => {
  const withBar = (list) => {
    const arr = list || []
    const max = Math.max(1, ...arr.map((x) => x.count || 0))
    return arr.map((x) => ({ ...x, bar: Math.max(4, Math.round((x.count / max) * 100)) }))
  }
  return [
    { key: 'outProv', title: '省外流向 TOP10', hint: '按省份', area: 'OUT_PROVINCE', color: '#ef4444',
      list: withBar(data.value.outProvinceFlow) },
    { key: 'outCity', title: '省内市外流向', hint: '按城市', area: 'OUT_CITY', color: '#f59e0b',
      list: withBar(data.value.outCityFlow) },
    { key: 'inCity', title: '市内县外流向', hint: '按区县', area: 'OUT_COUNTY', color: '#0ea5e9',
      list: withBar(data.value.countyFlow) }
  ]
})

const statItems = computed(() => [
  { label: '在册劳动力', value: overview.value.total, icon: 'User', unit: '人',
    hint: '就业台账行数（含未就业登记）' },
  { label: '已就业', value: overview.value.employed, icon: 'Select', unit: '人', hint: '就业状态为「已就业」' },
  { label: '县内就业', value: overview.value.inCounty, icon: 'House', unit: '人',
    active: filter.area === 'IN_COUNTY' && !filter.sub,
    hint: '永兴县内 · 点击查看名单', onClick: () => pickArea('IN_COUNTY') },
  { label: '跨县外出', value: overview.value.outOfCounty, icon: 'Van', unit: '人',
    hint: '市内县外 + 市外省内 + 省外，不含待补与待规范' },
  { label: '外出率', value: overview.value.outRatio, icon: 'TrendCharts', unit: '%',
    hint: '跨县外出 ÷ 已就业' },
  { label: '人均月收入', value: overview.value.avgIncome, icon: 'Wallet', unit: '元',
    hint: '仅统计填了收入且大于 0 的记录' }
])

const filterLabel = computed(() => {
  const hit = areaDist.value.find((a) => a.code === filter.area)
  return (hit ? hit.label : filter.area) + (filter.sub ? ` · ${filter.sub}` : '')
})

/** 导出走后端组表：当前选中的组别一并带上，与页面看到的是同一份口径 */
async function exportAnalysis() {
  exporting.value = true
  try {
    await onAnalysisExport({ group: group.value || undefined })
  } finally { exporting.value = false }
}

async function load() {
  loading.value = true
  try {
    const res = await analysisEmployment({ group: group.value || undefined })
    if (res && res.success === false) return
    data.value = (res && res.data) || {}
  } finally { loading.value = false }
  if (filter.area) loadPeople()
}

async function loadPeople() {
  peopleLoading.value = true
  try {
    const res = await analysisPeople({
      area: filter.area || undefined,
      sub: filter.sub || undefined,
      group: group.value || undefined,
      limit: 300
    })
    const list = (res && res.data) || []
    people.value = list
    peopleTruncated.value = list.length >= 300
  } finally { peopleLoading.value = false }
}

function pickArea(code) {
  filter.area = filter.area === code && !filter.sub ? '' : code
  filter.sub = ''
  filter.area ? loadPeople() : (people.value = [])
}
function pickFlow(area, sub) {
  const same = filter.area === area && filter.sub === sub
  filter.area = same ? '' : area
  filter.sub = same ? '' : sub
  filter.area ? loadPeople() : (people.value = [])
}
function clearFilter() { filter.area = ''; filter.sub = ''; people.value = [] }

function goLedger() { router.push('/employment') }
function goPerson(row) {
  const kw = String(row.idCard || '')
  if (!kw) return
  router.push({ path: '/employment', query: { kw } })
}
function mask(s) {
  const x = String(s || '')
  return x.length >= 15 ? x.slice(0, 6) + '****' + x.slice(-4) : (x || '—')
}

onMounted(() => {
  load()
  getOptions().then((o) => { groups.value = (o && o.groups) || [] }).catch(() => {})
})
// 标签页机制下切回本页重取：台账侧改完就业地点，回来看占比应当立刻反映
onActivated(load)
</script>

<style scoped>
.page { display: flex; flex-direction: column; gap: 14px; }
.hdr-row { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.hdr-left { display: flex; flex-direction: column; gap: 4px; min-width: 0; }
.hdr-title { font-size: 18px; font-weight: 700; color: var(--text-1, #1e293b); }
.hdr-sub { font-size: 12px; color: var(--text-3, #94a3b8); }
.hdr-sub em { font-style: normal; color: #b45309; }
.hdr-sub em.bad { color: #dc2626; font-weight: 600; }
.hdr-tools { display: flex; align-items: center; gap: 8px; }
.fixbar { margin-top: -4px; }
.body { display: flex; flex-direction: column; gap: 14px; position: relative; min-height: 120px; }

.blk-hd { display: flex; align-items: baseline; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.blk-h { font-size: 14px; font-weight: 600; color: #334155; }
.blk-tip { font-size: 12px; color: #94a3b8; }
.blk-tools { display: flex; align-items: center; gap: 10px; }

.grid2 { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 14px; }
.grid3 { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 14px; }

.bars { display: flex; flex-direction: column; gap: 8px; }
.bar-row { display: grid; grid-template-columns: 92px 1fr auto auto; align-items: center; gap: 10px;
  font-size: 13px; border-radius: 8px; }
.bar-row.clickable { cursor: pointer; padding: 2px 4px; margin: 0 -4px; }
.bar-row.clickable:hover { background: rgba(var(--primary-rgb, 99, 102, 241), .08); }
.bar-row.on { background: rgba(var(--primary-rgb, 99, 102, 241), .16); box-shadow: inset 0 0 0 1px var(--primary, #667eea); }
.bar-row.dim .b-name { color: #94a3b8; }
.b-name { color: #475569; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.b-track { display: block; height: 10px; border-radius: 999px; background: #f1f5f9; overflow: hidden; }
.b-track i { display: block; height: 100%; border-radius: 999px; background: var(--primary, #667eea); transition: width .3s; }
.b-val { color: #1e293b; font-weight: 600; white-space: nowrap; font-variant-numeric: tabular-nums; }
.b-sub { color: #94a3b8; font-size: 12px; white-space: nowrap; font-variant-numeric: tabular-nums; }
.empty { color: #94a3b8; font-size: 13px; padding: 12px 0; text-align: center; }

.mini { display: flex; align-items: center; gap: 8px; }
.mini > span { flex: 1; height: 8px; border-radius: 999px; background: #f1f5f9; overflow: hidden; }
.mini i { display: block; height: 100%; border-radius: 999px; background: var(--primary, #667eea); }
.mini i.alt { background: #38bdf8; }
.mini b { font-size: 12px; color: #475569; min-width: 44px; text-align: right; font-variant-numeric: tabular-nums; }

.mono { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: 12px; color: #475569; }

@media (max-width: 1180px) { .grid3 { grid-template-columns: 1fr; } }
@media (max-width: 768px) {
  .grid2 { grid-template-columns: 1fr; }
  .bar-row { grid-template-columns: 78px 1fr auto; }
  .bar-row .b-sub { display: none; }
}
</style>