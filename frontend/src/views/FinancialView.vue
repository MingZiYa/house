<template>
  <div>
    <el-card class="filter-card mb">
      <div class="fbar">
        <el-form :inline="true" class="fbar-filters" @submit.prevent>
          <el-form-item><el-input v-model="query.keyword" placeholder="姓名/身份证/账号" clearable @input="scheduleSearch" @clear="scheduleSearch" @keyup.enter="reload" /></el-form-item>
          <el-form-item><el-input v-model="query.bank" placeholder="银行名称" clearable style="width:150px" @input="scheduleSearch" @clear="scheduleSearch" @keyup.enter="reload" /></el-form-item>
          <el-form-item>
            <el-select v-model="query.type" placeholder="账户类型" clearable style="width:130px" @change="scheduleSearch">
              <el-option v-for="o in ACCOUNT_TYPES" :key="o" :label="o" :value="o" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-select v-model="query.status" placeholder="账户状态" clearable style="width:120px" @change="scheduleSearch">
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
          <el-button type="success" :icon="Plus" v-perm="'biz:add'" @click="openInsert()">新增账户</el-button>
          <el-button :icon="Download" v-perm="'sys:export'" @click="onExport">导出</el-button>
          <el-button :icon="Document" @click="onTemplate">模板</el-button>
          <el-upload v-perm="'sys:import'" :show-file-list="false" :http-request="doImport" accept=".xlsx,.xls"><el-button :icon="Upload">导入</el-button></el-upload>
        </div>
      </div>
    </el-card>

    <StatBar :items="statItems" />

    <div v-loading="loading">
      <el-empty v-if="!persons.length" description="暂无金融账户数据" />
      <el-card v-for="p in persons" :key="p.idCard" class="person-card">
        <div class="person-head">
          <div>
            <b>{{ p.name || '（未匹配居民）' }}</b>
            <span class="cid">{{ p.idCard }}</span>
            <el-tag v-if="p.groupName" size="small" type="info" class="ml">组别 · {{ p.groupName }}</el-tag>
          </div>
          <div class="person-meta">
            <span>账户数 {{ p.accounts.length }}</span>
            <span>余额合计 {{ sumBalance(p.accounts) }}</span>
            <el-button link type="primary" :icon="Plus" v-perm="'biz:add'" @click="openInsert(p)">为该居民加账户</el-button>
          </div>
        </div>
        <el-table :data="p.accounts" border size="small" @sort-change="onSortChange">
          <el-table-column label="序号" :width="isMobile ? 52 : 70">
            <template #default="{ row }">{{ row._no }}</template>
          </el-table-column>
          <el-table-column prop="bankName" label="银行" :width="isMobile ? 92 : 130" />
          <el-table-column v-if="!isMobile" prop="groupName" label="组别" width="90" sortable="custom" />
          <el-table-column prop="bankAccount" label="账号" :width="isMobile ? 150 : 200" />
          <el-table-column v-if="!isMobile" prop="accountType" label="账户类型" width="110" />
          <el-table-column prop="accountStatus" label="状态" :width="isMobile ? 76 : 90">
            <template #default="{ row }">
              <el-tag size="small" :type="statusTag(row.accountStatus)">{{ row.accountStatus || '—' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="balance" label="余额" :width="isMobile ? 104 : 120" />
          <el-table-column v-if="!isMobile" prop="monthlyIncome" label="月收入" width="100" />
          <el-table-column v-if="!isMobile" prop="monthlyExpense" label="月支出" width="100" />
          <el-table-column v-if="!isMobile" prop="subsidyType" label="补贴类型" width="100" />
          <el-table-column v-if="!isMobile" prop="subsidyAmount" label="补贴金额" width="100" />
          <el-table-column label="操作" :min-width="isMobile ? 120 : 130" :fixed="isMobile ? false : 'right'">
            <template #default="{ row }">
              <el-button link type="primary" v-perm="'biz:edit'" @click="openEdit(row)">编辑</el-button>
              <el-button link type="danger" v-perm="'biz:del'" @click="del(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-card>

      <el-pagination class="pager" layout="total, sizes, prev, pager, next, jumper"
        :total="total" v-model:current-page="query.page" v-model:page-size="query.size"
        :page-sizes="[20,50,100]" @current-change="reload" @size-change="reload" />
    </div>

    <el-dialog v-model="formVisible" :title="form.id ? '编辑账户' : '新增账户'" width="720px">
      <el-form :model="form" label-width="110px">
        <el-row :gutter="8">
          <el-col :span="12"><el-form-item label="身份证号" required>
            <IdCardInput v-model="form.idCard" placeholder="关联居民身份证号" style="max-width: 280px" />
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="账户类型">
            <el-select v-model="form.accountType" clearable><el-option v-for="o in ACCOUNT_TYPES" :key="o" :label="o" :value="o" /></el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="银行名称"><el-input v-model="form.bankName" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="银行账号"><el-input v-model="form.bankAccount" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="账户状态">
            <el-select v-model="form.accountStatus"><el-option v-for="o in STATUSES" :key="o" :label="o" :value="o" /></el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="卡类型">
            <el-select v-model="form.cardType" clearable><el-option v-for="o in CARD_TYPES" :key="o" :label="o" :value="o" /></el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="账户余额"><el-input-number v-model="form.balance" :min="0" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="月收入"><el-input-number v-model="form.monthlyIncome" :min="0" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="月支出"><el-input-number v-model="form.monthlyExpense" :min="0" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="开户日期">
            <el-date-picker v-model="form.openDate" type="date" value-format="YYYY-MM-DD" style="width:100%" />
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="开户支行"><el-input v-model="form.openBranch" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="补贴类型">
            <el-select v-model="form.subsidyType" clearable><el-option v-for="o in SUBSIDY_TYPES" :key="o" :label="o" :value="o" /></el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="补贴金额"><el-input-number v-model="form.subsidyAmount" :min="0" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="补贴发放日期">
            <el-date-picker v-model="form.subsidyDate" type="date" value-format="YYYY-MM-DD" style="width:100%" />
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
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import * as api from '../api/financial'
import { getOptions } from '../api/household'
import { download } from '../api/http'
import { useDebounceFn } from '../composables/useDebounce'
import StatBar from '../components/StatBar.vue'
import IdCardInput from '../components/IdCardInput.vue'
import ImportResultDialog from '../components/ImportResultDialog.vue'
import { useIsMobile } from '../composables/useMedia'
import { useUndoDelete } from '../composables/useUndoDelete'

const isMobile = useIsMobile()

const ACCOUNT_TYPES = ['存折', '银行卡', '社保卡']
const STATUSES = ['正常', '冻结', '注销']
const CARD_TYPES = ['扶贫折', '借记卡', '信用卡', '存折']
const SUBSIDY_TYPES = ['低保金', '养老金', '其他']

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const summary = ref({})
const groups = ref([])
const importDialog = ref(false), importResult = ref(null)
const query = reactive({ keyword: '', bank: '', type: '', status: '', group: '', page: 1, size: 20, sortField: '', sortOrder: '' })
const scheduleSearch = useDebounceFn(() => { query.page = 1; reload() }, 350)

const statItems = computed(() => [
  { label: '账户数', value: summary.value.count, icon: '💳', unit: '个' },
  { label: '涉及人数', value: summary.value.personCount, icon: '👥', unit: '人' },
  { label: '余额合计', value: summary.value.balanceTotal, icon: '🏦', unit: '元' },
  { label: '补贴合计', value: summary.value.subsidyTotal, icon: '🎁', unit: '元' }
])

// 扁平账户行 -> 按身份证号聚合成「居民 + 多账户子表」；_no 为跨页连续账户序号
const persons = computed(() => {
  const map = new Map()
  const base = (query.page - 1) * query.size
  rows.value.forEach((r, i) => {
    r._no = base + i + 1
    const key = r.idCard || '（无身份证）'
    if (!map.has(key)) map.set(key, { idCard: r.idCard, name: r.householdName, groupName: r.groupName, accounts: [] })
    map.get(key).accounts.push(r)
  })
  return [...map.values()]
})
function sumBalance(list) {
  return list.reduce((s, a) => s + (Number(a.balance) || 0), 0)
}
function statusTag(st) {
  return st === '正常' ? 'success' : st === '冻结' ? 'warning' : st === '注销' ? 'info' : ''
}
function onSortChange({ prop, order }) {
  query.sortField = order ? prop : ''
  query.sortOrder = order === 'ascending' ? 'asc' : order === 'descending' ? 'desc' : ''
  reload()
}

async function reload() {
  loading.value = true
  try {
    const res = await api.searchFinancial({ ...query })
    rows.value = res.data || []
    total.value = res.total || 0
    summary.value = res.summary || {}
  } finally { loading.value = false }
}
function reset() { Object.assign(query, { keyword: '', bank: '', type: '', status: '', group: '', sortField: '', sortOrder: '', page: 1 }); reload() }
function onExport() { download('/api/financial/export', { keyword: query.keyword, bank: query.bank, type: query.type, status: query.status, group: query.group }) }
function onTemplate() { download('/api/financial/template') }

// ===== 新增/编辑（按 id 定位；新增可传入所属居民带出身份证）=====
const formVisible = ref(false)
const blank = () => ({ id: null, idCard: '', accountType: '', bankName: '', bankAccount: '', accountStatus: '正常', cardType: '', balance: null, monthlyIncome: null, monthlyExpense: null, openDate: '', openBranch: '', subsidyType: '', subsidyAmount: null, subsidyDate: '', remark: '' })
const form = reactive(blank())

function openInsert(person) {
  Object.assign(form, blank())
  if (person && person.idCard) form.idCard = person.idCard
  formVisible.value = true
}
function openEdit(row) {
  Object.assign(form, blank())
  Object.keys(form).forEach((k) => { if (row[k] !== undefined) form[k] = row[k] })
  form.id = row.id
  formVisible.value = true
}

async function save() {
  const payload = { ...form }
  if (!payload.id) delete payload.id
  try {
    if (payload.id) await api.updateFinancial(payload.id, payload)
    else            await api.insertFinancial(payload)
    ElMessage.success('保存成功')
    formVisible.value = false
    reload()
  } catch (e) { /* 拦截器已提示 */ }
}

const del = useUndoDelete({
  label: '账户',
  doDelete: (row) => api.deleteFinancial(row.id),
  restore: (row) => api.insertFinancial(row),
  reload
})

async function doImport({ file }) {
  const fd = new FormData(); fd.append('file', file)
  const res = await api.importFinancial(fd)
  importResult.value = res; importDialog.value = true
  reload()
}

onMounted(() => { getOptions().then((o) => { groups.value = o.groups || [] }).catch(() => {}); reload() })

</script>

<style scoped>
.mb { margin-bottom: 12px; }
.pager { margin-top: 12px; justify-content: flex-end; }
.ml { margin-left: 10px; }
.person-card { margin-bottom: 14px; }
.person-head { display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; margin-bottom: 10px; }
.person-head .cid { color: #888; font-size: 13px; margin-left: 12px; }
.person-meta { color: #555; display: flex; gap: 14px; align-items: center; }
</style>