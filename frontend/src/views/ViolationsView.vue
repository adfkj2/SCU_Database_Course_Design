<template>
  <div class="page-card">
    <h3 class="page-title">违规记录</h3>
    <p class="page-desc">
      累计扣分满 3 分账号自动停用（由触发器在写入违规时累加并判定，不依赖应用层）
    </p>

    <div class="toolbar">
      <el-select v-model="query.type" placeholder="违规类型" clearable style="width: 160px" @change="load">
        <el-option v-for="(v, k) in LABELS.violationType" :key="k" :label="v" :value="k" />
      </el-select>
      <el-input v-if="authStore.isAdmin" v-model="query.userId" placeholder="按用户ID过滤（可空）" clearable style="width: 200px" @keyup.enter="load" />
      <div class="spacer"></div>
      <el-button v-if="authStore.isAdmin" type="primary" :icon="Warning" @click="openRecord">记录违规</el-button>
      <el-button :icon="Refresh" circle @click="load" />
    </div>

    <el-table :data="rows" v-loading="loading" stripe>
      <el-table-column prop="violationId" label="编号" width="80" />
      <el-table-column prop="userName" label="用户" width="100" />
      <el-table-column prop="userNo" label="学号/工号" width="140" />
      <el-table-column label="类型" width="130">
        <template #default="{ row }">
          <el-tag size="small" type="danger" effect="plain">{{ row.typeLabel || LABELS.violationType[row.type] }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="description" label="说明" min-width="180" show-overflow-tooltip />
      <el-table-column prop="points" label="扣分" width="76" align="right" />
      <el-table-column prop="reservationId" label="关联预约" width="96" align="right">
        <template #default="{ row }">{{ row.reservationId ?? '—' }}</template>
      </el-table-column>
      <el-table-column prop="recorderName" label="记录人" width="100" />
      <el-table-column label="记录时间" width="150">
        <template #default="{ row }">{{ (row.recordedAt || '').replace('T', ' ').slice(0, 16) }}</template>
      </el-table-column>
      <el-table-column label="当前累计" width="96" align="right">
        <template #default="{ row }">
          <span :class="{ danger: row.userViolationCount >= 3 }">{{ row.userViolationCount }} 分</span>
        </template>
      </el-table-column>
      <el-table-column label="账号" width="86">
        <template #default="{ row }">
          <el-tag size="small" :type="row.userStatus === 1 ? 'success' : 'danger'">
            {{ row.userStatus === 1 ? '正常' : '已停用' }}
          </el-tag>
        </template>
      </el-table-column>
    </el-table>

    <div class="toolbar" style="margin-top: 14px; margin-bottom: 0">
      <div class="spacer"></div>
      <el-pagination
        v-model:current-page="query.page"
        v-model:page-size="query.size"
        :total="total"
        layout="total, prev, pager, next"
        @current-change="load"
      />
    </div>

    <el-dialog v-model="dialogVisible" title="记录违规" width="480px">
      <el-form :model="form" label-width="90px">
        <el-form-item label="违规用户" required>
          <el-select v-model="form.userId" filterable placeholder="按学号/姓名搜索" style="width: 100%" @change="onUserChange">
            <el-option
              v-for="u in users"
              :key="u.userId"
              :label="`${u.realName}（${u.userNo}）· 已扣 ${u.violationCount} 分`"
              :value="u.userId"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="违规类型" required>
          <el-select v-model="form.type" style="width: 100%">
            <el-option v-for="(v, k) in LABELS.violationType" :key="k" :label="v" :value="k" />
          </el-select>
        </el-form-item>
        <el-form-item label="扣分" required>
          <el-input-number v-model="form.points" :min="1" :max="3" />
          <span class="muted" style="margin-left: 10px">满 3 分自动停用</span>
        </el-form-item>
        <el-form-item label="关联预约">
          <el-input v-model="form.reservationId" placeholder="可选，填写预约单号" />
        </el-form-item>
        <el-form-item label="说明">
          <el-input v-model="form.description" type="textarea" :rows="2" maxlength="300" show-word-limit />
        </el-form-item>
      </el-form>
      <el-alert
        v-if="selectedUser"
        type="warning"
        :closable="false"
        show-icon
        :title="`该用户当前 ${selectedUser.violationCount} 分，本次记录后将达到 ${selectedUser.violationCount + form.points} 分`"
        style="margin-bottom: 10px"
      />
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="danger" :loading="submitting" @click="submit">确认记录</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh, Warning } from '@element-plus/icons-vue'
import { violationApi, userApi } from '../api'
import { LABELS } from '../api/http'
import { authStore } from '../store/auth'

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const query = reactive({ type: '', userId: '', page: 1, size: 10 })

const dialogVisible = ref(false)
const submitting = ref(false)
const users = ref([])
const form = reactive({ userId: null, type: 'NO_SHOW', points: 1, reservationId: '', description: '' })
const selectedUser = computed(() => users.value.find((u) => u.userId === form.userId) || null)

async function load() {
  loading.value = true
  try {
    const data = await violationApi.page({
      type: query.type || undefined,
      userId: query.userId || undefined,
      page: query.page,
      size: query.size
    })
    rows.value = data.records || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

function onUserChange() {
  form.reservationId = ''
}

async function openRecord() {
  const data = await userApi.page({ page: 1, size: 100 })
  users.value = data.records || []
  form.userId = null
  form.type = 'NO_SHOW'
  form.points = 1
  form.description = ''
  form.reservationId = ''
  dialogVisible.value = true
}

async function submit() {
  if (!form.userId) {
    ElMessage.warning('请选择违规用户')
    return
  }
  submitting.value = true
  try {
    const payload = { ...form }
    if (!payload.reservationId) {
      delete payload.reservationId
    } else {
      payload.reservationId = Number(payload.reservationId)
    }
    const res = await violationApi.record(payload)
    ElMessage.success(
      res.userStatus === 0
        ? `已记录，该用户累计 ${res.userViolationCount} 分，账号已自动停用`
        : `已记录，该用户累计 ${res.userViolationCount} 分`
    )
    dialogVisible.value = false
    await load()
  } finally {
    submitting.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.danger {
  color: #d9534f;
  font-weight: 600;
}
</style>
