<template>
  <el-dialog v-model="visible" :title="editing ? '修改居民信息' : '新增居民'" width="720px" append-to-body>
    <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
      <el-row :gutter="12">
        <el-col :span="12"><el-form-item label="姓名" prop="name"><el-input v-model="form.name" maxlength="32" /></el-form-item></el-col>
        <el-col :span="12"><el-form-item label="身份证号" prop="idCard">
          <div class="idc-row">
            <IdCardInput v-model="form.idCard" :disabled="!!form.id" placeholder="编辑时不可改" class="idc-input" />
            <el-button v-if="!!form.id" link type="primary" @click="fillFromIdCard(form.idCard)">↻ 重算</el-button>
          </div>
          <div class="auto-tip">
            <span v-if="autoFilled">已按身份证识别：{{ form.gender }} · {{ form.age }} 岁</span>
            <span v-else>输入满 15/18 位后自动识别性别与年龄</span>
          </div>
        </el-form-item></el-col>
        <el-col :span="12">
          <el-form-item label="户号">
            <div class="hn-row">
              <el-input v-model="form.householdNo" class="hn-input" placeholder="可手工填，或 🔎 按姓名搜索带入" clearable />
              <el-button @click="openNoSearch">🔎 搜户号</el-button>
            </div>
          </el-form-item>
        </el-col>
        <el-col :span="12"><el-form-item label="性别">
          <el-select v-model="form.gender" clearable><el-option label="男" value="男" /><el-option label="女" value="女" /></el-select>
        </el-form-item></el-col>
        <el-col :span="12"><el-form-item label="出生日期"><el-date-picker v-model="form.birthDate" type="date" value-format="YYYY-MM-DD" :disabled="editing && !!form.birthDate" />
          <div class="auto-tip">
            <span v-if="autoFilled">已按身份证识别：{{ form.birthDate }} · {{ form.age }} 岁</span>
            <span v-else>输入满 15/18 位身份证号后自动识别；新生儿/无身份证可手工选择或留空</span>
          </div>
        </el-form-item></el-col>
        <el-col :span="12"><el-form-item label="组别">
          <el-select v-model="form.group" clearable><el-option v-for="g in options.groups" :key="g" :label="g" :value="g" /></el-select>
        </el-form-item></el-col>
        <el-col :span="12"><el-form-item label="手机号" prop="phone"><el-input v-model="form.phone" maxlength="15" @input="v => form.phone = autoGroupPhone(v)" /></el-form-item></el-col>
        <el-col :span="12"><el-form-item label="参保类型">
          <el-select v-model="form.insuranceType" clearable :disabled="isDeath">
            <el-option label="职工医保" value="职工医保" /><el-option label="居民医保" value="居民医保" />
            <el-option label="职工医保未交（去年职工医保、今年未缴，由医保记录自动判定）" value="断保-职工医保" disabled />
            <el-option label="居民医保未交（去年居民医保、今年未缴，由医保记录自动判定）" value="断保-居民医保" disabled />
            <el-option label="断保（超过一年未缴费，由医保记录自动判定）" value="断保" disabled />
            <el-option label="未参保（由医保记录自动判定）" value="未参保" disabled />
          </el-select>
          <div class="auto-tip">
            <span v-if="isDeath">已死亡，参保类型由医保台账判定、不可修改</span>
            <span v-else>由医保记录自动判定，一般无需手工填写</span>
          </div>
        </el-form-item></el-col>
        <el-col :span="12"><el-form-item label="状态">
          <el-select v-model="form.status"><el-option v-for="s in options.statuses" :key="s" :label="s" :value="s" /></el-select>
        </el-form-item></el-col>
        <el-col :span="12"><el-form-item label="死亡日期" v-if="isDeath">
          <el-date-picker v-model="form.deathDate" type="date" value-format="YYYY-MM-DD" />
        </el-form-item></el-col>
        <el-col :span="24"><el-form-item label="住址">
          <div class="addr">
            <RegionCascader v-model="form.region" class="addr-region" />
            <el-select v-model="form.town" filterable allow-create default-first-option clearable
                       placeholder="街道/镇/乡（可选可输）" class="addr-town">
              <el-option v-for="t in COMMON_TOWNS" :key="t" :label="t" :value="t" />
            </el-select>
            <el-input v-model="form.detail" placeholder="详细地址（村组/门牌）" class="addr-detail" />
          </div>
        </el-form-item></el-col>
      </el-row>
      <el-form-item label="身份标签">
        <el-checkbox-group v-model="roleList">
          <el-checkbox v-for="r in ALL_ROLES" :key="r" :value="r">{{ r }}</el-checkbox>
        </el-checkbox-group>
      </el-form-item>
      <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" /></el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" @click="save">保存</el-button>
    </template>
  </el-dialog>

  <!-- 按姓名搜索户号：选中即写入 form.householdNo -->
  <el-dialog v-model="noSearchVisible" title="按姓名查找户号" width="640px" append-to-body>
    <el-input v-model="noKeyword" placeholder="输入家庭成员姓名（1 个字以上，支持身份证后几位）" clearable
              @input="noSearchDebounced" @clear="noCandidates = []" />
    <div class="no-tip">按户号去重，每位成员只保留一条；选中后户号写入当前居民，组别为空时一并带入。</div>

    <el-table :data="noCandidates" v-loading="noLoading" height="300" size="small" style="margin-top:10px"
              @row-click="applyHouseholdNo" class="no-table">
      <el-table-column prop="householdNo" label="户号" width="150" />
      <el-table-column prop="name" label="姓名" width="100" />
      <el-table-column prop="group" label="组别" width="100">
        <template #default="{ row }">{{ row.group || '—' }}</template>
      </el-table-column>
      <el-table-column prop="relation" label="与户主关系" width="110">
        <template #default="{ row }">{{ row.relation || '—' }}</template>
      </el-table-column>
      <el-table-column label="操作" width="80">
        <template #default="{ row }">
          <el-button link type="primary" @click.stop="applyHouseholdNo(row)">选中</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-empty v-if="!noLoading && !noCandidates.length && noKeyword.trim()" description="没有匹配到户号" :image-size="60" />
    <template #footer>
      <el-button @click="noSearchVisible = false">关闭</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { ref, reactive, computed, watch, nextTick } from 'vue'
import { ElMessage } from 'element-plus'
import * as api from '../../api/household'
import IdCardInput from '../IdCardInput.vue'
import RegionCascader from '../RegionCascader.vue'
import { COMMON_TOWNS } from '../../config/towns'
import { nameRequired, idCardRule, phoneRule, uniqueIdCardRule } from '../../utils/validators'
import { useDebounceFn } from '../../composables/useDebounce'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  row: { type: Object, default: null },
  options: { type: Object, default: () => ({ groups: [], statuses: [] }) }
})
const emit = defineEmits(['update:modelValue', 'saved'])

const visible = computed({ get: () => props.modelValue, set: (v) => emit('update:modelValue', v) })
const editing = computed(() => !!(props.row && props.row.id))

const ROLE_FIELDS = {
  '低保': 'isDibao', '低边': 'isDibian', '特困': 'isTekun', '重残': 'isZhongcan',
  '退役军人': 'isTuiyiren', '党员': 'isDangyuan', '脱贫户': 'isTuopinhu', '监测户': 'isJiancehu',
  '高龄补贴': 'isGaoling', '养老待遇': 'isYanglao', '护理补贴': 'isHuli', '生活补贴': 'isShenghuo',
  '孤儿': 'isGuer', '事实无人抚养': 'isWfry', '大学生': 'isCollege', '已就业': 'isEmployed'
}
const ALL_ROLES = Object.keys(ROLE_FIELDS)

const roleList = ref([])
const blank = () => ({ id: null, name: '', householdNo: '', idCard: '', gender: '', age: null, birthDate: '', group: '', region: '', town: '', detail: '', phone: '', insuranceType: '', status: '正常', deathDate: '', remark: '', roles: '' })
const form = reactive(blank())
const formRef = ref()
const rules = reactive({
  name: [nameRequired],
  idCard: [idCardRule, uniqueIdCardRule(() => form.id)],
  phone: [phoneRule]
})
const isDeath = computed(() => ['死亡', '去世', '身故'].some((k) => (form.status || '').includes(k)))
const autoFilled = ref(false)

function autoGroupPhone(val) {
  const digits = (val || '').replace(/[^0-9]/g, '').slice(0, 11)
  if (digits.length <= 3) return digits
  if (digits.length <= 7) return digits.slice(0, 3) + ' ' + digits.slice(3)
  return digits.slice(0, 3) + ' ' + digits.slice(3, 7) + ' ' + digits.slice(7)
}

function splitRoles(s) { return (s || '').split(',').map((x) => x.trim()).filter(Boolean) }

function ageFromIdCard(idCard) {
  const s = String(idCard || '').trim()
  let y, m, d
  if (s.length === 18)      { y = +s.substr(6, 4); m = +s.substr(10, 2); d = +s.substr(12, 2) }
  else if (s.length === 15) { y = 1900 + +s.substr(6, 2); m = +s.substr(8, 2);  d = +s.substr(10, 2) }
  else return null
  const b = new Date(y, m - 1, d)
  if (isNaN(b.getTime())) return null
  const now = new Date()
  let age = now.getFullYear() - b.getFullYear()
  const md = now.getMonth() - b.getMonth()
  if (md < 0 || (md === 0 && now.getDate() < d)) age--
  return (age >= 0 && age <= 150) ? age : null
}
function genderFromIdCard(idCard) {
  const s = String(idCard || '').trim()
  let g
  if (s.length === 18)      g = +s.charAt(16)
  else if (s.length === 15) g = +s.charAt(14)
  else return null
  if (isNaN(g)) return null
  return g % 2 === 1 ? '男' : '女'
}
function birthFromIdCard(idCard) {
  const s = String(idCard || '').trim()
  let y, m, d
  if (s.length === 18)      { y = +s.substr(6, 4); m = +s.substr(10, 2); d = +s.substr(12, 2) }
  else if (s.length === 15) { y = 1900 + +s.substr(6, 2); m = +s.substr(8, 2);  d = +s.substr(10, 2) }
  else return null
  if (m < 1 || m > 12 || d < 1 || d > 31) return null
  const b = new Date(y, m - 1, d)
  if (b.getFullYear() !== y || b.getMonth() !== m - 1 || b.getDate() !== d) return null
  return `${y}-${String(m).padStart(2,'0')}-${String(d).padStart(2,'0')}`
}
function fillFromIdCard(v) {
  const g = genderFromIdCard(v)
  const a = ageFromIdCard(v)
  const bd = birthFromIdCard(v)
  if (!g && a == null && !bd) { autoFilled.value = false; return }
  if (g) form.gender = g
  if (bd) form.birthDate = bd
  autoFilled.value = true
}

watch(() => form.idCard, (v) => { if (!form.id) fillFromIdCard(v) })

watch(() => props.modelValue, (v) => {
  if (!v) return
  Object.assign(form, blank())
  roleList.value = []
  autoFilled.value = false
  if (props.row) {
    Object.assign(form, props.row)
    roleList.value = splitRoles(props.row.roles)
    if (form.phone) form.phone = autoGroupPhone(form.phone)
  }
  nextTick(() => formRef.value && formRef.value.clearValidate())
})

async function save() {
  if (formRef.value) {
    try { await formRef.value.validate() } catch { return ElMessage.warning('请先修正表单中的错误') }
  }
  const payload = { ...form }
  // LocalDate 字段：空字符串统一转 null，避免 Jackson 反序列化报错
  if (!payload.birthDate || payload.birthDate === '') payload.birthDate = null
  if (!payload.deathDate || payload.deathDate === '') payload.deathDate = null
  if (!isDeath.value) payload.deathDate = null
  // 提交前清洗手机号：去掉分组空格、横杠、+86 前缀
  if (payload.phone) {
    let clean = payload.phone.replace(/[^0-9]/g, '')
    if (clean.startsWith('86') && clean.length >= 13) clean = clean.substring(2)
    payload.phone = clean.length === 11 ? clean : ''
  }
  ALL_ROLES.forEach((label) => { payload[ROLE_FIELDS[label]] = roleList.value.includes(label) ? 1 : 0 })
  payload.roles = roleList.value.join(',')
  if (!payload.id) delete payload.id
  const res = payload.id ? await api.updateHousehold(payload) : await api.addHousehold(payload)
  if (res.success !== false) {
    ElMessage.success(payload.id ? '更新成功' : '新增成功')
    visible.value = false
    emit('saved')
  }
}

// ===== 按姓名搜索户号 =====
const noSearchVisible = ref(false)
const noKeyword = ref('')
const noCandidates = ref([])
const noLoading = ref(false)

async function loadNoCandidates() {
  const kw = noKeyword.value.trim()
  if (!kw) { noCandidates.value = []; return }
  noLoading.value = true
  try {
    const res = await api.searchHousehold({ keyword: kw, mode: 'exact', page: 1, size: 100 })
    const seen = new Set()
    noCandidates.value = (res.data || []).filter((r) => {
      const no = (r.householdNo || '').trim()
      if (!no || seen.has(no)) return false
      seen.add(no)
      return true
    })
  } catch { noCandidates.value = [] } finally { noLoading.value = false }
}
const noSearchDebounced = useDebounceFn(loadNoCandidates, 350)

function openNoSearch() {
  noKeyword.value = ''
  noCandidates.value = []
  noSearchVisible.value = true
}
function applyHouseholdNo(row) {
  form.householdNo = row.householdNo
  if (!form.group) form.group = row.group || ''
  noSearchVisible.value = false
  ElMessage.success(`户号 ${row.householdNo} 已写入（来自 ${row.name}${row.relation ? ' · ' + row.relation : ''}）`)
}
</script>

<style scoped>
.auto-tip { font-size: 12px; color: #64748b; line-height: 1.6; }
.idc-row { display: flex; align-items: center; gap: 6px; width: 100%; }
.idc-input { flex: 1; max-width: 280px; }
.hn-row { display: flex; align-items: center; gap: 6px; width: 100%; }
.hn-input { flex: 1; }
.addr { display: flex; flex-wrap: wrap; gap: 8px; width: 100%; }
.addr-region { flex: 1 1 36%; min-width: 200px; }
.addr-town { flex: 0 1 26%; min-width: 160px; }
.addr-detail { flex: 1 1 32%; min-width: 200px; }
.no-tip { font-size: 12px; color: #64748b; margin-top: 6px; }
.no-table :deep(.el-table__row) { cursor: pointer; }
</style>