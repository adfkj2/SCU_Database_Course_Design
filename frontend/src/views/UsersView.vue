<template>
  <div class="page-card">
    <h3 class="page-title">用户管理</h3>
    <p class="page-desc">仅系统管理员可用；三条自我保护：不能停用自己、不能摘掉自己的系统管理员角色</p>

    <div class="toolbar">
      <el-input v-model="query.keyword" placeholder="姓名/学号/邮箱" clearable style="width: 200px" @keyup.enter="load" />
      <el-select v-model="query.roleCode" placeholder="角色" clearable style="width: 170px" @change="load">
        <el-option v-for="(v, k) in LABELS.roles" :key="k" :label="v" :value="k" />
      </el-select>
      <div class="spacer"></div>
      <el-button type="primary" :icon="Plus" @click="openCreate">新建账号</el-button>
      <el-button :icon="Refresh" circle @click="load" />
    </div>

    <el-table :data="rows" v-loading="loading" stripe>
      <el-table-column prop="userId" label="ID" width="64" />
      <el-table-column prop="username" label="用户名" width="130" />
      <el-table-column prop="realName" label="姓名" width="100" />
      <el-table-column prop="userNo" label="学号/工号" width="140" />
      <el-table-column prop="dept" label="院系/部门" min-width="140" show-overflow-tooltip />
      <el-table-column prop="email" label="邮箱" min-width="170" show-overflow-tooltip />
      <el-table-column label="角色" min-width="170">
        <template #default="{ row }">
          <el-tag v-for="r in row.roles" :key="r" size="small" class="role-tag" effect="plain">
            {{ LABELS.roles[r] || r }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="违规分" width="84" align="right">
        <template #default="{ row }">
          <span :class="{ danger: row.violationCount >= 3 }">{{ row.violationCount }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="86">
        <template #default="{ row }">
          <el-tag size="small" :type="row.status === 1 ? 'success' : 'danger'">
            {{ row.status === 1 ? '正常' : '停用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="190" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button link type="warning" @click="resetPassword(row)">重置密码</el-button>
          <el-button link :type="row.status === 1 ? 'danger' : 'success'" @click="toggle(row)">
            {{ row.status === 1 ? '停用' : '启用' }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="toolbar" style="margin-top: 14px; margin-bottom: 0">
      <div class="spacer"></div>
      <el-pagination
        v-model:current-page="query.page"
        v-model:page-size="query.size"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        @current-change="load"
        @size-change="load"
      />
    </div>

    <el-dialog v-model="dialogVisible" :title="form.userId ? '编辑账号' : '新建账号'" width="520px">
      <el-form :model="form" label-width="100px">
        <el-form-item label="用户名" required>
          <el-input v-model="form.username" :disabled="!!form.userId" />
        </el-form-item>
        <el-form-item v-if="!form.userId" label="初始密码" required>
          <el-input v-model="form.password" show-password placeholder="至少 8 位" />
        </el-form-item>
        <el-form-item label="姓名" required>
          <el-input v-model="form.realName" />
        </el-form-item>
        <el-form-item label="学号/工号" required>
          <el-input v-model="form.userNo" :disabled="!!form.userId" />
        </el-form-item>
        <el-form-item label="邮箱">
          <el-input v-model="form.email" />
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="form.phone" />
        </el-form-item>
        <el-form-item label="院系/部门">
          <el-input v-model="form.dept" />
        </el-form-item>
        <el-form-item label="角色">
          <el-select v-model="form.roles" multiple style="width: 100%">
            <el-option v-for="(v, k) in LABELS.roles" :key="k" :label="v" :value="k" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Refresh } from '@element-plus/icons-vue'
import { userApi } from '../api'
import { LABELS } from '../api/http'

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const query = reactive({ keyword: '', roleCode: '', page: 1, size: 10 })

const dialogVisible = ref(false)
const submitting = ref(false)
const form = reactive({
  userId: null, username: '', password: '', realName: '', userNo: '',
  email: '', phone: '', dept: '', roles: ['STUDENT']
})

async function load() {
  loading.value = true
  try {
    const data = await userApi.page({
      keyword: query.keyword || undefined,
      roleCode: query.roleCode || undefined,
      page: query.page,
      size: query.size
    })
    rows.value = data.records || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

function openCreate() {
  Object.assign(form, {
    userId: null, username: '', password: '', realName: '', userNo: '',
    email: '', phone: '', dept: '', roles: ['STUDENT']
  })
  dialogVisible.value = true
}

function openEdit(row) {
  Object.assign(form, { ...row, password: '', roles: [...(row.roles || [])] })
  dialogVisible.value = true
}

async function submit() {
  submitting.value = true
  try {
    if (form.userId) {
      await userApi.update(form.userId, { ...form })
    } else {
      await userApi.create({ ...form })
    }
    ElMessage.success('已保存')
    dialogVisible.value = false
    await load()
  } finally {
    submitting.value = false
  }
}

async function toggle(row) {
  const next = row.status === 1 ? 0 : 1
  if (next === 0) {
    await ElMessageBox.confirm(`停用「${row.realName}」后该账号将立即无法登录，确认停用？`, '停用账号', {
      type: 'warning', confirmButtonText: '确认停用', cancelButtonText: '取消'
    })
  }
  await userApi.changeStatus(row.userId, next)
  ElMessage.success(next === 1 ? '已启用' : '已停用')
  await load()
}

async function resetPassword(row) {
  const { value } = await ElMessageBox.prompt(`为「${row.realName}」设置新密码`, '重置密码', {
    inputType: 'password',
    inputPattern: /^.{8,32}$/,
    inputErrorMessage: '密码长度需为 8~32 位',
    confirmButtonText: '确认重置',
    cancelButtonText: '取消'
  })
  await userApi.resetPassword(row.userId, value)
  ElMessage.success('密码已重置')
}

onMounted(load)
</script>

<style scoped>
.role-tag {
  margin-right: 4px;
}

.danger {
  color: #d9534f;
  font-weight: 600;
}
</style>
