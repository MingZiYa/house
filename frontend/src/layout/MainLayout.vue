<template>
  <el-container class="shell" :style="themeVars">
    <!-- 全局顶部细进度条：任意请求进行中即显示 -->
    <div class="top-progress" v-show="loadingVisible" aria-hidden="true"></div>

    <!-- 移动端遮罩：点击关闭抽屉 -->
    <div v-if="isMobile" class="nav-mask" :class="{ show: mobileOpen }" @click="mobileOpen = false"></div>

    <!-- ===== 侧边栏 ===== -->
    <el-aside :width="asideWidth" class="aside" :class="{ 'mobile-open': mobileOpen, mini: sidebarMini && !isMobile }">
      <div class="brand">
        <div class="brand-badge"><el-icon :size="20"><HomeFilled /></el-icon></div>
        <div class="brand-txt" v-show="!sidebarMini">
          <div class="brand-title">x</div>
          <div class="brand-sub">Household Console</div>
        </div>
      </div>

      <el-menu
        class="menu-wrap"
        :default-active="route.path"
        :collapse="sidebarMini"
        :collapse-transition="false"
        :unique-opened="false"
        background-color="transparent"
        text-color="#c2cee2"
        active-text-color="#ffffff"
        @select="onMenuSelect">
        <template v-for="g in visibleGroups" :key="g.label">
          <!-- 只有一个子项的分组：直接渲染为菜单项（不用套 sub-menu） -->
          <el-menu-item v-if="g.items.length === 1" :index="g.items[0]"
                        :title="isExternal(g.items[0]) ? labelOf(g.items[0]) + '（新窗口打开）' : labelOf(g.items[0])">
            <el-icon><component :is="g.icon" /></el-icon>
            <template #title>{{ g.label === '工作台' ? labelOf(g.items[0]) : g.label }}</template>
          </el-menu-item>
          <!-- 多子项的分组：用 sub-menu 可折叠 -->
          <el-sub-menu v-else :index="g.label" popper-class="sub-menu-popper">
            <template #title>
              <el-icon><component :is="g.icon" /></el-icon>
              <span>{{ g.label }}</span>
            </template>
            <el-menu-item v-for="p in g.items" :key="p" :index="p"
                          :title="isExternal(p) ? labelOf(p) + '（新窗口打开）' : labelOf(p)">
              <el-icon><component :is="iconOf(p)" /></el-icon>
              <template #title>{{ labelOf(p) }}<span v-if="isExternal(p)" class="m-ext"><el-icon :size="12"><Top /></el-icon></span></template>
            </el-menu-item>
          </el-sub-menu>
        </template>
      </el-menu>

      <div class="aside-foot">
        <button class="edge-btn" :title="sidebarMini ? '展开侧栏' : '收起侧栏'" @click="sidebarMini = !sidebarMini">
          <span class="eb-arrow">{{ sidebarMini ? '›' : '‹' }}</span>
          <span class="eb-txt" v-show="!sidebarMini">收起侧栏</span>
        </button>
      </div>
    </el-aside>

    <!-- ===== 主区 ===== -->
    <el-container class="body">
      <el-header class="header">
        <div class="head-left">
          <button class="nav-toggle" @click="mobileOpen = true" aria-label="菜单">☰</button>
          <div class="crumbs">
            <el-breadcrumb separator="/">
              <el-breadcrumb-item :to="{ path: '/' }">首页</el-breadcrumb-item>
              <el-breadcrumb-item v-if="$route.meta.title && $route.path !== '/'">{{ $route.meta.title }}</el-breadcrumb-item>
            </el-breadcrumb>
          </div>
        </div>

        <div class="head-right">
          <div class="head-title">
            <span class="t">{{ $route.meta.title || '居民信息管理平台' }}</span>
            <span class="s">{{ $route.meta.subtitle || '民政救助 · 一人一档 · 数据联动' }}</span>
          </div>
          <div class="head-glass">
            <!-- 一证通查按钮 -->
            <el-button size="small" class="lookup-btn" @click="lookupVisible = true">
              <el-icon><Search /></el-icon>
              <span>一证通查</span>
              <kbd>Ctrl+K</kbd>
            </el-button>
            <!-- 快速搜索按钮 -->
            <el-button size="small" class="lookup-btn" @click="quickSearchVisible = true">
              <el-icon><Search /></el-icon>
              <span>快速搜索</span>
              <kbd>Ctrl+Shift+K</kbd>
            </el-button>
            <YearSwitch />
            <DeathBadge />
            <i class="head-dot" :style="{ background: currentTheme.primary }"></i>
            <el-dropdown trigger="click" size="small" @command="onUserCmd">
              <span class="user-chip" :title="user.realName || user.username">
                <el-icon :size="15"><User /></el-icon> {{ user.realName || user.username || '未登录' }}
              </span>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="pwd">修改密码</el-dropdown-item>
                  <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
                </el-dropdown-menu>
              </template>

            </el-dropdown>
          </div>
        </div>
      </el-header>

    <!-- 一证通查全局弹窗 -->
    <PersonLookupDialog v-model="lookupVisible" @lookup="onQuickLookup" />
    <!-- 全局快速搜索 -->
    <QuickSearchDialog v-model="quickSearchVisible" />

      <!-- 标签条：开过的页面留在这里，切走只隐藏不销毁 -->
      <div class="tabstrip">
        <div class="strip-scroll" @wheel="onStripWheel">
          <div class="chip" :class="{ on: isActive({ path: '/' }) }" @click="push('/')" title="工作台">
            <span class="cdot" :style="chipDot('/')"></span><span class="ctxt"><el-icon :size="14"><HomeFilled /></el-icon>&nbsp;工作台</span>
          </div>
          <div v-for="t in tabs" :key="t.path" class="chip"
               :class="{ on: isActive(t) }"
               :style="isActive(t) ? { background: `linear-gradient(135deg, ${themeOf(t.path).primary}, ${themeOf(t.path).dark})` } : {}"
               @click="push(t.path)" :title="labelOf(t.path)">
            <span class="cdot" :style="chipDot(t.path)"></span>
            <span class="ctxt"><el-icon :size="14"><component :is="iconOf(t.path)" /></el-icon>&nbsp;{{ labelOf(t.path) }}</span>
            <button class="cx" @click.stop="closeTab(t.path)" title="关闭（Ctrl/⌘+W）">×</button>
          </div>
        </div>
        <el-dropdown trigger="click" size="small" @command="onTabTool">
          <button class="strip-tools" title="标签操作">
            ⋯<em v-if="tabs.length" class="st-badge">{{ tabs.length }}</em>
          </button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="refresh">↻ 刷新当前页</el-dropdown-item>
              <el-dropdown-item command="others">关闭其他</el-dropdown-item>
              <el-dropdown-item command="all">关闭全部</el-dropdown-item>
              <el-dropdown-item command="newtab" divided>🗗 在新浏览器标签打开</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>

      <el-main class="main">
        <router-view v-slot="{ Component }">
          <transition name="fade-slide" mode="out-in">
            <!-- ★ 缓存键用 route.path：KeepAlive 认 vnode.key，各 View 无需声明 name -->
            <keep-alive :max="14">
              <component :is="Component" :key="keyOf(route.path)" />
            </keep-alive>
          </transition>
        </router-view>
      </el-main>
    </el-container>

    <!-- 修改自己密码：成功后强制重新登录 -->
    <el-dialog v-model="pwdVisible" title="修改密码" width="400px" append-to-body>
      <el-form :model="pwdForm" label-width="90px">
        <el-form-item label="原密码" required>
          <el-input v-model="pwdForm.old" type="password" show-password placeholder="请输入原密码" />
        </el-form-item>
        <el-form-item label="新密码" required>
          <el-input v-model="pwdForm.next" type="password" show-password placeholder="至少 6 位" />
        </el-form-item>
        <el-form-item label="确认新密码" required>
          <el-input v-model="pwdForm.confirm" type="password" show-password placeholder="再次输入新密码"
                    @keyup.enter="submitPwd" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="pwdVisible = false">取消</el-button>
        <el-button type="primary" :loading="pwdSaving" @click="submitPwd">保存</el-button>
      </template>
    </el-dialog>
  </el-container>
</template>

<script setup>
import { ref, reactive, computed, watch, onMounted, onBeforeUnmount } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { loadingVisible } from '../api/progress'
import { getUser, logout, changePassword, syncMe } from '../api/auth'
import { isAdmin } from '../composables/usePerm'
import DeathBadge from '../components/DeathBadge.vue'
import YearSwitch from '../components/YearSwitch.vue'
import PersonLookupDialog from '../components/PersonLookupDialog.vue'
import QuickSearchDialog from '../components/QuickSearchDialog.vue'
import { Search, HomeFilled, Files, Present, User, DataAnalysis, Tools, Lock, Link, Top } from '@element-plus/icons-vue'

const route = useRoute()
const router = useRouter()
const sidebarMini = ref(false)   // true=侧栏整体折叠（72px 小图标态）
const isMobile = ref(false)
const mobileOpen = ref(false)
const user = ref(getUser())

// ===== 一证通查弹窗 =====
const lookupVisible = ref(false)
const quickSearchVisible = ref(false)
const globalLookupCard = ref('')
function openLookup() {
  const card = globalLookupCard.value.trim()
  lookupVisible.value = true
  if (card) {
    // 等弹窗渲染完自动查询
    setTimeout(() => window.$personLookupApi?.doLookup(), 200)
  }
}
function onQuickLookup(card) {
  globalLookupCard.value = card
  lookupVisible.value = true
  setTimeout(() => window.$personLookupApi?.doLookup(), 200)
}

// ===== 修改自己密码 =====
const pwdVisible = ref(false)
const pwdSaving = ref(false)
const pwdForm = reactive({ old: '', next: '', confirm: '' })

function onUserCmd(cmd) {
  if (cmd === 'pwd') {
    Object.assign(pwdForm, { old: '', next: '', confirm: '' })
    pwdVisible.value = true
    return
  }
  if (cmd === 'logout') {
    logout().finally(() => router.replace('/login'))
  }
}

async function submitPwd() {
  if (!pwdForm.old || !pwdForm.next || !pwdForm.confirm) { ElMessage.warning('请填写完整'); return }
  if (pwdForm.next.length < 6) { ElMessage.warning('新密码至少 6 位'); return }
  if (pwdForm.next !== pwdForm.confirm) { ElMessage.warning('两次输入的新密码不一致'); return }
  pwdSaving.value = true
  try {
    await changePassword(pwdForm.old, pwdForm.next)
    ElMessage.success('密码已修改，请用新密码重新登录')
    pwdVisible.value = false
    await logout()             // 等清完 token 再跳，避免被守卫弹回
    router.replace('/login')
  } catch { /* 原密码错误等，拦截器已弹错 */ } finally {
    pwdSaving.value = false
  }
}

// 主题色沿用原 static/css 项目映射，保证视觉连续性
const MENUS = [
  { path: '/',               icon: 'HomeFilled',     label: '工作台',        theme: { primary: '#6366f1', dark: '#4338ca' } },
  { path: '/household',      icon: 'UserFilled',     label: '户籍档案',      theme: { primary: '#667eea', dark: '#4c51bf' } },
  { path: '/financial',      icon: 'CreditCard',     label: '金融账户',      theme: { primary: '#10b981', dark: '#059669' } },
  { path: '/medical',        icon: 'FirstAidKit',    label: '参保登记',      theme: { primary: '#10b981', dark: '#059669' } },
  { path: '/medical-collection', icon: 'Tickets',   label: '参保缴费',      theme: { primary: '#0d9488', dark: '#0f766e' } },
  { path: '/medical-analysis', icon: 'TrendCharts',  label: '参保统计',      theme: { primary: '#059669', dark: '#047857' } },
  { path: '/pension',        icon: 'Wallet',         label: '养老待遇',      theme: { primary: '#f59e0b', dark: '#d97706' } },
  { path: '/pension-payment', icon: 'Tickets',      label: '养老缴费记录',      theme: { primary: '#d97706', dark: '#b45309' } },
  { path: '/dibao',          icon: 'Warning',        label: '最低生活保障',  theme: { primary: '#ef4444', dark: '#dc2626' } },
  { path: '/dibao-detail',   icon: 'House',          label: '低保户详情',    theme: { primary: '#e11d48', dark: '#be123c' } },
  { path: '/subsidy',        icon: 'Present',        label: '残疾人两项补贴', theme: { primary: '#14b8a6', dark: '#0d9488' } },
  { path: '/tekun',          icon: 'Odometer',       label: '特困人员救助',  theme: { primary: '#f59e0b', dark: '#d97706' } },
  { path: '/gaoling',        icon: 'Medal',          label: '高龄老人津贴',  theme: { primary: '#8b5cf6', dark: '#6d28d9' } },
  { path: '/disability',     icon: 'Document',       label: '残疾人管理',    theme: { primary: '#3b82f6', dark: '#2563eb' } },
  { path: '/child',          icon: 'User',           label: '困境儿童',      theme: { primary: '#ec4899', dark: '#be185d' } },
  { path: '/birth',          icon: 'MagicStick',     label: '新生儿管理',    theme: { primary: '#06b6d4', dark: '#0891b2' } },
  { path: '/student',        icon: 'Reading',        label: '大学生信息',    theme: { primary: '#0ea5e9', dark: '#0284c7' } },
  { path: '/employment',     icon: 'Briefcase',      label: '就业登记',      theme: { primary: '#22c55e', dark: '#15803d' } },
  { path: '/employment-analysis', icon: 'TrendCharts', label: '就业统计',     theme: { primary: '#059669', dark: '#047857' } },
  { path: '/todo-warning',   icon: 'Bell',           label: '待办提醒',      theme: { primary: '#f97316', dark: '#ea580c' } },
  { path: '/household-overview', icon: 'Grid',      label: '一户通',        theme: { primary: '#0891b2', dark: '#0e7490' } },
  { path: '/users',          icon: 'Lock',           label: '用户管理',      theme: { primary: '#6366f1', dark: '#4338ca' } },
  { path: '/access',         icon: 'Lock',           label: '访问日志',      theme: { primary: '#0f766e', dark: '#115e59' } },
  { path: '/data-check',     icon: 'Monitor',        label: '数据核查',      theme: { primary: '#b91c1c', dark: '#7f1d1d' } },
  { path: '/social-analysis', icon: 'DataAnalysis',  label: '救助数据统计',  theme: { primary: '#be185d', dark: '#9d174d' } },
  { path: '/distribution-analysis', icon: 'TrendCharts', label: '救助对象分布', theme: { primary: '#059669', dark: '#047857' } },
  { path: '/proof',          icon: 'DocumentCopy',   label: '证明开具',      theme: { primary: '#ec4899', dark: '#be185d' } },
  { path: '/help',           icon: 'Reading',        label: '使用帮助',      theme: { primary: '#667eea', dark: '#4c51bf' } },

  { path: '/ext-yibao',      icon: 'Link',           label: '医保服务平台',  external: true, href: 'https://pss.ybj.hunan.gov.cn/hsa-gw/#/login', theme: { primary: '#0891b2', dark: '#0e7490' } },
  { path: '/ext-renshe',     icon: 'OfficeBuilding', label: '人社服务平台',  external: true, href: 'https://ggfw.rst.hunan.gov.cn/neaf-base/#/login', theme: { primary: '#f97316', dark: '#ea580c' } },
  { path: '/ext-dangjian',   icon: 'Flag',           label: '党建基层治理',  external: true, href: 'https://zqsq.mca.gov.cn/CAFP/LEAP/Login/00/CAFP/Login.html', theme: { primary: '#dc2626', dark: '#b91c1c' } },
]

// 侧栏分区（按民政/社保业务域分组）
const GROUPS = [
  { label: '工作台',       icon: 'HomeFilled',    items: ['/', '/todo-warning', '/household-overview'] },
  { label: '居民档案',     icon: 'Files',         items: ['/household', '/financial', '/student', '/birth'] },
  { label: '医疗保障',     icon: 'FirstAidKit',   items: ['/medical', '/medical-collection', '/medical-analysis'] },
  { label: '养老保障',     icon: 'Wallet',        items: ['/pension', '/pension-payment'] },
  { label: '社会救助',     icon: 'Present',       items: ['/dibao', '/dibao-detail', '/tekun', '/gaoling', '/subsidy', '/child'] },
  { label: '残疾人管理',   icon: 'Document',      items: ['/disability'] },
  { label: '就业服务',     icon: 'Briefcase',     items: ['/employment', '/employment-analysis'] },
  { label: '数据统计',     icon: 'DataAnalysis',  items: ['/social-analysis', '/distribution-analysis'] },
  { label: '便民工具',     icon: 'Tools',         items: ['/proof', '/help'] },
  { label: '系统管理',     icon: 'Lock',          items: ['/users', '/access', '/data-check'] },
  { label: '外部系统',     icon: 'Link',          items: ['/ext-yibao', '/ext-renshe', '/ext-dangjian'] }
]

// ===== 菜单选择 =====
function onMenuSelect(index) {
  const m = metaOf(index)
  if (m?.external) { window.open(m.href, '_blank', 'noopener'); return }
  if (index !== route.path) router.push(index)
}

// ===== 侧栏整体折叠状态（记忆到 localStorage）=====
sidebarMini.value = (() => {
  try { return localStorage.getItem('house.sidebar.mini') === '1' } catch { return false }
})()
watch(sidebarMini, (v) => {
  try { localStorage.setItem('house.sidebar.mini', v ? '1' : '0') } catch {}
})

// 用户管理仅 ADMIN 可见；非管理员从侧栏剔除该分区
// ★ 改成走 usePerm 的 isAdmin：它读的是同步后的本地 user，与 v-perm 指令同一判定源，
//   不会出现「菜单看得见但页面按钮全没」这种自相矛盾的界面。
const isAdminUser = computed(() => isAdmin())
const ADMIN_ONLY = ['/users', '/access', '/data-check']
const visibleGroups = computed(() => {
  if (isAdminUser.value) return GROUPS
  return GROUPS
    .map((g) => ({ ...g, items: g.items.filter((p) => !ADMIN_ONLY.includes(p)) }))
    .filter((g) => g.items.length)
})
// 分组条数徽章：折叠态隐藏（没有文字可对照，出现数字反而误导）

const HOME = '/'
const metaOf = (p) => MENUS.find((m) => m.path === p) || { label: p, icon: 'Monitor', theme: { primary: '#667eea', dark: '#4c51bf' } }
const labelOf = (p) => metaOf(p).label
const iconOf = (p) => metaOf(p).icon
const themeOf = (p) => metaOf(p).theme
const isActive = (m) => m.path === route.path
const push = (p) => { if (p !== route.path) router.push(p) }
const isExternal = (p) => !!metaOf(p).external

// 未选中的胶囊用模块色点标识，选中的胶囊整颗渐变、白点
const chipDot = (p) => isActive({ path: p }) ? {} : { background: themeOf(p).primary }

// ===== 标签：首页常驻不进列表，其余按打开顺序排在条上 =====
const tabs = ref([])
const nonce = reactive({})               // path -> 版本号；关闭/刷新时 +1，缓存键随之失效
const keyOf = (p) => `${p}#${nonce[p] || 0}`

watch(() => route.path, (p) => {
  if (p === HOME) return
  if (!tabs.value.some((t) => t.path === p)) tabs.value.push({ path: p })
}, { immediate: true })

function closeTab(p) {
  const i = tabs.value.findIndex((t) => t.path === p)
  if (i < 0) return
  tabs.value.splice(i, 1)
  nonce[p] = (nonce[p] || 0) + 1          // 关掉的页彻底丢缓存，重开是干净新页
  if (p === route.path) push(tabs.value.length ? tabs.value[Math.max(0, i - 1)].path : HOME)
}
function onTabTool(cmd) {
  if (cmd === 'refresh') { nonce[route.path] = (nonce[route.path] || 0) + 1; return }
  if (cmd === 'newtab') { window.open(router.resolve(route.fullPath).href, '_blank'); return }
  const keep = cmd === 'others' ? tabs.value.filter((t) => t.path === route.path) : []
  tabs.value.forEach((t) => { if (!keep.includes(t)) nonce[t.path] = (nonce[t.path] || 0) + 1 })
  tabs.value = keep
  if (!keep.some((t) => t.path === route.path)) push(HOME)
}
// 标签条：竖向滚轮/触控板横向滑动都转成横向滚动，超出时靠边缘渐隐提示
function onStripWheel(e) {
  const el = e.currentTarget
  if (!el || el.scrollWidth <= el.clientWidth) return
  el.scrollLeft += Math.abs(e.deltaY) > Math.abs(e.deltaX) ? e.deltaY : e.deltaX
  e.preventDefault()
}

// 移动端固定用抽屉（248px），桌面端跟随 collapsed
const asideWidth = computed(() => (isMobile.value ? '248px' : sidebarMini.value ? '72px' : '248px'))
function onResize() {
  isMobile.value = window.innerWidth <= 768
  if (!isMobile.value) mobileOpen.value = false
}
function onKey(e) {
  const mod = e.ctrlKey || e.metaKey
  if (mod && e.shiftKey && e.key.toLowerCase() === 'k') {
    e.preventDefault()
    quickSearchVisible.value = !quickSearchVisible.value
    return
  }
  if (mod && !e.shiftKey && e.key.toLowerCase() === 'k') {
    e.preventDefault()
    lookupVisible.value = !lookupVisible.value
    return
  }
  if (mod && /w/i.test(e.key || '') && route.path !== HOME) { e.preventDefault(); closeTab(route.path) }
}
onMounted(() => {
  onResize()
  window.addEventListener('resize', onResize)
  window.addEventListener('keydown', onKey)
  // 权限是管理员在另一台机器上改的，本地那份必然过期。拉一次同步，
  // 顺带把 user 刷成最新，让上面那些 computed 跟着变。
  syncMe().then((u) => { if (u) user.value = u })
})
onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  window.removeEventListener('keydown', onKey)
})
// 移动端切页后自动关抽屉
watch(() => route.path, () => { mobileOpen.value = false })

const currentTheme = computed(() => route.meta.theme || { primary: '#667eea', dark: '#4c51bf', rgb: '102,126,234' })
const themeVars = computed(() => ({
  '--primary': currentTheme.value.primary,
  '--primary-dark': currentTheme.value.dark,
  '--primary-rgb': currentTheme.value.rgb
}))

// 弹窗/消息/下拉框会被 teleport 到 <body>，只写在 .main 上它们取不到 --primary；
// 故把当前模块主题同步到根节点，使所有覆盖层也跟着换色。
watch(currentTheme, (t) => {
  const root = document.documentElement
  root.style.setProperty('--primary', t.primary)
  root.style.setProperty('--primary-dark', t.dark)
  root.style.setProperty('--primary-rgb', t.rgb)
}, { immediate: true })

</script>

/* ===== Element Plus collapsed 菜单弹出面板覆盖（全局，非 scoped） ===== */
<style>
/* 1. CSS 变量覆盖 tooltip 颜色 */
:root {
  --el-tooltip-bg-color: #ffffff;
  --el-tooltip-text-color: #1e293b;
  --el-tooltip-border-color: #e2e8f0;
}
.el-popper.is-dark {
  background: #ffffff !important;
  color: #1e293b !important;
  border: 1px solid #e2e8f0 !important;
  border-radius: 10px !important;
  box-shadow: 0 8px 24px rgba(15, 23, 42, 0.18), 0 2px 6px rgba(15, 23, 42, 0.08) !important;
}
.el-popper.is-dark .el-popper__arrow,
.el-popper.is-dark .el-popper__arrow::before {
  display: none !important;
}

/* 2. sub-menu 弹出面板（macOS 系统菜单风格） */
.sub-menu-popper {
  background: #ffffff !important;
  color: #1d1d1f !important;
  border: none !important;
  border-radius: 16px !important;
  box-shadow:
    0 0 0 0.5px rgba(0, 0, 0, 0.08),
    0 8px 24px rgba(0, 0, 0, 0.08),
    0 24px 48px -8px rgba(0, 0, 0, 0.14) !important;
  padding: 6px !important;
  min-width: 190px !important;
  overflow: hidden;
}
.sub-menu-popper .el-popper__arrow,
.sub-menu-popper .el-popper__arrow::before {
  display: none !important;
}
.sub-menu-popper .el-menu {
  background: transparent !important;
  border: none !important;
  padding: 2px !important;
}
.sub-menu-popper .el-menu-item,
.sub-menu-popper .el-sub-menu__title {
  position: relative;
  background: transparent !important;
  color: #1d1d1f !important;
  border-radius: 10px !important;
  font-size: 13px !important;
  font-weight: 400 !important;
  height: 40px !important;
  line-height: 40px !important;
  padding-left: 14px !important;
  padding-right: 14px !important;
  margin: 1px 0 !important;
  transition: background 0.12s ease !important;
}
.sub-menu-popper .el-menu-item .el-icon,
.sub-menu-popper .el-sub-menu__title .el-icon {
  font-size: 14px !important;
  margin-right: 12px !important;
  color: #86868b !important;
}
.sub-menu-popper .el-menu-item:hover,
.sub-menu-popper .el-sub-menu__title:hover {
  background: #f5f5f7 !important;
  color: #1d1d1f !important;
}
.sub-menu-popper .el-menu-item.is-active {
  background: #f5f5f7 !important;
  color: var(--primary, #007aff) !important;
  font-weight: 500 !important;
}
.sub-menu-popper .el-menu-item.is-active::before {
  content: '';
  position: absolute;
  left: 4px;
  top: 8px;
  bottom: 8px;
  width: 3px;
  border-radius: 2px;
  background: var(--primary, #007aff);
}
.sub-menu-popper .el-menu-item.is-active .el-icon {
  color: var(--primary, #007aff) !important;
}

</style>

<style scoped>
.shell { height: 100vh; height: 100dvh; }

/* ===== 全局顶部细进度条（不确定态动画） ===== */
.top-progress {
  position: fixed; top: 0; left: 0; right: 0; height: 3px;
  z-index: 3000; overflow: hidden; pointer-events: none;
}
.top-progress::before {
  content: ''; position: absolute; top: 0; height: 100%; width: 40%; left: -40%;
  background: linear-gradient(90deg, transparent, var(--primary, #667eea), transparent);
  animation: tp-run 1s linear infinite;
}
@keyframes tp-run { 0% { left: -40%; } 100% { left: 100%; } }

/* =====================================================================
 * 侧栏：深底 + 主题光晕。折叠态由 .aside.mini（class）驱动，不能用 @media：
 * collapsed 是 JS 状态，媒体查询拿不到它。
 * 结构 brand(固定) + menu-wrap(滚动) + aside-foot(固定)，三段 flex 竖排。
 * 折叠钮放在侧栏底部居中：侧栏必须竖向裁剪（12 项菜单会漏出屏幕），
 * 探出右缘的钮和 overflow 冲突，放在内部居中则完全不受影响。
 * ===================================================================== */
.aside {
  --pad: 26px;
  position: relative;
  display: flex;
  flex-direction: column;
  transition: none !important;
  background:
    radial-gradient(240px 190px at 12% -34px, rgba(var(--primary-rgb), 0.32), transparent 72%),
    radial-gradient(200px 200px at 92% 108%, rgba(var(--primary-rgb), 0.12), transparent 70%),
    linear-gradient(180deg, #0b1220 0%, #16203a 52%, #101a2e 100%);
  color: #e2e8f0;
  overflow: hidden;
}
.aside.mini { --pad: 18px; }
.aside.mini .menu-wrap { transition: none !important; }
.aside.mini .menu-wrap.el-menu {
  padding: 4px 0 14px !important;
}
.aside.mini .menu-wrap.el-menu :deep(.el-menu-item),
.aside.mini .menu-wrap.el-menu :deep(.el-sub-menu__title) {
  padding-left: 0 !important;
  padding-right: 0 !important;
  justify-content: center;
  text-align: center;
}
.aside.mini .menu-wrap.el-menu :deep(.el-icon) {
  margin-right: 0 !important;
  margin-left: 0 !important;
}
.aside::after {
  content: '';
  position: absolute; top: 0; right: 0; bottom: 0; width: 1px;
  background: linear-gradient(180deg, rgba(255, 255, 255, 0.2), rgba(var(--primary-rgb), 0.28) 42%, transparent);
}

.brand {
  flex: none;
  position: relative; z-index: 1;
  display: flex; align-items: center; gap: 13px;
  min-height: 74px;
  padding: 16px 18px;
}
.aside.mini .brand { justify-content: center; padding: 16px 10px; }
.brand-badge {
  flex: none;
  width: 42px; height: 42px; border-radius: 14px;
  display: grid; place-content: center;
  font-size: 20px;
  background:
    linear-gradient(180deg, rgba(255, 255, 255, 0.26), rgba(255, 255, 255, 0) 48%),
    linear-gradient(135deg, var(--primary), var(--primary-dark));
  box-shadow:
    0 12px 26px -12px rgba(var(--primary-rgb), 0.95),
    inset 0 1px 0 rgba(255, 255, 255, 0.42),
    0 0 0 1px rgba(255, 255, 255, 0.08);
}
.aside.mini .brand-badge { width: 46px; height: 46px; font-size: 22px; }
.brand-txt { min-width: 0; }
.brand-title {
  font-size: 16px; font-weight: 650; color: #fff;
  letter-spacing: 0.06em; white-space: nowrap;
  text-shadow: 0 1px 2px rgba(0, 0, 0, 0.4);
}
.brand-sub {
  margin-top: 4px; font-size: 9.5px; font-weight: 500;
  letter-spacing: 0.22em; text-transform: uppercase;
  color: #8ea0bd; white-space: nowrap;
}

.menu-wrap {
  position: relative; z-index: 1;
  flex: 1;
  min-height: 0;
  display: flex; flex-direction: column; gap: 2px;
  padding: 6px var(--pad) 14px;
  overflow-x: hidden; overflow-y: auto;
  scrollbar-width: thin;
}
.menu-grp + .menu-grp { margin-top: 8px; }
.grp-header {
  position: relative;
  display: flex; align-items: center; gap: 8px;
  padding: 9px 12px 6px;
  font-size: 12px; font-weight: 600;
  color: #7c8db0; letter-spacing: 0.06em;
  cursor: pointer; user-select: none;
  border-radius: 8px;
  transition: background 0.2s, color 0.2s;
}
.grp-header:hover { color: #c2cee2; background: rgba(255,255,255,0.05); }
.grp-header.active { color: #fff; background: rgba(var(--primary-rgb), 0.12); }
.grp-icon { opacity: 0.7; }
.grp-header.active .grp-icon { opacity: 1; }
.grp-arrow {
  margin-left: auto; opacity: 0.5;
  transition: transform 0.25s ease;
}
.grp-arrow.folded { transform: rotate(-90deg); }
.grp-items {
  display: flex; flex-direction: column; gap: 1px;
  padding-left: 4px;
  overflow: hidden;
}
.grp-mini-trigger {
  display: flex; align-items: center; justify-content: center;
  width: 40px; height: 40px; margin: 2px auto;
  border-radius: 10px;
  cursor: pointer; color: #c2cee2;
  transition: background 0.2s, color 0.2s;
}
.grp-mini-trigger:hover { background: rgba(255,255,255,0.08); color: #fff; }
/* 覆盖掉旧的单独 grp-label 样式 */
.grp-label { font-size: inherit; letter-spacing: inherit; text-transform: none; padding: 0; }
.grp-count {
  display: inline-flex; align-items: center; justify-content: center;
  margin-left: 7px; padding: 0 6px; height: 15px;
  border-radius: 999px; vertical-align: 1px;
  font-size: 10px; font-weight: 600; letter-spacing: 0;
  color: #c3d0e6;
  background: rgba(255, 255, 255, 0.08);
  border: 1px solid rgba(255, 255, 255, 0.09);
}
.menu-item {
  position: relative;
  display: flex; align-items: center; gap: 11px;
  padding: 9px 12px; border-radius: 12px;
  color: #c2cee2; font-size: 13.5px;
  cursor: pointer; user-select: none;
  transition: background 0.2s, color 0.2s, transform 0.2s, box-shadow 0.2s;
}
.menu-item:hover { background: rgba(255, 255, 255, 0.07); color: #fff; transform: translateX(2px); }
.menu-item.active {
  color: #fff; font-weight: 600; letter-spacing: 0.01em;
  box-shadow:
    0 12px 24px -10px rgba(var(--primary-rgb), 0.9),
    inset 0 1px 0 rgba(255, 255, 255, 0.28);
}
/* 指示条落在 menu-wrap 左 padding（展开 26 / 折叠 18）内：padding box 不被裁，
   展开、折叠两种形态都看得见，且不会压到图标砖。 */
.menu-item.active::before {
  content: '';
  position: absolute; left: -14px; top: 50%; transform: translateY(-50%);
  width: 3px; height: 22px; border-radius: 0 3px 3px 0;
  background: #fff;
  box-shadow: 0 0 12px rgba(255, 255, 255, 0.85), 0 0 24px rgba(var(--primary-rgb), 0.6);
}
.m-ic {
  flex: none;
  display: inline-flex; align-items: center; justify-content: center;
  width: 28px; height: 28px; border-radius: 10px; font-size: 14px;
  border: 1px solid rgba(255, 255, 255, 0.1);
  background: rgba(255, 255, 255, 0.06);
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.12);
  transition: background 0.2s, border-color 0.2s, box-shadow 0.2s;
}
.menu-item.active .m-ic {
  background: rgba(255, 255, 255, 0.22);
  border-color: rgba(255, 255, 255, 0.36);
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.42), 0 0 0 3px rgba(255, 255, 255, 0.09);
}
.m-label { flex: 1; min-width: 0; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.m-ext { flex: none; margin-left: 6px; font-size: 11px; line-height: 1; opacity: .65; }

.menu-wrap.collapsed .menu-item { padding: 9px 0; justify-content: center; gap: 0; }
.menu-wrap.collapsed .m-ic { width: 32px; height: 32px; }
.aside.mini .grp-count { display: none; }
.menu-wrap.collapsed { padding: 6px 0 14px !important; }
.menu-wrap.collapsed .menu-grp { margin-top: 4px; }
.menu-wrap.collapsed .grp-items { display: none; }

.aside-foot {
  flex: none; z-index: 2;
  display: flex; align-items: center; justify-content: center;
  height: 52px; padding: 0 14px;
  border-top: 1px solid rgba(255, 255, 255, 0.07);
  background: linear-gradient(180deg, transparent, rgba(0, 0, 0, 0.22));
}
.aside-foot .edge-btn {
  width: auto; height: 30px; min-width: 30px;
  padding: 0 12px; gap: 7px; border-radius: 999px;
  font-size: 12px; letter-spacing: 0.02em;
  border: 1px solid rgba(255, 255, 255, 0.14);
  background: rgba(255, 255, 255, 0.06);
  color: #cbd5e1;
  transition: background 0.2s, color 0.2s, border-color 0.2s;
}
.aside-foot .edge-btn:hover {
  background: rgba(255, 255, 255, 0.14);
  border-color: rgba(255, 255, 255, 0.24);
  color: #fff;
  transform: none;
}
.aside.mini .aside-foot .edge-btn { padding: 0; }

/* ===== 顶栏 ===== */
.body { background: transparent; }
.header {
  height: 62px; flex: none;
  background: rgba(255, 255, 255, .78);
  backdrop-filter: saturate(1.5) blur(12px);
  border-bottom: none;
  box-shadow: 0 1px 0 rgba(15, 23, 42, .05), 0 10px 24px -22px rgba(15, 23, 42, .5);
  display: flex; align-items: center; justify-content: space-between; padding: 0 22px;
}
.head-left { display: flex; align-items: center; gap: 8px; min-width: 0; }
.nav-toggle {
  display: none; align-items: center; justify-content: center;
  width: 38px; height: 38px; flex: none;
  border: 1px solid var(--border-soft); border-radius: 11px;
  background: #fff; color: var(--text-2); font-size: 18px; cursor: pointer;
}
.crumbs { color: var(--text-3); font-size: 13px; }
.crumbs :deep(.el-breadcrumb__inner) { color: var(--text-3); font-weight: 500; }
.crumbs :deep(.el-breadcrumb__inner.is-link):hover { color: var(--primary); }
.crumbs :deep(.el-breadcrumb__separator) { color: #cbd5e1; margin: 0 6px; }
.head-right { display: flex; align-items: center; gap: 16px; }
.head-title { text-align: right; }
.head-title .t {
  display: block; font-weight: 650; color: var(--text-1); font-size: 15px; letter-spacing: .01em;
}
.head-title .s { display: block; color: var(--text-3); font-size: 11.5px; margin-top: 3px; }
.head-glass {
  display: flex; align-items: center; gap: 10px;
  padding: 6px 10px; border-radius: 12px;
  background: rgba(255, 255, 255, .6); border: 1px solid var(--border-soft);
  box-shadow: 0 2px 8px -4px rgba(15, 23, 42, .16);
}
.head-dot {
  width: 8px; height: 8px; border-radius: 50%; flex: none; font-style: normal;
  box-shadow: 0 0 0 3px rgba(var(--primary-rgb), .16);
}
.quick-lookup {
  width: 220px;
}
.quick-lookup :deep(.el-input__wrapper) {
  background: rgba(var(--primary-rgb), .06);
  box-shadow: 0 0 0 1px rgba(var(--primary-rgb), .2) inset;
}
.quick-lookup :deep(.el-input__inner) {
  font-size: 12.5px;
}

/* 响应式 */
@media (max-width: 980px) {
  .quick-lookup { width: 140px; }
  .quick-lookup :deep(.el-input__inner::placeholder) { color: transparent; }
}

/* ===== 标签条 ===== */
.tabstrip {
  flex: none; display: flex; align-items: center; gap: 12px;
  height: 58px; padding: 0 20px;
  background: rgba(248, 250, 252, .78);
  backdrop-filter: saturate(1.4) blur(8px);
  border-bottom: 1px solid var(--border-soft);
}
.strip-scroll {
  flex: 1; min-width: 0; display: flex; align-items: center; gap: 10px;
  overflow-x: auto; white-space: nowrap; scrollbar-width: none; padding: 8px 4px;
  -webkit-mask-image: linear-gradient(90deg, transparent 0, #000 14px, #000 calc(100% - 18px), transparent 100%);
  mask-image: linear-gradient(90deg, transparent 0, #000 14px, #000 calc(100% - 18px), transparent 100%);
}
.strip-scroll::-webkit-scrollbar { display: none; }
.chip {
  position: relative; display: inline-flex; align-items: center; gap: 9px; flex: none;
  height: 42px; padding: 0 14px 0 16px; border-radius: 12px;
  border: 1px solid var(--border-soft); background: #fff; color: var(--text-2);
  font-size: 14.5px; cursor: pointer; user-select: none;
  box-shadow: 0 1px 2px rgba(15, 23, 42, .04);
  transition: all .2s cubic-bezier(.4, 0, .2, 1);
}
.chip:hover { color: var(--text-1); transform: translateY(-2px); box-shadow: 0 10px 18px -8px rgba(15, 23, 42, .4); border-color: rgba(var(--primary-rgb), .35); }
.chip.on {
  color: #fff; border-color: transparent; font-weight: 600;
  box-shadow: 0 10px 22px -8px rgba(var(--primary-rgb), .75), inset 0 1px 0 rgba(255, 255, 255, .28);
}
.chip .cdot { width: 8px; height: 8px; border-radius: 50%; flex: none; transition: all .2s; }
.chip.on .cdot { background: rgba(255, 255, 255, .92) !important; box-shadow: 0 0 0 4px rgba(255, 255, 255, .22); }
/* 选中页签的图标放大、未选中时点色退成与文字同重 */
.chip .ctxt { max-width: 190px; overflow: hidden; text-overflow: ellipsis; display: inline-flex; align-items: center; }
.chip.on .ctxt { letter-spacing: .2px; }
.chip .cx {
  display: inline-flex; align-items: center; justify-content: center;
  border: none; background: transparent; font-size: 18px; line-height: 1;
  width: 20px; height: 20px; margin-right: -6px; border-radius: 50%; cursor: pointer;
  color: rgba(255, 255, 255, .78); opacity: 0; transition: opacity .18s, background .18s, color .18s, transform .18s;
}
.chip:hover .cx, .chip.on .cx { opacity: 1; }
.chip:hover .cx { transform: scale(1.08); }
.chip:not(.on) .cx { color: #94a3b8; }
.chip .cx:hover { background: rgba(0, 0, 0, .14); color: #fff; }
.chip:not(.on) .cx:hover { background: #fee2e2; color: #ef4444; }
.strip-tools {
  position: relative;
}
.st-badge {
  position: absolute; top: -6px; right: -6px;
  min-width: 17px; height: 17px; padding: 0 4px;
  border-radius: 999px;
  display: inline-flex; align-items: center; justify-content: center;
  font-size: 10.5px; font-weight: 700; font-style: normal; line-height: 1;
  color: #fff; background: linear-gradient(135deg, var(--primary), var(--primary-dark));
  box-shadow: 0 0 0 2px #fff, 0 4px 10px -4px rgba(var(--primary-rgb), .9);
}

/* ===== 主内容：柔光 + 网点底纹 + 细滚动条 ===== */
.main {
  font-feature-settings: "tnum" 1;
  min-height: 0;
  background:
    radial-gradient(1000px 420px at 50% -280px, rgba(var(--primary-rgb), .09), transparent 70%),
    radial-gradient(520px 240px at -40px 100%, rgba(var(--primary-rgb), .06), transparent 60%),
    radial-gradient(circle at 1px 1px, rgba(15, 23, 42, .05) 1px, transparent 0) 0 0 / 22px 22px,
    #f7f9fc;
  scrollbar-width: thin;
  scrollbar-color: rgba(var(--primary-rgb), .3) transparent;
}
.main::-webkit-scrollbar { width: 11px; height: 11px; }
.main::-webkit-scrollbar-track { background: transparent; }
.main::-webkit-scrollbar-thumb {
  background: rgba(var(--primary-rgb), .28); border-radius: 999px;
  border: 3px solid transparent; background-clip: content-box;
}
.main::-webkit-scrollbar-thumb:hover { background: rgba(var(--primary-rgb), .5); background-clip: content-box; }
.main :deep(.el-card) { border-radius: 14px; box-shadow: 0 1px 2px rgba(15, 23, 42, .04), 0 14px 28px -20px rgba(15, 23, 42, .28); }

/* 键盘可达性：焦点环跟随主题色 */
.menu-item:focus-visible, .chip:focus-visible, .edge-btn:focus-visible, .nav-toggle:focus-visible {
  outline: none; box-shadow: 0 0 0 3px rgba(var(--primary-rgb), .45); border-radius: 11px;
}

/* ===== 移动端（≤768px）===== */
@media (max-width: 768px) {
  .aside {
    position: fixed; top: 0; left: 0; bottom: 0; z-index: 2001;
    width: 248px !important; transform: translateX(-100%);
    transition: transform .28s cubic-bezier(.4, 0, .2, 1);
    box-shadow: 10px 0 30px rgba(15, 23, 42, .32);
  }
  .aside.mobile-open { transform: translateX(0); }
  .aside-foot { display: none; }
  .nav-toggle { display: inline-flex; }
  .nav-mask {
    position: fixed; inset: 0; z-index: 2000;
    background: rgba(15, 23, 42, .45); backdrop-filter: blur(3px);
    opacity: 0; pointer-events: none; transition: opacity .28s;
  }
  .nav-mask.show { opacity: 1; pointer-events: auto; }
  .header { padding: 0 14px; }
  .head-title { display: none; }
  .head-glass { gap: 8px; padding: 5px 8px; }
  .tabstrip { height: 54px; padding: 0 14px; }
  .strip-scroll { gap: 8px; padding: 6px 2px; }
  .chip { height: 36px; font-size: 13.5px; padding: 0 12px 0 13px; gap: 8px; border-radius: 11px; }
  .chip:not(.on) .ctxt { display: none; }
  .chip.on { max-width: 180px; }
  .chip.on .ctxt { max-width: 130px; }
  .strip-tools { width: 34px; height: 34px; }
  .main { padding: 14px 14px 24px; }
}

/* ===== 平板：收窄留白，隐藏副标题 ===== */
@media (max-width: 1199px) {
  .aside:not(.mini) { --pad: 18px; }
  .tabstrip { height: 54px; padding: 0 18px; }
  .chip { height: 38px; font-size: 14px; padding: 0 13px 0 14px; }
  .main { padding: 18px 18px 26px; }
  .head-title .s { display: none; }
}

/* 尊重系统「减少动态效果」设置 */
@media (prefers-reduced-motion: reduce) {
  .aside, .menu-item, .chip, .main, .top-progress::before { transition: none !important; animation: none !important; }
}
.user-chip {
  display: inline-flex; align-items: center; gap: 4px; cursor: pointer; outline: none;
  height: 30px; padding: 0 12px; border-radius: 999px; font-size: 13px; color: var(--text-2);
  background: rgba(255, 255, 255, .7); border: 1px solid var(--border-soft);
  max-width: 160px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis;
}
.user-chip:hover { color: var(--primary); border-color: rgba(var(--primary-rgb), .4); }

/* ===== Element Plus el-menu 暗色适配 ===== */
.menu-wrap.el-menu {
  border-right: none !important;
  padding: 4px var(--pad) 14px;
}
.menu-wrap.el-menu :deep(.el-menu-item),
.menu-wrap.el-menu :deep(.el-sub-menu__title) {
  height: 40px; line-height: 40px;
  border-radius: 10px; margin: 2px 0;
  color: #c2cee2 !important;
  font-size: 13.5px;
  transition: background 0.2s, color 0.2s;
}
.menu-wrap.el-menu :deep(.el-menu-item:hover),
.menu-wrap.el-menu :deep(.el-sub-menu__title:hover) {
  background: rgba(255, 255, 255, 0.08) !important;
  color: #fff !important;
}
.menu-wrap.el-menu :deep(.el-menu-item.is-active) {
  background: linear-gradient(90deg, var(--primary), var(--primary-dark)) !important;
  color: #fff !important;
  font-weight: 600;
  box-shadow: 0 6px 16px -6px rgba(var(--primary-rgb), 0.7);
}
.menu-wrap.el-menu :deep(.el-sub-menu .el-menu-item) {
  padding-left: 52px !important;
  min-width: 0;
}
.menu-wrap.el-menu :deep(.el-sub-menu .el-menu-item:first-child) {
  margin-top: 2px;
}
.menu-wrap.el-menu :deep(.el-sub-menu .el-menu-item:last-child) {
  margin-bottom: 2px;
}
.menu-wrap.el-menu :deep(.el-icon) {
  font-size: 16px; margin-right: 8px;
}
.menu-wrap.el-menu :deep(.el-sub-menu__title .el-icon:last-child) {
  margin-right: 0; margin-left: auto; font-size: 12px;
  opacity: 0.6;
}
.menu-wrap.el-menu :deep(.is-active .el-icon) {
  margin-right: 8px;
}
.menu-wrap.el-menu :deep(.el-sub-menu .m-ext) {
  margin-left: auto; opacity: 0.6;
}
</style>