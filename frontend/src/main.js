import { createApp } from 'vue'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import './styles/theme.css'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import * as ElIcons from '@element-plus/icons-vue'
import App from './App.vue'
import router from './router'
import { sexOf, ageOf, ageNum, birthOfIdCard } from './utils/idCard'
import { can } from './composables/usePerm'

const app = createApp(App)
app.use(router)
app.use(ElementPlus, { locale: zhCn })

// 全局注册 EP 图标，排除少数与浏览器原生/DOM 冲突的名字
// （File=原生 File 类, Image=document.createElement('img'), Select/Dropdown 被 EP 内部占用）
const ICON_BLACKLIST = new Set(['File', 'Select', 'Dropdown'])
for (const [name, comp] of Object.entries(ElIcons)) {
  if (!ICON_BLACKLIST.has(name)) app.component(name, comp)
}

// 注册为全局属性：各视图**模板**可直接写 sexOf(row.idCard) / ageOf(row.idCard)，无需 import。
// 注意：globalProperties 只在模板里可解析，<script setup> 里要用必须 import（见 EmploymentView）
app.config.globalProperties.sexOf = sexOf
app.config.globalProperties.ageOf = ageOf
app.config.globalProperties.ageNum = ageNum
app.config.globalProperties.birthOfIdCard = birthOfIdCard

/**
 * v-perm="'biz:del'" —— 没权限就把元素从 DOM 摘掉，视图各页不用 import 任何东西，
 * 这是它能铺到 18 个页面的前提（用 v-if="can(...)" 得每页加一行 import）。
 * ★ 代价：只在挂载时求值一次，不是响应式的。管理员刚改完某人权限，那人要刷新页面才看到新按钮；
 *   这是有意的取舍 —— 权限极少变动，为它引入全局响应式状态不值。
 */
app.directive('perm', {
  mounted(el, binding) {
    const need = Array.isArray(binding.value) ? binding.value : [binding.value]
    if (!need.some((k) => can(k))) el.parentNode && el.parentNode.removeChild(el)
  }
})

app.mount('#app')