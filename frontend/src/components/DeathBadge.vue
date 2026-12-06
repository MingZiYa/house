<template>
  <el-badge v-if="total > 0" :value="total" :max="99" :offset="[4, -2]" class="db">
    <el-button class="db-btn" circle :title="`死亡人员仍有 ${total} 项待遇未停，点击查看待核销清单`" @click="go">
      <el-icon :size="16"><Warning /></el-icon>
    </el-button>
  </el-badge>
</template>

<script setup>
import { ref, onMounted, watch } from 'vue'
import { Warning } from '@element-plus/icons-vue'
import { useRoute, useRouter } from 'vue-router'
import { getDeathWarnings } from '../api/warning'

const KEYS = ['dibao', 'tekun', 'disability', 'subsidy', 'gaoling', 'pension']
const route = useRoute()
const router = useRouter()
const total = ref(0)

async function refresh() {
  try {
    const res = await getDeathWarnings()
    if (res && res.success) total.value = KEYS.reduce((s, k) => s + ((res[k] || []).length), 0)
    else total.value = 0
  } catch { total.value = 0 }
}
function go() { router.push({ path: '/household', query: { warn: 'death' } }) }

onMounted(refresh)
watch(() => route.path, refresh)   // 切页/核销后回首页自动刷新计数
</script>

<style scoped>
.db { margin-right: 12px; }
.db-btn {
  width: 34px; height: 34px; border-radius: 50%; border: 1px solid #fca5a5;
  background: #fef2f2; color: #b91c1c; font-size: 17px; cursor: pointer; line-height: 1;
  transition: transform .15s;
}
.db-btn:hover { transform: scale(1.08); background: #fee2e2; }
</style>