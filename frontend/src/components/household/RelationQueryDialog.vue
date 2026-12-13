<template>
  <el-dialog v-model="visible" title="查询关系" width="720px" append-to-body>
    <div class="rq-search">
      <el-input v-model="rqKw" placeholder="输入姓名 / 身份证，查这个人的全部关系" clearable
                @keyup.enter="rqSearch" style="flex: 1">
        <template #prefix><el-icon><Search /></el-icon></template>
      </el-input>
      <el-button type="primary" :loading="rqLoading" @click="rqSearch">查询</el-button>
    </div>

    <el-table v-if="rqCandidates.length && !rqSelf.idCard" :data="rqCandidates" border stripe size="small"
              style="margin-top: 10px" highlight-current-row max-height="240"
              @current-change="rqPick" @row-click="rqPick">
      <el-table-column prop="name" label="姓名" width="100" />
      <el-table-column prop="idCard" label="身份证号" width="180" />
      <el-table-column prop="householdNo" label="户号" width="130" />
      <el-table-column prop="relation" label="与户主关系" width="100">
        <template #default="{ row }">{{ row.relation || '—' }}</template>
      </el-table-column>
      <el-table-column label="选择" width="80" align="center">
        <template #default="{ row }">
          <el-button link type="primary" @click.stop="rqPick(row)">查看</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div v-if="rqSelf.idCard" class="rq-picked">
      <span>已选：<b>{{ rqSelf.name }}</b>（{{ rqSelf.householdNo || '无户号' }}）</span>
      <el-button link type="primary" @click="rqReset">重新选择</el-button>
    </div>

    <template v-if="rqSelf.idCard">
      <el-divider content-position="left">{{ rqSelf.name }} 的关系</el-divider>
      <el-table :data="rqRows" border stripe size="small" max-height="260" empty-text="该居民暂无关系关联（到居民页「亲属」添加）">
        <el-table-column label="关联人" width="110" align="center">
          <template #default="{ row }">{{ row.otherName || '（查无档案）' }}</template>
        </el-table-column>
        <el-table-column label="对方是本人的" width="120" align="center">
          <template #default="{ row }"><el-tag size="small" type="primary">{{ row.relLabel }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="otherIdCard" label="身份证号" width="170" show-overflow-tooltip />
        <el-table-column label="对方户号" width="120" align="center">
          <template #default="{ row }">
            <span v-if="row.sameHousehold" class="rel-same">同户</span>
            <span v-else>{{ row.otherHouseholdNo || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="otherStatus" label="对方状态" width="95" align="center">
          <template #default="{ row }">{{ row.otherStatus || '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="110" align="center">
          <template #default="{ row }">
            <el-button v-if="!row.sameHousehold && row.otherHouseholdNo" link type="primary"
                       @click="rqJump(row)">查看一户通</el-button>
            <span v-else class="na">—</span>
          </template>
        </el-table-column>
      </el-table>
    </template>

    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { ref, computed, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Search } from '@element-plus/icons-vue'
import * as api from '../../api/household'
import * as relApi from '../../api/relation'

const props = defineProps({ modelValue: { type: Boolean, default: false } })
const emit = defineEmits(['update:modelValue', 'jump'])
const visible = computed({ get: () => props.modelValue, set: (v) => emit('update:modelValue', v) })

const rqKw = ref('')
const rqLoading = ref(false)
const rqCandidates = ref([])
const rqSelf = ref({})
const rqRows = ref([])

watch(() => props.modelValue, (v) => {
  if (!v) return
  rqKw.value = ''
  rqCandidates.value = []
  rqSelf.value = {}
  rqRows.value = []
})

async function rqSearch() {
  const k = rqKw.value.trim()
  if (!k) return ElMessage.warning('请输入姓名或身份证')
  rqLoading.value = true
  rqSelf.value = {}
  rqRows.value = []
  try {
    const res = await api.searchHousehold({ keyword: k, mode: 'exact', page: 1, size: 20 })
    rqCandidates.value = res.data || []
    if (!rqCandidates.value.length) ElMessage.info('没有找到匹配的居民')
    else if (rqCandidates.value.length === 1) await rqPick(rqCandidates.value[0])
  } catch { rqCandidates.value = [] } finally { rqLoading.value = false }
}
async function rqPick(row) {
  if (!row || !row.idCard) return
  rqSelf.value = { name: row.name, idCard: row.idCard, householdNo: row.householdNo }
  try {
    const res = await relApi.listRelation(row.idCard)
    rqRows.value = (res && res.data) || []
  } catch { rqRows.value = [] }
}
function rqReset() {
  rqSelf.value = {}
  rqRows.value = []
}
function rqJump(row) {
  if (row.sameHousehold || !row.otherHouseholdNo) return
  visible.value = false
  emit('jump', row.otherHouseholdNo)
}
</script>

<style scoped>
.rq-search { display: flex; gap: 8px; }
.rq-picked {
  display: flex; align-items: center; justify-content: space-between;
  margin-top: 12px; padding: 6px 10px;
  background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 8px;
  font-size: 13px; color: #334155;
}
.rel-same { color: #16a34a; font-weight: 600; }
.na { color: #cbd5e1; }
</style>