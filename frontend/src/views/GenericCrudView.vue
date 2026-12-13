<template>
  <div>
    <!-- 查询区 -->
    <el-card class="mb">
      <el-form :inline="true">
        <el-form-item>
          <el-input v-model="query.keyword" placeholder="姓名/身份证" clearable @keyup.enter="reload" />
        </el-form-item>
        <el-form-item v-for="f in cfg.filters" :key="f.prop">
          <el-select v-if="f.type === 'select'" v-model="query[f.prop]" :placeholder="f.label" clearable style="width:140px">
            <el-option v-for="o in f.options" :key="o" :label="o" :value="o" />
          </el-select>
          <el-input v-else-if="f.type === 'input'" v-model="query[f.prop]" :placeholder="f.label" style="width:140px" />
          <el-checkbox v-else-if="f.type === 'bool'" v-model="query[f.prop]">{{ f.label }}</el-checkbox>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="reload"><el-icon><Search /></el-icon>搜索</el-button>
          <el-button type="primary" plain @click="openAdd"><el-icon><Plus /></el-icon>新增{{ cfg.title }}</el-button>
          <el-button v-if="cfg.hasExport" @click="onExport"><el-icon><Download /></el-icon>导出</el-button>
          <el-button v-if="cfg.hasTemplate" @click="onTemplate"><el-icon><Document /></el-icon>模板</el-button>
          <el-upload v-if="cfg.hasImport" :show-file-list="false" :http-request="doImport" accept=".xlsx,.xls">
            <el-button><el-icon><Upload /></el-icon>导入</el-button>
          </el-upload>
          <el-button v-if="cfg.syncUrl" @click="doSync"><el-icon><Refresh /></el-icon>对账</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <!-- 列表 -->
    <el-card>
      <el-table :data="rows" border stripe v-loading="loading">
        <el-table-column v-for="c in cfg.columns" :key="c.prop" :prop="c.prop" :label="c.label" show-overflow-tooltip />
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)"><el-icon><Edit /></el-icon>编辑</el-button>
            <el-button link type="danger" @click="del(row)"><el-icon><Delete /></el-icon>删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination class="pager" layout="total, sizes, prev, pager, next, jumper"
        :total="total" v-model:current-page="query.page" v-model:page-size="query.size"
        :page-sizes="[10,20,50,100]" @current-change="reload" @size-change="reload" />
    </el-card>

    <!-- 新增/编辑 -->
    <el-dialog v-model="formVisible" :title="(editing ? '编辑' : '新增') + cfg.title" width="600px">
      <el-form :model="form" label-width="130px">
        <el-form-item v-for="f in cfg.form" :key="f.prop" :label="f.label">
          <el-date-picker   v-if="f.type === 'date'"    v-model="form[f.prop]" type="date" value-format="YYYY-MM-DD" style="width:100%" />
          <el-input-number  v-else-if="f.type === 'number'" v-model="form[f.prop]" :min="0" style="width:100%" />
          <el-input         v-else-if="f.type === 'textarea'" v-model="form[f.prop]" type="textarea" />
          <el-select        v-else-if="f.type === 'select'" v-model="form[f.prop]" clearable style="width:100%">
            <el-option v-for="o in f.options" :key="o" :label="o" :value="o" />
          </el-select>
          <el-input v-else v-model="form[f.prop]" :disabled="editing && f.lockOnEdit" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Search, Plus, Download, Document, Upload, Refresh, Edit, Delete } from '@element-plus/icons-vue'
import http, { download } from '../api/http'
import { MODULES } from '../config/modules'

const route = useRoute()
const moduleKey = computed(() => route.meta.module)
const cfg = computed(() => MODULES[moduleKey.value])

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const query = reactive({ keyword: '', page: 1, size: 20 })

const formVisible = ref(false)
const editing = ref(false)
const form = reactive({})

function resetQueryFilters() {
  Object.keys(query).forEach((k) => { if (!['keyword', 'page', 'size'].includes(k)) delete query[k] })
  cfg.value.filters.forEach((f) => { query[f.prop] = f.type === 'bool' ? false : '' })
}

async function reload() {
  loading.value = true
  try {
    const params = { page: query.page, size: query.size }
    if (query.keyword) params.keyword = query.keyword
    cfg.value.filters.forEach((f) => {
      const v = query[f.prop]
      if (f.type === 'bool') { if (v) params[f.prop] = true }
      else if (v !== '' && v != null) params[f.prop] = v
    })
    const res = await http.get(`${cfg.value.base}/search`, { params })
    rows.value = res.data || []
    total.value = res.total || 0
  } finally {
    loading.value = false
  }
}

// 更新/删除的定位路径：direct=/{value}，idPrefix=/id/{value}
function recordUrl(row) {
  const v = cfg.value.idParam === 'id' ? row.id : row.idCard
  return cfg.value.idPathStyle === 'idPrefix' ? `${cfg.value.base}/id/${v}` : `${cfg.value.base}/${v}`
}

function blankForm() {
  const o = {}
  cfg.value.form.forEach((f) => { o[f.prop] = f.type === 'number' ? null : '' })
  return o
}

function openAdd() {
  editing.value = false
  Object.keys(form).forEach((k) => delete form[k])
  Object.assign(form, blankForm())
  formVisible.value = true
}

function openEdit(row) {
  editing.value = true
  Object.keys(form).forEach((k) => delete form[k])
  cfg.value.form.forEach((f) => { form[f.prop] = row[f.prop] })
  if (cfg.value.idParam === 'id') form.id = row.id
  formVisible.value = true
}

async function save() {
  if (editing.value) await http.put(recordUrl(form), form)
  else               await http.post(cfg.value.base, form)
  ElMessage.success('保存成功')
  formVisible.value = false
  reload()
}

async function del(row) {
  await ElMessageBox.confirm('确认删除该记录？', '提示', { type: 'warning' })
  await http.delete(recordUrl(row))
  ElMessage.success('已删除')
  reload()
}

function onExport() {
  const params = { keyword: query.keyword }
  cfg.value.filters.forEach((f) => { if (query[f.prop]) params[f.prop] = query[f.prop] })
  download(`${cfg.value.base}/export`, params)
}
function onTemplate() { download(`${cfg.value.base}/template`) }

async function doImport({ file }) {
  const fd = new FormData()
  fd.append('file', file)
  const res = await http.post(`${cfg.value.base}/import`, fd)
  ElMessage.success(res.message || '导入完成')
  reload()
}

async function doSync() {
  const res = await http.post(`${cfg.value.base}${cfg.value.syncUrl}`)
  ElMessage.success(res.message || '对账完成')
}

watch(moduleKey, () => { query.keyword = ''; query.page = 1; resetQueryFilters(); reload() })
onMounted(() => { resetQueryFilters(); reload() })
</script>

<style scoped>
.mb { margin-bottom: 12px; }
.pager { margin-top: 12px; justify-content: flex-end; }
</style>