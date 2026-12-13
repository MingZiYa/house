<template>
  <el-drawer
    v-model="visible"
    title="⚡ 全局快速搜索"
    direction="rtl"
    size="720px"
    destroy-on-close
    append-to-body
    :modal="false"
    :close-on-click-modal="false"
    class="quicksearch-drawer"
    @opened="onDrawerOpened"
  >
    <!-- 搜索栏 -->
    <div class="qs-bar">
      <el-radio-group v-model="mode" class="qs-mode">
        <el-radio-button value="exact">🎯 精准</el-radio-button>
        <el-radio-button value="household">🏠 同户</el-radio-button>
      </el-radio-group>
      <el-select v-model="group" placeholder="全部组别" clearable filterable
                 class="qs-group" @clear="doSearch()" @change="doSearch()">
        <el-option v-for="g in groups" :key="g" :label="g" :value="g" />
      </el-select>
      <el-input
        ref="kwRef"
        v-model="keyword"
        :placeholder="mode === 'household' ? '户号 / 户主 / 任意成员' : '姓名 / 身份证 / 手机号'"
        clearable
        :loading="loading"
        @keyup.enter="doSearch"
        @clear="resetKw"
      >
        <template #prefix><el-icon><Search /></el-icon></template>
      </el-input>
      <el-button type="primary" :loading="loading" @click="doSearch">查询</el-button>
      <el-button @click="reset">重置</el-button>
    </div>

    <!-- 统计卡片 -->
    <div v-if="searched && summary && hasSummary" class="qs-summary">
      <div class="sum-item"><b>{{ total }}</b><span>查询结果</span></div>
      <div class="sum-item" v-if="summary.totalHouseholds != null"><b>{{ summary.totalHouseholds }}</b><span>总户数</span></div>
      <div class="sum-item" v-if="summary.ageAvg != null"><b>{{ summary.ageAvg }}</b><span>平均年龄</span></div>
      <div class="sum-item" v-if="summary.maleCount != null || summary.femaleCount != null">
        <b>{{ (summary.maleCount||0) + (summary.femaleCount||0) }}</b><span>男{{ summary.maleCount||0 }}/女{{ summary.femaleCount||0 }}</span>
      </div>
    </div>

    <!-- 卡片列表 -->
    <div v-if="list.length" class="qs-list-wrap">
      <div class="qs-count">共 <b>{{ total }}</b> 条结果
        <span v-if="mode === 'household'" class="qs-hint">（同户模式，每户一行展示户主）</span>
      </div>

      <div class="qs-card-list">
        <div v-for="(row, idx) in list" :key="row.idCard || row.id" class="person-card">
          <!-- 卡片头 -->
          <div class="pc-head">
            <span class="pc-idx">{{ (page - 1) * pageSize + idx + 1 }}</span>
            <b class="pc-name" :class="'g-' + (row.gender||'')">{{ row.name || '-' }}</b>
            <el-button link size="small" class="copy-btn head-copy" @click="copy(row.name)">
              <el-icon><CopyDocument /></el-icon>
            </el-button>
            <el-tag v-if="row.status === '死亡'" type="danger" size="small" effect="dark">已故</el-tag>
            <el-tag v-else type="success" size="small" effect="plain">{{ row.status || '正常' }}</el-tag>
            <span v-if="row.relation" class="pc-rel">· {{ row.relation }}</span>
          </div>
          <!-- 字段网格 -->
          <div class="pc-grid">
            <div class="pc-item"><span class="lb">性别</span>
              <span :class="'g-' + (row.gender||'')">{{ row.gender || '-' }}</span>
              <el-button link size="small" class="copy-btn" @click="copy(row.gender)"><el-icon><CopyDocument /></el-icon></el-button></div>
            <div class="pc-item"><span class="lb">年龄</span>
              <span>{{ row.age != null ? row.age + '岁' : '-' }}</span>
              <el-button link size="small" class="copy-btn" @click="copy(row.age)"><el-icon><CopyDocument /></el-icon></el-button></div>
            <div class="pc-item full"><span class="lb">身份证</span>
              <span class="mono">{{ row.idCard || '-' }}</span>
              <el-button link size="small" class="copy-btn" @click="copy(row.idCard)"><el-icon><CopyDocument /></el-icon></el-button></div>
            <div class="pc-item"><span class="lb">组别</span>
              <span>{{ row.group || '-' }}</span>
              <el-button link size="small" class="copy-btn" @click="copy(row.group)"><el-icon><CopyDocument /></el-icon></el-button></div>
            <div class="pc-item"><span class="lb">手机号码</span>
              <span class="mono">{{ row.phone || '-' }}</span>
              <el-button link size="small" class="copy-btn" @click="copy(row.phone)"><el-icon><CopyDocument /></el-icon></el-button></div>
            <div class="pc-item" v-if="row.headName"><span class="lb">户主</span>
              <span>{{ row.headName }}</span>
              <el-button link size="small" class="copy-btn" @click="copy(row.headName)"><el-icon><CopyDocument /></el-icon></el-button>
              <span v-if="row.name === row.headName" class="self-tag">本人</span>
            </div>
            <div class="pc-item" v-if="row.householdNo"><span class="lb">户号</span>
              <el-button link size="small" class="copy-btn" @click="copy(row.householdNo)">
                <el-icon><CopyDocument /></el-icon>
              </el-button></div>
            <div class="pc-item danger" v-if="row.deathDate"><span class="lb">死亡日期</span>
              <span>{{ row.deathDate }}</span>
              <el-button link size="small" class="copy-btn" @click="copy(row.deathDate)"><el-icon><CopyDocument /></el-icon></el-button></div>
          </div>
        </div>
      </div>

      <!-- 分页 -->
      <div v-if="total > pageSize" class="qs-pager">
        <el-pagination
          background
          layout="prev, pager, next"
          :total="total"
          :page-size="pageSize"
          v-model:current-page="page"
          @current-change="doSearch(false)"
        />
      </div>
    </div>

    <!-- 空状态 -->
    <div v-else-if="searched" class="qs-empty">
      <el-empty description="未找到匹配的数据" />
    </div>
    <div v-else class="qs-empty qs-tip">
      <el-icon :size="48" color="#c0c4cc"><Search /></el-icon>
      <p>输入关键词，回车或点查询</p>
      <p class="qs-sub">精准模式只匹配精确结果 · 同户模式匹配整户成员</p>
    </div>

    <div class="drawer-footer">
      <div class="footer-hint">
        <el-icon><Key /></el-icon>
        快捷键 <kbd>Ctrl</kbd>+<kbd>Shift</kbd>+<kbd>K</kbd> 快速唤起
        · 点击任意单元格即可复制
      </div>
    </div>
  </el-drawer>
</template>

<script setup>
import { ref, computed, nextTick, watch } from 'vue'
import { Search, Key, CopyDocument } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { searchHousehold, getOptions } from '../api/household'

const props = defineProps({ modelValue: Boolean })
const emit = defineEmits(['update:modelValue'])

const visible = computed({
  get: () => props.modelValue,
  set: (v) => emit('update:modelValue', v)
})

const kwRef = ref(null)
const keyword = ref('')
const mode = ref('exact')
const group = ref('')
const groups = ref([])
const loading = ref(false)
const list = ref([])
const total = ref(0)
const summary = ref(null)
const page = ref(1)
const pageSize = ref(50)
const searched = ref(false)

const hasSummary = computed(() => {
  if (!summary.value) return false
  const s = summary.value
  return [s.totalHouseholds, s.ageAvg, s.maleCount, s.femaleCount, s.totalResidents]
    .some(v => v != null)
})

// 抽屉打开时加载组别列表
watch(visible, (v) => { if (v && !groups.value.length) loadGroups() })
async function loadGroups() {
  try {
    const o = await getOptions()
    groups.value = o.groups || []
  } catch {}
}

function focusInput() {
  nextTick(() => kwRef.value?.focus())
}

function onDrawerOpened() {
  setTimeout(() => {
    const d = document.querySelector('.quicksearch-drawer.el-drawer')
    if (!d || !document.body.contains(d) || !d.parentElement) return
    d.parentElement.style.pointerEvents = 'none'
    d.style.pointerEvents = 'auto'
    focusInput()
  }, 50)
}

function reset() {
  keyword.value = ''
  group.value = ''
  list.value = []
  total.value = 0
  summary.value = null
  searched.value = false
  page.value = 1
}
function resetKw() { keyword.value = '' }

async function doSearch(resetPage = true) {
  if (resetPage) page.value = 1
  const kw = keyword.value.trim()
  // 允许只按组别查询（keyword 为空也能搜）
  if (!kw && !group.value) { ElMessage.warning('请输入关键词或选择组别'); return }
  loading.value = true
  searched.value = true
  try {
    const params = {
      keyword: kw,
      mode: mode.value,
      page: page.value,
      size: pageSize.value
    }
    if (group.value) params.group = group.value
    const res = await searchHousehold(params)
    list.value = res.data || []
    total.value = res.total || list.value.length || 0
    summary.value = res.summary || null
  } catch (e) {
    ElMessage.error('查询失败')
  } finally {
    loading.value = false
  }
}

// 点击单元格复制
async function copy(val) {
  if (val == null || val === '-') return
  const text = String(val)
  try {
    await navigator.clipboard.writeText(text)
    ElMessage.success(`已复制：${text}`)
  } catch {
    // 降级方案
    const ta = document.createElement('textarea')
    ta.value = text
    document.body.appendChild(ta)
    ta.select()
    document.execCommand('copy')
    document.body.removeChild(ta)
    ElMessage.success(`已复制：${text}`)
  }
}

defineExpose({ open: () => emit('update:modelValue', true) })
</script>

<style scoped>
.qs-bar {
  display: flex; flex-wrap: wrap; gap: 8px; align-items: center;
  padding: 12px; background: linear-gradient(135deg, #f0f4ff 0%, #faf5ff 100%);
  border-radius: 10px; margin-bottom: 14px; border: 1px solid #e0e7ff;
}
.qs-bar .el-input { flex: 1; min-width: 180px; }
.qs-mode { flex-shrink: 0; }
.qs-group { width: 130px; flex-shrink: 0; }

/* 统计卡片 */
.qs-summary { display: flex; gap: 10px; margin-bottom: 12px; }
.sum-item {
  flex: 1; display: flex; flex-direction: column; align-items: center;
  padding: 10px 8px; background: #fff; border: 1px solid #e5e7eb;
  border-radius: 8px; transition: all 0.15s;
}
.sum-item:hover { border-color: #667eea; box-shadow: 0 2px 8px rgba(102,126,234,.12); }
.sum-item b { font-size: 20px; font-weight: 700; color: #667eea; line-height: 1.2; }
.sum-item span { font-size: 12px; color: #6b7280; margin-top: 2px; }

.qs-list-wrap { display: flex; flex-direction: column; }
.qs-count { color: #6b7280; font-size: 13px; padding: 6px 2px 10px; }
.qs-count b { color: #1d4ed8; font-size: 15px; }
.qs-hint { color: #9ca3af; font-size: 12px; margin-left: 8px; }

/* 卡片列表 */
.qs-card-list { display: flex; flex-direction: column; gap: 10px; max-height: calc(100vh - 300px); overflow-y: auto; padding-right: 4px; }

.person-card {
  background: #fff; border: 1px solid #e5e7eb; border-radius: 10px;
  padding: 12px 14px; transition: all 0.15s;
}
.person-card:hover { border-color: #667eea; box-shadow: 0 2px 10px rgba(102,126,234,.12); }

.pc-head { display: flex; align-items: center; gap: 8px; margin-bottom: 10px; padding-bottom: 8px; border-bottom: 1px dashed #e5e7eb; }
.pc-idx {
  width: 22px; height: 22px; display: inline-flex; align-items: center; justify-content: center;
  background: #667eea; color: #fff; border-radius: 50%; font-size: 11px; font-weight: 700;
}
.pc-name { font-size: 17px; font-weight: 700; color: #111827; }
.pc-rel { color: #6b7280; font-size: 13px; }

.pc-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px 14px; }
.pc-item { display: flex; align-items: center; gap: 6px; font-size: 13px; }
.pc-item.full { grid-column: span 3; }
.pc-item .lb { color: #9ca3af; min-width: 60px; flex-shrink: 0; font-size: 12px; }
.pc-item b { color: #111827; font-weight: 600; }
.pc-item.danger { background: #fef2f2; border-radius: 6px; padding: 4px 8px; margin: 2px -2px; }
.pc-item.danger .lb { color: #dc2626; }
.self-tag {
  display: inline-block; font-size: 10px; padding: 0 5px; border-radius: 8px;
  background: #dbeafe; color: #1d4ed8; margin-left: 4px; font-weight: 600;
}
.copy-btn:deep(.el-icon) { font-size: 13px; width: 13px; height: 13px; }
.copy-btn {
  padding: 2px 5px !important; margin-left: 2px !important;
  color: #94a3b8 !important;
  border-radius: 4px !important;
  transition: all 0.15s !important;
}
.copy-btn:hover {
  color: #1d4ed8 !important;
  background: #eff6ff !important;
  transform: scale(1.12);
}
.copy-btn.head-copy { margin-left: -2px !important; opacity: 0.6; }
.copy-btn.head-copy:hover { opacity: 1; }

.g-男 { color: #3b82f6; font-weight: 600; }
.g-女 { color: #ec4899; font-weight: 600; }
.mono { font-family: 'SF Mono', Consolas, monospace; font-size: 12.5px; }

.qs-pager { display: flex; justify-content: flex-end; margin-top: 12px; }

.qs-empty {
  display: flex; flex-direction: column; align-items: center; justify-content: center;
  padding: 60px 20px; color: #9ca3af;
}
.qs-tip p { margin-top: 10px; font-size: 14px; color: #6b7280; }
.qs-tip .qs-sub { font-size: 12px; color: #9ca3af; margin-top: 4px; }

.drawer-footer {
  margin-top: 16px; padding-top: 12px; border-top: 1px solid #e5e7eb;
}
.footer-hint { color: #9ca3af; font-size: 12px; display: flex; align-items: center; gap: 4px; flex-wrap: wrap; }
.footer-hint kbd {
  background: #f3f4f6; border: 1px solid #d1d5db; border-radius: 3px;
  padding: 1px 6px; font-size: 11px; font-family: inherit;
}
</style>