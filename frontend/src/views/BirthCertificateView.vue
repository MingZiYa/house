<template>
  <div>
    <!-- 顶部统计卡片 -->
    <el-row :gutter="16" class="stat-row mb">
      <el-col :span="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-label">累计登记</div>
          <div class="stat-value">{{ summary.total || 0 }}</div>
          <div class="stat-sub">新生儿</div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="hover" class="stat-card stat-primary">
          <div class="stat-label">本年度</div>
          <div class="stat-value">{{ summary.yearCount || 0 }}</div>
          <div class="stat-sub">{{ new Date().getFullYear() }} 年出生</div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="hover" class="stat-card stat-success">
          <div class="stat-label">本月</div>
          <div class="stat-value">{{ summary.monthCount || 0 }}</div>
          <div class="stat-sub">本月出生登记</div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-label">性别比例</div>
          <div class="stat-value sm">
            <span class="male">♂ {{ summary.maleCount || 0 }}</span>
            <span class="sep"> / </span>
            <span class="female">♀ {{ summary.femaleCount || 0 }}</span>
          </div>
          <div class="stat-sub">男 / 女</div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 筛选栏 -->
    <el-card class="filter-card mb">
      <div class="fbar">
        <el-form :inline="true" class="fbar-filters" @submit.prevent>
          <el-form-item>
            <el-input v-model="query.keyword" placeholder="姓名/出生证号/父母姓名/户号" clearable
                      @input="scheduleSearch" @clear="scheduleSearch" @keyup.enter="reload" />
          </el-form-item>
          <el-form-item>
            <el-select v-model="query.group" placeholder="全部组别" clearable style="width:130px" @change="scheduleSearch">
              <el-option v-for="g in groups" :key="g" :label="g" :value="g" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-date-picker v-model="query.yearMonth" type="month" placeholder="出生月份"
                            value-format="YYYY-MM" style="width:140px" @change="scheduleSearch" clearable />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" @click="reload">搜索</el-button>
            <el-button @click="reset">重置</el-button>
          </el-form-item>
        </el-form>
        <div class="fbar-actions">
          <el-button :icon="Document" @click="handleTemplate">模板</el-button>
          <el-upload :show-file-list="false" :http-request="handleImport" accept=".xlsx,.xls">
            <el-button :icon="Upload">导入</el-button>
          </el-upload>
          <el-button :icon="Download" @click="handleExport">导出Excel</el-button>
          <el-button type="success" :icon="Plus" @click="openAdd">新增新生儿</el-button>
        </div>
      </div>
    </el-card>

    <!-- 数据表格 -->
    <el-card>
      <el-table :data="list" border stripe v-loading="loading" class="center-table">
        <el-table-column type="index" label="序号" width="65" fixed :index-method="(i) => (query.page - 1) * (query.size || 10) + i + 1" />
        <el-table-column prop="childName" label="姓名" width="100" fixed />
        <el-table-column label="月龄/年龄" width="90">
          <template #default="{ row }">{{ ageOrMonth(row.birthDate) }}</template>
        </el-table-column>
        <el-table-column prop="gender" label="性别" width="70">
          <template #default="{ row }">
            <el-tag :type="row.gender === '男' ? 'primary' : 'danger'" size="small" effect="plain">{{ row.gender || '—' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="birthDate" label="出生日期" width="110" />
        <el-table-column prop="birthHospital" label="出生医院" min-width="150" show-overflow-tooltip />
        <el-table-column prop="birthNo" label="出生证号" width="140" show-overflow-tooltip />
        <el-table-column label="父亲" width="120">
          <template #default="{ row }">
            {{ row.fatherName || '—' }}
          </template>
        </el-table-column>
        <el-table-column label="母亲" width="120">
          <template #default="{ row }">
            {{ row.motherName || '—' }}
          </template>
        </el-table-column>
        <el-table-column prop="groupName" label="组别" width="90" />
        <el-table-column prop="householdNo" label="户号" width="130" show-overflow-tooltip />
        <el-table-column label="身份证" width="140">
          <template #default="{ row }">
            <span v-if="row.idCard">{{ row.idCard }}</span>
            <el-tag v-else size="small" effect="plain" type="info">未办证</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="130" show-overflow-tooltip />
        <el-table-column label="操作" width="140" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-popconfirm title="确定删除这条新生儿记录？" @confirm="doDelete(row)">
              <template #reference><el-button link type="danger">删除</el-button></template>
            </el-popconfirm>
          </template>
        </el-table-column>
      </el-table>

      <div style="display:flex;justify-content:flex-end;margin-top:12px">
        <el-pagination
          v-model:current-page="query.page"
          v-model:page-size="query.size"
          :page-sizes="[10, 20, 50, 100]"
          :total="total"
          layout="total, sizes, prev, pager, next, jumper"
          @current-change="reload"
          @size-change="reload"
        />
      </div>
    </el-card>

    <!-- 新增/编辑弹窗 -->
    <el-dialog v-model="formVisible" :title="editing ? '编辑新生儿信息' : '新增新生儿'" width="720px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-divider content-position="left">基本信息</el-divider>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="新生儿姓名" prop="childName">
              <el-input v-model="form.childName" maxlength="32" placeholder="请输入姓名" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="性别" prop="gender">
              <el-radio-group v-model="form.gender">
                <el-radio value="男">男</el-radio>
                <el-radio value="女">女</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="出生日期" prop="birthDate">
              <el-date-picker v-model="form.birthDate" type="date" value-format="YYYY-MM-DD"
                              placeholder="请选择出生日期" style="width:100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="组别">
              <el-select v-model="form.groupName" placeholder="请选择组别" clearable style="width:100%">
                <el-option v-for="g in groups" :key="g" :label="g" :value="g" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-divider content-position="left">出生医学证明</el-divider>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="出生证号">
              <el-input v-model="form.birthNo" maxlength="32" placeholder="出生医学证明编号" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="出生医院">
              <el-input v-model="form.birthHospital" maxlength="128" placeholder="如：永兴县人民医院" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-divider content-position="left">父母信息</el-divider>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="父亲">
              <div class="person-row">
                <el-input v-model="form.fatherName" placeholder="姓名" maxlength="32" />
                <el-button :icon="Search" @click="openPersonPicker('father')" title="从居民档案选择" />
              </div>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="父亲身份证">
              <el-input v-model="form.fatherIdcard" maxlength="18" placeholder="选自动带，也可手填" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="母亲">
              <div class="person-row">
                <el-input v-model="form.motherName" placeholder="姓名" maxlength="32" />
                <el-button :icon="Search" @click="openPersonPicker('mother')" title="从居民档案选择" />
              </div>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="母亲身份证">
              <el-input v-model="form.motherIdcard" maxlength="18" placeholder="选自动带，也可手填" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-divider content-position="left">关联户号（选填）</el-divider>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="户号">
              <div class="person-row">
                <el-input v-model="form.householdNo" placeholder="关联 household 表" clearable />
                <el-button :icon="Search" @click="openPersonPicker('household')" title="按成员搜户号" />
              </div>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="身份证号">
              <el-input v-model="form.idCard" maxlength="18" placeholder="办理户口后填入（选填）" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="其他需要说明的情况" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>

    <!-- 通用居民选择弹窗 -->
    <el-dialog v-model="pickerVisible" :title="pickerTitle" width="720px" destroy-on-close append-to-body>
      <el-input v-model="pickerKeyword" placeholder="输入姓名或身份证号" clearable @input="pickerDebounced" @clear="pickerList = []" />
      <el-table :data="pickerList" v-loading="pickerLoading" height="420" size="small" style="margin-top:10px">
        <el-table-column prop="name" label="姓名" width="100" fixed="left" />
        <el-table-column prop="gender" label="性别" width="65" />
        <el-table-column prop="idCard" label="身份证" width="170" show-overflow-tooltip />
        <el-table-column prop="age" label="年龄" width="60" />
        <el-table-column prop="group" label="组别" width="90" />
        <el-table-column prop="householdNo" label="户号" width="140" show-overflow-tooltip />
        <el-table-column prop="relation" label="与户主关系" width="110" />
        <el-table-column label="操作" width="80" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="applyPicker(row)">选中</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!pickerLoading && !pickerList.length && pickerKeyword.trim()" description="没有匹配的居民" :image-size="60" />
      <template #footer>
        <el-button @click="pickerVisible = false">关闭</el-button>
      </template>
    </el-dialog>
    <!-- 导入结果弹窗 -->
    <ImportResultDialog v-model:visible="importDialog" :result="importResult" @reload="reload" />
  </div>
</template>

<script setup>
import { ref, reactive, computed, watch, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Search, Download, Upload, Document } from '@element-plus/icons-vue'
import * as birthApi from '../api/birth'
import * as hhApi from '../api/household'
import { useDebounceFn } from '../composables/useDebounce'
import ImportResultDialog from '../components/ImportResultDialog.vue'

// ========== 状态 ==========
const loading = ref(false)
const list = ref([])
const total = ref(0)
const summary = ref({})
const groups = ref([])

const query = reactive({
  keyword: '',
  group: '',
  yearMonth: '',
  year: null,
  month: null,
  page: 1,
  size: 20
})

// ========== 表单 ==========
const formVisible = ref(false)
const editing = computed(() => !!form.id)
const formRef = ref()
const blankForm = () => ({
  id: null,
  childName: '',
  gender: '',
  birthDate: '',
  birthNo: '',
  birthHospital: '',
  fatherName: '',
  fatherIdcard: '',
  motherName: '',
  motherIdcard: '',
  householdNo: '',
  idCard: '',
  groupName: '',
  remark: ''
})
const form = reactive(blankForm())

const rules = {
  childName: [{ required: true, message: '请输入新生儿姓名', trigger: 'blur' }],
  gender: [{ required: true, message: '请选择性别', trigger: 'change' }],
  birthDate: [{ required: true, message: '请选择出生日期', trigger: 'change' }]
}

// ========== 户号搜索 ==========
const noSearchVisible = ref(false)
const noKeyword = ref('')
const noCandidates = ref([])
const noLoading = ref(false)

async function loadGroups() {
  try {
    const res = await hhApi.searchHousehold({ keyword: '', page: 1, size: 1000 })
    const all = res.data || []
    const set = new Set()
    all.forEach((h) => { if (h.group) set.add(h.group) })
    groups.value = Array.from(set).sort()
  } catch { groups.value = [] }
}

async function reloadSummary() {
  try {
    const res = await birthApi.summaryBirth()
    if (res.success) summary.value = res.data || {}
  } catch { /* 忽略 */ }
}

async function reload() {
  loading.value = true
  // yearMonth 拆出 year / month
  if (query.yearMonth) {
    query.year = +query.yearMonth.slice(0, 4)
    query.month = +query.yearMonth.slice(5, 7)
  } else {
    query.year = null
    query.month = null
  }
  try {
    const res = await birthApi.searchBirth(query)
    if (res.success) {
      list.value = res.data || []
      total.value = res.total || 0
    }
    await reloadSummary()
  } catch { /* 忽略，http.js 已弹错 */ }
  finally { loading.value = false }
}

const scheduleSearch = useDebounceFn(() => { query.page = 1; reload() }, 350)

function reset() {
  Object.assign(query, { keyword: '', group: '', yearMonth: '', year: null, month: null, page: 1, size: 20 })
  reload()
}

// ========== 月龄/年龄计算 ==========
function ageOrMonth(birthDate) {
  if (!birthDate) return '—'
  const m = String(birthDate).match(/^(\d{4})-(\d{2})-(\d{2})$/)
  if (!m) return '—'
  const b = new Date(+m[1], +m[2] - 1, +m[3])
  const now = new Date()
  let years = now.getFullYear() - b.getFullYear()
  let months = now.getMonth() - b.getMonth()
  if (now.getDate() < b.getDate()) months--
  if (months < 0) { years--; months += 12 }
  if (years < 0) return '—'
  if (years === 0) return `${months}月`
  return `${years}岁`
}

// ========== 增删改 ==========
function openAdd() {
  Object.assign(form, blankForm())
  formVisible.value = true
}

function openEdit(row) {
  Object.assign(form, blankForm(), { ...row })
  formVisible.value = true
}

async function save() {
  try { await formRef.value?.validate() } catch { return }
  try {
    const payload = { ...form }
    const res = form.id ? await birthApi.updateBirth(form.id, payload) : await birthApi.insertBirth(payload)
    if (res.success !== false) {
      ElMessage.success(form.id ? '更新成功' : '新增成功')
      formVisible.value = false
      reload()
    }
  } catch { /* http.js 已弹错 */ }
}

function handleExport() {
  // 用当前筛选条件导出全部（不分页）
  const params = {
    keyword: query.keyword || undefined,
    group: query.group || undefined,
    year: query.year || undefined,
    month: query.month || undefined
  }
  birthApi.exportBirth(params)
}

async function doDelete(row) {
  try {
    await birthApi.deleteBirth(row.id)
    ElMessage.success('删除成功')
    reload()
  } catch { /* http.js 已弹错 */ }
}

// ========== 导入 ==========
const importDialog = ref(false)
const importResult = ref(null)
function handleTemplate() { birthApi.templateBirth() }
async function handleImport(opt) {
  const fd = new FormData(); fd.append('file', opt.file)
  const res = await birthApi.importBirth(fd)
  importResult.value = res
  importDialog.value = true
  reload()
}

// ========== 通用居民选择器 ==========
const pickerVisible = ref(false)
const pickerTitle = ref('选择居民')
const pickerKeyword = ref('')
const pickerList = ref([])
const pickerLoading = ref(false)
let pickerTarget = 'father' // father | mother | household

async function loadPicker() {
  const kw = pickerKeyword.value.trim()
  if (!kw) { pickerList.value = []; return }
  pickerLoading.value = true
  try {
    const res = await hhApi.searchHousehold({ keyword: kw, mode: 'exact', page: 1, size: 200 })
    pickerList.value = res.data || []
  } catch { pickerList.value = [] }
  finally { pickerLoading.value = false }
}
const pickerDebounced = useDebounceFn(loadPicker, 350)

function openPersonPicker(target) {
  pickerTarget = target
  pickerKeyword.value = ''
  pickerList.value = []
  pickerTitle.value =
    target === 'father'   ? '选择父亲'   :
    target === 'mother'   ? '选择母亲'   :
    '选择户号（按成员查找）'
  pickerVisible.value = true
}

function applyPicker(row) {
  if (pickerTarget === 'father') {
    if (row.gender && row.gender !== '男') {
      ElMessage.warning(`「${row.name}」性别是${row.gender}，确认要选作父亲？`)
    }
    form.fatherName = row.name || ''
    form.fatherIdcard = row.idCard || ''
    if (row.householdNo && !form.householdNo) form.householdNo = row.householdNo
    if (row.group && !form.groupName) form.groupName = row.group
  } else if (pickerTarget === 'mother') {
    if (row.gender && row.gender !== '女') {
      ElMessage.warning(`「${row.name}」性别是${row.gender}，确认要选作母亲？`)
    }
    form.motherName = row.name || ''
    form.motherIdcard = row.idCard || ''
    if (row.householdNo && !form.householdNo) form.householdNo = row.householdNo
    if (row.group && !form.groupName) form.groupName = row.group
  } else {
    form.householdNo = row.householdNo || ''
    if (row.group) form.groupName = row.group
  }
  pickerVisible.value = false
  ElMessage.success('已填充')
}

onMounted(() => {
  loadGroups()
  reload()
})
</script>

<style scoped>
.fbar { display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:8px }
.fbar-actions { display:flex;gap:8px }
.mb { margin-bottom:12px }
.hn-row, .person-row { display:flex;gap:6px;align-items:center;width:100% }
.hn-input, .person-row .el-input { flex:1 }

.stat-row { margin-bottom:12px }
.stat-card { border-radius:10px;transition:transform .2s }
.stat-card:hover { transform:translateY(-2px) }
.stat-label { font-size:13px;color:#64748b }
.stat-value { font-size:28px;font-weight:700;color:#1e293b;margin:4px 0 }
.stat-value.sm { font-size:20px }
.stat-sub { font-size:12px;color:#94a3b8 }
.stat-primary { background:linear-gradient(135deg,#667eea20,#764ba220) }
.stat-success { background:linear-gradient(135deg,#10b98120,#05966920) }
.male { color:#3b82f6 }
.female { color:#ec4899 }
.sep { color:#94a3b8 }
</style>