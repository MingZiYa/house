<template>
  <div>
    <KwBanner :kw="activeKw" @clear="clearKw" />
    <el-alert class="mb" type="info" :closable="false" show-icon
      title="两项补贴联动规则"
      description="保存/删除后自动联动居民标签：生活补贴正常→「生活补贴」；护理补贴正常→「护理补贴」；含「停发」等关键字则摘标。" />

    <el-card v-if="warnTotal > 0" class="warn-card mb" shadow="never">
      <div class="warn-head">
        <span>⚠ 应享未享待办理 {{ warnTotal }} 人<template v-if="livingProcessingCount + nursingProcessingCount">（其中办理中 {{ livingProcessingCount + nursingProcessingCount }} 人）</template></span>
        <el-radio-group v-model="warnTab" size="small" class="warn-switch">
          <el-radio-button value="living">生活漏办 {{ warnings.livingCount }}（办理中 {{ livingProcessingCount }}）</el-radio-button>
          <el-radio-button value="nursing">护理漏办 {{ warnings.nursingCount }}（办理中 {{ nursingProcessingCount }}）</el-radio-button>
        </el-radio-group>
      </div>
      <el-table :data="warnTab === 'living' ? warnings.living : warnings.nursing" border stripe size="small" max-height="260">
        <el-table-column type="index" label="#" width="50" />
        <el-table-column prop="idCard" label="身份证号" width="180" />
        <el-table-column prop="name" label="姓名" width="90" />
        <el-table-column prop="groupName" label="组别" width="90" />
        <el-table-column prop="disabilityCategory" label="残疾类别" width="100" />
        <el-table-column prop="disabilityLevel" label="残疾等级" width="90" />
        <el-table-column prop="contactPhone" label="联系电话" width="120" />
        <el-table-column label="当前进度" width="96">
          <template #default="{ row }">
            <el-tag v-if="row.curStatus === '办理中'" size="small" type="warning">办理中</el-tag>
            <el-tag v-else-if="row.curStatus === '停发'" size="small" type="info">已停发</el-tag>
            <el-tag v-else size="small" type="danger">未办理</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="96" fixed="right">
          <template #default="{ row }">
            <el-button v-if="row.curStatus === '办理中'" link type="warning" @click="goHandle(row)">催办理</el-button>
            <el-button v-else link type="primary" @click="goHandle(row)">去办理</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-card class="filter-card mb">
      <div class="fbar">
        <el-form :inline="true" class="fbar-filters" @submit.prevent>
          <el-form-item><el-input v-model="query.keyword" placeholder="姓名/身份证" clearable @input="scheduleSearch" @clear="scheduleSearch" @keyup.enter="reload" /></el-form-item>
          <el-form-item>
            <el-select v-model="query.kind" placeholder="补贴类型" clearable style="width:150px" @change="scheduleSearch">
              <el-option v-for="o in KINDS" :key="o.value" :label="o.label" :value="o.value" />
            </el-select>
          </el-form-item>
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
          <el-button type="success" :icon="Plus" v-perm="'biz:add'" @click="openInsert">新增两项补贴</el-button>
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
        <el-table-column prop="groupName" label="组别" width="90" sortable="custom" />
        <el-table-column label="性别" width="62" align="center">
          <template #default="{ row }">{{ sexOf(row.idCard) || '—' }}</template>
        </el-table-column>
        <el-table-column label="年龄" width="62" align="center" :sort-method="(a, b) => (ageOf(a.idCard) || 0) - (ageOf(b.idCard) || 0)">
          <template #default="{ row }">{{ ageOf(row.idCard) || '—' }}</template>
        </el-table-column>
        <el-table-column prop="disabilityCategory" label="残疾类别" width="100" />
        <el-table-column prop="disabilityLevel" label="残疾等级" width="90" />
        <el-table-column prop="livingAmount" label="生活补贴(元/月)" width="210" sortable="custom">
          <template #default="{ row }">
            {{ row.livingAmount ?? '-' }}
            <el-tag v-if="row.livingStatus === '正常'" size="small" type="success" class="ml">正常</el-tag>
            <el-tag v-else-if="row.livingStatus === '办理中'" size="small" type="warning" class="ml">办理中</el-tag>
            <el-tag v-else-if="row.livingStatus" size="small" type="info" class="ml">{{ row.livingStatus }}</el-tag>
            <el-button v-if="row.livingStatus === '办理中'" link type="success" class="ml"
                       @click="quickChangeStatus(row, 'living', '正常')">▶ 发放</el-button>
            <el-button v-else-if="row.livingStatus === '正常'" link type="warning" class="ml"
                       @click="quickChangeStatus(row, 'living', '停发')">⏸ 停发</el-button>
            <el-button v-else-if="row.livingStatus === '停发'" link type="primary" class="ml"
                       @click="quickChangeStatus(row, 'living', '正常')">▶ 恢复</el-button>
          </template>
        </el-table-column>
        <el-table-column prop="livingApprovalDate" label="生活审批" width="115" />
        <el-table-column prop="nursingAmount" label="护理补贴(元/月)" width="210" sortable="custom">
          <template #default="{ row }">
            {{ row.nursingAmount ?? '-' }}
            <el-tag v-if="row.nursingStatus === '正常'" size="small" type="success" class="ml">正常</el-tag>
            <el-tag v-else-if="row.nursingStatus === '办理中'" size="small" type="warning" class="ml">办理中</el-tag>
            <el-tag v-else-if="row.nursingStatus" size="small" type="info" class="ml">{{ row.nursingStatus }}</el-tag>
            <el-button v-if="row.nursingStatus === '办理中'" link type="success" class="ml"
                       @click="quickChangeStatus(row, 'nursing', '正常')">▶ 发放</el-button>
            <el-button v-else-if="row.nursingStatus === '正常'" link type="warning" class="ml"
                       @click="quickChangeStatus(row, 'nursing', '停发')">⏸ 停发</el-button>
            <el-button v-else-if="row.nursingStatus === '停发'" link type="primary" class="ml"
                       @click="quickChangeStatus(row, 'nursing', '正常')">▶ 恢复</el-button>
          </template>
        </el-table-column>
        <el-table-column prop="nursingApprovalDate" label="护理审批" width="115" />
        <el-table-column prop="contactPhone" label="联系电话" min-width="130" />
        <el-table-column prop="remark" label="备注" min-width="140" show-overflow-tooltip />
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

    <el-dialog v-model="formVisible"
               :title="form.idCardLocked && form.householdName ? '编辑两项补贴 · ' + form.householdName
                          : (form.idCardLocked ? '编辑两项补贴' : '新增两项补贴')"
               width="680px">
      <el-form :model="form" label-width="120px">
        <el-form-item label="身份证号" required>
          <div class="idcard-line">
            <IdCardInput v-model="form.idCard" :disabled="form.idCardLocked" style="max-width: 280px"
                         placeholder="编辑时不可改；输满 18 位自动带出持证信息"
                         :guard="!form.idCardLocked" guard-label="两项补贴" @dead="formVisible = false" />
            <el-input class="who-input" :model-value="form.householdName" readonly
                      :placeholder="form.idCard ? '居民表未找到该身份证' : '输入身份证后自动带出'" />
          </div>
        </el-form-item>
        <el-row :gutter="8">
          <el-col :span="12"><el-form-item label="残疾证号"><el-input v-model="form.disabilityNo" readonly placeholder="自动带自持证名单" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="残疾类别">
            <el-input :model-value="form.disabilityCategory" readonly placeholder="自动带自持证名单" />
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="残疾等级">
            <el-input :model-value="form.disabilityLevel" readonly placeholder="自动带自持证名单" />
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="发放周期">
            <el-select v-model="form.paymentCycle" clearable><el-option v-for="o in CYCLES" :key="o" :label="o" :value="o" /></el-select>
          </el-form-item></el-col>

          <el-col :span="12"><el-form-item label="生活补贴标准"><el-input-number v-model="form.livingAmount" :min="0" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="生活补贴状态">
            <el-select v-model="form.livingStatus" clearable placeholder="不享受请留空"><el-option v-for="o in STATUSES" :key="o" :label="o" :value="o" /></el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="护理补贴标准"><el-input-number v-model="form.nursingAmount" :min="0" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="护理补贴状态">
            <el-select v-model="form.nursingStatus" clearable placeholder="不享受请留空"><el-option v-for="o in STATUSES" :key="o" :label="o" :value="o" /></el-select>
          </el-form-item></el-col>

          <el-col :span="12"><el-form-item label="生活审批日期">
            <el-date-picker v-model="form.livingApprovalDate" type="date" value-format="YYYY-MM-DD" style="width:100%" />
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="生活停发日期">
            <el-date-picker v-model="form.livingEndDate" type="date" value-format="YYYY-MM-DD" style="width:100%" />
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="护理审批日期">
            <el-date-picker v-model="form.nursingApprovalDate" type="date" value-format="YYYY-MM-DD" style="width:100%" />
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="护理停发日期">
            <el-date-picker v-model="form.nursingEndDate" type="date" value-format="YYYY-MM-DD" style="width:100%" />
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="银行账号"><el-input v-model="form.bankAccount" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="开户银行"><el-input v-model="form.bankName" /></el-form-item></el-col>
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
import { ElMessage, ElMessageBox } from 'element-plus'
import * as api from '../api/subsidy'
import { getOptions } from '../api/household'
import { getDisability } from '../api/disability'
import { useDebounceFn } from '../composables/useDebounce'
import KwBanner from '../components/KwBanner.vue'
import StatBar from '../components/StatBar.vue'
import IdCardInput from '../components/IdCardInput.vue'
import ImportResultDialog from '../components/ImportResultDialog.vue'
import { useUndoDelete } from '../composables/useUndoDelete'

const CATEGORIES = ['视力', '听力', '言语', '肢体', '智力', '精神', '多重']
const LEVELS = ['一级', '二级', '三级', '四级']
const STATUSES = ['办理中', '正常', '停发']
const CYCLES = ['按月', '按季', '按年']
// 补贴类型筛选：value 是给后端 Find_Where 的码，label 才是给人看的。
// living/nursing 为「包含式」（含同时享受两项者），与统计卡 livingCount/nursingCount 同口径；both 取交集。
const KINDS = [
  { value: 'living',  label: '生活补贴' },
  { value: 'nursing', label: '护理补贴' },
  { value: 'both',    label: '两项补贴(双向)' },
]

// 两项补贴默认标准（元/月）：新增时预填，可手工改；标准调价只改这里
const LIVING_STANDARD = 110
const NURSING_STANDARD = 110

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const summary = ref({})
const groups = ref([])
const query = reactive({ keyword: '', category: '', level: '', group: '', kind: '', page: 1, size: 20, sortField: '', sortOrder: '' })
const scheduleSearch = useDebounceFn(() => { query.page = 1; reload() }, 350)

const warnings = reactive({ living: [], nursing: [], livingCount: 0, nursingCount: 0 })
const warnTab = ref('living')
const warnTotal = computed(() => warnings.livingCount + warnings.nursingCount)
// 「办理中」仍计入待办（待遇尚未发放），只是单独计数，让经办人一眼分清「没办」和「办到一半」
const livingProcessingCount = computed(() => warnings.living.filter((r) => r.curStatus === '办理中').length)
const nursingProcessingCount = computed(() => warnings.nursing.filter((r) => r.curStatus === '办理中').length)
async function loadWarnings() {
  try {
    const res = await api.getWarnings()
    if (res && res.success) {
      warnings.living = res.living || []
      warnings.nursing = res.nursing || []
      warnings.livingCount = res.livingCount || 0
      warnings.nursingCount = res.nursingCount || 0
    }
  } catch { /* 忽略预警加载失败 */ }
}

async function goHandle(row) {
  const isLiving = warnTab.value === 'living'
  const res = await api.searchSubsidy({ keyword: row.idCard, size: 1 })
  const hit = (res.data || []).find((r) => r.idCard === row.idCard)
  if (hit) {
    openEdit(hit)
    if (!(isLiving ? hit.livingStatus : hit.nursingStatus)) {
      if (isLiving) form.livingStatus = '办理中'
      else          form.nursingStatus = '办理中'
      ElMessage.info(`已将${isLiving ? '生活' : '护理'}补贴置为「办理中」，保存后点列表上的「▶ 发放」`)
    }
  } else {
    openInsert()
    form.idCard = row.idCard
    form.disabilityCategory = row.disabilityCategory || ''
    form.disabilityLevel = row.disabilityLevel || ''
    if (isLiving) form.livingStatus = '办理中'
    else          form.nursingStatus = '办理中'
    pullDisability(row.idCard)
  }
}

// 六张卡正好占满 StatBar 的 24 栏（colSpan = floor(24/6) = 4），五张会空出右侧一格。
// 数字全部来自 summaryByConditions，会随上方筛选条件一起变；口径写在 hint 里，鼠标悬停可见。
const statItems = computed(() => {
  const s = summary.value || {}
  // 未享受 = 台账在册行数 - 至少享有一条线的人数。两条线都停发的人仍占一行记录，需要单列而不是混进补贴人数。
  const idle = Math.max(0, (s.count || 0) - (s.enjoyCount || 0))
  // 点卡即筛，再点一次取消（toggle）。只挂在与筛选下拉 KINDS 一一对应的三张卡上，
  // 「补贴人数」「未享受」后端没有对应档位，给了 onClick 就会筛出与数字不符的结果。
  const pick = (kind, label) => ({
    hint: `点击只看${label} · 再点一次取消`,
    active: query.kind === kind,
    onClick: () => { query.kind = query.kind === kind ? '' : kind; query.page = 1; reload() },
  })
  return [
    { label: '补贴人数', value: s.enjoyCount, icon: '♿', unit: '人',
      hint: '至少享受生活补贴或护理补贴其中一项的人数，不含两条线均已停发者' },
    { label: '两项补贴人数', value: s.bothCount, icon: '🤲', unit: '人',
      hint: '同时享受生活补贴与护理补贴（双向享受）的人数', ...pick('both', '双向享受') },
    { label: '生活补贴在册', value: s.livingCount, icon: '💵', unit: '人',
      hint: '生活补贴状态为「正常」的人数，含同时享受两项者', ...pick('living', '生活补贴') },
    { label: '护理补贴在册', value: s.nursingCount, icon: '🩺', unit: '人',
      hint: '护理补贴状态为「正常」的人数，含同时享受两项者', ...pick('nursing', '护理补贴') },
    { label: '未享受', value: idle, icon: '📁', unit: '人',
      hint: '台账里有记录、但两条补贴线都不是「正常」（办理中或已停发）的人数' },
    { label: '月补贴合计', value: s.monthlyTotal, icon: '💰', unit: '元',
      hint: '当前筛选范围内所有正常发放的生活补贴标准 + 护理补贴标准之和' },
  ]
})

const formVisible = ref(false)
const blank = () => ({
  idCard: '', idCardLocked: false, householdName: '',
  disabilityNo: '', disabilityCategory: '', disabilityLevel: '',
  livingAmount: LIVING_STANDARD, livingStatus: '', livingApprovalDate: '', livingEndDate: '',
  nursingAmount: NURSING_STANDARD, nursingStatus: '', nursingApprovalDate: '', nursingEndDate: '',
  bankAccount: '', bankName: '', paymentCycle: '', remark: ''
})
const form = reactive(blank())

async function reload() {
  loading.value = true
  try {
    const res = await api.searchSubsidy({ ...query })
    rows.value = res.data || []
    total.value = res.total || 0
    summary.value = res.summary || {}
  } finally { loading.value = false }
  loadWarnings()
}
function reset() { Object.assign(query, { keyword: '', category: '', level: '', group: '', kind: '', sortField: '', sortOrder: '', page: 1 }); reload() }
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
  pullDisability(row.idCard)
  formVisible.value = true
}

// 残疾事实以「持证名单」为权威：按身份证带出证号/类别/等级，只读展示，避免两处数据打架
async function pullDisability(idCard) {
  if (!idCard) return
  try {
    const res = await getDisability(idCard)
    if (res && res.success && res.data) {
      form.disabilityNo = res.data.disabilityNo || ''
      form.disabilityCategory = res.data.disabilityCategory || ''
      form.disabilityLevel = res.data.disabilityLevel || ''
      // 持证名单也 join 居民表带姓名，列表行缺失时（新增场景）靠它补上
      if (res.data.householdName) form.householdName = res.data.householdName
    } else {
      form.disabilityNo = ''; form.disabilityCategory = ''; form.disabilityLevel = ''
      // ★ 刻意不清 householdName：编辑态它是从列表行带出的权威值，
      //   而不在持证名单里的补贴对象走的就是这个分支，清了姓名就重新变回"不知道在编辑谁"。
    }
  } catch (e) { /* 忽略：无名单记录时留空 */ }
}
function onIdCardBlur() { if (!form.idCardLocked) pullDisability(form.idCard) }

// 身份证输满 18 位即带出持证信息（失焦触发的 @blur 已由 watch 取代：IdCardInput 不转发 blur）
watch(() => form.idCard, (v) => { if (String(v || '').length === 18) onIdCardBlur() })

async function save() {
  if (!form.idCard) { ElMessage.warning('请填写身份证号'); return }
  const payload = { ...form }
  delete payload.idCardLocked
  try {
    if (form.idCardLocked) await api.updateSubsidy(form.idCard, payload)
    else                   await api.insertSubsidy(payload)
    ElMessage.success('保存成功'); formVisible.value = false; reload()
  } catch (e) { /* 拦截器已提示 */ }
}

/**
 * 两条线独立快捷变更。prefix 取 'living' | 'nursing'，靠拼接凑字段名：
 *   prefix+'Status' → livingStatus / nursingStatus；ApprovalDate / EndDate 同理。
 * ★ 补丁里只带要改的那条线 + 日期，另一条线不传（后端 update 已改为回库重读，不会误摘标）。
 */
async function quickChangeStatus(row, prefix, target) {
  const cn = prefix === 'living' ? '生活补贴' : '护理补贴'
  const cur = row[prefix + 'Status']
  const act = target === '正常' ? (cur === '办理中' ? '发放' : '恢复') : '停发'
  const tip = target === '正常'
    ? `${cur} → 正常，挂「${cn}」居民标签`
    : `正常 → 停发，摘「${cn}」居民标签`
  try {
    await ElMessageBox.confirm(`将 ${row.householdName || '该居民'} 的${cn}「${act}」？\n${tip}`, '快速' + act)
  } catch { return }
  try {
    const today = new Date().toISOString().slice(0, 10)
    const patch = { idCard: row.idCard }
    patch[prefix + 'Status'] = target
    if (target === '正常') { if (!row[prefix + 'ApprovalDate']) patch[prefix + 'ApprovalDate'] = today }
    else patch[prefix + 'EndDate'] = today
    const res = await api.updateSubsidy(row.idCard, patch)
    if (res && res.success === false) return ElMessage.error(res.message || '操作失败')
    ElMessage.success(`${cn}已${act}，标签同步完成`)
    reload()
  } catch { /* 拦截器已提示 */ }
}

const del = useUndoDelete({
  label: '两项补贴记录',
  doDelete: (row) => api.deleteSubsidy(row.idCard),
  restore: (row) => api.insertSubsidy(row),
  reload
})

function doExport() { api.onExport({ keyword: query.keyword, category: query.category, level: query.level, group: query.group, kind: query.kind }) }
function doTemplate() { api.onTemplate() }
async function doRecalc() { const res = await api.recalcSubsidy(); ElMessage.success(res.message || '对账完成'); reload() }
async function doImport(opt) {
  const fd = new FormData(); fd.append('file', opt.file)
  const res = await api.importSubsidy(fd)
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
.ml { margin-left: 4px; }
.center-table :deep(.el-table__cell) { text-align: center; }
.idcard-line { display: flex; align-items: center; gap: 8px; }
.who-input { flex: 0 0 150px; }
.who-input :deep(input) { color: var(--primary-dark, #4338ca); font-weight: 600; }
.warn-card { border-color: #fca5a5; background: #fef2f2; }
.warn-head { color: #b91c1c; font-weight: 600; margin-bottom: 8px; display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.warn-switch { margin-left: auto; }
</style>