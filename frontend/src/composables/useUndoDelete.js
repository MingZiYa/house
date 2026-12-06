// frontend/src/composables/useUndoDelete.js
import { h } from 'vue'
import { ElMessage, ElMessageBox, ElNotification, ElButton } from 'element-plus'

// 重新插入时无需（或不应）带上的字段：自增主键、审计时间、联表只读列
const META_KEYS = ['id', 'createTime', 'updateTime', 'householdName', 'householdNo', 'groupName', 'headName', 'headRow', 'headKey']
function cloneForInsert(row) {
  const p = { ...row }
  META_KEYS.forEach((k) => delete p[k])
  return p
}

/**
 * 删除 + 5 秒内可撤销。
 * @param {object} o
 * @param {string} o.label            记录名称（提示文案用）
 * @param {string} [o.message]        确认文案，默认「确认删除该{label}？」
 * @param {(row)=>Promise} o.doDelete 真正删除调用
 * @param {(cleaned)=>Promise} o.restore 撤销回灌调用（收到已清理的整行）
 * @param {()=>void} [o.reload]       删除/撤销后刷新
 */
export function useUndoDelete({ label = '记录', message, doDelete, restore, reload }) {
  return async function (row) {
    try {
      await ElMessageBox.confirm(message || `确认删除该${label}？`, '提示', {
        type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消'
      })
    } catch { return }                 // 用户取消

    const snapshot = cloneForInsert(row)

    try {
      await doDelete(row)
    } catch { return }                 // 删除失败：拦截器已统一提示

    if (reload) reload()

    let settled = false
    const undo = async () => {
      if (settled) return
      settled = true
      notif.close()
      try {
        await restore(snapshot)
        if (reload) reload()
        ElMessage.success('已撤销删除')
      } catch { /* 撤销失败：拦截器已提示 */ }
    }

    const notif = ElNotification({
      title: `已删除${label}`,
      message: h('div', { style: 'display:flex;align-items:center;gap:10px' }, [
        h('span', '可在 5 秒内撤销'),
        h(ElButton, { size: 'small', type: 'primary', link: true, onClick: undo }, () => '撤销')
      ]),
      type: 'success',
      duration: 5000
    })
  }
}
