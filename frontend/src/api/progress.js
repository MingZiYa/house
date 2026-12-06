// frontend/src/api/progress.js
import { ref } from 'vue'

const pending = ref(0)
export const loadingVisible = ref(false)
let hideTimer = null

export function startProgress() {
  pending.value++
  if (hideTimer) { clearTimeout(hideTimer); hideTimer = null }
  loadingVisible.value = true
}

export function endProgress() {
  if (pending.value > 0) pending.value--
  if (pending.value === 0) {
    // 轻微延迟：并发/连续请求时避免进度条一闪一闪
    hideTimer = setTimeout(() => { loadingVisible.value = false }, 200)
  }
}
