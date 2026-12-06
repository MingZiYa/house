<template>
  <div>
    <KwBanner :kw="activeKw" @clear="clearKw" />
    <el-card class="filter-card mb">
      <div class="fbar">
        <el-form :inline="true" class="fbar-filters" @submit.prevent>
          <el-form-item><el-input v-model="query.keyword" placeholder="姓名/身份证" clearable @input="scheduleSearch" @clear="scheduleSearch" @keyup.enter="reload" /></el-form-item>
          <el-form-item>
            <el-select v-model="query.type" placeholder="特困类别" clearable style="width:150px" @change="scheduleSearch">
              <el-option v-for="o in TYPES" :key="o" :label="o" :value="o" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-select v-model="query.careLevel" placeholder="护理等级" clearable style="width:130px" @change="scheduleSearch">
              <el-option v-for="o in CARE_LEVELS" :key="o" :label="o" :value="o" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-select v-model="query.status" placeholder="特困状态" clearable style="width:120px" @change="scheduleSearch">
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
          <el-button type="success" :icon="Plus" v-perm="'biz:add'" @click="openInsert">新增特困</el-button>
          <el-button :icon="Download" v-perm="'sys:export'" @click="onExport">导出</el-button>
          <el-button :icon="Document" @click="onTemplate">模板</el-button>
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
        <el-table-column prop="groupName" label="组别" width="90" sortable="custom" />
        <el-table-column prop="contactPhone" label="联系电话" min-width="130" />
        <el-table-column prop="tekunType" label="特困类别" width="130" />
        <el-table-column prop="careLevel" label="护理等级" width="100" />
        <el-table-column prop="tekunStatus" label="状态" width="90" />
        <el-table-column prop="monthlyAmount" label="月供养金" width="110" sortable="custom" />
        <el-table-column prop="careAmount" label="月护理补贴" width="120" sortable="custom" />
        <el-table-column prop="annualTotal" label="年供养总额" width="120" sortable="custom" />
        <el-table-column prop="approvalDate" label="审批(年月)" width="120" />
        <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip />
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

    <el-dialog v-model="formVisible" :title="form.idCardLocked ? '编辑特困信息' : '新增特困信息'" width="680px">
      <el-form :model="form" label-width="120px">
        <el-form-item label="身份证号" required>
          <IdCardInput v-model="form.idCard" :disabled="form.idCardLocked" style="max-width: 280px"
                       :guard="!form.idCardLocked" guard-label="特困供养" @dead="formVisible = false" />
        </el-form-item>
        <el-row :gutter="8">
          <el-col :span="12"><el-form-item label="特困类别">
            <el-select v-model="form.tekunType" clearable><el-option v-for="o in TYPES" :key="o" :label="o" :value="o" /></el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="护理等级">
            <el-select v-model="form.careLevel" clearable><el-option v-for="o in CARE_LEVELS" :key="o" :label="o" :value="o" /></el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="特困状态">
            <el-select v-model="form.tekunStatus"><el-option v-for="o in STATUSES" :key="o" :label="o" :value="o" /></el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="审批年月">
            <el-date-picker v-model="approvalMonth" type="month" value-format="YYYY-MM" placeholder="选年月" style="width:100%" />
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="停保日期">
            <el-date-picker v-model="form.endDate" type="date" value-format="YYYY-MM-DD" style="width:100%" />
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="月供养金">
            <el-input-number v-model="form.monthlyAmount" :min="0" />
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="月护理补贴"><el-input-number v-model="form.careAmount" :min="0" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="年供养总额">
            <el-input :model-value="annualPreview" disabled />
            <div class="tip">💡 = 月供养金 × 12，后端计算，不可手填</div>
          </el-form-item></el-col>
        </el-row>

        <el-divider content-position="left">发放账户</el-divider>
        <el-row :gutter="8">
          <el-col :span="12"><el-form-item label="发放方式"><el-input v-model="form.paymentMethod" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="银行账号"><el-input v-model="form.bankAccount" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="开户银行"><el-input v-model="form.bankName" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="家庭住址"><el-input v-model="form.address" /></el-form-item></el-col>
        </el-row>

        <el-divider content-position="left">监护人</el-divider>
        <el-row :gutter="8">
          <el-col :span="8"><el-form-item label="监护人姓名"><el-input v-model="form.guardianName" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="监护人电话"><el-input v-model="form.guardianPhone" maxlength="11" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="与监护人关系"><el-input v-model="form.guardianRelation" /></el-form-item></el-col>
        </el-row>
        <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" /></el-form-item>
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
import { ElMessage, ElMessageBox } from 'element-plus'
import * as api from '../api/tekun'
import { getOptions } from '../api/household'
import { download } from '../api/http'
import { useDebounceFn } from '../composables/useDebounce'
import KwBanner from '../components/KwBanner.vue'
import IdCardInput from '../components/IdCardInput.vue'
import StatBar from '../components/StatBar.vue'
import ImportResultDialog from '../components/ImportResultDialog.vue'
import { useUndoDelete } from '../composables/useUndoDelete'

const TYPES = ['特困集中供养', '特困分散供养']
const CARE_LEVELS = ['全护理', '半护理', '不护理']
const STATUSES = ['正常', '停保', '审核中', '不符合条件']

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const summary = ref({})
const groups = ref([])
const query = reactive({ keyword: '', type: '', careLevel: '', status: '', group: '', page: 1, size: 20, sortField: '', sortOrder: '' })
const scheduleSearch = useDebounceFn(() => { query.page = 1; reload() }, 350)

const statItems = computed(() => [
  { label: '特困人数', value: summary.value.count, icon: '🧑', unit: '人' },
  { label: '月供养金合计', value: summary.value.monthlyTotal, icon: '💵', unit: '元' },
  { label: '月护理合计', value: summary.value.careTotal, icon: '🩺', unit: '元' },
  { label: '年供养总额', value: summary.value.annualTotal, icon: '📅', unit: '元' }
])

const formVisible = ref(false)
const approvalMonth = ref('')
const blank = () => ({ idCard: '', idCardLocked: false, tekunType: '', careLevel: '', tekunStatus: '正常', endDate: '', monthlyAmount: null, careAmount: null, paymentMethod: '', bankAccount: '', bankName: '', address: '', guardianName: '', guardianPhone: '', guardianRelation: '', remark: '' })
const form = reactive(blank())

const annualPreview = computed(() => (form.monthlyAmount != null ? form.monthlyAmount * 12 : ''))

async function reload() {
  loading.value = true
  try {
    const res = await api.searchTekun({ ...query })
    rows.value = res.data || []
    total.value = res.total || 0
    summary.value = res.summary || {}
  } finally { loading.value = false }
}
function reset() { Object.assign(query, { keyword: '', type: '', careLevel: '', status: '', group: '', sortField: '', sortOrder: '', page: 1 }); reload() }
function onSortChange({ prop, order }) {
  query.sortField = order ? prop : ''
  query.sortOrder = order === 'ascending' ? 'asc' : order === 'descending' ? 'desc' : ''
  query.page = 1
  reload()
}
function onExport() { download('/api/tekun/export', { keyword: query.keyword, type: query.type, careLevel: query.careLevel, status: query.status, group: query.group }) }
function onTemplate() { download('/api/tekun/template') }

function openInsert() {
  Object.assign(form, blank()); approvalMonth.value = ''; formVisible.value = true
}
function openEdit(row) {
  Object.assign(form, blank())
  Object.keys(form).forEach((k) => { if (row[k] !== undefined) form[k] = row[k] })
  form.idCard = row.idCard; form.idCardLocked = true
  // 库里 approvalDate 是当月1号(yyyy-MM-dd)，回显成 yyyy-MM 供月选择器
  approvalMonth.value = row.approvalDate ? row.approvalDate.slice(0, 7) : ''
  formVisible.value = true
}

async function save() {
  const payload = { ...form }
  payload.approvalDate = approvalMonth.value ? `${approvalMonth.value}-01` : null  // 存当月1号
  delete payload.idCardLocked
  try {
    if (form.idCardLocked) await api.updateTekun(form.idCard, payload)
    else                   await api.insertTekun(payload)
    ElMessage.success('保存成功'); formVisible.value = false; reload()
  } catch (e) { /* 拦截器已提示 */ }
}

const del = useUndoDelete({
  label: '特困记录',
  doDelete: (row) => api.deleteTekun(row.idCard),
  restore: (row) => api.insertTekun(row),
  reload
})

async function doImport({ file }) {
  const fd = new FormData(); fd.append('file', file)
  const res = await api.importTekun(fd)
  importResult.value = res; importDialog.value = true; reload()
}
async function doRecalc() {
  const res = await api.recalcTekun(); ElMessage.success(res.message || '对账完成')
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
.tip { color: #909399; font-size: 12px; }
</style>