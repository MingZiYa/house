<template>
  <div class="page">
    <el-card shadow="never" class="filter-card">
      <div class="fbar">
        <div class="fbar-filters">
          <el-form :inline="true" :model="query" @submit.prevent>
            <el-form-item label="事件">
              <el-select v-model="query.event" placeholder="全部" clearable style="width:150px" @change="reload">
                <el-option label="登录成功" value="LOGIN_OK" />
                <el-option label="登录失败" value="LOGIN_FAIL" />
                <el-option label="退出" value="LOGOUT" />
                <el-option label="写操作" value="WRITE" />
                <el-option label="导出" value="EXPORT" />
              </el-select>
            </el-form-item>
            <el-form-item label="用户名">
              <el-input v-model="query.username" placeholder="模糊" clearable style="width:140px" @input="scheduleSearch" />
            </el-form-item>
            <el-form-item label="IP">
              <el-input v-model="query.ip" placeholder="如 192.168.1." clearable style="width:150px" @input="scheduleSearch" />
            </el-form-item>
            <el-form-item label="路径">
              <el-input v-model="query.keyword" placeholder="如 /export" clearable style="width:150px" @input="scheduleSearch" />
            </el-form-item>
            <el-form-item label="日期">
              <el-date-picker v-model="query.dateRange" type="daterange" value-format="YYYY-MM-DD"
                              start-placeholder="开始" end-placeholder="结束" style="width:260px" @change="reload" />
            </el-form-item>
          </el-form>
        </div>
        <div class="bar-right">
          <el-button :icon="Refresh" @click="reload" :loading="loading">刷新</el-button>
          <el-button type="primary" @click="onExport">导出CSV</el-button>
          <el-button type="warning" @click="onCleanup">清理旧记录</el-button>
        </div>
      </div>
    </el-card>

    <el-card shadow="never" class="tbl">
      <el-table :data="rows" v-loading="loading" border stripe max-height="calc(100vh - 300px)">
        <el-table-column type="index" label="#" width="55" align="center" />
        <el-table-column prop="createTime" label="时间" min-width="170" />
        <el-table-column label="事件" width="110" align="center">
          <template #default="{ row }">
            <el-tag :type="EVENTS[row.event]?.type || 'info'" effect="light">{{ EVENTS[row.event]?.label || row.event }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="username" label="用户" min-width="120">
          <template #default="{ row }">{{ row.username || '—' }}</template>
        </el-table-column>
        <el-table-column prop="ip" label="IP" min-width="130" />
        <el-table-column prop="detail" label="详情" min-width="180" show-overflow-tooltip />
        <el-table-column prop="httpStatus" label="状态" width="80" align="center" />
        <el-table-column prop="userAgent" label="User-Agent" min-width="220" show-overflow-tooltip />
      </el-table>

      <el-pagination class="pager" layout="total, sizes, prev, pager, next, jumper"
        :total="total" v-model:current-page="query.page" v-model:page-size="query.size"
        :page-sizes="[20,50,100,200]" @current-change="load" @size-change="reload" />
    </el-card>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { listAccessLogs, cleanupAccessLogs, exportAccessLogs } from '../api/accessLog'
import { useDebounceFn } from '../composables/useDebounce'

const EVENTS = {
  LOGIN_OK:   { label: '登录成功', type: 'success' },
  LOGIN_FAIL: { label: '登录失败', type: 'danger' },
  LOGOUT:     { label: '退出',     type: 'info' },
  WRITE:      { label: '写操作',   type: 'warning' },
  EXPORT:     { label: '导出',     type: 'primary' }
}

const rows = ref([])
const total = ref(0)
const loading = ref(false)
const query = reactive({ event: '', username: '', ip: '', keyword: '', dateRange: [], page: 1, size: 20 })

const scheduleSearch = useDebounceFn(() => { query.page = 1; load() }, 350)

async function load() {
  loading.value = true
  try {
    const res = await listAccessLogs({
      event: query.event,
      username: query.username,
      ip: query.ip,
      keyword: query.keyword,
      start: query.dateRange?.[0] || '',
      end: query.dateRange?.[1] || '',
      page: query.page,
      size: query.size
    })
    rows.value = res.data || []
    total.value = res.total || 0
  } finally { loading.value = false }
}

function reload() { query.page = 1; load() }

function currentFilters() {
  return {
    event: query.event,
    username: query.username,
    ip: query.ip,
    keyword: query.keyword,
    start: query.dateRange?.[0] || '',
    end: query.dateRange?.[1] || ''
  }
}

function onExport() { exportAccessLogs(currentFilters()) }

function onCleanup() {
  const endDate = query.dateRange?.[1]
  if (!endDate) {
    ElMessage.warning('请先在上方「日期」筛选器里选择结束日期')
    return
  }
  ElMessageBox.confirm(
    `将删除 ${endDate} 及之前的所有访问日志，不可恢复。继续？`,
    '清理旧记录',
    { type: 'warning', confirmButtonText: '确认清理', cancelButtonText: '取消' }
  ).then(() => {
    cleanupAccessLogs({ before: endDate }).then((res) => {
      ElMessage.success(res.message || `已清理 ${endDate} 及之前的记录`)
      reload()
    })
  }).catch(() => {})
}

onMounted(load)
</script>

<style scoped>
.page { display: flex; flex-direction: column; gap: 14px; }
.fbar { display: flex; align-items: flex-start; justify-content: space-between; gap: 10px 16px; flex-wrap: wrap; }
.fbar-filters { flex: 1 1 auto; min-width: 0; }
.fbar-filters .el-form-item { margin-bottom: 8px; }
.bar-right { display: flex; gap: 10px; flex: 0 0 auto; }
.pager { margin-top: 12px; justify-content: flex-end; }
</style>