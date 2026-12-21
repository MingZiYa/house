// frontend/src/utils/validators.js
import { checkIdCard } from '../api/household'

const ID_RE18 = /^\d{17}[\dXx]$/
const ID_RE15 = /^\d{15}$/
const PHONE_RE = /^1[3-9]\d{9}$/

export function isValidIdCard(v) { return ID_RE18.test(v) || ID_RE15.test(v) }

export const nameRequired = { required: true, message: '请输入姓名', trigger: 'blur' }

// 身份证号：必填 + 格式（15/18 位）
export const idCardRule = {
  validator(rule, value, cb) {
    if (!value) return cb(new Error('请输入身份证号'))
    if (!isValidIdCard(value)) return cb(new Error('身份证号格式不正确（15 位或 18 位）'))
    cb()
  },
  trigger: 'blur'
}

// 手机号：可选，填了才校验格式；先清洗空格/横杠/+86 前缀再校验
export const phoneRule = {
  validator(rule, value, cb) {
    if (!value) return cb()
    let clean = String(value).replace(/[^0-9]/g, '')
    if (clean.startsWith('86') && clean.length >= 13) clean = clean.substring(2)
    if (!PHONE_RE.test(clean)) return cb(new Error('手机号格式不正确'))
    cb()
  },
  trigger: 'blur'
}

// 唯一性：仅格式合法时才发请求；网络异常不阻断（后端仍兜底）
// getExcludeId 返回当前编辑记录主键（新增返回 null/undefined）
export function uniqueIdCardRule(getExcludeId) {
  return {
    async validator(rule, value, cb) {
      if (!value || !isValidIdCard(value)) return cb()
      const excludeId = typeof getExcludeId === 'function' ? getExcludeId() : undefined
      try {
        const res = await checkIdCard(value, excludeId)
        if (res && res.exists) return cb(new Error('该身份证号已存在'))
      } catch { /* 忽略：交后端兜底 */ }
      cb()
    },
    trigger: 'blur'
  }
}