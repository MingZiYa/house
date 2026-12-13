<template>
  <div class="page">
    <!-- 上半屏：体检项卡片 -->
    <el-card shadow="never" class="filter-card">
      <div class="fbar">
        <div class="fbar-filters">
          <div class="hint">
            <span class="hint-t">数据体检</span>
            <span class="hint-s">点击下方卡片查看该项的异常明细；明细最多返回 200 条，如超出请先在对应模块页按条件收敛。</span>
          </div>
        </div>
        <div class="bar-right">
          <el-button :icon="Refresh" @click="refreshAll" :loading="loadingSummary">重新体检</el-button>
        </div>
      </div>

      <div class="cards" v-loading="loadingSummary">
        <div v-for="item in items" :key="item.key"
             class="chk-card"
             :class="[`tone-${item.tone}`, { active: active === item.key }]"
             @click="selectCheck(item.key)">
          <div class="cc-top">
            <span class="cc-label">{{ item.label }}</span>
            <el-tag v-if="item.count > 0" :type="item.tone === 'danger' ? 'danger' : 'warning'" effect="dark" size="small">
              {{ item.tone === 'danger' ? '严重' : '需核对' }}
            </el-tag>
            <el-tag v-else type="success" effect="plain" size="small">无异常</el-tag>
          </div>
          <div class="cc-count">{{ item.count }}</div>
          <div class="cc-desc">{{ item.desc }}</div>
        </div>
      </div>
    </el-card>

    <!-- 下半屏：当前体检项的明细 -->
    <el-card shadow="never" class="tbl">
      <div class="tbl-head">
        <div class="th-left">
          <span class="th-title">{{ activeLabel }}</span>
          <span class="th-sub" v-if="sampled">仅展示前 {{ rows.length }} 条样本，共 {{ total }} 条</span>
          <span class="th-sub" v-else-if="total > 0">共 {{ total }} 条</span>
          <span class="th-sub ok" v-else>该项暂未发现异常记录 <el-icon style="vertical-align: -2px; color: #16a34a;"><Check /></el-icon></span>
        </div>
      </div>

      <!-- 单表体检列 -->
      <el-table v-if="!isCross" :data="rows" v-loading="loadingDetail" border stripe max-height="calc(100vh - 430px)" empty-text="暂无异常数据">
        <el-table-column type="index" label="#" width="55" align="center" />
        <el-table-column prop="householdNo" label="户号" min-width="130" show-overflow-tooltip>
          <template #default="{ row }">{{ row.householdNo || '—' }}</template>
        </el-table-column>
        <el-table-column prop="name" label="姓名" min-width="90" />
        <el-table-column prop="relation" label="关系" width="90" align="center">
          <template #default="{ row }">{{ row.relation || '—' }}</template>
        </el-table-column>
        <el-table-column prop="gender" label="性别" width="70" align="center">
          <template #default="{ row }">{{ row.gender || '—' }}</template>
        </el-table-column>
        <el-table-column prop="age" label="年龄" width="70" align="center">
          <template #default="{ row }">{{ row.age ?? '—' }}</template>
        </el-table-column>
        <el-table-column prop="group" label="组别" min-width="90">
          <template #default="{ row }">{{ row.group || '—' }}</template>
        </el-table-column>
        <el-table-column prop="idCard" label="身份证" min-width="180">
          <template #default="{ row }">
            <span :class="{ 'bad-cell': isBadIdCard(row.idCard) }">{{ row.idCard || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="phone" label="手机号" min-width="130">
          <template #default="{ row }">
            <span :class="{ 'miss-cell': !row.phone }">{{ row.phone || '未填' }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === '死亡' ? 'info' : (row.status === '正常' ? 'success' : 'warning')" effect="plain" size="small">
              {{ row.status || '—' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="120" align="center" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="goFixHousehold(row)">去修复</el-button>
          </template>
        </el-table-column>
      </el-table>

      <!-- 跨表体检列（死者仍享受待遇） -->
      <el-table v-else :data="rows" v-loading="loadingDetail" border stripe max-height="calc(100vh - 430px)" empty-text="暂无异常数据">
        <el-table-column type="index" label="#" width="55" align="center" />
        <el-table-column prop="name" label="姓名" min-width="90" />
        <el-table-column prop="idCard" label="身份证" min-width="180" />
        <el-table-column prop="householdNo" label="户号" min-width="120">
          <template #default="{ row }">{{ row.householdNo || '—' }}</template>
        </el-table-column>
        <el-table-column prop="groupName" label="组别" min-width="90">
          <template #default="{ row }">{{ row.groupName || '—' }}</template>
        </el-table-column>
        <el-table-column prop="deathDate" label="死亡日期" width="110" align="center">
          <template #default="{ row }">{{ row.deathDate || '—' }}</template>
        </el-table-column>
        <el-table-column prop="treatmentStatus" label="待遇状态" width="130" align="center">
          <template #default="{ row }">
            <el-tag type="danger" effect="light" size="small">{{ row.treatmentStatus || '正常' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="approvalDate" label="审批日期" width="110" align="center">
          <template #default="{ row }">{{ row.approvalDate || '—' }}</template>
        </el-table-column>
        <el-table-column prop="amount" label="月金额" width="100" align="right">
          <template #default="{ row }">{{ row.amount != null ? Number(row.amount).toFixed(2) : '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="120" align="center" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="goFixTreatment(row)">去停发</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onActivated } from 'vue'
import { useRouter } from 'vue-router'
import { Refresh, Check } from '@element-plus/icons-vue'
import { getCheckSummary, getCheckDetail } from '../api/dataCheck'

const router = useRouter()
const items = ref([])
const active = ref('')
const rows = ref([])
const total = ref(0)
const sampled = ref(false)
const isCross = ref(false)
const loadingSummary = ref(false)
const loadingDetail = ref(false)

const activeLabel = computed(() => items.value.find((i) => i.key === active.value)?.label || '')

function isBadIdCard(id) {
  if (!id) return true
  return !/^(\d{15}|\d{17}[\dXx])$/.test(String(id).trim())
}

async function loadSummary() {
  loadingSummary.value = true
  try {
    const res = await getCheckSummary()
    items.value = res.data || []
    if (!active.value) {
      const first = items.value.find((i) => i.count > 0) || items.value[0]
      if (first) await selectCheck(first.key)
    }
  } finally {
    loadingSummary.value = false
  }
}

async function selectCheck(key) {
  active.value = key
  isCross.value = key.startsWith('dead_')
  loadingDetail.value = true
  rows.value = []
  try {
    const res = await getCheckDetail(key)
    rows.value = res.data || []
    total.value = res.total || rows.value.length
    sampled.value = !!res.sampled
  } finally {
    loadingDetail.value = false
  }
}

async function refreshAll() {
  active.value = ''
  await loadSummary()
  if (active.value) await selectCheck(active.value)
}

function goFixHousehold(row) {
  const kw = row.idCard || row.householdNo
  if (!kw) return
  router.push({ path: '/household', query: { kw: String(kw) } })
}

const TREATMENT_ROUTES = {
  dead_dibao: '/dibao',
  dead_tekun: '/tekun',
  dead_gaoling: '/gaoling',
  dead_subsidy: '/subsidy',
  dead_pension: '/pension',
  dead_medical: '/medical',
  dead_disability: '/disability'
}

function goFixTreatment(row) {
  const target = TREATMENT_ROUTES[active.value]
  if (!target || !row.idCard) return
  router.push({ path: target, query: { kw: String(row.idCard) } })
}

onMounted(loadSummary)
onActivated(loadSummary)
</script>

<style scoped>
.page { display: flex; flex-direction: column; gap: 14px; }
.fbar { display: flex; align-items: flex-start; justify-content: space-between; gap: 10px 16px; flex-wrap: wrap; margin-bottom: 12px; }
.fbar-filters { flex: 1 1 auto; min-width: 0; }
.bar-right { display: flex; gap: 10px; flex: 0 0 auto; }
.hint { display: flex; flex-direction: column; gap: 4px; }
.hint-t { font-size: 15px; font-weight: 650; color: var(--text-1); }
.hint-s { font-size: 12px; color: var(--text-3); }

.cards {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(200px, 1fr));
  gap: 12px;
}
.chk-card {
  position: relative;
  padding: 14px 16px 16px;
  border-radius: 12px;
  border: 1.5px solid var(--border-soft, #e2e8f0);
  background: #fff;
  cursor: pointer;
  transition: transform .18s, box-shadow .18s, border-color .18s;
  overflow: hidden;
}
.chk-card::before {
  content: ''; position: absolute; left: 0; top: 0; bottom: 0; width: 4px;
  background: #cbd5e1;
}
.chk-card.tone-danger::before { background: linear-gradient(180deg, #ef4444, #dc2626); }
.chk-card.tone-warning::before { background: linear-gradient(180deg, #f59e0b, #d97706); }
.chk-card:hover { transform: translateY(-2px); box-shadow: 0 10px 20px -12px rgba(15, 23, 42, .35); }
.chk-card.active {
  border-color: var(--primary, #b91c1c);
  box-shadow: 0 0 0 3px rgba(var(--primary-rgb, 185, 28, 28), .18), 0 10px 22px -12px rgba(15, 23, 42, .35);
}
.cc-top { display: flex; align-items: center; justify-content: space-between; gap: 8px; min-height: 22px; }
.cc-label { font-size: 13px; font-weight: 600; color: var(--text-1); }
.cc-count {
  margin-top: 8px;
  font-size: 28px; font-weight: 720; line-height: 1.1;
  color: var(--text-1);
  font-variant-numeric: tabular-nums;
}
.chk-card.tone-danger .cc-count { color: #b91c1c; }
.chk-card.tone-warning .cc-count { color: #b45309; }
.cc-desc { margin-top: 4px; font-size: 12px; color: var(--text-3); line-height: 1.5; }

.tbl-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 10px; }
.th-left { display: flex; align-items: baseline; gap: 10px; flex-wrap: wrap; }
.th-title { font-size: 15px; font-weight: 650; color: var(--text-1); }
.th-sub { font-size: 12px; color: var(--text-3); }
.th-sub.ok { color: #16a34a; }

.bad-cell { color: #b91c1c; font-weight: 600; }
.miss-cell { color: #b45309; }
</style>