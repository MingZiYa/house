<template>
  <div class="login-wrap">
    <!-- 背景装饰：动态渐变光斑 + 细网格 -->
    <div class="bg">
      <span class="blob b1"></span>
      <span class="blob b2"></span>
      <span class="blob b3"></span>
      <div class="grid-overlay"></div>
    </div>

    <div class="panel">
      <!-- 左：品牌介绍 -->
      <aside class="intro">
        <div class="brand">
          <div class="brand-badge"><el-icon :size="22"><HomeFilled /></el-icon></div>
          <div>
            <div class="brand-title">信息管理平台</div>
            <div class="brand-sub">Household Console</div>
          </div>
        </div>
        <p class="slogan">民政救助 · 一人一档 · 数据联动</p>
        <ul class="feats">
          <li><el-icon><UserFilled /></el-icon><span>居民、医保、养老多源档案统一归集</span></li>
          <li><el-icon><Connection /></el-icon><span>身份证贯通各业务，标签双向自动联动</span></li>
          <li><el-icon><TrendCharts /></el-icon><span>低保 / 特困 / 补贴台账与趋势一目了然</span></li>
          <li><el-icon><Lock /></el-icon><span>登录鉴权，敏感数据按权限访问</span></li>
        </ul>
        <div class="intro-foot">© {{ year }} 信息管理系统</div>
      </aside>

      <!-- 右：登录表单 -->
      <section class="form-side">
        <div class="form-head">
          <h2>欢迎回来</h2>
          <p>请使用您的账号登录</p>
        </div>

        <el-form @submit.prevent="onSubmit" class="form" size="large">
          <el-form-item>
            <el-input v-model="form.username" placeholder="用户名" clearable @keyup.enter="onSubmit">
              <template #prefix><el-icon><User /></el-icon></template>
            </el-input>
          </el-form-item>
          <el-form-item>
            <el-input v-model="form.password" type="password" placeholder="密码"
                      show-password @keyup.enter="onSubmit">
              <template #prefix><el-icon><Lock /></el-icon></template>
            </el-input>
          </el-form-item>

          <div class="row">
            <label class="remember">
              <input type="checkbox" v-model="remember" /> 7 天内免登录
            </label>
            <label class="remember">
              <input type="checkbox" v-model="rememberName" /> 记住用户名
            </label>
          </div>

          <el-button type="primary" class="submit" :loading="loading" :disabled="lockLeft > 0" @click="onSubmit">
            {{ lockLeft > 0 ? '已锁定 ' + fmtLock(lockLeft) : '登 录' }}
          </el-button>

          <div v-if="lockLeft > 0" class="lock-tip">
            失败次数过多，账号已被临时锁定，请在 {{ fmtLock(lockLeft) }} 后重试
          </div>
        </el-form>

        <p class="foot-tip">忘记密码或账号被锁定，请联系系统管理员</p>
      </section>
    </div>
  </div>
</template>

<script setup>
import { reactive, ref, onMounted, onBeforeUnmount } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { HomeFilled, UserFilled, Connection, TrendCharts, Lock, User } from '@element-plus/icons-vue'
import { login } from '../api/auth'

const router = useRouter()
const route = useRoute()
const loading = ref(false)
const remember = ref(true)
const rememberName = ref(false)
const year = new Date().getFullYear()
const form = reactive({ username: '', password: '' })

const lockLeft = ref(0)
let lockTimer = null
function startLock(sec) {
  lockLeft.value = Math.max(1, Math.ceil(sec))
  clearInterval(lockTimer)
  lockTimer = setInterval(() => {
    if (--lockLeft.value <= 0) { clearInterval(lockTimer); lockTimer = null }
  }, 1000)
}
function fmtLock(s) {
  if (s >= 120) return Math.ceil(s / 60) + ' 分钟'
  return s + ' 秒'
}
onBeforeUnmount(() => clearInterval(lockTimer))

const LAST_USER_KEY = 'house_last_user'   // 只存用户名，不涉及密码/token

// 进页面即回填上次记住的用户名
onMounted(() => {
  const saved = localStorage.getItem(LAST_USER_KEY)
  if (saved) {
    form.username = saved
    rememberName.value = true
  }
})

async function onSubmit() {
  if (!form.username.trim() || !form.password) {
    ElMessage.warning('请输入用户名和密码')
    return
  }
  loading.value = true
  try {
    await login(form.username.trim(), form.password, remember.value)
    // 登录成功后再决定是否记住用户名，避免把打错的名字存下来
    if (rememberName.value) localStorage.setItem(LAST_USER_KEY, form.username.trim())
    else localStorage.removeItem(LAST_USER_KEY)
    ElMessage.success('登录成功')
    router.replace(route.query.redirect || '/')
  } catch (e) {
    const d = e && e.data
    if (d && d.locked && d.retryAfterSeconds) startLock(d.retryAfterSeconds)
    // 其余错误（如用户名或密码错误）http 拦截器已弹提示，这里不重复
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-wrap {
  position: relative;
  min-height: 100vh;
  display: grid;
  place-content: center;
  padding: 24px;
  overflow: hidden;
  background: linear-gradient(135deg, #0b1220 0%, #17213f 55%, #101a2e 100%);
}

/* ===== 背景光斑 ===== */
.bg { position: absolute; inset: 0; z-index: 0; pointer-events: none; }
.blob {
  position: absolute; border-radius: 50%; filter: blur(64px); opacity: .5;
  animation: float 14s ease-in-out infinite;
}
.b1 { width: 420px; height: 420px; top: -120px; left: -80px; background: #667eea; }
.b2 { width: 360px; height: 360px; bottom: -120px; right: -60px; background: #4c51bf; animation-delay: -4s; }
.b3 { width: 260px; height: 260px; top: 40%; right: 28%; background: #10b981; opacity: .28; animation-delay: -8s; }
.grid-overlay {
  position: absolute; inset: 0;
  background-image:
    linear-gradient(rgba(255, 255, 255, .04) 1px, transparent 1px),
    linear-gradient(90deg, rgba(255, 255, 255, .04) 1px, transparent 1px);
  background-size: 40px 40px;
  mask-image: radial-gradient(circle at 50% 40%, #000, transparent 78%);
}
@keyframes float {
  0%, 100% { transform: translate(0, 0) scale(1); }
  50% { transform: translate(24px, -28px) scale(1.08); }
}

/* ===== 主面板：居中玻璃卡 ===== */
.panel {
  position: relative; z-index: 1;
  display: grid; grid-template-columns: 1fr;
  width: 430px; max-width: 94vw;
  border-radius: 26px; overflow: hidden;
  background: rgba(255, 255, 255, .97);
  backdrop-filter: blur(14px);
  box-shadow: 0 40px 80px -24px rgba(0, 0, 0, .55), 0 0 0 1px rgba(255, 255, 255, .5) inset;
  animation: rise .5s cubic-bezier(.22, .61, .36, 1) both;
}
/* 顶部渐变饰条：一小段品牌色横线，卡片不至于"素" */
.panel::before {
  content: '';
  position: absolute; top: 0; left: 12%; right: 12%; height: 3px;
  border-radius: 0 0 3px 3px;
  background: linear-gradient(90deg, #667eea, #10b981);
}
@keyframes rise {
  from { opacity: 0; transform: translateY(14px) scale(.985); }
  to   { opacity: 1; transform: none; }
}

/* 左：品牌（按需求整块隐藏，仅保留右侧登录表单） */
.intro {
  display: none;
}

/* 右：表单 */
.form-side { padding: 48px 42px 40px; display: flex; flex-direction: column; justify-content: center; }
/* ★ 头部整体居中：标题与副标题中点排列 */
.form-head { text-align: center; }
.form-head h2 { margin: 0; font-size: 26px; font-weight: 800; letter-spacing: .06em; color: #0f172a; }
.form-head p  { margin: 10px 0 30px; font-size: 13.5px; color: #94a3b8; letter-spacing: .12em; }
.ic { font-size: 15px; }
.form :deep(.el-input__wrapper) { border-radius: 12px; box-shadow: 0 0 0 1px #e2e8f0 inset; padding: 4px 12px; }
.form :deep(.el-input__wrapper.is-focus) { box-shadow: 0 0 0 1.5px #667eea inset; }
.row { display: flex; align-items: center; justify-content: space-between; margin: -6px 0 18px; }
.remember { display: inline-flex; align-items: center; gap: 7px; font-size: 13px; color: #64748b; cursor: pointer; user-select: none; }
.remember input { accent-color: #667eea; width: 15px; height: 15px; }
.submit {
  width: 100%; height: 46px; border: none; border-radius: 12px; font-size: 15px; font-weight: 600; letter-spacing: .3em;
  background: linear-gradient(135deg, #667eea, #4c51bf);
  box-shadow: 0 12px 24px -10px rgba(102, 126, 234, .8);
  transition: transform .15s, box-shadow .15s, filter .15s;
}
.submit:hover { filter: brightness(1.05); transform: translateY(-1px); box-shadow: 0 16px 30px -10px rgba(102, 126, 234, .9); }
.submit:active { transform: translateY(0); }
.foot-tip { margin: 24px 0 0; text-align: center; font-size: 12px; color: #cbd5e1; }
.lock-tip {
  margin: 14px 0 0;
  padding: 10px 12px;
  border-radius: 10px;
  background: #fef2f2;
  border: 1px solid #fecaca;
  color: #b91c1c;
  font-size: 13px;
  line-height: 1.5;
}
.submit:disabled { filter: grayscale(.3); opacity: .7; cursor: not-allowed; transform: none; box-shadow: none; }

/* ===== 移动端：隐藏介绍栏，单列表单 ===== */
@media (max-width: 720px) {
  .panel { grid-template-columns: 1fr; width: 400px; }
  .intro { display: none; }
  .form-side { padding: 40px 28px; }
}

/* 尊重系统「减少动态效果」 */
@media (prefers-reduced-motion: reduce) {
  .blob { animation: none; }
  .panel { animation: none; }
  .submit { transition: none; }
}
</style>