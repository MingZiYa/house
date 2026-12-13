<template>
  <div>
    <KwBanner :kw="activeKw" @clear="clearKw" />

    <el-alert class="mb" type="info" show-icon :closable="false"
      :title="`业务年度 ${summary.curYear || '—'} · 地域基准：${summary.baseline || '未配置'}（来源：${SOURCE_LABEL[summary.baselineSource] || summary.baselineSource || '—'}）`"
      description="应缴池 = 除死亡/迁出外的全部在册居民（外嫁、空挂户等状态照常列入，户籍状态列区分）；已缴 = 当年有「正常参保」记录，是否缴过以医保台账为准。年度切换用顶栏「参保年度」，本页实时跟随。" />

    <el-card class="filter-card mb">
      <div class="fbar">
        <el-form :inline="true" class="fbar-filters" @submit.prevent>
          <el-form-item><el-input v-model="query.keyword" placeholder="姓名/身份证/电话" clearable @input="scheduleSearch" @clear="scheduleSearch" @keyup.enter="reload" /></el-form-item>
          <el-form-item>
            <el-select v-model="query.group" placeholder="全部组别" clearable style="width:120px" @change="scheduleSearch">
              <el-option v-for="g in groups" :key="g" :label="g" :value="g" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-select v-model="query.pay" placeholder="全部缴费状态" clearable style="width:170px" @change="scheduleSearch">
              <el-option v-for="p in PAYS" :key="p.key" :label="p.label" :value="p.key" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-select v-model="query.status" placeholder="全部户籍状态" clearable style="width:130px" @change="scheduleSearch">
              <el-option v-for="s in statuses" :key="s" :label="s" :value="s" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" @click="reload">搜索</el-button>
            <el-button @click="reset">重置</el-button>
          </el-form-item>
        </el-form>
        <div class="fbar-actions">
          <el-button :icon="Download" v-perm="'sys:export'" @click="onExport">导出名单</el-button>
        </div>
      </div>
      <el-radio-group v-model="query.area" class="area-tabs" @change="scheduleSearch">
        <el-radio-button v-for="a in AREAS" :key="a.key" :value="a.key">
          {{ a.label }}<template v-if="a.key && summary.area">（{{ areaCount(a.key) }}）</template>
        </el-radio-button>
      </el-radio-group>
    </el-card>

    <StatBar :items="statItems" />

    <el-card>
      <el-skeleton v-if="loading && !rows.length" :rows="6" animated class="tbl-skeleton" />
      <el-table v-else class="center-table" :data="rows" border stripe v-loading="loading" max-height="calc(100vh - 260px)">
        <el-table-column type="index" label="序号" width="55" fixed="left" :index="(i) => (query.page - 1) * query.size + i + 1" />
        <el-table-column prop="headName" label="户主" width="70" show-overflow-tooltip>
          <template #default="{ row }">{{ row.headName || '—' }}</template>
        </el-table-column>
        <el-table-column prop="name" label="姓名" width="70" />
        <el-table-column prop="relation" label="关系" width="70">
          <template #default="{ row }">{{ row.relation || '—' }}</template>
        </el-table-column>
        <el-table-column prop="groupName" label="组别" width="80" />
        <el-table-column prop="phone" label="联系电话" min-width="105" show-overflow-tooltip />
        <el-table-column label="缴费状态" width="120">
          <template #default="{ row }">
            <span class="pay-tag" :class="'pay-' + row.payCode">{{ row.payLabel }}</span>
            <div v-if="row.payCode === 'LAPSED'" class="sub-hint warn-hint">已断缴 {{ row.lapseYears }} 年</div>
            <div v-else-if="row.curAbnormal" class="sub-hint warn-hint">今年有「{{ row.curAbnormal }}」记录</div>
          </template>
        </el-table-column>
        <el-table-column label="险种 · 参保年度" min-width="115">
          <template #default="{ row }">
            <div>{{ row.insuranceType || '—' }}</div>
            <div class="sub-hint">{{ row.insuranceYear || (row.payCode === 'UNPAID' && row.lapseYears === 1 ? '去年已参，今年未缴' : '') }}</div>
          </template>
        </el-table-column>
        <el-table-column label="参保地" min-width="150">
          <template #default="{ row }">
            <div class="addr-line">{{ row.insuranceAddress || '—' }}</div>
            <span class="area-chip" :class="{ warn: row.areaBucket === 'fix' }">{{ row.inVillage ? '在村' : row.areaLabel }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="insuranceCompany" label="参保单位" min-width="130" show-overflow-tooltip />
        <el-table-column label="身份证号" width="170">
          <template #default="{ row }">
            <el-tooltip :content="row.idCard" placement="top">
              <span class="id-mask" @click="copyId(row)">{{ maskId(row.idCard) }}</span>
            </el-tooltip>
            <el-tooltip content="复制身份证号" placement="top">
              <el-button link size="small" class="copy-btn" @click.stop="copyId(row)">
                <el-icon><CopyDocument /></el-icon>
              </el-button>
            </el-tooltip>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="110" fixed="right">
          <template #default="{ row }">
            <el-button v-if="NEED_PAY.includes(row.payCode)" link type="danger" @click="goHandle(row)">参保</el-button>
            <el-button link type="primary" @click="viewDetail(row)">记录</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination class="pager" layout="total, sizes, prev, pager, next, jumper"
        :total="total" v-model:current-page="query.page" v-model:page-size="query.size"
        :page-sizes="[20,50,100,200]" @current-change="reload" @size-change="reload" />
    </el-card>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import * as api from '../api/collection'
import { getOptions } from '../api/household'
import { useDebounceFn } from '../composables/useDebounce'
import KwBanner from '../components/KwBanner.vue'
import StatBar from '../components/StatBar.vue'
import { ElMessage } from 'element-plus'
import { CopyDocument } from '@element-plus/icons-vue'

const PAYS = [
  { key: 'PAID_R',    label: '居民医保' },
  { key: 'PAID_W',    label: '职工医保' },
  { key: 'UNPAID',    label: '未参保' },
  { key: 'NEVER',     label: '从未参保' }
]
const AREAS = [
  { key: '',            label: '全部' },
  { key: 'village',     label: '在村参保' },
  { key: 'county',      label: '县内' },
  { key: 'outCounty',   label: '县外市内' },
  { key: 'outCity',     label: '市外省内' },
  { key: 'outProvince', label: '省外' },
  { key: 'fix',         label: '待补录' }
]
const NEED_PAY = ['UNPAID', 'LAPSED', 'NEVER']
const SOURCE_LABEL = { config: '配置', derived: '户籍区划推导', builtin: '内置兜底', none: '无' }

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const groups = ref([])
const statuses = ref([])
const summary = ref({})
const query = reactive({ keyword: '', group: '', pay: '', area: '', status: '', page: 1, size: 20 })
const scheduleSearch = useDebounceFn(() => { query.page = 1; reload() }, 350)

const statItems = computed(() => {
  const s = summary.value || {}
  return [
    { label: '应缴人口', value: s.total, icon: 'User', unit: '人', hint: '除死亡/迁出外的全部在册居民' },
    { label: '居民医保', value: s.paidR, icon: 'Select', unit: '人', hint: '当年有居民医保正常参保记录' },
    { label: '职工医保', value: s.paidW, icon: 'OfficeBuilding', unit: '人', hint: '当年有职工医保正常参保记录，一般无需再缴居民医保' },
    { label: '未参保', value: (s.unpaid || 0) + (s.lapsed || 0), icon: 'AlarmClock', unit: '人', hint: '去年正常参保、今年没有缴费记录 —— 催缴主力（含断缴多年者）' },
    { label: '从未参保', value: s.never, icon: 'QuestionFilled', unit: '人', hint: '扩面对象（新增人口/外来落户等）' },
    { label: '缴费率', value: s.paidRate, icon: 'TrendCharts', unit: '%', hint: '（居民医保 + 职工医保）÷ 应缴人口' }
  ]
})
const areaCount = (k) => (summary.value.area && summary.value.area[k]) ?? 0

async function reload() {
  loading.value = true
  try {
    const res = await api.searchCollection({ ...query })
    rows.value = res.data || []
    total.value = res.total || 0
    summary.value = res.summary || {}
  } finally { loading.value = false }
}
function reset() { Object.assign(query, { keyword: '', group: '', pay: '', area: '', status: '', page: 1 }); reload() }
function onExport() { api.exportCollection({ keyword: query.keyword, group: query.group, pay: query.pay, area: query.area, status: query.status }) }

function goHandle(row) {
  router.push({ path: '/medical', query: { kw: row.idCard, add: '1', name: row.name } })
}
function viewDetail(row) {
  router.push({ path: '/medical', query: { kw: row.idCard } })
}

const route = useRoute()
const router = useRouter()
const activeKw = ref('')
function applyKw() {
  if (route.path !== '/medical-collection') return
  const kw = route.query.kw ? String(route.query.kw) : ''
  query.keyword = kw; activeKw.value = kw; reload()
}
function clearKw() {
  activeKw.value = ''; query.keyword = ''
  router.replace({ query: {} }); reload()
}

onMounted(() => { applyKw(); getOptions().then((o) => { groups.value = o.groups || []; statuses.value = o.statuses || [] }).catch(() => {}) })
watch(() => route.query.kw, applyKw)

function maskId(v) {
  const s = String(v || '')
  if (s.length < 10) return s || '—'
  return s.slice(0, 6) + '*'.repeat(s.length - 10) + s.slice(-4)
}
function copyId(row) {
  navigator.clipboard.writeText(row.idCard)
    .then(() => ElMessage.success('身份证号已复制'))
    .catch(() => ElMessage.warning('复制失败，悬浮查看完整号码'))
}
</script>

<style scoped>
.mb { margin-bottom: 12px; }
.pager { margin-top: 12px; justify-content: flex-end; }
.center-table :deep(.el-table__cell) { text-align: center; }
.area-tabs { margin-top: 4px; }
.pay-tag {
  display: inline-block; padding: 3px 12px; border-radius: 6px;
  font-size: 13px; font-weight: 700; color: #fff; letter-spacing: 0.5px;
}
.copy-btn:deep(.el-icon) { font-size: 13px; width: 13px; height: 13px; }
.copy-btn {
  padding: 2px 5px !important; margin-left: 4px !important;
  color: #94a3b8 !important; border-radius: 4px !important;
  transition: all 0.15s !important;
}
.copy-btn:hover {
  color: #1d4ed8 !important; background: #eff6ff !important;
  transform: scale(1.12);
}
.pay-PAID_R  { background: #16a34a; }
.pay-PAID_W  { background: #2563eb; }
.pay-UNPAID  { background: #dc2626; }
.pay-LAPSED  { background: #d97706; }
.pay-NEVER   { background: #64748b; }
.sub-hint { font-size: 12px; color: #606266; line-height: 1.4; margin-top: 2px; }
.warn-hint { color: #b45309; font-weight: 600; }
.warn { color: #d97706; font-weight: 600; }
.addr-line { line-height: 1.3; }
.area-chip {
  display: inline-block; margin-top: 2px; padding: 0 6px; border-radius: 4px;
  font-size: 11px; font-weight: 600; color: #475569;
  background: rgba(100, 116, 139, .12);
}
.area-chip.warn { color: #b45309; background: rgba(217, 119, 6, .14); }
.id-mask { cursor: pointer; font-family: ui-monospace, Menlo, monospace; letter-spacing: 0.3px; }
.id-mask:hover { color: var(--primary); }
</style>