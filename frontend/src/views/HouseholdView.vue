<template>
  <div>
    <KwBanner :kw="activeKw" @clear="clearKw" />

    <el-collapse v-model="warningGuideOpen" class="warning-guide mb">
      <el-collapse-item name="guide">
        <template #title>
          <span class="wg-title">📢 预警口径说明 · 谁不会被推送</span>
        </template>
        <div class="wg-body">
          <p class="wg-sec">
            <strong>统一排除的户口状态</strong>：<code>死亡</code> / <code>户口异常</code> /
            <code>迁出</code> / <code>注销</code> / <code>空挂户</code>
            （household.status 命中即视为"不在本地保障范畴"）
          </p>
          <ul class="wg-list">
            <li>🧓 <strong>高龄补贴 80 岁预警</strong>：户口正常 + <code>gaoling_info</code> 尚无发放记录。</li>
            <li>🏦 <strong>城乡居民养老 60 岁预警</strong>：户口正常 + <code>pension_insurance</code> 中无
              <code>待遇人员</code>/<code>外地已领</code>/<code>职工待遇</code> 任一记录。</li>
            <li>🎓 <strong>大学生毕业预警</strong>：<code>study_status='在读'</code> 且已到/超预计毕业年份（按学制动态）。</li>
            <li>🧑‍🍼 <strong>困境儿童超限预警</strong>：<code>subsidy_status='正常'</code> 但年龄 ≥ 18。</li>
            <li>☠️ <strong>死亡应停未停</strong>（反向）：只针对 household.status 含"死亡/去世/身故"的人员。</li>
          </ul>
          <p class="wg-foot">
            <strong>处理建议：</strong><br>
            · 户口外迁 → 居民页把状态改成 <code>迁出</code>；<br>
            · 异地已领城乡居民养老 → 养老页操作列点"标记排除 → <code>外地已领</code>"；<br>
            · 领职工养老 → 养老页操作列点"标记排除 → <code>职工待遇</code>"；<br>
            · 空挂户（户口挂本辖区但人长期不在本地） → 居民页状态改为 <code>空挂户</code>。<br>
            状态改完后点页面右上"🔄 标签对账"，一次刷齐所有历史标签。
          </p>
        </div>
      </el-collapse-item>
    </el-collapse>

    <el-card class="filter-card mb">
      <el-radio-group v-model="query.mode" class="mb" @change="reload">
        <el-radio-button value="exact"><el-icon :size="14"><Search /></el-icon>&nbsp;精确查询</el-radio-button>
        <el-radio-button value="household"><el-icon :size="14"><HomeFilled /></el-icon>&nbsp;同户查询</el-radio-button>
      </el-radio-group>
      <div class="fbar">
        <el-form :inline="true" class="fbar-filters" @submit.prevent>
          <el-form-item><el-input v-model="query.keyword" placeholder="姓名/身份证" clearable @input="scheduleSearch" @clear="scheduleSearch" @keyup.enter="reload" /></el-form-item>
          <el-form-item>
            <el-select v-model="query.group" placeholder="全部组别" clearable style="width:130px" @change="scheduleSearch">
              <el-option v-for="g in options.groups" :key="g" :label="g" :value="g" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-select v-model="query.role" placeholder="全部身份" clearable style="width:130px" @change="scheduleSearch">
              <el-option v-for="r in options.roles" :key="r" :label="r" :value="r" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-select v-model="query.ins" placeholder="全部医保情况" clearable style="width:170px" @change="scheduleSearch">
              <el-option label="已参保（任意类型）" value="any" />
              <el-option label="职工医保" value="worker" />
              <el-option label="居民医保" value="resident" />
              <el-option label="⚠ 断保（去年未续缴 或 断满 2 年以上）" value="lapsed" />
              <el-option label="⚠ 职工医保未交" value="lworker" />
              <el-option label="⚠ 居民医保未交" value="lresident" />
              <el-option label="⚠ 险种待补（当年在保、台账未填险种）" value="pending" />
              <el-option label="未参保（当年无正常参保）" value="none" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-select v-model="query.status" placeholder="全部状态" clearable style="width:130px" @change="scheduleSearch">
              <el-option v-for="s in options.statuses" :key="s" :label="s" :value="s" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" @click="reload">搜索</el-button>
            <el-button @click="reset">重置</el-button>
          </el-form-item>
        </el-form>
        <div class="fbar-actions">
          <el-button type="success" :icon="Plus" v-perm="'biz:add'" @click="openAdd">新增居民</el-button>
          <el-button :icon="Link" @click="openRelQuery">查询关系</el-button>
          <el-button :icon="Download" v-perm="'sys:export'" @click="onExport">导出</el-button>
          <el-upload v-perm="'sys:import'" :show-file-list="false" :http-request="doImport" accept=".xlsx,.xls">
            <el-button :icon="Upload">导入</el-button>
          </el-upload>
          <el-button :icon="Document" @click="onTemplate">下载模板</el-button>
        </div>
      </div>
    </el-card>

    <StatBar :items="statItems" />

    <el-card v-if="deathTotal > 0" class="death-card mb" shadow="never">
      <div class="death-head">
        <el-icon :size="16" color="#b91c1c"><Warning /></el-icon>&nbsp;<span>死亡人员仍享受待遇 · 待办理 {{ deathTotal }} 人次（请到对应台账核销 / 停发）</span>
        <el-button link @click="deathOpen = !deathOpen">{{ deathOpen ? '收起' : '展开' }}</el-button>
      </div>
      <div v-show="deathOpen">
        <el-tabs v-model="deathTab">
          <el-tab-pane v-for="m in DEATH_MODULES" :key="m.key" :name="m.key" :label="`${m.label} (${(death[m.key] || []).length})`">
            <el-table :data="death[m.key]" border stripe size="small" max-height="260">
              <el-table-column type="index" label="#" width="50" />
              <el-table-column prop="name" label="姓名" width="90" fixed="left" />
              <el-table-column prop="idCard" label="身份证号" width="180" />
              <el-table-column prop="groupName" label="组别" width="90" />
              <el-table-column prop="deathDate" label="死亡日期" width="120" />
              <el-table-column prop="contactPhone" label="联系电话" min-width="120" />
              <el-table-column label="操作" width="90" fixed="right">
                <template #default="{ row }"><el-button link type="primary" @click="goModule(m.route, row)">去办理</el-button></template>
              </el-table-column>
            </el-table>
          </el-tab-pane>
        </el-tabs>
      </div>
    </el-card>

    <el-card>
      <el-skeleton v-if="loading && !rows.length" :rows="6" animated class="tbl-skeleton" />
      <el-table v-else class="center-table" :data="rows" border stripe v-loading="loading" max-height="calc(100vh - 220px)">
        <el-table-column type="index" label="序号" width="70" fixed="left" :index="(i) => (query.page - 1) * query.size + i + 1" />
        <el-table-column prop="householdNo" label="户主" width="100" fixed="left">
          <template #default="{ row }">
            <span class="head-cell" :title="'户号：' + (row.householdNo || '')">
              <span class="head-name" @dblclick="goOverview(row)" title="双击查看一户通">{{ row.headName || '—' }}</span>
              <el-tooltip v-if="row.householdNo" :content="copied['hn:' + row.id] ? '已复制户号' : '复制户号 ' + row.householdNo" placement="top">
                <el-button link size="small" class="copy-btn" @click="copyVal('hn:' + row.id, row.householdNo)">
                  <el-icon><CopyDocument /></el-icon>
                </el-button>
              </el-tooltip>
            </span>
          </template>
        </el-table-column>
        <el-table-column prop="name" label="姓名" width="90" fixed="left" />
        <el-table-column prop="idCard" label="身份证号" width="190">
          <template #default="{ row }">
            <span class="copy-cell">
              {{ row.idCard }}
              <el-tooltip v-if="row.idCard" :content="copied['id:' + row.id] ? '已复制到剪贴板' : '复制身份证号'" placement="top">
                <el-button link size="small" class="copy-btn" @click="copyVal('id:' + row.id, row.idCard)">
                  <el-icon><CopyDocument /></el-icon>
                </el-button>
              </el-tooltip>
            </span>
          </template>
        </el-table-column>
        <el-table-column prop="gender" label="性别" width="70">
          <template #default="{ row }">{{ row.gender || genderFromIdCard(row.idCard) || '—' }}</template>
        </el-table-column>
        <el-table-column label="年龄" width="70">
          <template #default="{ row }">{{ ageFromIdCard(row.idCard) ?? (row.age ?? '—') }}</template>
        </el-table-column>
        <el-table-column label="与户主关系" width="120">
          <template #default="{ row }">
            <el-tag :class="{ clickable: canEdit }" @click="canEdit && openRelation(row)">{{ row.relation || '未填' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="group" label="组别" width="90" />
        <el-table-column label="电话" width="170" align="center">
          <template #default="{ row }">
            <span class="copy-cell">
              <el-tag v-if="row.phone" :class="{ clickable: canEdit }" type="info" effect="plain"
                      @click="canEdit && openPhone(row)">{{ formatPhone(row.phone) }}</el-tag>
              <span v-else :class="canEdit ? 'clickable phone-empty' : 'phone-empty'"
                    @click="canEdit && openPhone(row)">—</span>
              <el-tooltip v-if="row.phone" :content="copied['ph:' + row.id] ? '已复制到剪贴板' : '复制手机号'" placement="top">
                <el-button link size="small" class="copy-btn" @click.stop="copyVal('ph:' + row.id, row.phone)">
                  <el-icon><CopyDocument /></el-icon>
                </el-button>
              </el-tooltip>
            </span>
          </template>
        </el-table-column>
        <el-table-column label="医保参保" width="120">
          <template #default="{ row }">
            <span v-if="isDead(row)" class="role-empty" title="死亡人员不办理医保业务，生前参保记录请在医保页查看">✝ 已死亡</span>
            <span v-else-if="insuranceTag(row)" class="role-tag role-click"
                  :style="roleStyle(insuranceTag(row))" @click="goMedical(row)">{{ insuranceTag(row) }}</span>
            <span v-else-if="insWarn(row)" class="role-tag role-click"
                  :style="roleStyle(insWarn(row).tone)" :title="insWarn(row).title"
                  @click="insWarn(row).to === 'view' ? goMedical(row) : goMedicalAdd(row)">{{ insWarn(row).text }}</span>
            <span v-else class="role-empty clickable" title="点击去登记参保"
                  @click="goMedicalAdd(row)">＋ 未参保</span>
          </template>
        </el-table-column>
        <el-table-column label="身份标签" min-width="240">
          <template #default="{ row }">
            <span
              v-for="t in splitRoles(row.roles)"
              :key="t"
              class="role-tag"
              :class="{ 'role-click': roleRoute(t) }"
              :style="roleStyle(t)"
              @click="onRoleClick(t, row)"
            >{{ t }}</span>
            <span v-if="!splitRoles(row.roles).length" class="role-empty">—</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag :class="{ clickable: canEdit }" :type="isDead(row) ? 'danger' : (row.status && row.status !== '正常' ? 'warning' : 'success')"
                    @click="canEdit && openStatus(row)">{{ row.status || '正常' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip />
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" v-perm="'biz:edit'" @click="openEdit(row)">编辑</el-button>
            <el-button link type="primary" v-perm="['biz:add','sys:user']" @click="goEmploymentAdd(row)">就业</el-button>
            <el-button link type="primary" v-perm="'biz:edit'" @click="openFam(row)">亲属</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination class="pager" layout="total, sizes, prev, pager, next, jumper"
        :total="total" v-model:current-page="query.page" v-model:page-size="query.size"
        :page-sizes="[10,20,50,100]" @current-change="reload" @size-change="reload" />
    </el-card>

    <!-- 快速编辑：与户主关系 -->
    <el-dialog v-model="relVisible" title="修改关系" width="380px">
      <el-input v-model="relValue" maxlength="20" placeholder="如：户主 / 配偶 / 子女" />
      <template #footer>
        <el-button @click="relVisible = false">取消</el-button>
        <el-button type="primary" @click="saveRelation">保存</el-button>
      </template>
    </el-dialog>

    <!-- 快速编辑：联系电话 -->
    <el-dialog v-model="phoneVisible" title="修改联系电话" width="360px">
      <el-input v-model="phoneValue" maxlength="15" placeholder="手机号" @input="v => phoneValue = autoGroupPhone(v)" />
      <div v-if="phoneDigits > 0" style="font-size:12px;color:#909399;margin-top:6px">
        已输入
        <span :style="{ color: phoneDigits === 11 ? '#67c23a' : '#e6a23c', fontWeight: 600 }">{{ phoneDigits }}</span>
        位数字
        <span v-if="phoneDigits < 11" style="color:#e6a23c">（还差 {{ 11 - phoneDigits }} 位）</span>
      </div>
      <template #footer>
        <el-button @click="phoneVisible = false">取消</el-button>
        <el-button type="primary" @click="savePhone">保存</el-button>
      </template>
    </el-dialog>

    <!-- 快速编辑：户口状态（替换原生 prompt） -->
    <el-dialog v-model="statusDialog" title="修改户口状态" width="440px">
      <el-form label-width="100px">
        <el-form-item label="状态">
          <el-select v-model="statusEditing.status" filterable allow-create default-first-option style="width: 100%">
            <el-option v-for="s in STATUS_OPTIONS" :key="s" :label="s" :value="s" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="isDeadStatus(statusEditing.status)" label="死亡日期" required>
          <el-date-picker v-model="statusEditing.deathDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" placeholder="选择或手动输入" />
        </el-form-item>
        <el-form-item label="提示">
          <span class="status-tip">
            <el-icon :size="14"><InfoFilled /></el-icon>
            含"死亡/去世/身故"的状态需填写死亡日期，用于后续停发预警对账。
          </span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="statusDialog = false">取消</el-button>
        <el-button type="primary" @click="saveStatus">保存</el-button>
      </template>
    </el-dialog>

    <!-- 拆分组件：新增/编辑、亲属关联、关系查询 -->
    <HouseholdFormDialog v-model="formVisible" :row="editRow" :options="options" @saved="reload" />
    <FamilyRelationDialog v-model="famVisible" :row="famRow" />
    <RelationQueryDialog v-model="rqVisible" @jump="jumpOverview" />
    <ImportResultDialog v-model:visible="importDialog" :result="importResult" @reload="reload" />
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Link, Download, Upload, Document, Search, HomeFilled, Warning, CopyDocument } from '@element-plus/icons-vue'
import * as api from '../api/household'
import { download } from '../api/http'
import { useDebounceFn } from '../composables/useDebounce'
import { useKwRoute } from '../composables/useKwRoute'
import StatBar from '../components/StatBar.vue'
import KwBanner from '../components/KwBanner.vue'
import HouseholdFormDialog from '../components/household/HouseholdFormDialog.vue'
import FamilyRelationDialog from '../components/household/FamilyRelationDialog.vue'
import RelationQueryDialog from '../components/household/RelationQueryDialog.vue'
import ImportResultDialog from '../components/ImportResultDialog.vue'
import { getDeathWarnings } from '../api/warning'
import { can } from '../composables/usePerm'

const ROLE_META = {
  '低保':     { from: '#f87171', to: '#dc2626', route: '/dibao' },
  '特困':     { from: '#ef4444', to: '#b91c1c', route: '/tekun' },
  '低边':     { from: '#fbbf24', to: '#d97706', route: '/dibao' },
  '重残':     { from: '#f59e0b', to: '#ea580c', route: '' },
  '退役军人': { from: '#60a5fa', to: '#1d4ed8', route: '' },
  '党员':     { from: '#a78bfa', to: '#6d28d9', route: '' },
  '养老待遇': { from: '#8b5cf6', to: '#7c3aed', route: '/pension' },
  '脱贫户':   { from: '#22d3ee', to: '#0891b2', route: '' },
  '监测户':   { from: '#06b6d4', to: '#0e7490', route: '' },
  '高龄补贴': { from: '#f472b6', to: '#db2777', route: '/gaoling' },
  '护理补贴': { from: '#ec4899', to: '#be175d', route: '' },
  '生活补贴': { from: '#f472b6', to: '#9d174d', route: '' },
  '孤儿':     { from: '#f9a8d4', to: '#db2777', route: '/child' },
  '事实无人抚养': { from: '#fbcfe8', to: '#be185d', route: '/child' },
  '大学生':   { from: '#38bdf8', to: '#0284c7', route: '/student' },
  '已就业':   { from: '#4ade80', to: '#15803d', route: '/employment' },
  '职工医保': { from: '#34d399', to: '#059669', route: '/medical' },
  '居民医保': { from: '#2dd4bf', to: '#0d9488', route: '/medical' },
  '断保':     { from: '#fbbf24', to: '#b45309', route: '' },
  '未交':     { from: '#fb7185', to: '#be123c', route: '' },
  '待补录':   { from: '#a1a1aa', to: '#52525b', route: '' }
}
function roleStyle(t) {
  const m = ROLE_META[t] || { from: '#34d399', to: '#059669' }
  return { background: `linear-gradient(135deg, ${m.from}, ${m.to})` }
}
function roleRoute(t) { return ROLE_META[t] && ROLE_META[t].route ? ROLE_META[t].route : '' }

const INS_RESIDENT_KW = ['居民', '城乡', '新农合', '学生']

function insuranceTag(row) {
  const t = String(row.insuranceType || '').trim()
  if (t.startsWith('断保')) return ''
  if (t.includes('职工')) return '职工医保'
  if (INS_RESIDENT_KW.some((k) => t.includes(k))) return '居民医保'
  return ''
}
function insState(t) {
  const v = String(t || '').trim()
  if (!v || v === '未参保') return { kind: 'none' }
  if (v === '险种待补') return { kind: 'pending' }
  if (!v.startsWith('断保')) return { kind: 'other' }
  const rest = v.slice(2)
  if (rest === '') return { kind: 'lapse', years: null }
  if (/^\d+$/.test(rest)) return { kind: 'lapse', years: Number(rest) }
  if (rest.includes('职工')) return { kind: 'unpaid', name: '职工医保' }
  if (INS_RESIDENT_KW.some((k) => rest.includes(k))) return { kind: 'unpaid', name: '居民医保' }
  return { kind: 'lapse', years: null }
}
function insWarn(row) {
  const s = insState(row.insuranceType)
  if (s.kind === 'unpaid') {
    return { text: s.name + '未交', tone: '未交', to: 'add', title: '去年参加的是' + s.name + '，今年还没有正常参保记录，点击去登记续保' }
  }
  if (s.kind === 'lapse') {
    return {
      text: s.years ? '⚠ 断保 ' + s.years + ' 年' : '⚠ 断保',
      tone: '断保', to: 'add',
      title: s.years ? '已连续 ' + s.years + ' 年没有正常参保记录' : '超过一年未缴费，点击去登记参保'
    }
  }
  if (s.kind === 'pending') {
    return { text: '⚠ 险种待补', tone: '待补录', to: 'view', title: '当年有正常参保记录，但台账里险种未填写，点击去医保页补全该条记录' }
  }
  return null
}
function goMedical(row) { router.push({ path: '/medical', query: { kw: row.idCard } }) }
function goMedicalAdd(row) {
  if (isDead(row)) { ElMessage.warning('该居民状态为「' + row.status + '」，死亡人员不办理医保业务'); return }
  router.push({ path: '/medical', query: { kw: row.idCard, add: '1', name: row.name || '' } })
}

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const summary = ref({})
const options = reactive({ groups: [], roles: [], statuses: [] })
const warningGuideOpen = ref([])
const query = reactive({ keyword: '', group: '', role: '', status: '', ins: '', mode: 'exact', page: 1, size: 20 })
const scheduleSearch = useDebounceFn(() => { query.page = 1; reload() }, 350)

const DEATH_MODULES = [
  { key: 'dibao', label: '低保', route: '/dibao' },
  { key: 'tekun', label: '特困', route: '/tekun' },
  { key: 'disability', label: '持证残疾人', route: '/disability' },
  { key: 'subsidy', label: '两项补贴', route: '/subsidy' },
  { key: 'gaoling', label: '高龄', route: '/gaoling' },
  { key: 'pension', label: '养老待遇', route: '/pension' }
]
const death = reactive({ dibao: [], tekun: [], disability: [], subsidy: [], gaoling: [], pension: [] })
const deathTab = ref('dibao')
const deathOpen = ref(false)
const importDialog = ref(false)
const importResult = ref(null)
const deathTotal = computed(() => DEATH_MODULES.reduce((s, m) => s + (death[m.key] || []).length, 0))
async function loadDeath() {
  try {
    const res = await getDeathWarnings()
    if (res && res.success) DEATH_MODULES.forEach((m) => { death[m.key] = res[m.key] || [] })
  } catch { /* 忽略预警加载失败 */ }
}
function goModule(route, row) { router.push({ path: route, query: { kw: row.idCard } }) }

function goEmploymentAdd(row) {
  if (isDead(row)) { ElMessage.warning('该居民状态为「' + row.status + '」，死亡人员不办理就业登记'); return }
  const employed = row.isEmployed === true || Number(row.isEmployed) === 1
  const q = employed ? { kw: row.idCard } : { kw: row.idCard, add: '1', name: row.name || '' }
  router.push({ path: '/employment', query: q })
}

const statItems = computed(() => [
  { label: '总人数', value: summary.value.personCount, icon: 'UserFilled', unit: '人' },
  { label: '总户数', value: summary.value.householdCount, icon: 'Grid', unit: '户' },
  { label: '低保人数', value: summary.value.dibaoCount, icon: 'Warning', unit: '人' },
  { label: '特困人数', value: summary.value.tekunCount, icon: 'Odometer', unit: '人' },
  { label: '困境儿童在册', value: summary.value.childCount, icon: 'User', unit: '人' }
])

function splitRoles(s) { return (s || '').split(',').map((x) => x.trim()).filter(Boolean) }

function ageFromIdCard(idCard) {
  const s = String(idCard || '').trim()
  let y, m, d
  if (s.length === 18)      { y = +s.substr(6, 4); m = +s.substr(10, 2); d = +s.substr(14, 2) }
  else if (s.length === 15) { y = 1900 + +s.substr(6, 2); m = +s.substr(8, 2); d = +s.substr(10, 2) }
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

const router = useRouter()
const route = useRoute()

const activeKw = ref('')
function setKw(kw) {
  const v = kw ? String(kw) : ''
  query.keyword = v
  activeKw.value = v
  query.page = 1
  try {
    if (v) sessionStorage.setItem('house:kw', v)
    else sessionStorage.removeItem('house:kw')
  } catch { /* 隐私模式下忽略 */ }
}
function clearKw() {
  setKw('')
  if (route.query.kw) router.replace({ path: route.path, query: {} })
  reload()
}
function onRoleClick(t, row) {
  const r = roleRoute(t)
  if (r) router.push({ path: r, query: { kw: row.idCard } })
}

async function reload() {
  loading.value = true
  try {
    const res = await api.searchHousehold({ ...query })
    rows.value = res.data || []
    total.value = res.total || 0
    summary.value = res.summary || {}
  } finally { loading.value = false }
  loadDeath()
}
function reset() { Object.assign(query, { keyword: '', group: '', role: '', status: '', ins: '', page: 1 }); reload() }
function onExport() { download('/export', { keyword: query.keyword, group: query.group, role: query.role, status: query.status, ins: query.ins }) }
function onTemplate() { download('/template') }

async function loadOptions() {
  try {
    const res = await api.getOptions()
    if (res) {
      const list = res.statuses || []
      const ordered = [...list.filter((s) => s === '正常'), ...list.filter((s) => s !== '正常')]
      Object.assign(options, { ...res, statuses: ordered })
    }
  } catch { /* 忽略选项加载失败 */ }
}

// ===== 弹窗调度 =====
const formVisible = ref(false)
const editRow = ref(null)
function openAdd() { editRow.value = null; formVisible.value = true }
function openEdit(row) { editRow.value = row; formVisible.value = true }

const famVisible = ref(false)
const famRow = ref(null)
function openFam(row) { famRow.value = row; famVisible.value = true }

const rqVisible = ref(false)
function openRelQuery() { rqVisible.value = true }

function goOverview(row) {
  const no = row && row.householdNo
  if (!no) return ElMessage.warning('该居民没有户号，无法查看一户通')
  router.push({ path: '/household-overview', query: { householdNo: no } })
}
function jumpOverview(no) {
  if (!no) return
  router.push({ path: '/household-overview', query: { householdNo: no } })
}

// ===== 关系快速编辑 =====
const relVisible = ref(false)
const relValue = ref('')
const relRow = ref({})
function openRelation(row) { relRow.value = row; relValue.value = row.relation || ''; relVisible.value = true }
async function saveRelation() {
  try {
    const res = await api.updateRelation({ idCard: relRow.value.idCard, relation: relValue.value })
    if (res.needConfirm) {
      await ElMessageBox.confirm(res.message || '该户已有户主，确认变更？', '户主变更确认', { type: 'warning' })
      await api.updateRelation({ idCard: relRow.value.idCard, relation: relValue.value, force: true })
    }
    ElMessage.success('已更新'); relVisible.value = false; reload()
  } catch { /* 用户取消 */ }
}

// ===== 手机号格式化：纯 11 位 → 易读格式 138 1234 5678 =====
function formatPhone(p) {
  if (!p) return ''
  const digits = p.replace(/[^0-9]/g, '')
  if (digits.length === 11) return digits.slice(0, 3) + ' ' + digits.slice(3, 7) + ' ' + digits.slice(7)
  return p  // 非标准长度原样返回
}

// ===== 电话快速编辑 =====
const phoneVisible = ref(false)
const phoneValue = ref('')
const phoneRow = ref({})
const phoneDigits = computed(() => (phoneValue.value || '').replace(/[^0-9]/g, '').length)
function autoGroupPhone(val) {
  const digits = (val || '').replace(/[^0-9]/g, '').slice(0, 11)
  if (digits.length <= 3) return digits
  if (digits.length <= 7) return digits.slice(0, 3) + ' ' + digits.slice(3)
  return digits.slice(0, 3) + ' ' + digits.slice(3, 7) + ' ' + digits.slice(7)
}
function openPhone(row) { phoneRow.value = row; phoneValue.value = row.phone ? autoGroupPhone(row.phone) : ''; phoneVisible.value = true }
async function savePhone() {
  // 先清洗：去掉空格/横杠/括号/+86 前缀
  let v = (phoneValue.value || '').replace(/[^0-9]/g, '')
  if (v.startsWith('86') && v.length >= 13) v = v.substring(2)
  if (v && !/^1[3-9]\d{9}$/.test(v)) return ElMessage.warning('手机号格式不正确')
  try {
    await api.updatePhone({ idCard: phoneRow.value.idCard, phone: v })
    ElMessage.success(v ? '电话已更新' : '电话已清空')
    phoneVisible.value = false; reload()
  } catch { /* 拦截器已提示 */ }
}

// ===== 状态快速编辑 =====
// ===== 状态编辑（替换原生 prompt 为 Element Plus 弹窗）=====
const statusDialog = ref(false)
const statusEditing = reactive({ idCard: '', status: '', deathDate: null })
const STATUS_OPTIONS = ['正常', '嫁入未迁', '回流本村', '外嫁', '迁出', '服役', '服刑', '死亡', '户口异常', '注销', '空挂户']
const DEATH_KEYWORDS = ['死亡', '去世', '身故']
const isDeadStatus = (s) => DEATH_KEYWORDS.some((k) => String(s || '').includes(k))

function openStatus(row) {
  statusEditing.idCard = row.idCard
  statusEditing.status = row.status || '正常'
  statusEditing.deathDate = row.deathDate || null
  statusDialog.value = true
}
async function saveStatus() {
  const s = (statusEditing.status || '').trim()
  if (!s) return ElMessage.warning('请选择状态')
  if (isDeadStatus(s) && !statusEditing.deathDate) {
    return ElMessage.warning('状态为死亡时必须填写死亡日期')
  }
  await api.updateStatus({
    idCard: statusEditing.idCard,
    status: s,
    deathDate: isDeadStatus(s) ? statusEditing.deathDate : null
  })
  ElMessage.success('已更新')
  statusDialog.value = false
  reload()
}

// ===== 导入（双模式）=====
async function doImport({ file }) {
  let mode
  try {
    await ElMessageBox.confirm('确定使用「更新模式」（覆盖已存在记录的非空字段）。\n取消 = 新增模式（已存在跳过）', '选择导入模式', {
      type: 'info', confirmButtonText: '更新模式', cancelButtonText: '新增模式'
    })
    mode = 'update'
  } catch { mode = 'insert' }
  const fd = new FormData()
  fd.append('file', file)
  fd.append('mode', mode)
  const res = await api.importHousehold(fd)
  ElMessage.success(res.message || '导入完成')
  reload()
}

onMounted(() => {
  let kw = route.query.kw ? String(route.query.kw) : ''
  const params = new URLSearchParams(window.location.search)
  if (!kw && params.get('kw')) kw = params.get('kw')
  if (!kw) {
    try { kw = sessionStorage.getItem('house:kw') || '' } catch { kw = '' }
  }
  setKw(kw)

  if (params.get('kw')) {
    params.delete('kw')
    const qs = params.toString()
    window.history.replaceState({}, '', window.location.pathname + (qs ? '?' + qs : '') + window.location.hash)
  } else {
    let cached = ''
    try { cached = sessionStorage.getItem('house:kw') || '' } catch { /* ignore */ }
    if (cached) query.keyword = cached
  }
  loadOptions()
  reload()
})

useKwRoute(() => {
  const kw = route.query.kw ? String(route.query.kw) : ''
  if (kw) { setKw(kw); reload(); return }
  if (route.query.warn === 'death') deathOpen.value = true
}, ['kw', 'warn'])

const canEdit = computed(() => can('biz:edit'))

function isDead(row) {
  const s = String((row && row.status) || '')
  return s.includes('死亡') || s.includes('去世') || s.includes('身故')
}

const copied = reactive({})
async function copyVal(key, text) {
  const v = String(text || '').trim()
  if (!v) return
  try {
    if (navigator.clipboard && window.isSecureContext) {
      await navigator.clipboard.writeText(v)
    } else {
      const ta = document.createElement('textarea')
      ta.value = v
      ta.style.position = 'fixed'
      ta.style.opacity = '0'
      document.body.appendChild(ta)
      ta.focus(); ta.select()
      try { document.execCommand('copy') } finally { document.body.removeChild(ta) }
    }
    ElMessage({ message: '已复制：' + v, type: 'success', grouping: true })
    copied[key] = true
    setTimeout(() => { copied[key] = false }, 1400)
  } catch { ElMessage.error('复制失败，请手动选择复制') }
}
</script>

<style scoped>
.mb { margin-bottom: 12px; }
.death-card { border-color: #fca5a5; background: #fef2f2; }
.death-head { color: #b91c1c; font-weight: 600; display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.pager { margin-top: 12px; justify-content: flex-end; }
.clickable { cursor: pointer; }
.role-empty { color: #cbd5e1; }
.role-tag {
  display: inline-flex; align-items: center;
  margin: 3px 4px 3px 0; padding: 2px 10px;
  border-radius: 999px; font-size: 12px; font-weight: 600; letter-spacing: .3px;
  color: #fff; box-shadow: 0 2px 5px rgba(15,23,42,.15);
  transition: transform .16s, box-shadow .16s; white-space: nowrap;
}
.role-click { cursor: pointer; }
.role-tag:hover { transform: scale(1.08); box-shadow: 0 4px 10px rgba(15,23,42,.22); }
.center-table :deep(.el-table__cell) { text-align: center; }
.phone-empty { color: #cbd5e1; }
.phone-empty:hover { text-decoration: underline; }
.warning-guide { border-left: 4px solid var(--primary, #667eea); padding-left: 8px; background: #f8fafc; }
.warning-guide :deep(.el-collapse-item__header) { font-weight: 600; }
.wg-title { color: #1e293b; }
.wg-body { padding: 4px 8px 8px; color: #334155; font-size: 13px; line-height: 1.7; }
.wg-sec { margin: 0 0 6px; }
.wg-list { margin: 0 0 6px; padding-left: 20px; }
.wg-list li { margin-bottom: 3px; }
.wg-foot { margin-top: 6px; padding: 8px 10px; background: #fef3c7; border-radius: 8px; }
.wg-body code { background: rgba(15,23,42,.06); padding: 1px 6px; border-radius: 4px; font-size: 12px; color: #0f172a; }
.copy-cell { display: inline-flex; align-items: center; justify-content: center; gap: 4px; }
.copy-btn:deep(.el-icon) { font-size: 13px; width: 13px; height: 13px; }
.copy-btn {
  padding: 2px 5px !important; margin-left: 2px !important;
  color: #94a3b8 !important; border-radius: 4px !important;
  transition: all 0.15s !important; opacity: 0;
}
.copy-cell:hover .copy-btn { opacity: 0.7; }
.head-cell:hover .copy-btn { opacity: 0.7; }
.copy-btn:hover {
  color: #1d4ed8 !important; background: #eff6ff !important;
  opacity: 1 !important; transform: scale(1.12);
}
</style>