// 文件: frontend/src/composables/useDebounce.js
import { onUnmounted } from 'vue'

// 返回一个防抖函数：连续触发只在最后一次 delay 后执行一次（组件卸载自动清理）
export function useDebounceFn(fn, delay = 350) {
  let timer = null
  const debounced = (...args) => {
    clearTimeout(timer)
    timer = setTimeout(() => fn(...args), delay)
  }
  onUnmounted(() => clearTimeout(timer))
  return debounced
}

export default useDebounceFn
