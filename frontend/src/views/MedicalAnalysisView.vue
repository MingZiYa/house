<template>
  <div class="page">
    <el-card shadow="never" class="hdr">
      <div class="hdr-row">
        <div class="hdr-left">
          <span class="hdr-title">🏥 参保分析</span>
          <span class="hdr-sub">{{ year || '（当前业务年度）' }} · 一键总览 参保率 / 险种结构 / 组别排行</span>
        </div>
        <div class="hdr-tools">
          <el-select v-model="year" placeholder="当前业务年度" clearable size="small" style="width:140px" @change="load">
            <el-option v-for="y in YEARS" :key="y" :label="y + ' 年度'" :value="y" />
          </el-select>
          <el-button :icon="Refresh" circle :loading="loading" @click="load" />
        </div>
      </div>
    </el-card>

    <div v-loading="loading" class="body">
      <!-- 总览指标条 -->
      <StatBar :items="statItems" />

      <!-- 年度 × 险种交叉趋势 -->
      <el-card shadow="never" class="blk">
        <template #header>
          <div class="blk-hd">
            <span class="blk-h">📈 近 6 年 · 职工 vs 居民 正常参保人数</span>
            <span class="blk-tip">职工 · 居民 双线对比，右侧为缴费合计（元）</span>
          </div>
        </template>
        <div v-if="cross.length" class="cross-chart">
          <div class="cross-bar-wrap">
            <div class="cross-bars">
              <div v-for="p in cross" :key="p.year" class="cross-col">
                <div class="cross-bar-pair">
                  <div class="cross-bar res" :style="{ height: barH(p.residentActive) + '%' }">
                    <span class="cross-val">{{ p.residentActive }}</span>
                  </div>
                  <div class="cross-bar wrk" :style="{ height: barH(p.workerActive) + '%' }">
                    <span class="cross-val">{{ p.workerActive }}</span>
                  </div>
                </div>
                <div class="cross-pay" :style="{ height: payBarH(p.paymentTotal) + '%' }"></div>
                <div class="cross-year">{{ p.year.slice(2) }}</div>
              </div>
            </div>
            <div class="cross-legend">
              <span><i class="lg-res" /> 居民医保</span>
              <span><i class="lg-wrk" /> 职工医保</span>
              <span><i class="lg-pay" /> 缴费合计</span>
            </div>
          </div>
        </div>
        <div v-else class="empty">暂无近 6 年的参保台账数据</div>
      </el-card>

      <!-- 今年 vs 去年 居民参保对比 -->
      <el-card shadow="never" class="blk" v-if="yoy.curYear">
        <template #header>
          <div class="blk-hd">
            <span class="blk-h">📊 居民参保同比（{{ yoy.lastYear }} → {{ yoy.curYear }}）</span>
            <span class="blk-tip">新增 = 今年有 去年没有 &nbsp;·&nbsp; 断保 = 去年有 今年没有（需重点催缴）</span>
          </div>
        </template>

        <div class="yoy-grid">
          <!-- 3 组对比指标 -->
          <div class="yoy-kv">
            <div class="yoy-kv-top">
              <span class="yoy-label">参保人数</span>
              <span class="yoy-delta" :class="yoy.deltaCount >= 0 ? 'up' : 'down'">
                {{ yoy.deltaCount >= 0 ? '↑' : '↓' }} {{ Math.abs(yoy.deltaCount) }}
              </span>
            </div>
            <div class="yoy-kv-row">
              <span class="yoy-yr">{{ yoy.lastYear }}</span>
              <span class="yoy-num last">{{ yoy.lastCount }}</span>
            </div>
            <div class="yoy-kv-row">
              <span class="yoy-yr">{{ yoy.curYear }}</span>
              <span class="yoy-num cur">{{ yoy.curCount }}</span>
            </div>
            <div class="yoy-bar-track"><i class="yoy-bar cur" :style="{ width: yoyBarW('count') }" /></div>
          </div>

          <div class="yoy-kv">
            <div class="yoy-kv-top">
              <span class="yoy-label">缴费合计</span>
              <span class="yoy-delta" :class="yoy.deltaPayment >= 0 ? 'up' : 'down'">
                {{ yoy.deltaPayment >= 0 ? '↑' : '↓' }} ¥{{ Math.abs(yoy.deltaPayment).toLocaleString() }}
              </span>
            </div>
            <div class="yoy-kv-row">
              <span class="yoy-yr">{{ yoy.lastYear }}</span>
              <span class="yoy-num last">¥{{ yoy.lastPayment?.toLocaleString() }}</span>
            </div>
            <div class="yoy-kv-row">
              <span class="yoy-yr">{{ yoy.curYear }}</span>
              <span class="yoy-num cur">¥{{ yoy.curPayment?.toLocaleString() }}</span>
            </div>
            <div class="yoy-bar-track"><i class="yoy-bar cur" :style="{ width: yoyBarW('payment') }" /></div>
          </div>

          <div class="yoy-kv">
            <div class="yoy-kv-top">
              <span class="yoy-label">人均缴费</span>
              <span class="yoy-delta" :class="yoy.deltaAvg >= 0 ? 'up' : 'down'">
                {{ yoy.deltaAvg >= 0 ? '↑' : '↓' }} ¥{{ Math.abs(yoy.deltaAvg) }}
              </span>
            </div>
            <div class="yoy-kv-row">
              <span class="yoy-yr">{{ yoy.lastYear }}</span>
              <span class="yoy-num last">¥{{ yoy.lastAvg }}</span>
            </div>
            <div class="yoy-kv-row">
              <span class="yoy-yr">{{ yoy.curYear }}</span>
              <span class="yoy-num cur">¥{{ yoy.curAvg }}</span>
            </div>
            <div class="yoy-bar-track"><i class="yoy-bar cur" :style="{ width: yoyBarW('avg') }" /></div>
          </div>
        </div>

        <!-- 新增 / 断保 名单 -->
        <div class="yoy-lists">
          <div class="yoy-list">
            <div class="yoy-list-hd add">🆕 新增参保 <span class="yoy-list-total">{{ yoy.addedTotal }} 人</span></div>
            <el-table :data="yoy.addedList || []" size="small" border height="220" max-height="220">
              <el-table-column prop="groupName" label="组别" width="90" />
              <el-table-column prop="name" label="姓名" width="80" />
              <el-table-column prop="idCard" label="身份证" />
              <el-table-column prop="paymentAmount" label="缴费" width="90" align="right">
                <template #default="{ row }">¥{{ row.paymentAmount }}</template>
              </el-table-column>
            </el-table>
            <div v-if="yoy.addedTotal > 50" class="yoy-more">…等共 {{ yoy.addedTotal }} 人</div>
          </div>

          <div class="yoy-list">
            <div class="yoy-list-hd lose">⚠️ 断保 <span class="yoy-list-total">{{ yoy.lapsedTotal }} 人</span></div>
            <el-table :data="yoy.lapsedList || []" size="small" border height="220" max-height="220">
              <el-table-column prop="groupName" label="组别" width="90" />
              <el-table-column prop="name" label="姓名" width="80" />
              <el-table-column prop="idCard" label="身份证" />
              <el-table-column prop="paymentAmount" label="去年缴费" width="90" align="right">
                <template #default="{ row }">¥{{ row.paymentAmount }}</template>
              </el-table-column>
            </el-table>
            <div v-if="yoy.lapsedTotal > 50" class="yoy-more">…等共 {{ yoy.lapsedTotal }} 人</div>
          </div>
        </div>

        <!-- 按组别去向汇总 -->
        <div class="yoy-hd-sep">📍 按组别去向（去年 vs 今年 参保人数增减明细）</div>
        <el-table :data="yoy.byGroup || []" size="small" border stripe>
          <el-table-column prop="groupName" label="组别" min-width="120">
            <template #default="{ row }">
              <b>{{ row.groupName || '未分组' }}</b>
            </template>
          </el-table-column>
          <el-table-column prop="lastCount" label="去年参保" width="100" align="center" />
          <el-table-column prop="curCount" label="今年参保" width="100" align="center" />
          <el-table-column label="净增减" width="100" align="center">
            <template #default="{ row }">
              <span :class="row.delta >= 0 ? 'up' : 'down'">{{ row.delta >= 0 ? '+' : '' }}{{ row.delta }}</span>
            </template>
          </el-table-column>
          <el-table-column label="去向明细" min-width="420">
            <template #default="{ row }">
              <span class="tag enter">🆕 新增 {{ row.entered || 0 }}</span>
              <span class="tag leave">⚠️ 断保 {{ row.left || 0 }}</span>
              <span class="tag move-in">↗ 从别组迁入 {{ row.movedIn || 0 }}</span>
              <span class="tag move-out">↘ 迁去别组 {{ row.movedOut || 0 }}</span>
            </template>
          </el-table-column>
        </el-table>

        <!-- 跨组转移明细 -->
        <div v-if="yoy.migrateTotal > 0" class="yoy-hd-sep">🔄 跨组转移明细（去年 A 村 → 今年 B 村）</div>
        <el-table v-if="yoy.migrateTotal > 0" :data="yoy.migrateList || []" size="small" border stripe max-height="260">
          <el-table-column prop="name" label="姓名" width="90" />
          <el-table-column prop="idCard" label="身份证" />
          <el-table-column label="去年组别" width="140">
            <template #default="{ row }"><span class="from-tag">{{ row.fromGroup }}</span></template>
          </el-table-column>
          <el-table-column label="→" width="50" align="center" class-name="arrow-col">
            <template #default>➡️</template>
          </el-table-column>
          <el-table-column label="今年组别" width="140">
            <template #default="{ row }"><span class="to-tag">{{ row.toGroup }}</span></template>
          </el-table-column>
        </el-table>
        <div v-if="yoy.migrateTotal > 50" class="yoy-more">…等共 {{ yoy.migrateTotal }} 人发生跨组转移</div>
      </el-card>

      <div class="grid2">
        <!-- 组别参保率排行 -->
        <el-card shadow="never" class="blk">
          <template #header>
            <div class="blk-hd">
              <span class="blk-h">📍 组别参保率排行</span>
              <span class="blk-tip">参保率 = 参保人 ÷ 组别在册人口</span>
            </div>
          </template>
          <div class="bars">
            <div v-for="g in groups" :key="g.groupName" class="bar-row">
              <span class="b-name">{{ g.groupName || '未分组' }}</span>
              <span class="b-track">
                <i :style="{ width: g.coverageRate + '%', background: rateColor(g.coverageRate) }" />
              </span>
              <span class="b-val">
                {{ g.insuredCount }} / {{ g.population || '?' }}
                <b :style="{ color: rateColor(g.coverageRate) }">{{ g.coverageRate }}%</b>
              </span>
            </div>
            <div v-if="!groups.length" class="empty">暂无组别参保数据</div>
          </div>
        </el-card>

        <!-- 险种结构饼图（简化为百分比横条） -->
        <el-card shadow="never" class="blk">
          <template #header>
            <div class="blk-hd">
              <span class="blk-h">🥧 险种结构</span>
              <span class="blk-tip">当年正常参保的险种分布</span>
            </div>
          </template>
          <div v-if="overview.personCount > 0" class="struct">
            <div class="struct-row">
              <div class="struct-label">居民医保</div>
              <div class="struct-track">
                <div class="struct-fill resi" :style="{ width: residentPct + '%' }" />
              </div>
              <div class="struct-num">{{ overview.residentCount || 0 }} 人 · {{ residentPct }}%</div>
            </div>
            <div class="struct-row">
              <div class="struct-label">职工医保</div>
              <div class="struct-track">
                <div class="struct-fill work" :style="{ width: workerPct + '%' }" />
              </div>
              <div class="struct-num">{{ overview.workerCount || 0 }} 人 · {{ workerPct }}%</div>
            </div>
            <div class="struct-row" v-if="otherPct > 0">
              <div class="struct-label">其它</div>
              <div class="struct-track">
                <div class="struct-fill other" :style="{ width: otherPct + '%' }" />
              </div>
              <div class="struct-num">{{ otherCount }} 人 · {{ otherPct }}%</div>
            </div>
          </div>
          <div v-else class="empty">暂无当年参保数据</div>
        </el-card>
      </div>

      <!-- 组别详细统计表 -->
      <el-card shadow="never" class="blk">
        <template #header>
          <div class="blk-hd">
            <span class="blk-h"><el-icon style="vertical-align: -3px; margin-right: 4px;"><Document /></el-icon>组别缴费详表</span>
            <span class="blk-tip">人均缴费 = 缴费合计 ÷ 参保人数；补贴占比 = 补贴 ÷ 缴费</span>
          </div>
        </template>
        <el-table :data="groups" border stripe size="small" max-height="360">
          <el-table-column prop="groupName" label="组别" min-width="120">
            <template #default="{ row }">{{ row.groupName || '未分组' }}</template>
          </el-table-column>
          <el-table-column prop="population" label="在册人口" width="90" align="center" />
          <el-table-column prop="insuredCount" label="参保人" width="90" align="center" />
          <el-table-column label="参保率" width="140" align="center">
            <template #default="{ row }">
              <el-progress :percentage="row.coverageRate || 0" :color="rateColor(row.coverageRate)" :stroke-width="12" :show-text="false" />
              <span class="rate-num">{{ row.coverageRate || 0 }}%</span>
            </template>
          </el-table-column>
          <el-table-column prop="paymentTotal" label="缴费合计" width="110" align="right">
            <template #default="{ row }">¥ {{ row.paymentTotal?.toLocaleString() || 0 }}</template>
          </el-table-column>
          <el-table-column prop="subsidyTotal" label="政府补贴" width="110" align="right">
            <template #default="{ row }">¥ {{ row.subsidyTotal?.toLocaleString() || 0 }}</template>
          </el-table-column>
          <el-table-column prop="avgPayment" label="人均缴费" width="100" align="right">
            <template #default="{ row }">¥ {{ row.avgPayment?.toLocaleString() || 0 }}</template>
          </el-table-column>
          <el-table-column label="补贴占比" width="100" align="center">
            <template #default="{ row }">{{ row.subsidyRatio || 0 }}%</template>
          </el-table-column>
        </el-table>
      </el-card>

      <!-- 参保单位（insurance_company）统计 -->
      <el-card shadow="never" class="blk">
        <template #header>
          <div class="blk-hd">
            <span class="blk-h">🏢 参保单位统计</span>
            <span class="blk-tip">按 insurance_company 字段分组；「溪尾村」等重点单位高亮显示</span>
          </div>
        </template>
        <div v-if="companies.length" class="company-wrap">
          <!-- 条形图 -->
          <div class="bars companies-bars">
            <div v-for="c in companies" :key="c.company" class="bar-row company-bar" :class="{ highlight: isXwc(c.company) }">
              <span class="b-name company-name" :title="c.company">{{ c.company }}</span>
              <span class="b-track">
                <i :style="{ width: c.coverageRate + '%', background: isXwc(c.company) ? '#10b981' : rateColor(c.coverageRate) }" />
              </span>
              <span class="b-val company-val">
                {{ c.insuredCount }} 人
                <b :style="{ color: isXwc(c.company) ? '#059669' : rateColor(c.coverageRate) }">{{ c.coverageRate }}%</b>
              </span>
            </div>
          </div>
          <!-- 详表 -->
          <el-table :data="companies" border stripe size="small" max-height="320" style="margin-top:14px">
            <el-table-column prop="company" label="参保单位" min-width="180">
              <template #default="{ row }">
                <b v-if="isXwc(row.company)" style="color:#059669">★ {{ row.company }}</b>
                <span v-else>{{ row.company }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="insuredCount" label="参保人" width="90" align="center" />
            <el-table-column prop="activeCount" label="正常参保" width="100" align="center" />
            <el-table-column label="占总人口比率" width="150" align="center">
              <template #default="{ row }">
                <el-progress :percentage="Math.min(row.coverageRate || 0, 100)" :color="rateColor(row.coverageRate)" :stroke-width="12" :show-text="false" />
                <span class="rate-num">{{ row.coverageRate }}%</span>
              </template>
            </el-table-column>
            <el-table-column prop="paymentTotal" label="缴费合计" width="120" align="right">
              <template #default="{ row }">¥ {{ row.paymentTotal?.toLocaleString() || 0 }}</template>
            </el-table-column>
            <el-table-column prop="avgPayment" label="人均缴费" width="110" align="right">
              <template #default="{ row }">¥ {{ row.avgPayment?.toLocaleString() || 0 }}</template>
            </el-table-column>
            <el-table-column label="补贴占比" width="100" align="center">
              <template #default="{ row }">{{ row.subsidyRatio || 0 }}%</template>
            </el-table-column>
          </el-table>
        </div>
        <div v-else class="empty">暂无参保单位统计数据</div>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { Refresh, Document } from '@element-plus/icons-vue'
import * as api from '../api/medical'
import { getBusinessYear } from '../api/system'
import StatBar from '../components/StatBar.vue'

const CURRENT_YEAR = ref('')
const YEARS = ref([])

const loading = ref(false)
const year = ref('')
const overview = reactive({})
const groups = ref([])
const cross = ref([])
const yoy = reactive({})
const companies = ref([])

// StatBar 总览
const statItems = computed(() => [
  { label: '在册人口', value: overview.population, icon: '👥', unit: '人' },
  { label: '参保人数', value: overview.personCount, icon: '🩺', unit: '人' },
  { label: '参保率', value: overview.coverageRate, icon: '📊', unit: '%' },
  { label: '缴费合计', value: overview.paymentTotal, icon: '💰', unit: '元' },
  { label: '政府补贴', value: overview.subsidyTotal, icon: '🏥', unit: '元' },
  { label: '职工 / 居民', value: `${overview.workerCount || 0} / ${overview.residentCount || 0}`, icon: '👷', unit: '' }
])

// 险种结构百分比
const residentPct = computed(() => {
  const t = overview.personCount || 0
  return t > 0 ? Math.round((overview.residentCount || 0) * 100 / t) : 0
})
const workerPct = computed(() => {
  const t = overview.personCount || 0
  return t > 0 ? Math.round((overview.workerCount || 0) * 100 / t) : 0
})
const otherCount = computed(() => (overview.personCount || 0) - (overview.residentCount || 0) - (overview.workerCount || 0))
const otherPct = computed(() => {
  const t = overview.personCount || 0
  return t > 0 ? Math.round(otherCount.value * 100 / t) : 0
})

// 柱状图归一化（找最大）
const maxPerson = computed(() => {
  let m = 0
  cross.value.forEach(p => { m = Math.max(m, p.residentActive || 0, p.workerActive || 0) })
  return m || 1
})
const maxPay = computed(() => {
  let m = 0
  cross.value.forEach(p => { m = Math.max(m, p.paymentTotal || 0) })
  return m || 1
})
const barH = v => maxPerson.value > 0 ? Math.max(4, v * 100 / maxPerson.value) : 0
const payBarH = v => maxPay.value > 0 ? Math.max(2, v * 100 / maxPay.value * 0.6) : 0

// 参保率颜色（红<60 黄60-80 绿>80）
const rateColor = r => r >= 80 ? '#10b981' : r >= 60 ? '#f59e0b' : '#ef4444'
// 判断是否溪尾村（重点单位，高亮）
const isXwc = name => name && name.includes('溪尾')
const yoyBarW = k => {
  const keys = {
    count: ['curCount', 'lastCount'],
    payment: ['curPayment', 'lastPayment'],
    avg: ['curAvg', 'lastAvg']
  }
  const [c, l] = keys[k]
  const m = Math.max(yoy[c] || 0, yoy[l] || 0, 1)
  return Math.max(4, Math.round((yoy[c] || 0) * 100 / m)) + '%'
}

async function load() {
  loading.value = true
  try {
    const r = await api.getMedicalAnalysis(year.value || undefined)
    const d = (r && r.data) || {}
    Object.assign(overview, d.overview || {})
    Object.assign(yoy, d.residentYoY || {})
    groups.value = d.groups || []
    cross.value = d.yearTypeCross || []
    companies.value = d.companies || []
  } catch (e) {
    console.warn('参保分析加载失败', e)
  } finally {
    loading.value = false
  }
}

async function init() {
  try {
    const r = await getBusinessYear()
    CURRENT_YEAR.value = r?.data?.year || String(new Date().getFullYear())
    const yNum = Number((CURRENT_YEAR.value.match(/\d{4}/) || [])[0] || new Date().getFullYear())
    YEARS.value = Array.from({ length: 6 }, (_, i) => String(yNum - i))
  } catch {
    const y = new Date().getFullYear()
    YEARS.value = Array.from({ length: 6 }, (_, i) => String(y - i))
  }
  load()
}

onMounted(init)
</script>

<style scoped>
.page { padding: 16px; }
.hdr { margin-bottom: 12px; }
.hdr-row { display: flex; align-items: center; justify-content: space-between; }
.hdr-title { font-size: 17px; font-weight: 600; }
.hdr-sub { color: #666; font-size: 12px; margin-left: 12px; }
.hdr-tools { display: flex; gap: 8px; align-items: center; }

.body { display: flex; flex-direction: column; gap: 12px; }
.blk .blk-hd { display: flex; align-items: center; gap: 8px; }
.blk-h { font-weight: 600; }
.blk-tip { color: #999; font-size: 12px; }
.grid2 { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
@media (max-width: 900px) { .grid2 { grid-template-columns: 1fr; } }

.empty { text-align: center; padding: 24px; color: #999; font-size: 13px; }

/* ====== 交叉柱状图 ====== */
.cross-chart { padding: 8px 0; }
.cross-bars { display: flex; align-items: flex-end; gap: 16px; height: 220px; padding: 0 8px; position: relative; }
.cross-col { flex: 1; display: flex; flex-direction: column; align-items: center; height: 100%; }
.cross-bar-pair { display: flex; gap: 3px; align-items: flex-end; height: calc(100% - 20px); }
.cross-bar { width: 18px; border-radius: 3px 3px 0 0; position: relative; min-height: 2px; transition: height .3s; }
.cross-bar.res { background: linear-gradient(180deg, #34d399, #059669); }
.cross-bar.wrk { background: linear-gradient(180deg, #fb923c, #ea580c); }
.cross-bar .cross-val { position: absolute; top: -18px; left: 50%; transform: translateX(-50%); font-size: 11px; color: #555; white-space: nowrap; }
.cross-pay { width: 38px; background: linear-gradient(180deg, #818cf8, #6366f1); border-radius: 3px 3px 0 0; min-height: 2px; }
.cross-year { margin-top: 6px; font-size: 12px; color: #666; }
.cross-legend { display: flex; justify-content: center; gap: 20px; margin-top: 12px; font-size: 12px; color: #666; }
.cross-legend i { display: inline-block; width: 12px; height: 12px; border-radius: 2px; margin-right: 4px; vertical-align: middle; }
.lg-res { background: #059669; }
.lg-wrk { background: #ea580c; }
.lg-pay { background: #6366f1; }

/* ====== 条形图（组别排行） ====== */
.bars { display: flex; flex-direction: column; gap: 8px; padding: 4px 0; }
.bar-row { display: flex; align-items: center; gap: 10px; font-size: 13px; }
.bar-row .b-name { width: 90px; color: #333; flex-shrink: 0; }
.bar-row .b-track { flex: 1; height: 18px; background: #f1f5f9; border-radius: 9px; overflow: hidden; }
.bar-row .b-track i { display: block; height: 100%; border-radius: 9px; transition: width .4s; min-width: 2px; }
.bar-row .b-val { width: 140px; text-align: right; color: #555; flex-shrink: 0; font-size: 12px; }
.bar-row .b-val b { font-weight: 600; margin-left: 4px; }

/* ====== 险种结构 ====== */
.struct { display: flex; flex-direction: column; gap: 12px; padding: 8px 0; }
.struct-row { display: flex; align-items: center; gap: 10px; }
.struct-label { width: 70px; font-size: 13px; color: #444; flex-shrink: 0; }
.struct-track { flex: 1; height: 22px; background: #f1f5f9; border-radius: 11px; overflow: hidden; }
.struct-fill { height: 100%; border-radius: 11px; transition: width .4s; }
.struct-fill.resi { background: linear-gradient(90deg, #34d399, #059669); }
.struct-fill.work { background: linear-gradient(90deg, #fb923c, #ea580c); }
.struct-fill.other { background: linear-gradient(90deg, #a3a3a3, #737373); }
.struct-num { width: 120px; text-align: right; font-size: 12px; color: #555; flex-shrink: 0; }

/* ====== 表格内进度条 ====== */
.rate-num { font-size: 12px; color: #333; margin-left: 4px; }

/* ====== YoY 对比块 ====== */
.yoy-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 16px; margin-bottom: 20px; }
@media (max-width: 900px) { .yoy-grid { grid-template-columns: 1fr; } }

.yoy-kv { background: #fafbfc; border: 1px solid #eef1f5; border-radius: 10px; padding: 14px 16px; }
.yoy-kv-top { display: flex; justify-content: space-between; align-items: center; margin-bottom: 10px; }
.yoy-label { font-size: 13px; color: #555; }
.yoy-delta { font-size: 12px; font-weight: 600; padding: 2px 8px; border-radius: 10px; }
.yoy-delta.up { color: #059669; background: #d1fae5; }
.yoy-delta.down { color: #dc2626; background: #fee2e2; }
.yoy-kv-row { display: flex; justify-content: space-between; align-items: baseline; font-size: 12px; color: #666; line-height: 1.6; }
.yoy-num.last { color: #94a3b8; }
.yoy-num.cur { color: #0f172a; font-weight: 600; }
.yoy-bar-track { margin-top: 8px; height: 6px; background: #e2e8f0; border-radius: 3px; overflow: hidden; }
.yoy-bar { display: block; height: 100%; border-radius: 3px; background: linear-gradient(90deg, #06b6d4, #0891b2); }

.yoy-lists { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; }
@media (max-width: 900px) { .yoy-lists { grid-template-columns: 1fr; } }
.yoy-list-hd { font-size: 13px; font-weight: 600; margin-bottom: 8px; padding: 6px 10px; border-radius: 6px; }
.yoy-list-hd.add { background: #d1fae5; color: #047857; }
.yoy-list-hd.lose { background: #fee2e2; color: #b91c1c; }
.yoy-list-total { margin-left: 6px; font-weight: 500; font-size: 12px; }
.yoy-more { text-align: center; font-size: 11px; color: #94a3b8; margin-top: 6px; }

/* 组别去向表格 */
.yoy-hd-sep { font-size: 13px; font-weight: 600; color: #334155; margin: 16px 0 8px; padding-left: 6px; border-left: 3px solid #059669; }
.yoy-kv-top .up, .yoy-kv-top .down { padding: 2px 8px; border-radius: 10px; font-size: 12px; font-weight: 600; }
.yoy-kv-top .up, .el-table .up { color: #059669; background: #d1fae5; }
.yoy-kv-top .down, .el-table .down { color: #dc2626; background: #fee2e2; }
.el-table .up, .el-table .down { padding: 2px 10px; border-radius: 10px; font-size: 12px; font-weight: 600; }
.tag { display: inline-block; padding: 2px 10px; border-radius: 10px; font-size: 12px; margin: 2px 4px 2px 0; }
.tag.enter { color: #047857; background: #d1fae5; }
.tag.leave { color: #b91c1c; background: #fee2e2; }
.tag.move-in { color: #1d4ed8; background: #dbeafe; }
.tag.move-out { color: #7c2d12; background: #ffedd5; }
.from-tag, .to-tag { padding: 2px 8px; border-radius: 6px; font-size: 12px; }
.from-tag { color: #7c2d12; background: #ffedd5; }
.to-tag { color: #1d4ed8; background: #dbeafe; }

/* 参保单位条形图 */
.company-wrap { padding: 4px 0; }
.companies-bars { max-width: 900px; }
.company-bar.highlight {
  background: #f0fdf4; border-radius: 6px;
  padding: 4px 6px; margin: -4px -6px 4px;
}
.company-name { width: 180px; font-size: 13px; }
.company-val { width: 160px; }
</style>