<template>
  <transition name="fade-slide">
    <div v-if="kw" class="kw-banner">
      <span class="ico">🔎</span>
      <span class="txt">正在按身份证筛选：<b>{{ kw }}</b>（跳转自居民身份标签）</span>
      <button class="clr" @click="$emit('clear')">返回全量 ✕</button>
    </div>
  </transition>
</template>

<script setup>
defineProps({ kw: { type: String, default: '' } })
defineEmits(['clear'])
</script>

<style scoped>
.kw-banner {
  display: flex; align-items: center; gap: 10px;
  margin-bottom: 14px; padding: 10px 16px;
  border-radius: 12px;
  background: linear-gradient(135deg, rgba(var(--primary-rgb, 102,126,234), .12), rgba(var(--primary-rgb, 102,126,234), .04));
  border: 1px solid rgba(var(--primary-rgb, 102,126,234), .25);
  color: var(--text-2, #334155);
  font-size: 13px;
}
.kw-banner .ico { font-size: 16px; }
.kw-banner .txt { flex: 1; }
.kw-banner b { color: var(--primary, #667eea); font-family: ui-monospace, monospace; letter-spacing: .5px; }
.kw-banner .clr {
  border: none; cursor: pointer;
  background: var(--primary, #667eea); color: #fff;
  padding: 4px 12px; border-radius: 999px; font-size: 12px; font-weight: 600;
  box-shadow: 0 2px 6px rgba(var(--primary-rgb, 102,126,234), .35);
  transition: filter .15s;
}
.kw-banner .clr:hover { filter: brightness(1.06); }
</style>
