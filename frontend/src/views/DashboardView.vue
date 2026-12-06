<template>
  <div class="dashboard">

    <!-- ============ 区域 1：问候条（带 3px 彩色装饰线） ============ -->
    <header class="greet">
      <div class="greet-rainbow"></div>
      <div class="greet-left">
        <div class="greet-name">
          {{ greeting }}，<span class="name">{{ user.realName || user.username || '同事' }}</span>
          <span class="greet-year" v-if="businessYear">{{ businessYear }} 年度</span>
        </div>
        <div class="greet-sub">
          <span>{{ todayStr }}</span>
          <span class="dot">·</span>
          <span>{{ weekdayStr }}</span>
          <template v-if="totalTodos > 0">
            <span class="dot">·</span>
            <span class="greet-alert">
              <el-icon :size="13"><Warning /></el-icon>
              今日有 {{ totalTodos }} 项待办需处理
            </span>
          </template>
          <template v-else-if="loadingAll">
            <span class="dot">·</span>
            <span class="greet-checking">正在检查待办…</span>
          </template>
        </div>
      </div>
      <div class="greet-right">
        <el-button :icon="Refresh" circle @click="loadAll" :loading="loadingAll" />
      </div>
    </header>

    <!-- ============ 区域 2：核心指标（1 大 3 小） ============ -->
    <section class="kpi-row">
      <!-- 大卡：待办预警（视觉焦点） -->
      <div class="kpi kpi-main" @click="$router.push('/todo-warning')">
        <div class="kpi-main-left">
          <div class="kpi-main-value">{{ totalTodos || '—' }}</div>
          <div class="kpi-main-label">
            <el-icon :size="14"><Bell /></el-icon>
            今日待办预警
          </div>
        </div>
        <div class="kpi-main-tags" v-if="topTodoTags.length">
          <span v-for="(t, i) in topTodoTags" :key="i" class="kpi-main-tag" :style="{ background: t.color + '15', color: t.color, borderColor: t.color + '30' }">
            {{ t.label }} {{ t.count }}
          </span>
        </div>
        <div class="kpi-main-arrow">
          去处理 <el-icon><ArrowRight /></el-icon>
        </div>
      </div>

      <!-- 小卡：其余三个指标（带彩色左边条） -->
      <div class="kpi" v-for="k in kpiSmalls" :key="k.key" @click="k.route && $router.push(k.route)">
        <div class="kpi-bar" :style="{ background: k.color }"></div>
        <div class="kpi-body">
          <div class="kpi-label">{{ k.label }}</div>
          <div class="kpi-value">{{ k.value }}</div>
        </div>
        <div class="kpi-icon" :style="{ background: k.bg }">
          <el-icon :size="18" :style="{ color: k.color }"><component :is="k.icon" /></el-icon>
        </div>
      </div>
    </section>

    <!-- ============ 区域 3：快速入口 ============ -->
    <section class="section">
      <div class="section-head">
        <h3>常用入口</h3>
        <span class="section-sub">点击直接进入业务模块</span>
      </div>
      <div class="shortcuts">
        <div
          v-for="s in shortcuts"
          :key="s.route"
          class="shortcut"
          :class="{ hasBadge: s.badge, featured: s.featured }"
          @click="$router.push(s.route)"
        >
          <div class="sc-icon" :style="s.featured ? { background: s.bg, color: s.color } : {}">
            <el-icon :size="22"><component :is="s.icon" /></el-icon>
            <span v-if="s.badge" class="sc-badge" :style="{ background: s.badgeColor }">{{ s.badge > 99 ? '99+' : s.badge }}</span>
          </div>
          <div class="sc-name">{{ s.label }}</div>
          <div class="sc-desc">{{ s.desc }}</div>
          <div class="sc-hover-bg" v-if="s.color" :style="{ background: 'linear-gradient(135deg,' + s.color + '0a,' + s.color + '00)' }"></div>
        </div>
      </div>
    </section>

    <!-- ============ 区域 4：底部双栏 ============ -->
    <section class="bottom">
      <!-- 左：待办预警 -->
      <div class="panel panel-left">
        <div class="section-head">
          <h3>待办预警</h3>
          <el-button link type="primary" @click="$router.push('/todo-warning')">全部 &rsaquo;</el-button>
        </div>
        <div v-if="loadingAll" class="panel-loading">加载中...</div>
        <div v-else-if="todoCards.length" class="todo-list">
          <div
            v-for="c in todoCards.slice(0, 6)"
            :key="c.key"
            class="todo-item"
            @click="$router.push('/todo-warning')"
          >
            <span class="todo-count" :class="todoTone(c.tone)">{{ c.count }}</span>
            <span class="todo-text">
              <span class="todo-label">{{ c.label }}</span>
              <span class="todo-desc">{{ c.desc }}</span>
            </span>
            <el-icon class="todo-arrow"><ArrowRight /></el-icon>
          </div>
        </div>
        <div v-else class="panel-empty">
          <el-icon :size="32" color="#cbd5e1"><CircleCheck /></el-icon>
          <div>今日暂无待办</div>
        </div>
      </div>

      <!-- 右：最近操作 -->
      <div class="panel panel-right">
        <div class="section-head">
          <h3>最近操作</h3>
          <el-button link type="primary" @click="$router.push('/access')">审计日志 &rsaquo;</el-button>
        </div>
        <div v-if="loadingAll" class="panel-loading">加载中...</div>
        <div v-else-if="recentLogs.length" class="log-list">
          <div v-for="(log, idx) in recentLogs" :key="idx" class="log-item">
            <div class="log-main">
              <span class="log-user">{{ log.username }}</span>
              <span class="log-action">{{ log.action }}</span>
            </div>
            <div class="log-sub">
              <span class="log-module" @click="log.moduleRoute && $router.push(log.moduleRoute)">{{ log.module }}</span>
              <span class="log-time">{{ fmtTime(log.accessTime) }}</span>
            </div>
          </div>
        </div>
        <div v-else class="panel-empty">
          <el-icon :size="32" color="#cbd5e1"><Clock /></el-icon>
          <div>暂无操作记录</div>
        </div>
      </div>
    </section>

  </div>
</template>

<script setup>
import { ref, computed, onMounted, onActivated } from 'vue'
import { Refresh, ArrowRight, CircleCheck, Clock, Warning, Bell } from '@element-plus/icons-vue'
import { getUser } from '../utils/token'
import { isAdmin } from '../composables/usePerm'
import * as householdApi from '../api/household'
import { getTodoSummary, getDeathWarnings } from '../api/warning'
import { getBusinessYear } from '../api/system'
import { listAccessLogs } from '../api/accessLog'

const user = ref(getUser())
const loadingAll = ref(false)

// ========= 数据 =========
const householdSummary = ref({})
const todoCards = ref([])
const deathWarnings = ref(0)
const businessYear = ref('')
const recentLogs = ref([])
const adminOnly = isAdmin()

const today = new Date()
const todayStr = computed(() => `${today.getFullYear()}年${today.getMonth() + 1}月${today.getDate()}日`)
const weekdayStr = computed(() => ['星期日', '星期一', '星期二', '星期三', '星期四', '星期五', '星期六'][today.getDay()])
const greeting = computed(() => {
  const h = today.getHours()
  if (h < 6) return '凌晨好'
  if (h < 12) return '早上好'
  if (h < 14) return '中午好'
  if (h < 18) return '下午好'
  return '晚上好'
})

// ========= KPI 小卡（3 个，待办预警单独做大焦点卡） =========
const kpiSmalls = computed(() => {
  const s = householdSummary.value || {}
  return [
    { key: 'person', label: '居民总数', value: s.personCount ?? '—',  icon: 'UserFilled',   color: '#6366f1', bg: '#eef2ff', route: '/household' },
    { key: 'house',  label: '总户数',   value: s.householdCount ?? '—',  icon: 'HomeFilled', color: '#0891b2', bg: '#ecfeff', route: '/household' },
    { key: 'year',   label: '业务年度', value: businessYear.value || '—', icon: 'Calendar', color: '#059669', bg: '#ecfdf5', route: null },
  ]
})

// ========= 待办大卡的子标签（取前 3 个高优先级） =========
const TOP_TONE_COLORS = { danger: '#dc2626', warning: '#f59e0b', info: '#64748b' }
const topTodoTags = computed(() => {
  return (todoCards.value || [])
    .filter(c => c.count > 0)
    .sort((a, b) => (TOP_TONE_COLORS[b.tone] || '#64748b').localeCompare(TOP_TONE_COLORS[a.tone] || '#64748b'))
    .slice(0, 3)
    .map(c => ({ label: c.label, count: c.count, color: TOP_TONE_COLORS[c.tone] || '#64748b' }))
})

const totalTodos = computed(() => {
  return (todoCards.value || []).reduce((sum, c) => sum + (c.count || 0), 0) + deathWarnings.value
})

// ========= 快速入口（前 3 个重点项有彩色渐变背景） =========
const shortcuts = computed(() => {
  const todoMap = Object.fromEntries((todoCards.value || []).map(c => [c.key, c.count]))
  return [
    { route: '/household',          label: '居民档案', icon: 'UserFilled',    desc: '户籍基础信息',    featured: true, color: '#6366f1', bg: '#eef2ff', badge: 0 },
    { route: '/dibao',              label: '低保管理', icon: 'Warning',       desc: '低保对象台账',    featured: true, color: '#ef4444', bg: '#fef2f2', badge: todoMap.dibao_expiring || 0, badgeColor: '#dc2626' },
    { route: '/todo-warning',       label: '待办预警', icon: 'Bell',         desc: '死亡/临届/到期', featured: true, color: '#f97316', bg: '#fff7ed', badge: totalTodos.value || 0, badgeColor: '#dc2626' },
    { route: '/household-overview', label: '一户通',   icon: 'Grid',          desc: '全家待遇一览',    featured: false },
    { route: '/tekun',              label: '特困管理', icon: 'Odometer',      desc: '特困供养人员',    featured: false, badge: todoMap.tekun_expiring || 0, badgeColor: '#dc2626' },
    { route: '/medical',            label: '医保信息', icon: 'FirstAidKit',   desc: '参保状态核验',    featured: false },
    { route: '/pension',            label: '养老保险', icon: 'Wallet',        desc: '缴费与待遇',      featured: false },
    { route: '/employment',         label: '就业登记', icon: 'Briefcase',     desc: '就业失业管理',    featured: false },
    { route: '/data-check',         label: '数据体检', icon: 'Monitor',       desc: '数据质量校验',    featured: false },
  ]
})

function todoTone(tone) {
  const map = { danger: 'tone-danger', warning: 'tone-warning', info: 'tone-info' }
  return map[tone] || 'tone-info'
}

// ========= 最近操作日志 =========
const MODULE_ROUTES = {
  '居民': '/household', '医保': '/medical', '养老': '/pension', '低保': '/dibao', '特困': '/tekun',
  '补贴': '/subsidy', '高龄': '/gaoling', '残疾': '/disability', '就业': '/employment',
  '学生': '/student', '儿童': '/child', '审计': '/access', '数据体检': '/data-check', '用户': '/users'
}
function buildLogs(raw) {
  return (raw || []).slice(0, 5).map(l => ({
    username: l.username || l.user || '未知用户',
    action: l.action || l.description || '',
    module: l.module || l.resource || '',
    moduleRoute: MODULE_ROUTES[l.module] || null,
    accessTime: l.accessTime || l.createdAt || l.time
  }))
}
function fmtTime(t) {
  if (!t) return ''
  const d = new Date(t)
  const diff = (Date.now() - d.getTime()) / 1000
  if (diff < 60) return '刚刚'
  if (diff < 3600) return `${Math.floor(diff / 60)} 分钟前`
  if (diff < 86400) return `${Math.floor(diff / 3600)} 小时前`
  if (diff < 7 * 86400) return `${Math.floor(diff / 86400)} 天前`
  return `${d.getMonth() + 1}-${d.getDate()} ${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}

// ========= 数据加载 =========
async function loadAll() {
  loadingAll.value = true
  try {
    try {
      const hh = await householdApi.searchHousehold({ keyword: '', page: 1, size: 1 })
      householdSummary.value = hh.summary || {}
    } catch { /* summary 拿不到也不影响其他模块 */ }

    try {
      const td = await getTodoSummary()
      todoCards.value = (td && td.data) || []
    } catch { todoCards.value = [] }

    try {
      const dw = await getDeathWarnings()
      if (dw && dw.success) {
        const keys = ['dibao', 'tekun', 'disability', 'subsidy', 'gaoling', 'pension']
        deathWarnings.value = keys.reduce((s, k) => s + ((dw[k] || []).length), 0)
      }
    } catch { /* 忽略 */ }

    try {
      const yr = await getBusinessYear()
      businessYear.value = (yr && yr.year) ? String(yr.year) : ''
    } catch { /* 忽略 */ }

    if (adminOnly) {
      try {
        const al = await listAccessLogs({ page: 1, size: 5 })
        recentLogs.value = buildLogs(al && al.data)
      } catch { recentLogs.value = [] }
    }

  } finally {
    loadingAll.value = false
  }
}

onMounted(loadAll)
onActivated(loadAll)
</script>

<style scoped>
/* ========== 整体 ========== */
.dashboard { display: flex; flex-direction: column; gap: 22px; max-width: 1400px; margin: 0 auto; }

/* ========== 区域 1：问候条 ========== */
.greet { position: relative; display: flex; align-items: center; justify-content: space-between; padding: 10px 2px 6px; }
.greet-rainbow {
  position: absolute; top: 0; left: 0; right: 0; height: 3px;
  background: linear-gradient(90deg, #6366f1, #0ea5e9, #10b981, #f59e0b, #ef4444);
  border-radius: 2px;
}
.greet-left { display: flex; flex-direction: column; gap: 4px; }
.greet-name { font-size: 24px; font-weight: 700; color: #0f172a; letter-spacing: -.02em; }
.greet-name .name { color: #6366f1; }
.greet-year {
  font-size: 12px; font-weight: 600; color: #059669;
  background: #ecfdf5; padding: 2px 10px; border-radius: 4px;
  margin-left: 10px; letter-spacing: .02em;
}
.greet-sub { font-size: 13px; color: #64748b; display: flex; align-items: center; gap: 2px; }
.greet-sub .dot { color: #cbd5e1; margin: 0 6px; }
.greet-alert {
  color: #dc2626; font-weight: 600;
  display: inline-flex; align-items: center; gap: 3px;
}
.greet-checking { color: #94a3b8; }

/* ========== 区域 2：KPI（1 大 3 小） ========== */
.kpi-row { display: grid; grid-template-columns: 1.4fr 1fr 1fr 1fr; gap: 14px; }

/* --- 大卡：待办预警 --- */
.kpi-main {
  position: relative; overflow: hidden;
  padding: 20px 22px; border-radius: 14px;
  background: linear-gradient(135deg, #fef2f2 0%, #fff7ed 60%, #fff1f2 100%);
  border: 1px solid #fee2e2;
  cursor: pointer; transition: all .2s;
  display: flex; align-items: center; gap: 18px;
}
.kpi-main::before {
  content: ''; position: absolute; top: -30px; right: -30px;
  width: 140px; height: 140px; border-radius: 50%;
  background: radial-gradient(circle, rgba(239,68,68,.12) 0%, transparent 70%);
}
.kpi-main:hover { box-shadow: 0 8px 24px rgba(220,38,38,.12); transform: translateY(-1px); }
.kpi-main-left { display: flex; flex-direction: column; gap: 6px; flex-shrink: 0; }
.kpi-main-value {
  font-size: 42px; font-weight: 800; color: #dc2626;
  font-variant-numeric: tabular-nums; line-height: 1; letter-spacing: -.02em;
}
.kpi-main-label {
  font-size: 13px; font-weight: 600; color: #991b1b;
  display: inline-flex; align-items: center; gap: 4px;
}
.kpi-main-tags {
  display: flex; flex-wrap: wrap; gap: 6px; flex: 1;
}
.kpi-main-tag {
  font-size: 12px; font-weight: 600; padding: 4px 10px; border-radius: 6px;
  border: 1px solid;
}
.kpi-main-arrow {
  font-size: 13px; color: #dc2626; font-weight: 600;
  display: flex; align-items: center; gap: 2px; flex-shrink: 0;
  transition: transform .2s;
}
.kpi-main:hover .kpi-main-arrow { transform: translateX(3px); }

/* --- 小卡 --- */
.kpi {
  position: relative; overflow: hidden;
  display: flex; align-items: center; gap: 14px;
  padding: 18px 20px;
  background: #fff; border-radius: 12px;
  box-shadow: 0 1px 2px rgba(0,0,0,.04);
  transition: box-shadow .15s, transform .15s;
  cursor: pointer;
}
.kpi:hover { box-shadow: 0 4px 14px rgba(0,0,0,.06); transform: translateY(-1px); }
.kpi-bar {
  position: absolute; left: 0; top: 0; bottom: 0; width: 4px;
  border-radius: 12px 0 0 12px;
}
.kpi-body { flex: 1; min-width: 0; }
.kpi-label { font-size: 12px; color: #94a3b8; font-weight: 500; }
.kpi-value {
  font-size: 28px; font-weight: 700; color: #1e293b;
  font-variant-numeric: tabular-nums; line-height: 1.2;
  margin-top: 2px;
}
.kpi-icon {
  width: 42px; height: 42px; border-radius: 10px;
  display: flex; align-items: center; justify-content: center; flex-shrink: 0;
}

/* ========== 通用 section 头部 ========== */
.section-head { display: flex; align-items: baseline; justify-content: space-between; margin-bottom: 12px; }
.section-head h3 { font-size: 15px; font-weight: 600; color: #334155; margin: 0; }
.section-sub { font-size: 12px; color: #94a3b8; }

/* ========== 区域 3：快速入口九宫格 ========== */
.shortcuts { display: grid; grid-template-columns: repeat(9, 1fr); gap: 10px; }
.shortcut {
  position: relative; overflow: hidden;
  display: flex; flex-direction: column; align-items: center; gap: 6px;
  padding: 18px 8px 14px;
  background: #fff; border-radius: 12px;
  border: 1px solid transparent;
  box-shadow: 0 1px 2px rgba(0,0,0,.03);
  cursor: pointer;
  transition: all .18s ease;
}
.sc-hover-bg {
  position: absolute; inset: 0; opacity: 0;
  transition: opacity .2s ease;
  pointer-events: none;
}
.shortcut:hover .sc-hover-bg { opacity: 1; }
.shortcut:hover {
  border-color: #e2e8f0; transform: translateY(-2px);
  box-shadow: 0 6px 16px rgba(0,0,0,.08);
}
.shortcut.featured:hover {
  box-shadow: 0 8px 20px rgba(99,102,241,.12);
  border-color: #c7d2fe;
}
.sc-icon {
  position: relative; z-index: 1;
  width: 44px; height: 44px; border-radius: 12px;
  display: flex; align-items: center; justify-content: center;
  background: #f1f5f9; color: #64748b;
  transition: transform .18s ease;
}
.shortcut.featured .sc-icon { box-shadow: 0 3px 10px rgba(99,102,241,.15); }
.shortcut:hover .sc-icon { transform: scale(1.05); }
.sc-badge {
  position: absolute; top: -2px; right: -2px;
  min-width: 18px; height: 18px; padding: 0 5px; border-radius: 9px;
  font-size: 11px; font-weight: 700; color: #fff;
  display: flex; align-items: center; justify-content: center;
  border: 2px solid #fff; line-height: 1;
  box-shadow: 0 2px 6px rgba(0,0,0,.15);
}
.sc-name { font-size: 13px; font-weight: 600; color: #334155; z-index: 1; }
.sc-desc { font-size: 11px; color: #94a3b8; text-align: center; z-index: 1; }

/* ========== 区域 4：底部双栏 ========== */
.bottom { display: grid; grid-template-columns: 2fr 1fr; gap: 14px; }
.panel {
  background: #fff; border-radius: 12px; padding: 18px 20px;
  box-shadow: 0 1px 2px rgba(0,0,0,.04);
}
.panel-loading, .panel-empty {
  padding: 40px; text-align: center; color: #94a3b8; font-size: 13px;
  display: flex; flex-direction: column; align-items: center; gap: 8px;
}

/* --- 待办列表 --- */
.todo-list { display: flex; flex-direction: column; gap: 2px; }
.todo-item {
  position: relative;
  display: flex; align-items: center; gap: 12px;
  padding: 12px 10px 12px 14px; border-radius: 8px;
  cursor: pointer; transition: background .12s;
  border-left: 3px solid transparent;
}
.todo-item:hover { background: #f8fafc; border-left-color: #6366f1; }
.todo-count {
  font-size: 18px; font-weight: 700; font-variant-numeric: tabular-nums;
  min-width: 36px; text-align: center;
}
.tone-danger { color: #dc2626; }
.tone-warning { color: #f59e0b; }
.tone-info { color: #64748b; }
.todo-text { flex: 1; display: flex; flex-direction: column; gap: 2px; min-width: 0; }
.todo-label { font-size: 14px; font-weight: 600; color: #334155; }
.todo-desc { font-size: 12px; color: #94a3b8; }
.todo-arrow { color: #cbd5e1; font-size: 14px; transition: color .12s, transform .12s; }
.todo-item:hover .todo-arrow { color: #6366f1; transform: translateX(2px); }

/* --- 最近操作 --- */
.log-list { display: flex; flex-direction: column; }
.log-item { padding: 11px 0; border-bottom: 1px solid #f1f5f9; }
.log-item:last-child { border-bottom: none; }
.log-main { display: flex; align-items: baseline; gap: 6px; font-size: 13px; }
.log-user { font-weight: 600; color: #334155; }
.log-action { color: #64748b; }
.log-sub { display: flex; justify-content: space-between; font-size: 12px; margin-top: 3px; }
.log-module {
  color: #6366f1; cursor: pointer; padding: 1px 8px; border-radius: 4px;
  font-weight: 500; transition: all .12s;
}
.log-module:hover { background: #eef2ff; }
.log-time { color: #94a3b8; font-variant-numeric: tabular-nums; }

/* ========== 响应式 ========== */
@media (max-width: 1200px) {
  .kpi-row { grid-template-columns: 1fr 1fr; }
}
@media (max-width: 1100px) {
  .shortcuts { grid-template-columns: repeat(5, 1fr); }
}
@media (max-width: 860px) {
  .kpi-row { grid-template-columns: 1fr; }
  .shortcuts { grid-template-columns: repeat(3, 1fr); }
  .bottom { grid-template-columns: 1fr; }
}
</style>