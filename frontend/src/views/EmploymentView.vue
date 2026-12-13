<template>
  <div>
    <KwBanner :kw="activeKw" @clear="clearKw" />

    <el-card class="filter-card mb">
      <div class="fbar">
        <el-form :inline="true" class="fbar-filters" @submit.prevent>
          <el-form-item><el-input v-model="query.keyword" placeholder="姓名/身份证/单位" clearable @input="scheduleSearch" @clear="scheduleSearch" @keyup.enter="reload" /></el-form-item>
          <el-form-item>
            <el-select v-model="query.status" placeholder="就业状态" clearable style="width:140px" @change="scheduleSearch">
              <el-option v-for="o in STATUS_OPTIONS" :key="o" :label="o" :value="o" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-select v-model="query.workType" placeholder="就业方式" clearable style="width:130px" @change="scheduleSearch">
              <el-option v-for="o in WORK_TYPE_OPTIONS" :key="o" :label="o" :value="o" />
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
          <el-button type="success" :icon="Plus" v-perm="'biz:add'" @click="openInsert">新增就业记录</el-button>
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
      <el-table v-else class="center-table" :data="rows" border stripe v-loading="loading" max-height="calc(100vh - 220px)" @sort-change="onSortChange">
        <el-table-column type="index" label="序号" width="70" fixed="left" :index="(i) => (query.page - 1) * query.size + i + 1" />
        <el-table-column prop="householdName" label="姓名" width="90" />
        <el-table-column label="性别" width="62" align="center">
          <template #default="{ row }">{{ sexOf(row.idCard) || '—' }}</template>
        </el-table-column>
        <el-table-column label="年龄" width="62" align="center">
          <template #default="{ row }">{{ ageOf(row.idCard) || '—' }}</template>
        </el-table-column>
        <el-table-column prop="groupName" label="组别" width="90" sortable="custom" />
        <el-table-column prop="employmentStatus" label="就业状态" width="120">
          <template #default="{ row }"><el-tag :type="statusTagType(row.employmentStatus)" size="small">{{ row.employmentStatus || '-' }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="unemployedReason" label="未就业原因" width="120">
          <template #default="{ row }">{{ row.unemployedReason || '-' }}</template>
        </el-table-column>
        <el-table-column prop="workType" label="就业方式" width="110">
          <template #default="{ row }">{{ row.workType || '-' }}</template>
        </el-table-column>
        <el-table-column prop="workArea" label="就业区域" width="110">
          <template #default="{ row }">
            <el-tag v-if="row.workArea === '外出务工'" type="warning" size="small">{{ row.workArea }}</el-tag>
            <span v-else>{{ row.workArea || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="industry" label="行业" width="110" show-overflow-tooltip />
        <el-table-column prop="employer" label="工作单位" min-width="150" show-overflow-tooltip />
        <el-table-column prop="occupation" label="职业岗位" min-width="120" show-overflow-tooltip />
        <el-table-column prop="region" label="就业地点" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">{{ row.region || '-' }}</template>
        </el-table-column>
        <el-table-column prop="startDate" label="起始日期" width="120" sortable="custom">
          <template #default="{ row }">{{ row.startDate || '-' }}</template>
        </el-table-column>
        <el-table-column prop="monthlyIncome" label="月收入" width="110" sortable="custom">
          <template #default="{ row }">{{ row.monthlyIncome ? '￥' + row.monthlyIncome : '-' }}</template>
        </el-table-column>
        <el-table-column prop="socialSecurity" label="缴纳社保" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="row.socialSecurity === 1 ? 'success' : 'info'">{{ row.socialSecurity === 1 ? '是' : '否' }}</el-tag>
          </template>
        </el-table-column>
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

    <el-dialog v-model="formVisible" :title="form.id ? '编辑就业记录' : '新增就业记录'" width="680px">
      <el-form :model="form" label-width="110px">
        <el-form-item label="身份证号" required>
          <div class="idcard-line">
            <IdCardInput v-model="form.idCard" :disabled="form.idCardLocked"
                         placeholder="编辑时不可改" class="idcard-input"
                         :guard="!form.idCardLocked" guard-label="就业登记" @dead="formVisible = false" />
            <el-input class="name-input" :model-value="residentName || addName" readonly :placeholder="namePlaceholder" />
          </div>
          <div v-if="form.idCard" class="age-tip" :class="{ bad: ageBad }">
            年龄 {{ formAge == null ? '未知' : formAge + ' 岁' }}（登记范围 {{ AGE_MIN }}–{{ AGE_MAX }} 岁）
          </div>
          <div v-if="!form.id && form.idCard && guard.exists" class="age-tip bad">
            ⚠ 该身份证已登记过就业信息，不能重复新增，请在列表中修改原记录
          </div>

        </el-form-item>
        <el-row :gutter="8">
          <el-col :span="12"><el-form-item label="就业状态">
            <el-select v-model="form.employmentStatus" clearable style="width:100%">
              <el-option label="已就业" value="已就业" :disabled="guard.inSchool" />
              <el-option label="未就业" value="未就业" />
            </el-select>
          </el-form-item></el-col>
          <el-col v-if="guard.inSchool" :span="24">
            <el-alert type="warning" :closable="false" show-icon
              title="该身份证为在读大学生，就业状态只能登记为“未就业”。" />
          </el-col>
          <el-col v-if="isUnemployed" :span="24">
            <el-form-item label="未就业原因">
              <el-select v-model="form.unemployedReason" clearable filterable allow-create style="width:100%"
                         placeholder="请选择未就业原因">
                <el-option v-for="o in REASON_OPTIONS" :key="o" :label="o" :value="o" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col v-if="isEmployed" :span="12"><el-form-item label="就业方式">
            <el-select v-model="form.workType" clearable style="width:100%"><el-option v-for="o in WORK_TYPE_OPTIONS" :key="o" :label="o" :value="o" /></el-select>
          </el-form-item></el-col>
          <el-col v-if="isEmployed" :span="12"><el-form-item label="就业区域">
            <el-select v-model="form.workArea" clearable style="width:100%"><el-option v-for="o in WORK_AREA_OPTIONS" :key="o" :label="o" :value="o" /></el-select>
          </el-form-item></el-col>
          <el-col v-if="isEmployed" :span="12"><el-form-item label="行业">
            <el-select v-model="form.industry" clearable filterable allow-create style="width:100%"><el-option v-for="o in INDUSTRY_OPTIONS" :key="o" :label="o" :value="o" /></el-select>
          </el-form-item></el-col>
          <el-col v-if="isEmployed" :span="12"><el-form-item label="职业岗位"><el-input v-model="form.occupation" /></el-form-item></el-col>
          <el-col v-if="isEmployed" :span="24"><el-form-item label="工作单位"><el-input v-model="form.employer" /></el-form-item></el-col>
          <el-col v-if="isEmployed" :span="24"><el-form-item label="就业地点"><RegionCascader v-model="form.region" /></el-form-item></el-col>
          <el-col v-if="isEmployed" :span="12"><el-form-item label="起始日期">
            <el-date-picker v-model="form.startDate" type="date" value-format="YYYY-MM-DD" style="width:100%" />
          </el-form-item></el-col>
          <el-col v-if="isEmployed" :span="12"><el-form-item label="结束日期">
            <el-date-picker v-model="form.endDate" type="date" value-format="YYYY-MM-DD" style="width:100%" />
          </el-form-item></el-col>
          <el-col v-if="isEmployed" :span="12"><el-form-item label="月收入(元)">
            <el-input-number v-model="form.monthlyIncome" :min="0" :step="100" controls-position="right" style="width:100%" />
          </el-form-item></el-col>
          <el-col v-if="isEmployed" :span="12"><el-form-item label="是否缴纳社保">
            <el-radio-group v-model="form.socialSecurity" :disabled="isDanwei">
              <el-radio :value="1">是</el-radio>
              <el-radio :value="0">否</el-radio>
            </el-radio-group>
            <div v-if="isDanwei" class="field-tip">单位职工默认缴纳社保</div>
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
import { ElMessage, ElMessageBox } from 'element-plus'
import * as api from '../api/employment'
import { getOptions } from '../api/household'
import { useDebounceFn } from '../composables/useDebounce'
import KwBanner from '../components/KwBanner.vue'
import IdCardInput from '../components/IdCardInput.vue'
import StatBar from '../components/StatBar.vue'
import RegionCascader from '../components/RegionCascader.vue'
import ImportResultDialog from '../components/ImportResultDialog.vue'
import { useUndoDelete } from '../composables/useUndoDelete'
import { ageNum } from '../utils/idCard'

const STATUS_OPTIONS = ['已就业', '未就业']
const REASON_OPTIONS = ['在校学生', '照顾家庭', '患病', '残疾', '年龄偏大', '暂无就业意愿', '其他']         // 未就业原因
const WORK_TYPE_OPTIONS = ['务工务农', '单位职工', '灵活就业', '经商个体', '参军', '其他']   // 就业方式
const WORK_AREA_OPTIONS = ['本地就业', '外出务工']                                       // 就业区域
const INDUSTRY_OPTIONS = [
  '农业', '林业', '牧业', '渔业',
  '采矿业', '制造业', '电力燃气水', '建筑业',
  '批发零售', '仓储物流', '住宿餐饮', '信息技术',
  '金融业', '房地产业', '租赁商务', '科研技术服务',
  '水利环境', '居民服务', '教育', '卫生社会工作',
  '文化旅游体育', '公共管理（党政机关/事业单位）', '军队', '其他'
]
function statusTagType(s) { return s === '已就业' ? 'success' : s === '未就业' ? 'info' : 'warning' }

const formVisible = ref(false)
const blank = () => ({
  id: null, idCard: '', idCardLocked: false, employmentStatus: '', unemployedReason: '',
  workType: '', workArea: '', industry: '',
  employer: '', occupation: '', region: '', startDate: '', endDate: '', monthlyIncome: null, socialSecurity: 0, remark: ''
})
const form = reactive(blank())
const isEmployed  = computed(() => form.employmentStatus === '已就业')
const isUnemployed = computed(() => form.employmentStatus === '未就业')
const isDanwei    = computed(() => form.workType === '单位职工')

// 就业方式 = 单位职工 → 强制"是否缴纳社保"为"是"
watch(() => form.workType, (v) => { if (v === '单位职工') form.socialSecurity = 1 })

// 状态切换时前端主动清一次（后端 normalize 兜底）
watch(() => form.employmentStatus, (v) => {
  if (v === '未就业') {
    form.workType=''; form.workArea=''; form.industry=''; form.employer=''; form.occupation=''
    form.region=''; form.startDate=''; form.endDate=''
    form.monthlyIncome=null; form.socialSecurity=0
  } else if (v === '已就业') {
    form.unemployedReason=''
  }
})

const formAge = computed(() => ageNum(form.idCard))

// 身份证从居民表带出的姓名（只读展示，不参与提交）
const residentName = ref('')
const idCardFilled = computed(() => {
  const s = String(form.idCard || '').trim()
  return s.length === 18 || s.length === 15
})
const namePlaceholder = computed(() => {
  if (!idCardFilled.value) return '姓名（输入身份证后自动带出）'
  return '未在居民表找到该身份证'
})

// 在读大学生校验：命中则“已就业”不可选，锁定为未就业；同时按身份证带出居民表姓名
const guard = reactive({ checking: false, inSchool: false, exists: false })
async function runGuard() {
  const s = String(form.idCard || '').trim()
  if (s.length !== 18 && s.length !== 15) { guard.inSchool = false; guard.exists = false; residentName.value = ''; return }
  guard.checking = true
  try {
    const res = await api.guardEmployment(s)
    guard.inSchool = !!(res && res.inSchool)
    guard.exists = !!(res && res.exists)
    residentName.value = (res && res.name) ? String(res.name).trim() : ''
  } catch { guard.inSchool = false; guard.exists = false; residentName.value = '' }
  finally { guard.checking = false }
  if (guard.inSchool && form.employmentStatus === '已就业') form.employmentStatus = '未就业'
}

const guardSearch = useDebounceFn(runGuard, 300)
watch(() => form.idCard, guardSearch)

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const summary = ref({})
const groups = ref([])
const query = reactive({ keyword: '', status: '', workType: '', group: '', page: 1, size: 20, sortField: '', sortOrder: '' })
const scheduleSearch = useDebounceFn(() => { query.page = 1; reload() }, 350)

const statItems = computed(() => [
  { label: '在册劳动力', value: summary.value.count,        icon: 'User', unit: '人' },
  { label: '已就业',     value: summary.value.employedCount, icon: 'Select', unit: '人' },
  { label: '单位职工',   value: summary.value.danweiCount,   icon: 'OfficeBuilding', unit: '人' },
  { label: '未就业·待业', value: summary.value.unemployedCount, icon: 'Clock', unit: '人' },
  { label: '外出务工',   value: summary.value.migrantCount,  icon: 'Van', unit: '人' }
])

async function reload() {
  loading.value = true
  try {
    const res = await api.searchEmployment({ ...query })
    rows.value = res.data || []
    total.value = res.total || 0
    summary.value = res.summary || {}
  } finally { loading.value = false }
}
function reset() { Object.assign(query, { keyword: '', status: '', workType: '', group: '', sortField: '', sortOrder: '', page: 1 }); reload() }
function onSortChange({ prop, order }) {
  query.sortField = order ? prop : ''
  query.sortOrder = order === 'ascending' ? 'asc' : order === 'descending' ? 'desc' : ''
  query.page = 1
  reload()
}

const addName = ref('')

// 与后端 EmploymentInfoService 的 MIN_AGE/MAX_AGE(L30) 同口径，要改必须两边一起改。
const AGE_MIN = 16, AGE_MAX = 63
const ageBad = computed(() => {
  const a = formAge.value
  return a !== null && (a < AGE_MIN || a > AGE_MAX)
})
// 提示语里先报名字；年龄判定是本地算的、秒出，而姓名要等 guard 接口回来，
// 所以名字常常还是空 —— 退化用身份证尾号，至少能让经办认出自己扫了哪一行。
const ageWho = computed(() => {
  const nm = String(residentName.value || addName.value || '').trim()
  if (nm) return nm
  const s = String(form.idCard || '').trim()
  return s.length >= 4 ? '尾号 ' + s.slice(-4) + ' 的居民' : '该居民'
})

// 输满身份证当场拦，不等填完一屏点保存才被告知人不对。
// ★ 只拦新增态（form.id 为空）：超龄人员的既有记录必须还能编辑，
//   否则"63 岁登记、64 岁改单位"这类正常维护全被弹死，等于堵掉纠错通道。
watch(ageBad, async (bad) => {
  if (!bad || form.id || !formVisible.value) return
  const a = formAge.value
  const tooYoung = a < AGE_MIN
  const title = tooYoung
    ? `未满 ${AGE_MIN} 周岁，不能登记就业`
    : `已超 ${AGE_MAX} 周岁，不在就业登记范围`
  const body = tooYoung
    ? `${a} 岁。未满 ${AGE_MIN} 周岁属禁止用工范围，就业台账不予登记。`
    : `${a} 岁，超出就业登记范围（${AGE_MIN}–${AGE_MAX} 周岁）。已达退休年龄，请到「养老保险」页核对待遇领取情况。`
  try {
    // 尾句两种情况共用：算出来 6 岁、120 岁这类离谱年龄，绝大多数是身份证号敲错了一位
    await ElMessageBox.alert(`${ageWho.value} 按身份证推算 ${body}若年龄与本人明显不符，请先核对身份证号是否录入有误。`,
      title, { type: 'warning', confirmButtonText: '知道了' })
  } catch { /* 按 ESC 或点遮罩关掉也算确认，下面照样收窗 */ }
  formVisible.value = false
})

function openInsert() { Object.assign(form, blank()); guard.inSchool = false; guard.exists = false; residentName.value = ''; addName.value = ''; formVisible.value = true }

// 居民页「就业」按钮跳过来时用：预填身份证 + 直接弹新增窗。
function openInsertFor(idCard, name) {
  openInsert()                    // 必须最先，它负责清空 residentName/addName/form
  addName.value = name || ''
  form.idCard = idCard            // 这行会触发 watch(form.idCard) → guardSearch
  // 抹掉 add：① 刷新页面不会反复弹窗；② 取消后再点同一个人仍能重新打开
  //（否则 URL 没变、watch 不触发，第二次点就没反应了）
  router.replace({ path: '/employment', query: { kw: idCard } })
}

function openEdit(row) {
  Object.assign(form, blank())
  Object.keys(form).forEach((k) => { if (row[k] !== undefined) form[k] = row[k] })
  form.id = row.id; form.idCard = row.idCard; form.idCardLocked = true
  // addName 只服务于"从居民页跳来新增"，进编辑窗必须清掉：
  // 否则 householdName 为空时会回显上一个跳转带进来的人名，看着完全正常但是错的人。
  addName.value = ''
  residentName.value = row.householdName || ''
  formVisible.value = true
  runGuard()
}

async function save() {
  if (!form.idCard) { ElMessage.warning('请填写身份证号'); return }
  if (!form.employmentStatus) { ElMessage.warning('请选择就业状态'); return }
  if (form.employmentStatus === '未就业' && !form.unemployedReason)
    return ElMessage.warning('请选择未就业原因')
  if (ageBad.value)
    return ElMessage.warning(`就业登记年龄需在 ${AGE_MIN}-${AGE_MAX} 岁之间，当前 ${formAge.value} 岁不符`)
  if (guard.inSchool && form.employmentStatus === '已就业')
    return ElMessage.warning('该人员为在读大学生，只能登记为未就业')
  if (!form.id && guard.exists)
    return ElMessage.error('该身份证已登记过就业信息，不能重复新增，请在列表中修改原记录')
  const payload = { ...form }
  delete payload.idCardLocked
  if (!payload.id) delete payload.id
  try {
    const res = payload.id ? await api.updateEmployment(payload.id, payload) : await api.insertEmployment(payload)
    if (res && res.success === false) return ElMessage.error(res.message || '保存失败')
    ElMessage.success('保存成功'); formVisible.value = false
    reload()
  } catch (e) { /* 拦截器已提示 */ }
}

const del = useUndoDelete({
  label: '就业记录',
  doDelete: (row) => api.deleteEmployment(row.id),
  restore: (row) => api.insertEmployment(row),
  reload
})

function doExport() { api.onExport({ keyword: query.keyword, status: query.status, workType: query.workType, group: query.group }) }
function doTemplate() { api.onTemplate() }
async function doRecalc() { const res = await api.recalcEmployment(); ElMessage.success(res.message || '对账完成'); reload() }
async function doImport(opt) {
  const fd = new FormData(); fd.append('file', opt.file)
  const res = await api.importEmployment(fd)
  importResult.value = res
  importDialog.value = true
  reload()
}

const route = useRoute()
const router = useRouter()
const activeKw = ref('')
const importDialog = ref(false), importResult = ref(null)
async function applyKw() {
  // 同 keep-alive 隐患：本页被缓存时，居民页跳医保（/medical?add=1）也会触发这里的监听，
  // 误判成要新增就业并 replace 回 /employment。只在真正停在就业页时才处理路由参数。
  if (route.path !== '/employment') return
  const kw = route.query.kw ? String(route.query.kw) : ''
  query.keyword = kw; activeKw.value = kw; await reload()
  // 居民页「就业」按钮跳过来时用：认 add=1。
  // 等 reload 完再决定弹哪个窗——列表里已有记录就直接编辑原记录，
  // 比弹新增窗让用户填完再被 guard.exists 拦下省一次白干（首页 isEmployed 标签可能和台账不同步）。
  if (route.query.add === '1' && kw) {
    const hit = rows.value.find((r) => String(r.idCard || '').trim() === kw)
    if (hit) openEdit(hit)
    else openInsertFor(kw, String(route.query.name || ''))
  }
}
function clearKw() {
  activeKw.value = ''; query.keyword = ''
  router.replace({ query: {} }); reload()
}
onMounted(() => { applyKw(); getOptions().then((o) => { groups.value = o.groups || [] }).catch(() => {}) })
// 必须同时监听 kw 和 add：openInsertFor 把 add 从 '1' 抹成不存在也要被感知，
// 只监听 kw 的话，第二次点同一个人 kw 没变 → watch 不触发 → 又是"点了没反应"。
watch([() => route.query.kw, () => route.query.add], applyKw)

</script>

<style scoped>
.mb { margin-bottom: 12px; } .pager { margin-top: 12px; justify-content: flex-end; }
.center-table :deep(.el-table__cell) { text-align: center; }
.age-tip { font-size: 12px; color: #64748b; line-height: 1.4; margin-top: 2px; }
.age-tip.bad { color: #dc2626; font-weight: 600; }
.field-tip { font-size: 12px; color: #15803d; line-height: 1.4; margin-top: 2px; }
.idcard-line { display: flex; align-items: center; gap: 10px; width: 100%; }
.idcard-input { flex: 0 1 280px; min-width: 0; }
.name-input { flex: 0 0 160px; }
</style>