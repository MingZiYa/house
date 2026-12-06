<template>
  <div class="page">
    <el-card shadow="never" class="search-card">
      <div class="search-row">
        <el-input v-model="searchKw" placeholder="输入 户号 / 姓名 / 身份证 / 手机号" clearable
                  style="width:320px" @keyup.enter="doSearch">
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
        <el-button type="primary" @click="doSearch" :loading="loading">查一户通</el-button>
        <el-button plain :icon="Link" @click="openRelQuery">查询关系</el-button>
        <span v-if="members.length" class="summary-tip">
          户号 {{ resolvedNo }} · {{ members.length }} 人 · {{ year }}年度
        </span>
      </div>
      <div class="search-hint">输入任意居民姓名或身份证即可定位到户，再展示全家所有成员待遇状态；同名多人时会弹出候选选择</div>
    </el-card>

    <el-card v-if="members.length" shadow="never" class="table-card">
      <el-table :data="members" border stripe size="small"
                :header-cell-style="{ background: 'var(--primary)', color: '#fff', fontWeight: 600 }"
                class="center-table" table-layout="fixed">
        <el-table-column prop="name" label="姓名" width="90" />
        <el-table-column prop="relation" label="关系" width="70" />
        <el-table-column prop="gender" label="性别" width="55" align="center" />
        <el-table-column prop="age" label="年龄" width="55" align="center" />
        <el-table-column prop="status" label="状态" width="70">
          <template #default="{ row }">
            <el-tag v-if="isDead(row.status)" type="danger" size="small">{{ row.status }}</el-tag>
            <el-tag v-else-if="row.status && row.status !== '正常'" type="warning" size="small">{{ row.status }}</el-tag>
            <el-tag v-else type="success" size="small" effect="plain">{{ row.status || '正常' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="idCard" label="身份证号" width="180" show-overflow-tooltip />
        <el-table-column prop="phone" label="手机" width="120" />
        <el-table-column label="医保" width="100">
          <template #default="{ row }">
            <el-tag v-if="row.medicalStatus === '正常参保'" size="small" type="success">{{ row.medicalType || '正常' }}</el-tag>
            <el-tag v-else-if="row.medicalStatus" size="small" type="warning">{{ row.medicalStatus }}</el-tag>
            <span v-else class="na">—</span>
          </template>
        </el-table-column>
        <el-table-column label="养老" width="100">
          <template #default="{ row }">
            <el-tag v-if="isPensionActive(row.pensionStatus)" size="small" type="success">{{ row.pensionStatus }}</el-tag>
            <el-tag v-else-if="row.pensionStatus" size="small" type="info">{{ row.pensionStatus }}</el-tag>
            <span v-else class="na">—</span>
          </template>
        </el-table-column>
        <el-table-column label="低保" width="80">
          <template #default="{ row }">
            <el-tag v-if="row.dibaoStatus && isActive(row.dibaoStatus)" size="small" type="success">正常</el-tag>
            <el-tag v-else-if="row.dibaoStatus" size="small" type="info">{{ row.dibaoStatus }}</el-tag>
            <span v-else class="na">—</span>
          </template>
        </el-table-column>
        <el-table-column label="特困" width="80">
          <template #default="{ row }">
            <el-tag v-if="row.tekunStatus && isActive(row.tekunStatus)" size="small" type="success">正常</el-tag>
            <el-tag v-else-if="row.tekunStatus" size="small" type="info">{{ row.tekunStatus }}</el-tag>
            <span v-else class="na">—</span>
          </template>
        </el-table-column>
        <el-table-column label="高龄" width="80">
          <template #default="{ row }">
            <el-tag v-if="row.gaolingStatus && isActive(row.gaolingStatus)" size="small" type="success">正常</el-tag>
            <el-tag v-else-if="row.gaolingStatus" size="small" type="info">{{ row.gaolingStatus }}</el-tag>
            <span v-else class="na">—</span>
          </template>
        </el-table-column>
        <el-table-column label="补贴" width="110">
          <template #default="{ row }">
            <span v-if="!row.livingStatus && !row.nursingStatus" class="na">—</span>
            <div v-else class="dual-tags">
              <el-tag v-if="row.livingStatus === '正常'" size="small" type="success">生活</el-tag>
              <el-tag v-if="row.nursingStatus === '正常'" size="small" type="success">护理</el-tag>
              <el-tag v-if="row.livingStatus && row.livingStatus !== '正常'" size="small" type="info">生活停</el-tag>
              <el-tag v-if="row.nursingStatus && row.nursingStatus !== '正常'" size="small" type="info">护理停</el-tag>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="残疾" width="80">
          <template #default="{ row }">
            <el-tag v-if="row.certifyStatus && isActive(row.certifyStatus)" size="small" type="success">{{ row.certifyStatus }}</el-tag>
            <el-tag v-else-if="row.certifyStatus" size="small" type="info">{{ row.certifyStatus }}</el-tag>
            <span v-else class="na">—</span>
          </template>
        </el-table-column>
        <el-table-column label="就业" width="85">
          <template #default="{ row }">
            <el-tag v-if="row.employmentStatus === '已就业'" size="small" type="success">已就业</el-tag>
            <el-tag v-else-if="row.employmentStatus" size="small" type="info">{{ row.employmentStatus }}</el-tag>
            <span v-else class="na">—</span>
          </template>
        </el-table-column>
        <el-table-column label="学生" width="70">
          <template #default="{ row }">
            <el-tag v-if="row.studyStatus === '在读'" size="small" type="success">在读</el-tag>
            <el-tag v-else-if="row.studyStatus" size="small" type="info">{{ row.studyStatus }}</el-tag>
            <span v-else class="na">—</span>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <!-- 家庭关系（跨户）：整户成员的亲属关联汇总，分户/迁出后仍可查 -->
    <el-card v-if="members.length" shadow="never" class="table-card">
      <template #header>
        <div class="rel-head">
          <span>👪 家庭关系（跨户关联）</span>
          <span class="rel-tip">整户口径：本户成员挂出去/挂进来的关系；同一关联人被多人登记同一关系时自动合并</span>
        </div>
      </template>
      <el-table :data="relations" border stripe size="small" class="center-table"
                empty-text="本户暂无跨户关系关联">
        <el-table-column prop="memberName" label="本户成员" width="150" />
        <el-table-column label="关联人是成员的" width="140" align="center">
          <template #default="{ row }">
            <el-tag size="small" type="primary">{{ row.relLabel }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="关联人" width="110" align="center">
          <template #default="{ row }">
            <span :class="{ 'rel-name': canJump(row) }" @click="jumpToHousehold(row)">{{ row.otherName || '（查无档案）' }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="otherIdCard" label="身份证号" width="180" show-overflow-tooltip />
        <el-table-column label="对方户号" width="130" align="center">
          <template #default="{ row }">
            <span v-if="row.sameHousehold" class="rel-same">同户</span>
            <span v-else>{{ row.otherHouseholdNo || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="otherStatus" label="对方状态" width="100" align="center">
          <template #default="{ row }">{{ row.otherStatus || '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="120" align="center">
          <template #default="{ row }">
            <el-button v-if="canJump(row)" link type="primary" @click="jumpToHousehold(row)">查看一户通</el-button>
            <span v-else class="na">—</span>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-empty v-else-if="searched && !candidates.length" description="未找到匹配的居民信息" />

    <!-- 多人同名/同手机号 → 二次选择 -->
    <el-dialog v-model="selectVisible" title="选择居民（匹配到多户）" width="580px">
      <el-table :data="candidates" border stripe size="small" @row-click="pickCandidate"
                style="cursor:pointer">
        <el-table-column prop="householdNo" label="户号" width="130" />
        <el-table-column prop="name" label="姓名" width="90" />
        <el-table-column prop="idCard" label="身份证号" min-width="180" />
        <el-table-column prop="groupName" label="组别" width="90" />
        <el-table-column prop="relation" label="关系" width="70" />
      </el-table>
      <div class="pick-tip">点击任意一行选择该户</div>
    </el-dialog>

    <!-- 关系查询：按姓名/身份证查任意居民的全部亲属关联 -->
    <el-dialog v-model="relQueryVisible" title="查询关系" width="720px">
      <div class="rq-search">
        <el-input v-model="rqKw" placeholder="输入姓名 / 身份证，查这个人的全部关系" clearable
                  @keyup.enter="rqSearch" style="flex: 1">
          <template #prefix>🔍</template>
        </el-input>
        <el-button type="primary" :loading="rqLoading" @click="rqSearch">查询</el-button>
      </div>

      <el-table v-if="rqCandidates.length && !rqSelf.idCard" :data="rqCandidates" border stripe size="small"
                style="margin-top: 10px" highlight-current-row max-height="240"
                @current-change="rqPick" @row-click="rqPick">
        <el-table-column prop="name" label="姓名" width="100" />
        <el-table-column prop="idCard" label="身份证号" width="180" />
        <el-table-column prop="householdNo" label="户号" width="130" />
        <el-table-column prop="relation" label="与户主关系" width="100">
          <template #default="{ row }">{{ row.relation || '—' }}</template>
        </el-table-column>
        <el-table-column label="选择" width="80" align="center">
          <template #default="{ row }">
            <el-button link type="primary" @click.stop="rqPick(row)">查看</el-button>
          </template>
        </el-table-column>
      </el-table>

      <div v-if="rqSelf.idCard" class="rq-picked">
        <span>已选：<b>{{ rqSelf.name }}</b>（{{ rqSelf.householdNo || '无户号' }}）</span>
        <el-button link type="primary" @click="rqReset">重新选择</el-button>
      </div>

      <template v-if="rqSelf.idCard">
        <el-divider content-position="left">{{ rqSelf.name }} 的关系</el-divider>
        <el-table :data="rqRows" border stripe size="small" max-height="260" empty-text="该居民暂无关系关联（到居民页「亲属」添加）">
          <el-table-column label="关联人" width="110" align="center">
            <template #default="{ row }">{{ row.otherName || '（查无档案）' }}</template>
          </el-table-column>
          <el-table-column label="对方是本人的" width="120" align="center">
            <template #default="{ row }"><el-tag size="small" type="primary">{{ row.relLabel }}</el-tag></template>
          </el-table-column>
          <el-table-column prop="otherIdCard" label="身份证号" width="170" show-overflow-tooltip />
          <el-table-column label="对方户号" width="120" align="center">
            <template #default="{ row }">
              <span v-if="row.sameHousehold" class="rel-same">同户</span>
              <span v-else>{{ row.otherHouseholdNo || '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="otherStatus" label="对方状态" width="95" align="center">
            <template #default="{ row }">{{ row.otherStatus || '—' }}</template>
          </el-table-column>
          <el-table-column label="操作" width="110" align="center">
            <template #default="{ row }">
              <el-button v-if="!row.sameHousehold && row.otherHouseholdNo" link type="primary"
                         @click="rqJump(row)">查看一户通</el-button>
              <span v-else class="na">—</span>
            </template>
          </el-table-column>
        </el-table>
      </template>

      <template #footer>
        <el-button @click="relQueryVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getHouseholdOverview, searchHousehold } from '../api/household'
import { listHouseholdRelation, listRelation } from '../api/relation'

const route = useRoute()
const searchKw = ref('')
const resolvedNo = ref('')
const members = ref([])
const year = ref('')
const loading = ref(false)
const searched = ref(false)

const selectVisible = ref(false)
const candidates = ref([])
const relations = ref([])

function isDead(s) { return s && (s.includes('死亡') || s.includes('去世') || s.includes('身故')) }
function isActive(s) { return !s || (!s.includes('停') && !s.includes('注销') && !s.includes('终止')) }
function isPensionActive(s) { return s && (s.includes('待遇') || s.includes('正常缴费')) }

async function doSearch() {
  const kw = searchKw.value.trim()
  if (!kw) return
  loading.value = true
  searched.value = true
  candidates.value = []
  relations.value = []
  try {
    const res = await getHouseholdOverview({ kw })
    if (res && res.success && res.needSelect) {
      candidates.value = res.candidates || []
      selectVisible.value = true
    } else if (res && res.success) {
      members.value = res.data || []
      resolvedNo.value = res.householdNo || ''
      year.value = res.year || ''
      loadRelations(res.householdNo)
    } else {
      members.value = []
    }
  } catch {
    // 未匹配到居民：拦截器已弹「未找到与「xxx」匹配的居民」，这里只收尸，避免 Uncaught (in promise)
    members.value = []
    resolvedNo.value = ''
    year.value = ''
  } finally { loading.value = false }
}

async function pickCandidate(row) {
  selectVisible.value = false
  candidates.value = []
  await loadHousehold(row.householdNo)
}

/** 按户号直接载入一户通（跳转关系对方 / 同名候选都走这里） */
async function loadHousehold(no) {
  loading.value = true
  searched.value = true
  try {
    const res = await getHouseholdOverview({ householdNo: no })
    if (res && res.success) {
      members.value = res.data || []
      resolvedNo.value = res.householdNo || no
      year.value = res.year || ''
      loadRelations(resolvedNo.value)
    } else {
      members.value = []
    }
  } catch {
    members.value = []
    resolvedNo.value = ''
    year.value = ''
    relations.value = []
  } finally { loading.value = false }
}

async function loadRelations(no) {
  const hno = String(no || '').trim()
  if (!hno) { relations.value = []; return }
  try {
    const res = await listHouseholdRelation(hno)
    relations.value = (res && res.data) || []
  } catch { relations.value = [] }
}

/** 跨户的对方才能跳转查看其一户通 */
function canJump(row) {
  return !row.sameHousehold && !!row.otherHouseholdNo && row.otherHouseholdNo !== resolvedNo.value
}

async function jumpToHousehold(row) {
  if (!canJump(row)) return
  searchKw.value = row.otherHouseholdNo
  await loadHousehold(row.otherHouseholdNo)
}

/* ===== 关系查询弹窗：按人查全部关系 ===== */
const relQueryVisible = ref(false)
const rqKw = ref('')
const rqLoading = ref(false)
const rqCandidates = ref([])
const rqSelf = ref({})
const rqRows = ref([])

function openRelQuery() {
  rqKw.value = ''
  rqCandidates.value = []
  rqSelf.value = {}
  rqRows.value = []
  relQueryVisible.value = true
}

async function rqSearch() {
  const k = rqKw.value.trim()
  if (!k) return ElMessage.warning('请输入姓名或身份证')
  rqLoading.value = true
  rqSelf.value = {}
  rqRows.value = []
  try {
    const res = await searchHousehold({ keyword: k, mode: 'exact', page: 1, size: 20 })
    rqCandidates.value = res.data || []
    if (!rqCandidates.value.length) ElMessage.info('没有找到匹配的居民')
    else if (rqCandidates.value.length === 1) await rqPick(rqCandidates.value[0])
  } catch { rqCandidates.value = [] } finally { rqLoading.value = false }
}

async function rqPick(row) {
  if (!row || !row.idCard) return
  rqSelf.value = { name: row.name, idCard: row.idCard, householdNo: row.householdNo }
  try {
    const res = await listRelation(row.idCard)
    rqRows.value = (res && res.data) || []
  } catch { rqRows.value = [] }
}

function rqJump(row) {
  if (row.sameHousehold || !row.otherHouseholdNo) return
  relQueryVisible.value = false
  searchKw.value = row.otherHouseholdNo
  loadHousehold(row.otherHouseholdNo)
}
function rqReset() {
  rqSelf.value = {}
  rqRows.value = []
}

onMounted(() => {
  const q = route.query
  if (q.householdNo) {
    // 户号走直载接口，不要当关键词查（按姓名/身份证的 kw 搜索永远匹配不到户号）
    searchKw.value = String(q.householdNo)
    loadHousehold(String(q.householdNo))
  } else if (q.kw) {
    searchKw.value = String(q.kw)
    doSearch()
  }
})

// ★ keep-alive 按 path 缓存本页：从居民页带 query 跳进来时 onMounted 不会重跑，
//   必须监听 route.query，否则"查看一户通"永远停在上次那户
watch(
  () => route.query,
  (q) => {
    if (!q) return
    if (q.householdNo) {
      searchKw.value = String(q.householdNo)
      loadHousehold(String(q.householdNo))
    } else if (q.kw) {
      searchKw.value = String(q.kw)
      doSearch()
    }
  }
)
</script>

<style scoped>
.page { display: flex; flex-direction: column; gap: 14px; }
.search-row { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.search-hint { margin-top: 8px; font-size: 12px; color: #94a3b8; }
.summary-tip { font-size: 14px; color: var(--text-2, #475569); font-weight: 500; }
.na { color: #cbd5e1; }
.dual-tags { display: flex; gap: 4px; flex-wrap: wrap; }
.center-table :deep(.el-table__cell) { text-align: center; }
.pick-tip { margin-top: 10px; font-size: 12px; color: #94a3b8; text-align: center; }
.rel-head { display: flex; align-items: baseline; gap: 10px; flex-wrap: wrap; font-weight: 600; }
.rel-tip { font-size: 12px; color: #94a3b8; font-weight: 400; }
.rel-name { color: var(--primary, #6366f1); cursor: pointer; }
.rel-name:hover { text-decoration: underline; }
.rel-same { color: #16a34a; font-weight: 600; }
.rq-search { display: flex; gap: 8px; }
.rq-picked {
  display: flex; align-items: center; justify-content: space-between;
  margin-top: 12px; padding: 6px 10px;
  background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 8px;
  font-size: 13px; color: #334155;
}
</style>