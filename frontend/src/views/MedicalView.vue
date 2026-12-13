<template>
  <div>
    <el-alert class="mb" type="info" :closable="false" show-icon
      title="参保联动规则"
      description="保存/删除医保记录后，后端会自动重算居民的「参保类型」：命中当年且状态为「正常参保」→ 取该医保类型；否则置为「未参保」。" />

    <el-card class="filter-card mb">
      <div class="fbar">
        <el-form :inline="true" class="fbar-filters" @submit.prevent>
          <el-form-item><el-input v-model="query.keyword" placeholder="姓名/身份证" clearable @input="scheduleSearch" @clear="scheduleSearch" @keyup.enter="reload" /></el-form-item>
          <el-form-item>
            <el-select v-model="query.year" placeholder="参保年度" clearable style="width:130px" @change="scheduleSearch">
              <el-option v-for="y in YEARS" :key="y" :label="y" :value="y" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-select v-model="query.type" placeholder="医保类型" clearable style="width:130px" @change="scheduleSearch">
              <el-option v-for="o in TYPES" :key="o" :label="o" :value="o" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-select v-model="query.status" placeholder="参保状态" clearable style="width:140px" @change="scheduleSearch">
              <el-option v-for="o in STATUSES" :key="o" :label="o" :value="o" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-select v-model="query.group" placeholder="全部组别" clearable style="width:120px" @change="scheduleSearch">
              <el-option v-for="g in groups" :key="g" :label="g" :value="g" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-switch v-model="query.latestOnly" active-text="只看最新年度" @change="scheduleSearch" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" @click="reload">搜索</el-button>
            <el-button @click="reset">重置</el-button>
          </el-form-item>
        </el-form>
        <div class="fbar-actions">
          <el-button type="success" :icon="Plus" v-perm="'biz:add'" @click="openInsert">新增医保</el-button>
          <el-button :icon="Download" v-perm="'sys:export'" @click="onExport">导出</el-button>
          <el-button :icon="Document" @click="onTemplate">模板</el-button>
          <el-upload v-perm="'sys:import'" :show-file-list="false" :http-request="doImport" accept=".xlsx,.xls"><el-button :icon="Upload">导入</el-button></el-upload>
          <el-button type="warning" plain :icon="User" :loading="syncRes.loading" v-perm="'sys:recalc'" @click="askSyncWorker">同步职工医保</el-button>
          <el-button type="warning" plain :icon="MagicStick" :loading="retireLoading" v-perm="'sys:recalc'" @click="askSyncRetire">同步职工退休医保</el-button>
          <el-button :icon="Refresh" v-perm="'sys:recalc'" @click="doRecompute">参保类型对账</el-button>
        </div>
      </div>
    </el-card>

    <StatBar :items="statItems" />

    <el-card class="annual mb" shadow="never">
      <div class="annual-head">
        <span>📊 年度参保概览</span>
        <el-select v-model="annual.year" size="small" style="width:130px" @change="loadAnnual">
          <el-option v-for="y in YEARS" :key="y" :label="y + ' 年度'" :value="y" />
        </el-select>
      </div>
      <div class="annual-grid">
        <div><i>在册人口</i><b>{{ annual.population }}</b></div>
        <div><i>参保人</i><b>{{ annual.personCount }}</b></div>
        <div><i>正常参保</i><b class="ok">{{ annual.activeCount }}</b></div>
        <div><i>暂停参保</i><b>{{ annual.pausedCount }}</b></div>
        <div><i>已注销</i><b>{{ annual.cancelledCount }}</b></div>
        <div><i>职工 / 居民</i><b>{{ annual.workerCount }} / {{ annual.residentCount }}</b></div>
        <div><i>缴费合计</i><b>{{ annual.paymentTotal }}</b></div>
        <div><i>补贴合计</i><b>{{ annual.subsidyTotal }}</b></div>
        <div><i>参保率</i><b class="ok">{{ annual.coverageRate }}%</b></div>
      </div>
    </el-card>

    <el-card class="annual mb" shadow="never">
      <div class="annual-head trend-head" @click="toggleTrend">
        <span><i class="trend-arrow" :class="{ open: trend.open }">▶</i> {{ trendTitle }}</span>
        <span class="trend-hint" v-if="!trend.open">
          {{ trend.loaded ? '已加载 · 点击展开' : '点击展开查看缴费曲线' }}
        </span>
      </div>

      <div v-show="trend.open">
        <div class="trend-tools">
          <el-radio-group v-model="trend.metric" size="small" @change="loadTrend">
            <el-radio-button value="count">参保个数</el-radio-button>
            <el-radio-button value="byType">按险种</el-radio-button>
            <el-radio-button value="amount">金额</el-radio-button>
          </el-radio-group>

          <el-select v-model="trend.grain" size="small" style="width:190px" @change="onGrainChange">
            <el-option label="年度缴费人数趋势" value="year" />
            <el-option label="每月缴费人数（今年 vs 去年）" value="month" />
          </el-select>

          <el-select v-if="trend.grain === 'year'" v-model="trend.dim" size="small" style="width:130px" @change="loadTrend">
            <el-option label="按参保年度" value="year" />
            <el-option label="按缴费年份" value="payDate" />
          </el-select>

          <el-select v-if="trend.grain === 'year'" v-model="trend.span" size="small" style="width:110px" @change="loadTrend">
            <el-option :value="6" label="近 6 年" /><el-option :value="10" label="近 10 年" /><el-option :value="20" label="近 20 年" />
          </el-select>

          <el-select v-if="trend.grain !== 'year'" v-model="trend.year" size="small" style="width:120px" @change="loadTrend">

          </el-select>

          <el-select v-model="trend.type" size="small" style="width:130px" @change="loadTrend">
            <el-option label="全部类型" value="" />
            <el-option v-for="o in TYPES" :key="o" :label="o" :value="o" />
          </el-select>

          <el-select v-model="trend.group" size="small" style="width:120px" clearable placeholder="全部组别" @change="loadTrend">
            <el-option v-for="g in groups" :key="g" :label="g" :value="g" />
          </el-select>
        </div>

        <TrendChart v-if="trend.grain === 'year'" v-loading="trend.loading"
                    :points="trend.points" :series="trendSeries" :unit="trendUnit"
                    :empty-text="trend.noDateCount ? '该口径下没有可绘制的年度数据。' : '数据不足，至少需要两个年度的台账记录。'" />

        <div v-else class="trend-compare" v-loading="trend.loading">
          <div class="trend-cell">
            <div class="trend-sub">
              <span>{{ trend.year }} 年度 · 每月缴费人数</span>
              <em>点击某月下钻每日</em>
            </div>
            <TrendChart :points="trend.points" :series="trendSeries" :unit="trendUnit" selectable
                        :selected-index="drill.year === trend.year ? drill.index : null"
                        :empty-text="'今年该口径下暂无缴费记录。'"
                        @select="(i) => onPickMonth(trend.year, i)" />
          </div>

          <div class="trend-cell">
            <div class="trend-sub">
              <span>{{ prevYear }} 年度 · 每月缴费人数（同期对照）</span>
            </div>
            <TrendChart :points="trend.prevPoints" :series="trendSeries" :unit="trendUnit" selectable
                        :selected-index="drill.year === prevYear ? drill.index : null"
                        :empty-text="'上一年度暂无缴费记录，无法对照。'"
                        @select="(i) => onPickMonth(prevYear, i)" />
          </div>

          <div v-if="drill.days.length" class="trend-cell trend-drill">
            <div class="trend-sub">
              <span>↳ {{ drill.year }} 年度 {{ drill.label }} · 每日缴费人数</span>
              <el-button link type="primary" size="small" @click="clearDrill">收起</el-button>
            </div>
            <TrendChart :points="drill.days" :series="trendSeries" :unit="trendUnit"
                        :empty-text="'这个月只有 1 天有缴费，不构成曲线。'" />
          </div>
          <div v-else-if="drill.label" class="drill-empty">{{ drill.year }} 年度 {{ drill.label }} 没有缴费记录。</div>
        </div>

        <div class="trend-foot">
          <span>{{ trendFootMain }}</span>
          <span v-if="trend.filled">补零 {{ trend.filled }} 个空档</span>
          <span v-if="trend.noDateCount">另有 {{ trend.noDateCount }} 条无参保日期，未计入曲线</span>
          <span v-if="trend.peak">峰值：{{ trend.peak }}</span>
        </div>
      </div>
    </el-card>

    <el-card>
      <el-skeleton v-if="loading && !rows.length" :rows="6" animated class="tbl-skeleton" />
      <el-table v-else ref="tableRef" :data="rows" border stripe v-loading="loading" max-height="calc(100vh - 220px)"
        @sort-change="onSortChange" @expand-change="onExpand">

        <el-table-column type="expand">
          <template #default="{ row }">
            <div class="hist">
              <el-skeleton v-if="history[row.idCard]?.loading" :rows="2" animated />
              <template v-else>
                <div class="hist-title">{{ row.householdName }} 的其他参保年度（共 {{ otherYear(row).length }} 个，列表已展示最新 {{ row.insuranceYear }}）</div>
                <el-table v-if="otherYear(row).length" :data="otherYear(row)" border size="small">
                  <el-table-column prop="insuranceYear" label="参保年度" width="90" />
                  <el-table-column prop="insuranceType" label="参保类型" width="110">
                    <template #default="s">{{ s.row.insuranceType || '—' }}</template>
                  </el-table-column>
                  <el-table-column prop="insuranceStatus" label="参保状态" width="110">
                    <template #default="s">
                      <el-tag size="small" :type="s.row.insuranceStatus === '正常参保' ? 'success' : s.row.insuranceStatus === '已注销' ? 'info' : 'warning'">{{ s.row.insuranceStatus }}</el-tag>
                    </template>
                  </el-table-column>
                  <el-table-column prop="insuranceAddress" label="参保地" min-width="140" show-overflow-tooltip>
                    <template #default="s">{{ s.row.insuranceAddress || '—' }}</template>
                  </el-table-column>
                  <el-table-column prop="insuranceCompany" label="参保单位" min-width="140" show-overflow-tooltip>
                    <template #default="s">{{ s.row.insuranceCompany || '—' }}</template>
                  </el-table-column>
                  <el-table-column prop="paymentAmount" label="缴费金额" width="100">
                    <template #default="s">{{ s.row.paymentAmount ?? '—' }}</template>
                  </el-table-column>
                </el-table>
                <div v-if="!otherYear(row).length" class="hist-empty">没有更早的参保年度记录。</div>

              </template>
            </div>
          </template>
        </el-table-column>
        <el-table-column type="index" label="序号" width="70" fixed="left" :index="(i) => (query.page - 1) * query.size + i + 1" />
        <el-table-column prop="headName" label="户主" width="90" fixed="left" show-overflow-tooltip>
          <template #default="{ row }">{{ row.headName || '-' }}</template>
        </el-table-column>
        <el-table-column prop="householdName" label="姓名" width="90" />
        <el-table-column prop="groupName" label="组别" width="90" sortable="custom" />
        <el-table-column prop="insuranceYear" label="参保年度" width="110" sortable="custom">
          <template #default="{ row }">
            {{ row.insuranceYear }}
            <el-tag v-if="isEffective(row)" size="small" type="success" class="ml">生效</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="insuranceType" label="医保类型" width="120" />
        <el-table-column prop="insuranceStatus" label="参保状态" width="120" />
        <el-table-column prop="paymentAmount" label="缴费金额" width="120" sortable="custom" />
        <el-table-column prop="insuranceDate" label="参保日期" width="120" sortable="custom" />
        <el-table-column prop="insuranceCompany" label="参保单位" show-overflow-tooltip />
        <el-table-column prop="insuranceAddress" label="参保地" show-overflow-tooltip />
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="toggleExpand(row)">查看</el-button>
            <el-button link type="primary" v-perm="'biz:edit'" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" v-perm="'biz:del'" @click="del(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination class="pager" layout="total, sizes, prev, pager, next, jumper"
        :total="total" v-model:current-page="query.page" v-model:page-size="query.size"
        :page-sizes="[10,20,50,100]" @current-change="reload" @size-change="reload" />
    </el-card>

    <el-dialog v-model="formVisible" :title="form.id ? '编辑医保记录' : '新增医保记录'" width="640px">
      <el-alert v-if="!form.id && fromHousehold" type="success" :closable="false" show-icon class="mb"
                :title="`为 ${addName || '该居民'}（${form.idCard}）登记参保，年度默认 ${CURRENT_YEAR}；如需为他人登记，取消后在本页点「新增」`" />
      <el-alert v-if="!form.id && empSync.hint" :type="empSync.synced ? 'success' : 'info'"
                :closable="false" show-icon class="mb" :title="empSync.hint" :description="empSync.detail" />

      <el-form :model="form" label-width="110px">
        <el-row :gutter="8">
          <el-col :span="12"><el-form-item label="身份证号" required>
            <IdCardInput v-model="form.idCard" :disabled="!!form.id || fromHousehold" style="max-width: 280px"
                         :guard="!form.id" guard-label="医保参保" @dead="formVisible = false" />
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="参保年度">
            <el-select v-model="form.insuranceYear" filterable allow-create>
              <el-option v-for="y in YEARS" :key="y" :label="y" :value="y" />
            </el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="医保类型">
            <el-select v-model="form.insuranceType" clearable><el-option v-for="o in TYPES" :key="o" :label="o" :value="o" /></el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="参保状态">
            <el-select v-model="form.insuranceStatus"><el-option v-for="o in STATUSES" :key="o" :label="o" :value="o" /></el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="参保日期">
            <el-date-picker v-model="form.insuranceDate" type="date" value-format="YYYY-MM-DD" style="width:100%" />
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="缴费金额"><el-input-number v-model="form.paymentAmount" :min="0" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="已缴费年限"><el-input-number v-model="form.paymentYears" :min="0" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="政府补贴金额"><el-input-number v-model="form.subsidyAmount" :min="0" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="年度报销限额"><el-input-number v-model="form.annualLimit" :min="0" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="参保单位"><el-input v-model="form.insuranceCompany" /></el-form-item></el-col>
          <el-col :span="24"><el-form-item label="参保地"><RegionCascader v-model="form.insuranceAddress" /></el-form-item></el-col>
          <el-col :span="24"><el-form-item label="备注"><el-input v-model="form.remark" type="textarea" /></el-form-item></el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="syncRes.visible" title="职工医保同步结果" width="760px">
      <div class="hist-title">年度 {{ syncRes.year }} ｜ {{ syncRes.message }}</div>
      <el-table :data="syncRes.rows" border size="small" max-height="340">
        <el-table-column prop="name" label="姓名" width="90" />
        <el-table-column prop="idCard" label="身份证号" width="180" />
        <el-table-column prop="action" label="处理" width="90">
          <template #default="{ row }">
            <el-tag size="small"
                    :type="row.action === '冲突' || row.action === '未处理' || row.action === '跳过' || row.action === '死亡' ? 'danger'
                           : row.action === '暂停' || row.action === '转换' ? 'warning'
                           : row.action === '无变化' ? 'info' : 'success'">{{ row.action }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="reason" label="说明" min-width="240" show-overflow-tooltip />
      </el-table>
      <div class="hist-empty">「冲突 / 未处理 / 跳过」三类本次未改动数据，需人工确认；新增记录的缴费金额为空，请按实际到账补录。</div>
      <template #footer>
        <el-button type="primary" @click="syncRes.visible = false">知道了</el-button>
      </template>
    </el-dialog>
    <ImportResultDialog v-model:visible="importDialog" :result="importResult" @reload="reload" />
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import * as api from '../api/medical'
import { getOptions } from '../api/household'
import { getBusinessYear } from '../api/system'
import { searchEmployment } from '../api/employment'
import { download } from '../api/http'
import { useDebounceFn } from '../composables/useDebounce'
import { useUndoDelete } from '../composables/useUndoDelete'
import StatBar from '../components/StatBar.vue'
import RegionCascader from '../components/RegionCascader.vue'
import IdCardInput from '../components/IdCardInput.vue'
import TrendChart from '../components/TrendChart.vue'
import ImportResultDialog from '../components/ImportResultDialog.vue'

// 业务年度改由后端 /api/options 动态下发（house.current-year 或系统年），不再写死
const CURRENT_YEAR = ref('')
const TYPES = ['职工医保', '居民医保']
const STATUSES = ['正常参保', '暂停参保', '已注销']
const YEARS = ref([])

const loading = ref(false)
const importDialog = ref(false), importResult = ref(null)
const rows = ref([])
const total = ref(0)
const summary = ref({})
const groups = ref([])
const query = reactive({ keyword: '', year: '', type: '', status: '', group: '', latestOnly: true, page: 1, size: 20, sortField: '', sortOrder: '' })
const route = useRoute()
const router = useRouter()

const scheduleSearch = useDebounceFn(() => { query.page = 1; reload() }, 350)

const statItems = computed(() => [
  { label: query.latestOnly ? '参保人（最新年度）' : '医保记录', value: summary.value.count, icon: 'Folder', unit: query.latestOnly ? '人' : '条' },
  { label: '正常参保', value: summary.value.activeCount, icon: 'Select', unit: '条' },
  { label: '缴费合计', value: summary.value.paymentTotal, icon: 'Wallet', unit: '元' },
  { label: '政府补贴合计', value: summary.value.subsidyTotal, icon: 'FirstAidKit', unit: '元' }
])

/* ========== 参保/缴费曲线：默认收起，展开时才首次请求 ========== */
const trend = reactive({
  open: false, loaded: false, loading: false,
  grain: 'month', by: 'fee', dim: 'year', year: '', type: '', group: '', span: 6, metric: 'count',
  points: [], prevPoints: [], startYear: '', endYear: '', filled: 0, noDateCount: 0, peak: ''
})

const trendTitle = computed(() => {
  const scope = trend.group ? trend.group : '全部区域'
  const kind = trend.type || '全部类型'
  const g = trend.grain === 'year' ? '年度缴费人数趋势' : '每月缴费人数 · 今年 vs 去年'

  return `📈 ${scope} · ${kind}${g}`
})

const trendFootMain = computed(() => {
  if (trend.grain === 'year') {
    return trend.dim === 'payDate'
      ? '口径：按「参保日期」所在年份归集（该字段为空即不计入）'
      : '口径：按「参保年度」归集'
  }
  return trend.by === 'fee'
    ? `口径：${trend.year} 与 ${prevYear.value} 两个年度的费，各按实际缴费月份分布；年底集中缴次年年费属正常`
    : `口径：${trend.year} 与 ${prevYear.value} 两个自然年内实际发生的缴费，按参保日期所在月份归集`
})

// 参保个数（主线）/ 正常参保 —— 默认档，直接对应「每月、每日参保个数」
const trendSeries = computed(() => {
  if (trend.metric === 'amount') {
    return [{ key: 'paymentTotal', label: '缴费合计', color: '#f59e0b' },
            { key: 'subsidyTotal', label: '政府补贴', color: '#8b5cf6' }]
  }
  if (trend.metric === 'byType') {
    return [{ key: 'residentCount', label: '居民医保', color: '#10b981' },
            { key: 'workerCount',   label: '职工医保', color: '#f97316' }]
  }
  return [{ key: 'personCount', label: '参保个数',   color: '#0f766e' },
          { key: 'activeCount', label: '正常参保',   color: '#0ea5e9' }]
})
const trendUnit = computed(() => trend.metric === 'amount' ? '元' : '人')

function toggleTrend() {
  trend.open = !trend.open
  if (trend.open && !trend.loaded) loadTrend()
}
function onGrainChange() {
  if (trend.grain !== 'year' && !trend.year) pickTrendYear()
  loadTrend()
}

// 自然年：仅在「按缴费日期所在年」口径下作为默认年度，运行时计算，不写死年度
const NATURAL_YEAR = String(new Date().getFullYear())

function pickTrendYear() {
  if (trend.grain === 'year') return
  trend.year = trend.by === 'date' ? NATURAL_YEAR : (CURRENT_YEAR.value || NATURAL_YEAR)
}
function onAxisChange() { pickTrendYear(); loadTrend() }

// 上一年度：从可能是 "2027年度" 的字符串里抽 4 位再减一
const prevYear = computed(() => {
  const m = String(trend.year).match(/\d{4}/)
  return m ? String(Number(m[0]) - 1) : ''
})

const norm = (list) => (list || []).map((p) => ({ ...p, label: p.label || p.year }))

async function loadTrend() {
  if (trend.grain !== 'year' && !trend.year) pickTrendYear()
  trend.loading = true
  const base = { type: trend.type, group: trend.group }
  try {
    if (trend.grain === 'year') {
      const res = await api.getMedicalTrend({ ...base, dim: trend.dim, span: trend.span })
      const d = (res && res.data) || {}
      trend.points = norm(d.points)
      trend.prevPoints = []
      trend.startYear = d.startYear || ''
      trend.endYear = d.endYear || ''
      trend.filled = d.filledYears != null ? d.filledYears : 0
      trend.noDateCount = 0
      trend.peak = ''
    } else {
      const prev = prevYear.value
      const [cur, prv] = await Promise.all([
        api.getMedicalTrendSeries({ ...base, grain: 'month', year: trend.year, by: trend.by }),
        prev ? api.getMedicalTrendSeries({ ...base, grain: 'month', year: prev, by: trend.by }) : Promise.resolve(null)
      ])
      const d = (cur && cur.data) || {}
      const pd = (prv && prv.data) || {}
      trend.points = norm(d.points)
      trend.prevPoints = norm(pd.points)
      trend.year = d.year || trend.year
      trend.startYear = ''; trend.endYear = ''
      trend.filled = d.filledSlots || 0
      trend.noDateCount = d.noDateCount || 0
      trend.peak = d.peakLabel || ''
    }
    clearDrill()
    trend.loaded = true
  } catch {
    trend.points = []; trend.prevPoints = []
    clearDrill()
  } finally { trend.loading = false }
}

/* 点击某月 → 下钻该月每日：数据已在月度点的 days 里，无需再请求 */
const drill = reactive({ year: '', label: '', index: null, days: [] })
function clearDrill() { drill.year = ''; drill.label = ''; drill.index = null; drill.days = [] }
function onPickMonth(year, i) {
  if (drill.year === year && drill.index === i) { clearDrill(); return }   // 再点同一列收起
  const src = year === trend.year ? trend.points : trend.prevPoints
  const p = (src || [])[i]
  if (!p) return
  drill.year = year
  drill.index = i
  drill.label = p.label || p.year
  drill.days = (p.days || []).map((d) => ({ ...d, label: d.date, noRecord: false }))
}

const formVisible = ref(false)
const blank = () => ({ id: null, idCard: '', insuranceYear: CURRENT_YEAR.value, insuranceType: '', insuranceStatus: '正常参保', insuranceDate: '', paymentAmount: null, paymentYears: null, subsidyAmount: null, annualLimit: null, insuranceCompany: '', insuranceAddress: '', remark: '' })
const form = reactive(blank())

// 从居民页「＋ 未参保」跳过来时的上下文：锁定身份证、顶部显示本人姓名
const fromHousehold = ref(false)
const addName = ref('')

function openInsertFor(idCard, name) {
  Object.assign(form, blank())        // blank() 里 insuranceYear = CURRENT_YEAR.value，故须在选项到位后调用
  resetEmpSync()                      // 必须清：否则第二次点同一个人，lastEmpCard 相同就不会再查就业
  form.idCard = idCard                // 这行会触发下面的 watch，所以从居民页跳进来时字段是全自动的
  addName.value = name || ''
  fromHousehold.value = true
  formVisible.value = true
  // 抹掉 add：① 刷新页面不会反复弹窗；② 取消后再点同一个人仍能重新打开（否则 URL 没变、watch 不触发）
  router.replace({ path: '/medical', query: { kw: idCard } })
}

function openInsert() {
  Object.assign(form, blank())
  addName.value = ''; fromHousehold.value = false
  resetEmpSync()
  formVisible.value = true
}

// 当年 + 正常参保 = 会驱动 household.insurance_type 的生效记录
const isEffective = (row) => !!CURRENT_YEAR.value && (row.insuranceYear || '').includes(CURRENT_YEAR.value) && row.insuranceStatus === '正常参保'

// 展开行：加载该身份证的实际参保记录（仅含有记录的年度），按年度倒序
const history = reactive({})
async function loadHistory(idCard) {
  if (!idCard || history[idCard]?.loaded) return
  history[idCard] = { loading: true, loaded: false, list: [] }
  try {
    // 精确按身份证查（走索引）。原来这里走 search + size:500 + 宽匹配再前端 filter，
    // 等于每展开一个人就把多列 OR LIKE 全表扫跑一遍。
    // ★ 本文件用的是 L297 的 `import * as api from '../api/medical'`（命名空间），
    //   所以新增的 export 直接 api.xxx 调用即可，不要再往 import 花名册里加名字。
    const res = await api.listMedicalByIdCard(idCard)
    const list = (res.data || [])
      .sort((a, b) => String(b.insuranceYear).localeCompare(String(a.insuranceYear)))
    history[idCard] = { loading: false, loaded: true, list }
  } catch (e) {
    // ★ 失败绝不能伪装成「无参保记录」：接口 404 / 后端没重启 / 网络错，都会落到这里，
    //   而静默空列表和真的没缴过费在界面上长得一模一样，只能靠人猜。
    //   loaded 保持 false：下次展开会自动重试，不会把这个人的空态永久缓存住。
    history[idCard] = { loading: false, loaded: false, list: [], failed: true }
    console.warn('加载历年参保记录失败', idCard, e)
    ElMessage.warning('历年参保记录加载失败：' + (e?.response?.status === 404
      ? '后端接口 /api/medical/list 不存在（多半是没重新编译就启动）'
      : (e?.message || '网络异常')) + '，请关闭该展开行后重新点开')
  }
}

async function reload() {
  loading.value = true
  try {
    const res = await api.searchMedical({ ...query })
    rows.value = res.data || []
    total.value = res.total || 0
    summary.value = res.summary || {}
  } finally { loading.value = false }
  loadAnnual()
}
function reset() { Object.assign(query, { keyword: '', year: '', type: '', status: '', group: '', latestOnly: true, sortField: '', sortOrder: '', page: 1 }); reload() }
function onSortChange({ prop, order }) {
  query.sortField = order ? prop : ''
  query.sortOrder = order === 'ascending' ? 'asc' : order === 'descending' ? 'desc' : ''
  query.page = 1
  reload()
}
function onExport() { download('/api/medical/export', { keyword: query.keyword, year: query.year, type: query.type, status: query.status, group: query.group }) }
function onTemplate() { download('/api/medical/template') }

/* ========== 新增态下按就业台账带入职工医保 ========== */
// 与 EmploymentView 的 WORK_TYPE_OPTIONS 同源：务工务农/单位职工/灵活就业/经商个体/参军/其他
const KNOWN_WORK_TYPES = ['务工务农', '单位职工', '灵活就业', '经商个体', '参军', '其他']
// 这三类对应「个人职工医保」：单位职工由单位参保，灵活就业与经商个体自行缴纳
const WORKER_WORK_TYPES = ['单位职工', '灵活就业', '经商个体']

const empSync = reactive({ hint: '', detail: '', synced: false })
let lastEmpCard = ''

/** 换人 / 重开弹窗都要复位，否则 lastEmpCard 会把同一个身份证永久拉黑 */
function resetEmpSync() {
  empSync.hint = ''; empSync.detail = ''; empSync.synced = false
  lastEmpCard = ''
}

async function syncFromEmployment(idCard) {
  const card = String(idCard || '').trim()
  // 只服务新增态：编辑已有记录时绝不能自动改字段；15 位老身份证不查
  if (form.id || card.length !== 18 || card === lastEmpCard) return
  lastEmpCard = card
  empSync.hint = ''; empSync.detail = ''; empSync.synced = false

  // 顺序必须串行：先带上年度（去年的事实），再查就业台账（今年的事实）。
  // 两个请求并发时谁先返回决定字段最终值，同样的操作会出不同结果，不可复现。
  const last = await fillFromLastYear(card)
  if (last) {
    empSync.detail = `取自 ${last.year} 年度参保记录：${last.filled.join('、')}`
    empSync.synced = true
  }
  /** 就业没带成时，历史带入的结果也要在提示里说清楚，否则经办人不知道字段是谁填的 */
  const hint = (msg) => {
    empSync.hint = (last ? `已带入 ${last.year} 年度参保信息（${last.filled.join('、')}）；` : '') + msg
  }

  try {
    const res = await searchEmployment({ keyword: card, page: 1, size: 1 })
    // keyword 是宽匹配（姓名/证件/电话都可能命中别人），必须再按身份证精确锁定本人
    const emp = ((res && res.data) || []).find((e) => String(e.idCard || '').trim() === card)
    if (!emp) { hint('就业台账里没有这个人的记录，其余信息请手工填写。'); return }

    const detail2 = `就业台账：${emp.employer || '工作单位未填'}｜就业方式 ${emp.workType || '未填'}｜就业地点 ${emp.region || '未填'}`
    empSync.detail = last ? `${empSync.detail}；${detail2}` : detail2

    if (String(emp.employmentStatus || '').trim() !== '已就业') {
      hint(`就业状态是「${emp.employmentStatus || '未填写'}」，未再带入。`)
      return
    }

    const wt = String(emp.workType || '').trim()
    if (!KNOWN_WORK_TYPES.includes(wt)) {
      hint(wt ? `就业方式「${wt}」不是系统已知选项，请核对就业台账或手工选择医保类型。`
              : '就业台账未填就业方式，请手工选择医保类型。')
      return
    }
    if (!WORKER_WORK_TYPES.includes(wt)) {
      hint(`就业方式是「${wt}」，一般不对应职工医保，未再带入。`)
      return
    }
    // 单位职工由后端 normalize 强制=1；灵活就业/经商个体是人工选的，所以这一条是主要判据
    if (emp.socialSecurity !== 1) {
      hint(`就业方式是「${wt}」但未标注缴纳社保（当前值：${emp.socialSecurity === 0 ? '否' : '未填'}），未再带入。`)
      return
    }

    // 只填空字段；若字段值正是本次从上年度带进来的，则允许用「今年」的就业事实覆盖「去年」的记录。
    // 经办人手工选过的值（不等于 last.*）一律不动。
    const canTake = (val, fromLast) => !val || (fromLast != null && val === fromLast)
    const filled = []
    if (canTake(form.insuranceType, last?.type) && form.insuranceType !== '职工医保') {
      form.insuranceType = '职工医保'; filled.push('医保类型')
    }
    if (emp.employer && canTake(form.insuranceCompany, last?.company) && form.insuranceCompany !== emp.employer) {
      form.insuranceCompany = emp.employer; filled.push('参保单位')
    }
    if (emp.region && canTake(form.insuranceAddress, last?.address) && form.insuranceAddress !== emp.region) {
      form.insuranceAddress = emp.region; filled.push('参保地')
    }

    empSync.synced = filled.length > 0 || !!last
    if (last && filled.length) {
      empSync.hint = `去年（${last.year}）参保 ${last.type || '类型未填'}，今年就业台账显示「${wt}·已缴社保」，`
        + `已按今年情况更新${filled.join('、')}。若要延续原参保地，手工改回即可。`
    } else {
      hint(filled.length ? `并按就业台账带入${filled.join('、')}（${wt}·已缴社保）`
                         : '就业台账与已填字段一致，未覆盖任何值')
      empSync.hint += `。参保年度 ${CURRENT_YEAR.value || '（未取到，请手选）'}、参保状态为正常参保。`
    }
  } catch {
    hint('就业台账查询失败，可手工填写。')
    lastEmpCard = ''                 // 失败放行重试
  }
}

watch(() => form.idCard, (v) => syncFromEmployment(v))

/* ========== 上年度参保信息带入（续保：同地区同险种不用重敲） ========== */
// 上一年度：从可能是 "2027年度" 的配置值里抽 4 位再减一。不复用 prevYear，那个跟着 trend.year 走，语义不同
const lastYear = computed(() => {
  const m = String(CURRENT_YEAR.value).match(/\d{4}/)
  return m ? String(Number(m[0]) - 1) : ''
})
const yearNum = (v) => {
  const m = String(v || '').match(/\d{4}/)
  return m ? Number(m[0]) : 0
}

/**
 * 取该人上年度的参保记录带入险种/参保地/参保单位/缴费金额。
 * 参保状态与参保日期一律不带：状态照抄会把「暂停参保」复制成新一年，
 * 日期照抄会让这笔缴费落到去年的月份、把按月曲线拉偏。
 * 返回来源信息供上层判断「这个值是机器带的还是人手填的」。
 */
async function fillFromLastYear(card) {
  await loadHistory(card)                 // 复用历年面板那份缓存，不多打一次 /search
  const list = history[card]?.list || []
  const cur = yearNum(CURRENT_YEAR.value)
  const past = list.filter((r) => yearNum(r.insuranceYear) > 0 && yearNum(r.insuranceYear) < cur)
  if (!past.length) return null

  const ly = lastYear.value ? Number(lastYear.value) : 0
  const src = past.find((r) => yearNum(r.insuranceYear) === ly)
    || past.slice().sort((a, b) => yearNum(b.insuranceYear) - yearNum(a.insuranceYear))[0]

  const filled = []
  if (!form.insuranceType && src.insuranceType) { form.insuranceType = src.insuranceType; filled.push('医保类型') }
  if (!form.insuranceAddress && src.insuranceAddress) { form.insuranceAddress = src.insuranceAddress; filled.push('参保地') }
  if (!form.insuranceCompany && src.insuranceCompany) { form.insuranceCompany = src.insuranceCompany; filled.push('参保单位') }
  if (form.paymentAmount == null && src.paymentAmount != null) { form.paymentAmount = src.paymentAmount; filled.push('缴费金额') }
  if (!filled.length) return null

  return {
    year: String(yearNum(src.insuranceYear)), filled,
    type: src.insuranceType, address: src.insuranceAddress, company: src.insuranceCompany
  }
}

function openEdit(row) {
  Object.assign(form, blank())
  Object.keys(form).forEach((k) => { if (row[k] !== undefined) form[k] = row[k] })
  form.id = row.id
  resetEmpSync()                     // 编辑态不显示带入说明，避免残留上一条的提示
  formVisible.value = true
}

async function save() {
  const payload = { ...form }
  if (!payload.id) delete payload.id
  try {
    if (payload.id) await api.updateMedical(payload.id, payload)
    else            await api.insertMedical(payload)
    ElMessage.success('保存成功，已联动更新该居民参保类型')
    formVisible.value = false; reload()
  } catch (e) { /* 拦截器已提示 */ }
}

const del = useUndoDelete({
  label: '医保记录',
  message: '删除该年度医保记录？（将联动重算参保类型）',
  doDelete: (row) => api.deleteMedical(row.id),
  restore: (row) => api.insertMedical(row),
  reload
})

async function doImport({ file }) {
  const fd = new FormData(); fd.append('file', file)
  const res = await api.importMedical(fd)
  importResult.value = res; importDialog.value = true; reload()
}
async function doRecompute() {
  const res = await api.recomputeInsuranceTypes()
  ElMessage.success(res.message || '对账完成')
}

/* ========== 批量同步职工医保：只动当年 ========== */
const syncRes = reactive({ visible: false, loading: false, year: '', message: '', rows: [] })

async function askSyncWorker() {
  try {
    await ElMessageBox.confirm(
      '将按就业台账同步当年职工医保：已就业、就业方式为单位职工/灵活就业/经商个体、且已缴纳社保的人，'
      + '写入当年「职工医保 · 正常参保」；上次同步进来、如今不再满足条件的人，当年状态改为「暂停参保」。'
      + '只处理当年，不修改以前年度，也不删除任何记录。',
      '同步职工参保信息？',
      { type: 'warning', confirmButtonText: '开始同步', cancelButtonText: '取消' }
    )
  } catch { return }
  runSyncWorker()
}

async function runSyncWorker() {
  syncRes.loading = true
  try {
    const res = await api.syncWorkerInsurance()
    if (!res || res.success === false) return ElMessage.error((res && res.message) || '同步失败')
    Object.assign(syncRes, {
      year: res.year || '', message: res.message || '', rows: res.details || [], visible: true
    })
    reload()
  } catch { /* 拦截器已提示 */ } finally { syncRes.loading = false }
}

/* ========== 批量同步职工退休医保：数据源=养老台账 has_medical，只动当年，复用 syncRes 结果弹窗 ========== */
const retireLoading = ref(false)

async function askSyncRetire() {
  try {
    await ElMessageBox.confirm(
      '将扫描养老保险台账中所有勾选「职工待遇享受医保」的人员，按当前业务年度写入/恢复「职工医保 · 正常参保」；'
      + '当年已正常参加其他险种或已死亡的人员不自动改，仅登记交人工。只处理当年，不修改以前年度，也不删除任何记录。',
      '同步职工退休医保？',
      { type: 'warning', confirmButtonText: '开始同步', cancelButtonText: '取消' }
    )
  } catch { return }
  runSyncRetire()
}

async function runSyncRetire() {
  retireLoading.value = true
  try {
    const res = await api.syncWorkerRetireInsurance()
    if (!res || res.success === false) return ElMessage.error((res && res.message) || '同步失败')
    Object.assign(syncRes, {
      year: res.year || '', message: res.message || '', rows: res.details || [], visible: true
    })
    reload()
  } catch { /* 拦截器已提示 */ } finally { retireLoading.value = false }
}

// 年度参保概览
const annual = reactive({
  year: '', recordCount: 0, personCount: 0, activeCount: 0, pausedCount: 0, cancelledCount: 0,
  workerCount: 0, residentCount: 0, paymentTotal: 0, subsidyTotal: 0, population: 0, coverageRate: 0
})
async function loadAnnual() {
  try {
    const r = await api.getAnnualSummary(annual.year || CURRENT_YEAR.value)
    if (r && r.data) Object.assign(annual, r.data)
  } catch { /* 忽略概览加载失败 */ }
}

function applyRoute() {
  // keep-alive 缓存下本页即使不在前台，watch 仍在跑：居民页点「就业」会 push /employment?add=1，
  // 若不加这道守卫会被这里误捕，router.replace 回 /medical 弹出医保新增窗。只处理真正停在医保页的路由变化。
  if (route.path !== '/medical') return
  const card = route.query.kw ? String(route.query.kw) : ''
  query.keyword = card
  query.page = 1
  reload()
  if (route.query.add === '1' && card) openInsertFor(card, String(route.query.name || ''))
}

onMounted(async () => {
  // 顺序不能换：blank() 取的是 CURRENT_YEAR.value，先处理路由就会弹出年度为空的窗。
  // 两个请求并行发出、一起等完，所以不会比原来慢。
  try {
    const [o, y] = await Promise.all([getOptions(), getBusinessYear()])
    groups.value = (o && o.groups) || []
    if (y && y.year) CURRENT_YEAR.value = y.year
    if (Array.isArray(y && y.candidates) && y.candidates.length) YEARS.value = y.candidates
  } catch { /* 选项/年度接口失败：年度仍可手输（下拉是 allow-create） */ }
  applyRoute()
})

// 必须同时监听 kw 和 add：居民页连续点两个人时 /medical 这个 path 不变、组件被复用，
// 只有 onMounted 一次是不够的；而 add 从 '1' 变成不存在（replace 清掉）也要能被感知。
watch([() => route.query.kw, () => route.query.add], applyRoute)

const tableRef = ref()
function toggleExpand(row) { tableRef.value && tableRef.value.toggleRowExpansion(row) }
function onExpand(row, expandedRows) {
  if (Array.isArray(expandedRows) && expandedRows.includes(row)) loadHistory(row.idCard)
}
// 其他年度 = 该人全部年度 − 列表正在展示的代表行（最新年度），与学生页 otherEdu 同构
function otherYear(row) {
  const list = history[row.idCard]?.list || []
  return list.filter((x) => x.id !== row.id)
}

</script>

<style scoped>
.mb { margin-bottom: 12px; } .pager { margin-top: 12px; justify-content: flex-end; } .ml { margin-left: 6px; }
.tbl-skeleton { padding: 12px 4px; }
.hist { padding: 8px 16px; }
.hist-title { font-weight: 600; margin-bottom: 8px; }
.hist-empty { color: #94a3b8; margin-top: 8px; }
.annual { border-color: #99f6e4; background: #f0fdfa; }
.annual-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; font-weight: 600; color: #0f766e; }
.annual-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(130px, 1fr)); gap: 10px; margin-top: 10px; }
.annual-grid > div { background: #fff; border: 1px solid #ccfbf1; border-radius: 8px; padding: 8px 10px; display: flex; flex-direction: column; gap: 2px; }
.annual-grid i { font-style: normal; color: #64748b; font-size: 12px; }
.annual-grid b { font-size: 18px; color: #0f172a; }
.annual-grid b.ok { color: #059669; }
.trend-tools { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; margin-top: 4px; }
.trend-foot { display: flex; flex-wrap: wrap; gap: 14px; margin-top: 8px; color: #64748b; font-size: 12px; }
.trend-head { cursor: pointer; user-select: none; }
.trend-arrow { display: inline-block; font-style: normal; font-size: 11px; margin-right: 6px; transition: transform .18s ease; }
.trend-arrow.open { transform: rotate(90deg); }
.trend-hint { font-weight: normal; font-size: 12px; color: #0d9488; opacity: .75; }
.annual :deep(.trend) { position: relative; background: #fff; border: 1px solid #ccfbf1; border-radius: 8px; padding: 8px 10px; margin-top: 10px; }
.annual :deep(.trend-svg circle:hover) { stroke-width: 3; }
.trend-compare { display: flex; flex-wrap: wrap; gap: 14px; margin-top: 10px; position: relative; }
.trend-cell { flex: 1 1 420px; min-width: 0; }
.trend-cell .trend-sub { display: flex; justify-content: space-between; align-items: center; gap: 10px; color: #0f766e; font-size: 12px; font-weight: 600; margin-bottom: 2px; }
.trend-cell .trend-sub em { font-style: normal; color: #94a3b8; font-weight: normal; }
.trend-drill { flex: 1 1 100%; border-top: 1px dashed #99f6e4; padding-top: 8px; }
.drill-empty { flex: 1 1 100%; color: #94a3b8; font-size: 12px; }
</style>