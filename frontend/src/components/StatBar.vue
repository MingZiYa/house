<template>
  <el-row :gutter="12" class="stat-bar">
    <el-col v-for="(it, i) in items" :key="i" :span="colSpan">
      <div class="stat-card"
           :class="{ 'is-clickable': it.filter != null || typeof it.onClick === 'function', active: !!it.active }"
           :title="it.hint || ''"
           @click="onClick(it)">
        <div class="ico"><el-icon :size="22"><component :is="it.icon || 'DataAnalysis'" /></el-icon></div>
        <div class="body">
          <div class="v">{{ fmt(it.value) }}<span v-if="it.unit" class="unit">{{ it.unit }}</span></div>
          <div class="l">{{ it.label }}</div>
        </div>
      </div>
    </el-col>
  </el-row>
</template>

<script setup>
import { computed } from 'vue'
const props = defineProps({ items: { type: Array, default: () => [] } })
const emit = defineEmits(['item-click'])
const colSpan = computed(() => {
  const n = props.items.length || 1
  const span = Math.floor(24 / n)
  return span > 0 ? span : 24
})
function onClick(it) {
  if (typeof it.onClick === 'function') { it.onClick(it); return }
  if (it.filter != null) emit('item-click', it)
}
function fmt(v) {
  if (v == null || v === '') return '0'
  const num = Number(v)
  if (isNaN(num)) return v
  return num.toLocaleString('zh-CN', { maximumFractionDigits: 2 })
}
</script>

<style scoped>
.stat-bar { margin-bottom: 12px; }
.stat-card {
  position: relative;
  overflow: hidden;
  display: flex; align-items: center; gap: 12px;
  padding: 14px 16px; border-radius: 14px;
  background: linear-gradient(135deg, rgba(var(--primary-rgb), .10), #fff);
  border: 1px solid rgba(var(--primary-rgb), .18);
  box-shadow: 0 4px 14px rgba(15,23,42,.05);
  transition: transform .18s, box-shadow .18s, border-color .18s;
}
.stat-card::after {
  content: '';
  position: absolute; left: 0; top: 0; bottom: 0; width: 3px;
  background: linear-gradient(180deg, var(--primary), var(--primary-dark));
  opacity: .7;
}
.stat-card:hover {
  transform: translateY(-2px);
  border-color: rgba(var(--primary-rgb), .38);
  box-shadow: 0 10px 24px -6px rgba(var(--primary-rgb), .28);
}
.stat-card.is-clickable { cursor: pointer; }
.stat-card.is-clickable.active {
  border: 2px solid var(--primary);
  background: linear-gradient(135deg, rgba(var(--primary-rgb), .22), #fff);
}
.ico {
  width: 42px; height: 42px; border-radius: 13px; flex: none;
  display: flex; align-items: center; justify-content: center; font-size: 22px;
  background:
    linear-gradient(180deg, rgba(255,255,255,.3), rgba(255,255,255,0) 50%),
    linear-gradient(135deg, var(--primary), var(--primary-dark));
  box-shadow: 0 6px 14px -4px rgba(var(--primary-rgb), .55), inset 0 1px 0 rgba(255,255,255,.45);
}
.body { min-width: 0; }
.v {
  font-size: 24px; font-weight: 700; color: var(--primary-dark); line-height: 1.15;
  font-variant-numeric: tabular-nums; letter-spacing: -.01em;
}
.unit { font-size: 12px; font-weight: 500; margin-left: 3px; color: #94a3b8; }
.l { font-size: 13px; color: #64748b; margin-top: 2px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
</style>