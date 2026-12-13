<template>
  <div class="proof-wrap">
    <!-- 顶部工具条 -->
    <div class="top-bar">
      <h3 class="col-title" style="margin:0"><el-icon style="margin-right: 6px; vertical-align: -3px;"><DocumentCopy /></el-icon>证明开具</h3>
      <div style="flex:1" />
      <el-button size="large" @click="tplVisible = true"><el-icon style="margin-right: 4px;"><Document /></el-icon>模板管理</el-button>
      <el-button type="primary" size="large" @click="openEditor()"><el-icon style="margin-right: 4px;"><Plus /></el-icon>新增证明</el-button>
    </div>

    <!-- ========== 同名选择对话框 ========== -->
    <el-drawer v-model="pickVisible" direction="rtl" size="640px" :modal="false" :append-to-body="true"
               class="pick-drawer" @opened="onDrawerOpened">
      <template #title><el-icon style="margin-right: 4px;"><Search /></el-icon>查询到 {{ pickList.length }} 条匹配人员，请选择</template>
      <el-table ref="pickTableRef" :data="pickList" highlight-current-row
                @current-change="onPick" @row-click="onRowClick">
        <el-table-column type="index" width="50" label="#" />
        <el-table-column width="50">
          <template #default="{row}">
            <el-radio :model-value="pickedRow?.id" :label="row.id" @change="onPick(row)">
              <span style="display:none">{{ row.id }}</span>
            </el-radio>
          </template>
        </el-table-column>
        <el-table-column prop="name" label="姓名" width="90" />
        <el-table-column prop="gender" label="性别" width="55" />
        <el-table-column label="身份证号" width="180">
          <template #default="{row}">{{ maskIdCard(row.idCard) }}</template>
        </el-table-column>
        <el-table-column prop="group" label="组别" width="90" />
        <el-table-column prop="householdNo" label="户号" />
      </el-table>

      <!-- 已选人员确认卡片 -->
      <div v-if="pickedRow" class="pick-confirm">
        <span class="pick-confirm-label"><el-icon style="margin-right: 4px; color: #16a34a;"><Check /></el-icon>已选择：</span>
        <span class="pick-confirm-name">{{ pickedRow.name }}</span>
        <el-tag size="small" style="margin-left:6px">{{ pickedRow.gender || '-' }}</el-tag>
        <el-tag size="small" type="info">{{ pickedRow.group || '-' }}</el-tag>
        <el-tag size="small" type="warning">{{ maskIdCard(pickedRow.idCard) }}</el-tag>
      </div>
      <div v-else class="pick-confirm pick-pending">⚠️ 请在上方列表中点击选择一位被证明人</div>

      <template #footer>
        <el-button @click="pickVisible = false">取消</el-button>
        <el-button type="primary" :disabled="!pickedRow" @click="confirmPick">
          确定选择「{{ pickedRow?.name || '' }}」
        </el-button>
      </template>
    </el-drawer>

    <!-- 筛选 -->
    <div class="filter-bar">
      <el-input v-model="historyKw" placeholder="编号 / 类型 / 开具人" clearable style="width:240px" @keyup.enter="loadHistory" />
      <el-select v-model="historyType" placeholder="全部类型" clearable style="width:160px">
        <el-option v-for="(l,k) in types" :key="k" :label="l" :value="k" />
      </el-select>
      <el-date-picker v-model="historyRange" type="daterange" value-format="YYYY-MM-DD" />
      <el-button type="primary" @click="loadHistory">查询</el-button>
    </div>

    <!-- 历史列表 -->
    <el-table :data="historyList" border stripe size="default">
      <el-table-column prop="proofNo" label="编号" width="170" />
      <el-table-column label="类型" width="130">
        <template #default="{row}">{{ types[row.proofType] || row.proofType }}</template>
      </el-table-column>
      <el-table-column prop="personName" label="姓名" width="100" />
      <el-table-column prop="personGroup" label="组别" width="120" />
      <el-table-column label="正文内容" min-width="280" show-overflow-tooltip>
        <template #default="{row}">{{ (row.content || '').replace(/\s+/g, ' ') }}</template>
      </el-table-column>
      <el-table-column prop="unit" label="开具单位" min-width="140" />
      <el-table-column prop="issueDate" label="日期" width="130" />
      <el-table-column label="操作" width="260" fixed="right">
        <template #default="{row}">
          <el-button size="small" type="primary" @click="openEditor(row)">✏️ 编辑</el-button>
          <el-button size="small" type="success" @click="rePrint(row)">🖨️ 打印</el-button>
          <el-button size="small" @click="reExportWord(row)">📄 DOCX</el-button>
          <el-button size="small" type="danger" @click="confirmDelete(row)">🗑️ 删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <!-- ========== 编辑模态框 ========== -->
    <el-drawer v-model="dialogVisible" direction="rtl" size="72%" :modal="false" :append-to-body="true"
               :title="editing ? '✏️ 编辑证明' : '➕ 新增证明'"
               destroy-on-close class="editor-drawer"
               @opened="onDrawerOpened" @close="closeDialog">

      <!-- ① 表单区：人员 + 类型 + 单位 + 日期 -->
      <div class="form-area">
        <div class="form-row">
          <el-input v-model="formLookupKw" placeholder="输入身份证号或姓名查询" clearable
                    :disabled="editing" @keyup.enter="doLookup" style="flex:1;max-width:320px" />
          <el-button type="primary" :disabled="editing" @click="doLookup">🔍 查人</el-button>
        </div>
        <div class="form-row">
          <el-input v-model="formName" placeholder="被证明人姓名" style="flex:1;max-width:200px" />
          <el-select v-model="formType" placeholder="选择证明类型" style="width:160px" :disabled="editing"
                     filterable allow-create default-first-option @change="onTypeChange">
            <el-option v-for="(l,k) in types" :key="k" :label="l" :value="k" />
          </el-select>
          <el-select v-model="formTplId" placeholder="选择模板" clearable style="width:200px"
                     :disabled="editing" @change="onTplChange">
            <el-option v-for="t in formTplList" :key="t.id" :label="t.name" :value="t.id" />
          </el-select>
          <el-select v-model="formUnit" placeholder="选择或输入单位" filterable allow-create
                     default-first-option style="width:180px">
            <el-option v-for="u in unitList" :key="u" :label="u" :value="u" />
          </el-select>
          <el-date-picker v-model="formIssueDate" type="date" placeholder="选择日期" style="width:180px"
                          value-format="YYYY年MM月DD日" format="YYYY年MM月DD日" />
        </div>
        <div class="form-row" v-if="!editing" style="color:#94a3b8;font-size:12px">
          💡 模板中可用占位符：<code>{姓名}</code> <code>{身份证}</code> <code>{性别}</code> <code>{组别}</code>
        </div>
      </div>

      <!-- ②+③ 正文 + A4 预览 + 样式编辑（三栏布局） -->
      <div class="editor-main">
        <!-- 左栏：正文编辑区 -->
        <div class="body-area">
          <div class="area-title">📝 证明正文（支持换行）</div>
          <el-input v-model="formContent" type="textarea" :rows="12" resize="vertical"
                    placeholder="在此输入证明正文内容，每行换行会自动保留..." />
        </div>

        <!-- 中栏：A4 预览 -->
        <div class="preview-area">
          <div class="area-title">📄 A4 预览（所见即所得）</div>
          <div class="a4-page">
            <div class="a4-content" v-html="previewHtml" />
          </div>
        </div>

        <!-- 右栏：样式编辑面板 -->
        <div class="style-panel">
          <div class="panel-head">
            <span>🎨 样式编辑</span>
            <el-button link size="small" @click="resetStyle">🔄 恢复默认</el-button>
          </div>

          <el-collapse v-model="styleActive" accordion>
            <!-- 标题 -->
            <el-collapse-item title="📌 标题" name="title">
              <div class="style-row"><span class="sl">字号</span>
                <el-input-number v-model="formStyle.title.fontSize" :min="14" :max="40" :step="1" size="small" controls-position="right" style="width:90px" /></div>
              <div class="style-row"><span class="sl">字体</span>
                <el-select v-model="formStyle.title.fontFamily" size="small" style="width:100px">
                  <el-option label="黑体" value="SimHei" /><el-option label="小标宋体" value="XiaoBiaoSong" />
                  <el-option label="仿宋" value="FangSong" /><el-option label="宋体" value="SimSun" /><el-option label="楷体" value="KaiTi" />
                  <el-option label="微软雅黑" value="Microsoft YaHei" /></el-select></div>
              <div class="style-row"><span class="sl">对齐</span>
                <el-radio-group v-model="formStyle.title.align" size="small">
                  <el-radio-button value="left">左</el-radio-button>
                  <el-radio-button value="center">中</el-radio-button>
                  <el-radio-button value="right">右</el-radio-button></el-radio-group></div>
              <div class="style-row"><el-checkbox v-model="formStyle.title.bold">加粗</el-checkbox></div>
              <div class="style-row"><span class="sl">字间距</span>
                <el-input-number v-model="formStyle.title.letterSpacing" :min="0" :max="20" :step="1" size="small" controls-position="right" style="width:90px" /></div>
              <div class="style-row"><span class="sl">段后距</span>
                <el-input-number v-model="formStyle.title.marginBottom" :min="0" :max="80" :step="2" size="small" controls-position="right" style="width:90px" /></div>
            </el-collapse-item>

            <!-- 正文 -->
            <el-collapse-item title="📄 正文" name="body">
              <div class="style-row"><span class="sl">字号</span>
                <el-input-number v-model="formStyle.body.fontSize" :min="10" :max="24" :step="1" size="small" controls-position="right" style="width:90px" /></div>
              <div class="style-row"><span class="sl">字体</span>
                <el-select v-model="formStyle.body.fontFamily" size="small" style="width:100px">
                  <el-option label="仿宋" value="FangSong" />
                  <el-option label="宋体" value="SimSun" /><el-option label="黑体" value="SimHei" />
                  <el-option label="楷体" value="KaiTi" /><el-option label="微软雅黑" value="Microsoft YaHei" /></el-select></div>
              <div class="style-row"><span class="sl">行高</span>
                <el-input-number v-model="formStyle.body.lineHeight" :min="1" :max="4" :step="0.1" size="small" controls-position="right" style="width:90px" :precision="1" /></div>
              <div class="style-row"><span class="sl">首行缩进</span>
                <el-input-number v-model="formStyle.body.indent" :min="0" :max="4" :step="0.5" size="small" controls-position="right" style="width:90px" :precision="1" /></div>
              <div class="style-row"><span class="sl">段间距</span>
                <el-input-number v-model="formStyle.body.margin" :min="0" :max="30" :step="1" size="small" controls-position="right" style="width:90px" /></div>
            </el-collapse-item>

            <!-- 落款 -->
            <el-collapse-item title="🏢 落款（单位+日期）" name="sign">
              <div class="style-row sub-title">单位</div>
              <div class="style-row"><span class="sl">字号</span>
                <el-input-number v-model="formStyle.unit.fontSize" :min="10" :max="24" :step="1" size="small" controls-position="right" style="width:90px" /></div>
              <div class="style-row"><span class="sl">字体</span>
                <el-select v-model="formStyle.unit.fontFamily" size="small" style="width:100px">
                  <el-option label="宋体" value="SimSun" /><el-option label="黑体" value="SimHei" />
                  <el-option label="仿宋" value="FangSong" />
                  <el-option label="楷体" value="KaiTi" /><el-option label="微软雅黑" value="Microsoft YaHei" /></el-select></div>
              <div class="style-row"><el-checkbox v-model="formStyle.unit.bold">加粗</el-checkbox></div>
              <div class="style-row"><span class="sl">段间距</span>
                <el-input-number v-model="formStyle.unit.margin" :min="0" :max="20" :step="1" size="small" controls-position="right" style="width:90px" /></div>
              <div class="style-row sub-title" style="margin-top:12px">日期</div>
              <div class="style-row"><span class="sl">字号</span>
                <el-input-number v-model="formStyle.date.fontSize" :min="10" :max="24" :step="1" size="small" controls-position="right" style="width:90px" /></div>
              <div class="style-row"><span class="sl">字体</span>
                <el-select v-model="formStyle.date.fontFamily" size="small" style="width:100px">
                  <el-option label="宋体" value="SimSun" /><el-option label="黑体" value="SimHei" />
                  <el-option label="仿宋_GB2312" value="FangSong_GB2312" /><el-option label="仿宋" value="FangSong" />
                  <el-option label="楷体" value="KaiTi" /><el-option label="微软雅黑" value="Microsoft YaHei" /></el-select></div>
              <div class="style-row"><span class="sl">距单位</span>
                <el-input-number v-model="formStyle.date.marginTop" :min="0" :max="30" :step="1" size="small" controls-position="right" style="width:90px" /></div>
            </el-collapse-item>
          </el-collapse>
        </div>
      </div>

      <!-- 底部按钮 -->
      <template #footer>
        <div style="display:flex;gap:10px">
          <span v-if="editing" style="color:#94a3b8;font-size:12px;line-height:32px">📎 {{ currentProofNo }}</span>
          <div style="flex:1" />
          <el-button @click="previewPrint">🖨️ 预览打印</el-button>
          <el-button @click="exportWord">📄 导出Word</el-button>
          <el-button type="primary" @click="saveProof">💾 保存</el-button>
          <el-button @click="dialogVisible = false">取消</el-button>
        </div>
      </template>
    </el-drawer>

    <!-- ========== 模板管理对话框 ========== -->
    <el-drawer v-model="tplVisible" direction="rtl" size="700px" :modal="false" :append-to-body="true"
               destroy-on-close class="tpl-drawer" @opened="onDrawerOpened">
      <template #title><el-icon style="margin-right: 4px;"><Document /></el-icon>模板管理</template>
      <div style="margin-bottom:10px">
        <el-button type="primary" size="small" @click="openTplEditor()">➕ 新增模板</el-button>
      </div>
      <el-table :data="tplList" border stripe>
        <el-table-column prop="name" label="模板名称" width="160" />
        <el-table-column label="类型" width="100">
          <template #default="{row}">{{ types[row.proofType] || row.proofType }}</template>
        </el-table-column>
        <el-table-column prop="unit" label="默认单位" width="140" />
        <el-table-column prop="body" label="模板内容" show-overflow-tooltip />
        <el-table-column label="操作" width="160" fixed="right">
          <template #default="{row}">
            <el-button size="small" @click="openTplEditor(row)">编辑</el-button>
            <el-button size="small" type="danger" @click="confirmDelTpl(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-drawer>

    <!-- ========== 模板编辑子对话框 ========== -->
    <el-drawer v-model="tplEditVisible" direction="rtl" size="560px" :modal="false" :append-to-body="true"
               :title="editingTpl ? '编辑模板' : '新增模板'"
               class="tpledit-drawer" @opened="onDrawerOpened">
      <el-form label-width="90px">
        <el-form-item label="模板名称">
          <el-input v-model="tplForm.name" placeholder="如：低保证明" />
        </el-form-item>
        <el-form-item label="证明类型">
          <el-select v-model="tplForm.proofType" placeholder="选择或输入类型key" filterable allow-create default-first-option style="width:100%">
            <el-option v-for="(l,k) in types" :key="k" :label="l" :value="k" />
          </el-select>
          <div style="color:#94a3b8;font-size:12px;margin-top:4px">下拉选已有类型，或直接输入新key（如：wugong）</div>
        </el-form-item>
        <el-form-item label="类型中文名">
          <el-input v-model="tplForm.typeLabel" placeholder="如：误工证明，新增类型必填" />
        </el-form-item>
        <el-form-item label="默认单位">
          <el-input v-model="tplForm.unit" placeholder="如：XX村民委员会，选模板时自动填入" />
        </el-form-item>
        <el-form-item label="模板内容">
          <el-input v-model="tplForm.body" type="textarea" :rows="8"
                    placeholder="兹有我村{组别}村民，姓名：{姓名}，身份证：{身份证}，性别：{性别}。
情况属实，特此证明。" />
        </el-form-item>
        <el-form-item label="占位符">
          <span style="color:#94a3b8;font-size:12px">可用 {姓名} {身份证} {性别} {组别}，保存时可点击下方按钮快速插入</span>
          <div style="margin-top:6px">
            <el-tag size="small" style="cursor:pointer;margin-right:6px" @click="insertVar('姓名')">{姓名}</el-tag>
            <el-tag size="small" style="cursor:pointer;margin-right:6px" @click="insertVar('身份证')">{身份证}</el-tag>
            <el-tag size="small" style="cursor:pointer;margin-right:6px" @click="insertVar('性别')">{性别}</el-tag>
            <el-tag size="small" style="cursor:pointer" @click="insertVar('组别')">{组别}</el-tag>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="tplEditVisible = false">取消</el-button>
        <el-button type="primary" @click="saveTpl">保存</el-button>
      </template>
    </el-drawer>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { DocumentCopy, Document, Plus, Search, Check } from '@element-plus/icons-vue'
import http from '../api/http'
import { getToken } from '../utils/token'
import { Document as DocxDocument, Packer, Paragraph, TextRun, AlignmentType } from 'docx'
import { saveAs } from 'file-saver'

// 类型列表
const types = ref({})

// 历史
const historyKw = ref('')
const historyType = ref('')
const historyRange = ref([])
const historyList = ref([])

// 对话框状态
const dialogVisible = ref(false)
const editing = ref(false)
const editingId = ref(null)
const currentProofNo = ref('')

// 表单字段
const formLookupKw = ref('')   // 查人输入（身份证或姓名）
const formName = ref('')
const formIdCard = ref('')     // 选中的身份证（内部用，不直接显示）
const formType = ref('')
const formUnit = ref('')
const formContent = ref('')
const formIssueDate = ref('')
const formGender = ref('')     // 查人时记住性别
const formGroup = ref('')      // 查人时记住组别

// 模板相关
const formTplId = ref('')
const formTplList = ref([])    // 当前类型的模板列表
const tplVisible = ref(false)
const tplList = ref([])
const tplEditVisible = ref(false)
const editingTpl = ref(null)
const tplForm = ref({ name: '', proofType: '', body: '', unit: '' })

// 开具单位下拉列表（模板里定义过的）
const unitList = ref([])

// 同名选择对话框
const pickVisible = ref(false)
const pickList = ref([])
const pickedRow = ref(null)
const pickTableRef = ref(null)

/** 身份证脱敏：前6后4，中间打星，18位/15位都支持 */
function maskIdCard(id) {
  if (!id) return '-'
  if (id.length <= 8) return id
  return id.slice(0, 6) + '********' + id.slice(-4)
}

/** 点击行即时选中，替代 current-change 更直观 */
function onRowClick(row) {
  pickedRow.value = row
  // 让 table 视觉也跟着高亮
  pickTableRef.value?.setCurrentRow(row)
}

// ========== 样式配置 ==========
// 公文规范默认样式（GB/T 9704）
// 标题：小标宋二号(22pt)/不加粗/居中/段后0行
// 正文：仿宋三号(16pt)/固定值28磅≈1.75倍/首行缩进2字符
// 落款：仿宋三号/正文空两行/成文日期右空4字/单位在日期上方居中对齐
const defaultStyle = () => ({
  title:    { fontSize: 22, fontFamily: 'XiaoBiaoSong', bold: false, align: 'center', letterSpacing: 0, marginBottom: 24 },
  body:     { fontSize: 16, fontFamily: 'FangSong', lineHeight: 1.5, indent: 2, margin: 0 },
  unit:     { fontSize: 16, fontFamily: 'FangSong', bold: false, lineHeight: 1.5, marginTop: 24 },
  date:     { fontSize: 16, fontFamily: 'FangSong', lineHeight: 1.5, marginTop: 4 }
})
const formStyle = ref(defaultStyle())
const styleActive = ref(['title'])  // 默认展开标题面板
function resetStyle() { formStyle.value = defaultStyle() }
function serializeStyle() { return JSON.stringify(formStyle.value) }
// 安全合并样式：用 defaultStyle() 补齐缺失的 key/value，老记录也不会炸
function mergeStyle(json) {
  const def = defaultStyle()
  if (!json) return def
  const parsed = typeof json === 'string' ? JSON.parse(json) : json
  const result = {}
  for (const k of Object.keys(def)) {
    result[k] = { ...def[k], ...(parsed?.[k] || {}) }
  }
  return result
}
function parseStyleJson(json) {
  try {
    if (!json) { formStyle.value = defaultStyle(); return }
    formStyle.value = mergeStyle(json)
  } catch { formStyle.value = defaultStyle() }
}

// 默认今天的日期字符串
const todayStr = () => {
  const d = new Date()
  const p = n => String(n).padStart(2, '0')
  return `${d.getFullYear()}年${p(d.getMonth()+1)}月${p(d.getDate())}日`
}

// 转义 HTML 特殊字符，防止 content 里的 < > & 被 v-html 当作标签渲染
function escapeHtml(s) {
  return String(s || '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]))
}

// 正文每行 → 独立 <p>，保证每行都缩进两格
function buildBodyHtml(content) {
  if (!content) return ''
  return content.split(/\r?\n/).map(line => {
    if (!line.trim()) return '<p class="b-empty">&nbsp;</p>'
    return '<p class="b-line">' + escapeHtml(line) + '</p>'
  }).join('')
}

// ========== 预览 HTML：全内联样式，实时同步 formStyle ==========
const previewHtml = ref('')
let previewTimer = null
// 字体名 → 中英文 fallback 链（Windows/macOS 都能找到）
const FONT_CHAIN = {
  SimSun: ['SimSun', '宋体'],
  SimHei: ['SimHei', '黑体'],
  KaiTi: ['KaiTi', '楷体'],
  FangSong: ['FangSong', '仿宋'],
  FangSong: ['FangSong', '仿宋'],
  XiaoBiaoSong: ['FangSong', '仿宋'],
  'Microsoft YaHei': ['Microsoft YaHei', '微软雅黑']
}
function buildCss(style) {
  return Object.entries(style).map(([k, v]) => {
    const cssMap = { fontSize: 'font-size', fontFamily: 'font-family', bold: 'font-weight',
      align: 'text-align', letterSpacing: 'letter-spacing', marginBottom: 'margin-bottom',
      lineHeight: 'line-height', indent: 'text-indent', margin: 'margin', marginTop: 'margin-top' }
    const cssKey = cssMap[k] || k
    if (k === 'bold') return `font-weight:${v ? '700' : '400'}`
    if (k === 'indent') return `text-indent:${v}em`
    if (k === 'fontFamily') {
      const chain = FONT_CHAIN[v] || [v]
      return `font-family:${chain.map(f => /[\s_-]/.test(f) ? `'${f}'` : f).join(',')}`
    }
    const unit = (k === 'lineHeight' || k === 'align') ? '' : (typeof v === 'number' ? 'px' : '')
    return `${cssKey}:${v}${unit}`
  }).join(';')
}
watch(
  () => [formType.value, formContent.value, formUnit.value, formIssueDate.value, JSON.stringify(formStyle.value)],
  () => {
    if (previewTimer) clearTimeout(previewTimer)
    previewTimer = setTimeout(() => {
      const s = formStyle.value
      const title = types.value[formType.value] || '证明'
      const titleCss = buildCss(s.title)
      const bodyFontFamily = `font-family:'${s.body.fontFamily}','宋体',serif`
      const bodyLineCss = `${bodyFontFamily};font-size:${s.body.fontSize}px;line-height:${s.body.lineHeight};text-indent:${s.body.indent}em;margin:${s.body.margin}px 0`
      const bodyEmptyCss = `${bodyFontFamily};margin:${s.body.margin}px 0`
      const unitCss = `font-family:'${s.unit.fontFamily}','宋体',serif;font-size:${s.unit.fontSize}px;font-weight:${s.unit.bold ? 700 : 400};margin:0;text-indent:0`
      const dateCss = `font-family:'${s.date.fontFamily}','宋体',serif;font-size:${s.date.fontSize}px;margin:${s.date.marginTop}px 0 0 0;text-indent:0;text-align:center`

      let bodyHtml = ''
      ;(formContent.value || '').split(/\r?\n/).forEach(line => {
        if (!line.trim()) bodyHtml += `<p class="body-empty" style='${bodyEmptyCss}'>&nbsp;</p>`
        else bodyHtml += `<p class="body-line" style='${bodyLineCss}'>${escapeHtml(line)}</p>`
      })

      previewHtml.value =
        `<h2 style='${titleCss}'>${escapeHtml(title)}</h2>` +
        bodyHtml +
        `<div style="text-align:right;margin-top:${s.unit.marginTop || 48}px;padding-right:${(s.body.fontSize || 16) * 4}px"><div style="display:inline-block;text-align:center">` +
        `<p class="sign-unit" style='${unitCss}'>${escapeHtml(formUnit.value || '')}</p>` +
        `<p class="sign-date" style='${dateCss}'>${escapeHtml(formIssueDate.value || todayStr())}</p>` +
        `</div></div>`
    }, 200)
  },
  {
    immediate: true
  }
)

// ===== 抽屉穿透：append-to-body 后 wrapper 全屏挡点击 =====
function onDrawerOpened() {
  setTimeout(() => {
    document.querySelectorAll('.pick-drawer.el-drawer, .editor-drawer.el-drawer, .tpl-drawer.el-drawer, .tpledit-drawer.el-drawer').forEach((d) => {
      if (!document.body.contains(d) || !d.parentElement) return
      d.parentElement.style.pointerEvents = 'none'
      d.style.pointerEvents = 'auto'
    })
  }, 50)
}

onMounted(async () => {
  types.value = await http.get('/api/proof/types')
  tplList.value = await http.get('/api/proof/templates')
  unitList.value = await http.get('/api/proof/units')
  loadHistory()
})

async function loadHistory() {
  const params = {}
  if (historyKw.value) params.kw = historyKw.value
  if (historyType.value) params.type = historyType.value
  if (historyRange.value?.length === 2) {
    params.startDate = historyRange.value[0]
    params.endDate = historyRange.value[1]
  }
  historyList.value = await http.get('/api/proof/history', { params })
}

// ========== 查人（支持身份证或姓名，同名弹选择框） ==========
async function doLookup() {
  if (!formLookupKw.value?.trim()) { ElMessage.warning('请先输入身份证号或姓名'); return }
  try {
    const list = await http.get('/api/proof/lookup', { params: { kw: formLookupKw.value.trim() } })
    if (!list || list.length === 0) {
      ElMessage.warning('未找到匹配人员，请手动填写姓名')
      return
    }
    if (list.length === 1) {
      applyPerson(list[0])
      return
    }
    // 多条匹配 → 弹选择框（默认选中第一条，用户可切换）
    pickList.value = list
    pickedRow.value = list[0]
    pickVisible.value = true
    // 下一帧让 table 视觉高亮第一条
    setTimeout(() => pickTableRef.value?.setCurrentRow(list[0]), 50)
  } catch (e) {
    ElMessage.error('查询失败')
  }
}

// 把选中的人填进表单，若已选模板则自动渲染
function applyPerson(p) {
  formName.value = p.name || ''
  formIdCard.value = p.idCard || ''
  formGender.value = p.gender || ''
  formGroup.value = p.group || ''
  
  if (formTplId.value) {
    // 已选模板 → 调后端渲染占位符
    renderFromTemplate()
  } else {
    // 没选模板 → 用默认开头
    formContent.value = `兹有我村${formGroup.value || 'XX'}村民，姓名：${formName.value}，身份证号码：${formIdCard.value}，性别：${formGender.value || 'X'}。
`
  }
  ElMessage.success(`已选择：${formName.value}（${formIdCard.value}）`)
}

function onPick(row) { pickedRow.value = row }
function confirmPick() {
  if (pickedRow.value) {
    applyPerson(pickedRow.value)
    pickVisible.value = false
  }
}

// ========== 打开对话框 ==========
async function openEditor(row) {
  if (row) {
    editing.value = true
    editingId.value = row.id
    currentProofNo.value = row.proofNo
    formType.value = row.proofType || ''
    formName.value = row.personName || ''
    formLookupKw.value = row.personName || row.idCard || ''
    formIdCard.value = row.idCard || ''
    formGroup.value = row.personGroup || ''
    formUnit.value = row.unit || ''
    formContent.value = row.content || ''
    formIssueDate.value = row.issueDate || ''
  } else {
    editing.value = false
    editingId.value = null
    currentProofNo.value = ''
    formLookupKw.value = ''
    formIdCard.value = ''
    formName.value = ''
    formUnit.value = ''
    formContent.value = ''
    formIssueDate.value = todayStr()
    formType.value = Object.keys(types.value)[0] || ''
    formGender.value = ''
    formGroup.value = ''
    formTplId.value = ''
    formStyle.value = defaultStyle()
    formTplList.value = await http.get('/api/proof/templates', { params: { proofType: formType.value } })
  }
  if (row?.styleJson) parseStyleJson(row.styleJson)
  dialogVisible.value = true
}

function closeDialog() {
  formIdCard.value = ''
  formName.value = ''
  formType.value = ''
  formUnit.value = ''
  formContent.value = ''
  formIssueDate.value = ''
  formTplId.value = ''
  formTplList.value = []
  formGender.value = ''
  formGroup.value = ''
  editingId.value = null
  editing.value = false
  formStyle.value = defaultStyle()
}

// ========== 类型/模板联动 ==========
async function onTypeChange() {
  formTplId.value = ''
  if (!formType.value) { formTplList.value = []; return }
  formTplList.value = await http.get('/api/proof/templates', { params: { proofType: formType.value } })
}

// 选模板 → 渲染填充正文
async function onTplChange() {
  if (!formTplId.value) return
  // 从当前模板列表里找到选中的模板，取其默认单位
  const selectedTpl = formTplList.value.find(t => t.id === formTplId.value)
  if (selectedTpl?.unit) {
    formUnit.value = selectedTpl.unit
  }
  // 如果还没查人，提示先查
  if (!formName.value) {
    ElMessage.info('已选模板，请先查人填写被证明人信息，模板会自动渲染')
    await renderFromTemplate()
    return
  }
  await renderFromTemplate()
}

async function renderFromTemplate() {
  if (!formTplId.value) return
  try {
    const r = await http.post('/api/proof/render', {
      templateId: String(formTplId.value),
      name: formName.value,
      idCard: formIdCard.value,
      gender: formGender.value,
      group: formGroup.value
    })
    formContent.value = r.content
  } catch (e) {
    ElMessage.error('模板渲染失败')
  }
}

// ========== 模板管理 CRUD ==========
async function openTplEditor(row) {
  if (row) {
    editingTpl.value = row
    tplForm.value = { name: row.name, proofType: row.proofType, typeLabel: row.typeLabel || '', body: row.body, unit: row.unit || '', sortOrder: row.sortOrder }
  } else {
    editingTpl.value = null
    tplForm.value = { name: '', proofType: Object.keys(types.value)[0] || '', typeLabel: '', body: '', unit: '', sortOrder: 0 }
  }
  tplEditVisible.value = true
}

async function saveTpl() {
  if (!tplForm.value.name) { ElMessage.warning('请填写模板名称'); return }
  try {
    if (editingTpl.value) {
      await http.put(`/api/proof/template/${editingTpl.value.id}`, tplForm.value)
      ElMessage.success('已更新')
    } else {
      await http.post('/api/proof/template/save', tplForm.value)
      ElMessage.success('已保存')
    }
    tplEditVisible.value = false
    tplList.value = await http.get('/api/proof/templates')
    types.value = await http.get('/api/proof/types')
    unitList.value = await http.get('/api/proof/units')
    if (formType.value) {
      formTplList.value = await http.get('/api/proof/templates', { params: { proofType: formType.value } })
    }
  } catch (e) {
    ElMessage.error(e.message || '保存失败')
  }
}

async function confirmDelTpl(row) {
  await ElMessageBox.confirm(`确定删除模板「${row.name}」吗？`, '删除模板', { type: 'warning' })
  try {
    await http.delete(`/api/proof/template/${row.id}`)
    ElMessage.success('已删除')
    tplList.value = await http.get('/api/proof/templates')
    types.value = await http.get('/api/proof/types')
    unitList.value = await http.get('/api/proof/units')
    if (formType.value) {
      formTplList.value = await http.get('/api/proof/templates', { params: { proofType: formType.value } })
    }
  } catch (e) {
    ElMessage.error('删除失败')
  }
}

function insertVar(varName) {
  tplForm.value.body = (tplForm.value.body || '') + `{${varName}}`
}

// ========== 保存 ==========
async function saveProof() {
  if (!formType.value) { ElMessage.warning('请选择证明类型'); return }
  if (!formContent.value.trim()) { ElMessage.warning('请输入证明正文'); return }
  try {
    const payload = {
      proofType: formType.value,
      personName: formName.value,
      idCard: formIdCard.value,
      personGroup: formGroup.value,
      unit: formUnit.value,
      content: formContent.value,
      issueDate: formIssueDate.value || todayStr(),
      operator: '当前用户',
      styleJson: serializeStyle()
    }
    if (editing.value) {
      await http.put(`/api/proof/${editingId.value}`, payload)
      ElMessage.success('已更新')
    } else {
      await http.post('/api/proof/save', payload)
      ElMessage.success('已保存')
    }
    dialogVisible.value = false
    loadHistory()
  } catch (e) {
    ElMessage.error(e.message || '保存失败')
  }
}

// ========== 打印（前端隐藏 iframe 原生打印） ==========
// PRINT_CSS 只做基础 reset + @page 边距，所有字体/字号/缩进全靠内联 style
// 这样无论打印环境多严格，内联样式优先级最高，一定生效
const PRINT_CSS = `
  @page { size: A4; margin: 37mm 26mm 35mm 28mm; }
  * { box-sizing: border-box; }
  html, body { margin: 0 !important; padding: 0 !important; }
  /* p 标签只重置 margin，让段落靠内联 style 控制 */
  p { padding: 0 !important; }
  /* 兜底：正文段落首行缩进 2em */
  .proof-body p { text-indent: 2em !important; }
  .proof-body p.empty { text-indent: 0 !important; }
  /* 落款不缩进 */
  .proof-sign p { text-indent: 0 !important; }
`

function buildPrintHtml({ title, content, unit, date, style }) {
  // mergeStyle 自动补齐 title/body/unit/date
  const s = mergeStyle(style)

  // --- 标题 ---
  const titleCss = buildCss(s.title)

  // --- 正文 ---
  const bodyFontFamily = `font-family:'${s.body.fontFamily}','宋体',serif`
  const bodyLineCss = `${bodyFontFamily};font-size:${s.body.fontSize}px;line-height:${s.body.lineHeight};text-indent:${s.body.indent}em;margin:${s.body.margin}px 0`
  const bodyEmptyCss = `${bodyFontFamily};margin:${s.body.margin}px 0`

  let bodyHtml = ''
  ;(content || '').split(/\r?\n/).forEach(line => {
    if (!line.trim()) bodyHtml += `<p class="empty" style='${bodyEmptyCss}'>&nbsp;</p>`
    else bodyHtml += `<p style='${bodyLineCss}'>${escapeHtml(line)}</p>`
  })

  // --- 落款 ---
  const unitCss = `font-family:'${s.unit.fontFamily}','宋体',serif;font-size:${s.unit.fontSize}px;font-weight:${s.unit.bold ? 700 : 400};margin:0;text-indent:0`
  const dateCss = `font-family:'${s.date.fontFamily}','宋体',serif;font-size:${s.date.fontSize}px;margin:${s.date.marginTop}px 0 0 0;text-indent:0;text-align:center`

  const rightPad = (s.body.fontSize || 16) * 4

  return `<!doctype html><html><head><meta charset="utf-8"><style>${PRINT_CSS}</style></head><body>
    <h2 style='${titleCss}'>${escapeHtml(title)}</h2>
    <div class="proof-body">${bodyHtml}</div>
    <div class="proof-sign" style="text-align:right;margin-top:${s.unit.marginTop || 48}px;padding-right:${rightPad}px">
      <div style="display:inline-block;text-align:center">
        <p style='${unitCss}'>${escapeHtml(unit || '')}</p>
        <p style='${dateCss}'>${escapeHtml(date || '')}</p>
      </div>
    </div>
  </body></html>`
}

// 核心：隐藏 iframe 原生打印
function openPrintIframe(html) {
  const iframe = document.createElement('iframe')
  iframe.style.cssText = 'position:fixed;right:0;bottom:0;width:0;height:0;border:0;opacity:0;'
  iframe.setAttribute('aria-hidden', 'true')
  document.body.appendChild(iframe)
  const doc = iframe.contentDocument
  doc.open()
  doc.write(html)
  doc.close()
  // 等字体/图片加载完再触发 print
  iframe.onload = () => {
    try { iframe.contentWindow.focus(); iframe.contentWindow.print() } catch(e) {}
    // 打印对话框关闭后（无论是否打印），延迟清理 iframe
    setTimeout(() => { if (iframe.parentNode) iframe.parentNode.removeChild(iframe) }, 30000)
  }
}

function previewPrint() {
  const html = buildPrintHtml({
    title: types.value[formType.value] || '证明',
    content: formContent.value,
    unit: formUnit.value,
    date: formIssueDate.value || todayStr(),
    style: formStyle.value
  })
  openPrintIframe(html)
}

async function rePrint(row) {
  // 历史记录：先拉完整数据（含 styleJson），再组装打印
  try {
    const token = getToken()
    const res = await fetch('/api/proof/' + row.id, {
      headers: token ? { 'Authorization': 'Bearer ' + token } : {}
    })
    if (res.status === 401) { ElMessage.error('登录状态已失效'); return }
    if (!res.ok) throw new Error('加载失败 (HTTP ' + res.status + ')')
    const r = await res.json()
    // mergeStyle 会自动补齐 title/body/unit/date 四个 key
    const html = buildPrintHtml({
      title: r.title || types.value[r.proofType] || r.proofType,
      content: r.content,
      unit: r.unit,
      date: r.issueDate,
      style: r.styleJson  // mergeStyle 在 buildPrintHtml 内部做
    })
    openPrintIframe(html)
  } catch (e) {
    ElMessage.error('加载证明数据失败：' + (e.message || e))
  }
}

// ========== 导出 Word (.docx) ==========
const ALIGN_MAP = { left: AlignmentType.LEFT, center: AlignmentType.CENTER, right: AlignmentType.RIGHT }
function toDocxFontFamily(f) {
  const m = { SimSun: '宋体', SimHei: '黑体', KaiTi: '楷体', FangSong: '仿宋',
    'XiaoBiaoSong': '小标宋体', 'Microsoft YaHei': '微软雅黑' }
  return m[f] || f || '宋体'
}
// px → twips（1px ≈ 15 twips）
const px = v => Math.round((v || 0) * 15)
// px → half-point（字号：1pt = 2 half-point）
const hp = v => Math.round((v || 14) * 2)
function exportWord() {
  const s = formStyle.value
  const title = types.value[formType.value] || '证明'
  const group = formGroup.value ? `${formGroup.value}-` : ''
  const name = formName.value || '证明'
  const date = formIssueDate.value || todayStr()
  const fileName = `${group}${name}-${title}-${date}.docx`
  const bodyFont = toDocxFontFamily(s.body.fontFamily)
  const titleFont = toDocxFontFamily(s.title.fontFamily)
  const unitFont = toDocxFontFamily(s.unit.fontFamily)
  const dateFont = toDocxFontFamily(s.date.fontFamily)

  // 落款前空两行 + 右空两字（公文规范）
  const rightIndent = Math.round((s.body.fontSize || 16) * 4 * 15) // 右空四字
  const signBeforeGap = []
  for (let i = 0; i < 1; i++) {
    signBeforeGap.push(new Paragraph({ spacing: { before: 0, after: 0, line: Math.round((s.body.lineHeight || 1.5) * 240) }, children: [new TextRun({ text: '' })] }))
  }
  // 落款单位 + 日期：各自右对齐 + 右空两字缩进
  // 公文里落款单位和日期本就是各自右对齐、尾部对齐——视觉上单位更长的话日期就自然居中于单位
  const unitPara = new Paragraph({
    alignment: AlignmentType.RIGHT,
    indent: { right: rightIndent },
    spacing: { before: 0, after: 0, line: Math.round((s.unit.lineHeight || 1.5) * 240) },
    children: [new TextRun({
      text: formUnit.value || '', font: unitFont, bold: !!s.unit.bold, size: hp(s.unit.fontSize)
    })]
  })
  const datePara = new Paragraph({
    alignment: AlignmentType.RIGHT,
    indent: { right: rightIndent },
    spacing: { before: px(s.date.marginTop || 4), after: 0, line: Math.round((s.date.lineHeight || 1.5) * 240) },
    children: [new TextRun({
      text: formIssueDate.value || todayStr(), font: dateFont, size: hp(s.date.fontSize)
    })]
  })

  // 正文段落数组（段前/段后间距严格 0，只有 null/undefined 才兜底 0）
  const bodyGap = s.body.margin ?? 0
  const bodyParas = (formContent.value || '').split(/\r?\n/).map(line => {
    const indentCfg = line.trim() ? { firstLine: Math.round((s.body.indent || 2) * hp(s.body.fontSize) * 10) } : undefined
    return new Paragraph({
      spacing: {
        before: px(bodyGap), after: px(bodyGap),
        line: Math.round((s.body.lineHeight || 1.5) * 240)
      },
      indent: indentCfg,
      children: [new TextRun({ text: line || ' ', font: bodyFont, size: hp(s.body.fontSize) })]
    })
  })

  const doc = new DocxDocument({
    styles: {
      default: { document: { run: { font: '宋体', size: 30 } } }
    },
    sections: [{
      properties: {
        page: { margin: { top: 2098, bottom: 1985, left: 1588, right: 1474 } }
      },
      children: [
        // 标题
        new Paragraph({
          alignment: ALIGN_MAP[s.title.align] || AlignmentType.CENTER,
          spacing: { after: px(s.title.marginBottom || 24) },
          children: [new TextRun({
            text: title, bold: !!s.title.bold, font: titleFont,
            size: hp(s.title.fontSize),
            characterSpacing: px(s.title.letterSpacing || 0)
          })]
        }),
        ...bodyParas,
        ...signBeforeGap,
        unitPara,
        datePara
      ]
    }]
  })
  Packer.toBlob(doc).then(blob => { saveAs(blob, fileName); ElMessage.success('已导出 Word 文档') })
}

// ========== 历史记录导出 Word ==========
async function reExportWord(row) {
  try {
    const token = getToken()
    const res = await fetch('/api/proof/' + row.id, {
      headers: token ? { 'Authorization': 'Bearer ' + token } : {}
    })
    if (!res.ok) throw new Error('加载失败')
    const r = await res.json()
    const s = mergeStyle(r.styleJson)
    const title = r.title || types.value[r.proofType] || r.proofType
    const group = r.personGroup ? `${r.personGroup}-` : ''
    const fileName = `${group}${r.personName || ''}-${title}-${r.issueDate || ''}.docx`

    // 下面和 exportWord 完全一样的 docx 构建逻辑
    const bodyFont = toDocxFontFamily(s.body.fontFamily)
    const titleFont = toDocxFontFamily(s.title.fontFamily)
    const unitFont = toDocxFontFamily(s.unit.fontFamily)
    const dateFont = toDocxFontFamily(s.date.fontFamily)
    const rightIndent = Math.round((s.body.fontSize || 16) * 4 * 15)
    const signBeforeGap = []
    for (let i = 0; i < 1; i++) {
      signBeforeGap.push(new Paragraph({ spacing: { before: 0, after: 0, line: Math.round((s.body.lineHeight || 1.5) * 240) }, children: [new TextRun({ text: '' })] }))
    }
    const unitPara = new Paragraph({
      alignment: AlignmentType.RIGHT,
      indent: { right: rightIndent },
      spacing: { before: 0, after: 0, line: Math.round((s.unit.lineHeight || 1.5) * 240) },
      children: [new TextRun({ text: r.unit || '', font: unitFont, bold: !!s.unit.bold, size: hp(s.unit.fontSize) })]
    })
    const datePara = new Paragraph({
      alignment: AlignmentType.RIGHT,
      indent: { right: rightIndent },
      spacing: { before: px(s.date.marginTop || 4), after: 0, line: Math.round((s.date.lineHeight || 1.5) * 240) },
      children: [new TextRun({ text: r.issueDate || '', font: dateFont, size: hp(s.date.fontSize) })]
    })
    const bodyParas = (r.content || '').split(/\r?\n/).map(line => {
      const indentCfg = line.trim() ? { firstLine: Math.round((s.body.indent || 2) * hp(s.body.fontSize) * 10) } : undefined
      const bodyGap = s.body.margin ?? 0
      return new Paragraph({
        spacing: { before: px(bodyGap), after: px(bodyGap), line: Math.round((s.body.lineHeight || 1.5) * 240) },
        indent: indentCfg,
        children: [new TextRun({ text: line || ' ', font: bodyFont, size: hp(s.body.fontSize) })]
      })
    })
    const doc = new DocxDocument({
      styles: { default: { document: { run: { font: '宋体', size: 30 } } } },
      sections: [{ properties: { page: { margin: { top: 2098, bottom: 1985, left: 1588, right: 1474 } } }, children: [
        new Paragraph({ alignment: ALIGN_MAP[s.title.align] || AlignmentType.CENTER, spacing: { after: px(s.title.marginBottom || 24) },
          children: [new TextRun({ text: title, bold: !!s.title.bold, font: titleFont, size: hp(s.title.fontSize), characterSpacing: px(s.title.letterSpacing || 0) })] }),
        ...bodyParas, ...signBeforeGap, unitPara, datePara
      ] }]
    })
    Packer.toBlob(doc).then(blob => { saveAs(blob, fileName); ElMessage.success('已导出 Word 文档') })
  } catch (e) {
    ElMessage.error('导出失败：' + (e.message || e))
  }
}


// ========== 删除 ==========
async function confirmDelete(row) {
  await ElMessageBox.confirm(
    `确定删除证明 ${row.proofNo} 吗？此操作不可恢复。`,
    '删除确认', { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
  )
  try {
    await http.delete(`/api/proof/${row.id}`)
    ElMessage.success('已删除')
    loadHistory()
  } catch (e) {
    ElMessage.error(e.message || '删除失败')
  }
}
</script>

<style scoped>
.proof-wrap { padding: 20px 24px; }

.top-bar {
  display: flex; align-items: center; gap: 10px;
  margin-bottom: 14px;
}
.col-title { font-size: 14px; color: #475569; margin: 0; font-weight: 600; }

.filter-bar {
  display: flex; gap: 10px; margin-bottom: 14px; flex-wrap: wrap; align-items: center;
}

/* ========== 表单区 ========== */
.form-area {
  background: linear-gradient(135deg,#f0f7ff 0%,#f8fafc 100%);
  border: 1px solid #dbeafe; border-radius: 8px;
  padding: 16px 18px; margin-bottom: 12px;
}
.form-row {
  display: flex; gap: 12px; margin-bottom: 12px; align-items: center; flex-wrap: wrap;
}
.form-row:last-child { margin-bottom: 0; }

/* ========== 正文区 ========== */
.body-area { margin-bottom: 10px; }
.area-title {
  font-size: 13px; color: #475569; margin-bottom: 6px; font-weight: 600;
}

/* ========== 主编辑区：正文 + 预览 + 样式 三栏 ========== */
.editor-main {
  display: flex; gap: 14px;
  min-height: 62vh;
}

/* 左栏：正文编辑（最大，占主体） */
.editor-main .body-area {
  flex: 1; min-width: 0;
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 6px;
  padding: 12px 14px;
  display: flex; flex-direction: column;
}
.editor-main .body-area :deep(.el-textarea__inner) {
  flex: 1;
  min-height: 400px !important;
  font-size: 14px;
  line-height: 1.8;
}

/* 中栏：A4 预览 */
.preview-area {
  width: 460px; flex-shrink: 0;
  overflow-y: auto;
  padding: 10px 0;
  background: #f1f5f9; border-radius: 6px;
  display: flex; flex-direction: column; align-items: center;
}

/* A4 模拟（桌面紧凑版） */
.a4-page {
  width: 440px;
  background: #fff;
  box-shadow: 0 2px 12px rgba(0,0,0,.12);
  padding: 78px 54px 74px 58px;
  border-radius: 2px;
  transform-origin: top center;
}
.a4-content {
  color: #000;
}
.a4-content h2 { margin: 0 0 24px; }
.a4-content p { margin: 0; }

/* ========== 样式面板 ========== */
.style-panel {
  width: 230px; flex-shrink: 0;
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 6px;
  padding: 10px 0;
  overflow-y: auto;
  max-height: 70vh;
}
.panel-head {
  display: flex; align-items: center; justify-content: space-between;
  padding: 0 14px 8px;
  border-bottom: 1px solid #f1f5f9;
  font-weight: 600; font-size: 13px; color: #475569;
}
.style-row {
  display: flex; align-items: center; gap: 8px;
  padding: 6px 4px;
}
.style-row .sl {
  font-size: 12px; color: #64748b; width: 56px; flex-shrink: 0;
}
.style-row .unit {
  font-size: 12px; color: #94a3b8;
}
.style-row.sub-title {
  font-size: 12px; font-weight: 600; color: #334155;
  border-left: 3px solid #3b82f6;
  padding-left: 8px;
}
.style-panel :deep(.el-collapse-item__header) {
  font-weight: 600; font-size: 13px;
}
.style-panel :deep(.el-collapse-item__content) {
  padding-bottom: 4px;
}

/* 同名选择弹框 - 已选人员卡片 */
.pick-confirm {
  margin-top: 12px;
  padding: 12px 16px;
  background: linear-gradient(135deg, #ecfdf5, #f0fdf4);
  border: 1px solid #a7f3d0;
  border-radius: 6px;
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: 14px;
}
.pick-confirm.pick-pending {
  background: #fef3c7;
  border-color: #fcd34d;
  color: #92400e;
  gap: 0;
}
.pick-confirm-label {
  font-weight: 600;
  color: #059669;
}
.pick-confirm-name {
  font-weight: 700;
  font-size: 15px;
  color: #047857;
  margin-left: 2px;
}

/* 打印时对话框壳子隐藏 */
@media print {
  .el-dialog__footer, .el-dialog__header, .style-panel, .body-area { display: none !important; }
  .editor-main { display: block !important; }
  .preview-area { background: transparent; padding: 0; overflow: visible; display: block !important; width: auto !important; }
  .a4-page { box-shadow: none; padding: 0; width: 100%; }
}
</style>