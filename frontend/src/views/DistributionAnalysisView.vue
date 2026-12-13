<template>
  <div class="page">
    <el-card shadow="never" class="hdr">
      <div class="hdr-row">
        <div class="hdr-left">
          <span class="hdr-title"><el-icon style="vertical-align: -3px; margin-right: 4px;"><TrendCharts /></el-icon>救助分布分析</span>
          <span class="hdr-sub">按组别展示各救助类型覆盖人数 · 多维度柱状对比</span>
        </div>
        <div class="hdr-tools">
          <el-checkbox v-model="stackMode">堆叠模式</el-checkbox>
          <el-checkbox v-model="showAllSeries">显示全部系列</el-checkbox>
          <el-button type="primary" :icon="Download" :loading="exporting" @click="doExport">
            导出 Excel
          </el-button>
          <el-button :icon="Printer" @click="doPrint">打印</el-button>
          <el-button :icon="Refresh" circle :loading="loading" @click="load" />
        </div>
      </div>
    </el-card>

    <div v-loading="loading" class="body" v-if="data">
      <!-- 系列选择 -->
      <el-card shadow="never" class="series-card">
        <template #header>
          <span class="sc-hd">选择展示的救助类型</span>
        </template>
        <div class="series-grid">
          <el-checkbox
            v-for="s in allSeriesNames"
            :key="s"
            :model-value="activeSeries.includes(s)"
            :disabled="showAllSeries"
            @change="(v) => toggleSeries(s, v)"
          >
            {{ s }}
          </el-checkbox>
        </div>
      </el-card>

      <!-- 主图表 -->
      <el-card shadow="never" class="chart-card">
        <div ref="chartRef" class="chart-box"></div>
      </el-card>

      <!-- 数据表格 -->
      <el-card shadow="never" class="table-card">
        <template #header>
          <div class="tc-hd">
            <span><el-icon style="vertical-align: -3px; margin-right: 4px;"><Document /></el-icon>各组别明细</span>
            <span class="tc-tip">仅展示选中的救助类型</span>
          </div>
        </template>
        <el-table
          :data="tableRows" border stripe size="small" height="400"
          show-summary :summary-method="getSummaries"
          :summary-row-class-name="'summary-row'"
        >
          <el-table-column prop="group" label="组别" width="120" fixed />
          <el-table-column
            v-for="s in filteredSeries"
            :key="s.name"
            :prop="s.name"
            :label="s.name"
            align="center"
            width="110"
          >
            <template #default="{ row }">
              <b :class="{ 'num-zero': !row[s.name] }">{{ row[s.name] || 0 }}</b>
            </template>
          </el-table-column>
          <el-table-column label="合计" align="center" width="120">
            <template #default="{ row }">
              <b class="num-total">{{ row.total }}</b>
            </template>
          </el-table-column>
        </el-table>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onBeforeUnmount, watch, nextTick } from 'vue'
import { Refresh, Download, Printer, Document } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import * as echarts from 'echarts'
import * as api from '../api/social'

const loading = ref(false)
const data = ref(null)
const chartRef = ref(null)
let chart = null

const stackMode = ref(false)
const showAllSeries = ref(true)
const exporting = ref(false)

// 所有系列名（固定顺序）
const allSeriesNames = ['特困', '低保', '高龄补贴', '养老待遇', '两项补贴', '已就业', '大学生', '重残']

async function doExport() {
  if (exporting.value) return
  exporting.value = true
  try {
    const blob = await api.exportDistribution()
    api.downloadBlob(blob, '各组别救助分布明细.xlsx')
    ElMessage.success('导出成功')
  } catch (e) {
    ElMessage.error('导出失败: ' + (e?.message || '请稍后重试'))
  } finally {
    exporting.value = false
  }
}

function doPrint() {
  // 隐藏工具栏/系列选择，只保留图表和表格
  document.querySelectorAll('.hdr-tools, .series-card').forEach(el => el.classList.add('print-hide'))
  // 保存图表为图片，打印时 ECharts canvas 默认不显示，需先转 dataURL 覆盖
  if (chart && chartRef.value) {
    const img = chart.getDataURL({ type: 'png', pixelRatio: 2, backgroundColor: '#fff' })
    const imgEl = document.createElement('img')
    imgEl.src = img
    imgEl.className = 'print-chart-img'
    chartRef.value.style.display = 'none'
    chartRef.value.parentNode.insertBefore(imgEl, chartRef.value)
  }
  setTimeout(() => {
    window.print()
    // 还原
    document.querySelectorAll('.hdr-tools, .series-card').forEach(el => el.classList.remove('print-hide'))
    chartRef.value && (chartRef.value.style.display = '')
    document.querySelectorAll('.print-chart-img').forEach(el => el.remove())
  }, 300)
}

// 当前选中的系列
const activeSeries = ref([...allSeriesNames])

function toggleSeries(name, val) {
  if (val) {
    if (!activeSeries.value.includes(name)) activeSeries.value.push(name)
  } else {
    activeSeries.value = activeSeries.value.filter(s => s !== name)
  }
}

// 根据 showAllSeries 过滤
const filteredSeries = computed(() => {
  if (!data.value?.series) return []
  if (showAllSeries.value) return data.value.series
  return data.value.series.filter(s => activeSeries.value.includes(s.name))
})

// 构造表格行
const tableRows = computed(() => {
  if (!data.value?.groups) return []
  const groups = data.value.groups
  const rows = []
  for (let i = 0; i < groups.length; i++) {
    const row = { group: groups[i], total: 0 }
    for (const s of filteredSeries.value) {
      row[s.name] = s.data[i] || 0
      row.total += row[s.name]
    }
    rows.push(row)
  }
  return rows
})

// 配色
const palette = [
  '#ef4444', '#f59e0b', '#10b981', '#3b82f6',
  '#8b5cf6', '#ec4899', '#0ea5e9', '#6366f1'
]

async function load() {
  loading.value = true
  try {
    const res = await api.getDistribution()
    data.value = res.data || res
    await nextTick()
    renderChart()
  } catch (e) {
    ElMessage.error('加载分布数据失败')
  } finally {
    loading.value = false
  }
}

function renderChart() {
  if (!chartRef.value || !data.value) return
  if (!chart) {
    chart = echarts.init(chartRef.value)
    window.addEventListener('resize', handleResize)
  }

  const groups = data.value.groups || []
  const series = filteredSeries.value.map((s, i) => ({
    name: s.name,
    type: 'bar',
    stack: stackMode.value ? 'total' : undefined,
    barMaxWidth: 40,
    emphasis: { focus: 'series' },
    itemStyle: { borderRadius: stackMode.value ? [0, 0, 0, 0] : [4, 4, 0, 0] },
    data: s.data,
    color: palette[allSeriesNames.indexOf(s.name) % palette.length]
  }))

  const option = {
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      formatter: (params) => {
        let html = `<div style="font-weight:600;margin-bottom:4px">${params[0].axisValue}</div>`
        let total = 0
        for (const p of params) {
          if (p.value) {
            html += `<div>${p.marker} ${p.seriesName}: <b>${p.value}</b> 人</div>`
            total += p.value
          }
        }
        if (stackMode.value && total > 0) {
          html += `<div style="border-top:1px solid #e5e7eb;margin-top:4px;padding-top:4px">合计: <b>${total}</b> 人</div>`
        }
        return html
      }
    },
    legend: {
      data: filteredSeries.value.map(s => s.name),
      top: 0,
      type: 'scroll'
    },
    grid: {
      left: '3%',
      right: '3%',
      bottom: '3%',
      top: 50,
      containLabel: true
    },
    xAxis: {
      type: 'category',
      data: groups,
      axisLabel: { interval: 0, rotate: groups.length > 12 ? 30 : 0 }
    },
    yAxis: {
      type: 'value',
      name: '人数',
      minInterval: 1
    },
    series
  }

  chart.setOption(option, true)
}

function handleResize() {
  chart && chart.resize()
}

// 监听配置变化，重绘图表
watch([stackMode, showAllSeries, activeSeries], () => {
  nextTick(renderChart)
}, { deep: true })

function getSummaries(param) {
  const { columns, data: rows } = param
  const sums = []
  // 第一列写"合计"
  sums[0] = '合计'
  // 每列数值合计
  for (let i = 1; i < columns.length; i++) {
    const col = columns[i]
    const prop = col.property || col.prop
    if (prop && rows.length) {
      sums[i] = rows.reduce((sum, row) => sum + (row[prop] || 0), 0)
    } else {
      sums[i] = ''
    }
  }
  return sums
}

onMounted(load)
onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  if (chart) { chart.dispose(); chart = null }
})
</script>

<style scoped>
.page { padding: 16px; }
.hdr { margin-bottom: 16px; border-radius: 12px; }
.hdr-row { display: flex; align-items: center; justify-content: space-between; }
.hdr-title { font-size: 17px; font-weight: 700; color: #1f2937; }
.hdr-sub { margin-left: 12px; font-size: 13px; color: #6b7280; }
.hdr-tools { display: flex; gap: 12px; align-items: center; }

.body { display: flex; flex-direction: column; gap: 16px; }

.series-card { border-radius: 12px; }
.sc-hd { font-size: 14px; font-weight: 700; color: #374151; }
.series-grid {
  display: flex; flex-wrap: wrap; gap: 16px 24px;
}

.chart-card { border-radius: 12px; }
.chart-box { width: 100%; height: 480px; }

.table-card { border-radius: 12px; }
.tc-hd { display: flex; justify-content: space-between; align-items: center; }
.tc-tip { font-size: 12px; color: #9ca3af; }
.num-zero { color: #d1d5db; font-weight: 400; }
.num-total { color: #be185d; font-size: 15px; }

.summary-row {
  background: #fef9c3 !important;
  font-weight: 700;
}
.summary-row td.el-table__cell {
  font-weight: 700;
  color: #b91c1c;
}

/* ========== 打印样式 ========== */
@media print {
  body * { visibility: hidden; }
  .page, .page * { visibility: visible; }
  .page { position: absolute; left: 0; top: 0; width: 100%; padding: 10px; }
  .print-hide { display: none !important; }
  .hdr { border: none !important; box-shadow: none !important; }
  .series-card { display: none !important; }
  .chart-box, .chart-box canvas { display: none !important; }
  .print-chart-img { display: block !important; width: 100%; max-height: 500px; object-fit: contain; }
  .table-card { page-break-inside: avoid; }
  .el-table { border: 1px solid #999; }
  .el-table th, .el-table td { border: 1px solid #999 !important; color: #000 !important; background: #fff !important; }
  .summary-row td { background: #f5f5f5 !important; color: #000 !important; font-weight: bold !important; }
}
</style>