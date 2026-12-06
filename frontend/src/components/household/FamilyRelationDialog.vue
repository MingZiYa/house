<template>
  <el-dialog v-model="visible" title="家庭关系关联（跨户）" width="680px" append-to-body>
    <div class="fam-self">
      本人：<b>{{ (row && row.name) || '—' }}</b>
      <span class="fam-meta">{{ (row && row.idCard) || '' }} · 户号 {{ (row && row.householdNo) || '—' }}</span>
      <span class="fam-hint">户号不同也能关联</span>
    </div>

    <div class="fam-form">
      <el-select v-model="famOther" filterable remote clearable reserve-keyword
                 placeholder="输入姓名或身份证搜索关联人"
                 :remote-method="searchFamOther" :loading="famSearching" style="flex: 1">
        <el-option v-for="r in famCandidates" :key="r.idCard"
                   :label="`${r.name}（${r.householdNo || '无户号'}）`" :value="r.idCard">
          <span>{{ r.name }}</span>
          <span class="fam-opt-sub">{{ r.householdNo || '无户号' }} · {{ r.idCard }}</span>
        </el-option>
      </el-select>
      <el-select v-model="famRel" placeholder="对方是本人的（可输）" filterable style="width: 160px">
        <el-option v-for="r in FAM_RELS" :key="r" :label="r" :value="r" />
      </el-select>
      <el-button type="primary" :loading="famSaving" :disabled="!famOther || !famRel" @click="saveFam">添加</el-button>
    </div>
    <div class="no-tip">选"儿子/女儿"，对方档案里会按您的性别自动显示"父亲/母亲"；兄弟姐妹按各自性别显示 哥哥/弟弟、姐姐/妹妹 等。仅限档案中已存在的人员。</div>

    <el-table :data="famRows" v-loading="famLoading" size="small" border max-height="300" style="margin-top: 10px">
      <el-table-column prop="otherName" label="关联人" width="100">
        <template #default="{ row }">{{ row.otherName || '（查无档案）' }}</template>
      </el-table-column>
      <el-table-column prop="otherIdCard" label="身份证号" width="170" />
      <el-table-column prop="otherHouseholdNo" label="户号" width="110">
        <template #default="{ row }">{{ row.otherHouseholdNo || '—' }}</template>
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
  '儿子', '女儿', '父亲', '母亲',
  '哥哥', '弟弟', '姐姐', '妹妹',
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
.fam-form { display: flex; gap: 8px; margin-top: 12px; }
.fam-opt-sub { float: right; color: #94a3b8; font-size: 12px; margin-left: 12px; }
.fam-same { color: #16a34a; font-weight: 600; }
.fam-cross { color: #d97706; font-weight: 600; }
.no-tip { font-size: 12px; color: #64748b; margin-top: 6px; }
</style>
