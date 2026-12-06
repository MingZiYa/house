// frontend/src/composables/useKwRoute.js
import { watch } from 'vue'
import { useRoute } from 'vue-router'

/**
 * keep-alive 缓存页的「带 kw 跳转」守卫。
 * 页面被缓存后不卸载，它对全局 route 的 watch 仍会触发：A 页带身份证跳 B 页时，
 * A 页也会把这条身份证写进自己的搜索框并偷偷重查。这里在 setup 时记下本页路径，
 * 只有当前路由确实属于本页才回调。
 * @param cb  本页原有的 applyKw / applyRoute
 * @param sources  需要监听的 query 名，默认 kw + add（医保页两处都用）
 */
export function useKwRoute(cb, sources = ['kw', 'add']) {
  const route = useRoute()
  const selfPath = route.path
  watch(() => sources.map((k) => route.query[k]), () => {
    if (route.path === selfPath) cb()
  })
}
