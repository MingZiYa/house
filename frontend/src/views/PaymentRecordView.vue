<template>
  <div>
    <!-- 顶部 Banner -->
    <el-card class="mb">
      <div style="display:flex;justify-content:space-between;align-items:center;">
        <div>
          <h2 style="margin:0">养老缴费记录</h2>
          <p style="margin:4px 0 0;color:#888;font-size:13px">防扯皮 · 谁出钱、谁操作、哪一年交的，一目了然</p>
        </div>
        <div>
          <el-tag type="warning" effect="plain" size="large">
            记录数 <strong>{{ summaryInfo.totalRecords }}</strong>
          </el-tag>
          <el-tag type="success" effect="plain" size="large" style="margin-left:8px">
            覆盖 <strong>{{ summaryInfo.totalPersons }}</strong> 人
          </el-tag>
          <el-tag type="primary" effect="plain" size="large" style="margin-left:8px">
            总金额 <strong>{{ summaryInfo.totalAmount }}</strong> 元
          </el-tag>
        </div>
      </div>
    </el-card>

    <!-- 筛选栏 -->
    <el-card class="mb">
      <el-form :inline="true" @submit.prevent>
        <el-form-item>
          <el-input v-model="query.keyword" placeholder="姓名/身份证" clearable style="width:200px" @keyup.enter="reload" />
        </el-form-item>
        <el-form-item>
          <el-select v-model="query.year" placeholder="缴费年度" clearable style="width:120px">
            <el-option v-for="y in YEARS" :key="y" :label="y" :value="y" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-select v-model="query.paymentType" placeholder="缴费性质" clearable style="width:140px">
            <el-option v-for="(v,k) in typeOptions" :key="k" :label="v" :value="Number(k)" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-select v-model="query.payerType" placeholder="付款人类型" clearable style="width:130px">
            <el-option v-for="(v,k) in payerOptions" :key="k" :label="v" :value="Number(k)" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-input v-model="query.payerName" placeholder="付款人姓名" clearable style="width:140px" @keyup.enter="reload" />
        </el-form-item>
        <el-form-item>
          <el-select v-model="query.group" placeholder="全部组别" clearable style="width:110px">
            <el-option v-for="g in groups" :key="g" :label="g" :value="g" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="reload">搜索</el-button>
          <el-button @click="resetQuery">重置</el-button>
          <el-button type="success" :icon="Plus" @click="openAdd">新增缴费</el-button>
          <el-button :icon="Download" @click="handleExport">导出Excel</el-button>
          <el-upload :show-file-list="false" :before-upload="handleImportFile" accept=".xlsx,.xls">
            <el-button :icon="Upload">导入Excel</el-button>
          </el-upload>
        </el-form-item>
      </el-form>
    </el-card>

    <!-- 数据表格 -->
    <el-card>
      <el-table :data="list" border stripe size="small" v-loading="loading" class="pension-table">
        <el-table-column type="index" label="序号" width="65" fixed :index-method="(i) => (query.page - 1) * (query.size || 10) + i + 1" />
        <el-table-column prop="householdName" label="参保人" width="90" fixed />
        <el-table-column prop="idCard" label="身份证号" width="180" />
        <el-table-column prop="groupName" label="组别" width="90" />
        <el-table-column label="缴费性质" width="100">
          <template #default="{ row }">
            <el-tag :type="typeTag(row.paymentType).type" size="small">{{ typeTag(row.paymentType).text }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="paymentYear" label="费款年度" width="90" />
        <el-table-column prop="payAmount" label="金额(元)" width="100">
          <template #default="{ row }">
            <strong>{{ row.payAmount != null ? Number(row.payAmount).toFixed(2) : '-' }}</strong>
          </template>
        </el-table-column>
        <el-table-column label="付款人" width="160">
          <template #default="{ row }">
            <el-tag :type="payerTag(row.payerType).type" size="small" effect="plain">{{ payerTag(row.payerType).text }}</el-tag>
            <span style="margin-left:6px">{{ row.payerName }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="handlerName" label="经办人" width="100" />
        <el-table-column label="付款→渠道" width="170">
          <template #default="{ row }">
            {{ row.payMethod || '-' }} <span style="color:#aaa">→</span> {{ row.payChannel || '-' }}
          </template>
        </el-table-column>
        <el-table-column label="缴费日期" width="110">
          <template #default="{ row }">{{ row.payDate || '-' }}</template>
        </el-table-column>
        <el-table-column label="录入时间" width="160">
          <template #default="{ row }">{{ row.createTime }}</template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="150" show-overflow-tooltip />
        <el-table-column label="操作" width="160" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openPersonDetail(row)">该人全部</el-button>
            <el-button link type="warning" size="small" @click="openEdit(row)">编辑</el-button>
            <el-popconfirm title="确定删除这条缴费记录？" @confirm="doDelete(row)">
              <template #reference><el-button link type="danger" size="small">删除</el-button></template>
            </el-popconfirm>
          </template>
        </el-table-column>
      </el-table>

      <div style="display:flex;justify-content:flex-end;margin-top:12px">
        <el-pagination
          v-model:current-page="query.page"
          v-model:page-size="query.size"
          :total="total"
          :page-sizes="[20, 50, 100]"
          layout="total, sizes, prev, pager, next"
          @size-change="reload"
          @current-change="reload"
        />
      </div>
    </el-card>

    <!-- 新增/编辑：右侧抽屉（无遮罩，下方页面可交互） -->
    <el-drawer v-model="dialogVisible" :title="dialogTitle" direction="rtl" size="560px"
               :modal="false" :append-to-body="true" destroy-on-close
               class="form-drawer" @opened="onDrawerOpened">
      <el-form :model="form" :rules="rules" ref="formRef" label-width="100px">
        <!-- 参保人 -->
        <el-form-item label="参保人" prop="idCard">
          <el-select v-if="!form.recordId" v-model="form.idCard" filterable remote reserve-keyword clearable
                     placeholder="输入姓名或身份证搜索" style="width:320px"
                     :remote-method="doSearchHousehold" :loading="hhLoading"
                     @change="onPersonChange">
            <el-option v-for="h in householdOptions" :key="h.idCard"
                       :label="`${h.name}${h.gender ? ' · ' + h.gender : ''} · ${h.group || ''}${h.age != null ? ' · ' + h.age + '岁' : ''} · ${h.idCard}`"
                       :value="h.idCard" />
          </el-select>
          <span v-else>{{ form.householdName }} ({{ form.idCard }})</span>
        </el-form-item>

        <!-- 缴费性质 -->
        <el-form-item label="缴费性质" prop="paymentType">
          <el-radio-group v-model="form.paymentType" @change="syncByType">
            <el-radio v-for="o in PAYMENT_TYPES" :key="o.value" :value="o.value"
                      :disabled="ptLocked && o.value !== 3">{{ o.label }}</el-radio>
          </el-radio-group>
          <div v-if="ptLocked" style="color:#6366f1;font-size:12px;margin-top:4px">
            系统自动推导（选提档补差可解锁手动修改）
          </div>
        </el-form-item>

        <!-- 缴费年度（新增/编辑统一用 checkbox 组） -->
        <el-form-item label="缴费年度">
          <el-checkbox-group v-model="form.paymentYears" @change="syncByYears"
                             :max="form.recordId ? 1 : undefined">
            <el-checkbox v-for="y in YEARS" :key="y" :value="y"
                         :disabled="isYearDisabled(y)"
                         style="margin-right:16px">{{ y }}年</el-checkbox>
          </el-checkbox-group>
          <div v-if="!form.recordId" style="color:#888;font-size:12px;margin-top:4px">
            当前年 <b>{{ NOW_YEAR }}</b> 年，勾选即选；正常缴费=只勾当前年，断档补缴=勾早年
          </div>
          <div v-else style="color:#888;font-size:12px;margin-top:4px">
            编辑时仅限调整单个费款年度
          </div>
        </el-form-item>

        <!-- 缴费金额 + 缴费日期 并排 -->
        <div style="display:flex;gap:16px">
          <el-form-item label="缴费金额" prop="totalAmount" style="flex:1;margin-right:0">
            <el-select v-if="!form.recordId" v-model="form.perYearAmount" placeholder="选择每年缴费档位" style="width:140px">
              <el-option-group label="标准档位（每年）">
                <el-option v-for="a in AMOUNT_LEVELS" :key="a" :label="a + ' 元/年'" :value="a" />
              </el-option-group>
            </el-select>
            <el-input-number v-else v-model="form.payAmount" :precision="2" :min="0.01" style="width:140px" />
          </el-form-item>
          <el-form-item label="缴费日期" style="flex:1;margin-right:0">
            <el-date-picker v-model="form.payDate" type="date" placeholder="实际缴费日期"
                            value-format="YYYY-MM-DD" style="width:140px" />
          </el-form-item>
        </div>
        <!-- 金额汇总提示（独立一行，不撑高上面的并排布局） -->
        <div v-if="!form.recordId && (form.perYearAmount || (form.paymentYears && form.paymentYears.length > 0))"
             style="color:#6366f1;font-size:12px;margin:-8px 0 12px 100px">
          <template v-if="form.paymentYears && form.paymentYears.length > 1">
            共 {{ form.paymentYears.length }} 年 × {{ form.perYearAmount || 0 }} 元 = <b>{{ totalAmount }}</b> 元
          </template>
          <template v-else>
            当年缴费 {{ form.perYearAmount || 0 }} 元
          </template>
        </div>

        <!-- 付款人类型 -->
        <el-form-item label="付款人类型" prop="payerType">
          <el-radio-group v-model="form.payerType" @change="onPayerTypeChange">
            <el-radio v-for="o in PAYER_TYPES" :key="o.value" :value="o.value">{{ o.label }}</el-radio>
          </el-radio-group>
        </el-form-item>

        <!-- 付款方式（移到付款人姓名前） -->
        <el-form-item label="付款方式">
          <el-radio-group v-model="form.payMethod" @change="onPayMethodChange">
            <el-radio v-for="c in PAY_METHODS" :key="c" :value="c">{{ c }}</el-radio>
          </el-radio-group>
        </el-form-item>

        <!-- 缴费渠道 -->
        <el-form-item label="缴费渠道">
          <el-radio-group v-model="form.payChannel">
            <el-radio v-for="c in PAY_CHANNELS" :key="c" :value="c">{{ c }}</el-radio>
          </el-radio-group>
        </el-form-item>

        <!-- 付款人姓名 -->
        <el-form-item label="付款人姓名" prop="payerName">
          <el-input v-model="form.payerName" :disabled="form.payerType === 1"
                    :placeholder="form.payerType === 1 ? '自动填充参保人姓名' : '请输入付款人姓名'"
                    style="width:180px" />
        </el-form-item>

        <!-- 经办人 -->
        <el-form-item label="缴费经办人" prop="handlerName">
          <el-input v-model="form.handlerName" placeholder="谁在 APP/银行上操作的" style="width:180px" />
          <el-button :icon="CopyDocument" link type="primary"
                     :disabled="!form.payerName"
                     @click="form.handlerName = form.payerName; ElMessage.success('已复制付款人')"
                     style="margin-left:6px">复制付款人</el-button>
        </el-form-item>

        <!-- 备注 -->
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="选填" />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="doSubmit" :loading="submitting">保存</el-button>
      </template>
    </el-drawer>

    <!-- 某人全部缴费记录弹窗 -->
    <el-dialog v-model="personDialogVisible" :title="`${personDetail.householdName || ''} 的缴费明细`" width="720px">
      <el-table :data="personDetail.records || []" border size="small" empty-text="暂无记录">
        <el-table-column label="缴费性质" width="100">
          <template #default="{ row }">
            <el-tag :type="typeTag(row.paymentType).type" size="small">{{ typeTag(row.paymentType).text }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="paymentYear" label="年度" width="80" />
        <el-table-column prop="payAmount" label="金额" width="100">
          <template #default="{ row }">{{ Number(row.payAmount).toFixed(2) }}</template>
        </el-table-column>
        <el-table-column prop="payerName" label="付款人" width="100" />
        <el-table-column prop="handlerName" label="经办人" width="100" />
        <el-table-column label="付款→渠道" width="180">
          <template #default="{ row }">
            {{ row.payMethod || '-' }} → {{ row.payChannel || '-' }}
          </template>
        </el-table-column>
        <el-table-column label="缴费日期" width="110">
          <template #default="{ row }">{{ row.payDate || '-' }}</template>
        </el-table-column>
        <el-table-column label="录入时间" width="160">
          <template #default="{ row }">{{ row.createTime }}</template>
        </el-table-column>
      </el-table>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Plus, Download, Upload, CopyDocument } from '@element-plus/icons-vue'
import http, { download } from '../api/http'
import { searchHousehold as searchHouseholdApi } from '../api/household'

const YEARS = []
const NOW_YEAR = new Date().getFullYear()
for (let y = NOW_YEAR; y >= 2012; y--) YEARS.push(y)

// 根据所选缴费年度自动推导缴费性质
// 只有完全等于当前年 → 正常缴费(1)
// 任何早于当前年 → 断档补缴(2)
function inferPaymentType(years) {
  if (!years || years.length === 0) return null
  const earliest = Math.min(...years)
  if (earliest === NOW_YEAR && years.length === 1) return 1   // 只选当年 → 正常缴费
  return 2                                                     // 其他任何组合 → 断档补缴
}

// 缴费性质是否被系统锁死（true=自动推导，1/2不可点）
const ptLocked = ref(false)

// ===== 前端硬编码选项（不依赖后端下拉接口）=====
const PAYMENT_TYPES = [
  { value: 1, label: '正常缴费', tag: '' },
  { value: 2, label: '断档补缴', tag: 'warning' },
  { value: 3, label: '提档补差', tag: 'danger' }
]
const PAYER_TYPES = [
  { value: 1, label: '本人',   tag: '' },
  { value: 2, label: '亲属',   tag: 'warning' },
  { value: 3, label: '村集体', tag: 'success' },
  { value: 4, label: '社会资助', tag: 'info' }
]
// 付款方式：钱怎么给的
const PAY_METHODS = ['自助缴费', '现金', '微信转账', '支付宝转账']
// 缴费渠道：在哪个平台/窗口完成的
const PAY_CHANNELS = ['湘税社保', '银行服务平台']

// 城乡居民养老保险标准缴费档位（300-6000，共15档）
const AMOUNT_LEVELS = [300, 400, 500, 600, 700, 800, 900, 1000, 1500, 2000, 2500, 3000, 4000, 5000, 6000]

// ===== 组别下拉（仅这个依赖后端）=====
const groups = ref([])

// ===== 查询 =====
const query = reactive({ keyword: '', year: null, paymentType: null, payerType: null, payerName: '', group: '', page: 1, size: 20 })
const list = ref([])
const total = ref(0)
const loading = ref(false)
const summaryInfo = reactive({ totalRecords: 0, totalPersons: 0, totalAmount: '0.00' })

// ===== 弹窗 =====
const dialogVisible = ref(false)
const dialogTitle = ref('新增缴费')
const submitting = ref(false)
const formRef = ref(null)
const form = reactive({
  recordId: null,
  idCard: '',
  householdName: '',
  paymentType: null,
  paymentYears: [],
  paymentYear: null,
  perYearAmount: null,   // 每年交多少（选档位）
  payAmount: null,
  payerType: null,
  payerName: '',
  handlerName: '',
  payMethod: '',
  payChannel: '',
  payDate: '',
  remark: ''
})

// 总金额 = 每年金额 × 年数
const totalAmount = computed(() => {
  const years = form.paymentYears?.length || 1
  return ((form.perYearAmount || 0) * years).toFixed(2)
})

const rules = {
  idCard: [{ required: true, message: '请选择参保人', trigger: 'change' }],
  paymentType: [{ required: true, message: '请选择缴费性质', trigger: 'change' }],
  paymentYears: [
    {
      type: 'array',
      validator: (rule, value, callback) => {
        // 仅新增态必填，编辑态由 paymentYear 包装而来，跳过校验
        if (!form.recordId) {
          if (!value || value.length === 0) {
            callback(new Error('请选择缴费年度'))
          } else {
            callback()
          }
        } else {
          callback()
        }
      },
      trigger: 'change'
    }
  ],
  payerType: [{ required: true, message: '请选择付款人类型', trigger: 'change' }],
  payChannel: [{ required: true, message: '请选择缴费渠道', trigger: 'change' }]
}

// 参保人搜索
const householdOptions = ref([])
const hhLoading = ref(false)
let hhTimer = null

function doSearchHousehold(q) {
  if (!q) { householdOptions.value = []; return }
  clearTimeout(hhTimer)
  hhTimer = setTimeout(async () => {
    hhLoading.value = true
    try {
    const res = await searchHouseholdApi({ keyword: q, mode: 'exact', page: 1, size: 20 })
    householdOptions.value = (res.data || []).filter(x => x.idCard)
    } finally { hhLoading.value = false }
  }, 300)
}

// ===== 核心：缴费性质 ↔ 缴费年度 双向联动 =====
// 规则：
//  正常缴费(1) → 自动勾当年，其他年禁用，当年不可取消
//  断档补缴(2) → 自动取消当年，当年禁用，早年可选
//  提档补差(3) → 全部可选不锁死
// 勾年度时反推：只勾当年→推1；勾了早年→推2

// 统一同步入口：选了性质
function syncByType() {
  const t = form.paymentType
  if (t === 1) {
    // 正常缴费 → 只留当年
    form.paymentYears = [NOW_YEAR]
    ptLocked.value = true
  } else if (t === 2) {
    // 断档补缴 → 去掉当年，保留早年
    form.paymentYears = form.paymentYears.filter(y => y !== NOW_YEAR)
    ptLocked.value = true
  } else if (t === 3) {
    // 提档补差 → 解锁
    ptLocked.value = false
  }
}

// 统一同步入口：勾了年度
function syncByYears() {
  const yrs = form.paymentYears
  if (!yrs || yrs.length === 0) {
    // 没勾 → 不推
    ptLocked.value = false
    return
  }
  const earliest = Math.min(...yrs)
  if (yrs.length === 1 && earliest === NOW_YEAR) {
    // 只勾当年 → 正常缴费
    form.paymentType = 1
    ptLocked.value = true
  } else if (earliest < NOW_YEAR) {
    // 勾了早年 → 断档补缴（如果用户手动选了提档补差不动）
    if (form.paymentType !== 3) {
      form.paymentType = 2
      ptLocked.value = true
    }
  }
}

// checkbox disabled 判断：根据当前性质决定哪个年可选
function isYearDisabled(y) {
  const t = form.paymentType
  if (t === 1) return y !== NOW_YEAR        // 正常缴费：只有当年可选
  if (t === 2) return y === NOW_YEAR          // 断档补缴：当年禁用，早年可选
  return false                                  // 提档补差：全部可选
}

// ===== 参保人 change =====
function onPersonChange(idCard) {
  const h = householdOptions.value.find(x => x.idCard === idCard)
  if (h) {
    form.householdName = h.name
    // 本人出资 → 自动填
    if (form.payerType === 1) form.payerName = h.name
  }
}

function onPayerTypeChange() {
  if (form.payerType === 1) {
    form.payerName = form.householdName || ''
    form.payerName_readonly = true
    form.payMethod = '自助缴费'
    // 注意：这里不自动填经办人，交给 onPayMethodChange 判断
  } else {
    if (form.payerType === 2) form.payerName = '' // 亲属需要手填
    form.payerName_readonly = false
    // 非本人缴费时，如果是自助缴费，清掉让用户重新选
    if (form.payMethod === '自助缴费') form.payMethod = ''
    // 经办人也清掉（可能不是自己了）
    form.handlerName = ''
  }
}

/** 付款方式改了：只有「本人 + 自助缴费」经办人自动等于参保人，其他全部清空 */
function onPayMethodChange() {
  if (form.payerType === 1 && form.payMethod === '自助缴费') {
    form.handlerName = form.householdName || ''
  } else {
    // 本人但现金/微信/支付宝 → 经办人是村干部/代办，不是本人
    // 亲属/村集体代缴 → 经办人默认空
    form.handlerName = ''
  }
}

// 均摊金额显示
const perYearAmount = computed(() => {
  if (!form.totalAmount || !form.paymentYears || form.paymentYears.length === 0) return '0.00'
  const per = Number(form.totalAmount) / form.paymentYears.length
  return per.toFixed(2)
})

// 标签样式
function typeTag(t) {
  const o = PAYMENT_TYPES.find(x => x.value === t)
  return o ? { type: o.tag, text: o.label } : { type: 'info', text: '-' }
}
function payerTag(t) {
  const o = PAYER_TYPES.find(x => x.value === t)
  return o ? { type: o.tag, text: o.label } : { type: 'info', text: '-' }
}

// ===== 列表加载 =====
async function reload() {
  loading.value = true
  try {
    const r = await http.get('/api/payment/list', { params: query })
    list.value = r.list || []
    total.value = r.total || 0
  } finally { loading.value = false }
}

function resetQuery() {
  Object.assign(query, { keyword: '', year: null, paymentType: null, payerType: null, payerName: '', group: '', page: 1 })
  reload()
}

// ===== 导出 Excel（按当前筛选条件）=====
async function handleExport() {
  const params = {
    keyword: query.keyword || null,
    year: query.year || null,
    paymentType: query.paymentType || null,
    payerType: query.payerType || null,
    payerName: query.payerName || null,
    group: query.group || null
  }
  try {
    await download('/api/payment/export', params)
    ElMessage.success('导出成功')
  } catch (e) {
    ElMessage.error('导出失败: ' + (e.message || e))
  }
}

// ===== 导入 Excel =====
async function handleImportFile(file) {
  const fd = new FormData()
  fd.append('file', file.raw || file)
  try {
    const r = await http.post('/api/payment/import', fd, {
      headers: { 'Content-Type': 'multipart/form-data' }
    })
    ElMessage.success(r.message || '导入完成')
    reload()
  } catch (e) {
    // http.js 拦截器已经弹错
  }
  return false  // 阻止 el-upload 默认行为
}

// ===== 汇总 =====
async function loadSummary() {
  try {
    const r = await http.get('/api/payment/list', { params: { page: 1, size: 1 } })
    const s = await http.get('/api/payment/summary', { silent: true })
    const rows = s || []
    let totalAmt = 0
    rows.forEach(x => totalAmt += Number(x.totalAmount || 0))
    summaryInfo.totalRecords = r.total || 0
    summaryInfo.totalPersons = rows.reduce((a, x) => a + Number(x.personCount || 0), 0)
    summaryInfo.totalAmount = totalAmt.toFixed(2)
  } catch (e) {}
}

// ===== 抽屉穿透：drawer append-to-body 后 wrapper 全屏挡点击 =====
function onDrawerOpened() {
  setTimeout(() => {
    const d = document.querySelector('.form-drawer.el-drawer')
    if (!d || !document.body.contains(d) || !d.parentElement) return
    d.parentElement.style.pointerEvents = 'none'
    d.style.pointerEvents = 'auto'
  }, 50)
}

// ===== 组别下拉 =====
async function loadGroups() {
  try {
    const r = await http.get('/api/options', { silent: true })
    groups.value = r.groups || []
  } catch (e) {}
}

// ===== 弹窗 =====
function openAdd() {
  Object.assign(form, {
    recordId: null, idCard: '', householdName: '',
    paymentType: null, paymentYears: [], paymentYear: null,
    perYearAmount: null, payAmount: null,
    payerType: null, payerName: '', handlerName: '',
    payMethod: '', payChannel: '', payDate: '', remark: ''
  })
  ptLocked.value = false
  // 缴费日期默认今天
  const today = new Date().toISOString().slice(0, 10)
  Object.assign(form, { payDate: today })
  dialogTitle.value = '新增缴费记录'
  dialogVisible.value = true
}

async function openEdit(row) {
  const r = await http.get('/api/payment/' + row.recordId)
  const d = r.data

  // Jackson 默认 LocalDate 序列化成 [y,m,d] 数组，转成前端 el-date-picker 要的 YYYY-MM-DD
  let payDate = d.payDate || ''
  if (Array.isArray(payDate)) {
    const [y, m, day] = payDate
    payDate = `${y}-${String(m).padStart(2, '0')}-${String(day).padStart(2, '0')}`
  }

  Object.assign(form, {
    recordId: d.recordId,
    idCard: d.idCard,
    householdName: d.householdName,
    paymentType: d.paymentType,
    paymentYear: d.paymentYear,
    payAmount: d.payAmount,
    payerType: d.payerType,
    payerName: d.payerName,
    handlerName: d.handlerName,
    payMethod: d.payMethod || '',
    payChannel: d.payChannel || '',
    payDate,
    remark: d.remark || '',
    // 编辑态：把单个 paymentYear 包装成 checkbox 组用的 paymentYears 数组
    paymentYears: d.paymentYear != null ? [d.paymentYear] : [],
    perYearAmount: null
  })
  // 编辑态：缴费性质允许自由选择，不受自动推导锁限制
  ptLocked.value = false
  dialogTitle.value = '编辑缴费记录'
  dialogVisible.value = true
}

async function doSubmit() {
  await formRef.value.validate().catch(() => { throw new Error('校验失败') })
  submitting.value = true
  try {
    if (form.recordId) {
      // 编辑态优先取 checkbox 组的 paymentYears[0]，兼容老数据的 paymentYear
      const submitYear = form.paymentYears && form.paymentYears.length > 0 ? form.paymentYears[0] : form.paymentYear
      await http.put(`/api/payment/${form.recordId}`, {
        paymentType: form.paymentType, paymentYear: submitYear,
        payAmount: form.payAmount, payerType: form.payerType, payerName: form.payerName,
        handlerName: form.handlerName, payMethod: form.payMethod, payChannel: form.payChannel, payDate: form.payDate, remark: form.remark
      })
      ElMessage.success('更新成功')
    } else {
      if (!form.perYearAmount || Number(form.perYearAmount) <= 0) {
        ElMessage.warning('请选择缴费档位'); return
      }
      const years = form.paymentYears?.length || 1
      const total = Number((form.perYearAmount * years).toFixed(2))
      await http.post('/api/payment', {
        idCard: form.idCard, paymentType: form.paymentType,
        paymentYears: form.paymentYears, totalAmount: total,
        payerType: form.payerType, payerName: form.payerName,
        handlerName: form.handlerName, payMethod: form.payMethod, payChannel: form.payChannel,
        payDate: form.payDate, remark: form.remark
      })
      ElMessage.success('新增成功（' + years + '年 × ' + form.perYearAmount + '元 = ' + total + '元）')
    }
    dialogVisible.value = false
    reload()
    loadSummary()
  } catch (e) {
    // ElMessage 已在 http.js 拦截器里弹出
  } finally { submitting.value = false }
}

async function doDelete(row) {
  await http.delete('/api/payment/' + row.recordId)
  ElMessage.success('删除成功')
  reload()
  loadSummary()
}

// ===== 某人全部 =====
const personDialogVisible = ref(false)
const personDetail = reactive({ householdName: '', records: [] })

async function openPersonDetail(row) {
  personDetail.householdName = row.householdName
  const r = await http.get('/api/payment/person/' + row.idCard)
  personDetail.records = r.data || []
  personDialogVisible.value = true
}

onMounted(() => {
  loadGroups()
  reload()
  loadSummary()
})
</script>

<style scoped>
.mb { margin-bottom: 12px; }

/* 养老缴费记录表格：标题+内容全居中 */
.pension-table :deep(th.el-table__cell),
.pension-table :deep(td.el-table__cell) {
  text-align: center;
}
.pension-table :deep(.cell) {
  justify-content: center;
}

</style>