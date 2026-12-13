<template>
  <div class="page">
    <el-card shadow="never" class="hdr">
      <div class="hdr-row">
        <div class="hdr-left">
          <span class="hdr-title"><el-icon style="vertical-align: -3px; margin-right: 4px;"><DataAnalysis /></el-icon>综合救助统计</span>
          <span class="hdr-sub">一键总览 · 特困 / 低保 / 脱贫 / 高龄补贴 / 养老待遇 / 重残 / 两项补贴 / 就业 / 大学生</span>
        </div>
        <div class="hdr-tools">
          <el-button :icon="Refresh" circle :loading="loading" @click="load" />
        </div>
      </div>
    </el-card>

    <div v-loading="loading" class="body" v-if="data">
      <!-- 顶部 4 大卡：救助核心 -->
      <div class="top-grid">
        <div class="top-card tc-tekun">
          <button class="export-btn" @click="doExport('tekun', '特困人员名单.xlsx')">导出</button>
          <div class="tc-left">
            <div class="tc-label">特困人员救助</div>
            <div class="tc-main-num">{{ data.tekun?.houses || 0 }}<span class="tc-main-unit">户</span></div>
            <div class="tc-sub-num">{{ data.tekun?.people || 0 }} 人</div>
          </div>
        </div>

        <div class="top-card tc-dibao">
          <button class="export-btn" @click="doExport('dibao', '低保在保名单.xlsx')">导出</button>
          <div class="tc-left">
            <div class="tc-label">最低生活保障</div>
            <div class="tc-main-num">{{ data.dibao?.houses || 0 }}<span class="tc-main-unit">户</span></div>
            <div class="tc-sub-num">{{ data.dibao?.people || 0 }} 人</div>
          </div>
          <div class="tc-mid">
            <div class="tc-sub-row"><span class="tc-sub-label">单人保</span><span class="tc-sub-val"><b>{{ data.dibao?.danrenHouses || 0 }}</b> 户 / <b>{{ data.dibao?.danrenPeople || 0 }}</b> 人</span></div>
            <div class="tc-sub-row"><span class="tc-sub-label">整户保</span><span class="tc-sub-val"><b>{{ data.dibao?.zhenghuHouses || 0 }}</b> 户 / <b>{{ data.dibao?.zhenghuPeople || 0 }}</b> 人</span></div>
          </div>
          <div class="tc-right">
            <div class="tc-sub-row"><span class="tc-sub-label">月保障</span><span class="tc-sub-val">¥<b>{{ fmtMoney(data.dibao?.totalMonthly) }}</b></span></div>
            <div class="tc-sub-row"><span class="tc-sub-label">户均</span><span class="tc-sub-val">¥<b>{{ fmtMoney(data.dibao?.avgMonthly) }}</b></span></div>
            <div class="tc-sub-row"><span class="tc-sub-label">年保障</span><span class="tc-sub-val">¥<b>{{ fmtMoney(data.dibao?.totalYearly) }}</b></span></div>
          </div>
        </div>

        <div class="top-card tc-poverty">
          <div class="tc-export-group">
            <button class="export-btn sm" @click="doExport('poverty', '返贫监测名单.xlsx')">返贫监测导出</button>
          </div>
          <div class="tc-left">
            <div class="tc-label">脱贫户 / 监测户</div>
            <div class="tc-main-num">{{ data.povertyTotal?.houses || 0 }}<span class="tc-main-unit">户</span></div>
            <div class="tc-sub-num">{{ data.povertyTotal?.people || 0 }} 人</div>
          </div>
          <div class="tc-right">
            <div class="tc-sub-row"><span class="tc-sub-label">脱贫</span><span class="tc-sub-val"><b>{{ data.tuopinhu?.houses || 0 }}</b> 户 / <b>{{ data.tuopinhu?.people || 0 }}</b> 人</span></div>
            <div class="tc-sub-row"><span class="tc-sub-label">监测</span><span class="tc-sub-val"><b>{{ data.jiancehu?.houses || 0 }}</b> 户 / <b>{{ data.jiancehu?.people || 0 }}</b> 人</span></div>
          </div>
        </div>

        <div class="top-card tc-gaoling">
          <button class="export-btn" @click="doExport('gaoling', '高龄补贴名单.xlsx')">导出</button>
          <div class="tc-left">
            <div class="tc-label">高龄补贴</div>
            <div class="tc-main-num">{{ data.gaoling?.people || 0 }}<span class="tc-main-unit">人</span></div>
          </div>
          <div class="tc-right">
            <div class="tc-sub-row"><span class="tc-sub-label">80-89岁</span><span class="tc-sub-val"><b>{{ data.gaoling?.age80to89 || 0 }}</b> 人</span></div>
            <div class="tc-sub-row"><span class="tc-sub-label">90岁+</span><span class="tc-sub-val"><b>{{ data.gaoling?.age90plus || 0 }}</b> 人</span></div>
          </div>
        </div>
      </div>

      <!-- 中间 4 项：养老 / 重残 / 就业 / 大学生 -->
      <div class="mid-grid">
        <div class="mid-card">
          <button class="export-btn gray" @click="doExport('pension', '养老待遇名单.xlsx')">导出</button>
          <div class="mc-left">
            <div class="mc-label">养老待遇享受</div>
            <div class="mc-num">{{ data.pensionBenefit?.people || 0 }}<span class="mc-unit">人</span></div>
          </div>
          <div class="mc-right">
            <div class="mc-sub-row"><span class="mc-sub-label">职工</span><span class="mc-sub-val"><b>{{ data.pensionBenefit?.worker || 0 }}</b> 人</span></div>
            <div class="mc-sub-row"><span class="mc-sub-label">居民</span><span class="mc-sub-val"><b>{{ data.pensionBenefit?.resident || 0 }}</b> 人</span></div>
          </div>
        </div>

        <div class="mid-card">
          <button class="export-btn gray" @click="doExport('severe', '重残人员名单.xlsx')">导出</button>
          <div class="mc-left">
            <div class="mc-label">重残人员（1/2 级）</div>
            <div class="mc-num">{{ data.severeDisabled?.people || 0 }}<span class="mc-unit">人</span></div>
          </div>
          <div class="mc-right">
            <div class="mc-sub-row">
              <span class="mc-sub-label">等级</span>
              <span class="mc-sub-val">
                <b>{{ bucket(data.severeDisabled?.levelBuckets, '一级') }}</b> /
                <b>{{ bucket(data.severeDisabled?.levelBuckets, '二级') }}</b> /
                <b>{{ bucket(data.severeDisabled?.levelBuckets, '三级及以下') }}</b>
              </span>
            </div>
            <div class="mc-sub-row">
              <span class="mc-sub-label">类别</span>
              <span class="mc-sub-val">
                <span v-for="(c, i) in categoryList" :key="c" :class="{ 'mc-comma': i > 0 }">
                  {{ c }}<b>{{ bucket(data.severeDisabled?.categoryBuckets, c) }}</b>
                </span>
              </span>
            </div>
          </div>
        </div>

        <div class="mid-card">
          <button class="export-btn gray" @click="doExport('employed', '已就业人员名单.xlsx')">导出</button>
          <div class="mc-left">
            <div class="mc-label">已就业人员</div>
            <div class="mc-num">{{ data.employed?.people || 0 }}<span class="mc-unit">人</span></div>
          </div>
        </div>

        <div class="mid-card">
          <button class="export-btn gray" @click="doExport('college', '大学生名单.xlsx')">导出</button>
          <div class="mc-left">
            <div class="mc-label">大学生（在读/毕业）</div>
            <div class="mc-num">{{ data.collegeStudents?.people || 0 }}<span class="mc-unit">人</span></div>
          </div>
        </div>
      </div>

      <!-- 两项补贴 · 三分桶 -->
      <el-card shadow="never" class="blk">
        <template #header>
          <div class="blk-hd">
            <span class="blk-h"><el-icon style="vertical-align: -3px; margin-right: 4px;"><Present /></el-icon>残疾人两项补贴（生活补贴 + 护理补贴）</span>
            <div class="blk-actions">
              <span class="blk-tip">按实际享受状态分桶统计</span>
              <button class="export-btn gray" @click="doExport('subsidy', '两项补贴名单.xlsx')">导出</button>
            </div>
          </div>
        </template>
        <div class="subsidy-grid">
          <div class="sub-card sub-both">
            <div class="sub-icon"><el-icon :size="28"><Present /></el-icon></div>
            <div class="sub-body">
              <div class="sub-num">{{ data.subsidyTwo?.both || 0 }}</div>
              <div class="sub-label">同时享受<br>生活 + 护理</div>
            </div>
          </div>
          <div class="sub-card sub-living">
            <div class="sub-icon"><el-icon :size="28"><Wallet /></el-icon></div>
            <div class="sub-body">
              <div class="sub-num">{{ data.subsidyTwo?.onlyLiving || 0 }}</div>
              <div class="sub-label">仅享受<br>生活补贴</div>
            </div>
          </div>
          <div class="sub-card sub-nursing">
            <div class="sub-icon"><el-icon :size="28"><FirstAidKit /></el-icon></div>
            <div class="sub-body">
              <div class="sub-num">{{ data.subsidyTwo?.onlyNursing || 0 }}</div>
              <div class="sub-label">仅享受<br>护理补贴</div>
            </div>
          </div>
        </div>
        <div class="subsidy-summary">
          两项补贴合计覆盖 <b>{{ ((data.subsidyTwo?.both || 0) + (data.subsidyTwo?.onlyLiving || 0) + (data.subsidyTwo?.onlyNursing || 0)) }}</b> 人
          （占重残 {{ data.severeDisabled?.people || 0 }} 人的
          <b>{{ calcRate((data.subsidyTwo?.both || 0) + (data.subsidyTwo?.onlyLiving || 0) + (data.subsidyTwo?.onlyNursing || 0), data.severeDisabled?.people) }}%</b>）
        </div>
      </el-card>

      <!-- 底部详表：脱贫户 vs 监测户 -->
      <el-card shadow="never" class="blk">
        <template #header>
          <div class="blk-hd">
            <span class="blk-h"><el-icon style="vertical-align: -3px; margin-right: 4px;"><Odometer /></el-icon>脱贫户 / 监测户 明细</span>
          </div>
        </template>
        <el-table :data="povertyRows" border stripe size="small">
          <el-table-column prop="type" label="类型" width="120">
            <template #default="{ row }">
              <el-tag :type="row.tagType">{{ row.type }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="houses" label="户数" width="120" align="center">
            <template #default="{ row }"><b>{{ row.houses }}</b></template>
          </el-table-column>
          <el-table-column prop="people" label="人数" width="120" align="center">
            <template #default="{ row }"><b>{{ row.people }}</b></template>
          </el-table-column>
          <el-table-column label="户均人数" width="120" align="center">
            <template #default="{ row }">{{ row.houses ? (row.people / row.houses).toFixed(1) : '-' }}</template>
          </el-table-column>
          <el-table-column label="占总人口比例" align="center">
            <template #default="{ row }">{{ calcRate(row.people, data.totalPopulation) }}%</template>
          </el-table-column>
        </el-table>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import * as api from '../api/social'

const loading = ref(false)
const data = ref(null)
const exporting = ref(false)

async function load() {
  loading.value = true
  try {
    const res = await api.getSocialOverview()
    data.value = res.data || res
  } catch (e) {
    ElMessage.error('加载统计数据失败')
  } finally {
    loading.value = false
  }
}

/** 导出按钮统一入口 */
async function doExport(type, filename) {
  if (exporting.value) return
  exporting.value = true
  try {
    const blob = await api.exportSocial(type)
    api.downloadBlob(blob, filename)
    ElMessage.success('导出成功')
  } catch (e) {
    ElMessage.error('导出失败: ' + (e?.message || '请稍后重试'))
  } finally {
    exporting.value = false
  }
}

const povertyRows = computed(() => {
  if (!data.value) return []
  return [
    { type: '脱贫户', tagType: 'success', houses: data.value.tuopinhu?.houses || 0, people: data.value.tuopinhu?.people || 0 },
    { type: '监测户', tagType: 'warning', houses: data.value.jiancehu?.houses || 0, people: data.value.jiancehu?.people || 0 },
    { type: '合计',   tagType: 'danger', houses: data.value.povertyTotal?.houses || 0, people: data.value.povertyTotal?.people || 0 }
  ]
})

function calcRate(n, d) {
  if (!d || !n) return 0
  return Math.round(n * 1000.0 / d) / 10
}

function fmtMoney(v) {
  if (v == null) return '0.00'
  const n = Number(v)
  if (isNaN(n)) return '0.00'
  return n.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}

function bucket(map, key) {
  if (!map) return 0
  return map[key] || 0
}

const categoryList = ['视力残疾', '听力残疾', '肢体残疾', '智力残疾', '精神残疾', '多重残疾']

onMounted(load)
</script>

<style scoped>
.page { padding: 16px; }
.hdr { margin-bottom: 16px; border-radius: 12px; }
.hdr-row { display: flex; align-items: center; justify-content: space-between; }
.hdr-title { font-size: 17px; font-weight: 700; color: #1f2937; }
.hdr-sub { margin-left: 12px; font-size: 13px; color: #6b7280; }
.hdr-tools { display: flex; gap: 8px; }

.body { display: flex; flex-direction: column; gap: 16px; }

/* ========== 顶部 4 大卡 ========== */
.top-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
}

/* ========== 顶部 4 大卡（左右结构） ========== */
.top-card {
  border-radius: 14px;
  padding: 20px 22px;
  color: #fff;
  position: relative;
  overflow: hidden;
  display: flex;
  gap: 16px;
  align-items: stretch;
}
.top-card::before {
  content: '';
  position: absolute;
  right: -30px; top: -30px;
  width: 120px; height: 120px;
  background: rgba(255,255,255,0.12);
  border-radius: 50%;
}
.top-card::after {
  content: '';
  position: absolute;
  right: 30px; bottom: -50px;
  width: 100px; height: 100px;
  background: rgba(255,255,255,0.08);
  border-radius: 50%;
}

/* 左栏：标签 + 主数字 */
.tc-left {
  flex: 0 0 130px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
  position: relative;
  z-index: 1;
}
.tc-label { font-size: 13px; opacity: 0.9; margin-bottom: 8px; }
.tc-main-num { font-size: 32px; font-weight: 800; letter-spacing: -1px; line-height: 1.1; }
.tc-main-unit { font-size: 13px; margin-left: 2px; opacity: 0.85; font-weight: 500; }
.tc-sub-num { font-size: 14px; opacity: 0.9; margin-top: 2px; }

/* 中栏：单人保 / 整户保分桶（仅低保卡片用） */
.tc-mid {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 6px;
  padding-left: 16px;
  border-left: 1px dashed rgba(255,255,255,0.4);
  position: relative;
  z-index: 1;
}

/* 右栏：明细分档 */
.tc-right {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 6px;
  padding-left: 16px;
  border-left: 1px dashed rgba(255,255,255,0.4);
  position: relative;
  z-index: 1;
}
/* 只有 tc-left 的大卡（特困），让左栏撑满 */
.top-card:not(:has(.tc-right)) > .tc-left { flex: 1; }
.tc-right:empty { display: none; }
.tc-sub-row {
  display: flex;
  align-items: center;
  font-size: 13px;
  line-height: 1.5;
}
.tc-sub-label {
  font-weight: 600;
  width: 54px;
  flex-shrink: 0;
  opacity: 0.95;
}
.tc-sub-val { opacity: 0.95; }
.tc-sub-val b { font-weight: 800; font-size: 14px; margin: 0 2px; }

.tc-tekun    { background: linear-gradient(135deg, #f59e0b 0%, #d97706 100%); }
.tc-dibao    { background: linear-gradient(135deg, #ef4444 0%, #dc2626 100%); }
.tc-poverty  { background: linear-gradient(135deg, #16a34a 0%, #15803d 100%); }
.tc-gaoling  { background: linear-gradient(135deg, #8b5cf6 0%, #6d28d9 100%); }

/* ========== 中间 4 小卡 ========== */
.mid-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
}
.mid-card {
  background: #fff;
  border-radius: 12px;
  padding: 18px 20px;
  border: 1px solid #e5e7eb;
  display: flex;
  gap: 16px;
  transition: transform 0.15s, box-shadow 0.15s;
  align-items: stretch;
}
.mid-card:hover { transform: translateY(-2px); box-shadow: 0 6px 20px rgba(0,0,0,0.06); }

/* 左栏：标签 + 主数字 */
.mc-left {
  flex: 0 0 140px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
}
.mc-left .mc-label { margin-bottom: 4px; }
.mc-left .mc-num { line-height: 1.1; }

/* 右栏：明细分档 */
.mc-right {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 8px;
  padding-left: 16px;
  border-left: 1px dashed #e5e7eb;
}
/* 只有 mc-left 的小卡（就业/大学生），让左栏撑满 */
.mid-card:not(:has(.mc-right)) > .mc-left { flex: 1; }
.mc-right:empty { display: none; }

.mc-label { font-size: 13px; color: #6b7280; margin-bottom: 4px; }
.mc-num { font-size: 28px; font-weight: 800; color: #1f2937; }
.mc-unit { font-size: 14px; color: #6b7280; font-weight: 500; margin-left: 2px; }

/* ========== 右栏分档明细 ========== */
.mc-sub-row {
  display: flex;
  align-items: center;
  font-size: 13px;
  line-height: 1.5;
}
.mc-sub-label {
  color: #374151;
  font-weight: 600;
  width: 44px;
  flex-shrink: 0;
}
.mc-sub-val { color: #4b5563; }
.mc-sub-val b { color: #dc2626; font-weight: 800; font-size: 14px; margin: 0 2px; }
.mc-comma::before { content: ' · '; color: #d1d5db; }

/* ========== 通用块头 ========== */
.blk { border-radius: 12px; }
.blk-hd { display: flex; align-items: baseline; justify-content: space-between; }
.blk-h { font-size: 15px; font-weight: 700; color: #1f2937; }
.blk-tip { font-size: 12px; color: #9ca3af; }

/* ========== 两项补贴三分桶 ========== */
.subsidy-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 16px;
  margin-bottom: 14px;
}
.sub-card {
  border-radius: 12px;
  padding: 18px;
  display: flex;
  gap: 14px;
  align-items: center;
  border: 1px solid #e5e7eb;
  transition: transform 0.15s;
}
.sub-card:hover { transform: translateY(-2px); }
.sub-icon { display: flex; align-items: center; justify-content: center; flex-shrink: 0; width: 48px; height: 48px; border-radius: 10px; background: rgba(255,255,255,0.5); }
.sub-num { font-size: 32px; font-weight: 800; color: #1f2937; }
.sub-label { font-size: 13px; color: #6b7280; margin-top: 2px; line-height: 1.4; }
.sub-both    { background: linear-gradient(135deg, #fef9c3 0%, #fef3c7 100%); }
.sub-living  { background: linear-gradient(135deg, #dcfce7 0%, #bbf7d0 100%); }
.sub-nursing { background: linear-gradient(135deg, #dbeafe 0%, #bfdbfe 100%); }

.subsidy-summary {
  padding: 12px 16px;
  background: #f9fafb;
  border-radius: 8px;
  font-size: 13px;
  color: #374151;
}
.subsidy-summary b { color: #be185d; }

/* ========== 导出按钮 ========== */
.export-btn {
  position: absolute;
  top: 12px; right: 12px;
  background: rgba(255,255,255,0.25);
  border: 1px solid rgba(255,255,255,0.5);
  color: #fff;
  padding: 4px 12px;
  border-radius: 16px;
  font-size: 12px;
  cursor: pointer;
  z-index: 2;
  backdrop-filter: blur(4px);
  transition: background 0.15s;
}
.export-btn:hover { background: rgba(255,255,255,0.4); }
.export-btn.sm { padding: 3px 8px; font-size: 11px; }

.mid-card .export-btn {
  position: absolute;
  top: 10px; right: 12px;
  background: #fff;
  border: 1px solid #d1d5db;
  color: #374151;
}
.mid-card .export-btn:hover { background: #f3f4f6; border-color: #9ca3af; }

.export-btn.gray {
  background: #fff;
  border: 1px solid #d1d5db;
  color: #374151;
  position: absolute;
  top: 10px; right: 12px;
}
.export-btn.gray:hover { background: #f3f4f6; }

.tc-export-group {
  position: absolute;
  top: 10px; right: 10px;
  display: flex; gap: 6px; z-index: 2;
}

.blk-actions { display: flex; align-items: center; gap: 10px; }
.blk-actions .export-btn.gray {
  position: static; top: auto; right: auto;
  background: #fff; border: 1px solid #d1d5db; color: #374151;
  padding: 4px 12px; border-radius: 16px; font-size: 12px; cursor: pointer;
}
.blk-actions .export-btn.gray:hover { background: #f3f4f6; }

/* mid-card 需要 position: relative 让 absolute 按钮生效 */
.mid-card { position: relative; }

@media (max-width: 900px) {
  .top-grid, .mid-grid, .subsidy-grid { grid-template-columns: repeat(2, 1fr); }
}
@media (max-width: 600px) {
  .top-grid, .mid-grid, .subsidy-grid { grid-template-columns: 1fr; }
  .hdr-sub { display: none; }
}
</style>