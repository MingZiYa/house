<template>
  <div class="idi">
    <el-input
      class="idi-input"
      :id="inputId"
      :model-value="modelValue"
      :disabled="disabled"
      :maxlength="maxlength"
      :placeholder="placeholder"
      @update:model-value="$emit('update:modelValue', $event)"
    />
    <el-tooltip :content="tipText" placement="top" :show-after="200">
      <button type="button" class="copy-btn"
              :class="{ 'is-copied': copied, 'is-disabled': !modelValue }"
              :aria-label="btnTitle" @click="copy">
        <span class="copy-ico">{{ copied ? '✅' : '📋' }}</span>
      </button>
    </el-tooltip>
  </div>
</template>
<script setup>
import { ref, computed, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { checkAlive } from '../api/household'

const props = defineProps({
  modelValue: { type: String, default: '' },
  disabled:   { type: Boolean, default: false },
  maxlength:  { type: Number,  default: 18 },
  placeholder:{ type: String,  default: '请输入身份证号' },
  btnTitle:   { type: String,  default: '复制身份证号' },
  id:         { type: String,  default: '' },          // 外部传入的 form-item 关联 id
  // ★ 死亡预检开关，默认关：本组件被 8 个页面复用，不加开关会误伤「金融账户」「儿童档案」等场景。
  // ★ 开关值只能由父级传 !form.idCardLocked（医保页是 !form.id），不能拿 disabled 推断是否新增 ——
  //   医保页从居民页跳来时 :disabled="!!form.id || fromHousehold"，身份证是预填锁定的，业务上却仍是新增，同样要拦。
  guard:      { type: Boolean, default: false },
  guardLabel: { type: String,  default: '业务' }        // 仅用于提示文案，与后端 assertNotDead 的 biz 同源
})
const inputId = computed(() => props.id || `idi-${Math.random().toString(36).slice(2, 8)}`)
const emit = defineEmits(['update:modelValue', 'dead'])

const deadInfo = ref(null)     // { card, name, status, message } | null；本组件不渲染它，状态留给后续扩展
const copied = ref(false)
let timer = null
const tipText = computed(() => copied.value ? '已复制到剪贴板' : props.btnTitle)

async function copy() {
  const v = String(props.modelValue || '').trim()
  if (!v) { ElMessage.warning('身份证号是空的'); return }
  let ok = false
  try {
    if (navigator.clipboard && window.isSecureContext) {
      await navigator.clipboard.writeText(v)
      ok = true
    }
  } catch (e) { ok = false }
  if (!ok) {
    try {
      const ta = document.createElement('textarea')
      ta.value = v
      ta.style.position = 'fixed'; ta.style.left = '-9999px'; ta.style.top = '0'
      document.body.appendChild(ta)
      ta.focus(); ta.select()
      ok = document.execCommand('copy')
      document.body.removeChild(ta)
    } catch (e) { ok = false }
  }
  if (!ok) return ElMessage.error('复制失败，请手动选取')
  copied.value = true
  clearTimeout(timer)
  timer = setTimeout(() => (copied.value = false), 1400)
  ElMessage({ message: '已复制：' + v, type: 'success', duration: 1500, grouping: true })
}

/* ========== 新增前的死亡预检：输满 18 位即查，死亡则先弹提示、点掉之后才由父级关窗 ========== */
let guardSeq = 0        // 只认最后一次请求的结果：边输边查 / 中途改号时旧响应后到不能误弹
let guardCard = ''      // 同号已判定过就不重复轰炸

async function runGuard(card) {
  const seq = ++guardSeq
  let res = null
  try {
    // ★ biz 必须传：漏了它后端文案会退化成「不允许新增业务」，经办人看不出是哪个模块拒的
    res = await checkAlive(card, props.guardLabel)     // silent：不弹错、不进顶部进度条
  } catch {
    if (seq === guardSeq) deadInfo.value = null         // 查询失败一律放行：查不到 ≠ 已死亡，后端 insert 还有 assertNotDead 兜底
    return
  }
  if (seq !== guardSeq) return                          // 已有更新的号在查，丢弃这次结果
  // ★ 后端返回的是布尔字段 dead；res.status 装的是「死亡 / 正常」这种人话，不能拿来 === 'dead'
  if (!res || !res.dead) { deadInfo.value = null; return }
  const msg = res.message || `「${res.name || card}」居民状态为「${res.status || '死亡'}」，死亡人员不允许新增${props.guardLabel}`
  deadInfo.value = { card, name: res.name || card, status: res.status || '死亡', message: msg }
  try {
    await ElMessageBox.alert(msg, '⛔ 死亡人员不予办理', {
      type: 'error',
      confirmButtonText: '知道了',
      closeOnClickModal: false
    })
  } catch { /* 用右上角 ✕ 关掉，也照样收窗 */ }
  emit('dead', true)   // ★ ①必须在 await 之后，否则提示悬浮在已关闭的列表页上；②绝不 emit(false)，见下
}

watch(() => [props.modelValue, props.guard], ([v, g]) => {
  const card = String(v || '').trim()
  if (!g || card.length !== props.maxlength) {          // 未开启 / 还没输完：复位，避免残留状态误关窗
    deadInfo.value = null
    return
  }
  if (card === guardCard && deadInfo.value) return
  guardCard = card
  runGuard(card)
}, { immediate: true })

</script>

<style scoped>
.idi { display: flex; align-items: center; gap: 6px; width: 100%; }
.idi-input { flex: 1 1 auto; min-width: 0; }
.copy-btn {
  flex: 0 0 auto;
  width: 32px; height: 32px;
  display: inline-flex; align-items: center; justify-content: center;
  border: 1px solid #cbd5e1; border-radius: 6px;
  background: #fff; color: #475569; cursor: pointer;
  transition: background .18s, color .18s, border-color .18s, transform .12s;
}
.copy-btn:hover:not(.is-disabled) { background: #f1f5f9; border-color: #94a3b8; color: #0f172a; }
.copy-btn:active:not(.is-disabled) { transform: scale(.94); }
.copy-btn.is-disabled { opacity: .35; cursor: not-allowed; }
.copy-btn.is-copied {
  background: #dcfce7;
  border-color: #86efac;
  color: #15803d;
  animation: pop .28s ease;
}
.copy-ico { font-size: 14px; line-height: 1; }
@keyframes pop {
  0%   { transform: scale(1); }
  45%  { transform: scale(1.15); }
  100% { transform: scale(1); }
}
</style>
