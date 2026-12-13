import { createRouter, createWebHashHistory } from 'vue-router'
import MainLayout from '../layout/MainLayout.vue'
import { ElMessage } from 'element-plus'
import { getToken, getUser } from '../utils/token'

// 与后端 house.current-year 无关；主题色沿用原 static/css 项目映射，保证视觉连续性
const routes = [
  { path: '/login', name: 'login', component: () => import('../views/LoginView.vue'), meta: { public: true } },
  {
    path: '/',
    component: MainLayout,
    children: [
      // 默认首页：工作仪表盘
      { path: '',          name: 'dashboard', component: () => import('../views/DashboardView.vue'), meta: { title: '工作台', theme: { primary: '#6366f1', dark: '#4338ca', rgb: '99,102,241' } } },
      // 居民档案挪到 /household
      { path: 'household', name: 'household', component: () => import('../views/HouseholdView.vue'),  meta: { title: '基本信息', subtitle: '居民主档 · 关系与状态维护', theme: { primary: '#667eea', dark: '#4c51bf', rgb: '102,126,234' } } },
      { path: 'medical',   name: 'medical',   component: () => import('../views/MedicalView.vue'),    meta: { module: 'medical',   title: '医保信息',   subtitle: '当年正常参保 · 联动 insurance_type', theme: { primary: '#10b981', dark: '#059669', rgb: '16,185,129' } } },
      { path: 'medical-collection', name: 'medicalCollection', component: () => import('../views/MedicalCollectionView.vue'), meta: { module: 'medicalCollection', title: '医保征缴', subtitle: '未缴费催缴清单 · 按参保地分档 · 参保地/参保单位', theme: { primary: '#0d9488', dark: '#0f766e', rgb: '13,148,136' } } },
      { path: 'medical-analysis', name: 'medicalAnalysis', component: () => import('../views/MedicalAnalysisView.vue'), meta: { module: 'medicalAnalysis', title: '参保分析', subtitle: '参保率排行 · 险种结构 · 年度交叉', theme: { primary: '#059669', dark: '#047857', rgb: '5,150,105' } } },
      { path: 'pension',   name: 'pension',   component: () => import('../views/PensionView.vue'),    meta: { module: 'pension',   title: '养老待遇',   subtitle: '月待遇计算 · 60岁预警 · 参保核查', theme: { primary: '#f59e0b', dark: '#d97706', rgb: '245,158,11' } } },
      { path: 'pension-payment', name: 'pensionPayment', component: () => import('../views/PaymentRecordView.vue'), meta: { module: 'pension', title: '养老缴费记录', subtitle: '防扯皮 · 谁出钱/谁操作/哪一年', theme: { primary: '#d97706', dark: '#b45309', rgb: '217,119,6' } } },
      { path: 'financial', name: 'financial', component: () => import('../views/FinancialView.vue'),  meta: { module: 'financial', title: '存折/银行卡', subtitle: '一人多账户 · 按 idCard 聚合', theme: { primary: '#10b981', dark: '#059669', rgb: '16,185,129' } } },
      { path: 'dibao',     name: 'dibao',     component: () => import('../views/DibaoView.vue'),       meta: { module: 'dibao',     title: '低保信息',   subtitle: '按户归类 · 户主交接 · 保障金额', theme: { primary: '#ef4444', dark: '#dc2626', rgb: '239,68,68' } } },
      { path: 'tekun',     name: 'tekun',     component: () => import('../views/TekunView.vue'),        meta: { module: 'tekun',     title: '特困信息',   subtitle: '年月审批 · 监护人档案', theme: { primary: '#f59e0b', dark: '#d97706', rgb: '245,158,11' } } },
      { path: 'gaoling',   name: 'gaoling',   component: () => import('../views/GaolingView.vue'),      meta: { module: 'gaoling',   title: '高龄补贴',   subtitle: '身份证自动推算年龄/类别', theme: { primary: '#8b5cf6', dark: '#6d28d9', rgb: '139,92,246' } } },
      { path: 'subsidy',   name: 'subsidy',   component: () => import('../views/SubsidyView.vue'),      meta: { module: 'subsidy',   title: '两项补贴',   subtitle: '残疾人生活补贴 + 护理补贴 · 联动居民标签', theme: { primary: '#14b8a6', dark: '#0d9488', rgb: '20,184,166' } } },
      { path: 'disability', name: 'disability', component: () => import('../views/DisabilityView.vue'),  meta: { module: 'disability', title: '持证残疾人名单', subtitle: '应享权威库 · 联动重残标签', theme: { primary: '#3b82f6', dark: '#2563eb', rgb: '59,130,246' } } },
      { path: 'child', name: 'child', component: () => import('../views/ChildView.vue'),  meta: { module: 'child', title: '困境儿童保障', subtitle: '孤儿 · 事实无人抚养儿童 · 联动身份标签', theme: { primary: '#ec4899', dark: '#be185d', rgb: '236,72,153' } } },
      { path: 'birth', name: 'birth', component: () => import('../views/BirthCertificateView.vue'), meta: { module: 'birth', title: '新生儿管理', subtitle: '出生医学证明 · 父母信息 · 户号关联', theme: { primary: '#06b6d4', dark: '#0891b2', rgb: '6,182,212' } } },
      { path: 'student', name: 'student', component: () => import('../views/StudentView.vue'), meta: { module: 'student', title: '大学生信息', subtitle: '在读档案 · 毕业预警 · 联动身份标签', theme: { primary: '#0ea5e9', dark: '#0284c7', rgb: '14,165,233' } } },
      { path: 'employment', name: 'employment', component: () => import('../views/EmploymentView.vue'), meta: { module: 'employment', title: '就业信息', subtitle: '当前就业状况 · 外出务工统计 · 联动就业标签', theme: { primary: '#22c55e', dark: '#15803d', rgb: '34,197,94' } } },
      { path: 'employment-analysis', name: 'employmentAnalysis', component: () => import('../views/EmploymentAnalysisView.vue'), meta: { module: 'employmentAnalysis', title: '就业分析', subtitle: '县内 / 市内县外 / 市外省内 / 省外 · 永兴县口径', theme: { primary: '#059669', dark: '#047857', rgb: '5,150,105' } } },
      { path: 'todo-warning', name: 'todoWarning', component: () => import('../views/TodoWarningView.vue'), meta: { module: 'todoWarning', title: '待办预警', subtitle: '业务动作汇总 · 每日必清', theme: { primary: '#f97316', dark: '#ea580c', rgb: '249,115,22' } } },
      { path: 'household-overview', name: 'householdOverview', component: () => import('../views/HouseholdOverviewView.vue'), meta: { module: 'householdOverview', title: '一户通', subtitle: '按户聚合 · 全模块状态同屏', theme: { primary: '#0891b2', dark: '#0e7490', rgb: '8,145,178' } } },
      { path: 'users', name: 'users', component: () => import('../views/UserView.vue'), meta: { module: 'user', admin: true, title: '用户管理', subtitle: '登录账号 · 角色与状态维护', theme: { primary: '#6366f1', dark: '#4338ca', rgb: '99,102,241' } } },
      { path: 'access', name: 'access', component: () => import('../views/AccessLogView.vue'), meta: { module: 'access', admin: true, title: '访问审计', subtitle: '登录/写操作/导出记录 · 仅管理员', theme: { primary: '#0f766e', dark: '#115e59', rgb: '15,118,110' } } },
      { path: 'data-check', name: 'dataCheck', component: () => import('../views/DataCheckView.vue'), meta: { module: 'dataCheck', admin: true, title: '数据体检', subtitle: '脏数据一键定位 · 仅管理员', theme: { primary: '#b91c1c', dark: '#7f1d1d', rgb: '185,28,28' } } },
      { path: 'social-analysis', name: 'socialAnalysis', component: () => import('../views/SocialAnalysisView.vue'), meta: { module: 'socialAnalysis', title: '救助统计', subtitle: '特困/低保/脱贫/高龄/养老/重残/两项补贴/就业/大学生', theme: { primary: '#be185d', dark: '#9d174d', rgb: '190,24,93' } } },
      { path: 'distribution-analysis', name: 'distributionAnalysis', component: () => import('../views/DistributionAnalysisView.vue'), meta: { module: 'distributionAnalysis', title: '救助分布', subtitle: '按组别展示各救助类型覆盖 · ECharts 柱状对比', theme: { primary: '#059669', dark: '#047857', rgb: '5,150,105' } } },
      { path: 'help', name: 'help', component: () => import('../views/HelpCenterView.vue'), meta: { module: 'help', title: '帮助中心', subtitle: '功能说明 · 按钮用途 · 操作逻辑', theme: { primary: '#667eea', dark: '#4c51bf', rgb: '102,126,234' } } },
      { path: 'proof', name: 'Proof', component: () => import('../views/ProofView.vue'), meta: { title: '证明开具', icon: 'Document', theme: { primary: '#667eea', dark: '#4c51bf', rgb: '102,126,234' } } },
      // 低保户级详情（新页面）
        { path: 'dibao-detail', name: 'dibaoDetail', component: () => import('../views/DibaoDetail.vue'), meta: { module: 'dibao', title: '低保户详情', subtitle: '按户管理 · 申请理由 · 抚养人 · 电费号', theme: { primary: '#ef4444', dark: '#dc2626', rgb: '239,68,68' } } },
    ]
  }
]

const router = createRouter({ history: createWebHashHistory(), routes })

// 全局守卫：无 token 一律去登录页；已登录再访问 /login 回首页
router.beforeEach((to) => {
  const token = getToken()
  if (to.meta.public) {
    return (to.name === 'login' && token) ? { name: 'dashboard' } : true
  }
  if (!token) return { name: 'login', query: to.fullPath !== '/' ? { redirect: to.fullPath } : {} }
  // 侧栏剔除只是不给点（MainLayout 的 ADMIN_ONLY），手敲 #/users 仍然进得来。
  // 这里补第二道：进了页面就会 onMounted 拉列表、拿 403、被 http.js 踢回登录页，
  // 人在半路丢工作，所以必须挡在渲染之前。
  if (to.meta.admin && getUser().role !== 'ADMIN') {
    ElMessage.warning(`「${to.meta.title || '该页面'}」仅管理员可访问`)
    return { name: 'dashboard' }
  }
  return true
})

export default router