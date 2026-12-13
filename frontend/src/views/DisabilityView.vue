<template>
  <div>
    <KwBanner :kw="activeKw" @clear="clearKw" />
    <el-card class="filter-card mb">
      <div class="fbar">
        <el-form :inline="true" class="fbar-filters" @submit.prevent>
          <el-form-item><el-input v-model="query.keyword" placeholder="姓名/身份证/残疾证号" clearable @input="scheduleSearch" @clear="scheduleSearch" @keyup.enter="reload" /></el-form-item>
          <el-form-item>
            <el-select v-model="query.category" placeholder="残疾类别" clearable style="width:130px" @change="scheduleSearch">
              <el-option v-for="o in CATEGORIES" :key="o" :label="o" :value="o" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-select v-model="query.level" placeholder="残疾等级" clearable style="width:120px" @change="scheduleSearch">
              <el-option v-for="o in LEVELS" :key="o" :label="o" :value="o" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-select v-model="query.status" placeholder="持证状态" clearable style="width:120px" @change="scheduleSearch">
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
          <el-button type="success" :icon="Plus" v-perm="'biz:add'" @click="openInsert">新增持证残疾人</el-button>
          <el-button :icon="Download" v-perm="'sys:export'" @click="doExport">导出</el-button>
          <el-button :icon="Document" @click="doTemplate">模板</el-button>
          <el-upload v-perm="'sys:import'" :show-file-list="false" :http-request="doImport" accept=".xlsx,.xls"><el-button :icon="Upload">导入</el-button></el-upload>
          <el-button :icon="Refresh" v-perm="'sys:recalc'" @click="doRecalc">重残对账</el-button>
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
        <el-table-column prop="disabilityNo" label="残疾证号" min-width="160" show-overflow-tooltip />
        <el-table-column prop="disabilityCategory" label="残疾类别" width="100" />
        <el-table-column prop="disabilityLevel" label="等级" width="90">
          <template #default="{ row }">
            {{ row.disabilityLevel || '-' }}
            <el-tag v-if="isSevere(row.disabilityLevel)" size="small" type="danger" class="ml">重度</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="certifyStatus" label="持证状态" width="100">
          <template #default="{ row }">
            <el-tag :type="row.certifyStatus === '持证' ? 'success' : 'info'" size="small">{{ row.certifyStatus || '-' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="certificateDate" label="发证日期" width="120" sortable="custom" />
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

    <el-dialog v-model="formVisible" :title="form.idCardLocked ? '编辑持证残疾人' : '新增持证残疾人'" width="680px">
      <el-form :model="form" label-width="120px">
        <el-form-item label="身份证号" required>
          <IdCardInput v-model="form.idCard" :disabled="form.idCardLocked"
                       placeholder="编辑时不可改" style="max-width: 280px"
                       :guard="!form.idCardLocked" guard-label="持证残疾档案" @dead="formVisible = false" />
        </el-form-item>
        <el-row :gutter="8">
          <el-col :span="12"><el-form-item label="残疾证号">
            <el-input v-model="form.disabilityNo" @input="parseDisabilityNo" />
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="残疾类别">
            <el-select v-model="form.disabilityCategory" clearable><el-option v-for="o in CATEGORIES" :key="o" :label="o" :value="o" /></el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="残疾等级">
            <el-select v-model="form.disabilityLevel" clearable><el-option v-for="o in LEVELS" :key="o" :label="o" :value="o" /></el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="持证状态">
            <el-select v-model="form.certifyStatus"><el-option v-for="o in STATUSES" :key="o" :label="o" :value="o" /></el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="发证日期">
            <el-date-picker v-model="form.certificateDate" type="date" value-format="YYYY-MM-DD" style="width:100%" />
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="有效期止">
            <el-date-picker v-model="form.validityEnd" type="date" value-format="YYYY-MM-DD" style="width:100%" />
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
import * as api from '../api/disability'
import { getOptions } from '../api/household'
import { useDebounceFn } from '../composables/useDebounce'
import KwBanner from '../components/KwBanner.vue'
import IdCardInput from '../components/IdCardInput.vue'
import StatBar from '../components/StatBar.vue'
import ImportResultDialog from '../components/ImportResultDialog.vue'
import { useUndoDelete } from '../composables/useUndoDelete'

const CATEGORIES = ['视力', '听力', '言语', '肢体', '智力', '精神', '多重']
const LEVELS = ['一级', '二级', '三级', '四级']
const STATUSES = ['持证', '注销', '吊销', '过期']
const SEVERE = ['一级', '二级']
const isSevere = (lv) => SEVERE.includes(lv)

// 国标第二代残疾人证号：18位身份证 + 1位类别码(1-7) + 1位等级码(1-4)
// CATEGORIES/LEVELS 数组下标恰好 = 码值-1，可直接反查。仅新增时用，非破坏式填充。
function parseDisabilityNo() {
  const no = String(form.disabilityNo || '').trim().toUpperCase().replace(/\s/g, '')
  if (no.length < 20) return
  const catCode = Number(no.charAt(18))
  const lvCode = Number(no.charAt(19))
  if (catCode >= 1 && catCode <= CATEGORIES.length) form.disabilityCategory = CATEGORIES[catCode - 1]
  if (lvCode >= 1 && lvCode <= LEVELS.length) form.disabilityLevel = LEVELS[lvCode - 1]
  if (form.idCard && no.slice(0, 18) !== form.idCard.toUpperCase())
    ElMessage.warning('残疾证号内嵌的身份证号与所填身份证号不一致，请核对')
}

// 国标第二代残疾人证号校验：18位身份证(末位可X) + 类别码1-7 + 等级码1-4，共20位。
// 残疾证号为选填，留空跳过；一旦填写即强制校验，不合规返回错误信息。
function validateDisabilityNo() {
  const raw = String(form.disabilityNo || '').trim()
  if (!raw) return null
  const no = raw.toUpperCase().replace(/\s/g, '')
  if (!/^\d{17}[\dXx][1-7][1-4]$/.test(no))
    return '残疾证号格式错误：应为 18位身份证号 + 1位残疾类别码(1-7) + 1位残疾等级码(1-4)，共20位数字'
  if (form.idCard && no.slice(0, 18) !== form.idCard.trim().toUpperCase())
    return '残疾证号内嵌的身份证号与所填身份证号不一致，请核对'
  return null
}

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const summary = ref({})
const groups = ref([])
const query = reactive({ keyword: '', category: '', level: '', status: '', group: '', page: 1, size: 20, sortField: '', sortOrder: '' })
const scheduleSearch = useDebounceFn(() => { query.page = 1; reload() }, 350)

const statItems = computed(() => [
  { label: '在册总人数', value: summary.value.count, icon: 'UserFilled', unit: '人' },
  { label: '持证在册', value: summary.value.validCount, icon: 'Select', unit: '人' },
  { label: '重度(一二级)', value: summary.value.severeCount, icon: 'FirstAidKit', unit: '人' }
])

const formVisible = ref(false)
const blank = () => ({ idCard: '', idCardLocked: false, disabilityNo: '', disabilityCategory: '', disabilityLevel: '', certificateDate: '', validityEnd: '', certifyStatus: '持证', remark: '' })
const form = reactive(blank())

async function reload() {
  loading.value = true
  try {
    const res = await api.searchDisability({ ...query })
    rows.value = res.data || []
    total.value = res.total || 0
    summary.value = res.summary || {}
  } finally { loading.value = false }
}
function reset() { Object.assign(query, { keyword: '', category: '', level: '', status: '', group: '', sortField: '', sortOrder: '', page: 1 }); reload() }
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
  const noErr = validateDisabilityNo()
  if (noErr) { ElMessage.error(noErr); return }
  const payload = { ...form }
  delete payload.idCardLocked
  try {
    if (form.idCardLocked) await api.updateDisability(form.idCard, payload)
    else                   await api.insertDisability(payload)
    ElMessage.success('保存成功'); formVisible.value = false; reload()
  } catch (e) { /* 拦截器已提示 */ }
}

const del = useUndoDelete({
  label: '持证残疾人记录',
  doDelete: (row) => api.deleteDisability(row.idCard),
  restore: (row) => api.insertDisability(row),
  reload
})

function doExport() { api.onExport({ keyword: query.keyword, category: query.category, level: query.level, status: query.status, group: query.group }) }
function doTemplate() { api.onTemplate() }
async function doRecalc() { const res = await api.recalcDisability(); ElMessage.success(res.message || '对账完成'); reload() }
const importDialog = ref(false), importResult = ref(null)
async function doImport(opt) {
  const fd = new FormData(); fd.append('file', opt.file)
  const res = await api.importDisability(fd)
  importResult.value = res
  importDialog.value = true
  reload()
}

const route = useRoute()
const router = useRouter()
const activeKw = ref('')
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
.ml { margin-left: 4px; }
.center-table :deep(.el-table__cell) { text-align: center; }
</style>