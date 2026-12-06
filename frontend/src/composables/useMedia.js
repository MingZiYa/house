// 文件: frontend/src/composables/useMedia.js
import { ref, onMounted, onBeforeUnmount } from 'vue'

/** 视口宽度断点内的移动端判定（默认 ≤768px），随窗口尺寸实时更新 */
export function useIsMobile(breakpoint = 768) {
  const isMobile = ref(false)
  const onResize = () => { isMobile.value = window.innerWidth <= breakpoint }
  onMounted(() => { onResize(); window.addEventListener('resize', onResize) })
  onBeforeUnmount(() => window.removeEventListener('resize', onResize))
  return isMobile
}

export default useIsMobile
