<template>
  <el-row :gutter="16">
    <el-col :xs="24" :md="10">
      <div class="page-card section-gap">
        <div class="profile-head">
          <el-avatar :size="56" class="avatar">{{ (user?.realName || 'U').slice(0, 1) }}</el-avatar>
          <div>
            <div class="name">{{ user?.realName }}</div>
            <div class="muted">{{ user?.userNo }} · {{ user?.dept || '未填写院系' }}</div>
            <div class="roles">
              <el-tag v-for="r in user?.roles || []" :key="r" size="small" effect="plain">
                {{ LABELS.roles[r] || r }}
              </el-tag>
            </div>
          </div>
        </div>

        <el-descriptions :column="1" border class="section-gap">
          <el-descriptions-item label="用户名">{{ user?.username }}</el-descriptions-item>
          <el-descriptions-item label="邮箱">{{ user?.email || '—' }}</el-descriptions-item>
          <el-descriptions-item label="手机号">{{ user?.phone || '—' }}</el-descriptions-item>
          <el-descriptions-item label="违规累计">
            <el-tag size="small" :type="(user?.violationCount || 0) >= 3 ? 'danger' : 'info'">
              {{ user?.violationCount || 0 }} 分
            </el-tag>
            <span class="muted" style="margin-left: 8px">满 3 分自动停用</span>
          </el-descriptions-item>
          <el-descriptions-item label="账号状态">
            <el-tag size="small" :type="user?.status === 1 ? 'success' : 'danger'">
              {{ user?.status === 1 ? '正常' : '已停用' }}
            </el-tag>
          </el-descriptions-item>
        </el-descriptions>
      </div>
    </el-col>

    <el-col :xs="24" :md="14">
      <div class="page-card">
        <h3 class="page-title">修改资料</h3>
        <p class="page-desc">用户名与学号由管理员维护，其余信息可自助修改</p>
        <el-form :model="form" label-width="90px" style="max-width: 460px">
          <el-form-item label="手机号">
            <el-input v-model="form.phone" maxlength="11" placeholder="11 位手机号" />
          </el-form-item>
          <el-form-item label="邮箱">
            <el-input v-model="form.email" />
          </el-form-item>
          <el-form-item label="院系">
            <el-input v-model="form.dept" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="saving" @click="save">保存修改</el-button>
          </el-form-item>
        </el-form>
      </div>
    </el-col>
  </el-row>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { authApi } from '../api'
import { LABELS } from '../api/http'
import { authStore } from '../store/auth'

const saving = ref(false)
const user = computed(() => authStore.state.user)
const form = reactive({ phone: '', email: '', dept: '' })

async function load() {
  const me = await authStore.refresh()
  form.phone = me.phone || ''
  form.email = me.email || ''
  form.dept = me.dept || ''
}

async function save() {
  if (form.phone && !/^1[3-9]\d{9}$/.test(form.phone)) {
    ElMessage.warning('手机号格式不正确')
    return
  }
  saving.value = true
  try {
    await authApi.updateMe({ ...form })
    await authStore.refresh()
    ElMessage.success('资料已更新')
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.profile-head {
  display: flex;
  gap: 14px;
  align-items: center;
  margin-bottom: 16px;
}

.avatar {
  background: var(--brand);
  font-size: 20px;
}

.name {
  font-size: 18px;
  font-weight: 600;
}

.roles {
  margin-top: 6px;
  display: flex;
  gap: 6px;
}
</style>
