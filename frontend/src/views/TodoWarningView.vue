<template>
  <div class="page">
    <el-card shadow="never" class="hdr">
      <div class="hdr-row">
        <div class="hdr-left">
          <span class="hdr-title"><el-icon :size="18" color="#f97316"><Bell /></el-icon>&nbsp;待办预警中心</span>
          <span class="hdr-sub">每日业务动作汇总 · 点击卡片展开明细</span>
        </div>
        <el-button :icon="Refresh" circle @click="load" :loading="loading" />
      </div>
    </el-card>

    <div class="cards">
      <div v-for="c in cards" :key="c.key"
           class="warn-card" :class="[c.tone, { active: active === c.key, zero: c.count === 0 }]"
           @click="toggle(c.key)">
        <div class="wc-count">{{ c.count }}</div>
        <div class="wc-label">{{ c.label }}</div>
        <div class="wc-desc">{{ c.desc }}</div>
      </div>
    </div>

    <el-card v-if="active" shadow="never" class="detail-card">
      <template #header>
        <div class="detail-hdr">
          <span>{{ activeLabel }}<span class="detail-count"> · {{ activeTotal }} 条</span></span>
          <div class="detail-hdr-right">
            <el-input v-model="detailKw" placeholder="搜索姓名/身份证/组别" clearable size="small" style="width: 220px" />
            <el-button link type="primary" @click="active = ''">收起</el-button>
          </div>
        </div>
      </template>

      <div v-if="detailLoading" class="loading-tip">加载中...</div>

      <div v-else-if="active === 'death_pending'" class="death-groups">
        <div v-for="(items, mod) in filteredDeathGroups" :key="mod" class="dg-section" v-if="items && items.length">
          <div class="dg-title">{{ MOD_LABELS[mod] || mod }}（{{ items.length }} 人）</div>
          <el-table :data="items" border stripe size="small" max-height="300">
            <el-table-column prop="name" label="姓名" width="100" />
            <el-table-column prop="idCard" label="身份证" width="200" />
            <el-table-column prop="groupName" label="组别" width="100" />
            <el-table-column prop="deathDate" label="死亡日期" width="120" />
            <el-table-column label="操作" width="100" align="center">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="goModule(mod, row)">去停发</el-button>
              </template>
            </el-table-column>
          </el-table>
        </div>
        <div v-if="!hasDeathData" class="empty-tip">暂无死亡未核销记录</div>
      </div>

      <el-table v-else :data="filteredDetailRows" border stripe size="small" max-height="500">
        <template v-if="active === 'gaoling_underage'">
          <el-table-column prop="name" label="姓名" width="100" />
          <el-table-column prop="idCard" label="身份证" width="200" />
          <el-table-column prop="householdNo" label="户号" width="120" />
          <el-table-column prop="groupName" label="组别" width="100" />
          <el-table-column prop="age" label="年龄" width="70" align="center" />
          <el-table-column prop="treatmentStatus" label="补贴状态" width="110" />
          <el-table-column prop="approvalDate" label="审批日期" width="120" />
          <el-table-column prop="monthlyAmount" label="月金额" width="90" />
          <el-table-column label="操作" width="100" align="center">
            <template #default="{ row }">
              <el-button link type="primary" size="small" @click="goFix('/gaoling', row)">去处理</el-button>
            </template>
          </el-table-column>
        </template>

        <template v-else-if="active === 'student_employed'">
          <el-table-column prop="name" label="姓名" width="100" />
          <el-table-column prop="idCard" label="身份证" width="200" />
          <el-table-column prop="householdNo" label="户号" width="120" />
          <el-table-column prop="groupName" label="组别" width="100" />
          <el-table-column prop="school" label="学校" min-width="150" />
          <el-table-column prop="studyStatus" label="在读状态" width="90" />
          <el-table-column prop="employmentStatus" label="就业状态" width="90" />
          <el-table-column prop="employer" label="用人单位" min-width="140" />
          <el-table-column label="操作" width="120" align="center">
            <template #default="{ row }">
              <el-button link type="primary" size="small" @click="goFix('/employment', row)">去修改就业</el-button>
            </template>
          </el-table-column>
        </template>

        <template v-else-if="active === 'expired_benefits'">
          <el-table-column prop="name" label="姓名" width="100" />
          <el-table-column prop="idCard" label="身份证" width="200" />
          <el-table-column prop="householdNo" label="户号" width="120" />
          <el-table-column prop="groupName" label="组别" width="100" />
          <el-table-column prop="benefit" label="待遇类型" width="110" />
          <el-table-column prop="treatmentStatus" label="当前状态" width="110" />
          <el-table-column prop="endDate" label="截止日期" width="120" />
          <el-table-column label="操作" width="100" align="center">
            <template #default="{ row }">
              <el-button link type="primary" size="small" @click="goFix(benefitRoute(row.benefit), row)">去停发</el-button>
            </template>
          </el-table-column>
        </template>

        <template v-else-if="active === 'dup_benefit'">
          <el-table-column prop="name" label="姓名" width="100" />
          <el-table-column prop="idCard" label="身份证" width="200" />
          <el-table-column prop="householdNo" label="户号" width="120" />
          <el-table-column prop="groupName" label="组别" width="100" />
          <el-table-column prop="dibaoStatus" label="低保状态" width="90" />
          <el-table-column prop="dibaoEndDate" label="低保截止" width="110" />
          <el-table-column prop="tekunStatus" label="特困状态" width="90" />
          <el-table-column prop="tekunEndDate" label="特困截止" width="110" />
          <el-table-column label="操作" width="160" align="center">
            <template #default="{ row }">
              <el-button link type="primary" size="small" @click="goFix('/dibao', row)">去低保</el-button>
              <el-button link type="primary" size="small" @click="goFix('/tekun', row)">去特困</el-button>
            </template>
          </el-table-column>
        </template>

        <template v-else-if="active === 'gaoling_upcoming'">
          <el-table-column prop="name" label="姓名" width="100" />
          <el-table-column prop="idCard" label="身份证" width="200" />
          <el-table-column prop="householdNo" label="户号" width="120" />
          <el-table-column prop="groupName" label="组别" width="100" />
          <el-table-column prop="currentAge" label="当前年龄" width="90" align="center" />
          <el-table-column prop="willBe80Month" label="满80月份" width="120" />
          <el-table-column label="操作" width="100" align="center">
            <template #default="{ row }">
              <el-button link type="primary" size="small" @click="goFix('/gaoling', row, { action: 'handle80' })">去申报</el-button>
            </template>
          </el-table-column>
        </template>

        <template v-else-if="active === 'disability_expiring'">
          <el-table-column prop="name" label="姓名" width="100" />
          <el-table-column prop="idCard" label="身份证" width="200" />
          <el-table-column prop="householdNo" label="户号" width="120" />
          <el-table-column prop="groupName" label="组别" width="100" />
          <el-table-column prop="disabilityCategory" label="残疾类别" width="100" />
          <el-table-column prop="disabilityLevel" label="残疾等级" width="90" />
          <el-table-column prop="certifyStatus" label="持证状态" width="100" />
          <el-table-column prop="validityEnd" label="到期日期" width="120" />
          <el-table-column label="操作" width="100" align="center">
            <template #default="{ row }">
              <el-button link type="primary" size="small" @click="goFix('/disability', row)">去换证</el-button>
            </template>
          </el-table-column>
        </template>

        <template v-else-if="active === 'benefit_expiring_soon'">
          <el-table-column prop="name" label="姓名" width="100" />
          <el-table-column prop="idCard" label="身份证" width="200" />
          <el-table-column prop="householdNo" label="户号" width="120" />
          <el-table-column prop="groupName" label="组别" width="100" />
          <el-table-column prop="benefit" label="待遇类型" width="110" />
          <el-table-column prop="treatmentStatus" label="当前状态" width="110" />
          <el-table-column prop="endDate" label="到期日期" width="120" />
          <el-table-column label="操作" width="100" align="center">
            <template #default="{ row }">
              <el-button link type="primary" size="small" @click="goFix(benefitRoute(row.benefit), row)">去处理</el-button>
            </template>
          </el-table-column>
        </template>

        <template v-else-if="active === 'dup_household'">
          <el-table-column prop="name" label="姓名" width="100" />
          <el-table-column prop="idCard" label="身份证" width="200" />
          <el-table-column prop="householdNo" label="户号" width="120" />
          <el-table-column prop="groupName" label="组别" width="100" />
          <el-table-column prop="address" label="住址" min-width="180" show-overflow-tooltip />
          <el-table-column prop="status" label="状态" width="80" />
          <el-table-column prop="copyCount" label="重复次数" width="90" align="center" />
          <el-table-column label="操作" width="100" align="center">
            <template #default="{ row }">
              <el-button link type="primary" size="small" @click="goFix('/household', row)">去合并</el-button>
            </template>
          </el-table-column>
        </template>

        <template v-else-if="active === 'newborn_household_incomplete'">
          <el-table-column prop="name" label="姓名" width="100" />
          <el-table-column prop="gender" label="性别" width="60" align="center" />
          <el-table-column prop="birthDate" label="出生日期" width="120" />
          <el-table-column prop="idCard" label="身份证" width="200">
            <template #default="{ row }">
              <span v-if="row.idCard">{{ row.idCard }}</span>
              <span v-else style="color:#f59e0b">未办理</span>
            </template>
          </el-table-column>
          <el-table-column prop="householdNo" label="户号" width="120" />
          <el-table-column prop="groupName" label="组别" width="100" />
          <el-table-column prop="phone" label="联系电话" width="130">
            <template #default="{ row }">
              <span v-if="row.phone">{{ row.phone }}</span>
              <span v-else style="color:#f59e0b">未填写</span>
            </template>
          </el-table-column>
          <el-table-column prop="address" label="住址" min-width="160" show-overflow-tooltip />
          <el-table-column label="操作" width="120" align="center">
            <template #default="{ row }">
              <el-button link type="primary" size="small" @click="goFix('/household', row)">去完善</el-button>
            </template>
          </el-table-column>
        </template>
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onActivated } from 'vue'
import { useRouter } from 'vue-router'
import { Refresh, Bell } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { getTodoSummary, getTodoDetail } from '../api/warning'

const router = useRouter()
const cards = ref([])
const loading = ref(false)
const active = ref('')
const detailLoading = ref(false)
const detailRows = ref([])
const deathGroups = ref({})
const detailKw = ref('')

const MOD_LABELS = { dibao: '低保', tekun: '特困', disability: '残疾人', subsidy: '两项补贴', gaoling: '高龄补贴', pension: '养老' }
const activeLabel = computed(() => cards.value.find(c => c.key === active.value)?.label || '')

function matchKw(row) {
  const kw = detailKw.value.trim()
  if (!kw) return true
  const hay = [row.name, row.idCard, row.groupName].filter(Boolean).join(' ')
  return hay.includes(kw)
}
const filteredDetailRows = computed(() => detailRows.value.filter(matchKw))
const filteredDeathGroups = computed(() => {
  const kw = detailKw.value.trim()
  if (!kw) return deathGroups.value
  const out = {}
  for (const [mod, arr] of Object.entries(deathGroups.value)) {
    if (arr && arr.length) out[mod] = arr.filter(matchKw)
  }
  return out
})
const activeTotal = computed(() => {
  if (active.value === 'death_pending') {
    return Object.values(deathGroups.value).reduce((s, arr) => s + (arr?.length || 0), 0)
  }
  return detailRows.value.length
})
const hasDeathData = computed(() => Object.values(filteredDeathGroups.value).some(arr => arr && arr.length))

const BENEFIT_ROUTES = { '高龄补贴': '/gaoling', '低保': '/dibao', '特困': '/tekun', '生活补贴': '/subsidy', '护理补贴': '/subsidy' }
function benefitRoute(b) {
  if (!b) return '/household'
  // 后端 subsidy 可能把两项补贴用 '/' 拼接（生活补贴/护理补贴），需要逐个 token 尝试匹配
  const tokens = String(b).split('/').map(s => s.trim()).filter(Boolean)
  for (const t of tokens) {
    if (BENEFIT_ROUTES[t]) return BENEFIT_ROUTES[t]
  }
  return '/household'
}

async function load() {
  loading.value = true
  try {
    const res = await getTodoSummary()
    if (res && res.success) cards.value = res.data || []
  } finally { loading.value = false }
}

async function toggle(key) {
  if (active.value === key) { active.value = ''; return }
  active.value = key
  detailKw.value = ''
  detailLoading.value = true
  detailRows.value = []
  deathGroups.value = {}
  try {
    const res = await getTodoDetail(key)
    if (res && res.success) {
      if (res.death) deathGroups.value = res.data || {}
      else detailRows.value = res.data || []
    } else {
      ElMessage.error((res && res.message) || '加载明细失败')
    }
  } catch (e) {
    const msg = (e && e.friendlyMessage) || '加载明细失败，请检查网络'
    ElMessage.error(msg)
  } finally { detailLoading.value = false }
}

function goModule(mod, row) {
  const routes = { dibao: '/dibao', tekun: '/tekun', gaoling: '/gaoling', subsidy: '/subsidy', disability: '/disability', pension: '/pension' }
  const target = routes[mod] || '/'
  router.push({ path: target, query: { kw: String(row.idCard || '') } })
}

function goFix(target, row, extra = {}) {
  if (!target || !row.idCard) return
  router.push({ path: target, query: { kw: String(row.idCard), ...extra } })
}

onMounted(load)
onActivated(load)
</script>

<style scoped>
.page { display: flex; flex-direction: column; gap: 14px; }
.hdr-row { display: flex; align-items: center; justify-content: space-between; }
.hdr-left { display: flex; flex-direction: column; gap: 4px; }
.hdr-title { font-size: 18px; font-weight: 700; color: var(--text-1, #1e293b); }
.hdr-sub { font-size: 13px; color: var(--text-3, #94a3b8); }

.cards { display: grid; grid-template-columns: repeat(auto-fill, minmax(220px, 1fr)); gap: 14px; }
.warn-card {
  padding: 20px 18px; border-radius: 14px; cursor: pointer;
  border: 2px solid transparent; transition: all .2s;
  background: #fff; box-shadow: 0 2px 8px rgba(0,0,0,.04);
}
.warn-card:hover { transform: translateY(-2px); box-shadow: 0 6px 18px rgba(0,0,0,.08); }
.warn-card.active { border-color: var(--primary, #667eea); }
.warn-card.zero { opacity: .55; filter: grayscale(.8); cursor: default; }
.warn-card.zero:hover { transform: none; box-shadow: 0 2px 8px rgba(0,0,0,.04); }
.warn-card.danger .wc-count { color: #dc2626; }
.warn-card.warning .wc-count { color: #f59e0b; }
.wc-count { font-size: 36px; font-weight: 800; line-height: 1.1; }
.wc-label { font-size: 15px; font-weight: 600; color: #334155; margin-top: 6px; }
.wc-desc { font-size: 12px; color: #94a3b8; margin-top: 4px; }

.detail-card { margin-top: 4px; }
.detail-hdr { display: flex; justify-content: space-between; align-items: center; font-weight: 600; gap: 12px; }
.detail-count { font-size: 13px; font-weight: 400; color: #94a3b8; }
.detail-hdr-right { display: flex; align-items: center; gap: 8px; }
.loading-tip, .empty-tip { padding: 30px; text-align: center; color: #94a3b8; }
.death-groups { display: flex; flex-direction: column; gap: 16px; }
.dg-section {}
.dg-title { font-size: 14px; font-weight: 600; color: #475569; margin-bottom: 8px; }
</style>