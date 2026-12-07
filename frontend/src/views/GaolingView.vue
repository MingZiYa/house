<template>
  <div>
    <KwBanner :kw="activeKw" @clear="clearKw" />

    <el-card v-if="upcoming80.length" class="warn-card mb">
      <el-alert
        :title="`${overdueCount} 位居民已超 80 岁但尚未办理高龄补贴${soonCount ? '，另有 ' + soonCount + ' 位即将满 80' : ''}`"
        type="warning" show-icon :closable="false" />
      <el-table :data="upcoming80" border size="small" style="margin-top: 10px" max-height="280">
        <el-table-column prop="name" label="姓名" width="90" />
        <el-table-column prop="idCard" label="身份证号" width="180" />
        <el-table-column prop="groupName" label="组别" width="100" />
        <el-table-column prop="phone" label="联系电话" width="130" />
        <el-table-column prop="birthDate" label="出生日期" width="120" />
        <el-table-column label="当前年龄" width="100">
          <template #default="{ row }"><strong>{{ row.currentAge }}</strong> 岁</template>
        </el-table-column>
        <el-table-column prop="turn80Date" label="满80日期" width="120" />
        <el-table-column label="状态" width="150">
          <template #default="{ row }">
            <el-tag v-if="row.daysLater < 0" type="danger" size="small">已逾期 {{ -row.daysLater }} 天</el-tag>
            <el-tag v-else-if="row.daysLater <= 30" type="danger" size="small">即将满80（{{ row.daysLater }} 天）</el-tag>
            <el-tag v-else type="warning" size="small">即将满80（{{ row.daysLater }} 天）</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="90">
          <template #default="{ row }">
            <el-button link type="primary" @click="goHandle80(row)">去办理</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-card class="filter-card mb">
      <div class="fbar">
        <el-form :inline="true" class="fbar-filters" @submit.prevent>
          <el-form-item><el-input v-model="query.keyword" placeholder="姓名/身份证" clearable @input="scheduleSearch" @clear="scheduleSearch" @keyup.enter="reload" /></el-form-item>
          <el-form-item>
            <el-select v-model="query.category" placeholder="年龄类别" clearable style="width:140px" @change="scheduleSearch">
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
          <el-button type="success" :icon="Plus" v-perm="'biz:add'" @click="openInsert">新增高龄补贴</el-button>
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
        <el-table-column label="性别" width="62" align="center">
          <template #default="{ row }">{{ sexOf(row.idCard) || '—' }}</template>
        </el-table-column>
        <el-table-column prop="age" label="年龄" width="80" sortable="custom">
          <template #default="{ row }">{{ ageNum(row.idCard) ?? row.age ?? '—' }}</template>
        </el-table-column>
        <el-table-column prop="ageCategory" label="年龄类别" width="120">
          <template #default="{ row }">{{ categoryOf(ageNum(row.idCard)) || row.ageCategory || '—' }}</template>
        </el-table-column>
        <el-table-column prop="gaolingStatus" label="状态" width="90" />
        <el-table-column prop="monthlyAmount" label="月补贴" width="110" sortable="custom" />
        <el-table-column prop="contactPhone" label="联系电话" min-width="130" />
        <el-table-column prop="approvalDate" label="审批日期" width="120" />
        <el-table-column prop="endDate" label="停发日期" width="120">
          <template #default="{ row }">{{ row.endDate || '—' }}</template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip />
        <el-table-column label="操作" width="260" fixed="right">
          <template #default="{ row }">
            <el-button v-if="row.gaolingStatus === '办理中'" link type="success"
                       @click="quickChangeStatus(row, '正常')">发放</el-button>
            <el-button v-else-if="row.gaolingStatus === '正常'" link type="warning"
                       @click="quickChangeStatus(row, '停发')">停发</el-button>
            <el-button v-else link type="primary"
                       @click="quickChangeStatus(row, '正常')">恢复</el-button>
            <el-button link type="primary" @click="onPreviewApplication(row)">预览</el-button>
            <el-button link type="info" @click="onDownloadApplication(row)">申领表</el-button>
            <el-button link type="primary" v-perm="'biz:edit'" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" v-perm="'biz:del'" @click="del(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination class="pager" layout="total, sizes, prev, pager, next, jumper"
        :total="total" v-model:current-page="query.page" v-model:page-size="query.size"
        :page-sizes="[10,20,50,100]" @current-change="reload" @size-change="reload" />
    </el-card>

    <el-dialog v-model="formVisible" :title="form.idCardLocked ? '编辑高龄补贴' : '新增高龄补贴'" width="680px">
      <el-form :model="form" label-width="120px">
        <el-form-item label="身份证号" required :for="false">
          <IdCardInput v-model="form.idCard" :disabled="form.idCardLocked" style="max-width: 280px"
                       :guard="!form.idCardLocked" guard-label="高龄补贴" @dead="formVisible = false" />
        </el-form-item>
        <el-row :gutter="8">
          <el-col :span="12"><el-form-item label="出生日期">
            <el-input :model-value="form.birthDate" disabled placeholder="按身份证自动推算" />
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="年龄">
            <el-input :model-value="form.age" disabled placeholder="按身份证自动推算" />
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="年龄类别" :for="false">
            <el-select v-model="form.ageCategory" clearable>
              <el-option v-for="o in CATEGORIES" :key="o" :label="o" :value="o" />
            </el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="补贴状态" :for="false">
            <el-select v-model="form.gaolingStatus"><el-option v-for="o in STATUSES" :key="o" :label="o" :value="o" /></el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="月补贴"><el-input-number v-model="form.monthlyAmount" :min="0" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="发放周期" :for="false">
            <el-select v-model="form.paymentCycle" clearable><el-option v-for="o in CYCLES" :key="o" :label="o" :value="o" /></el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="审批日期" :for="false">
            <el-date-picker v-model="form.approvalDate" type="date" value-format="YYYY-MM-DD" style="width:100%" />
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="停发日期" :for="false">
            <el-date-picker v-model="form.endDate" type="date" value-format="YYYY-MM-DD" style="width:100%" />
          </el-form-item></el-col>
          <el-col v-if="finAccounts.length" :span="24">
            <el-form-item label="选择银行账户" :for="false">
              <el-select v-model="selectedAccountId" placeholder="从金融表获取" filterable
                         style="width:100%" @change="pickAccount">
                <el-option v-for="a in finAccounts" :key="a.bankAccount"
                           :value="a.bankAccount"
                           :label="`${acctKind(a)} · ${a.bankName || ''} · ${maskAcct(a.bankAccount)}${acctUsable(a) ? '' : '（' + (a.accountStatus || '状态异常') + '）'}`" />
              </el-select>
              <div v-if="finAccounts.length > 1" class="field-tip">
                该居民有 {{ finAccounts.length }} 个账户，已按社保卡 → 借记卡 → 存折排序，请选一个用于发放补贴
              </div>
              <div v-else-if="autoFilledAcct" class="field-tip">已自动选用金融表中唯一的银行账户</div>
              <div v-else class="field-tip">唯一账户状态异常或为信用卡，未自动选用，请手工确认账号</div>
            </el-form-item>
          </el-col>
          <el-col v-if="form.accountType" :span="12"><el-form-item label="账户/卡类型">
            <el-input :model-value="form.accountType" disabled />
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="银行账号"><el-input v-model="form.bankAccount" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="开户银行"><el-input v-model="form.bankName" /></el-form-item></el-col>
          <el-col v-if="familyCandidates.length" :span="24">
            <el-form-item label="家庭成员联系人" :for="false">
              <el-select
                v-if="form.idCard"
                v-model="familyPickKey"
                placeholder="同户亲属（自动匹配）"
                clearable filterable allow-create
                default-first-option style="width:100%"
                @change="pickFamily">
                <el-option
                  v-for="m in familyCandidates"
                  :key="m.idCard || m.name"
                  :label="`${m.name}（${m.relation || '关系未填'}）${m.group ? ' · ' + m.group : ''}${m.age ? ' · ' + m.age + '岁' : ''}${m._src ? ' · ' + m._src : ''}`"
                  :value="m.name" />
              </el-select>
              <div class="field-tip">同户共 {{ familyCandidates.length }} 人，下拉可直接选，也可手动填写</div>
            </el-form-item>
          </el-col>
          <el-col :span="12"><el-form-item label="成员姓名"><el-input v-model="form.familyMemberName" placeholder="申领表联系人" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="与申请人关系"><el-input v-model="form.familyMemberRelation" placeholder="如：儿子 / 女儿 / 配偶" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="健康状况"><el-input v-model="form.healthStatus" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="居住状况"><el-input v-model="form.livingStatus" /></el-form-item></el-col>
          <el-col :span="24"><el-form-item label="家庭住址"><el-input v-model="form.address" /></el-form-item></el-col>
        </el-row>
        <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="tierVisible" title="补贴档位核对提醒" width="720px">
      <el-alert type="warning" :closable="false" show-icon
        title="以下在册人员的月补贴与当前年龄档位标准不一致"
        description="多为跨档（如满 90 岁从 80-89岁 升到 90-99岁）后金额漏调。请逐人核实后点「去调整」修改月补贴；若档位标准本身有变，需更新后端 TIER_STANDARD 常量。" />
      <el-table :data="tierList" border size="small" style="margin-top:10px" max-height="360">
        <el-table-column prop="name" label="姓名" width="90" />
        <el-table-column prop="groupName" label="组别" width="100" />
        <el-table-column prop="age" label="年龄" width="70" />
        <el-table-column prop="ageCategory" label="当前档位" width="110" />
        <el-table-column label="现行月补贴" width="110">
          <template #default="{ row }"><span style="color:#dc2626;font-weight:600">{{ row.monthlyAmount ?? '未填' }}</span></template>
        </el-table-column>
        <el-table-column label="档位标准" width="100">
          <template #default="{ row }">{{ row.standardAmount }} 元</template>
        </el-table-column>
        <el-table-column label="操作" width="90">
          <template #default="{ row }"><el-button link type="primary" @click="gotoFixTier(row)">去调整</el-button></template>
        </el-table-column>
      </el-table>
      <template #footer><el-button type="primary" @click="tierVisible = false">知道了</el-button></template>
    </el-dialog>
    <ImportResultDialog v-model:visible="importDialog" :result="importResult" @reload="reload" />

    <!-- 申领表预览弹窗：后端 buildApplicationData 返回的 JSON 直接拼 -->
    <el-dialog v-model="previewVisible" :title="`申领表预览 · ${previewRow?.name || ''}`" width="960px" top="5vh" class="preview-dialog">
      <div v-if="previewLoading" class="preview-loading">
        <el-icon class="is-loading" :size="28"><Loading /></el-icon>
        <span>正在生成并渲染申领表...</span>
      </div>
      <div v-else-if="previewError" class="preview-error">
        <el-icon :size="28" color="#dc2626"><WarningFilled /></el-icon>
        <div>{{ previewError }}</div>
      </div>
      <div v-else ref="docRef" class="preview-docx"></div>
      <template #footer>
        <el-button @click="previewVisible = false">关闭</el-button>
        <el-button type="primary" @click="onDownloadApplication(previewRow)">📄 下载 Word</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted, watch, nextTick } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Loading, WarningFilled } from '@element-plus/icons-vue'
import * as api from '../api/gaoling'
import { getOptions } from '../api/household'
import { download } from '../api/http'
import { getToken } from '../utils/token'
import { renderAsync } from 'docx-preview'
import { useDebounceFn } from '../composables/useDebounce'
import KwBanner from '../components/KwBanner.vue'
import IdCardInput from '../components/IdCardInput.vue'
import StatBar from '../components/StatBar.vue'
import ImportResultDialog from '../components/ImportResultDialog.vue'
import { useUndoDelete } from '../composables/useUndoDelete'
import { ageNum, birthOfIdCard } from '../utils/idCard'

const CATEGORIES = ['80-89岁', '90-99岁', '100岁以上']
const STATUSES = ['办理中', '正常', '停发']
const CYCLES = ['按月', '按季', '按年']

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const summary = ref({})
const groups = ref([])
const query = reactive({ keyword: '', category: '', status: '', group: '', page: 1, size: 20, sortField: '', sortOrder: '' })
const scheduleSearch = useDebounceFn(() => { query.page = 1; reload() }, 350)

const statItems = computed(() => {
  const s = summary.value || {}
  return [
    { label: '高龄人数', value: s.activeCount, icon: '🧓', unit: '人', hint: '仅统计正常发放，不含办理中、停发' },
    { label: '80-89岁', value: (s.over80 || 0) - (s.over90 || 0), icon: '🧓', unit: '人', hint: '仅统计正常发放人员' },
    { label: '90岁以上', value: s.over90, icon: '🎂', unit: '人', hint: '含100岁以上，仅统计正常发放人员' },
    { label: '办理中', value: s.processingCount, icon: '📝', unit: '人', hint: '审批流程未完成，未享受待遇，不计入高龄人数' },
    { label: '停发', value: s.stoppedCount, icon: '⏸', unit: '人', hint: '待遇已终止，不计入高龄人数' },
    { label: '月补贴合计', value: s.monthlyTotal, icon: '💵', unit: '元', hint: '仅统计正常发放人员' }
  ]
})

const formVisible = ref(false)
const blank = () => ({
  idCard: '', idCardLocked: false, birthDate: '', age: null, ageCategory: '',
  gaolingStatus: '办理中',
  monthlyAmount: 80,
  paymentCycle: '按月', approvalDate: '', endDate: '',
  bankAccount: '', bankName: '', accountType: '',
  healthStatus: '', livingStatus: '', address: '', remark: '',
  familyMemberName: '', familyMemberRelation: '', familyMemberIdCard: ''
})
const form = reactive(blank())

// ---- 银行账户联动：从金融表按身份证拉账号列表 ----
const finAccounts = ref([])
const selectedAccountId = ref(null)   // 选中的账号（用 bankAccount 做主键）

// ---- 家庭成员候选（同户其他成员） ----
const familyCandidates = ref([])
const familyPickKey = ref('')  // 下拉选中的 key（按姓名）
async function loadFamilyCandidates(idCard) {
  if (!idCard || idCard.length < 15) { familyCandidates.value = []; return }
  try {
    familyCandidates.value = (await api.getFamilyCandidates(idCard)) || []
    // 如果表单里没存过 familyMemberName，自动选第一个（体验更顺）
    if (!form.familyMemberName && familyCandidates.value.length) {
      const first = familyCandidates.value[0]
      form.familyMemberName = first.name
      form.familyMemberRelation = first.relation
      form.familyMemberIdCard = first.idCard || ''
      familyPickKey.value = first.name
    }
  } catch { familyCandidates.value = [] }
}
function pickFamily(name) {
  const hit = familyCandidates.value.find(m => m.name === name)
  if (hit) {
    form.familyMemberName = hit.name
    form.familyMemberRelation = hit.relation
    form.familyMemberIdCard = hit.idCard || ''
  }
}

// 金融表里 account_type（存折/银行卡/社保卡）和 card_type（借记卡/信用卡/存折）是两个语义重叠的列，
// 直接拼会出现"银行卡 · 借记卡"这种废话，所以同名或一空一有时只留一个。
function acctKind(a) {
  const t = String(a.accountType || '').trim()
  const c = String(a.cardType || '').trim()
  if (t && c && t !== c) return `${t}/${c}`
  return t || c || '未填类型'
}
const isCredit = (a) => { const s = acctKind(a); return s.includes('信用') || s.includes('贷记') }
// 补贴是往账户里打钱：社保卡/一卡通优先，借记卡次之，存折再次，信用卡一律排到最后。
function kindRank(a) {
  if (isCredit(a)) return 9
  const s = acctKind(a)
  if (s.includes('社保') || s.includes('一卡通')) return 0
  if (s.includes('借记')) return 1
  if (s.includes('存折')) return 2
  return 5
}
// 账户状态不隐藏（经办人可能知道已解冻），只是绝不许它被"唯一账户"自动选中。
function acctUsable(a) {
  const st = String(a.accountStatus || '').trim()
  return !st || st === '正常'
}
async function loadFinAccounts(idCard) {
  if (!idCard || idCard.length < 15) { finAccounts.value = []; selectedAccountId.value = null; return }
  try {
    const list = await api.getFinancialAccounts(idCard) || []
    finAccounts.value = list.filter((x) => x.bankAccount).sort((a, b) => kindRank(a) - kindRank(b))
  } catch { finAccounts.value = [] }
  const only = finAccounts.value.length === 1 ? finAccounts.value[0] : null
  // 原来只看 length===1 就自动填，"这人只有一张已注销存折"也会被写成补贴账户。
  autoFilledAcct.value = !!(only && acctUsable(only) && !isCredit(only))
  if (autoFilledAcct.value) pickAccount(only.bankAccount)
  else selectedAccountId.value = form.bankAccount || null
}
const autoFilledAcct = ref(false)
function pickAccount(bankAccount) {
  selectedAccountId.value = bankAccount
  const hit = finAccounts.value.find((x) => x.bankAccount === bankAccount)
  if (hit) {
    form.bankAccount = hit.bankAccount || ''
    form.bankName    = hit.bankName    || ''
    form.accountType = acctKind(hit)   // 只作展示，save() 里 delete 掉、不入库
  }
}

function categoryOf(age) {
  if (age >= 100) return '100岁以上'
  if (age >= 90) return '90-99岁'
  if (age >= 80) return '80-89岁'
  return ''
}
function onIdCardInput() {
  const birth = birthOfIdCard(form.idCard)
  if (birth) {
    form.birthDate = birth
    const age = ageNum(form.idCard)
    if (age != null) form.ageCategory = categoryOf(age) || form.ageCategory
    form.age = age
  }
  loadFinAccounts(form.idCard)
  loadFamilyCandidates(form.idCard)
}
watch(() => form.idCard, onIdCardInput)

async function reload() {
  loading.value = true
  try {
    const res = await api.searchGaoling({ ...query })
    rows.value = res.data || []
    total.value = res.total || 0
    summary.value = res.summary || {}
  } finally { loading.value = false }
  loadUpcoming80()
}

// 即将满 80 岁预警（后端全表扫描，不受分页影响）
const upcoming80 = ref([])
async function loadUpcoming80() {
  try {
    const res = await api.getUpcoming80()
    upcoming80.value = (res && res.list) ? res.list : []
  } catch { upcoming80.value = [] }
}
const overdueCount = computed(() => upcoming80.value.filter(r => r.daysLater < 0).length)
const soonCount    = computed(() => upcoming80.value.filter(r => r.daysLater >= 0).length)
function goHandle80(row) {
  openInsert()
  form.idCard = row.idCard
  ElMessage.success(`已预填 ${row.name} 的身份证，请补齐补贴信息`)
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
  finAccounts.value = []
  selectedAccountId.value = row.bankAccount || null
  formVisible.value = true
  loadFinAccounts(row.idCard)
  loadFamilyCandidates(row.idCard)
}

function maskAcct(s) {
  const x = String(s || '')
  if (x.length <= 4) return x
  return '****' + x.slice(-4)
}

async function save() {
  const locked = form.idCardLocked      // 先取：payload 里 delete 掉后判断会恒为真
  const payload = { ...form }
  delete payload.idCardLocked
  delete payload.accountType
  if (!locked) {
    // 仅新增：年龄/生日按身份证推算入库；编辑保留经办人已核定的值，不静默覆盖
    const birth = birthOfIdCard(payload.idCard)
    if (birth) {
      payload.birthDate = birth
      const age = ageNum(payload.idCard)
      if (age != null) { payload.age = age; if (!payload.ageCategory) payload.ageCategory = categoryOf(age) }
    }
  }
  try {
    if (locked) await api.updateGaoling(form.idCard, payload)
    else        await api.insertGaoling(payload)
    ElMessage.success('保存成功'); formVisible.value = false; reload()
  } catch (e) { /* 拦截器已提示 */ }
}

const del = useUndoDelete({
  label: '高龄补贴记录',
  doDelete: (row) => api.deleteGaoling(row.idCard),
  restore: (row) => api.insertGaoling(row),
  reload
})

async function quickChangeStatus(row, target) {
  const label = target === '正常'
    ? (row.gaolingStatus === '办理中' ? '发放（办理中 → 正常，挂"高龄补贴"标签）' : '恢复（停发 → 正常，挂"高龄补贴"标签，清空停发日期）')
    : '停发（正常 → 停发，摘"高龄补贴"标签，停发日期记为当天）'
  try {
    await ElMessageBox.confirm(`将 ${row.householdName || row.name || '该居民'} 的补贴状态改为「${target}」？\n${label}`, '快速变更')
  } catch { return }
  try {
    const res = await api.updateGaoling(row.idCard, { idCard: row.idCard, gaolingStatus: target })
    if (res && res.success === false) return ElMessage.error(res.message || '操作失败')
    ElMessage.success(`已${target}，标签同步完成`)
    reload()
  } catch { /* 拦截器已提示 */ }
}

// 弹窗关闭时清理渲染内容，避免下次打开残留
const previewVisible = ref(false)
const previewLoading = ref(false)
const previewError = ref('')
const previewRow = ref(null)
const docRef = ref(null)
watch(previewVisible, v => {
  if (!v && docRef.value) docRef.value.innerHTML = ''
})

async function onPreviewApplication(row) {
  previewRow.value = row
  previewVisible.value = true
  previewLoading.value = true
  previewError.value = ''
  if (docRef.value) docRef.value.innerHTML = ''
  try {
    const resp = await fetch('/api/gaoling/' + row.idCard + '/application', {
      headers: getToken() ? { Authorization: 'Bearer ' + getToken() } : {}
    })
    // 先看 mime：如果是 application/json 说明后端返回了错误信息
    const ct = resp.headers.get('content-type') || ''
    if (!resp.ok) {
      let msg = '生成申领表失败（' + resp.status + '）'
      if (ct.includes('application/json')) {
        try { msg = (await resp.json()).message || msg } catch {}
      }
      throw new Error(msg)
    }
    if (ct.includes('application/json') || ct.includes('text')) {
      const body = await resp.text()
      let msg = body
      try { msg = JSON.parse(body).message || msg } catch {}
      throw new Error('后端返回异常：' + msg)
    }
    const blob = await resp.blob()
    // 等 previewLoading 变 false 后 docRef 的 div 才会挂上来
    previewLoading.value = false
    for (let i = 0; i < 10 && !docRef.value; i++) await nextTick()
    if (!docRef.value) throw new Error('弹窗渲染异常，请重试')
    try {
      await renderAsync(blob, docRef.value, null, {
        className: 'docx-wrap',
        inWrapper: true,
        ignoreWidth: false,
        ignoreHeight: false,
        ignoreFonts: false,
        breakPages: true,
        trimXmlDeclaration: true
      })
    } catch (renderErr) {
      throw new Error('Word 渲染失败：模板可能有问题。详情：' + (renderErr.message || renderErr))
    }
  } catch (e) {
    previewError.value = e.message || '渲染失败'
  } finally {
    previewLoading.value = false
  }
}
function onExport() { download('/api/gaoling/export', { keyword: query.keyword, category: query.category, status: query.status, group: query.group }) }
function onTemplate() { download('/api/gaoling/template') }
function onDownloadApplication(row) { download('/api/gaoling/' + row.idCard + '/application') }
async function doImport({ file }) {
  const fd = new FormData(); fd.append('file', file)
  const res = await api.importGaoling(fd)
  importResult.value = res; importDialog.value = true; reload()
}

const tierVisible = ref(false)
const tierList = ref([])

async function doRecalc() {
  const res = await api.recalcGaoling()
  ElMessage.success(res.message || '对账完成')
  tierList.value = res.tierMismatch || []
  if (tierList.value.length) tierVisible.value = true
}

// 清单里是精简行（缺银行等字段），不能直接喂 openEdit，按身份证查全量记录再开编辑窗
async function gotoFixTier(row) {
  tierVisible.value = false
  const res = await api.searchGaoling({ keyword: row.idCard, page: 1, size: 1 })
  const full = (res.data || [])[0]
  if (full) openEdit(full)
  else ElMessage.warning('该居民已无高龄台账记录，无需调整')
}

const route = useRoute()
const router = useRouter()
const activeKw = ref('')
const importDialog = ref(false)
const importResult = ref(null)
function applyKw() {
  if (route.path !== '/gaoling') return
  const kw = route.query.kw ? String(route.query.kw) : ''
  query.keyword = kw; activeKw.value = kw; reload()
  // 从预警中心跳过来：自动打开新增表单预填身份证
  const action = route.query.action
  if (action === 'handle80' && kw && kw.length >= 15) {
    setTimeout(() => {
      openInsert()
      form.idCard = kw
      ElMessage.success(`已预填 ${kw.substring(6, 10) + '...'} 的身份证，请补齐补贴信息`)
    }, 300)
  }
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
.warn-card { background: #fef3c7; }

/* docx-preview 渲染容器 */
.preview-loading, .preview-error {
  display: flex; flex-direction: column; align-items: center; justify-content: center;
  padding: 40px 0; gap: 12px; color: #64748b; font-size: 14px;
}
.preview-error { color: #dc2626; }
.preview-docx {
  height: 72vh; overflow-y: auto;
  background: repeating-linear-gradient(45deg, #e2e8f0, #e2e8f0 10px, #f1f5f9 10px, #f1f5f9 20px);
  padding: 24px 0; border-radius: 8px;
}
.preview-docx :deep(.docx-wrap) {
  background: #fff;
  box-shadow: 0 4px 16px rgba(0,0,0,.12), 0 1px 3px rgba(0,0,0,.08);
  padding: 60px 72px; border-radius: 2px;
  margin: 0 auto; width: 740px; max-width: 90%;
  min-height: 1000px;
  font-family: 'SimSun', '宋体', serif;
  color: #1a1a1a;
  line-height: 1.8;
}
</style>