<template>
  <div class="page">
    <el-card shadow="never" class="bar">
      <div class="bar-row">
        <div class="bar-left">
          <span class="hint">系统登录账号，仅管理员可维护；密码加密存储、不可查看，只能重置。</span>
        </div>
        <div class="bar-right">
          <el-button :icon="Refresh" @click="load" :loading="loading">刷新</el-button>
          <el-button type="primary" :icon="Plus" @click="openCreate">新增用户</el-button>
        </div>
      </div>
    </el-card>

    <el-card shadow="never" class="tbl">
      <el-table :data="rows" v-loading="loading" border stripe>
        <el-table-column type="index" label="#" width="55" align="center" />
        <el-table-column prop="username" label="用户名" min-width="120" />
        <el-table-column prop="realName" label="姓名" min-width="120" />
        <el-table-column label="角色" width="110" align="center">
          <template #default="{ row }">
            <el-tag :type="row.role === 'ADMIN' ? 'danger' : 'info'" effect="light">
              {{ row.role === 'ADMIN' ? '管理员' : '普通用户' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="row.enabled === 1 ? 'success' : 'warning'" effect="plain">
              {{ row.enabled === 1 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" min-width="170" />
        <el-table-column label="操作权限" min-width="230">
          <template #default="{ row }">
            <span v-if="row.role === 'ADMIN'" class="hint">全部（管理员不受限制）</span>
            <template v-else>
              <el-tag v-for="k in splitPerms(row.perms)" :key="k" size="small" effect="plain" class="perm-tag">
                {{ labelOf(k) }}
              </el-tag>
              <span v-if="!splitPerms(row.perms).length" class="hint">只读（无任何操作权限）</span>
            </template>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="320" fixed="right" align="center">
          <template #default="{ row }">
            <el-button link type="primary" @click="openReset(row)">重置密码</el-button>
            <el-button link :type="row.enabled === 1 ? 'warning' : 'success'" @click="toggle(row)">
              {{ row.enabled === 1 ? '停用' : '启用' }}
            </el-button>
            <el-button link type="primary" @click="openPerms(row)">权限</el-button>
            <el-button link type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <!-- 新增 -->
    <el-dialog v-model="createVisible" title="新增用户" width="420px">
      <el-form :model="form" label-width="72px">
        <el-form-item label="用户名" required>
          <el-input v-model="form.username" placeholder="登录名，唯一" />
        </el-form-item>
        <el-form-item label="姓名">
          <el-input v-model="form.realName" placeholder="选填，默认同用户名" />
        </el-form-item>
        <el-form-item label="角色">
          <el-select v-model="form.role" style="width:100%">
            <el-option label="普通用户" value="USER" />
            <el-option label="管理员" value="ADMIN" />
          </el-select>
        </el-form-item>
        <el-form-item label="密码" required>
          <el-input v-model="form.password" type="password" show-password placeholder="至少 6 位" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitCreate">保存</el-button>
      </template>
    </el-dialog>

    <!-- 重置密码 -->
    <el-dialog v-model="resetVisible" title="重置密码" width="380px">
      <p class="reset-tip">为用户「{{ resetTarget?.username }}」设置新密码：</p>
      <el-input v-model="resetPwd" type="password" show-password placeholder="至少 6 位" />
      <template #footer>
        <el-button @click="resetVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitReset">确定</el-button>
      </template>
    </el-dialog>

    <!-- 权限配置：选项来自后端 /perm-catalog，前端不复制一份中文名单（两处名单一定会漂移）-->
    <el-dialog v-model="permVisible" :title="`配置权限 · ${permTarget ? permTarget.username : ''}`" width="560px">
      <div class="perm-quick">
        <el-button link type="primary" @click="applyPreset('default')">套用常用录入员</el-button>
        <el-button link type="primary" @click="applyPreset('readonly')">设为只读</el-button>
        <el-button link type="primary" @click="applyPreset('all')">全选</el-button>
      </div>
      <el-checkbox-group v-model="permChecked" class="perm-group">
        <el-checkbox v-for="p in catalog" :key="p.key" :value="p.key" class="perm-opt">{{ p.label }}</el-checkbox>
      </el-checkbox-group>
      <p class="reset-tip">
        管理员账号无需配置（默认拥有全部权限）。保存后对方<b>刷新页面</b>即生效，不必重新登录；
        但正在填的表单不会自动获得新按钮，这是权限指令只在挂载时判定一次的代价。
      </p>
      <template #footer>
        <el-button @click="permVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="savePerms">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh, Plus } from '@element-plus/icons-vue'
import { listUsers, createUser, resetPassword, setEnabled, deleteUser, updatePerms, permCatalog } from '../api/user'
import { getUser } from '../api/auth'

const rows = ref([])
const loading = ref(false)
const saving = ref(false)

const createVisible = ref(false)
const form = reactive({ username: '', realName: '', role: 'USER', password: '' })

const resetVisible = ref(false)
const resetTarget = ref(null)
const resetPwd = ref('')

// ===== 操作权限 =====
const permVisible = ref(false)
const permTarget = ref(null)
const permChecked = ref([])
const catalog = ref([])
const defaultPerms = computed(() => String(DEFAULT.value || '').split(',').filter(Boolean))
const DEFAULT = ref('')

const splitPerms = (v) => String(v || '').split(',').map((s) => s.trim()).filter(Boolean)
const labelOf = (k) => (catalog.value.find((p) => p.key === k) || {}).label || k

async function loadCatalog() {
  if (catalog.value.length) return
  try {
    const res = await permCatalog()
    catalog.value = res.data || []
    DEFAULT.value = res.defaultForUser || ''
  } catch { /* 非管理员进不来这一页，失败就不显示中文名（回落成 key 本身）*/ }
}

async function openPerms(row) {
  // 前端先挡一道是因为后端必定拒（UserController 里有同款判断），
  // 但让用户白点一次、还看到一句服务端报错，不如当场说清。
  if (row.username === (getUser().username || '')) {
    return ElMessage.warning('不能修改当前登录账号的权限，避免把自己关在门外')
  }
  if (row.role === 'ADMIN') {
    return ElMessage.info('管理员账号拥有全部权限，无需配置')
  }
  await loadCatalog()
  permTarget.value = row
  permChecked.value = splitPerms(row.perms)
  permVisible.value = true
}

function applyPreset(kind) {
  if (kind === 'default') permChecked.value = defaultPerms.value.slice()
  else if (kind === 'readonly') permChecked.value = []
  else permChecked.value = catalog.value.map((p) => p.key)
}

async function savePerms() {
  saving.value = true
  try {
    const res = await updatePerms(permTarget.value.id, { perms: permChecked.value.join(',') })
    ElMessage.success(res.message || '权限已更新')
    permTarget.value.perms = (res && res.perms) || permChecked.value.join(',')
    permVisible.value = false
  } catch { /* 拦截器已提示，含“不能修改当前登录账号”*/ } finally {
    saving.value = false
  }
}

async function load() {
  loading.value = true
  try {
    const res = await listUsers()
    rows.value = res.data || []
  } finally {
    loading.value = false
  }
}

function openCreate() {
  Object.assign(form, { username: '', realName: '', role: 'USER', password: '' })
  createVisible.value = true
}

async function submitCreate() {
  if (!form.username.trim() || form.password.length < 6) {
    ElMessage.warning('用户名不能为空，密码至少 6 位')
    return
  }
  saving.value = true
  try {
    await createUser({ ...form, username: form.username.trim() })
    ElMessage.success('已新增用户')
    createVisible.value = false
    load()
  } catch { /* 拦截器已弹错 */ } finally {
    saving.value = false
  }
}

function openReset(row) {
  resetTarget.value = row
  resetPwd.value = ''
  resetVisible.value = true
}

async function submitReset() {
  if (resetPwd.value.length < 6) { ElMessage.warning('密码至少 6 位'); return }
  saving.value = true
  try {
    await resetPassword(resetTarget.value.id, { password: resetPwd.value })
    ElMessage.success('密码已重置')
    resetVisible.value = false
  } catch { /* 拦截器已弹错 */ } finally {
    saving.value = false
  }
}

async function toggle(row) {
  const next = row.enabled === 1 ? 0 : 1
  try {
    await setEnabled(row.id, { enabled: next })
    ElMessage.success(next === 1 ? '已启用' : '已停用')
    load()
  } catch { /* 拦截器已弹错，含“不能停用当前账号/保留管理员”等业务提示 */ }
}

async function remove(row) {
  try {
    await ElMessageBox.confirm(`确定删除用户「${row.username}」？该操作不可恢复。`, '删除确认', {
      type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消'
    })
  } catch { return }
  try {
    await deleteUser(row.id)
    ElMessage.success('已删除')
    load()
  } catch { /* 拦截器已弹错 */ }
}

onMounted(() => { loadCatalog(); load() })
</script>

<style scoped>
.page { display: flex; flex-direction: column; gap: 14px; }
.bar-row { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.hint { color: var(--text-3, #94a3b8); font-size: 13px; }
.bar-right { display: flex; gap: 10px; }
.reset-tip { margin: 0 0 12px; color: var(--text-2, #475569); font-size: 14px; }
.perm-quick { display: flex; gap: 12px; margin-bottom: 6px; }
.perm-group { display: grid; grid-template-columns: repeat(3, 1fr); gap: 2px 8px; }
.perm-tag { margin: 2px 4px 2px 0; }
</style>
