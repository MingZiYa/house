<template>
  <div>
    <KwBanner :kw="activeKw" @clear="clearKw" />

    <el-card v-if="warnList.length" class="warn-card mb">
      <el-alert
        :title="`${warnList.length} 人在读但已到/已超预计毕业年份，请核对是否毕业`"
        type="warning" show-icon :closable="false" />
      <el-table :data="warnList" border size="small" style="margin-top: 10px" max-height="280">
        <el-table-column prop="householdName" label="姓名" width="90" />
        <el-table-column prop="idCard" label="身份证号" width="180" />
        <el-table-column prop="school" label="所在学校" min-width="140" show-overflow-tooltip />
        <el-table-column prop="eduLevel" label="学历层次" width="90" />
        <el-table-column prop="enrollYear" label="入学年份" width="90" />
        <el-table-column label="学制" width="70">
          <template #default="{ row }">{{ Number(row.studyLength) || EDU_LEN[row.eduLevel] || 4 }} 年</template>
        </el-table-column>
        <el-table-column label="预计毕业" width="90">
          <template #default="{ row }">{{ row._expectedYear }}</template>
        </el-table-column>
        <el-table-column label="已超期" width="80">
          <template #default="{ row }"><el-tag type="warning" size="small">{{ row._overdue }} 年</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" width="90">
          <template #default="{ row }">
            <el-button link type="success" @click="markGraduate(row)">标记毕业</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-card class="filter-card mb">
      <div class="fbar">
        <el-form :inline="true" class="fbar-filters" @submit.prevent>
          <el-form-item><el-input v-model="query.keyword" placeholder="姓名/身份证/学校" clearable @input="scheduleSearch" @clear="scheduleSearch" @keyup.enter="reload" /></el-form-item>
          <el-form-item>
            <el-select v-model="query.eduLevel" placeholder="学历层次" clearable style="width:130px" @change="scheduleSearch">
              <el-option v-for="o in EDU_LEVELS" :key="o" :label="o" :value="o" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-select v-model="query.status" placeholder="在读状态" clearable style="width:130px" @change="scheduleSearch">
              <el-option v-for="o in STUDY_STATUS" :key="o" :label="o" :value="o" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-select v-model="query.group" placeholder="全部组别" clearable style="width:120px" @change="scheduleSearch">
              <el-option v-for="g in groups" :key="g" :label="g" :value="g" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" @click="reload">搜索</el-button>
            <el-button @click="reset">重置</el-button>
          </el-form-item>
        </el-form>
        <div class="fbar-actions">
          <el-button type="success" :icon="Plus" v-perm="'biz:add'" @click="openInsert">新增学历记录</el-button>
          <el-button :icon="Download" v-perm="'sys:export'" @click="doExport">导出</el-button>
          <el-button :icon="Document" @click="doTemplate">模板</el-button>
          <el-upload v-perm="'sys:import'" :show-file-list="false" :http-request="doImport" accept=".xlsx,.xls"><el-button :icon="Upload">导入</el-button></el-upload>
          <el-button :icon="Refresh" v-perm="'sys:recalc'" @click="doRecalc">标签对账</el-button>
        </div>
      </div>
    </el-card>

    <StatBar :items="statItems" />

    <el-card>
      <el-skeleton v-if="loading && !rows.length" :rows="6" animated class="tbl-skeleton" />
      <el-table v-else ref="tableRef" class="center-table" :data="rows" border stripe v-loading="loading" max-height="calc(100vh - 220px)" @sort-change="onSortChange" @expand-change="onExpand">
        <el-table-column type="expand">
          <template #default="{ row }">
            <div class="hist">
              <el-skeleton v-if="history[row.idCard]?.loading" :rows="2" animated />
              <template v-else>
                <div class="hist-title">{{ row.householdName }} 以前的学历（共 {{ otherEdu(row).length }} 条）</div>
                <el-table v-if="otherEdu(row).length" :data="otherEdu(row)" border size="small">
                  <el-table-column prop="eduLevel" label="学历层次" width="110" />
                  <el-table-column prop="region" label="所在地区" min-width="140" show-overflow-tooltip />
                  <el-table-column prop="school" label="所在学校" min-width="150" show-overflow-tooltip />
                  <el-table-column prop="major" label="专业" min-width="130" show-overflow-tooltip />
                  <el-table-column prop="enrollYear" label="入学年份" width="90" />
                  <el-table-column prop="studyLength" label="学制" width="70" />
                  <el-table-column prop="studyStatus" label="在读状态" width="100" />
                  <el-table-column prop="graduateYear" label="毕业年份" width="90" />
                </el-table>
                <div v-else class="hist-empty">没有更早的学历记录</div>
              </template>
            </div>
          </template>
        </el-table-column>
        <el-table-column type="index" label="序号" width="70" fixed="left" :index="(i) => (query.page - 1) * query.size + i + 1" />
        <el-table-column prop="householdName" label="姓名" width="90" />
        <el-table-column label="性别" width="62" align="center">
          <template #default="{ row }">{{ sexOf(row.idCard) || '—' }}</template>
        </el-table-column>
        <el-table-column label="年龄" width="62" align="center">
          <template #default="{ row }">{{ ageOf(row.idCard) || '—' }}</template>
        </el-table-column>
        <el-table-column prop="region" label="所在地区" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">{{ row.region || '-' }}</template>
        </el-table-column>
        <el-table-column prop="groupName" label="组别" width="90" sortable="custom" />
        <el-table-column prop="school" label="所在学校" min-width="160" show-overflow-tooltip />
        <el-table-column prop="major" label="专业" min-width="140" show-overflow-tooltip />
        <el-table-column prop="eduLevel" label="最高学历" width="110">
          <template #default="{ row }"><el-tag size="small" :type="eduTagType(row.eduLevel)">{{ row.eduLevel || '-' }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="enrollYear" label="入学年份" width="100" sortable="custom" />
        <el-table-column prop="studyLength" label="学制" width="80">
          <template #default="{ row }">{{ row.studyLength ? row.studyLength + '年' : '-' }}</template>
        </el-table-column>
        <el-table-column prop="studyStatus" label="当前状态" width="110">
          <template #default="{ row }">
            <el-tag :type="row.studyStatus === '在读' ? 'success' : 'info'" size="small">
              {{ row.studyStatus === '在读' ? '在读' : '已毕业' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="graduateYear" label="毕业年份" width="110">
          <template #default="{ row }">
            <span :style="{ color: row.studyStatus === '在读' ? '#0284c7' : '' }">
              {{ row.graduateYear || '-' }}
              <em v-if="row.studyStatus === '在读'" style="font-style: normal; font-size: 12px">（预计）</em>
            </span>
          </template>
        </el-table-column>
        <el-table-column prop="contactPhone" label="联系电话" min-width="130" />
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

    <el-dialog v-model="formVisible" :title="form.idCardLocked ? '编辑学历记录' : '新增学历记录'" width="640px">
      <el-form :model="form" label-width="110px">
        <el-form-item label="身份证号" required>
          <IdCardInput v-model="form.idCard" :disabled="form.idCardLocked"
                       placeholder="编辑时不可改" style="max-width: 280px"
                       :guard="!form.idCardLocked" guard-label="大学生学历档案" @dead="formVisible = false" />
        </el-form-item>
        <el-row :gutter="8">
          <el-col :span="24"><el-form-item label="所在地区">
            <RegionCascader v-model="form.region" />
          </el-form-item></el-col>
          <el-col :span="24"><el-form-item label="所在学校"><el-input v-model="form.school" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="专业"><el-input v-model="form.major" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="学历层次">
            <el-select v-model="form.eduLevel" clearable><el-option v-for="o in EDU_LEVELS" :key="o" :label="o" :value="o" /></el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="入学年份"><el-input v-model="form.enrollYear" maxlength="4" placeholder="如 2023" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="学制(年)">
            <el-input-number v-model="form.studyLength" :min="1" :max="10" controls-position="right" style="width:100%" />
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="在读状态">
            <el-select v-model="form.studyStatus" clearable><el-option v-for="o in STUDY_STATUS" :key="o" :label="o" :value="o" /></el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="毕业年份">
            <el-input :model-value="autoGraduateYear" disabled placeholder="自动＝入学年份＋学制" />
          </el-form-item></el-col>
          <el-col :span="24"><el-form-item label="备注"><el-input v-model="form.remark" type="textarea" /></el-form-item></el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>
    <ImportResultDialog v-model:visible="importDialog" :result="importResult" @reload="reload" />
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import * as api from '../api/student'
import { getOptions } from '../api/household'
import { useDebounceFn } from '../composables/useDebounce'
import KwBanner from '../components/KwBanner.vue'
import StatBar from '../components/StatBar.vue'
import RegionCascader from '../components/RegionCascader.vue'
import IdCardInput from '../components/IdCardInput.vue'
import ImportResultDialog from '../components/ImportResultDialog.vue'
import { useUndoDelete } from '../composables/useUndoDelete'

const EDU_LEVELS = ['专科', '本科', '研究生']
const STUDY_STATUS = ['在读', '毕业', '休学', '退学']

// 学历层次默认学制：专科3、本科4、研究生3（选层次时自动带出，可手改）
const EDU_LEN = { '专科': 3, '本科': 4, '研究生': 3 }

function eduTagType(l) { return l === '研究生' ? 'warning' : l === '本科' ? 'success' : l === '专科' ? 'primary' : 'info' }
function demoteStatusTag(s) { return s === '毕业' ? 'info' : 'warning' }

const loading = ref(false)
const rows = ref([])
const tableRef = ref()
function toggleExpand(row) { tableRef.value && tableRef.value.toggleRowExpansion(row) }
const total = ref(0)
const summary = ref({})
const groups = ref([])
const query = reactive({ keyword: '', eduLevel: '', status: '', group: '', page: 1, size: 20, sortField: '', sortOrder: '' })
const scheduleSearch = useDebounceFn(() => { query.page = 1; reload() }, 350)

const statItems = computed(() => [
  { label: '在册大学生', value: summary.value.count, icon: '🎓', unit: '人' },
  { label: '当前在读', value: summary.value.inSchoolCount, icon: '📖', unit: '人' },
  { label: '已毕业', value: summary.value.graduatedCount, icon: '🎉', unit: '人' }
])

// 展开行：加载该身份证的全部学历阶段（按入学年份倒序），带缓存
const history = reactive({})
async function loadHistory(idCard) {
  if (!idCard || history[idCard]?.loaded) return
  history[idCard] = { loading: true, loaded: false, list: [] }
  try {
    const res = await api.listStudent(idCard)
    const list = (res.data || [])
      .sort((a, b) => String(b.enrollYear).localeCompare(String(a.enrollYear)))
    history[idCard] = { loading: false, loaded: true, list }
  } catch {
    history[idCard] = { loading: false, loaded: true, list: [] }
  }
}
function onExpand(row, expandedRows) {
  if (Array.isArray(expandedRows) && expandedRows.includes(row)) loadHistory(row.idCard)
}

// 以前的学历 = 该人所有阶段 − 列表正在展示的最高学历代表行
function otherEdu(row) {
  const list = history[row.idCard]?.list || []
  return list.filter((x) => x.id !== row.id)
}

const formVisible = ref(false)
const blank = () => ({
  id: null, idCard: '', idCardLocked: false, region: '', school: '', major: '', eduLevel: '',
  enrollYear: '', studyLength: 4, studyStatus: '在读', graduateYear: '', remark: ''
})
const form = reactive(blank())

// 毕业年份自动 = 入学年份 + 学制（在读=预计毕业，毕业=实际毕业）
const autoGraduateYear = computed(() =>
  /^\d{4}$/.test(String(form.enrollYear)) && form.studyLength
    ? String(Number(form.enrollYear) + Number(form.studyLength))
    : ''
)

// 选学历层次自动带出默认学制 → 毕业年份随之重算
watch(() => form.eduLevel, (lvl) => { if (EDU_LEN[lvl]) form.studyLength = EDU_LEN[lvl] })

async function reload() {
  loading.value = true
  try {
    const res = await api.searchStudent({ ...query })
    rows.value = res.data || []
    total.value = res.total || 0
    summary.value = res.summary || {}
  } finally { loading.value = false }
  loadWarnings()
}
function reset() { Object.assign(query, { keyword: '', eduLevel: '', status: '', group: '', sortField: '', sortOrder: '', page: 1 }); reload() }
function onSortChange({ prop, order }) {
  query.sortField = order ? prop : ''
  query.sortOrder = order === 'ascending' ? 'asc' : order === 'descending' ? 'desc' : ''
  query.page = 1
  reload()
}

function openInsert() { Object.assign(form, blank()); formVisible.value = true }
function openEdit(row) {
  Object.assign(form, blank())
  Object.keys(form).forEach((k) => { if (row[k] !== undefined) form[k] = row[k] })
  form.id = row.id; form.idCard = row.idCard; form.idCardLocked = true
  formVisible.value = true
}

async function save() {
  if (!form.idCard) { ElMessage.warning('请填写身份证号'); return }
  const payload = { ...form }
  delete payload.idCardLocked
  // 毕业年份统一自动计算（覆盖手填/历史值）
  if (autoGraduateYear.value) payload.graduateYear = autoGraduateYear.value
  if (!payload.id) delete payload.id
  try {
    if (payload.id) await api.updateStudent(payload.id, payload)
    else            await api.insertStudent(payload)
    ElMessage.success('保存成功'); formVisible.value = false
    history[payload.idCard] && (history[payload.idCard].loaded = false)
    reload()
  } catch (e) { /* 拦截器已提示 */ }
}

const del = useUndoDelete({
  label: '大学生档案',
  doDelete: (row) => api.deleteStudent(row.id),
  restore: (row) => api.insertStudent(row),
  reload
})

function doExport() { api.onExport({ keyword: query.keyword, eduLevel: query.eduLevel, status: query.status, group: query.group }) }
function doTemplate() { api.onTemplate() }
async function doRecalc() { const res = await api.recalcStudent(); ElMessage.success(res.message || '对账完成'); reload() }
async function doImport(opt) {
  const fd = new FormData(); fd.append('file', opt.file)
  const res = await api.importStudent(fd)
  importResult.value = res; importDialog.value = true; reload()
}

const route = useRoute()
const router = useRouter()
const activeKw = ref('')
const importDialog = ref(false), importResult = ref(null)
function applyKw() {
  const kw = route.query.kw ? String(route.query.kw) : ''
  query.keyword = kw; activeKw.value = kw; reload()
}
function clearKw() {
  activeKw.value = ''; query.keyword = ''
  router.replace({ query: {} }); reload()
}
onMounted(() => { applyKw(); getOptions().then((o) => { groups.value = o.groups || [] }).catch(() => {}) })
watch(() => route.query.kw, applyKw)

// 毕业预警：由后端全表扫描（在读 & 当前年 ≥ 入学年+学制），不受分页影响
const warnList = ref([])
async function loadWarnings() {
  try {
    const res = await api.getWarnings()
    if (res && res.success !== false) {
      warnList.value = (res.graduating || []).map((r) => ({
        ...r,
        householdName: r.name,
        _expectedYear: r.expectedGraduateYear,
        _overdue: r.overdueYears
      }))
    } else warnList.value = []
  } catch { warnList.value = [] }
}
async function markGraduate(row) {
  try {
    const res = await api.listStudent(row.idCard)
    const hit = (res.data || []).find((r) => r.id === row.id) || (res.data || [])[0]
    if (hit) openEdit(hit)
    else ElMessage.warning('未找到该大学生档案')
  } catch { ElMessage.warning('加载失败') }
}

</script>

<style scoped>
.mb { margin-bottom: 12px; }
.pager { margin-top: 12px; justify-content: flex-end; }
.center-table :deep(.el-table__cell) { text-align: center; }
.tbl-skeleton { padding: 12px; }
.warn-card { background: #fef3c7; }
.warn-head { font-weight: 600; color: #92400e; margin-bottom: 8px; }
.hist { padding: 12px 20px; background: #f8fafc; }
.hist-title { font-size: 13px; font-weight: 600; color: #0f172a; margin-bottom: 8px; }
.hist-empty { color: #94a3b8; font-size: 13px; }
</style>