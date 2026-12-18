<template>
  <el-dialog v-model="dialogVisible" title="导入结果" width="640px" append-to-body :close-on-click-modal="false">
    <div v-if="result" class="result-wrap">
      <!-- 统计条 -->
      <div class="stat-row">
        <div class="stat-item total"><span class="num">{{ result.total ?? (result.inserted + result.skipped + result.failed) }}</span><span class="lbl">总行数</span></div>
        <div class="stat-item ok"><span class="num">{{ result.inserted ?? result.count ?? 0 }}</span><span class="lbl">成功</span></div>
        <div class="stat-item skip" v-if="result.skipped != null"><span class="num">{{ result.skipped }}</span><span class="lbl">跳过</span></div>
        <div class="stat-item upd" v-if="result.updated != null"><span class="num">{{ result.updated }}</span><span class="lbl">覆盖</span></div>
        <div class="stat-item fail" v-if="failCount > 0"><span class="num">{{ failCount }}</span><span class="lbl">失败</span></div>
      </div>

      <!-- 被覆盖人员 -->
      <div v-if="overwriteList.length" class="err-block">
        <div class="err-hdr">
          <span style="color: #2563eb;">🔄 被覆盖的人员</span>
          <span class="err-sub">共 {{ overwriteTotal }} 人{{ overwriteTotal > overwriteList.length ? '，展示前 ' + overwriteList.length + ' 条' : '' }}</span>
        </div>
        <el-table :data="overwriteList" border stripe size="small" max-height="220">
          <el-table-column type="index" label="#" width="50" align="center" />
          <el-table-column prop="lineNo" label="行号" width="70" align="center" />
          <el-table-column prop="idCard" label="身份证" width="170" />
          <el-table-column prop="name" label="姓名" width="90" />
          <el-table-column prop="year" label="年度" width="90" />
          <el-table-column prop="type" label="险种" width="120" />
          <el-table-column prop="reason" label="说明" min-width="200">
            <template #default="{ row }"><span class="upd-msg">{{ row.reason }}</span></template>
          </el-table-column>
        </el-table>
      </div>

      <!-- 被跳过人员 -->
      <div v-if="skipList.length" class="err-block">
        <div class="err-hdr">
          <span style="color: #ca8a04;">⚠ 被跳过的人员</span>
          <span class="err-sub">共 {{ skipTotal }} 人{{ skipTotal > skipList.length ? '，展示前 ' + skipList.length + ' 条' : '' }}</span>
        </div>
        <el-table :data="skipList" border stripe size="small" max-height="220">
          <el-table-column type="index" label="#" width="50" align="center" />
          <el-table-column prop="lineNo" label="行号" width="70" align="center" />
          <el-table-column prop="idCard" label="身份证" width="170" />
          <el-table-column prop="name" label="姓名" width="90" />
          <el-table-column prop="year" label="年度" width="90" />
          <el-table-column prop="type" label="险种" width="120" />
          <el-table-column prop="reason" label="原因" min-width="240">
            <template #default="{ row }"><span class="skip-msg">{{ row.reason }}</span></template>
          </el-table-column>
        </el-table>
      </div>

      <!-- 错误明细 -->
      <div v-if="errors.length" class="err-block">
        <div class="err-hdr">
          <span style="color: #dc2626;">❌ 错误明细</span>
          <span class="err-sub">共 {{ errors.length }} 条，最多展示 30 条</span>
        </div>
        <el-table :data="errors" border stripe size="small" max-height="220">
          <el-table-column type="index" label="#" width="50" align="center" />
          <el-table-column prop="lineNo" label="行号" width="70" align="center">
            <template #default="{ row }">{{ row.lineNo || '—' }}</template>
          </el-table-column>
          <el-table-column prop="idCard" label="身份证" width="170">
            <template #default="{ row }">{{ row.idCard || '—' }}</template>
          </el-table-column>
          <el-table-column prop="name" label="姓名" width="90">
            <template #default="{ row }">{{ row.name || '—' }}</template>
          </el-table-column>
          <el-table-column prop="reason" label="错误原因" min-width="240">
            <template #default="{ row }"><span class="err-msg">{{ row.reason }}</span></template>
          </el-table-column>
        </el-table>
      </div>

      <!-- 全部干净 -->
      <div v-if="!overwriteList.length && !skipList.length && !errors.length" class="no-err">
        <el-icon style="margin-right: 4px; color: #16a34a;"><Check /></el-icon>无错误行
      </div>
    </div>
    <template #footer>
      <el-button @click="emit('update:visible', false)">关闭</el-button>
      <el-button type="primary" @click="$emit('reload')">刷新列表</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { Check } from '@element-plus/icons-vue'
import { computed } from 'vue'

const props = defineProps({
  visible: Boolean,
  result: Object
})
const emit = defineEmits(['update:visible', 'reload'])

const dialogVisible = computed({
  get: () => props.visible,
  set: (v) => emit('update:visible', v)
})

const failCount = computed(() => props.result?.failed ?? props.result?.errors?.length ?? 0)

// 覆盖/跳过名单（后端返回 List<Map>，已截断 50）
// 兼容两种后端字段：医保 year/type，新生儿 category/status
const overwriteList = computed(() => {
  const raw = props.result?.overwriteList || []
  return raw.map(r => ({
    ...r,
    year: r.year || r.annualYear || '',
    type: r.type || r.category || '',
  }))
})
const overwriteTotal = computed(() => props.result?.overwriteTotal ?? overwriteList.value.length)
const skipList = computed(() => {
  const raw = props.result?.skipList || []
  return raw.map(r => ({
    ...r,
    year: r.year || r.annualYear || '',
    type: r.type || r.category || '',
  }))
})
const skipTotal = computed(() => props.result?.skipTotal ?? skipList.value.length)

// 后端 errors 可能是 String[]（老格式 "第X行：原因"）或 Object[]（新格式 {lineNo, idCard, name, reason}）
const errors = computed(() => {
  const raw = props.result?.errors || []
  return raw.map(e => {
    if (typeof e === 'string') {
      const m = e.match(/^第(\d+)行[（(]([^)）]*)[)）][：:](.*)$/) || e.match(/^第(\d+)行[：:](.*)$/)
      if (m) {
        return { lineNo: m[1], idCard: m[2] || '', name: '', reason: m[m.length - 1].trim() }
      }
      return { lineNo: '', idCard: '', name: '', reason: e }
    }
    return { lineNo: e.lineNo, idCard: e.idCard, name: e.name, reason: e.reason || e.message || String(e) }
  })
})
</script>

<style scoped>
.result-wrap { display: flex; flex-direction: column; gap: 14px; }
.stat-row { display: flex; gap: 10px; flex-wrap: wrap; }
.stat-item {
  flex: 1; min-width: 90px; padding: 12px 10px; border-radius: 10px; text-align: center;
  background: #f8fafc; border: 1px solid #e2e8f0;
}
.stat-item .num { display: block; font-size: 24px; font-weight: 800; line-height: 1.1; }
.stat-item .lbl { display: block; font-size: 12px; color: #64748b; margin-top: 4px; }
.stat-item.total .num { color: #475569; }
.stat-item.ok { background: #f0fdf4; border-color: #bbf7d0; }
.stat-item.ok .num { color: #16a34a; }
.stat-item.skip { background: #fefce8; border-color: #fde68a; }
.stat-item.skip .num { color: #ca8a04; }
.stat-item.upd { background: #eff6ff; border-color: #bfdbfe; }
.stat-item.upd .num { color: #2563eb; }
.stat-item.fail { background: #fef2f2; border-color: #fecaca; }
.stat-item.fail .num { color: #dc2626; }
.err-block { display: flex; flex-direction: column; gap: 6px; }
.err-hdr { display: flex; justify-content: space-between; font-weight: 600; font-size: 14px; color: #475569; }
.err-sub { font-weight: 400; font-size: 12px; color: #94a3b8; }
.err-msg { color: #b91c1c; font-size: 13px; }
.upd-msg { color: #1d4ed8; font-size: 13px; }
.skip-msg { color: #a16207; font-size: 13px; }
.no-err { padding: 24px; text-align: center; color: #16a34a; font-size: 14px; }
</style>