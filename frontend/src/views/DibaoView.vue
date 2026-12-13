<template>
  <div>
    <KwBanner :kw="activeKw" @clear="clearKw" />
    <!-- 查询区 -->
    <el-card class="filter-card mb">
      <div class="fbar">
        <el-form :inline="true" class="fbar-filters" @submit.prevent>
          <el-form-item><el-input v-model="query.keyword" placeholder="姓名/身份证" clearable @input="scheduleSearch" @clear="scheduleSearch" @keyup.enter="reload" /></el-form-item>
          <el-form-item>
            <el-select v-model="query.type" placeholder="低保类别" clearable style="width:130px" @change="scheduleSearch">
              <el-option v-for="o in TYPES" :key="o" :label="o" :value="o" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-select v-model="query.category" placeholder="保障身份" clearable style="width:130px" @change="scheduleSearch">
              <el-option v-for="o in CATEGORIES" :key="o" :label="o" :value="o" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-select v-model="query.status" placeholder="保障状态" clearable style="width:120px" @change="scheduleSearch">
              <el-option v-for="o in STATUSES" :key="o" :label="o" :value="o" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-select v-model="query.group" placeholder="全部组别" clearable style="width:120px" @change="scheduleSearch">
              <el-option v-for="g in groups" :key="g" :label="g" :value="g" />
            </el-select>
          </el-form-item>
          <el-form-item><el-checkbox v-model="query.onlyFunded" @change="scheduleSearch">只看享受金额</el-checkbox></el-form-item>
          <el-form-item>
            <el-button type="primary" @click="reload">搜索</el-button>
            <el-button @click="reset">重置</el-button>
          </el-form-item>
        </el-form>
        <div class="fbar-actions">
          <el-button type="success" :icon="Plus" v-perm="'biz:add'" @click="openInsert">新增低保</el-button>
          <el-button :icon="Download" v-perm="'sys:export'" @click="onExport">导出</el-button>
          <el-button :icon="Document" @click="onTemplate">模板</el-button>
          <el-upload v-perm="'sys:import'" :show-file-list="false" :http-request="doImport" accept=".xlsx,.xls">
            <el-button :icon="Upload">导入</el-button>
          </el-upload>
          <el-button :icon="Refresh" v-perm="'sys:recalc'" @click="doRecalc">标签对账</el-button>
        </div>
      </div>
    </el-card>

    <!-- 汇总（不受分页影响）-->  
    <el-row :gutter="12" class="mb">
      <el-col :span="4"><el-card class="stat"><div class="v">{{ summary.householdCount ?? 0 }}</div><div class="l">保障户数</div></el-card></el-col>
      <el-col :span="4"><el-card class="stat"><div class="v">{{ summary.memberCount ?? 0 }}</div><div class="l">保障人数</div></el-card></el-col>
      <el-col :span="4"><el-card class="stat"><div class="v">{{ summary.monthlyTotal ?? 0 }}</div><div class="l">月发放合计(元)</div></el-card></el-col>
      <el-col :span="4"><el-card class="stat"><div class="v warn">{{ summary.pausedHouseholds ?? 0 }}</div><div class="l">停保户数</div></el-card></el-col>
      <el-col :span="4"><el-card class="stat"><div class="v" style="color:#e6a23c">{{ summary.pendingHouseholds ?? 0 }}</div><div class="l">审核中户</div></el-card></el-col>
      <el-col :span="4"><el-card class="stat"><div class="v" style="color:#e6a23c">{{ summary.pendingMembers ?? 0 }}</div><div class="l">审核中人</div></el-card></el-col>
    </el-row>

    <!-- 按户卡片流（分页单位为「户」）-->
    <div v-loading="loading">
      <el-empty v-if="!households.length" description="暂无低保数据" />
      <el-card v-for="(hh, idx) in households" :key="hh.headKey" class="house-card">
        <div class="house-head">
          <div>
            <span class="hseq">{{ (query.page - 1) * query.size + idx + 1 }}</span>
            <b>户主：{{ hh.head?.householdName || '（未定位户主）' }}</b>
            <span class="hid">保障户主身份证：{{ hh.headKey }}</span>
          </div>
          <div class="house-info">
            <el-tag size="small" type="info">组别 · {{ hh.head?.groupName || '—' }}</el-tag>
            <el-tag size="small">{{ hh.head?.dibaoType || '—' }}</el-tag>
            <el-tag size="small" type="warning">{{ effectiveCategory(hh) }}</el-tag>
            <el-tag size="small" :type="isPaused(hh.head?.dibaoStatus) ? 'info' : 'success'">{{ hh.head?.dibaoStatus || '—' }}</el-tag>
            <span>月保障金合计 {{ hh.monthlyTotal }}</span>
            <span>审批 {{ hh.head?.approvalDate || '—' }}</span>
          </div>
        </div>

        <el-table :data="hh.members" border size="small">
          <el-table-column type="index" label="序号" :width="isMobile ? 52 : 60" />
          <el-table-column prop="householdName" label="姓名" :width="isMobile ? 96 : 100">
            <template #default="{ row }">{{ row.householdName }}<el-tag v-if="row.headRow" size="small" class="ml">户主</el-tag></template>
          </el-table-column>
          <el-table-column v-if="!isMobile" prop="groupName" label="组别" width="90" />
          <el-table-column v-if="!isMobile" prop="idCard" label="身份证号" width="180" />
          <el-table-column label="性别" width="62" align="center">
            <template #default="{ row }">{{ sexOf(row.idCard) || '—' }}</template>
          </el-table-column>
          <el-table-column label="年龄" width="62" align="center" :sort-method="(a, b) => (ageOf(a.idCard) || 0) - (ageOf(b.idCard) || 0)">
            <template #default="{ row }">{{ ageOf(row.idCard) || '—' }}</template>
          </el-table-column>
          <el-table-column v-if="!isMobile" prop="relationToHead" label="关系" width="90" />
          <el-table-column prop="dibaoStatus" label="保障状态" :width="isMobile ? 84 : 100" />
          <el-table-column prop="monthlyAmount" label="月保障金" :width="isMobile ? 88 : 100" />
          <el-table-column v-if="!isMobile" prop="householdPhone" label="电话" width="130" />
          <el-table-column label="操作" :min-width="isMobile ? 150 : 240">
            <template #default="{ row }">
              <el-button link type="primary" v-perm="'biz:edit'" @click="openEdit(row)">编辑</el-button>
              <el-button link type="danger" v-perm="'biz:del'" @click="del(row)">删除</el-button>
              <!-- 换户主走 PUT /api/dibao/head，后端判的是 biz:edit，这里同口径；
                   摘掉按钮会让只读用户看不到"这户有户主可换"这一事实，但它确实点不动。 -->
              <el-button v-if="row.headRow && hh.members.length > 1" link type="warning"
                         v-perm="'biz:edit'" @click="openChangeHead(hh)">换户主</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-card>

      <el-pagination class="pager" layout="total, sizes, prev, pager, next, jumper"
        :total="total" v-model:current-page="query.page" v-model:page-size="query.size"
        :page-sizes="[10,20,50]" @current-change="reload" @size-change="reload" />
    </div>

    <!-- 新增/编辑 -->
    <el-drawer v-model="formVisible" direction="rtl" size="680px" :modal="false" :append-to-body="true"
               :title="isMemberEdit ? '编辑成员低保' : '新增/编辑户主低保'"
               class="form-drawer" @opened="onDrawerOpened">
      <el-form :model="form" label-width="120px">
        <el-form-item label="身份证号" required>
          <IdCardInput v-model="form.idCard" :disabled="!!form.idCardLocked" style="max-width: 280px"
                       :guard="!form.idCardLocked" guard-label="低保" @dead="formVisible = false" />
        </el-form-item>
        <el-form-item label="保障户主身份证">
          <el-input v-model="form.dibaoHeadIdCard" placeholder="留空=本人任户主（自成一户）" maxlength="18" />
        </el-form-item>
        <el-form-item label="关系">
          <el-select v-model="form.relationToHead" clearable>
            <el-option v-for="r in RELATIONS" :key="r" :label="r" :value="r" />
          </el-select>
        </el-form-item>
        <el-form-item label="保障状态">
          <el-select v-model="form.dibaoStatus" clearable>
            <el-option v-for="o in STATUSES" :key="o" :label="o" :value="o" />
          </el-select>
        </el-form-item>
        <el-form-item label="月保障金"><el-input-number v-model="form.monthlyAmount" :min="0" />（年金额=月×12 由后端换算）</el-form-item>

        <el-divider content-position="left">户级信息（仅户主行生效）</el-divider>
        <el-row :gutter="8">
          <el-col :span="12"><el-form-item label="低保类别">
            <el-select v-model="form.dibaoType" clearable><el-option v-for="o in TYPES" :key="o" :label="o" :value="o" /></el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="保障身份">
            <el-select v-model="form.dibaoCategory" clearable><el-option v-for="o in CATEGORIES" :key="o" :label="o" :value="o" /></el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="审批日期">
            <el-date-picker v-model="form.approvalDate" type="date" value-format="YYYY-MM-DD" style="width:100%" />
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="停保日期">
            <el-date-picker v-model="form.endDate" type="date" value-format="YYYY-MM-DD" style="width:100%" />
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="保障人数"><el-input-number v-model="form.householdSize" :min="0" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="人均收入"><el-input-number v-model="form.perCapitaIncome" :min="0" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="银行账号"><el-input v-model="form.bankAccount" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="开户银行"><el-input v-model="form.bankName" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="发放方式"><el-input v-model="form.paymentMethod" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="帮扶责任人"><el-input v-model="form.workerName" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="责任人电话"><el-input v-model="form.workerPhone" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="家庭住址"><el-input v-model="form.address" /></el-form-item></el-col>
        </el-row>
        <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-drawer>

    <!-- 换户主 -->
    <el-drawer v-model="headVisible" direction="rtl" size="460px" :modal="false" :append-to-body="true"
               title="变更保障户主" class="head-drawer" @opened="onDrawerOpened">
      <p>把户主由 <b>{{ headCtx.oldHeadName }}（{{ headCtx.oldHeadIdCard }}）</b> 变更为本户成员：</p>
      <el-select v-model="headCtx.newHeadIdCard" placeholder="选择新户主" style="width:100%">
        <el-option v-for="m in headCtx.memberOptions" :key="m.idCard" :label="`${m.householdName}（${m.relationToHead || '成员'}）`" :value="m.idCard" />
      </el-select>
      <p class="tip">💡 户级信息（类别/身份/日期/账户/责任人）将随户主一并交接给新户主行。</p>
      <template #footer>
        <el-button @click="headVisible = false">取消</el-button>
        <el-button type="primary" @click="saveChangeHead">确认变更</el-button>
      </template>
    </el-drawer>
    <ImportResultDialog v-model:visible="importDialog" :result="importResult" @reload="reload" />
  </div>
</template>
<script setup>
import { ref, reactive, computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import * as api from '../api/dibao'
import { getOptions } from '../api/household'
import { download } from '../api/http'
import KwBanner from '../components/KwBanner.vue'
import ImportResultDialog from '../components/ImportResultDialog.vue'
import IdCardInput from '../components/IdCardInput.vue'
import { useIsMobile } from '../composables/useMedia'
import { useDebounceFn } from '../composables/useDebounce'

const isMobile = useIsMobile()

const TYPES = ['农村低保', '城市低保']
const CATEGORIES = ['整户保', '单人保', '低保边缘户']
const STATUSES = ['正常', '停保', '审核中', '不符合条件']
const RELATIONS = ['本人', '配偶', '子女', '父母', '兄弟姐妹', '祖父母', '外祖父母', '孙子女', '其他']

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const summary = ref({})
const groups = ref([])
const query = reactive({ keyword: '', type: '', category: '', status: '', group: '', onlyFunded: false, page: 1, size: 20 })
const scheduleSearch = useDebounceFn(() => { query.page = 1; reload() }, 350)

const isPaused = (s) => s === '停保' || s === '暂停'

// 扁平成员行 -> 按归类键聚合成户
const households = computed(() => {
  const map = new Map()
  rows.value.forEach((r) => {
    const key = r.dibaoHeadIdCard || r.idCard
    if (!map.has(key)) map.set(key, { headKey: key, head: null, members: [], monthlyTotal: 0 })
    const g = map.get(key)
    if (r.headRow) g.head = r
    if (!isPaused(r.dibaoStatus)) {
      const v = Number(r.monthlyAmount)
      if (!isNaN(v)) g.monthlyTotal += v
    }
    // 卡片头部永远显示户主（hh.head 从 headRow 取）；onlyFunded 时表格里边缘户（没金额）不出现
    const amt = Number(r.monthlyAmount)
    const hasFund = r.monthlyAmount != null && !isNaN(amt) && amt > 0
    if (!query.onlyFunded || hasFund) {
      g.members.push(r)
    }
  })
  return [...map.values()]
})

// 严格按户主 dibaoCategory 原始值显示（不再自动兜底）
function effectiveCategory(hh) {
  const cat = hh.head?.dibaoCategory || ''
  if (cat.includes('整户保')) return '整户保'
  if (cat.includes('单人保')) return '单人保'
  if (cat.includes('边缘') || cat.includes('底边')) return '低保边缘户'
  return cat || '（未填）'
}

async function reload() {
  loading.value = true
  try {
    const res = await api.searchDibao({ ...query })
    rows.value = res.data || []
    total.value = res.total || 0
    summary.value = res.summary || {}
  } finally { loading.value = false }
}
function reset() { Object.assign(query, { keyword: '', type: '', category: '', status: '', group: '', onlyFunded: false, page: 1 }); reload() }
function onExport() { download('/api/dibao/export', { keyword: query.keyword, type: query.type, category: query.category, status: query.status, group: query.group, onlyFunded: query.onlyFunded || undefined }) }
function onTemplate() { download('/api/dibao/template') }

// ===== 新增/编辑 =====
const formVisible = ref(false)
const isMemberEdit = ref(false)
const blank = () => ({ idCard: '', idCardLocked: false, dibaoHeadIdCard: '', relationToHead: '', dibaoType: '', dibaoCategory: '', dibaoStatus: '正常', approvalDate: '', endDate: '', monthlyAmount: null, householdSize: null, perCapitaIncome: null, bankAccount: '', bankName: '', paymentMethod: '', workerName: '', workerPhone: '', address: '', remark: '' })
const form = reactive(blank())

function openInsert() { Object.assign(form, blank()); isMemberEdit.value = false; formVisible.value = true }
function openEdit(row) {
  Object.assign(form, blank())
  Object.keys(form).forEach((k) => { if (row[k] !== undefined) form[k] = row[k] })
  form.idCard = row.idCard
  form.idCardLocked = true          // 身份证为业务主键，编辑不可改
  isMemberEdit.value = !row.headRow // 成员行编辑：户级列后端会忽略
  formVisible.value = true
}

async function save() {
  try {
    if (form.idCardLocked) await api.updateDibao(form.idCard, form)
    else                   await api.insertDibao(form)
    ElMessage.success('保存成功')
    formVisible.value = false
    reload()
  } catch (e) { /* 业务错误（如身份证已登记）已由拦截器提示 */ }
}

async function del(row) {
  await ElMessageBox.confirm('删除后若为户主行，系统会自动把户主交接给同户剩余最早成员，确认删除？', '提示', { type: 'warning' })
  await api.deleteDibao(row.idCard)
  ElMessage.success('已删除')
  reload()
}

// ===== 换户主 =====
const headVisible = ref(false)
const headCtx = reactive({ oldHeadIdCard: '', oldHeadName: '', newHeadIdCard: '', memberOptions: [] })
function openChangeHead(hh) {
  headCtx.oldHeadIdCard = hh.headKey
  headCtx.oldHeadName = hh.head?.householdName || ''
  headCtx.newHeadIdCard = ''
  headCtx.memberOptions = hh.members.filter((m) => !m.headRow).map((m) => ({ idCard: m.idCard, householdName: m.householdName, relationToHead: m.relationToHead }))
  headVisible.value = true
}
async function saveChangeHead() {
  if (!headCtx.newHeadIdCard) return ElMessage.warning('请选择新户主')
  try {
    await api.changeHead(headCtx.oldHeadIdCard, headCtx.newHeadIdCard)
    ElMessage.success('户主已变更，户级信息已交接')
    headVisible.value = false
    reload()
  } catch (e) { /* 拦截器已提示 */ }
}

// ===== 导入 / 对账 =====
async function doImport({ file }) {
  let mode
  try {
    await ElMessageBox.confirm('确定使用「覆盖更新模式」（已存在记录将被更新）。\n取消 = 跳过已存在（默认安全模式）', '选择导入模式', {
      type: 'info', confirmButtonText: '覆盖更新', cancelButtonText: '跳过已存在'
    })
    mode = 'update'
  } catch { mode = 'skip' }
  const fd = new FormData(); fd.append('file', file); fd.append('mode', mode)
  const res = await api.importDibao(fd)
  importResult.value = res; importDialog.value = true
  reload()
}
async function doRecalc() {
  const res = await api.recalcDibao()
  ElMessage.success(res.message || '对账完成')
}

const route = useRoute()
const router = useRouter()
const importDialog = ref(false), importResult = ref(null)
const activeKw = ref('')
function applyKw() {
  const kw = route.query.kw ? String(route.query.kw) : ''
  query.keyword = kw; activeKw.value = kw; reload()
}
function clearKw() {
  activeKw.value = ''; query.keyword = ''
  router.replace({ query: {} }); reload()
}

// ===== 抽屉穿透：append-to-body 后 wrapper 全屏挡点击 =====
function onDrawerOpened() {
  setTimeout(() => {
    document.querySelectorAll('.form-drawer.el-drawer, .head-drawer.el-drawer').forEach((d) => {
      if (!document.body.contains(d) || !d.parentElement) return
      d.parentElement.style.pointerEvents = 'none'
      d.style.pointerEvents = 'auto'
    })
  }, 50)
}

onMounted(() => { getOptions().then((o) => { groups.value = o.groups || [] }).catch(() => {}); applyKw() })
watch(() => route.query.kw, applyKw)

</script>

<style scoped>
.mb { margin-bottom: 12px; }
.stat { text-align: center; }
.stat .v { font-size: 24px; font-weight: 700; }
.stat .v.warn { color: #e6a23c; }
.stat .l { color: #888; font-size: 13px; margin-top: 4px; }
.house-card { margin-bottom: 14px; }
.house-head { display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; margin-bottom: 10px; }
.house-head .hid { color: #888; font-size: 13px; margin-left: 12px; }
.hseq {
  display: inline-block; min-width: 26px; height: 22px; line-height: 22px; text-align: center;
  margin-right: 8px; border-radius: 6px; font-weight: 700; font-size: 12px; color: #fff;
  background: linear-gradient(135deg, var(--primary, #ef4444), var(--primary-dark, #dc2626));
  box-shadow: 0 2px 5px rgba(239,68,68,.3);
}
.house-info { color: #555; display: flex; gap: 12px; align-items: center; flex-wrap: wrap; }
.ml { margin-left: 6px; }
.pager { margin-top: 12px; justify-content: flex-end; }
.tip { color: #909399; font-size: 12px; }
</style>