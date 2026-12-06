<template>
  <div class="region-cascader">
    <!-- 历史自由文本 / 手动模式：用普通输入框，原值可编辑不被覆盖 -->
    <el-input
      v-if="manualMode"
      :model-value="modelValue"
      :placeholder="manualPlaceholder"
      clearable
      style="width: 100%"
      @update:model-value="onManualInput"
    />
    <!-- 过渡占位：级联树较重，弹窗首帧先放等高只读框（显示已选路径），空闲时再换成真级联，避免建树卡住动画且不跳动 -->
    <el-input
      v-else-if="!ready"
      :model-value="modelValue"
      readonly
      :placeholder="placeholder"
      style="width: 100%"
    />
    <!-- 正常情况：省市县三级级联 -->
    <el-cascader
      v-else
      :model-value="arr"
      :options="regionOptions"
      :placeholder="placeholder"
      :props="cascaderProps"
      clearable
      filterable
      style="width: 100%"
      @update:model-value="onCascaderInput"
    />
    <!-- 脏数据本就停在手动框，不显示切回按钮（切回=清空，避免误删） -->
    <el-button
      v-if="showToggle"
      link
      type="primary"
      class="region-cascader__toggle"
      @click="toggleMode"
    >
      {{ manualMode ? '改用地区选择' : '手动输入' }}
    </el-button>
  </div>
</template>

<script setup>
import { computed, ref, onMounted } from 'vue'
import { regionOptions } from '../config/regionData'

const props = defineProps({
  modelValue: { type: String, default: '' },
  separator: { type: String, default: '/' },
  placeholder: { type: String, default: '请选择省 / 市 / 县' },
  manualPlaceholder: { type: String, default: '请输入地址' },
  checkStrictly: { type: Boolean, default: true },
})
const emit = defineEmits(['update:modelValue'])

const forceManual = ref(false)

// 重型级联延后到首帧绘制后、浏览器空闲时再挂载：让弹窗过渡只画占位框，建 3400 节点的开销挪出动画关键帧
const ready = ref(false)
onMounted(() => {
  const run = () => { ready.value = true }
  if (typeof requestIdleCallback === 'function') requestIdleCallback(run, { timeout: 400 })
  else setTimeout(run, 60)
})

const cascaderProps = computed(() => ({
  expandTrigger: 'hover',
  checkStrictly: props.checkStrictly,
}))

const arr = computed(() =>
  props.modelValue ? props.modelValue.split(props.separator) : []
)

// 沿区划树逐级校验：checkStrictly 下允许停在省/市任意一级
function isValidPath(path) {
  if (!path.length) return true
  let level = regionOptions
  for (const v of path) {
    const node = level && level.find((n) => n.value === v)
    if (!node) return false
    level = node.children
  }
  return true
}

// 有内容但对不上区划树 → 判定为历史自由文本
const dirty = computed(() => !!props.modelValue && !isValidPath(arr.value))
const manualMode = computed(() => forceManual.value || dirty.value)
const showToggle = computed(() => !dirty.value)

function onCascaderInput(val) {
  emit('update:modelValue', Array.isArray(val) ? val.join(props.separator) : '')
}
function onManualInput(val) {
  emit('update:modelValue', val)
}
function toggleMode() {
  if (manualMode.value) {
    forceManual.value = false
    emit('update:modelValue', '')   // 从手动切回选择需清空，否则会带入非法串
  } else {
    forceManual.value = true
  }
}
</script>

<style scoped>
.region-cascader { display: flex; align-items: center; gap: 6px; }
.region-cascader :deep(.el-cascader), .region-cascader :deep(.el-input) { flex: 1; }
.region-cascader__toggle { flex: none; }
</style>
