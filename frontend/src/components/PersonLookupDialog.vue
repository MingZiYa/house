<template>
  <el-drawer
    v-model="visible"
    title="🔍 一证通查 · 身份证全模块查询"
    direction="rtl"
    size="820px"
    destroy-on-close
    append-to-body
    :modal="false"
    :close-on-click-modal="false"
    class="lookup-drawer"
    @opened="onDrawerOpened"
  >
    <!-- 搜索栏 -->
    <div class="lookup-bar">
      <el-input
        ref="cardInputRef"
        v-model="queryCard"
        placeholder="输入姓名 / 身份证 / 手机号，回车或点查询..."
        size="large"
        clearable
        :loading="loading"
        @keyup.enter="doLookup"
        @clear="reset"
      >
        <template #prefix><el-icon><Search /></el-icon></template>
      </el-input>
      <el-button type="primary" size="large" :loading="loading" @click="doLookup">查询</el-button>
      <el-button size="large" @click="reset">重置</el-button>
    </div>

    <!-- 重名候选手动选择 -->
    <div v-if="candidates.length > 1 && !result" class="cand-wrap">
      <div class="cand-hint">找到 <b>{{ candidates.length }}</b> 位匹配人员，点击选择：</div>
      <el-table :data="candidates" border size="small" highlight-current-row class="cand-table" @row-click="pickCandidate">
        <el-table-column type="index" label="#" width="45" align="center" />
        <el-table-column prop="name" label="姓名" width="90">
          <template #default="{ row }"><b class="cand-name">{{ row.name }}</b></template>
        </el-table-column>
        <el-table-column label="基本信息" width="130">
          <template #default="{ row }">
            <span>{{ row.gender }} · {{ row.age }}岁 · {{ row.relation || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="group" label="组别" width="90">
          <template #default="{ row }"><el-tag size="small">{{ row.group || '-' }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="householdHeadName" label="户主" width="95">
          <template #default="{ row }">
            <b class="cand-head" :class="{ self: row.name === row.householdHeadName }">{{ row.householdHeadName }}</b>
          </template>
        </el-table-column>
        <el-table-column prop="idCard" label="身份证" class-name="mono-col" />
        <el-table-column prop="fullAddress" label="地址" show-overflow-tooltip />
      </el-table>
    </div>

    <!-- 结果区 -->
    <div v-if="result" class="lookup-body">
      <!-- 基础信息 -->
      <div class="section base-info">
        <div v-if="result.base.name" class="bi-grid">
          <div class="bi-item"><span class="lb">姓名</span><b>{{ result.base.name }}</b></div>
          <div class="bi-item"><span class="lb">性别</span>{{ result.base.gender || '-' }}</div>
          <div class="bi-item"><span class="lb">年龄</span>{{ result.base.age || '-' }}</div>
          <div class="bi-item"><span class="lb">身份证</span><span class="mono">{{ result.base.idCard }}</span></div>
          <div class="bi-item"><span class="lb">户号</span>{{ result.base.householdNo || '-' }}</div>
          <div class="bi-item"><span class="lb">与户主关系</span>{{ result.base.relation || '-' }}</div>
          <div class="bi-item"><span class="lb">组别</span><el-tag size="small">{{ result.base.group || '-' }}</el-tag></div>
          <div class="bi-item"><span class="lb">电话</span>{{ result.base.phone || '-' }}</div>
          <div class="bi-item full"><span class="lb">地址</span>{{ result.base.fullAddress || '-' }}</div>
          <div class="bi-item"><span class="lb">状态</span>
            <el-tag :type="result.base.status === '死亡' ? 'danger' : 'info'" size="small">{{ result.base.status || '正常' }}</el-tag>
          </div>
          <div class="bi-item"><span class="lb">在保类型</span>
            <el-tag :type="result.activeBenefitCount > 0 ? 'success' : 'info'" size="small" effect="dark">
              {{ result.activeBenefitCount }} 项
            </el-tag>
          </div>
        </div>
        <div v-else class="not-found">
          <el-empty description="未找到该身份证对应的住户档案，请确认身份证号是否正确" />
        </div>
      </div>

      <!-- 救助状态总览 -->
      <div class="section benefits" v-if="result && hasAnyBenefit">
        <div class="sec-title">💰 救助待遇总览</div>
        <div class="benefit-grid">
          <div v-if="result.dibao.exists" class="b-card" :class="{active: result.dibao.active}">
            <div class="b-head"><span class="b-ic">🛡️</span><b>低保</b><el-tag size="small" class="b-tag" :type="tagType(result.dibao.active)">{{ result.dibao.active ? '在保' : (result.dibao.status || '停保') }}</el-tag></div>
            <div class="b-body">
              <div class="b-money" v-if="result.dibao.active && result.dibao.monthlyAmount != null">¥ {{ result.dibao.monthlyAmount }}/月</div>
              <div class="b-row"><span>类型</span><b>{{ result.dibao.category || '-' }} <span v-if="result.dibao.isHead" class="pill-head">户主</span></b></div>
              <div class="b-row muted"><span>申请日</span><b>{{ result.dibao.approvalDate || '-' }}</b></div>
            </div>
          </div>
          <div v-if="result.tekun.exists" class="b-card" :class="{active: result.tekun.active}">
            <div class="b-head"><span class="b-ic">🏠</span><b>特困</b><el-tag size="small" class="b-tag" :type="tagType(result.tekun.active)">{{ result.tekun.active ? '在保' : (result.tekun.status || '停保') }}</el-tag></div>
            <div class="b-body">
              <div class="b-money" v-if="result.tekun.active && result.tekun.monthlyAmount != null">¥ {{ result.tekun.monthlyAmount }}<span v-if="result.tekun.careAmount != null"> + 护理 ¥{{ result.tekun.careAmount }}</span>/月</div>
              <div class="b-row"><span>类型</span><b>{{ result.tekun.tekunType || '-' }}</b></div>
              <div class="b-row"><span>护理等级</span><b>{{ result.tekun.careLevel || '-' }}</b></div>
            </div>
          </div>
          <div v-if="result.gaoling.exists" class="b-card" :class="{active: result.gaoling.active}">
            <div class="b-head"><span class="b-ic">👴</span><b>高龄补贴</b><el-tag size="small" class="b-tag" :type="tagType(result.gaoling.active)">{{ result.gaoling.active ? '在发' : (result.gaoling.status || '停发') }}</el-tag></div>
            <div class="b-body">
              <div class="b-money" v-if="result.gaoling.active && result.gaoling.monthlyAmount != null">¥ {{ result.gaoling.monthlyAmount }}/月</div>
              <div class="b-row"><span>年龄档位</span><b>{{ result.gaoling.ageCategory || '-' }}（{{ result.gaoling.age || '-' }}岁）</b></div>
            </div>
          </div>
          <div v-if="result.pension.exists" class="b-card" :class="{active: result.pension.hasPension}">
            <div class="b-head"><span class="b-ic">👷</span><b>养老待遇</b><el-tag size="small" class="b-tag" :type="tagType(result.pension.hasPension)">{{ result.pension.hasPension ? '有待遇' : (result.pension.insuranceStatus || '-') }}</el-tag></div>
            <div class="b-body">
              <div class="b-money" v-if="result.pension.hasPension && result.pension.monthlyAmount != null">¥ {{ result.pension.monthlyAmount }}/月</div>
              <div class="b-row"><span>险种</span><b>{{ result.pension.insuranceType || '-' }}</b></div>
            </div>
          </div>
          <div v-if="result.subsidy.exists" class="b-card" :class="{active: result.subsidy.livingStatus==='正常' || result.subsidy.nursingStatus==='正常'}">
            <div class="b-head"><span class="b-ic">💼</span><b>两项补贴</b><el-tag size="small" class="b-tag" type="success">有</el-tag></div>
            <div class="b-body">
              <div class="b-row"><span>生活补贴</span><b :class="{zero: result.subsidy.livingStatus !== '正常'}">{{ result.subsidy.livingAmount != null ? '¥'+result.subsidy.livingAmount + (result.subsidy.livingStatus!=='正常'?'(停)':'') : '-' }}</b></div>
              <div class="b-row"><span>护理补贴</span><b :class="{zero: result.subsidy.nursingStatus !== '正常'}">{{ result.subsidy.nursingAmount != null ? '¥'+result.subsidy.nursingAmount + (result.subsidy.nursingStatus!=='正常'?'(停)':'') : '-' }}</b></div>
              <div class="b-row muted"><span>残疾</span><b>{{ result.subsidy.disabilityCategory || '' }} {{ result.subsidy.disabilityLevel || '' }}</b></div>
            </div>
          </div>
          <div v-if="result.employment.exists" class="b-card" :class="{active: result.employment.employed}">
            <div class="b-head"><span class="b-ic">💼</span><b>就业</b><el-tag size="small" class="b-tag" :type="tagType(result.employment.employed)">{{ result.employment.employed ? '已就业' : (result.employment.employmentStatus || '未就业') }}</el-tag></div>
            <div class="b-body">
              <div class="b-money" v-if="result.employment.employed && result.employment.monthlyIncome != null">月收入 ¥{{ result.employment.monthlyIncome }}</div>
              <div class="b-row"><span>岗位</span><b>{{ result.employment.workType || '-' }}</b></div>
            </div>
          </div>
          <div v-if="result.disability.exists" class="b-card" :class="{active: !result.disability.expired}">
            <div class="b-head"><span class="b-ic">♿</span><b>残疾证</b><el-tag size="small" class="b-tag" :type="disabilityTagType(result.disability)">{{ result.disability.expired ? '已过期' : '有效' }}</el-tag></div>
            <div class="b-body">
              <div class="b-row"><span>类别/等级</span><b>{{ result.disability.category || '-' }} · {{ result.disability.level || '-' }}</b></div>
              <div class="b-row" v-if="result.disability.validityEnd"><span>到期日</span><b :class="{danger: result.disability.expired, warn: result.disability.expireSoon}">{{ result.disability.validityEnd }}<span v-if="result.disability.expired"> 已过期</span><span v-else-if="result.disability.expireSoon"> 剩{{ result.disability.daysToExpire }}天</span></b></div>
            </div>
          </div>
          <div v-if="result.child.exists" class="b-card" :class="{active: result.child.subsidyStatus==='正常'}">
            <div class="b-head"><span class="b-ic">🧒</span><b>困境儿童</b><el-tag size="small" class="b-tag" :type="tagType(result.child.subsidyStatus==='正常')">{{ result.child.subsidyStatus==='正常' ? '正常' : (result.child.subsidyStatus || '-') }}</el-tag></div>
            <div class="b-body">
              <div class="b-money" v-if="result.child.subsidyStandard != null">¥ {{ result.child.subsidyStandard }}</div>
              <div class="b-row"><span>类型</span><b>{{ result.child.childCategory || '-' }}</b></div>
            </div>
          </div>
        </div>
      </div>

      <!-- 家庭成员 -->
      <div v-if="result.family.length" class="section family">
        <div class="sec-title">👨‍👩‍👧‍👦 家庭成员（{{ result.family.length }}人）</div>
        <el-table :data="result.family" border size="small" height="220">
          <el-table-column prop="name" label="姓名" width="90" />
          <el-table-column prop="relation" label="关系" width="90" />
          <el-table-column prop="gender" label="性别" width="60" />
          <el-table-column prop="age" label="年龄" width="60" />
          <el-table-column prop="idCard" label="身份证" class-name="mono-col" />
          <el-table-column prop="roles" label="身份标签" />
          <el-table-column label="操作" width="90" align="center">
            <template #default="{ row }">
              <el-button size="small" link type="primary" @click="switchTo(row)">查看</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <template #footer>
      <div class="footer-hint">
        <el-icon><Key /></el-icon>
        快捷键 <kbd>Ctrl</kbd>+<kbd>K</kbd> 快速唤起
      </div>
      <el-button @click="visible = false">关闭</el-button>
    </template>
  </el-drawer>
</template>

<script setup>
import { ref, computed, nextTick, onMounted, onBeforeUnmount } from 'vue'
import { Search, Key } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import * as api from '../api/social'

const props = defineProps({ modelValue: Boolean })
const emit = defineEmits(['update:modelValue', 'lookup'])

const visible = computed({
  get: () => props.modelValue,
  set: (v) => emit('update:modelValue', v)
})

const cardInputRef = ref(null)
const queryCard = ref('')
const loading = ref(false)
const result = ref(null)

// 是否有任何待遇记录（用于控制整个 section 显示）
const hasAnyBenefit = computed(() => {
  if (!result.value) return false
  const r = result.value
  return !!(r.dibao?.exists || r.tekun?.exists || r.gaoling?.exists || r.pension?.exists
    || r.subsidy?.exists || r.employment?.exists || r.disability?.exists || r.child?.exists)
})

// 卡片 helper
function tagType(ok) { return ok ? 'success' : 'info' }
function disabilityTagType(d) {
  if (!d || !d.exists) return 'info'
  if (d.expired) return 'danger'
  if (d.expireSoon) return 'warning'
  return 'success'
}
const candidates = ref([])

function focusInput() {
  nextTick(() => cardInputRef.value?.focus())
}

// ===== 抽屉穿透：drawer append-to-body 后 wrapper 全屏挡点击 =====
function onDrawerOpened() {
  setTimeout(() => {
    const d = document.querySelector('.lookup-drawer.el-drawer')
    if (!d || !document.body.contains(d) || !d.parentElement) return
    d.parentElement.style.pointerEvents = 'none'
    d.style.pointerEvents = 'auto'
    focusInput()
  }, 50)
}

function reset() {
  queryCard.value = ''
  result.value = null
  candidates.value = []
}

// 点击候选列表里的某个人
function pickCandidate(c) {
  queryCard.value = c.idCard
  candidates.value = []
  doLookup(true)
}

// 从家庭成员切换查另一个人
function switchTo(row) {
  queryCard.value = row.idCard
  candidates.value = []
  doLookup(true)
}

async function doLookup(picked = false) {
  const kw = queryCard.value.trim()
  if (!kw) { ElMessage.warning('请输入姓名/身份证/手机号'); return }

  // 纯身份证号（15或18位）直接查详情接口
  const isIdCard = /^\d{17}[\dXx]$/.test(kw) || /^\d{15}$/.test(kw)
  if (isIdCard && !picked) {
    candidates.value = []
    loading.value = true
    try {
      const res = await api.lookupPerson(kw)
      result.value = res.data || res
      return
    } catch (e) {
      ElMessage.error('查询失败')
      return
    } finally {
      loading.value = false
    }
  }

  // 否则先走候选搜索
  loading.value = true
  try {
    const res = await api.searchPerson(kw)
    const list = res.data || res || []
    candidates.value = list
    if (list.length === 0) {
      ElMessage.info('未找到匹配的住户')
      result.value = null
    } else if (list.length === 1) {
      // 唯一命中，直接查详情
      queryCard.value = list[0].idCard
      const r = await api.lookupPerson(list[0].idCard)
      result.value = r.data || r
    } else {
      // 多个候选，展示列表让用户手动选
      result.value = null
    }
  } catch (e) {
    ElMessage.error('查询失败')
  } finally {
    loading.value = false
  }
}

// 快捷键已统一到 MainLayout 管理，这里不再监听

// 暴露方法给父组件
defineExpose({ open: () => emit('update:modelValue', true), doLookup: () => doLookup() })

// ===== 低保额外信息 =====
const extraDibao = (d) => d?.exists ? [
  `户主${d.isHead ? '(本人)' : ''}`,
  d.category,
  `保${d.householdSize ? d.householdSize + '人' : ''}`
].filter(Boolean).join(' · ') : ''
</script>



<style scoped>
.lookup-bar {
  display: flex; gap: 10px; margin-bottom: 18px;
}
.lookup-bar .el-input { flex: 1; max-width: 480px; }

/* 重名候选手动选择区 */
.cand-box {
  margin-top: 12px; padding: 12px 14px; background: #fffbeb;
  border: 1px solid #fde68a; border-radius: 8px;
}
.cand-tip { font-size: 13px; color: #92400e; margin-bottom: 10px; font-weight: 600; }
.cand-list { display: flex; flex-direction: column; gap: 6px; }
.cand-item {
  display: flex; align-items: center; gap: 8px;
  padding: 8px 12px; background: #fff; border: 1px solid #e5e7eb; border-radius: 6px;
  cursor: pointer; transition: all 0.15s;
}
.cand-item:hover { border-color: #667eea; background: #eef2ff; transform: translateX(2px); }
.cand-name { font-weight: 600; color: #111827; min-width: 60px; }
.cand-mono { font-family: 'SF Mono', Consolas, monospace; font-size: 12px; color: #6b7280; margin-left: auto; }
.cand-sub { font-size: 12px; color: #9ca3af; }

/* 重名候选表格 */
.cand-wrap { margin-top: 14px; }
.cand-hint {
  font-size: 13px; color: #374151; margin-bottom: 8px;
  padding: 8px 14px; background: #f0f4ff; border-left: 3px solid #667eea; border-radius: 4px;
}
.cand-hint b { color: #1d4ed8; font-size: 15px; margin: 0 2px; }
.cand-table :deep(tr) { cursor: pointer; }
.cand-table :deep(.el-table__row:hover > td) { background: #eef2ff !important; }
.cand-name { color: #111827; font-size: 13.5px; }
.cand-head { color: #374151; }
.cand-head.self { color: #059669; font-weight: 700; }
.cand-head.self::after { content: ' 👤'; font-size: 11px; }

/* MainLayout 里的按钮样式 */
.lookup-btn kbd {
  margin-left: 4px; background: rgba(255,255,255,.25);
  padding: 0 5px; border-radius: 3px; font-size: 10.5px; font-family: inherit;
}

.lookup-body { display: flex; flex-direction: column; gap: 16px; max-height: 70vh; overflow-y: auto; padding-right: 4px; }

.section { border: 1px solid #e5e7eb; border-radius: 10px; padding: 14px; background: #fafafa; }
.sec-title { font-weight: 700; color: #374151; margin-bottom: 12px; font-size: 14px; }

/* 基础信息 */
.bi-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 8px 16px; }
.bi-item { display: flex; align-items: center; gap: 6px; font-size: 13px; }
.bi-item.full { grid-column: span 4; }
.bi-item .lb { color: #6b7280; min-width: 72px; flex-shrink: 0; }
.bi-item b { color: #111827; font-weight: 600; }
.mono { font-family: 'SF Mono', Consolas, monospace; font-size: 12.5px; letter-spacing: 0.5px; }

.not-found { padding: 20px; }

/* 待遇卡片 */
.benefit-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 10px; }
.b-card {
  border: 1.5px solid #e5e7eb; border-radius: 10px; padding: 10px 12px;
  background: #fff; transition: all 0.2s;
}
.b-card.active { border-color: #10b981; background: linear-gradient(135deg, #ecfdf5 0%, #fff 60%); box-shadow: 0 2px 8px rgba(16,185,129,0.12); }
.b-card .b-head { display: flex; align-items: center; gap: 6px; margin-bottom: 8px; font-weight: 600; color: #374151; }
.b-card .b-ic { font-size: 16px; }
.b-card .b-tag { margin-left: auto; }
.b-card .b-empty { color: #9ca3af; font-size: 12px; padding: 6px 0; }
.b-card .b-row { display: flex; justify-content: space-between; align-items: center; font-size: 12.5px; padding: 2px 0; gap: 6px; }
.b-card .b-row span { color: #6b7280; }
.b-card .b-row b { color: #1f2937; font-size: 13px; }
.b-card .b-row b.zero { color: #d1d5db; font-weight: 400; }
.b-card .b-row b.warn { color: #f59e0b; }
.b-card .b-row b.danger { color: #ef4444; }
.b-card .b-row.muted span, .b-card .b-row.muted b { font-size: 11.5px; }
.b-card .b-money {
  font-size: 17px; font-weight: 700; color: #059669; padding: 6px 0 8px;
}
.b-card .b-money span { font-size: 12px; font-weight: 500; color: #6b7280; margin-left: 2px; }
.pill-head {
  display: inline-block; font-size: 10px; padding: 0 5px; border-radius: 8px;
  background: #dbeafe; color: #1d4ed8; margin-left: 4px; font-weight: 600;
}

.mono-col { font-family: 'SF Mono', Consolas, monospace; font-size: 12px; }

/* 抽屉内部 footer（替代 el-dialog 的 #footer slot） */
.drawer-footer {
  margin-top: 16px; padding-top: 12px; border-top: 1px solid #e5e7eb;
}
.footer-hint { color: #9ca3af; font-size: 12px; display: flex; align-items: center; gap: 4px; }
.footer-hint kbd {
  background: #f3f4f6; border: 1px solid #d1d5db; border-radius: 3px;
  padding: 1px 6px; font-size: 11px; font-family: inherit;
}
</style>