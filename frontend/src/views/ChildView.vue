<template>
  <div>
    <KwBanner :kw="activeKw" @clear="clearKw" />
    <el-card v-if="warnings.ageOutCount > 0" class="warn-card mb" shadow="never">
      <div class="warn-head">⚠ 超龄未退出待核实 {{ warnings.ageOutCount }} 人（在册正常发放但已满 18 岁，请确认是否转「已成年退出」）</div>
      <el-table :data="warnings.ageOut" border stripe size="small" max-height="240">
        <el-table-column type="index" label="#" width="50" />
        <el-table-column prop="idCard" label="身份证号" width="180" />
        <el-table-column prop="name" label="姓名" width="90" />
        <el-table-column prop="groupName" label="组别" width="90" />
        <el-table-column prop="childCategory" label="儿童类别" width="120" />
        <el-table-column prop="age" label="年龄" width="70" />
        <el-table-column prop="approvalDate" label="认定日期" width="120" />
        <el-table-column label="操作" width="90">
          <template #default="{ row }"><el-button link type="primary" @click="goHandle(row)">去办理</el-button></template>
        </el-table-column>
      </el-table>
    </el-card>
    <el-card class="filter-card mb">
      <div class="fbar">
        <el-form :inline="true" class="fbar-filters" @submit.prevent>
          <el-form-item><el-input v-model="query.keyword" placeholder="姓名/身份证/监护人" clearable @input="scheduleSearch" @clear="scheduleSearch" @keyup.enter="reload" /></el-form-item>
          <el-form-item>
            <el-select v-model="query.category" placeholder="儿童类别" clearable style="width:150px" @change="scheduleSearch">
              <el-option v-for="o in CATEGORIES" :key="o" :label="o" :value="o" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-select v-model="query.status" placeholder="发放状态" clearable style="width:130px" @change="scheduleSearch">
              <el-option v-for="o in STATUSES" :key="o" :label="o" :value="o" />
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
          <el-button type="success" :icon="Plus" v-perm="'biz:add'" @click="openInsert">新增儿童档案</el-button>
          <el-button :icon="Download" v-perm="'sys:export'" @click="doExport">导出</el-button>
          <el-button :icon="Document" v-perm="'sys:template'" @click="doTemplate">模板</el-button>
          <el-upload v-perm="'sys:import'" :show-file-list="false" :http-request="doImport" accept=".xlsx,.xls"><el-button :icon="Upload">导入</el-button></el-upload>
          <el-button :icon="Refresh" v-perm="'sys:recalc'" @click="doRecalc">标签对账</el-button>
        </div>
      </div>
    </el-card>

    <StatBar :items="statItems" />

    <el-card>
      <el-skeleton v-if="loading && !rows.length" :rows="6" animated class="tbl-skeleton" />
      <el-table v-else class="center-table" :data="rows" border stripe v-loading="loading" max-height="calc(100vh - 220px)" @sort-change="onSortChange">
        <el-table-column type="index" label="序号" width="70" fixed="left" :index="(i) => (query.page - 1) * query.size + i + 1" />
        <el-table-column prop="householdName" label="姓名" width="90" />
        <el-table-column prop="groupName" label="组别" width="90" />
        <el-table-column label="性别" width="62" align="center">
          <template #default="{ row }">{{ sexOf(row.idCard) || '—' }}</template>
        </el-table-column>
        <el-table-column label="年龄" width="62" align="center" :sort-method="(a, b) => (ageOf(a.idCard) || 0) - (ageOf(b.idCard) || 0)">
          <template #default="{ row }">{{ ageOf(row.idCard) || '—' }}</template>
        </el-table-column>
        <el-table-column prop="childCategory" label="儿童类别" width="130">
          <template #default="{ row }">
            <el-tag :type="row.childCategory === '孤儿' ? 'danger' : 'warning'" size="small">{{ row.childCategory || '-' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="parentsSituation" label="父母认定情形" min-width="150" show-overflow-tooltip />
        <el-table-column prop="fosterType" label="抚育方式" width="100" />
        <el-table-column prop="guardianName" label="监护人" width="100" />
        <el-table-column prop="subsidyStandard" label="补贴标准" width="110" sortable="custom">
          <template #default="{ row }">{{ row.subsidyStandard != null ? row.subsidyStandard + ' 元' : '-' }}</template>
        </el-table-column>
        <el-table-column prop="dibaoMonthly" label="本人低保月补" width="120">
          <template #default="{ row }">{{ (row.dibaoMonthly != null ? row.dibaoMonthly : 0) + ' 元' }}</template>
        </el-table-column>
        <el-table-column prop="actualAmount" label="实际发放/月" width="120">
          <template #default="{ row }"><b>{{ (row.actualAmount != null ? row.actualAmount : 0) + ' 元' }}</b></template>
        </el-table-column>
        <el-table-column prop="subsidyStatus" label="发放状态" width="110">
          <template #default="{ row }">
            <el-tag :type="row.subsidyStatus === '正常' ? 'success' : 'info'" size="small">{{ row.subsidyStatus || '-' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="approvalDate" label="认定日期" width="120" sortable="custom" />
        <el-table-column prop="schoolStatus" label="就读状态" width="100" />
        <el-table-column prop="contactPhone" label="联系电话" min-width="130" />
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" v-perm="'biz:edit'" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" v-perm="'biz:del'" @click="del(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination class="pager" layout="total, sizes, prev, pager, next, jumper"
        :total="total" v-model:current-page="query.page" v-model:page-size="query.size"
        :page-sizes="[10,20,50,100]" @current-change="reload" @size-change="reload" />
    </el-card>

    <el-dialog v-model="formVisible" :title="form.idCardLocked ? '编辑儿童档案' : '新增儿童档案'" width="720px">
      <el-form :model="form" label-width="120px">
        <el-form-item label="身份证号" required>
          <IdCardInput v-model="form.idCard" :disabled="form.idCardLocked"
                       placeholder="编辑时不可改" style="max-width: 280px"
                       :guard="!form.idCardLocked" guard-label="儿童档案" @dead="formVisible = false" />
        </el-form-item>
        <el-row :gutter="8">
          <el-col :span="12"><el-form-item label="儿童类别">
            <el-select v-model="form.childCategory" clearable><el-option v-for="o in CATEGORIES" :key="o" :label="o" :value="o" /></el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="发放状态">
            <el-select v-model="form.subsidyStatus" clearable><el-option v-for="o in STATUSES" :key="o" :label="o" :value="o" /></el-select>
          </el-form-item></el-col>
          <el-col :span="24"><el-form-item label="父母认定情形">
            <el-select v-model="form.parentsSituation" clearable placeholder="选择认定情形">
              <el-option v-for="o in PARENTS" :key="o" :label="o" :value="o" />
            </el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="抚育方式">
            <el-select v-model="form.fosterType" clearable><el-option v-for="o in FOSTER" :key="o" :label="o" :value="o" /></el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="补贴标准(元/月)"><el-input-number v-model="form.subsidyStandard" :min="0" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="监护人"><el-input v-model="form.guardianName" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="监护人电话"><el-input v-model="form.guardianPhone" maxlength="20" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="认定日期">
            <el-date-picker v-model="form.approvalDate" type="date" value-format="YYYY-MM-DD" style="width:100%" />
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="退出日期">
            <el-date-picker v-model="form.exitDate" type="date" value-format="YYYY-MM-DD" style="width:100%" />
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="就读状态">
            <el-select v-model="form.schoolStatus" clearable><el-option v-for="o in SCHOOL" :key="o" :label="o" :value="o" /></el-select>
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
import * as api from '../api/child'
import { getOptions } from '../api/household'
import { useDebounceFn } from '../composables/useDebounce'
import KwBanner from '../components/KwBanner.vue'
import IdCardInput from '../components/IdCardInput.vue'
import StatBar from '../components/StatBar.vue'
import ImportResultDialog from '../components/ImportResultDialog.vue'
import { useUndoDelete } from '../composables/useUndoDelete'

const CATEGORIES = ['孤儿', '事实无人抚养']
const STATUSES = ['正常', '停发', '已成年退出']
const FOSTER = ['集中供养', '散居', '机构代养']
const SCHOOL = ['未就学', '幼儿园', '小学', '初中', '高中', '中职', '大学', '已毕业']
const PARENTS = ['父母双亡', '一方重残一方失联', '一方死亡一方失联', '父母重残']

// 年龄由身份证实时推算，不入库（避免逐年失真）
function ageOf(idCard) {
  const s = String(idCard || '').trim()
  let y, m, d
  if (s.length === 18)      { y = +s.substr(6, 4); m = +s.substr(10, 2); d = +s.substr(14, 2) }
  else if (s.length === 15) { y = 1900 + +s.substr(6, 2); m = +s.substr(8, 2); d = +s.substr(10, 2) }
  else return '-'
  const b = new Date(y, m - 1, d)
  if (isNaN(b.getTime())) return '-'
  const now = new Date()
  let age = now.getFullYear() - b.getFullYear()
  const md = now.getMonth() - b.getMonth()
  if (md < 0 || (md === 0 && now.getDate() < d)) age--
  return (age >= 0 && age <= 150) ? age : '-'
}

function sexOf(idCard) {
  const s = String(idCard || '').trim()
  if (s.length === 18) return (parseInt(s.substr(16, 1)) % 2) ? '男' : '女'
  else if (s.length === 15) return (parseInt(s.substr(14, 1)) % 2) ? '男' : '女'
  else return '-'
}

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const summary = ref({})
const groups = ref([])
const query = reactive({ keyword: '', category: '', status: '', group: '', page: 1, size: 20, sortField: '', sortOrder: '' })
const scheduleSearch = useDebounceFn(() => { query.page = 1; reload() }, 350)

const warnings = reactive({ ageOut: [], ageOutCount: 0 })
async function loadWarnings() {
  try {
    const res = await api.getWarnings()
    if (res && res.success) { warnings.ageOut = res.ageOut || []; warnings.ageOutCount = res.ageOutCount || 0 }
  } catch { /* 忽略预警加载失败 */ }
}
async function goHandle(row) {
  const res = await api.searchChild({ keyword: row.idCard, size: 1 })
  const hit = (res.data || []).find((r) => r.idCard === row.idCard)
  if (hit) openEdit(hit)
  else ElMessage.warning('未找到该儿童档案')
}

const statItems = computed(() => [
  { label: '儿童总数', value: summary.value.count, icon: '🧒', unit: '人' },
  { label: '孤儿在册', value: summary.value.guCount, icon: '🕊️', unit: '人' },
  { label: '事实无人抚养在册', value: summary.value.wfCount, icon: '🤝', unit: '人' },
  { label: '月补贴合计', value: summary.value.monthlyTotal, icon: '💰', unit: '元' }
])

const formVisible = ref(false)
const blank = () => ({
  idCard: '', idCardLocked: false, childCategory: '', parentsSituation: '', fosterType: '',
  guardianName: '', guardianPhone: '', approvalDate: '', subsidyStandard: 1250,
  subsidyStatus: '正常', exitDate: '', schoolStatus: '', remark: ''
})
const form = reactive(blank())

async function reload() {
  loading.value = true
  try {
    const res = await api.searchChild({ ...query })
    rows.value = res.data || []
    total.value = res.total || 0
    summary.value = res.summary || {}
  } finally { loading.value = false }
  loadWarnings()
}
function reset() { Object.assign(query, { keyword: '', category: '', status: '', group: '', sortField: '', sortOrder: '', page: 1 }); reload() }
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
  form.idCard = row.idCard; form.idCardLocked = true
  formVisible.value = true
}

async function save() {
  if (!form.idCard) { ElMessage.warning('请填写身份证号'); return }
  const payload = { ...form }
  delete payload.idCardLocked
  try {
    if (form.idCardLocked) await api.updateChild(form.idCard, payload)
    else                   await api.insertChild(payload)
    ElMessage.success('保存成功'); formVisible.value = false; reload()
  } catch (e) { /* 拦截器已提示 */ }
}

const del = useUndoDelete({
  label: '儿童档案',
  doDelete: (row) => api.deleteChild(row.idCard),
  restore: (row) => api.insertChild(row),
  reload
})

function doExport() { api.onExport({ keyword: query.keyword, category: query.category, status: query.status, group: query.group }) }
function doTemplate() { api.onTemplate() }
async function doRecalc() { const res = await api.recalcChild(); ElMessage.success(res.message || '对账完成'); reload() }
async function doImport(opt) {
  const fd = new FormData(); fd.append('file', opt.file)
  const res = await api.importChild(fd)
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
</script>

<style scoped>
.mb { margin-bottom: 12px; } .pager { margin-top: 12px; justify-content: flex-end; }
.center-table :deep(.el-table__cell) { text-align: center; }
.warn-card { border-color: #fca5a5; background: #fef2f2; }
.warn-head { color: #b91c1c; font-weight: 600; margin-bottom: 8px; }
</style>