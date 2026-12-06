// frontend/src/utils/idCard.js
// 身份证 → 性别 / 周岁 / 出生日期。全站唯一实现，口径与后端 Mapper 的 TIMESTAMPDIFF 派生列一致。
// 兼容 15 位（年份补 19）与 18 位（末位 X 大小写均可）；解析失败返回空值，绝不抛错。
const RE18 = /^\d{17}[\dXx]$/
const RE15 = /^\d{15}$/

function parts(id) {
  const v = (id == null ? '' : String(id)).trim()
  if (RE18.test(v)) return { y: +v.slice(6, 10), m: +v.slice(10, 12), d: +v.slice(12, 14), g: +v.charAt(16) }
  if (RE15.test(v)) return { y: 1900 + +v.slice(6, 8), m: +v.slice(8, 10), d: +v.slice(10, 12), g: +v.charAt(14) }
  return null
}

// '男' | '女' | ''
export function sexOf(idCard) {
  const p = parts(idCard)
  return p ? (p.g % 2 === 1 ? '男' : '女') : ''
}

// 周岁，返回**字符串**：'0' 岁是truthy，避免模板里 `ageOf(x) || '—'` 把婴儿显示成破折号；无法解析返回 ''
export function ageOf(idCard) {
  const n = ageNum(idCard)
  return n == null ? '' : String(n)
}

// 周岁，返回 number | null：给表单校验、区间比较等脚本逻辑用
export function ageNum(idCard) {
  const p = parts(idCard)
  if (!p || p.m < 1 || p.m > 12 || p.d < 1 || p.d > 31) return null
  const now = new Date()
  if (p.y < 1900 || p.y > now.getFullYear()) return null
  let age = now.getFullYear() - p.y
  const mm = now.getMonth() + 1 - p.m
  if (mm < 0 || (mm === 0 && now.getDate() < p.d)) age--
  return age >= 0 && age <= 150 ? age : null
}

// 'YYYY-MM-DD' | ''
export function birthOfIdCard(idCard) {
  const p = parts(idCard)
  if (!p) return ''
  const z = (n) => String(n).padStart(2, '0')
  return `${p.y}-${z(p.m)}-${z(p.d)}`
}
