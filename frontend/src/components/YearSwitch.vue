<template>
  <div class="year-switch" :title="tip">
    <span class="ys-label">医保年度</span>
    <el-select v-model="year" size="small" class="ys-select" :loading="saving" @change="apply">
      <el-option v-for="y in candidates" :key="y" :label="y + ' 年'" :value="y" />
      <el-option v-if="overridden" label="↩ 回到配置默认" value="__default__" />
    </el-select>
    <span v-if="overridden" class="ys-flag">临时</span>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getBusinessYear, setBusinessYear } from '../api/system'

const year = ref('')
const candidates = ref([])
const configured = ref('')
const overridden = ref(false)
const saving = ref(false)

const tip = computed(() => overridden.value
  ? `医保参保年度 ${year.value}（页面临时覆盖，配置默认 ${configured.value}，重启后自动回到默认）。只影响医保参保的当年判定，不影响养老、高龄、补贴。`
  : `来自 application.properties 的 house.current-year = ${configured.value}。只决定医保「哪一年算当年」，不修改任何参保记录；养老/高龄/补贴的年度与此无关。`)

async function load() {
  try {
    const r = await getBusinessYear()
    if (!r || r.success === false) return
    year.value = r.year
    configured.value = r.configuredYear
    overridden.value = !!r.overridden
    candidates.value = r.candidates || []
  } catch { /* 顶栏小组件，拉不到就不打扰 */ }
}
onMounted(load)

async function apply(v) {
  const target = v === '__default__' ? 'default' : v
  const shown = target === 'default' ? `配置默认（${configured.value} 年）` : `${target} 年`
  try {
    await ElMessageBox.confirm(
      `把当前参保年度从 ${year.value} 年改为 ${shown}？`
      + '\n\n只会改变“哪一年算当年”的认定，并重新推算居民页的参保类型标签；'
      + '不修改、不删除任何医保或就业记录。'
      + '\n切换后页面会刷新（各页的年度判断是进页面时取的，刷新最可靠）。',
      '切换参保年度',
      { type: 'warning', confirmButtonText: '切换并刷新', cancelButtonText: '取消' }
    )
  } catch { return load() }          // 取消也得把下拉拉回真实值，否则显示与实际不一致

  saving.value = true
  try {
    const r = await setBusinessYear(target)
    if (!r || r.success === false) { ElMessage.error((r && r.message) || '切换失败'); return load() }
    ElMessage.success(r.message || '已切换')
    setTimeout(() => window.location.reload(), 600)
  } catch {
    load()
  } finally {
    saving.value = false
  }
}

defineExpose({ load })
</script>

<style scoped>
.year-switch { display: flex; align-items: center; gap: 6px; }
.ys-label { font-size: 12px; color: var(--text-3); white-space: nowrap; }
.ys-select { width: 108px; }
.ys-flag {
  font-size: 10px; padding: 1px 6px; border-radius: 999px;
  background: rgba(245, 158, 11, .16); color: #b45309; white-space: nowrap;
}
@media (max-width: 768px) {
  .ys-label { display: none; }
  .year-switch { gap: 4px; }
  .ys-select { width: 84px; }
}
</style>
