import areaData from 'china-area-data'
import { markRaw } from 'vue'

// china-area-data: areaData['86'] = { '110000': '北京市', ... }，再按子级 adcode 继续展开
function buildTree(code) {
  const children = areaData[code]
  if (!children) return undefined
  return Object.keys(children).map((childCode) => {
    const name = children[childCode]
    const node = { value: name, label: name }
    const sub = buildTree(childCode)
    if (sub && sub.length) node.children = sub
    return node
  })
}

export const regionOptions = markRaw(buildTree('86') || [])
export default regionOptions
