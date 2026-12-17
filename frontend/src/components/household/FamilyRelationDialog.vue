<template>
  <el-dialog v-model="visible" title="家庭关系关联（跨户）" width="680px" append-to-body>
    <div class="fam-self">
      本人：<b>{{ (row && row.name) || '—' }}</b>
      <span class="fam-meta">{{ (row && row.idCard) || '' }} · 组别 {{ (row && row.group) || '—' }}</span>
      <span class="fam-hint">户号不同也能关联</span>
    </div>

    <!-- 视觉化：本人 → 是本人的什么人 → 对方，一眼看懂方向 -->
    <div class="fam-flow">
      <div class="fam-box fam-me">
        <div class="fam-box-label">本人（A）</div>
        <div class="fam-box-name">{{ (row && row.name) || '—' }}</div>
        <div class="fam-box-meta">{{ (row && row.idCard) || '' }}</div>
      </div>
      <div class="fam-arrow">
        <div class="fam-arrow-hint">{{ famRel || '？' }}</div>
        <div class="fam-arrow-line"></div>
        <div class="fam-arrow-tip">↑ {{ famRel ? '对方是本人的 ' + famRel : '选择关系' }}</div>
      </div>
      <div class="fam-box fam-other">
        <div class="fam-box-label">关联人（B）</div>
        <div class="fam-box-name">{{ famOtherName || '请选择...' }}</div>
        <div class="fam-box-meta">{{ famOtherMeta }}</div>
      </div>
    </div>

    <div class="fam-form">
      <el-select v-model="famOther" filterable remote clearable reserve-keyword
                 placeholder="搜索关联人（姓名/身份证）"
                 :remote-method="searchFamOther" :loading="famSearching" style="flex: 1">
        <el-option v-for="r in famCandidates" :key="r.idCard"
                   :label="`${r.name}${r.gender ? ' · ' + r.gender : ''}${r.group ? ' · ' + r.group : ''}${r.age != null ? ' · ' + r.age + '岁' : ''}`" :value="r.idCard" />
      </el-select>
      <el-select v-model="famRel" placeholder="对方是本人的…" filterable style="width: 170px">
        <el-option v-for="r in FAM_RELS" :key="r" :label="r" :value="r" />
      </el-select>
      <el-button type="primary" :loading="famSaving" :disabled="!famOther || !famRel" @click="saveFam">添加关联</el-button>
    </div>

    <div class="fam-preview" v-if="famOtherName && famRel">
      <el-icon style="margin-right: 4px; color: #16a34a;"><Check /></el-icon>将保存：<b>{{ famOtherName }}</b> 是 <b>{{ row?.name }}</b> 的
      <el-tag type="primary" size="small" style="margin: 0 4px">{{ famRel }}</el-tag>
      &nbsp;|&nbsp;对方档案会自动反向显示为
      <el-tag type="warning" size="small" style="margin: 0 4px">{{ famReversePreview }}</el-tag>
    </div>

    <el-table :data="famRows" v-loading="famLoading" size="small" border max-height="300" style="margin-top: 10px">
      <el-table-column prop="otherName" label="关联人" width="100">
        <template #default="{ row }">{{ row.otherName || '（查无档案）' }}</template>
      </el-table-column>
      <el-table-column prop="otherIdCard" label="身份证号" width="170" />
      <el-table-column prop="otherGroup" label="组别" width="140">
        <template #default="{ row }">{{ row.otherGroup || '—' }}</template>
      </el-table-column>
      <el-table-column label="关系" width="90">
        <template #default="{ row }"><el-tag size="small" type="primary">{{ row.relLabel }}</el-tag></template>
      </el-table-column>
      <el-table-column label="册别" width="80">
        <template #default="{ row }">
          <span :class="row.sameHousehold ? 'fam-same' : 'fam-cross'">{{ row.sameHousehold ? '同户' : '跨户' }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="otherStatus" label="状态" width="90">
        <template #default="{ row }">{{ row.otherStatus || '—' }}</template>
      </el-table-column>
      <el-table-column label="操作" width="70">
        <template #default="{ row }">
          <el-button link type="danger" v-perm="'biz:del'" @click="removeFam(row)">解除</el-button>
        </template>
      </el-table-column>
    </el-table>
    <el-empty v-if="!famRows.length && !famLoading" description="暂无关联关系" :image-size="50" />

    <template #footer><el-button @click="visible = false">关闭</el-button></template>
  </el-dialog>
</template>

<script setup>
import { ref, computed, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Check } from '@element-plus/icons-vue'
import * as api from '../../api/household'
import * as relApi from '../../api/relation'
import { useDebounceFn } from '../../composables/useDebounce'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  row: { type: Object, default: null }
})
const emit = defineEmits(['update:modelValue'])
const visible = computed({ get: () => props.modelValue, set: (v) => emit('update:modelValue', v) })

const FAM_RELS = [
  '配偶',
  '子', '女', '父亲', '母亲',
  '哥', '弟', '姐', '妹',
  '孙子', '孙女', '外孙', '外孙女',
  '祖父', '祖母', '外祖父', '外祖母',
  '儿媳', '女婿', '公公', '婆婆', '岳父', '岳母',
  '其他'
]

const famRows = ref([])
const famLoading = ref(false)
const famOther = ref('')
const famRel = ref('')
const famCandidates = ref([])
const famSearching = ref(false)
const famSaving = ref(false)

// 从已选的 famOther (idCard) 反查候选人详情（用于箭头预览和 fam-box）
const famOtherHit = computed(() => {
  if (!famOther.value) return null
  return famCandidates.value.find(c => c.idCard === famOther.value)
})
const famOtherName = computed(() => famOtherHit.value ? famOtherHit.value.name : '')
const famOtherIdCard = computed(() => famOther.value)
const famOtherMeta = computed(() => {
  const h = famOtherHit.value
  if (!h) return ''
  const parts = []
  if (h.gender) parts.push(h.gender)
  if (h.group) parts.push(h.group)
  if (h.age != null) parts.push(h.age + '岁')
  return parts.join(' · ')
})

// 反向预览：对方档案里会怎么显示（按本人的性别自动翻转）
const famReversePreview = computed(() => {
  if (!famRel.value || !props.row) return ''
  const selfGender = props.row.gender || ''
  const rel = famRel.value
  // 复用后端 reverseOf 同口径的纯前端简化版
  const reverse = (r, g) => {
    const male = g === '男'
    switch (r) {
      case '配偶': return '配偶'
      case '子': case '女': return male ? '父亲' : '母亲'
      case '父亲': case '母亲': return male ? '子' : '女'
      case '哥': case '姐': return male ? '弟' : '妹'
      case '弟': case '妹': return male ? '哥' : '姐'
      case '祖父': case '祖母': return male ? '孙子' : '孙女'
      case '外祖父': case '外祖母': return male ? '外孙' : '外孙女'
      case '孙子': case '孙女': return male ? '祖父' : '祖母'
      case '外孙': case '外孙女': return male ? '外祖父' : '外祖母'
      case '儿媳': return male ? '公公' : '婆婆'
      case '女婿': return male ? '岳父' : '岳母'
      case '公公': case '婆婆': return '儿媳'
      case '岳父': case '岳母': return '女婿'
      case '子女': return male ? '父亲' : '母亲'
      case '父母': return male ? '子' : '女'
      default: return r
    }
  }
  return reverse(rel, selfGender)
})

watch(() => props.modelValue, (v) => {
  if (!v || !props.row) return
  famOther.value = ''
  famRel.value = ''
  famCandidates.value = []
  famRows.value = []
  loadFamRows(props.row.idCard)
})

async function loadFamRows(idCard) {
  famLoading.value = true
  try { const res = await relApi.listRelation(idCard); famRows.value = (res && res.data) || [] }
  catch { famRows.value = [] } finally { famLoading.value = false }
}
const searchFamOther = useDebounceFn(async (kw) => {
  const k = String(kw || '').trim()
  if (!k) { famCandidates.value = []; return }
  famSearching.value = true
  try {
    const res = await api.searchHousehold({ keyword: k, mode: 'exact', page: 1, size: 20 })
    famCandidates.value = (res.data || []).filter((r) => r.idCard && r.idCard !== (props.row && props.row.idCard))
  } catch { famCandidates.value = [] } finally { famSearching.value = false }
}, 300)
async function saveFam() {
  if (!famOther.value || !famRel.value || !props.row) return
  famSaving.value = true
  try {
    const res = await relApi.addRelation({ aIdCard: props.row.idCard, bIdCard: famOther.value, rel: famRel.value })
    if (res.success !== false) {
      ElMessage.success('已关联')
      famOther.value = ''
      famRel.value = ''
      loadFamRows(props.row.idCard)
    }
  } catch { /* 拦截器已提示 */ } finally { famSaving.value = false }
}
async function removeFam(row) {
  try {
    const res = await relApi.removeRelation(row.id)
    if (res.success !== false) { ElMessage.success('已解除'); loadFamRows(props.row.idCard) }
  } catch { /* 拦截器已提示 */ }
}
</script>

<style scoped>
.fam-self { padding: 10px 12px; background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 10px; font-size: 13.5px; color: #334155; }
.fam-meta { margin-left: 8px; color: #64748b; font-size: 12.5px; }
.fam-hint { margin-left: 10px; color: #16a34a; font-size: 12px; }

/* 视觉化流向：本人 → 关系 → 对方 */
.fam-flow { display: flex; align-items: stretch; gap: 10px; margin-top: 12px; padding: 14px; background: linear-gradient(135deg, #f0f9ff 0%, #faf5ff 100%); border: 1px dashed #cbd5e1; border-radius: 12px; }
.fam-box { flex: 1; padding: 10px 12px; border-radius: 10px; min-height: 64px; }
.fam-me { background: #dbeafe; border: 1px solid #93c5fd; }
.fam-other { background: #fce7f3; border: 1px solid #f9a8d4; }
.fam-box-label { font-size: 11px; color: #64748b; letter-spacing: 1px; }
.fam-box-name { font-size: 16px; font-weight: 600; color: #1e293b; margin-top: 2px; }
.fam-box-meta { font-size: 11px; color: #94a3b8; margin-top: 2px; }
.fam-arrow { display: flex; flex-direction: column; align-items: center; justify-content: center; width: 80px; gap: 4px; }
.fam-arrow-hint { font-size: 14px; font-weight: 600; color: #7c3aed; }
.fam-arrow-line { width: 1px; flex: 1; background: linear-gradient(to bottom, #7c3aed, #ec4899); min-height: 10px; }
.fam-arrow-tip { font-size: 11px; color: #64748b; text-align: center; }

.fam-preview { margin-top: 10px; padding: 10px 12px; background: #f0fdf4; border: 1px solid #86efac; border-radius: 8px; font-size: 13px; color: #166534; }

.fam-form { display: flex; gap: 8px; margin-top: 10px; }
.fam-opt-sub { float: right; color: #94a3b8; font-size: 12px; margin-left: 12px; }
.fam-same { color: #16a34a; font-weight: 600; }
.fam-cross { color: #d97706; font-weight: 600; }
.no-tip { font-size: 12px; color: #64748b; margin-top: 6px; }
</style>